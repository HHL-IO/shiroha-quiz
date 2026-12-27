package com.yiqiu.shirohaquiz.ui.screens

import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.WrongQuestionEntry
import com.yiqiu.shirohaquiz.state.WrongStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class WrongBookSortTest {

    private fun entry(id: String, lastWrongAt: Long): WrongQuestionEntry {
        val question = Question(
            id = id,
            number = id,
            type = QuestionType.SINGLE,
            question = "题目 $id",
            options = listOf(Option("A", "选项A"), Option("B", "选项B")),
            answer = listOf("A")
        )
        return WrongQuestionEntry(
            bankId = "bank_1",
            bankName = "测试题库",
            question = question,
            lastAnswer = listOf("B"),
            source = "练习",
            timestamp = lastWrongAt,
            lastWrongAt = lastWrongAt,
            status = WrongStatus.NOT_MASTERED.label
        )
    }

    @Test
    fun earliestWrongIsTheReverseOrderOfRecentWrong() {
        val entries = listOf(entry("q1", 200L), entry("q2", 100L), entry("q3", 300L))

        val recent = entries.orderedByWrongBookSort(WrongBookSort.RECENT_WRONG).map { it.question.id }
        val earliest = entries.orderedByWrongBookSort(WrongBookSort.EARLIEST_WRONG).map { it.question.id }

        assertEquals(listOf("q3", "q1", "q2"), recent)
        assertEquals(listOf("q2", "q1", "q3"), earliest)
        assertEquals(recent.reversed(), earliest)
    }

    @Test
    fun earliestWrongOptionIsAvailableNextToRecentWrong() {
        assertEquals("最近错", WrongBookSort.RECENT_WRONG.label)
        assertEquals("最早错", WrongBookSort.EARLIEST_WRONG.label)
        assertEquals(
            listOf("最近错", "最早错", "错误次数", "掌握程度", "随机乱序"),
            WrongBookSort.entries.map { it.label }
        )
    }
}
