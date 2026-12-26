package com.yiqiu.shirohaquiz.ai

import com.yiqiu.shirohaquiz.ai.diagnosis.WeakAreaItem
import com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessDiagnosisReport
import com.yiqiu.shirohaquiz.ai.picker.AiQuestionPicker
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.PracticeQuestionSource
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiQuestionPickerTest {
    private fun sampleSource(bankId: String, qId: String, stem: String) = PracticeQuestionSource(
        bankId = bankId,
        bankName = "操作系统",
        groupName = "默认",
        question = Question(
            id = qId,
            type = QuestionType.SINGLE,
            question = stem,
            options = listOf(Option("A", "a"), Option("B", "b")),
            answer = listOf("A")
        )
    )

    @Test
    fun parsePickResult_preservesOrderFiltersInvalidDeduplicatesAndCaps() {
        val root = JSONObject()
            .put("summary", "按由易到难排序")
            .put("questionKeys", JSONArray(listOf("b1#q3", "fake#99", "b1#q1", "b1#q3", "b1#q2")))
        val valid = setOf("b1#q1", "b1#q2", "b1#q3")
        val res = AiQuestionPicker.parsePickResult(root, valid, maxCount = 2)
        assertEquals("按由易到难排序", res.summary)
        assertEquals(listOf("b1#q3", "b1#q1"), res.orderedKeys)
    }

    @Test
    fun pickQuestions_includesDiagnosisReportInPayloadWithoutMutatingSources() = runTest {
        val candidates = listOf(
            sampleSource("b1", "q1", "什么是进程？"),
            sampleSource("b1", "q2", "死锁的四个必要条件是什么？")
        )
        val report = WeaknessDiagnosisReport(
            scopeLabel = "操作系统",
            analyzedCount = 2,
            overallSummary = "死锁模块失分较多",
            weakAreas = listOf(WeakAreaItem("死锁", "高", "概念混淆", "重点复习", listOf("b1#q2"))),
            studyPlan = listOf("先复习死锁"),
            scopeKey = "bank:b1",
            bankIds = listOf("b1")
        )
        var capturedPayload = ""
        val result = AiQuestionPicker.pickQuestions(
            candidates = candidates,
            wrongEntriesByKey = emptyMap(),
            practicedByBank = emptyMap(),
            instruction = "",
            desiredCount = 2,
            diagnosisReport = report,
            isWrongBook = true,
            apiBaseUrl = "https://example.com",
            apiKey = "sk-test",
            modelName = "m",
            timeoutSeconds = 30,
            promptOverrides = emptyMap(),
            requestJson = { _, usr ->
                capturedPayload = usr
                JSONObject()
                    .put("summary", "优先死锁")
                    .put("questionKeys", JSONArray(listOf(2, 1)))
            }
        )
        assertTrue(capturedPayload.contains("weaknessDiagnosis"))
        assertTrue(capturedPayload.contains("死锁模块失分较多"))
        assertEquals(listOf("b1#q2", "b1#q1"), result.orderedKeys)
        assertEquals(listOf("q1", "q2"), candidates.map { it.question.id })
    }

    @Test
    fun pickQuestions_fullSortAcrossMultipleBatchesPreservesAll158AndMergesTiers() = runTest {
        val candidates = (1..158).map { idx -> sampleSource("net", "q$idx", "网络题 $idx") }
        val progressLog = mutableListOf<Pair<Int, Int>>()
        var callCount = 0
        val result = AiQuestionPicker.pickQuestions(
            candidates = candidates,
            wrongEntriesByKey = emptyMap(),
            practicedByBank = emptyMap(),
            instruction = "结合诊断报告从简单到难排序",
            desiredCount = null,
            diagnosisReport = null,
            isWrongBook = true,
            apiBaseUrl = "https://example.com",
            apiKey = "sk-test",
            modelName = "m",
            timeoutSeconds = 30,
            promptOverrides = emptyMap(),
            onProgress = { cur, tot -> progressLog += cur to tot },
            requestJson = { _, usr ->
                callCount++
                val payload = JSONObject(usr)
                val size = payload.getJSONArray("candidates").length()
                // Intentionally omit last 3 IDs in each batch to verify completeness safeguard
                val tier1 = JSONArray().apply { for (i in 1..5) put(i) }
                val tier2 = JSONArray().apply { for (i in 6..(size - 3)) put(i) }
                JSONObject()
                    .put("summary", "按优先级分组排序")
                    .put("isFilter", false)
                    .put(
                        "groups",
                        JSONArray()
                            .put(JSONObject().put("name", "高优先").put("tier", 1).put("ids", tier1))
                            .put(JSONObject().put("name", "常规").put("tier", 2).put("ids", tier2))
                    )
            }
        )
        assertEquals(2, callCount)
        assertEquals(listOf(1 to 2, 2 to 2), progressLog)
        assertEquals(158, result.orderedKeys.size)
        assertEquals(158, result.orderedKeys.toSet().size)
        // First 10 items must be tier 1 from both batches (1..5 and 81..85)
        val first10 = result.orderedKeys.take(10).toSet()
        assertEquals((1..5).map { "net#q$it" }.toSet() + (81..85).map { "net#q$it" }.toSet(), first10)
        // Omitted 6 items must appear at the very end
        val last6 = result.orderedKeys.takeLast(6).toSet()
        assertEquals(setOf("net#q78", "net#q79", "net#q80", "net#q156", "net#q157", "net#q158"), last6)
    }

    @Test
    fun pickQuestions_filterModeAcrossMultipleBatchesReturnsOnlyMatchedAcrossAllBatches() = runTest {
        val candidates = (1..158).map { idx -> sampleSource("net", "q$idx", "网络题 $idx") }
        val result = AiQuestionPicker.pickQuestions(
            candidates = candidates,
            wrongEntriesByKey = emptyMap(),
            practicedByBank = emptyMap(),
            instruction = "只选 TCP 相关的题",
            desiredCount = null,
            diagnosisReport = null,
            isWrongBook = true,
            apiBaseUrl = "https://example.com",
            apiKey = "sk-test",
            modelName = "m",
            timeoutSeconds = 30,
            promptOverrides = emptyMap(),
            requestJson = { _, usr ->
                val batchIdx = JSONObject(usr).getInt("batchIndex")
                val ids = if (batchIdx == 1) JSONArray(listOf(2, 4)) else JSONArray(listOf(70, 75))
                JSONObject()
                    .put("summary", "仅保留 TCP 题")
                    .put("isFilter", true)
                    .put("groups", JSONArray().put(JSONObject().put("name", "TCP").put("tier", 1).put("ids", ids)))
            }
        )
        // Batch 1: 2 -> q2, 4 -> q4; Batch 2 (offset 80): 70 -> q150, 75 -> q155
        assertEquals(listOf("net#q2", "net#q4", "net#q150", "net#q155"), result.orderedKeys)
    }
}
