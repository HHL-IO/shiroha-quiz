package com.yiqiu.shirohaquiz.importer.assets

import android.content.Context
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.QuizRepository
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuestionImageAssetManagerTest {
    private val onePixelPng = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAC0lEQVR4nGNgAAIAAAUAAXpeqz8AAAAASUVORK5CYII="
    )
    private val pngDataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(onePixelPng)

    @Test
    fun decodeDataUriRejectsNonImageAndInvalidPayload() {
        assertTrue(QuestionImageAssetManager.decodeDataUri(pngDataUri)?.contentEquals(onePixelPng) == true)
        assertNull(QuestionImageAssetManager.decodeDataUri("https://example.com/a.png"))
        assertNull(QuestionImageAssetManager.decodeDataUri("data:text/plain;base64,AAAA"))
    }

    @Test
    fun ingestDeduplicatesByIdentityAndKeepsSingleFile() {
        val context: Context = RuntimeEnvironment.getApplication()
        val dir = QuestionImageAssetManager.newSessionDir(context)
        val first = QuestionImageAssetManager.ingest(context, onePixelPng, "a.png", "img_0001", emptyList(), dir)
        assertNotNull(first)
        assertEquals(false, first!!.reused)

        val second = QuestionImageAssetManager.ingest(context, onePixelPng, "b.png", "img_0002", listOf(first.entry), dir)
        assertNotNull(second)
        assertEquals(true, second!!.reused)
        assertEquals("[[SHIROHA_IMAGE:img_0002]]", second.entry.marker)
        assertEquals(first.entry.image.localPath, second.entry.image.localPath)

        val files = dir.listFiles { f: File -> f.isFile } ?: emptyArray()
        assertEquals(1, files.size)
        val stats = QuestionImageAssetManager.measureStorage(context)
        assertTrue(stats.imageBytes >= onePixelPng.size)
        assertTrue(stats.imageCount >= 1)
    }

    @Test
    fun fetchRemoteImageRejectsUnsafeSchemes() {
        assertNull(QuestionImageAssetManager.fetchRemoteImage("file:///etc/passwd"))
        assertNull(QuestionImageAssetManager.fetchRemoteImage("javascript:alert(1)"))
        assertNull(QuestionImageAssetManager.fetchRemoteImage(""))
    }

    @Test
    fun importBankPersistsAnalysisBase64ImagesAndDeduplicatesWithinQuestion() {
        val context: Context = RuntimeEnvironment.getApplication()
        QuizRepository.resetForTesting()
        QuizRepository.init(context)
        try {
            val question = Question(
                id = "q_analysis_img",
                number = "1",
                type = QuestionType.SHORT,
                question = "看题干 [[SHIROHA_IMAGE:img_0001]] 并回答",
                options = emptyList(),
                answer = listOf("答"),
                analysis = "解析图1 ![解析图]($pngDataUri)\n重复图 ![重复]($pngDataUri)"
            )
            QuizRepository.importBank(context, "解析图落盘测试库", listOf(question))
            val saved = QuizRepository.banks.single { it.name == "解析图落盘测试库" }.questions.single()
            assertTrue("Question marker preserved", saved.question.contains("[[SHIROHA_IMAGE:img_0001]]"))
            assertTrue("Analysis data URI should be stripped", !saved.analysis.contains("data:image/"))
            assertTrue("Analysis should contain allocated marker", saved.analysis.contains("[[SHIROHA_IMAGE:img_0002]]"))
            assertEquals("Duplicate base64 in analysis should reuse single file", 1, saved.images.size)
            assertEquals("img_0002", saved.images.single().id)
            assertTrue("Persisted image file should exist on disk", File(saved.images.single().localPath).isFile)
        } finally {
            QuizRepository.resetForTesting()
        }
    }
}
