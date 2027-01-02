package com.yiqiu.shirohaquiz.importer.assets

import android.graphics.Bitmap
import com.yiqiu.shirohaquiz.importer.model.ImportDiagnostics
import com.yiqiu.shirohaquiz.importer.model.ImportResult
import com.yiqiu.shirohaquiz.importer.parser.ExcelQuestionTableParser
import org.junit.Assert.assertEquals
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
class QuestionImportAssetExtractorP1Test {

    private fun solidPng(color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            .also { bmp.recycle() }
    }

    private fun zipOf(entries: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }.toByteArray()

    @Test
    fun docxHandlesVmlAlternateContentFallbackTableAndSha256Dedup() {
        val context = RuntimeEnvironment.getApplication()
        val pngSame = solidPng(0xFF112233.toInt())
        val xml = """
            <w:document><w:body>
              <w:p><w:r><w:t>1. 看图：</w:t>
                <mc:AlternateContent>
                  <mc:Choice><w:drawing><a:blip r:embed="rId1"/></w:drawing></mc:Choice>
                  <mc:Fallback><v:shape><v:imagedata r:id="rId2"/></v:shape></mc:Fallback>
                </mc:AlternateContent>
              </w:r></w:p>
              <w:p><w:r><w:t>旧版VML：</w:t><v:shape><v:imagedata o:relid="rId2"/></v:shape></w:r></w:p>
              <w:tbl>
                <w:tr><w:tc><w:p><w:r><w:t>列A</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>列B</w:t></w:r></w:p></w:tc></w:tr>
                <w:tr><w:tc><w:p><w:r><w:t>值1</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>值2</w:t></w:r></w:p></w:tc></w:tr>
              </w:tbl>
              <w:p><w:r><w:t>答案：对</w:t></w:r></w:p>
            </w:body></w:document>
        """.trimIndent()
        // Reversed attribute order (Target before Id)
        val rels = """
            <Relationships>
              <Relationship Target="media/a.png" Id="rId1"/>
              <Relationship Target="media/b.png" Id="rId2"/>
            </Relationships>
        """.trimIndent()
        val docx = zipOf(
            mapOf(
                "word/document.xml" to xml.toByteArray(Charsets.UTF_8),
                "word/_rels/document.xml.rels" to rels.toByteArray(Charsets.UTF_8),
                "word/media/a.png" to pngSame,
                "word/media/b.png" to pngSame
            )
        )
        val res = QuestionImportAssetExtractor.decodeDetailed(context, docx, "vml_table.docx")
            as QuestionImportAssetExtractor.DecodeResult.Success
        try {
            val content = res.content
            // Fallback stripped: only 2 images (Choice rId1 + standalone VML rId2), NOT 3!
            assertEquals("mc:Fallback must be stripped", 2, content.images.size)
            assertEquals(
                "Identical media bytes must deduplicate to a single disk file",
                content.images[0].image.localPath,
                content.images[1].image.localPath
            )
            assertTrue("Word table should convert to Markdown table: ${content.text}", content.text.contains("| 列A | 列B |"))
            assertTrue("Markdown table separator present: ${content.text}", content.text.contains("| --- | --- |"))
            assertTrue("Table row present: ${content.text}", content.text.contains("| 值1 | 值2 |"))
        } finally {
            res.content.images.map { it.image.localPath }.distinct().forEach { File(it).delete() }
        }
    }

