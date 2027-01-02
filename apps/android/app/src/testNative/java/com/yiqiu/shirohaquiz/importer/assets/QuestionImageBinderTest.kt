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

    @Test
    fun attachSupportsCustomSafeIdsCaseInsensitively() {
        val figFile = tempFolder.newFile("fig_er_01.png").apply { writeBytes(byteArrayOf(10, 20, 30)) }
        assertTrue(QuestionImageMarker.contains("见 [[shiroha_image:FIG_ER_01]]"))
        assertEquals(listOf("FIG_ER_01"), QuestionImageMarker.idsIn("见 [[shiroha_image:FIG_ER_01]]"))
        assertEquals("见 [[SHIROHA_IMAGE:FIG_ER_01]]", QuestionImageMarker.canonicalize("见 [[shiroha_image:FIG_ER_01]]"))

        val extracted = listOf(
            QuestionImportAssetExtractor.ExtractedImportImage(
                "[[SHIROHA_IMAGE:fig_er_01]]",
                QuestionImage(id = "", localPath = figFile.absolutePath, order = 1)
            )
        )
        val question = Question(
            id = "q_custom",
            type = QuestionType.SHORT,
            question = "如图所示 [[shiroha_image:FIG_ER_01]] 请作答",
            options = emptyList(),
            answer = listOf("答")
        )
        val result = QuestionImageBinder.attach(
            ImportResult(
                questions = listOf(question),
                strategyName = "test",
                warnings = emptyList(),
                diagnostics = com.yiqiu.shirohaquiz.importer.model.ImportDiagnostics()
            ),
            extracted
        )
        val bound = result.questions.single()
        assertEquals(1, bound.images.size)
        assertEquals("fig_er_01", bound.images.single().id)
        assertTrue(bound.question.contains("[[SHIROHA_IMAGE:FIG_ER_01]]"))
    }

    @Test
    fun attachSharesMaterialImagesForExtendedRangeWording() {
        val chartFile = tempFolder.newFile("chart.png").apply { writeBytes(byteArrayOf(7, 8, 9)) }
        val extracted = listOf(
            QuestionImportAssetExtractor.ExtractedImportImage(
                "[[SHIROHA_IMAGE:img_0001]]",
                QuestionImage(id = "img_0001", localPath = chartFile.absolutePath, order = 1)
            )
        )
        val q1 = Question(
            id = "q1",
            type = QuestionType.SINGLE,
            question = "根据下图完成第 1-2 题：[[SHIROHA_IMAGE:img_0001]] 第1题描述",
            options = listOf(Option("A", "甲"), Option("B", "乙")),
            answer = listOf("A")
        )
        val q2 = Question(
            id = "q2",
            type = QuestionType.SINGLE,
            question = "第2题描述",
            options = listOf(Option("A", "丙"), Option("B", "丁")),
            answer = listOf("B")
        )
        val result = QuestionImageBinder.attach(
            ImportResult(
                questions = listOf(q1, q2),
                strategyName = "test",
                warnings = emptyList(),
                diagnostics = com.yiqiu.shirohaquiz.importer.model.ImportDiagnostics()
            ),
            extracted
        )
        assertEquals(listOf("img_0001"), result.questions[0].images.map { it.id })
        assertEquals(listOf("img_0001"), result.questions[1].images.map { it.id })
    }
}
