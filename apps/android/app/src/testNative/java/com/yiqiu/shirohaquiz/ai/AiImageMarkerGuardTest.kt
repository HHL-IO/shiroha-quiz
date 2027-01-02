package com.yiqiu.shirohaquiz.ai

import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.ui.screens.applyAiAnalysisSuggestion
import com.yiqiu.shirohaquiz.ui.screens.shouldApplyAiAnalysis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiImageMarkerGuardTest {

    @Test
    fun preserveFieldMarkersRestoresDroppedMarkersWithoutDuplicates() {
        val original = "如图 [[SHIROHA_IMAGE:img_0001]] 和 [[SHIROHA_IMAGE:ans_img_0002]] 所示"
        val rewritten = "重写后只保留 [[SHIROHA_IMAGE:img_0001]]"
        val result = AiImageMarkerGuard.preserveFieldMarkers(original, rewritten)

        assertTrue(result.contains("[[SHIROHA_IMAGE:img_0001]]"))
        assertTrue(result.contains("[[SHIROHA_IMAGE:ans_img_0002]]"))
        assertEquals(1, Regex("""\[\[SHIROHA_IMAGE:img_0001]]""").findAll(result).count())
        assertEquals(1, Regex("""\[\[SHIROHA_IMAGE:ans_img_0002]]""").findAll(result).count())
    }

    @Test
    fun preserveQuestionMarkersRestoresStemAnalysisOptionsAndSkipsLegitimateMove() {
        val original = Question(
            id = "q1",
            number = "1",
            type = QuestionType.SINGLE,
            question = "读图 [[SHIROHA_IMAGE:img_0001]] 选择",
            options = listOf(
                Option("A", "选项A [[SHIROHA_IMAGE:opt_0001]]"),
                Option("B", "选项B [[SHIROHA_IMAGE:opt_0002]]")
            ),
            analysis = "参考 [[SHIROHA_IMAGE:ans_0001]]",
            images = listOf(QuestionImage(id = "img_0001", localPath = "/tmp/1.png", sourceName = "1.png"))
        )

        // img_0001 legitimately moved from stem to analysis; opt_0001 & ans_0001 dropped; option B removed
        val aiUpdated = original.copy(
            question = "读图选择",
            options = listOf(Option("A", "选项A")),
            analysis = "新解析包含 [[SHIROHA_IMAGE:img_0001]]",
            images = emptyList()
        )

        val preserved = AiImageMarkerGuard.preserveQuestionMarkers(original, aiUpdated)
        val combined = preserved.question + "\n" + preserved.options.joinToString("\n") { it.text } + "\n" + preserved.analysis

        // img_0001 must NOT be duplicated back into stem since it moved to analysis
        assertEquals(1, Regex("""\[\[SHIROHA_IMAGE:img_0001]]""").findAll(combined).count())
        assertFalse(preserved.question.contains("[[SHIROHA_IMAGE:img_0001]]"))
        assertTrue(preserved.analysis.contains("[[SHIROHA_IMAGE:img_0001]]"))
        // Dropped ans_0001 restored to analysis
        assertTrue(preserved.analysis.contains("[[SHIROHA_IMAGE:ans_0001]]"))
        // Dropped opt_0001 restored to matching option A
        assertTrue(preserved.options.first { it.key == "A" }.text.contains("[[SHIROHA_IMAGE:opt_0001]]"))
        // Removed option B's opt_0002 falls back to stem
        assertTrue(preserved.question.contains("[[SHIROHA_IMAGE:opt_0002]]"))
        // Existing image list preserved
        assertEquals(1, preserved.images.size)
    }

    @Test
    fun restoreMissingRefactorMarkersRestoresUniqueMatchesAndReportsUnresolved() {
        val sourceText = """
            1. 如图所示 [[SHIROHA_IMAGE:img_0001]]
            A. 甲
            B. 乙
            2. 重复题号一 [[SHIROHA_IMAGE:img_dup]]
            2. 重复题号二
        """.trimIndent()
        val answerText = """
            1. A
            解析：详见图 [[SHIROHA_IMAGE:ans_img_0001]]
        """.trimIndent()
        val output = listOf(
            Question(number = "1", type = QuestionType.SINGLE, question = "如图所示", answer = listOf("A"), analysis = "详见图"),
            Question(number = "2", type = QuestionType.SHORT, question = "重复题号一"),
            Question(number = "2", type = QuestionType.SHORT, question = "重复题号二")
        )

        val restored = AiImageMarkerGuard.restoreMissingRefactorMarkers(sourceText, answerText, output)
        assertTrue(restored.questions[0].question.contains("[[SHIROHA_IMAGE:img_0001]]"))
        assertTrue(restored.questions[0].analysis.contains("[[SHIROHA_IMAGE:ans_img_0001]]"))
        assertEquals(2, restored.restoredNotes.size)
        assertEquals(listOf("img_dup"), restored.unresolvedMarkerIds)
    }

    @Test
    fun imageOnlyAnalysisStillTriggersAiAnalysisAndPreservesMarker() {
        val q = Question(
            id = "q_img",
            number = "1",
            type = QuestionType.SINGLE,
            question = "题干",
            options = listOf(Option("A", "甲"), Option("B", "乙")),
            answer = listOf("A"),
            analysis = "[[SHIROHA_IMAGE:ans_0001]]"
        )
        assertTrue("Image-only analysis should still be eligible for AI text explanation", shouldApplyAiAnalysis(q))

        val updated = applyAiAnalysisSuggestion(q, "因为甲满足题目给出的条件，所以正确答案为 A，排除其余选项。")
        assertTrue(updated.analysis.contains("因为甲满足题目给出的条件"))
        assertTrue(updated.analysis.contains("[[SHIROHA_IMAGE:ans_0001]]"))
    }
}
