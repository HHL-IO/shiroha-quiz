package com.yiqiu.shirohaquiz.ai.picker

import com.yiqiu.shirohaquiz.ai.PromptTask
import com.yiqiu.shirohaquiz.ai.ShirohaAiClient
import com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessDiagnosisReport
import com.yiqiu.shirohaquiz.importer.model.OptionPictures
import com.yiqiu.shirohaquiz.state.PracticeQuestionSource
import com.yiqiu.shirohaquiz.state.WrongQuestionEntry
import com.yiqiu.shirohaquiz.state.WrongStatus
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil

internal data class AiPickGroupSummary(
    val name: String,
    val count: Int
)

internal data class AiPickResult(
    val summary: String,
    val orderedKeys: List<String>,
    val groups: List<AiPickGroupSummary> = emptyList()
)

internal data class ParsedBatchGroup(
    val name: String,
    val tier: Int,
    val keys: List<String>
)

internal data class ParsedBatchResult(
    val summary: String,
    val isFilter: Boolean,
    val groups: List<ParsedBatchGroup>
)

internal object AiQuestionPicker {
    const val BATCH_SIZE = 80
    const val MAX_TOTAL_CANDIDATES = 400
    private const val MAX_STEM_CHARS = 55
    private val FILTER_KEYWORDS = listOf("只选", "仅选", "只要", "筛选", "过滤", "仅看", "有关", "相关")

    fun keyOf(source: PracticeQuestionSource): String = "${source.bankId}#${source.question.id}"

