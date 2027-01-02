package com.yiqiu.shirohaquiz.importer

import android.graphics.Bitmap
import com.yiqiu.shirohaquiz.importer.assets.QuestionImageBinder
import com.yiqiu.shirohaquiz.importer.assets.QuestionImageMarker
import com.yiqiu.shirohaquiz.importer.assets.QuestionImportAssetExtractor
import com.yiqiu.shirohaquiz.importer.parser.AnswerParser
import com.yiqiu.shirohaquiz.importer.parser.QuizImportParser
import com.yiqiu.shirohaquiz.ui.text.QuestionImageProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DualFileImageImportTest {

    private fun solidPng(color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            .also { bmp.recycle() }
    }

    private fun buildDocx(bodyXml: String, media: Map<String, ByteArray>): ByteArray {
        val rels = buildString {
            append("""<Relationships>""")
            media.keys.forEachIndexed { idx, name ->
                append("""<Relationship Id="rId${idx + 1}" Target="media/$name"/>""")
            }
            append("""</Relationships>""")
        }
        return ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write("""<w:document><w:body>$bodyXml</w:body></w:document>""".toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("word/_rels/document.xml.rels"))
                zip.write(rels.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                media.forEach { (name, bytes) ->
                    zip.putNextEntry(ZipEntry("word/media/$name"))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
        }.toByteArray()
    }

    @Test
    fun dualFileDocxPreservesAndIsolatesStemAndAnalysisImages() {
        val context = RuntimeEnvironment.getApplication()
        val qDocx = buildDocx(
            bodyXml = """
                <w:p><w:r><w:t>1. 读题干图</w:t><w:drawing><a:blip r:embed="rId1"/></w:drawing></w:r></w:p>
                <w:p><w:r><w:t>A. 甲</w:t></w:r></w:p>
                <w:p><w:r><w:t>B. 乙</w:t></w:r></w:p>
            """.trimIndent(),
            media = mapOf("stem.png" to solidPng(0xFFFF0000.toInt()))
        )
        val aDocx = buildDocx(
            bodyXml = """
                <w:p><w:r><w:t>1. A</w:t></w:r></w:p>
                <w:p><w:r><w:t>解析：详见推导图</w:t><w:drawing><a:blip r:embed="rId1"/></w:drawing></w:r></w:p>
            """.trimIndent(),
            media = mapOf("analysis.png" to solidPng(0xFF0000FF.toInt()))
        )

        val qRes = QuestionImportAssetExtractor.decodeDetailed(context, qDocx, "questions.docx", markerPrefix = "img")
            as QuestionImportAssetExtractor.DecodeResult.Success
        val aRes = QuestionImportAssetExtractor.decodeDetailed(context, aDocx, "answers.docx", markerPrefix = "ans_img")
            as QuestionImportAssetExtractor.DecodeResult.Success

        try {
            assertEquals("[[SHIROHA_IMAGE:img_0001]]", qRes.content.images.single().marker)
            assertEquals("[[SHIROHA_IMAGE:ans_img_0001]]", aRes.content.images.single().marker)

            val parsed = QuizImportParser.parseDualText(qRes.content.text, aRes.content.text)
            val bound = QuestionImageBinder.attach(parsed, qRes.content.images + aRes.content.images)
            val q = bound.questions.single()

            assertTrue("Stem should contain img_0001: ${q.question}", q.question.contains("[[SHIROHA_IMAGE:img_0001]]"))
            assertTrue("Analysis should contain ans_img_0001: ${q.analysis}", q.analysis.contains("[[SHIROHA_IMAGE:ans_img_0001]]"))
            assertEquals(listOf("img_0001", "ans_img_0001"), q.images.map { it.id })

            val lookup = QuestionImageProtocol.buildLookup(q.images)
            val excludedFromStem = QuestionImageProtocol.collectExcludedImageRefs(q.question, q.analysis, lookup)
            assertTrue("Analysis image must be excluded from stem", "ans_img_0001" in excludedFromStem.ids)
            assertFalse("Stem image must stay visible in stem", "img_0001" in excludedFromStem.ids)
        } finally {
            (qRes.content.images + aRes.content.images).forEach { File(it.image.localPath).delete() }
        }
    }

    @Test
    fun answerParserKeepsStandaloneImageLinesWithoutAnalysisPrefix() {
        val raw = """
            1. A
            [[SHIROHA_IMAGE:ans_img_0001]]
            2. B
            [[SHIROHA_IMAGE:ans_img_0002]]
        """.trimIndent()
        val entries = AnswerParser.parse(raw)
        assertEquals(2, entries.size)
        assertEquals(listOf("A"), entries[0].answer)
        assertTrue(QuestionImageMarker.contains(entries[0].analysis))
        assertTrue(entries[0].analysis.contains("ans_img_0001"))
        assertEquals(listOf("B"), entries[1].answer)
        assertTrue(entries[1].analysis.contains("ans_img_0002"))
    }
}
