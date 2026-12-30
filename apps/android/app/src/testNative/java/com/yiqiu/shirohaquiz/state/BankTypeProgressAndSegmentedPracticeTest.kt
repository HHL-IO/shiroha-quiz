package com.yiqiu.shirohaquiz.state

import android.content.Context
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BankTypeProgressAndSegmentedPracticeTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("shiroha_quiz_native", Context.MODE_PRIVATE).edit().clear().commit()
        QuizRepository.init(context)
        QuizRepository.banks.clear()
        QuizRepository.wrongBook.clear()
        QuizRepository.slashedQuestions.clear()
        QuizRepository.studyRecords.clear()
    }

    @After
    fun tearDown() {
        QuizRepository.resetForTesting()
    }

    private fun seedMixedBank(practiced: Set<String> = emptySet()): QuizBank {
        val opts = listOf(Option("A", "甲"), Option("B", "乙"))
        val questions = listOf(
            Question("s1", "1", QuestionType.SINGLE, "单选1", opts, listOf("A")),
            Question("s2", "2", QuestionType.SINGLE, "单选2", opts, listOf("B")),
            Question("j1", "3", QuestionType.JUDGE, "判断1", opts, listOf("A")),
            Question("j2", "4", QuestionType.JUDGE, "判断2", opts, listOf("B")),
            Question("j3", "5", QuestionType.JUDGE, "判断3", opts, listOf("A")),
            Question("m1", "6", QuestionType.MULTIPLE, "多选1", opts, listOf("A", "B")),
            Question("b1", "7", QuestionType.SINGLE, "配伍1", opts, listOf("A"), matchingGroupId = "mg1"),
            Question("b2", "8", QuestionType.SINGLE, "配伍2", opts, listOf("B"), matchingGroupId = "mg1"),
            Question("t1", "9", QuestionType.SHORT, "简答1", emptyList(), listOf("参考答案"))
        )
        val bank = QuizBank(id = "pta_bank", name = "数据库复习", questions = questions, practicedIds = practiced)
        QuizRepository.banks.add(bank)
        QuizRepository.selectBanks(listOf(bank.id))
        return bank
    }

    @Test
    fun progressPercentAndElapsedMinutesHandleBoundaries() {
        assertEquals(0, computeProgressPercent(0, 40))
        assertEquals(3, computeProgressPercent(1, 40))
        assertEquals(99, computeProgressPercent(999, 1000))
        assertEquals(100, computeProgressPercent(40, 40))
        assertEquals(0, computeProgressPercent(0, 0))

        assertEquals(0, computeElapsedMinutes(0L))
        assertEquals(1, computeElapsedMinutes(5_000L))
        assertEquals(1, computeElapsedMinutes(60_000L))
        assertEquals(2, computeElapsedMinutes(110_000L))
    }

    @Test
    fun bankOverviewGroupsBucketsSeparatesMatchingAndExcludesSlashed() {
        val bank = seedMixedBank(practiced = setOf("j1", "s2"))
        // Slash one judge question -> total judge count becomes 2
        QuizRepository.slashedQuestions.add(
            SlashedQuestionEntry(bank.id, "j3", System.currentTimeMillis())
        )

        val overview = QuizRepository.bankOverviewProgress(bank.id)
        assertNotNull(overview)
        overview!!
        assertEquals(8, overview.totalCount)
        assertEquals(2, overview.answeredCount)
        assertEquals("答题中", overview.statusLabel)
        assertEquals(
            listOf(
                PracticeTypeBucket.JUDGE,
                PracticeTypeBucket.SINGLE,
                PracticeTypeBucket.MULTIPLE,
                PracticeTypeBucket.MATCHING,
                PracticeTypeBucket.SHORT
            ),
            overview.items.map { it.bucket }
        )
        val judgeItem = overview.items.first { it.bucket == PracticeTypeBucket.JUDGE }
        assertEquals(2, judgeItem.totalCount)
        assertEquals(1, judgeItem.answeredCount)
        assertEquals(50, judgeItem.progressPercent)

        val matchingItem = overview.items.first { it.bucket == PracticeTypeBucket.MATCHING }
        assertEquals(2, matchingItem.totalCount)
        assertEquals(0, matchingItem.answeredCount)
    }

    @Test
    fun liveSubmitUpdatesPracticedIdsAndUndoRollsBackNewOnly() {
        val bank = seedMixedBank(practiced = setOf("j1"))
        assertTrue(QuizRepository.startBankSegmentedPractice(bank.id, PracticeTypeBucket.JUDGE))
        // j1 already practiced -> lands on j2 (2/3 within JUDGE bucket)
        assertEquals("j2", QuizRepository.currentPracticeQuestion()?.id)
        assertEquals(2, QuizRepository.practiceDisplayNumber(QuizRepository.practiceIndex))
        assertEquals(3, QuizRepository.practiceDisplayTotal)

        QuizRepository.toggleAnswer("B", false)
        val res = QuizRepository.submitPracticeQuestion()
        assertNotNull(res)
        assertTrue(res!!.correct)
        assertTrue("j2" in QuizRepository.banks.single().practicedIds)
        assertEquals(2, QuizRepository.bankOverviewProgress(bank.id)!!.items.first { it.bucket == PracticeTypeBucket.JUDGE }.answeredCount)

        // Undo rolls back j2 since it was not previously practiced
        assertTrue(QuizRepository.undoCurrentPracticeSubmission(context))
        assertFalse("j2" in QuizRepository.banks.single().practicedIds)
        assertEquals(1, QuizRepository.bankOverviewProgress(bank.id)!!.items.first { it.bucket == PracticeTypeBucket.JUDGE }.answeredCount)

        // Submitting already-practiced j1 and undoing keeps j1 practiced
        QuizRepository.previousQuestion()
        assertEquals("j1", QuizRepository.currentPracticeQuestion()?.id)
        QuizRepository.toggleAnswer("A", false)
        QuizRepository.submitPracticeQuestion()
        assertTrue(QuizRepository.undoCurrentPracticeSubmission(context))
        assertTrue("j1" in QuizRepository.banks.single().practicedIds)
    }

    @Test
    fun switchingBucketsPreservesPerTypeCursorAndSurvivesSaveAndVariantSubPractice() {
        val bank = seedMixedBank(practiced = setOf("j1"))
        assertTrue(QuizRepository.startBankSegmentedPractice(bank.id, PracticeTypeBucket.JUDGE))
        assertEquals("j2", QuizRepository.currentPracticeQuestion()?.id)

        // Switch to SINGLE and move to s2
        assertTrue(QuizRepository.switchPracticeToTypeBucket(PracticeTypeBucket.SINGLE))
        assertEquals("s1", QuizRepository.currentPracticeQuestion()?.id)
        assertEquals(1, QuizRepository.practiceDisplayNumber(QuizRepository.practiceIndex))
        assertEquals(2, QuizRepository.practiceDisplayTotal)
        QuizRepository.nextQuestion()
        assertEquals("s2", QuizRepository.currentPracticeQuestion()?.id)

        // Switch back to JUDGE -> remembers j2
        assertTrue(QuizRepository.switchPracticeToTypeBucket(PracticeTypeBucket.JUDGE))
        assertEquals("j2", QuizRepository.currentPracticeQuestion()?.id)
        assertEquals(2, QuizRepository.practiceDisplayNumber(QuizRepository.practiceIndex))
        assertEquals(3, QuizRepository.practiceDisplayTotal)

        // Submit j2, save & exit, then resume -> keeps segmented mode and both cursors
        QuizRepository.toggleAnswer("B", false)
        QuizRepository.submitPracticeQuestion()
        QuizRepository.saveAndExitPractice()
        assertTrue(QuizRepository.practiceQuestions.isEmpty())

        assertTrue(QuizRepository.resumeSavedRound())
        assertTrue(QuizRepository.practiceSegmentedByType)
        assertEquals("j2", QuizRepository.currentPracticeQuestion()?.id)
        assertTrue(QuizRepository.switchPracticeToTypeBucket(PracticeTypeBucket.SINGLE))
        assertEquals("s2", QuizRepository.currentPracticeQuestion()?.id)

        // Enter variant sub-practice and return -> restores segmented state & cursor
        val variantQ = Question("v1", "1", QuestionType.SINGLE, "变式题", listOf(Option("A", "1"), Option("B", "2")), listOf("A"))
        val variantSource = PracticeQuestionSource(bank.id, bank.name, bank.groupName, variantQ)
        assertTrue(QuizRepository.startVariantSubPractice(listOf(variantSource), "变式加练"))
        assertFalse(QuizRepository.practiceSegmentedByType)
        assertTrue(QuizRepository.returnToSuspendedPractice())
        assertTrue(QuizRepository.practiceSegmentedByType)
        assertEquals("s2", QuizRepository.currentPracticeQuestion()?.id)
        assertTrue(QuizRepository.switchPracticeToTypeBucket(PracticeTypeBucket.JUDGE))
        assertEquals("j2", QuizRepository.currentPracticeQuestion()?.id)
    }

    @Test
    fun resetBankPracticedProgressClearsOnlyPracticedIdsAndCursor() {
        val bank = seedMixedBank(practiced = setOf("j1", "s1"))
        QuizRepository.wrongBook.add(
            WrongQuestionEntry(bank.id, bank.name, bank.questions.first(), listOf("B"), "练习", 100L)
        )
        assertTrue(QuizRepository.resetBankPracticedProgress(context, bank.id))
        assertTrue(QuizRepository.banks.single().practicedIds.isEmpty())
        assertEquals(0, QuizRepository.bankOverviewProgress(bank.id)!!.answeredCount)
        assertEquals("未开始", QuizRepository.bankOverviewProgress(bank.id)!!.statusLabel)
        assertEquals(1, QuizRepository.wrongBook.size)
    }
}
