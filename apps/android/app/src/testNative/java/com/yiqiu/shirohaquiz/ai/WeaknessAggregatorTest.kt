package com.yiqiu.shirohaquiz.ai

import android.content.Context
import com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessAggregator
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.BankChapter
import com.yiqiu.shirohaquiz.state.QuizBank
import com.yiqiu.shirohaquiz.state.StudyNote
import com.yiqiu.shirohaquiz.state.WeaknessReportStore
import com.yiqiu.shirohaquiz.state.WrongQuestionEntry
import com.yiqiu.shirohaquiz.state.WrongStatus
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeaknessAggregatorTest {
    @Test
    fun buildSnapshot_ranksHighRiskAndIncludesNotes() {
        val q1 = Question(id = "q1", type = QuestionType.SINGLE, question = "低风险题", options = listOf(Option("A", "a")), answer = listOf("A"), chapterId = "c1")
        val q2 = Question(id = "q2", type = QuestionType.SINGLE, question = "高风险题", options = listOf(Option("A", "a")), answer = listOf("A"), chapterId = "c2")
        val bank = QuizBank(
            id = "b1",
            name = "计算机网络",
            questions = listOf(q1, q2),
            chapters = listOf(BankChapter("c1", "物理层"), BankChapter("c2", "网络层")),
            studyNotes = mapOf("q2" to StudyNote(text = "子网掩码算错", reasons = setOf("计算失误")))
        )
        val wrong = listOf(
            WrongQuestionEntry("b1", "计算机网络", q1, listOf("B"), "练习", 100L, wrongCount = 1, streakCorrectCount = 2, status = WrongStatus.MASTERED.label),
            WrongQuestionEntry("b1", "计算机网络", q2, listOf("B"), "考试", 200L, wrongCount = 4, streakCorrectCount = 0, status = WrongStatus.NOT_MASTERED.label)
        )

        val snap = WeaknessAggregator.buildSnapshot("全部题库", listOf(bank), wrong, emptyList())
        assertEquals(2, snap.totalWrong)
        assertEquals(1, snap.unmasteredCount)
        assertEquals(1, snap.withNotesCount)
        assertEquals("b1#q2", snap.rankedItems.first().key)
        assertEquals("网络层", snap.rankedItems.first().chapter)
        assertEquals("子网掩码算错", snap.rankedItems.first().noteText)
    }

    @Test
    fun diagnoseWeaknesses_filtersInvalidKeysAndPersistsHistory() = runTest {
        val q = Question(id = "q1", type = QuestionType.SINGLE, question = "题目", options = listOf(Option("A", "a")), answer = listOf("A"))
        val bank = QuizBank("b1", "测试", listOf(q))
        val wrong = listOf(WrongQuestionEntry("b1", "测试", q, listOf("B"), "练习", 100L, wrongCount = 3, status = WrongStatus.NOT_MASTERED.label))
        val snap = WeaknessAggregator.buildSnapshot("测试", listOf(bank), wrong, emptyList())

        val fakeResponse = JSONObject()
            .put("overallSummary", "基础概念薄弱")
            .put(
                "weakAreas",
                JSONArray().put(
                    JSONObject()
                        .put("topic", "基础概念")
                        .put("severity", "high")
                        .put("errorPattern", "概念混淆")
                        .put("advice", "重读教材")
                        .put("questionKeys", JSONArray(listOf("b1#q1", "fake#id")))
                )
            )
            .put("studyPlan", JSONArray(listOf("先刷薄弱题")))

        val report = WeaknessAggregator.diagnoseWeaknesses(
            snapshot = snap,
            apiBaseUrl = "https://example.com",
            apiKey = "sk-test",
            modelName = "m",
            timeoutSeconds = 30,
            promptOverrides = emptyMap(),
            requestJson = { _, _ -> fakeResponse }
        )
        assertEquals("高", report.weakAreas.single().severity)
        assertEquals(listOf("b1#q1"), report.weakAreas.single().questionKeys)

        val context: Context = RuntimeEnvironment.getApplication()
        val saved = WeaknessReportStore.save(context, report)
        assertEquals(1, saved.size)
        assertTrue(WeaknessReportStore.loadAll(context).any { it.id == report.id })
        val afterDelete = WeaknessReportStore.delete(context, report.id)
        assertTrue(afterDelete.isEmpty())
    }

    @Test
    fun reportStore_matchesScopeKeyAndLegacyLabel() {
        val context: Context = RuntimeEnvironment.getApplication()
        val rBankA = com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessDiagnosisReport(
            id = "r_a",
            createdAt = 200L,
            scopeLabel = "操作系统",
            analyzedCount = 5,
            overallSummary = "OS 报告",
            weakAreas = emptyList(),
            studyPlan = emptyList(),
            scopeKey = "bank:os",
            bankIds = listOf("os")
        )
        val rBankB = com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessDiagnosisReport(
            id = "r_b",
            createdAt = 300L,
            scopeLabel = "计算机网络",
            analyzedCount = 4,
            overallSummary = "Net 报告",
            weakAreas = emptyList(),
            studyPlan = emptyList(),
            scopeKey = "bank:net",
            bankIds = listOf("net")
        )
        val rLegacy = com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessDiagnosisReport(
            id = "r_legacy",
            createdAt = 100L,
            scopeLabel = "数据结构",
            analyzedCount = 3,
            overallSummary = "旧报告",
            weakAreas = emptyList(),
            studyPlan = emptyList()
        )
        WeaknessReportStore.save(context, rBankA)
        WeaknessReportStore.save(context, rBankB)
        WeaknessReportStore.save(context, rLegacy)
        val loaded = WeaknessReportStore.loadAll(context)
        assertEquals("r_a", WeaknessReportStore.findLatestForScope(loaded, "bank:os", "操作系统")?.id)
        assertEquals("r_b", WeaknessReportStore.findLatestForScope(loaded, "bank:net", "计算机网络")?.id)
        assertEquals("r_legacy", WeaknessReportStore.findLatestForScope(loaded, "bank:ds", "数据结构")?.id)
        assertNull(WeaknessReportStore.findLatestForScope(loaded, "bank:other", "不存在的题库"))
        assertEquals("r_a", WeaknessReportStore.findLatestForBanks(context, setOf("os"), setOf("操作系统"))?.id)
        assertEquals(listOf("os"), loaded.first { it.id == "r_a" }.bankIds)
    }
}
