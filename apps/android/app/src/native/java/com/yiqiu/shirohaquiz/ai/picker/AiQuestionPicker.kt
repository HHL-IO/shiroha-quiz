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

internal data class AiPickResult(
    val summary: String,
    val orderedKeys: List<String>
)

internal object AiQuestionPicker {
    const val MAX_CANDIDATES = 120
    private const val MAX_STEM_CHARS = 70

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
        requestJson: suspend (systemPrompt: String, userPayload: String) -> JSONObject = { sys, usr ->
            ShirohaAiClient.requestStructuredJson(apiBaseUrl, apiKey, modelName, sys, usr, timeoutSeconds)
        }
    ): AiPickResult {
        require(candidates.isNotEmpty()) { "当前范围内暂无可供选择的候选题目。" }
        val effectiveInstruction = instruction.trim().ifBlank {
            if (diagnosisReport != null) "结合错题诊断报告按薄弱优先级与由浅入深顺序选题排序"
            else "按由浅入深与知识点聚合顺序整理题序"
        }
        val capped = selectPayloadCandidates(candidates, wrongEntriesByKey, practicedByBank, isWrongBook)
        val validKeys = capped.map(::keyOf).toSet()
        val payload = buildPayload(
            candidates = capped,
            wrongEntriesByKey = wrongEntriesByKey,
            practicedByBank = practicedByBank,
            instruction = effectiveInstruction,
            desiredCount = desiredCount,
            diagnosisReport = diagnosisReport,
            isWrongBook = isWrongBook
        )
        val rules = """
你是 Shiroha Quiz+ 的「AI 智能选题与排序」助手。
严格要求：
1. 只返回纯 JSON 对象，不要 Markdown 代码块，不要额外解释。
2. 只做临时选题与排序，绝不修改题干、选项或答案。
3. questionKeys 中的每一项必须原样来自输入 candidates[].key，禁止编造不存在的 key，禁止重复。
4. 严格遵循用户 instruction 的要求（如从简单到难、按知识点归类、筛选特定考点等）；若提供 weaknessDiagnosis，请充分结合薄弱模块与高风险题优先级。
5. 若 desiredCount 不为空，返回的 questionKeys 数量尽量不超过 desiredCount（且至少 1 题）。
6. 返回 JSON 结构：
{
  "summary": "简短说明选题与排序思路（1-2句）",
  "questionKeys": ["bankId#questionId", "..."]
}
""".trim()
        val systemPrompt = if (promptOverrides != null) {
            PromptTask.SMART_PICK.compose(rules, promptOverrides)
        } else {
            PromptTask.SMART_PICK.compose(rules)
        }
        val response = requestJson(systemPrompt, payload.toString())
        return parsePickResult(response, validKeys, desiredCount)
    }

    internal fun buildPayload(
        candidates: List<PracticeQuestionSource>,
        wrongEntriesByKey: Map<String, WrongQuestionEntry>,
        practicedByBank: Map<String, Set<String>>,
        instruction: String,
        desiredCount: Int?,
        diagnosisReport: WeaknessDiagnosisReport?,
        isWrongBook: Boolean
    ): JSONObject {
        val root = JSONObject()
            .put("mode", if (isWrongBook) "wrong_book" else "practice")
            .put("instruction", instruction)
        if (desiredCount != null && desiredCount > 0) {
            root.put("desiredCount", desiredCount)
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
                                put(
                                    JSONObject()
                                        .put("topic", area.topic)
                                        .put("severity", area.severity)
                                        .put("errorPattern", area.errorPattern)
                                        .put("questionKeys", JSONArray(area.questionKeys))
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
                candidates.forEach { src ->
                    val key = keyOf(src)
                    val wrong = wrongEntriesByKey[key]
                    val seen = src.question.id in practicedByBank[src.bankId].orEmpty()
                    val stem = OptionPictures.plain(src.question.question)
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .take(MAX_STEM_CHARS)
                    put(
                        JSONObject()
                            .put("key", key)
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
        if (unique.size <= MAX_CANDIDATES) return unique
        if (isWrongBook) {
            return unique.sortedWith(
                compareByDescending<PracticeQuestionSource> {
                    val w = wrongEntriesByKey[keyOf(it)]
                    if (w != null && w.status != WrongStatus.MASTERED.label) 1 else 0
                }.thenByDescending { wrongEntriesByKey[keyOf(it)]?.wrongCount ?: 0 }
            ).take(MAX_CANDIDATES)
        }
        val (unseen, seen) = unique.partition { it.question.id !in practicedByBank[it.bankId].orEmpty() }
        val (seenWrong, seenNormal) = seen.partition { keyOf(it) in wrongEntriesByKey }
        return (unseen + seenWrong + seenNormal).take(MAX_CANDIDATES)
    }
}
