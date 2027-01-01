package com.yiqiu.shirohaquiz.importer.assets

import com.yiqiu.shirohaquiz.importer.model.ImportResult
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.OptionPictures
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class QuestionImageBinderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun attachKeepsInlineMarkersAndMovesOptionImageToOptionPictures() {
        val stemFile = tempFolder.newFile("stem.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val optFile = tempFolder.newFile("opt.png").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val analysisFile = tempFolder.newFile("analysis.png").apply { writeBytes(byteArrayOf(7, 8, 9)) }
        val extracted = listOf(
            QuestionImportAssetExtractor.ExtractedImportImage(
                "[[SHIROHA_IMAGE:img_0001]]",
                QuestionImage(id = "img_0001", localPath = stemFile.absolutePath, order = 1)
            ),
            QuestionImportAssetExtractor.ExtractedImportImage(
                "[[SHIROHA_IMAGE:img_0002]]",
                QuestionImage(id = "img_0002", localPath = optFile.absolutePath, order = 2)
            ),
            QuestionImportAssetExtractor.ExtractedImportImage(
                "[[SHIROHA_IMAGE:img_0003]]",
                QuestionImage(id = "img_0003", localPath = analysisFile.absolutePath, order = 3)
            )
        )
        val question = Question(
            id = "q1",
            type = QuestionType.SINGLE,
            question = "读图 [[SHIROHA_IMAGE:img_0001]] 选择正确项",
            options = listOf(Option("A", "选项文字 [[SHIROHA_IMAGE:img_0002]]"), Option("B", "无图")),
            answer = listOf("A"),
            analysis = "解析见 [[SHIROHA_IMAGE:img_0003]]"
        )
        val result = QuestionImageBinder.attach(
            ImportResult(questions = listOf(question), strategyName = "test", warnings = emptyList(), diagnostics = com.yiqiu.shirohaquiz.importer.model.ImportDiagnostics()),
            extracted
        )
        val bound = result.questions.single()
        assertTrue(bound.question.contains("[[SHIROHA_IMAGE:img_0001]]"))
        assertTrue(bound.analysis.contains("[[SHIROHA_IMAGE:img_0003]]"))
        assertFalse(bound.options[0].text.contains("SHIROHA_IMAGE"))
        assertTrue(OptionPictures.has(bound.options[0].text))
        assertEquals(2, bound.images.size)
        assertEquals(listOf("img_0001", "img_0003"), bound.images.map { it.id })
    }
}