    suspend fun pickQuestions(
        candidates: List<PracticeQuestionSource>,
        wrongEntriesByKey: Map<String, WrongQuestionEntry>,
        practicedByBank: Map<String, Set<String>>,
        instruction: String,
        desiredCount: Int?,
        diagnosisReport: WeaknessDiagnosisReport?,
        isWrongBook: Boolean,
        apiBaseUrl: String,
        apiKey: String,
        modelName: String,
        timeoutSeconds: Int,
        promptOverrides: Map<PromptTask, String>? = null,
        onProgress: (batchIndex: Int, totalBatches: Int) -> Unit = { _, _ -> },
        requestJson: suspend (systemPrompt: String, userPayload: String) -> JSONObject = { sys, usr ->
            ShirohaAiClient.requestStructuredJson(apiBaseUrl, apiKey, modelName, sys, usr, timeoutSeconds)
        }
    ): AiPickResult {
        require(candidates.isNotEmpty()) { "当前范围内暂无可供选择的候选题目。" }
        val effectiveInstruction = instruction.trim().ifBlank {
            if (diagnosisReport != null) "结合错题诊断报告按薄弱优先级与由浅入深顺序选题排序"
            else "按由浅入深与知识点聚合顺序整理题序"
        }
        val cappedAll = selectPayloadCandidates(candidates, wrongEntriesByKey, practicedByBank, isWrongBook)
        val batches = cappedAll.chunked(BATCH_SIZE)
        val totalBatches = batches.size
        val selectAll = desiredCount == null || desiredCount <= 0

        val rules = """
你是 Shiroha Quiz+ 的「AI 智能选题与排序」助手。
严格要求：
1. 只返回纯 JSON 对象，不要 Markdown 代码块，不要额外解释。
2. 只做临时选题与排序，绝不修改题干、选项或答案。
3. groups[].ids 中的每一项必须使用输入 candidates[].id 的整数短序号（1..N），禁止编造不存在的序号，禁止重复。
4. tier 为 1..5 的整数（1 = 最优先 / 最先刷，5 = 最后刷）。
5. 当 selectAll=true 且用户要求排序、归类、由浅入深或结合诊断报告排优先级（未明确要求只筛某个子集）时，必须设置 "isFilter": false，并把当前批次 1..N 的每一道候选序号全部放进 groups 中，不要只挑诊断报告里提到的题目，也不要遗漏任何一题！
6. 只有当用户明确要求仅筛选特定主题/章节/题型时（例如"只选 TCP 相关的题"），才设置 "isFilter": true 并只返回匹配的序号。
7. 若提供了 batchQuota，请优先挑选最符合要求的约 batchQuota 道题并按 tier 排序。
8. 返回 JSON 结构：
{
  "summary": "简短说明选题与排序思路（1-2句）",
  "isFilter": false,
  "groups": [
    {"name": "分组/难度或考点名称", "tier": 1, "ids": [1, 5, 9]}
  ]
}
""".trim()
        val systemPrompt = if (promptOverrides != null) {
            PromptTask.SMART_PICK.compose(rules, promptOverrides)
        } else {
            PromptTask.SMART_PICK.compose(rules)
        }

        val allBatchGroups = mutableListOf<ParsedBatchGroup>()
        val summaries = mutableListOf<String>()

        batches.forEachIndexed { batchIdx, batch ->
            onProgress(batchIdx + 1, totalBatches)
            val idToKey = HashMap<Int, String>(batch.size)
            val keyToId = HashMap<String, Int>(batch.size)
            batch.forEachIndexed { idx, src ->
                val shortId = idx + 1
                val key = keyOf(src)
                idToKey[shortId] = key
                keyToId[key] = shortId
            }
            val validKeys = keyToId.keys
            val batchQuota = if (!selectAll && desiredCount != null) {
                (ceil(desiredCount.toDouble() / totalBatches).toInt() + 5).coerceAtMost(batch.size)
            } else null

            val payload = buildBatchPayload(
                batch = batch,
                keyToId = keyToId,
                batchIndex = batchIdx + 1,
                totalBatches = totalBatches,
                wrongEntriesByKey = wrongEntriesByKey,
                practicedByBank = practicedByBank,
                instruction = effectiveInstruction,
                selectAll = selectAll,
                batchQuota = batchQuota,
                diagnosisReport = diagnosisReport,
                isWrongBook = isWrongBook
            )

            val response = requestJson(systemPrompt, payload.toString())
            val parsed = parseBatchResult(
                root = response,
                idToKey = idToKey,
                validKeys = validKeys,
                orderedBatchKeys = batch.map(::keyOf),
                selectAll = selectAll,
                instruction = effectiveInstruction
            )
            if (parsed.summary.isNotBlank()) summaries += parsed.summary
            allBatchGroups += parsed.groups
        }

        // Global merge by (tier, normalizedName) sorted by tier ascending
        val mergedBuckets = linkedMapOf<Pair<Int, String>, MutableList<String>>()
        val bucketDisplayNames = linkedMapOf<Pair<Int, String>, String>()
        allBatchGroups
            .sortedBy { it.tier }
            .forEach { g ->
                val cleanName = g.name.ifBlank { "推荐顺序" }
                val bucketKey = g.tier to cleanName.lowercase()
                bucketDisplayNames.putIfAbsent(bucketKey, cleanName)
                mergedBuckets.getOrPut(bucketKey) { mutableListOf() }.addAll(g.keys)
            }

        val orderedKeys = mutableListOf<String>()
        val seenKeys = mutableSetOf<String>()
        val finalGroups = mutableListOf<AiPickGroupSummary>()
        val capLimit = if (!selectAll) desiredCount else null

        for ((bucketKey, rawKeys) in mergedBuckets) {
            if (capLimit != null && orderedKeys.size >= capLimit) break
            var addedForGroup = 0
            for (k in rawKeys) {
                if (capLimit != null && orderedKeys.size >= capLimit) break
                if (seenKeys.add(k)) {
                    orderedKeys += k
                    addedForGroup++
                }
            }
            if (addedForGroup > 0) {
                finalGroups += AiPickGroupSummary(
                    name = bucketDisplayNames[bucketKey] ?: "推荐顺序",
                    count = addedForGroup
                )
            }
        }

        require(orderedKeys.isNotEmpty()) { "AI 返回的选题结果为空或未匹配到候选题目，请调整要求后重试。" }
        val baseSummary = summaries.firstOrNull().orEmpty().ifBlank {
            "已按你的要求筛选并排序 ${orderedKeys.size} 道题目。"
        }
        val finalSummary = if (totalBatches > 1) {
            "$baseSummary（已分 $totalBatches 批分析并全局归并）"
        } else baseSummary

        return AiPickResult(
            summary = finalSummary,
            orderedKeys = orderedKeys,
            groups = finalGroups
        )
    }

