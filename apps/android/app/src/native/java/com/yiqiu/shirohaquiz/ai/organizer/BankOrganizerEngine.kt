package com.yiqiu.shirohaquiz.ai.organizer

import com.yiqiu.shirohaquiz.ai.PromptTask
import com.yiqiu.shirohaquiz.ai.ShirohaAiClient
import com.yiqiu.shirohaquiz.importer.model.OptionPictures
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.state.BankChapter
import com.yiqiu.shirohaquiz.state.QuizBank
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal enum class OrganizeGoal(val label: String, val description: String) {
    CHAPTERS("自动分章节", "按主题归纳章节归属"),
    TAGS_DIFFICULTY("知识点与难度", "补充考点标签与难度等级"),
    REORDER("智能调整顺序", "按由浅入深与主题重排"),
    DEDUP("检测重复题", "标记高度相似题目供确认")
}

internal data class QuestionOrganizeItem(
    val questionId: String,
    val suggestedChapter: String = "",
    val knowledgePoints: List<String> = emptyList(),
    val difficulty: String = "",
    val orderIndex: Int = 0
)

internal data class DuplicateQuestionGroup(
    val questionIds: List<String>,
    val reason: String
)

internal data class BankOrganizePlan(
    val bankId: String,
    val items: List<QuestionOrganizeItem>,
    val duplicateGroups: List<DuplicateQuestionGroup>,
    val summary: String = "",
    val notes: List<String> = emptyList()
)

internal object BankOrganizerEngine {
    private const val BATCH_SIZE = 25
    private const val MAX_STEM_CHARS = 160

    suspend fun organizeBank(
        bank: QuizBank,
        goals: Set<OrganizeGoal>,
        apiBaseUrl: String,
        apiKey: String,
        modelName: String,
        timeoutSeconds: Int,
        promptOverrides: Map<PromptTask, String>? = null,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
        requestJson: suspend (systemPrompt: String, userPayload: String) -> JSONObject = { sys, usr ->
            ShirohaAiClient.requestStructuredJson(apiBaseUrl, apiKey, modelName, sys, usr, timeoutSeconds)
        }
    ): BankOrganizePlan {
        require(goals.isNotEmpty()) { "请至少选择一项整理目标。" }
        require(bank.questions.isNotEmpty()) { "题库为空，无法整理。" }

        val validIds = bank.questions.map { it.id }.toSet()
        val existingChapters = bank.chapters.associate { it.id to it.title }
        val systemPrompt = buildSystemPrompt(goals, promptOverrides)
        val mergedItems = linkedMapOf<String, QuestionOrganizeItem>()
        val duplicateGroups = mutableListOf<DuplicateQuestionGroup>()
        val notes = mutableListOf<String>()
        val summaries = mutableListOf<String>()
        val batches = bank.questions.chunked(BATCH_SIZE)
        var processed = 0
        var orderOffset = 0

        for ((batchIndex, batch) in batches.withIndex()) {
            currentCoroutineContext().ensureActive()
            onProgress(processed, bank.questions.size)
            val payload = JSONObject()
                .put("bankName", bank.name)
                .put("batch", "${batchIndex + 1}/${batches.size}")
                .put("goals", JSONArray(goals.map { it.name }))
                .put("existingChapters", JSONArray(bank.chapters.map { it.title }))
                .put(
                    "questions",
                    JSONArray().apply {
                        batch.forEachIndexed { localIndex, q ->
                            val rawStem = OptionPictures.plain(q.question)
                                .replace(Regex("\\s+"), " ")
                                .trim()
                            put(
                                JSONObject()
                                    .put("id", q.id)
                                    .put("index", orderOffset + localIndex + 1)
                                    .put("number", q.number)
                                    .put("type", q.wireType)
                                    .put("stem", rawStem.take(MAX_STEM_CHARS))
                                    .put("chapter", existingChapters[q.chapterId] ?: q.importChapterTitle)
                                    .put("category", q.category)
                                    .put("knowledgePoints", JSONArray(q.knowledgePoints))
                                    .put("difficulty", q.difficulty)
                                    .put("matchingGroupId", q.matchingGroupId)
                            )
                        }
                    }
                )
            val response = requestJson(systemPrompt, payload.toString())
            currentCoroutineContext().ensureActive()
            val parsed = parseBatchResponse(response, validIds, orderOffset)
            parsed.items.forEach { item -> mergedItems[item.questionId] = item }
            duplicateGroups.addAll(parsed.duplicateGroups)
            if (parsed.summary.isNotBlank()) summaries.add(parsed.summary)
            notes.addAll(parsed.notes)
            processed += batch.size
            orderOffset += batch.size
            onProgress(processed, bank.questions.size)
        }

        // Preserve any omitted questions without losing data
        bank.questions.forEachIndexed { idx, q ->
            if (q.id !in mergedItems) {
                mergedItems[q.id] = QuestionOrganizeItem(
                    questionId = q.id,
                    suggestedChapter = existingChapters[q.chapterId] ?: q.importChapterTitle,
                    knowledgePoints = q.knowledgePoints,
                    difficulty = q.difficulty,
                    orderIndex = idx + 1
                )
            }
        }

        // Deduplicate duplicate-groups strictly by canonical sorted ID sets
        val dedupedGroups = duplicateGroups
            .map { group -> group.copy(questionIds = group.questionIds.distinct().filter { it in validIds }) }
            .filter { it.questionIds.size >= 2 }
            .distinctBy { it.questionIds.sorted() }

        return BankOrganizePlan(
            bankId = bank.id,
            items = mergedItems.values.toList(),
            duplicateGroups = dedupedGroups,
            summary = summaries.joinToString("；").ifBlank {
                "已生成 ${mergedItems.size} 道题的整理方案，发现 ${dedupedGroups.size} 组疑似重复题。"
            },
            notes = notes.distinct()
        )
    }

