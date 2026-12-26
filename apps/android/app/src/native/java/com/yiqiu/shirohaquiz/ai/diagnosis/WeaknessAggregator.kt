package com.yiqiu.shirohaquiz.ai.diagnosis

import com.yiqiu.shirohaquiz.ai.PromptTask
import com.yiqiu.shirohaquiz.ai.ShirohaAiClient
import com.yiqiu.shirohaquiz.importer.model.OptionPictures
import com.yiqiu.shirohaquiz.state.QuizBank
import com.yiqiu.shirohaquiz.state.StudyRecord
import com.yiqiu.shirohaquiz.state.WrongQuestionEntry
import com.yiqiu.shirohaquiz.state.WrongStatus
import com.yiqiu.shirohaquiz.state.repeatResults
import com.yiqiu.shirohaquiz.state.studySessions
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class WeaknessQuestionItem(
    val key: String, // "bankId#questionId"
    val bankId: String,
    val bankName: String,
    val questionId: String,
    val stemPreview: String,
    val type: String,
    val chapter: String,
    val knowledgePoints: List<String>,
    val wrongCount: Int,
    val rightCount: Int,
    val streakCorrect: Int,
    val status: String,
    val avgElapsedMs: Long?,
    val repeatMissCount: Int,
    val noteReasons: List<String>,
    val noteText: String,
    val riskScore: Int
)

internal data class WeaknessSnapshot(
    val scopeLabel: String,
    val totalWrong: Int,
    val unmasteredCount: Int,
    val repeatMissTotal: Int,
    val withNotesCount: Int,
    val rankedItems: List<WeaknessQuestionItem>,
    val chapterDistribution: Map<String, Int>,
    val scopeKey: String = "",
    val bankIds: List<String> = emptyList()
) {
    fun toPayloadJson(): JSONObject = JSONObject()
        .put("scope", scopeLabel)
        .put("totalWrong", totalWrong)
        .put("unmasteredCount", unmasteredCount)
        .put("repeatMissTotal", repeatMissTotal)
        .put("withNotesCount", withNotesCount)
        .put(
            "chapterDistribution",
            JSONObject().apply {
                chapterDistribution.entries.sortedByDescending { it.value }.take(15).forEach { (k, v) ->
                    put(k, v)
                }
            }
        )
        .put(
            "questions",
            JSONArray().apply {
                rankedItems.forEach { item ->
                    put(
                        JSONObject()
                            .put("key", item.key)
                            .put("bank", item.bankName)
                            .put("type", item.type)
                            .put("chapter", item.chapter)
                            .put("knowledgePoints", JSONArray(item.knowledgePoints))
                            .put("stem", item.stemPreview)
                            .put("wrongCount", item.wrongCount)
                            .put("rightCount", item.rightCount)
                            .put("streakCorrect", item.streakCorrect)
                            .put("status", item.status)
                            .put("avgElapsedSec", item.avgElapsedMs?.let { "%.1f".format(it / 1000.0) })
                            .put("repeatMissCount", item.repeatMissCount)
                            .put("noteReasons", JSONArray(item.noteReasons))
                            .put("note", item.noteText)
                    )
                }
            }
        )
}

internal data class WeakAreaItem(
    val topic: String,
    val severity: String, // "高" / "中" / "低"
    val errorPattern: String,
    val advice: String,
    val questionKeys: List<String>
)

internal data class WeaknessDiagnosisReport(
    val id: String = UUID.randomUUID().toString(),
    val createdAt: Long = System.currentTimeMillis(),
    val scopeLabel: String,
    val analyzedCount: Int,
    val overallSummary: String,
    val weakAreas: List<WeakAreaItem>,
    val studyPlan: List<String>,
    val scopeKey: String = "",
    val bankIds: List<String> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("createdAt", createdAt)
        .put("scopeLabel", scopeLabel)
        .put("scopeKey", scopeKey)
        .put("bankIds", JSONArray(bankIds))
        .put("analyzedCount", analyzedCount)
        .put("overallSummary", overallSummary)
        .put(
            "weakAreas",
            JSONArray().apply {
                weakAreas.forEach { area ->
                    put(
                        JSONObject()
                            .put("topic", area.topic)
                            .put("severity", area.severity)
                            .put("errorPattern", area.errorPattern)
                            .put("advice", area.advice)
                            .put("questionKeys", JSONArray(area.questionKeys))
                    )
                }
            }
        )
        .put("studyPlan", JSONArray(studyPlan))

    companion object {
        fun fromJson(obj: JSONObject): WeaknessDiagnosisReport? = runCatching {
            val areasArr = obj.optJSONArray("weakAreas") ?: JSONArray()
            val areas = buildList {
                for (i in 0 until areasArr.length()) {
                    val a = areasArr.optJSONObject(i) ?: continue
                    val keysArr = a.optJSONArray("questionKeys") ?: JSONArray()
                    add(
                        WeakAreaItem(
                            topic = a.optString("topic").trim(),
                            severity = normalizeSeverity(a.optString("severity")),
                            errorPattern = a.optString("errorPattern").trim(),
                            advice = a.optString("advice").trim(),
                            questionKeys = (0 until keysArr.length()).map { keysArr.optString(it).trim() }.filter { it.isNotBlank() }
                        )
                    )
                }
            }
            val planArr = obj.optJSONArray("studyPlan") ?: JSONArray()
            val plan = (0 until planArr.length()).map { planArr.optString(it).trim() }.filter { it.isNotBlank() }
            val bankIdsArr = obj.optJSONArray("bankIds") ?: JSONArray()
            val parsedBankIds = (0 until bankIdsArr.length()).map { bankIdsArr.optString(it).trim() }.filter { it.isNotBlank() }
            WeaknessDiagnosisReport(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                scopeLabel = obj.optString("scopeLabel"),
                analyzedCount = obj.optInt("analyzedCount", 0),
                overallSummary = obj.optString("overallSummary"),
                weakAreas = areas,
                studyPlan = plan,
                scopeKey = obj.optString("scopeKey").trim(),
                bankIds = parsedBankIds
            )
        }.getOrNull()
    }
}

