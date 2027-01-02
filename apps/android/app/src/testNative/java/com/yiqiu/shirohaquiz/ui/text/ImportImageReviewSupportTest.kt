package com.yiqiu.shirohaquiz.ui.text

import com.yiqiu.shirohaquiz.importer.assets.QuestionImportAssetExtractor
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.importer.validate.ImportValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportImageReviewSupportTest {

    private fun img(id: String, path: String = "/tmp/$id.png", order: Int = 1) =
        QuestionImage(id = id, localPath = path, sourceName = "$id.png", order = order)

    @Test
    fun removeSingleAndRemoveAllCleanImagesAndMarkersWithoutBrokenRefs() {
        val q = Question(
            id = "q1",
            number = "1",
            type = QuestionType.SINGLE,
            question = "题干 [[SHIROHA_IMAGE:img_0001]] 结束",
            options = listOf(Option("A", "甲"), Option("B", "乙")),
            answer = listOf("A"),
            analysis = "解析 [[SHIROHA_IMAGE:img_0002]]",
            images = listOf(img("img_0001", order = 1), img("img_0002", order = 2))
        )

        val afterOne = ImportImageReviewSupport.removeImageAndMarkers(q, "img_0001")
        assertFalse(afterOne.question.contains("img_0001"))
        assertTrue(afterOne.analysis.contains("img_0002"))
        assertEquals(listOf("img_0002"), afterOne.images.map { it.id })
        assertEquals(1, afterOne.images.single().order)

        val afterAll = ImportImageReviewSupport.removeAllImagesAndMarkers(q)
        assertTrue(afterAll.images.isEmpty())
        assertFalse(afterAll.question.contains("SHIROHA_IMAGE"))
        assertFalse(afterAll.analysis.contains("SHIROHA_IMAGE"))
    }

    @Test
    fun moveBetweenStemAndAnalysisAndReorder() {
        val q = Question(
            id = "q2",
            number = "1",
            type = QuestionType.SHORT,
            question = "题干 [[SHIROHA_IMAGE:img_0001]] 和 [[SHIROHA_IMAGE:img_0002]]",
            answer = listOf("答"),
            images = listOf(img("img_0001", order = 1), img("img_0002", order = 2))
        )

        assertEquals("题干", ImportImageReviewSupport.imageRoleLabel(q, q.images[0]))

        val movedToAnalysis = ImportImageReviewSupport.moveImageBetweenStemAndAnalysis(q, "img_0001", toAnalysis = true)
        assertFalse(movedToAnalysis.question.contains("img_0001"))
        assertTrue(movedToAnalysis.analysis.contains("[[SHIROHA_IMAGE:img_0001]]"))
        assertEquals("解析", ImportImageReviewSupport.imageRoleLabel(movedToAnalysis, movedToAnalysis.images[0]))

        val movedBack = ImportImageReviewSupport.moveImageBetweenStemAndAnalysis(movedToAnalysis, "img_0001", toAnalysis = false)
        assertTrue(movedBack.question.contains("[[SHIROHA_IMAGE:img_0001]]"))
        assertFalse(movedBack.analysis.contains("img_0001"))
        assertEquals("题干", ImportImageReviewSupport.imageRoleLabel(movedBack, movedBack.images[0]))

        val reordered = ImportImageReviewSupport.moveImageOrder(q, "img_0002", -1)
        assertEquals(listOf("img_0002", "img_0001"), reordered.images.map { it.id })
        assertEquals(listOf(1, 2), reordered.images.map { it.order })
    }

    @Test
    fun attachImageResolvesIdCollisionAndUnboundPoolFiltersProperly() {
        val base = Question(
            id = "q3",
            number = "1",
            type = QuestionType.SHORT,
            question = "已有 [[SHIROHA_IMAGE:img_0001]]",
            answer = listOf("答"),
            images = listOf(img("img_0001", path = "/tmp/a.png", order = 1))
        )
        val incoming = img("img_0001", path = "/tmp/b.png", order = 1)
        val attached = ImportImageReviewSupport.attachImageToQuestion(base, incoming, intoAnalysis = true)
        assertEquals(2, attached.images.size)
        assertEquals("img_0002", attached.images[1].id)
        assertTrue(attached.analysis.contains("[[SHIROHA_IMAGE:img_0002]]"))

        val draft = listOf(
            QuestionImportAssetExtractor.ExtractedImportImage("[[SHIROHA_IMAGE:img_0001]]", img("img_0001", "/tmp/a.png")),
            QuestionImportAssetExtractor.ExtractedImportImage("[[SHIROHA_IMAGE:img_0002]]", img("img_0002", "/tmp/b.png")),
            QuestionImportAssetExtractor.ExtractedImportImage("[[SHIROHA_IMAGE:img_0003]]", img("img_0003", "/tmp/c.png")),
            QuestionImportAssetExtractor.ExtractedImportImage("[[SHIROHA_IMAGE:img_0004]]", img("img_0004", "/tmp/d.png"))
        )
        val unbound = ImportImageReviewSupport.computeUnboundImages(
            allDraftImages = draft,
            questions = listOf(attached),
            ignoredPaths = setOf("/tmp/c.png")
        )
        assertEquals(listOf("/tmp/d.png"), unbound.map { it.image.localPath })
    }

    @Test
    fun validatorFlagsMissingMarkersAndExcessiveImages() {
        val missingQ = Question(
            id = "q_missing",
            number = "1",
            type = QuestionType.SHORT,
            question = "缺图 [[SHIROHA_IMAGE:img_0099]]",
            answer = listOf("答")
        )
        val excessQ = Question(
            id = "q_excess",
            number = "2",
            type = QuestionType.SHORT,
            question = "多图",
            answer = listOf("答"),
            images = (1..7).map { img("img_000$it", "/tmp/p$it.png", it) }
        )
        val warnings = ImportValidator.validate(listOf(missingQ, excessQ))
        assertTrue(warnings.any { it.questionNumber == "1" && it.message.contains("img_0099") })
        assertTrue(warnings.any { it.questionNumber == "2" && it.message.contains("7 张图片") })
        assertTrue(ImportValidator.hasImageIssue(missingQ))
        assertTrue(ImportValidator.hasImageIssue(excessQ))
        assertFalse(ImportValidator.hasImageIssue(Question(id = "q_ok", number = "3", type = QuestionType.SHORT, question = "普通题", answer = listOf("答"))))
    }
}