    internal fun parseBatchResponse(
        root: JSONObject,
        validIds: Set<String>,
        orderOffset: Int
    ): BankOrganizePlan {
        val items = mutableListOf<QuestionOrganizeItem>()
        val itemsArr = root.optJSONArray("items") ?: JSONArray()
        for (i in 0 until itemsArr.length()) {
            val obj = itemsArr.optJSONObject(i) ?: continue
            val id = obj.optString("questionId").ifBlank { obj.optString("id") }.trim()
            if (id !in validIds) continue
            val kpArr = obj.optJSONArray("knowledgePoints")
            val knowledgePoints = buildList {
                if (kpArr != null) {
                    for (j in 0 until kpArr.length()) {
                        val tag = kpArr.optString(j).trim().take(24)
                        if (tag.isNotBlank() && tag !in this && size < 5) add(tag)
                    }
                }
            }
            val difficulty = normalizeDifficulty(obj.optString("difficulty"))
            val rawOrder = obj.optInt("orderIndex", orderOffset + i + 1)
            val normalizedOrder = if (rawOrder <= 0) orderOffset + i + 1 else rawOrder
            items += QuestionOrganizeItem(
                questionId = id,
                suggestedChapter = obj.optString("suggestedChapter").trim().take(40),
                knowledgePoints = knowledgePoints,
                difficulty = difficulty,
                orderIndex = normalizedOrder
            )
        }
        val dupGroups = mutableListOf<DuplicateQuestionGroup>()
        val dupArr = root.optJSONArray("duplicateGroups") ?: JSONArray()
        for (i in 0 until dupArr.length()) {
            val obj = dupArr.optJSONObject(i) ?: continue
            val idArr = obj.optJSONArray("questionIds") ?: continue
            val ids = (0 until idArr.length())
                .map { idArr.optString(it).trim() }
                .filter { it in validIds }
                .distinct()
            if (ids.size >= 2) {
                dupGroups += DuplicateQuestionGroup(
                    questionIds = ids,
                    reason = obj.optString("reason").trim().ifBlank { "题干高度相似" }.take(120)
                )
            }
        }
        val notesArr = root.optJSONArray("notes") ?: JSONArray()
        val notes = (0 until notesArr.length())
            .map { notesArr.optString(it).trim() }
            .filter { it.isNotBlank() }
        return BankOrganizePlan(
            bankId = "",
            items = items,
            duplicateGroups = dupGroups,
            summary = root.optString("summary").trim().take(200),
            notes = notes
        )
    }