private fun normalizeSeverity(raw: String): String = when (raw.trim().lowercase()) {
    "high", "高", "严重", "优先" -> "高"
    "low", "低", "轻度" -> "低"
    else -> "中"
}

internal object WeaknessAggregator {
    private const val MAX_QUESTIONS_FOR_AI = 40
    private const val MAX_STEM_CHARS = 120
    private const val MAX_NOTE_CHARS = 80

    fun keyOf(bankId: String, questionId: String): String = "$bankId#$questionId"

    fun buildSnapshot(
        scopeLabel: String,
        banks: List<QuizBank>,
        wrongBook: List<WrongQuestionEntry>,
        records: List<StudyRecord>,
        scopeKey: String = ""
    ): WeaknessSnapshot {
        val bankMap = banks.associateBy { it.id }
        val bankIds = bankMap.keys
        val scopedWrong = wrongBook.filter { it.bankId in bankIds }
        val sessions = studySessions(records, bankIds, null, all = false)
        val attempts = sessions.flatMap { it.answers }
        val elapsedByKey = attempts
            .filter { it.ms != null }
            .groupBy { keyOf(it.key.first, it.key.second) }
            .mapValues { (_, list) -> list.mapNotNull { it.ms }.average().toLong() }
        val repeatMissByKey = attempts
            .repeatResults()
            .filter { !it.result.correct }
            .groupingBy { keyOf(it.key.first, it.key.second) }
            .eachCount()

        val chapterCounts = mutableMapOf<String, Int>()
        var withNotes = 0
        val items = scopedWrong.map { entry ->
            val bank = bankMap[entry.bankId]
            val currentQuestion = bank?.questions?.firstOrNull { it.id == entry.question.id } ?: entry.question
            val chapterTitle = bank?.chapters?.firstOrNull { it.id == currentQuestion.chapterId }?.title
                ?: currentQuestion.importChapterTitle.ifBlank { currentQuestion.category }
                .ifBlank { "未分章节" }
            chapterCounts[chapterTitle] = (chapterCounts[chapterTitle] ?: 0) + 1
            val note = bank?.studyNotes?.get(entry.question.id)
            if (note != null && !note.empty) withNotes++
            val key = keyOf(entry.bankId, entry.question.id)
            val repeatMiss = repeatMissByKey[key] ?: 0
            val unmasteredBonus = if (entry.status != WrongStatus.MASTERED.label) 3 else 0
            val noteBonus = if (note != null && !note.empty) 1 else 0
            val riskScore = entry.wrongCount * 3 + repeatMiss * 4 + unmasteredBonus + noteBonus - entry.streakCorrectCount
            val stem = OptionPictures.plain(currentQuestion.question)
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(MAX_STEM_CHARS)

            WeaknessQuestionItem(
                key = key,
                bankId = entry.bankId,
                bankName = entry.bankName,
                questionId = entry.question.id,
                stemPreview = stem,
                type = currentQuestion.wireType,
                chapter = chapterTitle,
                knowledgePoints = currentQuestion.knowledgePoints.take(4),
                wrongCount = entry.wrongCount,
                rightCount = entry.rightCount,
                streakCorrect = entry.streakCorrectCount,
                status = entry.status,
                avgElapsedMs = elapsedByKey[key],
                repeatMissCount = repeatMiss,
                noteReasons = note?.reasons?.toList()?.take(4).orEmpty(),
                noteText = note?.text?.replace(Regex("\\s+"), " ")?.trim()?.take(MAX_NOTE_CHARS).orEmpty(),
                riskScore = riskScore
            )
        }

        val ranked = items
            .sortedWith(compareByDescending<WeaknessQuestionItem> { it.riskScore }.thenByDescending { it.wrongCount })
            .take(MAX_QUESTIONS_FOR_AI)

        return WeaknessSnapshot(
            scopeLabel = scopeLabel,
            totalWrong = scopedWrong.size,
            unmasteredCount = scopedWrong.count { it.status != WrongStatus.MASTERED.label },
            repeatMissTotal = repeatMissByKey.values.sum(),
            withNotesCount = withNotes,
            rankedItems = ranked,
            chapterDistribution = chapterCounts,
            scopeKey = scopeKey,
            bankIds = banks.map { it.id }
        )
    }

