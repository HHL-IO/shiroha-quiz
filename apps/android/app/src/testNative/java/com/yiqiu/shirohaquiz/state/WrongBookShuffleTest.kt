package com.yiqiu.shirohaquiz.state

import android.content.Context
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WrongBookShuffleTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("shiroha_quiz_native", Context.MODE_PRIVATE).edit().clear().commit()
        QuizRepository.init(context)
    }

    private fun sampleEntries(count: Int = 15): List<WrongQuestionEntry> =
        (1..count).map { index ->
            val q = Question(
                id = "q_$index",
                number = index.toString(),
                type = QuestionType.SINGLE,
                question = "题目 $index",
                options = listOf(Option("A", "选项A"), Option("B", "选项B")),
                answer = listOf("A")
            )
            WrongQuestionEntry(
                bankId = "bank_1",
                bankName = "测试题库",
                question = q,
                lastAnswer = listOf("B"),
                source = "练习",
                timestamp = 1000L + index,
                status = WrongStatus.NOT_MASTERED.label
            )
        }

    @Test
    fun startWrongBookPractice_defaultPreservesOrder() {
        val entries = sampleEntries(12)
        val started = QuizRepository.startWrongBookPractice(entries)
        assertTrue(started)
        assertEquals(entries.map { it.question.id }, QuizRepository.practiceQuestions.map { it.id })
    }

    @Test
    fun startWrongBookPractice_randomizePreservesAllItemsAndShuffles() {
        val entries = sampleEntries(16)
        val expectedIds = entries.map { it.question.id }.toSet()
        var sawDifferentOrder = false

        repeat(8) {
            assertTrue(QuizRepository.startWrongBookPractice(entries, randomize = true))
            val actualIds = QuizRepository.practiceQuestions.map { it.id }
            assertEquals(entries.size, actualIds.size)
            assertEquals(expectedIds, actualIds.toSet())
            if (actualIds != entries.map { it.question.id }) {
                sawDifferentOrder = true
            }
        }
        assertTrue("Expected at least one shuffled order across 8 trials", sawDifferentOrder)
    }

    @Test
    fun wrongBookShufflePreference_persistsAcrossInit() {
        assertFalse(QuizRepository.wrongBookShuffleEnabled)
        QuizRepository.setWrongBookShuffleEnabled(context, true)
        assertTrue(QuizRepository.wrongBookShuffleEnabled)

        QuizRepository.init(context)
        assertTrue(QuizRepository.wrongBookShuffleEnabled)
        assertEquals("RANDOM", QuizRepository.normalizeRememberedWrongBookSort("RANDOM"))
        assertEquals("EARLIEST_WRONG", QuizRepository.normalizeRememberedWrongBookSort("EARLIEST_WRONG"))
        assertEquals("RECENT_WRONG", QuizRepository.normalizeRememberedWrongBookSort("UNKNOWN"))
    }
}