    /**
     * Non-destructive apply: NEVER mutates question stem, options, answer, blankAnswers,
     * clozeItems, images, or rubric. Only updates chapter assignment, knowledge points,
     * difficulty, ordering (keeping B-type matching groups contiguous), and user-confirmed removals.
     */
    fun applyOrganizePlan(
        bank: QuizBank,
        plan: BankOrganizePlan,
        goals: Set<OrganizeGoal>,
        removeDuplicateIds: Set<String> = emptySet()
    ): QuizBank {
        val byId = plan.items.associateBy { it.questionId }
        val chaptersByTitle = bank.chapters.associateBy { it.title }.toMutableMap()
        val newChapters = bank.chapters.toMutableList()
        val allowedRemoval = if (OrganizeGoal.DEDUP in goals) removeDuplicateIds else emptySet()

        fun ensureChapterId(title: String): String {
            val clean = title.trim().take(40)
            if (clean.isBlank()) return ""
            chaptersByTitle[clean]?.let { return it.id }
            val created = BankChapter(id = "ch_${UUID.randomUUID().toString().take(8)}", title = clean)
            chaptersByTitle[clean] = created
            newChapters.add(created)
            return created.id
        }

        val updated = bank.questions
            .filterNot { it.id in allowedRemoval }
            .mapIndexed { originalIndex, q ->
                val item = byId[q.id] ?: return@mapIndexed originalIndex to q
                val chapterId = if (OrganizeGoal.CHAPTERS in goals && item.suggestedChapter.isNotBlank()) {
                    ensureChapterId(item.suggestedChapter)
                } else q.chapterId
                val category = if (OrganizeGoal.CHAPTERS in goals && item.suggestedChapter.isNotBlank()) {
                    item.suggestedChapter
                } else q.category
                val knowledgePoints = if (OrganizeGoal.TAGS_DIFFICULTY in goals && item.knowledgePoints.isNotEmpty()) {
                    item.knowledgePoints
                } else q.knowledgePoints
                val difficulty = if (OrganizeGoal.TAGS_DIFFICULTY in goals && item.difficulty.isNotBlank()) {
                    item.difficulty
                } else q.difficulty
                originalIndex to q.copy(
                    chapterId = chapterId,
                    category = category,
                    knowledgePoints = knowledgePoints,
                    difficulty = difficulty
                )
            }

        val orderedQuestions = if (OrganizeGoal.REORDER in goals) {
            reorderPreservingMatchingGroups(updated, byId)
        } else {
            updated.map { it.second }
        }

        val usedChapterIds = orderedQuestions.map { it.chapterId }.filter { it.isNotBlank() }.toSet()
        val finalChapters = if (OrganizeGoal.CHAPTERS in goals) {
            newChapters.filter { it.id in usedChapterIds || it.id in bank.chapters.map { c -> c.id } }
        } else bank.chapters

        return bank.copy(
            questions = orderedQuestions,
            chapters = finalChapters
        )
    }

    private fun reorderPreservingMatchingGroups(
        indexed: List<Pair<Int, Question>>,
        byId: Map<String, QuestionOrganizeItem>
    ): List<Question> {
        data class ReorderUnit(val sortKey: Int, val firstOriginalIndex: Int, val questions: List<Question>)

        val units = mutableListOf<ReorderUnit>()
        val emittedGroups = mutableSetOf<String>()
        val groupMembers = indexed.filter { it.second.isMatching }.groupBy { it.second.matchingGroupId }

        for ((origIdx, q) in indexed) {
            if (q.isMatching) {
                if (emittedGroups.add(q.matchingGroupId)) {
                    val members = groupMembers[q.matchingGroupId].orEmpty().sortedBy { it.first }
                    val minOrder = members.minOf { (_, m) -> byId[m.id]?.orderIndex ?: (origIdx + 1) }
                    units += ReorderUnit(minOrder, members.first().first, members.map { it.second })
                }
            } else {
                val order = byId[q.id]?.orderIndex ?: (origIdx + 1)
                units += ReorderUnit(order, origIdx, listOf(q))
            }
        }
        return units
            .sortedWith(compareBy<ReorderUnit> { it.sortKey }.thenBy { it.firstOriginalIndex })
            .flatMap { it.questions }
    }

    private fun normalizeDifficulty(raw: String): String = when (raw.trim().lowercase()) {
        "easy", "简单", "基础", "1" -> "简单"
        "medium", "中等", "常规", "2" -> "中等"
        "hard", "困难", "较难", "拔高", "3" -> "困难"
        else -> ""
    }

    private fun buildSystemPrompt(
        goals: Set<OrganizeGoal>,
        overrides: Map<PromptTask, String>?
    ): String {
        val rules = """
你是 Shiroha Quiz+ 的题库整理与排序助手。
严格要求：
1. 只返回纯 JSON 对象，不要 Markdown 代码块，不要额外解释。
2. 禁止修改原题干、选项或答案；只给出章节归类、知识点标签、难度、建议顺序号和重复题分组。
3. 必须原样使用输入里的 id 作为 questionId，不要编造不存在的 id。
4. 同一 matchingGroupId 的 B 型题必须保持相邻的 orderIndex。
5. difficulty 只允许 "简单"、"中等"、"困难" 或 ""。
6. 当前启用目标：${goals.joinToString("、") { it.label }}。
7. 返回 JSON 结构：
{
  "summary": "简短总结",
  "items": [
    {
      "questionId": "原id",
      "suggestedChapter": "章节名（未启用分章可留空）",
      "knowledgePoints": ["知识点1", "知识点2"],
      "difficulty": "简单/中等/困难",
      "orderIndex": 1
    }
  ],
  "duplicateGroups": [
    {
      "questionIds": ["id1", "id2"],
      "reason": "重复原因"
    }
  ],
  "notes": []
}
""".trim()
        return if (overrides != null) {
            PromptTask.ORGANIZE.compose(rules, overrides)
        } else {
            PromptTask.ORGANIZE.compose(rules)
        }
    }
}
