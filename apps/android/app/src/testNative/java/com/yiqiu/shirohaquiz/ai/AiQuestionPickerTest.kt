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
                    .put("questionKeys", JSONArray(listOf("b1#q2", "b1#q1")))
            }
        )
        assertTrue(capturedPayload.contains("weaknessDiagnosis"))
        assertTrue(capturedPayload.contains("死锁模块失分较多"))
        assertEquals(listOf("b1#q2", "b1#q1"), result.orderedKeys)
        assertEquals(listOf("q1", "q2"), candidates.map { it.question.id })
    }
}
