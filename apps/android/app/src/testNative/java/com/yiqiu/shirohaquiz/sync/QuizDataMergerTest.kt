package com.yiqiu.shirohaquiz.sync

import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.BankChapter
import com.yiqiu.shirohaquiz.state.FavoriteQuestionEntry
import com.yiqiu.shirohaquiz.state.QuizBank
import com.yiqiu.shirohaquiz.state.SlashedQuestionEntry
import com.yiqiu.shirohaquiz.state.StudyNote
import com.yiqiu.shirohaquiz.state.StudyRecord
import com.yiqiu.shirohaquiz.state.WrongQuestionEntry
import com.yiqiu.shirohaquiz.state.WrongStatus
import com.yiqiu.shirohaquiz.sync.merge.MergeableQuizSnapshot
import com.yiqiu.shirohaquiz.sync.merge.QuizDataMerger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuizDataMergerTest {
    private fun q(id: String, stem: String, version: Int = 1, analysis: String = "") = Question(
        id = id,
        type = QuestionType.SINGLE,
        question = stem,
        options = listOf(Option("A", "a"), Option("B", "b")),
        answer = listOf("A"),
        version = version,
        analysis = analysis
    )

    @Test
    fun merge_isBidirectionalConvergentAndIdempotent() {
        val q1 = q("q1", "题1", version = 1, analysis = "")
        val q1Updated = q("q1", "题1", version = 2, analysis = "更完整的解析")
        val q2 = q("q2", "题2")

        val phone = MergeableQuizSnapshot(
            banks = listOf(
                QuizBank(
                    id = "b1",
                    name = "高数",
                    questions = listOf(q1),
                    chapters = listOf(BankChapter("c1", "极限")),
                    practicedIds = setOf("q1"),
                    studyNotes = mapOf("q1" to StudyNote("手机笔记", setOf("粗心"), listOf("摘录A")))
                )
            ),
            wrong = listOf(
                WrongQuestionEntry("b1", "高数", q1, listOf("B"), "练习", 100L, wrongCount = 2, streakCorrectCount = 0, lastWrongAt = 100L, status = WrongStatus.NOT_MASTERED.label)
            ),
            favorites = listOf(FavoriteQuestionEntry("b1", "高数", q1, 100L)),
            records = listOf(StudyRecord("r1", "b1", "高数", "练习", "练习1", 10, 8, 100L)),
            slashed = listOf(SlashedQuestionEntry("b1", "q1", 100L)),
            activeBankId = "b1"
        )

        val tablet = MergeableQuizSnapshot(
            banks = listOf(
                QuizBank(
                    id = "b1",
                    name = "高数",
                    questions = listOf(q1Updated, q2),
                    chapters = listOf(BankChapter("c2", "导数")),
                    practicedIds = setOf("q2"),
                    studyNotes = mapOf("q1" to StudyNote("平板笔记", setOf("概念不清"), listOf("摘录B")))
                )
            ),
            wrong = listOf(
                WrongQuestionEntry("b1", "高数", q1Updated, listOf("A"), "复习", 200L, wrongCount = 1, rightCount = 2, streakCorrectCount = 2, lastWrongAt = 50L, lastCorrectAt = 200L, lastReviewedAt = 200L, status = WrongStatus.MASTERED.label)
            ),
            favorites = emptyList(),
            records = listOf(StudyRecord("r2", "b1", "高数", "练习", "练习2", 5, 5, 200L)),
            slashed = emptyList(),
            activeBankId = "b1"
        )

        val phoneAfter = QuizDataMerger.merge(phone, tablet)
        val tabletAfter = QuizDataMerger.merge(tablet, phone)

        assertTrue(phoneAfter.changed)
        assertTrue(tabletAfter.changed)

        val phoneHash = QuizDataMerger.contentFingerprint(phoneAfter.snapshot)
        val tabletHash = QuizDataMerger.contentFingerprint(tabletAfter.snapshot)
        assertEquals("Both sides must converge to the exact same canonical hash", phoneHash, tabletHash)

        // Check note preservation (neither note silently dropped)
        val note = phoneAfter.snapshot.banks.single().studyNotes.getValue("q1")
        assertTrue(note.text.contains("手机笔记"))
        assertTrue(note.text.contains("平板笔记"))
        assertEquals(setOf("粗心", "概念不清"), note.reasons)

        // Check wrong entry merged latest status + max counts
        val wrong = phoneAfter.snapshot.wrong.single()
        assertEquals(2, wrong.wrongCount)
        assertEquals(WrongStatus.MASTERED.label, wrong.status)
        assertEquals(2, wrong.streakCorrectCount)

        // Check records union
        assertEquals(listOf("r2", "r1"), phoneAfter.snapshot.records.map { it.id })

        // Check idempotency
        val secondPass = QuizDataMerger.merge(phoneAfter.snapshot, tabletAfter.snapshot)
        assertFalse(secondPass.changed)
    }
}
