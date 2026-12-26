package com.yiqiu.shirohaquiz.ai

import android.content.Context
import com.yiqiu.shirohaquiz.ai.organizer.BankOrganizerEngine
import com.yiqiu.shirohaquiz.ai.organizer.OrganizeGoal
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.BankOrganizerDrafts
import com.yiqiu.shirohaquiz.state.QuizBank
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BankOrganizerEngineTest {
    private fun sampleBank(): QuizBank = QuizBank(
        id = "b1",
        name = "测试题库",
        questions = listOf(
            Question(
                id = "q1",
                number = "1",
                type = QuestionType.SINGLE,
                question = "什么是 HTTP 状态码 404？",
                options = listOf(Option("A", "未找到"), Option("B", "成功")),
                answer = listOf("A"),
                analysis = "原解析"
            ),
            Question(
                id = "q2",
                number = "2",
                type = QuestionType.SINGLE,
                question = "TCP 三次握手的第一步标志位是？",
                options = listOf(Option("A", "SYN"), Option("B", "FIN")),
                answer = listOf("A"),
                matchingGroupId = "grp_1"
            ),
            Question(
                id = "q3",
                number = "3",
                type = QuestionType.SINGLE,
                question = "TCP 四次挥手的结束标志位是？",
                options = listOf(Option("A", "SYN"), Option("B", "FIN")),
                answer = listOf("B"),
                matchingGroupId = "grp_1"
            ),
            Question(
                id = "q4",
                number = "4",
                type = QuestionType.SINGLE,
                question = "HTTP 404 表示什么？",
                options = listOf(Option("A", "未找到"), Option("B", "重定向")),
                answer = listOf("A")
            )
        )
    )

    @Test
    fun organizeAndApply_nonDestructiveAndPreservesMatchingGroups() = runTest {
        val bank = sampleBank()
        val fakeJson = JSONObject()
            .put("summary", "整理完成")
            .put(
                "items",
                JSONArray()
                    .put(
                        JSONObject()
                            .put("questionId", "q1")
                            .put("suggestedChapter", "HTTP 基础")
                            .put("knowledgePoints", JSONArray(listOf("状态码")))
                            .put("difficulty", "easy")
                            .put("orderIndex", 3)
                    )
                    .put(
                        JSONObject()
                            .put("questionId", "q2")
                            .put("suggestedChapter", "传输层")
                            .put("knowledgePoints", JSONArray(listOf("TCP")))
                            .put("difficulty", "中等")
                            .put("orderIndex", 1)
                    )
                    .put(
                        JSONObject()
                            .put("questionId", "q3")
                            .put("suggestedChapter", "传输层")
                            .put("knowledgePoints", JSONArray(listOf("TCP")))
                            .put("difficulty", "hard")
                            .put("orderIndex", 10)
                    )
                    .put(
                        JSONObject()
                            .put("questionId", "unknown_id_should_be_ignored")
                            .put("suggestedChapter", "幽灵章节")
                    )
            )
            .put(
                "duplicateGroups",
                JSONArray().put(
                    JSONObject()
                        .put("questionIds", JSONArray(listOf("q1", "q4", "unknown")))
                        .put("reason", "均考查 HTTP 404")
                )
            )

        val plan = BankOrganizerEngine.organizeBank(
            bank = bank,
            goals = OrganizeGoal.entries.toSet(),
            apiBaseUrl = "https://example.com",
            apiKey = "sk-test",
            modelName = "test-model",
            timeoutSeconds = 30,
            promptOverrides = emptyMap(),
            requestJson = { _, _ -> fakeJson }
        )

        assertEquals(4, plan.items.size)
        assertEquals(1, plan.duplicateGroups.size)
        assertEquals(listOf("q1", "q4"), plan.duplicateGroups.single().questionIds)

        val applied = BankOrganizerEngine.applyOrganizePlan(
            bank = bank,
            plan = plan,
            goals = OrganizeGoal.entries.toSet(),
            removeDuplicateIds = setOf("q4")
        )
        assertEquals(3, applied.questions.size)
        // B-type matching group (q2, q3) must stay contiguous at the front (orderIndex min = 1)
        assertEquals(listOf("q2", "q3", "q1"), applied.questions.map { it.id })
        // Core fields must never be mutated
        val q1 = applied.questions.first { it.id == "q1" }
        assertEquals("什么是 HTTP 状态码 404？", q1.question)
        assertEquals(listOf("A"), q1.answer)
        assertEquals("原解析", q1.analysis)
        assertEquals("HTTP 基础", q1.category)
        assertEquals("简单", q1.difficulty)
        assertEquals(listOf("状态码"), q1.knowledgePoints)
        assertTrue(applied.chapters.any { it.title == "HTTP 基础" })
        assertTrue(applied.chapters.any { it.title == "传输层" })
    }

    @Test
    fun undoDraftStore_roundTripsAndClears() {
        val context: Context = RuntimeEnvironment.getApplication()
        assertFalse(BankOrganizerDrafts.hasUndoSnapshot(context, "b1"))
        assertTrue(BankOrganizerDrafts.saveUndoSnapshot(context, "b1", "{\"id\":\"b1\"}"))
        assertTrue(BankOrganizerDrafts.hasUndoSnapshot(context, "b1"))
        assertEquals("{\"id\":\"b1\"}", BankOrganizerDrafts.loadUndoSnapshot(context, "b1"))
        assertTrue(BankOrganizerDrafts.clearUndoSnapshot(context, "b1"))
        assertFalse(BankOrganizerDrafts.hasUndoSnapshot(context, "b1"))
    }
}