    internal fun buildBatchPayload(
        batch: List<PracticeQuestionSource>,
        keyToId: Map<String, Int>,
        batchIndex: Int,
        totalBatches: Int,
        wrongEntriesByKey: Map<String, WrongQuestionEntry>,
        practicedByBank: Map<String, Set<String>>,
        instruction: String,
        selectAll: Boolean,
        batchQuota: Int?,
        diagnosisReport: WeaknessDiagnosisReport?,
        isWrongBook: Boolean
    ): JSONObject {
        val root = JSONObject()
            .put("mode", if (isWrongBook) "wrong_book" else "practice")
            .put("instruction", instruction)
            .put("batchIndex", batchIndex)
            .put("totalBatches", totalBatches)
            .put("selectAll", selectAll)
        if (batchQuota != null && batchQuota > 0) {
            root.put("batchQuota", batchQuota)
        }
        if (diagnosisReport != null) {
            root.put(
                "weaknessDiagnosis",
                JSONObject()
                    .put("scopeLabel", diagnosisReport.scopeLabel)
                    .put("overallSummary", diagnosisReport.overallSummary)
                    .put(
                        "weakAreas",
                        JSONArray().apply {
                            diagnosisReport.weakAreas.forEach { area ->
                                val localIds = area.questionKeys.mapNotNull(keyToId::get)
                                put(
                                    JSONObject()
                                        .put("topic", area.topic)
                                        .put("severity", area.severity)
                                        .put("errorPattern", area.errorPattern)
                                        .put("ids", JSONArray(localIds))
                                )
                            }
                        }
                    )
                    .put("studyPlan", JSONArray(diagnosisReport.studyPlan))
            )
        }
        root.put(
            "candidates",
            JSONArray().apply {
                batch.forEach { src ->
                    val key = keyOf(src)
                    val shortId = keyToId[key] ?: return@forEach
                    val wrong = wrongEntriesByKey[key]
                    val seen = src.question.id in practicedByBank[src.bankId].orEmpty()
                    val stem = OptionPictures.plain(src.question.question)
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .take(MAX_STEM_CHARS)
                    put(
                        JSONObject()
                            .put("id", shortId)
                            .put("type", src.question.wireType)
                            .put("chapter", src.question.importChapterTitle.ifBlank { src.question.category })
                            .put("difficulty", src.question.difficulty)
                            .put("knowledgePoints", JSONArray(src.question.knowledgePoints.take(4)))
                            .put("wrongCount", wrong?.wrongCount ?: 0)
                            .put("seen", seen)
                            .put("stem", stem)
                    )
                }
            }
        )
        return root
    }