    @Test
    fun xlsxSupportsAnalysisColumnTwoCellSpanOneRowAndDispImg() {
        val context = RuntimeEnvironment.getApplication()
        val pngA = solidPng(0xFF00AA00.toInt())
        val pngB = solidPng(0xFFAA00AA.toInt())
        val sheet = """
            <worksheet xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheetData>
              <row r="1">
                <c r="A1" t="inlineStr"><is><t>题干</t></is></c>
                <c r="B1" t="inlineStr"><is><t>答案</t></is></c>
                <c r="C1" t="inlineStr"><is><t>解析</t></is></c>
              </row>
              <row r="2">
                <c r="A2" t="inlineStr"><is><t>第一题</t></is></c>
                <c r="B2" t="inlineStr"><is><t>正确</t></is></c>
                <c r="C2" t="inlineStr"><is><t>详见解析图</t></is></c>
              </row>
              <row r="3">
                <c r="A3"><f>_xlfn.DISPIMG("ID_ABC123",1)</f><v>=DISPIMG("ID_ABC123",1)</v></c>
                <c r="B3" t="inlineStr"><is><t>错误</t></is></c>
                <c r="C3" t="inlineStr"><is><t>无</t></is></c>
              </row>
            </sheetData><drawing r:id="rId1"/></worksheet>
        """.trimIndent()
        val sheetRels = """<Relationships><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing" Target="../drawings/drawing1.xml"/></Relationships>"""
        // twoCellAnchor anchored at row=1 col=2 (row 2 analysis column), spanning into row=2 (lastRow = row + 1)
        val drawing = """
            <xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <xdr:twoCellAnchor>
                <xdr:from><xdr:col>2</xdr:col><xdr:row>1</xdr:row></xdr:from>
                <xdr:to><xdr:col>2</xdr:col><xdr:row>2</xdr:row></xdr:to>
                <a:blip r:embed="rId1"/>
              </xdr:twoCellAnchor>
            </xdr:wsDr>
        """.trimIndent()
        val drawingRels = """<Relationships><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/analysis.png"/></Relationships>"""
        val cellImages = """
            <etc:cellImages xmlns:etc="http://www.wps.cn/officeDocument/2017/etCustomData" xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <etc:cellImage><xdr:pic><xdr:nvPicPr><xdr:cNvPr id="1" name="ID_ABC123"/></xdr:nvPicPr><xdr:blipFill><a:blip r:embed="rId1"/></xdr:blipFill></xdr:pic></etc:cellImage>
            </etc:cellImages>
        """.trimIndent()
        val cellImagesRels = """<Relationships><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/disp.png"/></Relationships>"""
        val xlsx = zipOf(
            mapOf(
                "xl/worksheets/sheet1.xml" to sheet.toByteArray(Charsets.UTF_8),
                "xl/worksheets/_rels/sheet1.xml.rels" to sheetRels.toByteArray(Charsets.UTF_8),
                "xl/drawings/drawing1.xml" to drawing.toByteArray(Charsets.UTF_8),
                "xl/drawings/_rels/drawing1.xml.rels" to drawingRels.toByteArray(Charsets.UTF_8),
                "xl/cellimages.xml" to cellImages.toByteArray(Charsets.UTF_8),
                "xl/_rels/cellimages.xml.rels" to cellImagesRels.toByteArray(Charsets.UTF_8),
                "xl/media/analysis.png" to pngA,
                "xl/media/disp.png" to pngB
            )
        )
        val res = QuestionImportAssetExtractor.decodeDetailed(context, xlsx, "wps_plus.xlsx")
            as QuestionImportAssetExtractor.DecodeResult.Success
        try {
            val content = res.content
            assertEquals("Both analysis anchor image and DISPIMG should attach", 2, content.images.size)
            val parsed = ExcelQuestionTableParser.parse(content.text)
            assertEquals(2, parsed.size)
            val bound = QuestionImageBinder.attach(
                ImportResult(parsed, "excel", emptyList(), ImportDiagnostics()),
                content.images
            )
            assertTrue("Row 2 analysis should hold analysis image marker", bound.questions[0].analysis.contains("[[SHIROHA_IMAGE:img_0001]]"))
            assertEquals(1, bound.questions[0].images.size)
            assertTrue("Row 3 stem should hold DISPIMG marker", bound.questions[1].question.contains("[[SHIROHA_IMAGE:img_0002]]"))
            assertEquals(1, bound.questions[1].images.size)
        } finally {
            res.content.images.map { it.image.localPath }.distinct().forEach { File(it).delete() }
        }
    }

    @Test
    fun markdownZipExtractsRelativeImagesAndRejectsBackupZipWithHint() {
        val context = RuntimeEnvironment.getApplication()
        val png = solidPng(0xFF0055FF.toInt())
        val mdZip = zipOf(
            mapOf(
                "bank/exam.md" to "1. 看图作答\n![ER](images/er.png)\n![Missing](images/none.png)\n答案：对".toByteArray(Charsets.UTF_8),
                "bank/images/er.png" to png
            )
        )
        val res = QuestionImportAssetExtractor.decodeDetailed(context, mdZip, "notes.zip")
            as QuestionImportAssetExtractor.DecodeResult.Success
        try {
            assertEquals(1, res.content.images.size)
            assertTrue(res.content.text.contains("[[SHIROHA_IMAGE:img_0001]]"))
            assertTrue(res.content.text.contains("图片缺失"))
            assertTrue(res.content.warnings.any { it.contains("none.png") })
        } finally {
            res.content.images.forEach { File(it.image.localPath).delete() }
        }

        val backupZip = zipOf(mapOf("backup.json" to "{}".toByteArray(Charsets.UTF_8)))
        val backupRes = QuestionImportAssetExtractor.decodeDetailed(context, backupZip, "backup.zip")
            as QuestionImportAssetExtractor.DecodeResult.Failure
        assertTrue(backupRes.userMessage.contains("备份 ZIP"))
    }
}