    suspend fun diagnoseWeaknesses(
        snapshot: WeaknessSnapshot,
        apiBaseUrl: String,
        apiKey: String,
        modelName: String,
        timeoutSeconds: Int,
        promptOverrides: Map<PromptTask, String>? = null,
        requestJson: suspend (systemPrompt: String, userPayload: String) -> JSONObject = { sys, usr ->
            ShirohaAiClient.requestStructuredJson(apiBaseUrl, apiKey, modelName, sys, usr, timeoutSeconds)
        }
    ): WeaknessDiagnosisReport {
        require(snapshot.rankedItems.isNotEmpty()) { "当前范围内暂无错题可供诊断。" }
        val validKeys = snapshot.rankedItems.map { it.key }.toSet()
        val rules = """
你是 Shiroha Quiz+ 的学习薄弱点诊断助手。
严格要求：
1. 只返回纯 JSON 对象，不要 Markdown 代码块，不要额外解释。
2. questionKeys 必须原样使用输入中的 key 字段，不得编造不存在的 key。
3. severity 仅允许 "高"、"中"、"低"。
4. 返回 JSON 格式：
{
  "overallSummary": "整体薄弱点总结（2-3句）",
  "weakAreas": [
    {
      "topic": "薄弱知识点或章节名称",
      "severity": "高",
      "errorPattern": "典型失分模式（如概念混淆/审题疏漏/计算慢）",
      "advice": "针对性改进建议",
      "questionKeys": ["bankId#questionId"]
    }
  ],
  "studyPlan": ["第一步：...", "第二步：..."]
}
""".trim()
        val systemPrompt = if (promptOverrides != null) {
            PromptTask.DIAGNOSE.compose(rules, promptOverrides)
        } else {
            PromptTask.DIAGNOSE.compose(rules)
        }
        val response = requestJson(systemPrompt, snapshot.toPayloadJson().toString())
        return parseDiagnosisReport(
            root = response,
            scopeLabel = snapshot.scopeLabel,
            analyzedCount = snapshot.rankedItems.size,
            validKeys = validKeys,
            scopeKey = snapshot.scopeKey,
            bankIds = snapshot.bankIds
        )
    }

    internal fun parseDiagnosisReport(
        root: JSONObject,
        scopeLabel: String,
        analyzedCount: Int,
        validKeys: Set<String>,
        scopeKey: String = "",
        bankIds: List<String> = emptyList()
    ): WeaknessDiagnosisReport {
        val areasArr = root.optJSONArray("weakAreas") ?: JSONArray()
        val areas = buildList {
            for (i in 0 until areasArr.length()) {
                val obj = areasArr.optJSONObject(i) ?: continue
                val topic = obj.optString("topic").trim()
                if (topic.isBlank()) continue
                val keysArr = obj.optJSONArray("questionKeys") ?: JSONArray()
                val keys = (0 until keysArr.length())
                    .map { keysArr.optString(it).trim() }
                    .filter { it in validKeys }
                    .distinct()
                add(
                    WeakAreaItem(
                        topic = topic,
                        severity = normalizeSeverity(obj.optString("severity")),
                        errorPattern = obj.optString("errorPattern").trim().ifBlank { "需重点复盘" },
                        advice = obj.optString("advice").trim(),
                        questionKeys = keys
                    )
                )
            }
        }
        val planArr = root.optJSONArray("studyPlan") ?: JSONArray()
        val plan = (0 until planArr.length())
            .map { planArr.optString(it).trim() }
            .filter { it.isNotBlank() }
        return WeaknessDiagnosisReport(
            scopeLabel = scopeLabel,
            analyzedCount = analyzedCount,
            overallSummary = root.optString("overallSummary").trim().ifBlank { "已完成薄弱点诊断，请查看下方重点模块。" },
            weakAreas = areas,
            studyPlan = plan,
            scopeKey = scopeKey,
            bankIds = bankIds
        )
    }
}