    internal fun parseBatchResult(
        root: JSONObject,
        idToKey: Map<Int, String>,
        validKeys: Set<String>,
        orderedBatchKeys: List<String>,
        selectAll: Boolean,
        instruction: String
    ): ParsedBatchResult {
        val likelyFilter = FILTER_KEYWORDS.any { it in instruction }
        val isFilter = if (root.has("isFilter")) {
            root.optBoolean("isFilter", false)
        } else {
            !selectAll || likelyFilter
        }
        val parsedGroups = mutableListOf<ParsedBatchGroup>()
        val usedKeys = mutableSetOf<String>()

        fun resolveItem(raw: Any?): String? {
            return when (raw) {
                is Number -> idToKey[raw.toInt()]
                is String -> {
                    val trimmed = raw.trim()
                    trimmed.toIntOrNull()?.let(idToKey::get)
                        ?: trimmed.takeIf { it in validKeys }
                }
                else -> null
            }
        }

        val groupsArr = root.optJSONArray("groups")
        if (groupsArr != null && groupsArr.length() > 0) {
            for (i in 0 until groupsArr.length()) {
                val obj = groupsArr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim().ifBlank { "分组 ${i + 1}" }
                val tier = obj.optInt("tier", i + 1).coerceIn(1, 10)
                val idsArr = obj.optJSONArray("ids") ?: obj.optJSONArray("questionIds") ?: obj.optJSONArray("questionKeys") ?: continue
                val keys = mutableListOf<String>()
                for (j in 0 until idsArr.length()) {
                    val resolved = resolveItem(idsArr.opt(j)) ?: continue
                    if (usedKeys.add(resolved)) {
                        keys += resolved
                    }
                }
                if (keys.isNotEmpty()) {
                    parsedGroups += ParsedBatchGroup(name = name, tier = tier, keys = keys)
                }
            }
        } else {
            val flatArr = root.optJSONArray("questionIds")
                ?: root.optJSONArray("ids")
                ?: root.optJSONArray("questionKeys")
                ?: root.optJSONArray("keys")
                ?: JSONArray()
            val keys = mutableListOf<String>()
            for (i in 0 until flatArr.length()) {
                val resolved = resolveItem(flatArr.opt(i)) ?: continue
                if (usedKeys.add(resolved)) {
                    keys += resolved
                }
            }
            if (keys.isNotEmpty()) {
                parsedGroups += ParsedBatchGroup(name = "推荐顺序", tier = 1, keys = keys)
            }
        }

        // Zero-drop completeness safeguard when sorting all candidates without explicit filtering
        if (selectAll && !isFilter) {
            val missing = orderedBatchKeys.filter { it !in usedKeys }
            if (missing.isNotEmpty()) {
                parsedGroups += ParsedBatchGroup(name = "其余候选题目", tier = 99, keys = missing)
            }
        }

        return ParsedBatchResult(
            summary = root.optString("summary").trim(),
            isFilter = isFilter,
            groups = parsedGroups
        )
    }

    internal fun parsePickResult(
        root: JSONObject,
        validKeys: Set<String>,
        maxCount: Int?
    ): AiPickResult {
        val arr = root.optJSONArray("questionKeys") ?: root.optJSONArray("keys") ?: JSONArray()
        val ordered = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val key = arr.optString(i).trim()
            if (key in validKeys && seen.add(key)) {
                ordered += key
                if (maxCount != null && maxCount > 0 && ordered.size >= maxCount) break
            }
        }
        require(ordered.isNotEmpty()) { "AI 返回的选题结果为空或未匹配到候选题目，请调整要求后重试。" }
        val summary = root.optString("summary").trim().ifBlank {
            "已按你的要求筛选并排序 ${ordered.size} 道题目。"
        }
        return AiPickResult(summary = summary, orderedKeys = ordered)
    }

    private fun selectPayloadCandidates(
        candidates: List<PracticeQuestionSource>,
        wrongEntriesByKey: Map<String, WrongQuestionEntry>,
        practicedByBank: Map<String, Set<String>>,
        isWrongBook: Boolean
    ): List<PracticeQuestionSource> {
        val unique = candidates.distinctBy(::keyOf)
        if (unique.size <= MAX_TOTAL_CANDIDATES) return unique
        if (isWrongBook) {
            return unique.sortedWith(
                compareByDescending<PracticeQuestionSource> {
                    val w = wrongEntriesByKey[keyOf(it)]
                    if (w != null && w.status != WrongStatus.MASTERED.label) 1 else 0
                }.thenByDescending { wrongEntriesByKey[keyOf(it)]?.wrongCount ?: 0 }
            ).take(MAX_TOTAL_CANDIDATES)
        }
        val (unseen, seen) = unique.partition { it.question.id !in practicedByBank[it.bankId].orEmpty() }
        val (seenWrong, seenNormal) = seen.partition { keyOf(it) in wrongEntriesByKey }
        return (unseen + seenWrong + seenNormal).take(MAX_TOTAL_CANDIDATES)
    }
}
