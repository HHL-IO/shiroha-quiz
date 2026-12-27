package com.yiqiu.shirohaquiz.state

import android.content.Context
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PracticeActionsTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("shiroha_quiz_native", Context.MODE_PRIVATE).edit().clear().commit()
        QuizRepository.init(context)
        val q1 = Question("q1", "1", QuestionType.SINGLE, "题1", listOf(Option("A", "对"), Option("B", "错")), listOf("A"))
        val q2 = Question("q2", "2", QuestionType.SINGLE, "题2", listOf(Option("A", "对"), Option("B", "错")), listOf("A"))
        QuizRepository.banks.clear()
        QuizRepository.banks.add(QuizBank("b1", "测试库", listOf(q1, q2), practicedIds = setOf("q1")))
        QuizRepository.wrongBook.clear()
        QuizRepository.favoriteQuestions.clear()
        QuizRepository.selectBanks(listOf("b1"))
    }

    @After
    fun tearDown() {
        QuizRepository.resetForTesting()
    }

    @Test
    fun hapticFeedbackPreference_defaultsTrueAndPersists() {
        assertTrue(QuizRepository.practiceHapticFeedbackEnabled)
        QuizRepository.setPracticeHapticFeedbackEnabled(context, false)
        assertFalse(QuizRepository.practiceHapticFeedbackEnabled)
        QuizRepository.init(context)
        assertFalse(QuizRepository.practiceHapticFeedbackEnabled)
    }

    @Test
    fun undoCurrentPracticeSubmission_rollsBackNewWrongEntry() {
        assertTrue(QuizRepository.startPracticeSession(2, setOf(QuestionType.SINGLE), randomize = false))
        QuizRepository.toggleAnswer("B", multiple = false)
        val result = QuizRepository.submitPracticeQuestion()
        assertFalse(result!!.correct)
        assertEquals(1, QuizRepository.wrongBook.size)

        assertTrue(QuizRepository.undoCurrentPracticeSubmission(context))
        assertNull(QuizRepository.practiceLastResult)
        assertTrue(QuizRepository.selectedAnswer.isEmpty())
        assertTrue("Newly added wrong entry must be rolled back on undo", QuizRepository.wrongBook.isEmpty())
    }

    @Test
    fun undoCurrentPracticeSubmission_restoresPriorWrongEntry() {
        val q1 = QuizRepository.banks.single().questions.first()
        QuizRepository.wrongBook.add(
            WrongQuestionEntry("b1", "测试库", q1, listOf("B"), "练习", 100L, wrongCount = 2, streakCorrectCount = 1, status = WrongStatus.REVIEWING.label)
        )
        assertTrue(QuizRepository.startWrongBookPractice(QuizRepository.wrongBook.toList(), includeMastered = true))
        assertTrue(QuizRepository.practiceIsWrongBookSession)
        QuizRepository.toggleAnswer("B", multiple = false)
        QuizRepository.submitPracticeQuestion()
        assertEquals(3, QuizRepository.wrongBook.single().wrongCount)

        assertTrue(QuizRepository.undoCurrentPracticeSubmission(context))
        assertEquals(2, QuizRepository.wrongBook.single().wrongCount)
        assertEquals(1, QuizRepository.wrongBook.single().streakCorrectCount)
    }

    @Test
    fun removeCurrentPracticeQuestionFromWrongBook_removesAndMarksCorrect() {
        val q1 = QuizRepository.banks.single().questions.first()
        QuizRepository.wrongBook.add(WrongQuestionEntry("b1", "测试库", q1, listOf("B"), "练习", 100L, wrongCount = 2))
        assertTrue(QuizRepository.startWrongBookPractice(QuizRepository.wrongBook.toList()))
        QuizRepository.toggleAnswer("B", multiple = false)
        QuizRepository.submitPracticeQuestion()

        assertTrue(QuizRepository.removeCurrentPracticeQuestionFromWrongBook(context))
        assertTrue(QuizRepository.wrongBook.isEmpty())
        assertTrue(QuizRepository.practiceLastResult!!.correct)
    }

    @Test
    fun deleteCurrentPracticeQuestion_removesFromBankWrongBookAndSession() {
        val q1 = QuizRepository.banks.single().questions.first()
        QuizRepository.wrongBook.add(WrongQuestionEntry("b1", "测试库", q1, listOf("B"), "练习", 100L))
        QuizRepository.favoriteQuestions.add(FavoriteQuestionEntry("b1", "测试库", q1, 100L))
        assertTrue(QuizRepository.startPracticeSession(2, setOf(QuestionType.SINGLE), randomize = false))

        assertTrue(QuizRepository.deleteCurrentPracticeQuestion(context))
        assertEquals(listOf("q2"), QuizRepository.banks.single().questions.map { it.id })
        assertTrue(QuizRepository.wrongBook.isEmpty())
        assertTrue(QuizRepository.favoriteQuestions.isEmpty())
        assertEquals(listOf("q2"), QuizRepository.practiceQuestions.map { it.id })
    }

    @Test
    fun practiceAskChat_persistsPerQuestionAndClearsOnSwitchOrReset() {
        QuizRepository.ensurePracticeAskChatFor("k1")
        QuizRepository.updatePracticeAskChatTurns("k1", listOf("什么是FIFO?" to "先进先出"))
        // Re-entering the same question keeps the conversation intact
        QuizRepository.ensurePracticeAskChatFor("k1")
        assertEquals(1, QuizRepository.practiceAskChatTurns.size)
        // Switching question clears the conversation
        QuizRepository.ensurePracticeAskChatFor("k2")
        assertTrue(QuizRepository.practiceAskChatTurns.isEmpty())
        // Updating and clearing on exit
        QuizRepository.updatePracticeAskChatTurns("k2", listOf("问题" to "回答"))
        assertEquals(1, QuizRepository.practiceAskChatTurns.size)
        QuizRepository.clearPracticeAskChat()
        assertTrue(QuizRepository.practiceAskChatTurns.isEmpty())
    }

    @Test
    fun reciteFlashcardMask_persistsAndRatesMastery() {
        assertTrue(QuizRepository.reciteFlashcardMaskEnabled)
        QuizRepository.setReciteFlashcardMaskEnabled(context, false)
        assertFalse(QuizRepository.reciteFlashcardMaskEnabled)
        QuizRepository.init(context)
        assertFalse(QuizRepository.reciteFlashcardMaskEnabled)

        assertTrue(QuizRepository.startPracticeSession(2, setOf(QuestionType.SINGLE), randomize = false, reciteMode = true))
        assertTrue(QuizRepository.recordReciteFlashcardReview(context, "FORGOT"))
        assertEquals(WrongStatus.NOT_MASTERED.label, QuizRepository.wrongBook.single().status)
        assertTrue(QuizRepository.recordReciteFlashcardReview(context, "HARD"))
        assertEquals(WrongStatus.REVIEWING.label, QuizRepository.wrongBook.single().status)
        assertTrue(QuizRepository.recordReciteFlashcardReview(context, "EASY"))
        assertEquals(1, QuizRepository.wrongBook.single().streakCorrectCount)
    }

    @Test
    fun portraitOptionBreathingGap_onlyAppliesOnTabletPortraitWithoutInk() {
        val tabletPortrait = com.yiqiu.shirohaquiz.ui.screens.portraitOptionBreathingGapDp(
            screenWidthDp = 668, isLandscapeTwoPane = false, inkVisible = false, budgetPx = 2300, density = 2.8125f
        )
        assertTrue(tabletPortrait in 90f..110f)
        // Phone portrait: unchanged
        assertEquals(0f, com.yiqiu.shirohaquiz.ui.screens.portraitOptionBreathingGapDp(
            screenWidthDp = 393, isLandscapeTwoPane = false, inkVisible = false, budgetPx = 2300, density = 2.8125f), 0.001f)
        // Landscape two-pane: unchanged
        assertEquals(0f, com.yiqiu.shirohaquiz.ui.screens.portraitOptionBreathingGapDp(
            screenWidthDp = 1000, isLandscapeTwoPane = true, inkVisible = false, budgetPx = 2300, density = 2.8125f), 0.001f)
        // Ink toolbar visible: unchanged
        assertEquals(0f, com.yiqiu.shirohaquiz.ui.screens.portraitOptionBreathingGapDp(
            screenWidthDp = 668, isLandscapeTwoPane = false, inkVisible = true, budgetPx = 2300, density = 2.8125f), 0.001f)
        // Tiny window budget: shrinks proportionally instead of pushing content off-screen
        assertTrue(com.yiqiu.shirohaquiz.ui.screens.portraitOptionBreathingGapDp(
            screenWidthDp = 668, isLandscapeTwoPane = false, inkVisible = false, budgetPx = 560, density = 2.8125f) < 25f)
    }

    @Test
    fun portraitBalancedTopGap_centersShortContentAndCollapsesForTallContent() {
        fun gap(avail: Int, content: Int) = com.yiqiu.shirohaquiz.ui.screens.portraitBalancedTopGapPx(avail, content)
        // Short content: takes half of remaining space so content centers vertically
        assertEquals(500, gap(2000, 1000))
        // Equal or tall content: 0 top gap so card hugs header and expands downward
        assertEquals(0, gap(2000, 2000))
        assertEquals(0, gap(2000, 2600))
        // Unmeasured state: 0 top gap
        assertEquals(0, gap(0, 1000))
        assertEquals(0, gap(2000, 0))
    }
}
