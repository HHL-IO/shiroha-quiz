package com.yiqiu.shirohaquiz.ui.text

import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionImageProtocolTest {

    private val pngA = "data:image/png;base64,AAAA"
    private val pngB = "data:image/png;base64,BBBB"

    private fun img(id: String, src: String, order: Int = 1) = QuestionImage(
        id = id,
        localPath = src,
        sourceName = "$id.png",
        order = order
    )

    @Test
    fun markerHelpersParseAndAllocateStableIds() {
        val raw = "见 [[SHIROHA_IMAGE:img_0001]] 与 [[shiroha_image:img_0002]] 以及 ![x](data:image/png;base64,AAAA)"
        assertTrue(QuestionImageProtocol.hasImageMarker(raw))
        assertEquals(2, QuestionImageProtocol.extractMarkers(raw).size)
        assertEquals("img_0001", QuestionImageProtocol.extractMarkers(raw)[0].id)
        assertEquals(3, QuestionImageProtocol.collectTokenRanges(raw).size)
        assertEquals("img_0003", QuestionImageProtocol.nextImageId(listOf("img_0001"), raw))
        assertEquals("上文\n下文", QuestionImageProtocol.removeMarkerById("上文\n[[SHIROHA_IMAGE:img_0001]]\n下文", "img_0001"))
        assertEquals("[[SHIROHA_IMAGE:img_0001]]", QuestionImageProtocol.formatMarker("img_0001"))
        assertTrue(QuestionImageProtocol.isSafeMarkerId("img_0001"))
        assertFalse(QuestionImageProtocol.isSafeMarkerId("bad id/"))
    }

    @Test
    fun lookupSupportsExactIdAndOrdinalFallback() {
        val lookup = QuestionImageProtocol.buildLookup(
            listOf(img("custom_pic", pngA, 1), img("second_pic", pngB, 2))
        )
        assertEquals(pngA, QuestionImageProtocol.srcOf(QuestionImageProtocol.resolveImage(lookup, "custom_pic")!!))
        assertEquals(pngA, QuestionImageProtocol.srcOf(QuestionImageProtocol.resolveImage(lookup, "CUSTOM_PIC")!!))
        assertEquals(pngA, QuestionImageProtocol.srcOf(QuestionImageProtocol.resolveImage(lookup, "img_0001")!!))
        assertEquals(pngB, QuestionImageProtocol.srcOf(QuestionImageProtocol.resolveImage(lookup, "img_0002")!!))
        assertNull(QuestionImageProtocol.resolveImage(lookup, "img_0099"))
    }

    @Test
    fun maskMarkersSurvivesCodeFormatterAndInlineBlankSentinels() {
        val stem = "读图 [[SHIROHA_IMAGE:img_0001]] 后填空 ____，再见图 [[SHIROHA_IMAGE:img_0002]]"
        val masked = QuestionImageProtocol.maskMarkers(stem)
        assertTrue(masked.hasImages)
        assertEquals(2, masked.slots.size)
        assertFalse(QuestionImageProtocol.hasImageMarker(masked.text))

        val blankPlan = InlineBlankSupport.prepareInlineBlanks(
            rawText = masked.text,
            expectedCount = 1,
            autoDetectCode = true,
            mathRenderingActive = false
        )
        assertNotNull(blankPlan)
        assertEquals(1, blankPlan!!.expectedCount)
        val segments = JavaCodeFormatter.splitSegments(masked.text, true)
        val allText = segments.joinToString("") {
            when (it) {
                is RichTextSegment.Prose -> it.text
                is RichTextSegment.Code -> it.code
            }
        }
        assertEquals(masked.text, allText)
    }

    @Test
    fun analysisImagesAreIsolatedAndUnreferencedImagesFallBackOnce() {
        val images = listOf(
            img("img_0001", pngA, 1),
            img("img_0002", pngB, 2),
            img("img_0003", "data:image/png;base64,CCCC", 3)
        )
        val question = "读图 [[SHIROHA_IMAGE:img_0001]] 作答"
        val analysis = "解析见 [[SHIROHA_IMAGE:img_0002]]"
        val lookup = QuestionImageProtocol.buildLookup(images)
        val excluded = QuestionImageProtocol.collectExcludedImageRefs(question, analysis, lookup)
        assertTrue(excluded.ids.contains("img_0002"))
        assertFalse(excluded.srcs.contains(pngA))
        assertEquals(listOf("img_0003"), QuestionImageProtocol.unreferencedImageIds(question, analysis, images))
    }

    @Test
    fun compactDuplicateInlineImagesAvoidsDoubleStorage() {
        val images = listOf(img("img_0001", pngA, 1))
        val text = "前文 ![图]($pngA) 后文"
        assertEquals(
            "前文 [[SHIROHA_IMAGE:img_0001]] 后文",
            QuestionImageProtocol.compactDuplicateInlineImages(text, images)
        )
    }

    @Test
    fun convertRichHtmlCoversPtaTablesInputsAndImages() {
        val html = """
            <p>阅读下表并填空 <img src="$pngA" alt="E-R图"> </p>
            <table><tr><th>关系</th><th>主码</th></tr><tr><td>运动员</td><td><input type="text"></td></tr></table>
            <img src="https://example.edu.cn/fig.png" alt="附图">
        """.trimIndent()
        assertTrue(QuestionImageProtocol.hasRichHtmlStructure(html))
        val res = QuestionImageProtocol.convertRichHtmlToStructuredText(html)
        assertTrue(res.text.contains("[[SHIROHA_IMAGE:img_0001]]"))
        assertTrue(res.text.contains("[[SHIROHA_IMAGE:img_0002]]"))
        assertTrue(res.text.contains("| 关系 | 主码 |"))
        assertTrue(res.text.contains("____"))
        assertEquals(1, res.tableCount)
        assertEquals(1, res.inputCount)
        assertEquals(1, res.inlineImages.size)
        assertEquals(1, res.pendingImages.size)
        assertEquals("E-R图", res.inlineImages[0].alt)
        assertEquals("https://example.edu.cn/fig.png", res.pendingImages[0].src)
    }

    @Test
    fun decodeHtmlEntitiesKeepAmpersandsAndNumericCodes() {
        val html = "<p>A &amp; B &#65; &#x42; &nbsp;C</p>"
        val res = QuestionImageProtocol.convertRichHtmlToStructuredText(html)
        assertEquals("A & B A B  C", res.text)
    }

    @Test
    fun consecutiveRichHtmlConversionsDoNotCollideOnMarkerIds() {
        val firstHtml = """<p>题1：<img src="https://example.edu.cn/fig1.png" alt="图1"></p>"""
        val first = QuestionImageProtocol.convertRichHtmlToStructuredText(firstHtml)
        assertTrue(first.text.contains("[[SHIROHA_IMAGE:img_0001]]"))

        val secondHtml = """
            <p>题2：<img src="https://example.edu.cn/fig2.png" alt="图2"></p>
            <p>题3：<img src="https://example.edu.cn/fig3.png" alt="图3"></p>
        """.trimIndent()
        val second = QuestionImageProtocol.convertRichHtmlToStructuredText(
            secondHtml,
            existingIds = emptyList(),
            existingText = first.text
        )
        assertFalse("Second paste must not reuse img_0001: ${second.text}", second.text.contains("[[SHIROHA_IMAGE:img_0001]]"))
        assertTrue("Second paste should allocate img_0002: ${second.text}", second.text.contains("[[SHIROHA_IMAGE:img_0002]]"))
        assertTrue("Second paste should allocate img_0003: ${second.text}", second.text.contains("[[SHIROHA_IMAGE:img_0003]]"))
    }

    @Test
    fun convertRichHtmlHandlesLazyImgKatexAndPreCodeBlocks() {
        val html = """
            <p>观察公式 <span class="katex"><span class="katex-mathml"><math><semantics><annotation encoding="application/x-tex">x^2+y^2=1</annotation></semantics></math></span><span class="katex-html">x2+y2=1</span></span></p>
            <img src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7" data-src="https://cdn.example.com/real.png" alt="真实图">
            <pre><code>if (x &gt; 0) {
    return x;
}</code></pre>
        """.trimIndent()
        assertTrue(QuestionImageProtocol.hasRichHtmlStructure(html))
        val res = QuestionImageProtocol.convertRichHtmlToStructuredText(html)
        assertTrue("KaTeX should recover LaTeX inline math: ${res.text}", res.text.contains("\$x^2+y^2=1\$"))
        assertFalse("katex-html duplicate text must be dropped: ${res.text}", res.text.contains("x2+y2=1"))
        assertEquals(1, res.pendingImages.size)
        assertEquals("https://cdn.example.com/real.png", res.pendingImages[0].src)
        assertTrue("Code block fence and indentation preserved: ${res.text}", res.text.contains("```\nif (x > 0) {\n    return x;\n}\n```"))
    }
}
