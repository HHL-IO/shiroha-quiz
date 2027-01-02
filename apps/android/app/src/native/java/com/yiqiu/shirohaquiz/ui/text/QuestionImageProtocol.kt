package com.yiqiu.shirohaquiz.ui.text

import com.yiqiu.shirohaquiz.importer.assets.QuestionImageMarker
import com.yiqiu.shirohaquiz.importer.model.QuestionImage

/**
 * 图文题统一中间协议（纯 JVM，与 Web `plus-image.js` 对齐）。
 *
 * 正文/解析中的图片统一以 `[[SHIROHA_IMAGE:img_0001]]` 原位引用，
 * `Question.images` 仅保存一份资产。渲染前用 [maskMarkers] 将 marker 换成
 * 合法 Java 标识符哨兵 `__SHIROHA_IMG_0__`，从而穿透 JavaCodeFormatter、
 * InlineBlankSupport 与 MathText，不改动题库原文。
 */
object QuestionImageProtocol {
    const val SENTINEL_PREFIX = "__SHIROHA_IMG_"

    val markerRegex = Regex(
        """\[\[\s*SHIROHA_IMAGE\s*:\s*([A-Za-z0-9_-]{1,64})\s*\]\]""",
        setOf(RegexOption.IGNORE_CASE)
    )
    val sentinelRegex = Regex("""__SHIROHA_IMG_(\d+)__""")
    val markdownImageRegex = Regex(
        """!\[([^\]]{0,120})]\((data:image/(?:png|jpeg|jpg|gif|webp|bmp);base64,[^)]+)\)""",
        setOf(RegexOption.IGNORE_CASE)
    )
    val docxImageMarkerRegex = Regex("""\[\[DOCX_IMAGE_\d+\]\]""", setOf(RegexOption.IGNORE_CASE))
    val dataUriRegex = Regex(
        """^data:image/(?:png|jpeg|jpg|gif|webp|bmp);base64,[A-Za-z0-9+/=\r\n]+$""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val safeIdRegex = Regex("""^[A-Za-z0-9_-]{1,64}$""")
    private val ordinalIdRegex = Regex("""^img_0*(\d+)$""", RegexOption.IGNORE_CASE)
    private val standaloneLineRegex = Regex(
        """(?:^|\r?\n)[ \t]*\[\[\s*SHIROHA_IMAGE\s*:\s*([A-Za-z0-9_-]{1,64})\s*\]\][ \t]*(?=\r?\n|$)""",
        setOf(RegexOption.IGNORE_CASE)
    )

    data class MarkerHit(val raw: String, val id: String, val start: Int, val end: Int)

    data class MaskedText(
        val text: String,
        val slots: Map<String, String>,
        val hasImages: Boolean
    )

    data class ImageLookup(
        val byId: Map<String, QuestionImage>,
        val byOrder: Map<Int, QuestionImage>,
        val list: List<QuestionImage>
    )

    data class ExcludedRefs(
        val ids: Set<String> = emptySet(),
        val srcs: Set<String> = emptySet()
    )

    data class PendingImage(val id: String, val src: String, val alt: String)

    data class HtmlConversionResult(
        val text: String,
        val inlineImages: List<PendingImage> = emptyList(),
        val pendingImages: List<PendingImage> = emptyList(),
        val tableCount: Int = 0,
        val inputCount: Int = 0,
        val imageCount: Int = 0
    )

    fun srcOf(image: QuestionImage): String =
        listOf(image.localPath, image.dataUrlOrNull()).firstOrNull { it.isNotBlank() }.orEmpty()

    private fun QuestionImage.dataUrlOrNull(): String =
        if (dataUriRegex.matches(localPath)) localPath else ""

    fun formatMarker(id: String): String {
        val clean = id.trim()
        return if (clean.isEmpty()) "" else "[[SHIROHA_IMAGE:$clean]]"
    }

    fun isSafeMarkerId(id: String): Boolean = safeIdRegex.matches(id.trim())

    fun hasImageMarker(text: String): Boolean = markerRegex.containsMatchIn(text)

    fun hasAnyImageToken(text: String): Boolean =
        hasImageMarker(text) || markdownImageRegex.containsMatchIn(text) || docxImageMarkerRegex.containsMatchIn(text)

    fun extractMarkers(text: String): List<MarkerHit> =
        markerRegex.findAll(text).map { match ->
            MarkerHit(
                raw = match.value,
                id = match.groupValues[1],
                start = match.range.first,
                end = match.range.last + 1
            )
        }.toList()

    fun collectTokenRanges(text: String): List<IntRange> = buildList {
        markerRegex.findAll(text).forEach { add(it.range) }
        markdownImageRegex.findAll(text).forEach { add(it.range) }
        docxImageMarkerRegex.findAll(text).forEach { add(it.range) }
    }.sortedBy { it.first }

    fun canonicalize(text: String): String {
        if (!QuestionImageMarker.contains(text)) return text
        return QuestionImageMarker.canonicalize(text)
    }

    fun nextImageId(existingIds: List<String>, text: String): String {
        val used = HashSet<String>()
        var maxNum = 0
        fun record(rawId: String) {
            val id = rawId.trim()
            if (id.isEmpty()) return
            used.add(id.lowercase())
            val m = ordinalIdRegex.matchEntire(id)
            if (m != null) {
                val n = m.groupValues[1].toIntOrNull()
                if (n != null && n > maxNum) maxNum = n
            }
        }
        existingIds.forEach(::record)
        extractMarkers(text).forEach { record(it.id) }
        var n = maxNum + 1
        while (true) {
            val candidate = "img_${n.toString().padStart(4, '0')}"
            if (!used.contains(candidate.lowercase())) return candidate
            n++
        }
    }

    fun removeMarkerById(text: String, id: String): String {
        val clean = id.trim()
        if (clean.isEmpty()) return text
        val idPat = """\[\[\s*SHIROHA_IMAGE\s*:\s*${Regex.escape(clean)}\s*\]\]"""
        val standalone = Regex("""(?:^|\r?\n)[ \t]*$idPat[ \t]*(?=\r?\n|$)""", RegexOption.IGNORE_CASE)
        return text.replace(standalone, "")
            .replace(Regex(idPat, RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[ \t]{2,}"""), " ")
            .replace(Regex("""[ \t]+\n"""), "\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    fun removeStandaloneMarkerLines(text: String): String {
        if (!hasImageMarker(text)) return text
        return standaloneLineRegex.replace(text, "").trim()
    }

    fun buildLookup(images: List<QuestionImage>): ImageLookup {
        val byId = HashMap<String, QuestionImage>()
        val byOrder = HashMap<Int, QuestionImage>()
        val list = ArrayList<QuestionImage>()
        images.forEachIndexed { idx, image ->
            val src = srcOf(image)
            if (src.isBlank()) return@forEachIndexed
            val id = image.id.ifBlank { "img_${(idx + 1).toString().padStart(4, '0')}" }
            val normalized = if (id == image.id) image else image.copy(id = id)
            list.add(normalized)
            byId[id] = normalized
            byId[id.lowercase()] = normalized
            val order = if (image.order > 0) image.order else idx + 1
            byOrder.putIfAbsent(order, normalized)
        }
        return ImageLookup(byId, byOrder, list)
    }

    fun resolveImage(lookup: ImageLookup, id: String): QuestionImage? {
        val key = id.trim()
        if (key.isEmpty()) return null
        lookup.byId[key]?.let { return it }
        lookup.byId[key.lowercase()]?.let { return it }
        val ordinal = ordinalIdRegex.matchEntire(key)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        if (ordinal < 1) return null
        lookup.byOrder[ordinal]?.let { return it }
        return lookup.list.getOrNull(ordinal - 1)
    }

    /** 将题干中与 images 同源的内联 Markdown base64 图改写为 marker，避免同图双份存储。 */
    fun compactDuplicateInlineImages(text: String, images: List<QuestionImage>): String {
        if (!text.contains("data:image/") || images.isEmpty()) return text
        val srcToId = HashMap<String, String>()
        images.forEach { image ->
            val src = srcOf(image)
            if (dataUriRegex.matches(src) && isSafeMarkerId(image.id)) {
                srcToId.putIfAbsent(src, image.id.trim())
            }
        }
        if (srcToId.isEmpty()) return text
        return markdownImageRegex.replace(text) { match ->
            val src = match.groupValues[2]
            srcToId[src]?.let(::formatMarker) ?: match.value
        }
    }

    /**
     * 仅把解析字段引用的图片列入排除集（前提：同一 id/src 未被题干引用），
     * 防止答题前把解析配图泄露到题干或题尾兜底区。
     */
    fun collectExcludedImageRefs(
        questionText: String,
        excludeText: String,
        lookup: ImageLookup
    ): ExcludedRefs {
        if (excludeText.isBlank()) return ExcludedRefs()
        val questionIds = HashSet<String>()
        extractMarkers(questionText).forEach { hit ->
            questionIds.add(hit.id.lowercase())
            resolveImage(lookup, hit.id)?.let { questionIds.add(it.id.lowercase()) }
        }
        val excludedIds = HashSet<String>()
        val excludedSrcs = HashSet<String>()
        extractMarkers(excludeText).forEach { hit ->
            val idLow = hit.id.lowercase()
            val resolved = resolveImage(lookup, hit.id)
            if (questionIds.contains(idLow)) return@forEach
            if (resolved != null && questionIds.contains(resolved.id.lowercase())) return@forEach
            excludedIds.add(idLow)
            if (resolved != null) {
                excludedIds.add(resolved.id.lowercase())
                val src = srcOf(resolved)
                if (!questionText.contains(src)) excludedSrcs.add(src)
            }
        }
        lookup.list.forEach { image ->
            val src = srcOf(image)
            val idLow = image.id.lowercase()
            if (questionIds.contains(idLow) || questionText.contains(src)) return@forEach
            if (excludeText.contains(src) || excludeText.contains(formatMarker(image.id))) {
                excludedIds.add(idLow)
                excludedSrcs.add(src)
            }
        }
        return ExcludedRefs(excludedIds, excludedSrcs)
    }

    /**
     * 列出既未被题干原位引用、也未归属解析的图片 id（供题尾兜底展示）。
     */
    fun unreferencedImageIds(
        questionText: String,
        analysisText: String,
        images: List<QuestionImage>
    ): List<String> {
        if (images.isEmpty()) return emptyList()
        val lookup = buildLookup(images)
        val excluded = collectExcludedImageRefs(questionText, analysisText, lookup)
        val renderedIds = HashSet<String>()
        val renderedSrcs = HashSet<String>()
        extractMarkers(questionText).forEach { hit ->
            renderedIds.add(hit.id.lowercase())
            resolveImage(lookup, hit.id)?.let { resolved ->
                renderedIds.add(resolved.id.lowercase())
                renderedSrcs.add(srcOf(resolved))
            }
        }
        markdownImageRegex.findAll(questionText).forEach { renderedSrcs.add(it.groupValues[2]) }
        return lookup.list.filter { image ->
            val src = srcOf(image)
            val idLow = image.id.lowercase()
            !renderedIds.contains(idLow) &&
                !renderedSrcs.contains(src) &&
                !excluded.ids.contains(idLow) &&
                !excluded.srcs.contains(src) &&
                !questionText.contains(src)
        }.map { it.id }
    }

    /** 用合法标识符哨兵替换 marker，供 CodeRichText / InlineBlankSupport 安全穿透。 */
    fun maskMarkers(text: String): MaskedText {
        if (!hasAnyImageToken(text)) return MaskedText(text, emptyMap(), false)
        val normalized = canonicalize(text)
        val markers = extractMarkers(normalized)
        val out = StringBuilder()
        val slots = LinkedHashMap<String, String>()
        var cursor = 0
        for (hit in markers) {
            out.append(normalized, cursor, hit.start)
            val token = "$SENTINEL_PREFIX${slots.size}__"
            slots[token] = hit.id
            out.append(token)
            cursor = hit.end
        }
        out.append(normalized, cursor, normalized.length)
        return MaskedText(out.toString(), slots, slots.isNotEmpty())
    }

    /* ---- Universal Rich-Text HTML -> Markdown + [[SHIROHA_IMAGE:id]] ---- */

    private val skipHtmlTags = setOf("script", "style", "noscript", "template", "svg", "head", "meta", "link")
    private val blockHtmlTags = setOf(
        "p", "div", "li", "h1", "h2", "h3", "h4", "h5", "h6", "section",
        "article", "blockquote", "pre", "header", "footer", "figure", "figcaption",
        "ul", "ol", "dl", "dt", "dd"
    )
    private val nonTextInputTypes = setOf(
        "hidden", "checkbox", "radio", "button", "submit", "reset", "image", "file", "color", "range"
    )
    private val voidHtmlTags = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta",
        "param", "source", "track", "wbr"
    )
    private val htmlTokenRegex = Regex(
        """<!--[\s\S]*?-->|</?([A-Za-z][A-Za-z0-9:-]*)([^<>]*?)(\/?)>|([^<]+)"""
    )
    private val htmlAttrRegex = Regex(
        """([A-Za-z_:][A-Za-z0-9_.:-]*)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+)))?"""
    )
    private val htmlImgSrcRegex = Regex(
        """<img\b[^>]*\b(?:src|data-src|data-original|data-lazy-src)\s*=\s*(?:"[^"]+"|'[^']+'|[^\s>]+)""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val htmlTableRowRegex = Regex("""<table\b[^>]*>[\s\S]*?<tr\b""", RegexOption.IGNORE_CASE)
    private val htmlMathOrPreRegex = Regex("""<(?:math|pre)\b""", RegexOption.IGNORE_CASE)
    private val htmlInputRegex = Regex("""<input\b([^>]*)>""", setOf(RegexOption.IGNORE_CASE))
    private val htmlInputTypeRegex = Regex(
        """\btype\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
        setOf(RegexOption.IGNORE_CASE)
    )

    private data class HtmlNode(
        val tag: String,
        val attrs: Map<String, String>,
        val children: MutableList<HtmlNode> = ArrayList(),
        val text: String? = null
    )

    fun hasRichHtmlStructure(html: String): Boolean {
        val raw = html.trim()
        if (!raw.contains('<')) return false
        if (htmlTableRowRegex.containsMatchIn(raw)) return true
        if (htmlImgSrcRegex.containsMatchIn(raw)) return true
        if (htmlMathOrPreRegex.containsMatchIn(raw)) return true
        htmlInputRegex.findAll(raw).forEach { match ->
            val typeMatch = htmlInputTypeRegex.find(match.groupValues[1])
            val type = listOfNotNull(
                typeMatch?.groupValues?.get(1),
                typeMatch?.groupValues?.get(2),
                typeMatch?.groupValues?.get(3)
            ).firstOrNull()?.lowercase() ?: "text"
            if (!nonTextInputTypes.contains(type)) return true
        }
        return false
    }

    private fun decodeHtmlEntities(value: String): String = value
        .replace("&nbsp;", " ", ignoreCase = true)
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
        .replace("&quot;", "\"", ignoreCase = true)
        .replace(Regex("""&#39;|&apos;""", RegexOption.IGNORE_CASE), "'")
        .replace(Regex("""&#(\d+);""")) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 0..0x10FFFF) try {
                String(Character.toChars(code))
            } catch (_: IllegalArgumentException) {
                match.value
            } else match.value
        }
        .replace(Regex("""&#x([0-9a-f]+);""", RegexOption.IGNORE_CASE)) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code != null && code in 0..0x10FFFF) try {
                String(Character.toChars(code))
            } catch (_: IllegalArgumentException) {
                match.value
            } else match.value
        }
        .replace("&amp;", "&", ignoreCase = true)

    private fun parseAttrs(attrStr: String): Map<String, String> {
        val out = HashMap<String, String>()
        htmlAttrRegex.findAll(attrStr).forEach { match ->
            val value = listOfNotNull(match.groupValues.getOrNull(2), match.groupValues.getOrNull(3), match.groupValues.getOrNull(4))
                .firstOrNull().orEmpty()
            out[match.groupValues[1].lowercase()] = decodeHtmlEntities(value)
        }
        return out
    }

    private fun parseHtmlTree(html: String): HtmlNode {
        val root = HtmlNode("body", emptyMap())
        val stack = ArrayDeque<HtmlNode>()
        stack.addLast(root)
        htmlTokenRegex.findAll(html).forEach { match ->
            val token = match.value
            if (token.startsWith("<!--")) return@forEach
            val top = stack.last()
            if (match.groupValues[4].isNotEmpty()) {
                top.children.add(HtmlNode("", emptyMap(), text = decodeHtmlEntities(match.groupValues[4])))
                return@forEach
            }
            val tag = match.groupValues[1].lowercase()
            val isClose = token.startsWith("</")
            val isSelfClose = match.groupValues[3].isNotEmpty() || voidHtmlTags.contains(tag)
            if (isClose) {
                for (i in stack.size - 1 downTo 1) {
                    if (stack[i].tag == tag) {
                        while (stack.size > i) stack.removeLast()
                        break
                    }
                }
            } else {
                val el = HtmlNode(tag, parseAttrs(match.groupValues[2]))
                top.children.add(el)
                if (!isSelfClose) stack.addLast(el)
            }
        }
        return root
    }

    fun convertRichHtmlToStructuredText(
        html: String,
        existingIds: List<String> = emptyList(),
        existingText: String = ""
    ): HtmlConversionResult = HtmlConverter(existingIds, existingText).convert(html)

    private class HtmlConverter(
        existingIds: List<String>,
        existingText: String
    ) {
        private val allocatedIds = ArrayList(existingIds)
        private var emittedSoFar = existingText
        private val inlineImages = ArrayList<PendingImage>()
        private val pendingImages = ArrayList<PendingImage>()
        private val preBlocks = ArrayList<String>()
        private var tableCount = 0
        private var inputCount = 0
        private var imageCount = 0

        fun convert(html: String): HtmlConversionResult {
            var text = walk(parseHtmlTree(html), false)
                .replace("\r", "")
                .replace('\u00a0', ' ')
                .replace(Regex("""[ \t]+\n"""), "\n")
                .replace(Regex("""\n[ \t]+"""), "\n")
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
            preBlocks.forEachIndexed { index, block ->
                text = text.replace("__SHIROHA_PRE_BLOCK_${index}__", block)
            }
            return HtmlConversionResult(text, inlineImages, pendingImages, tableCount, inputCount, imageCount)
        }

        private fun resolveImgSrc(attrs: Map<String, String>): String {
            val rawSrc = attrs["src"]?.trim().orEmpty()
            val isPlaceholder = rawSrc.isEmpty() ||
                rawSrc.equals("about:blank", ignoreCase = true) ||
                rawSrc.startsWith("data:image/gif;base64,R0lGODlhAQAB", ignoreCase = true)
            if (!isPlaceholder) return rawSrc
            for (key in listOf("data-src", "data-original", "data-lazy-src", "data-url")) {
                val candidate = attrs[key]?.trim().orEmpty()
                if (candidate.isNotEmpty() && !candidate.equals("about:blank", ignoreCase = true)) {
                    return candidate
                }
            }
            return rawSrc
        }

        private fun findTexAnnotation(node: HtmlNode): String? {
            if (node.tag == "annotation") {
                val enc = node.attrs["encoding"]?.lowercase().orEmpty()
                if (enc.contains("tex") || enc.contains("latex")) {
                    val raw = extractRawText(node).trim()
                    if (raw.isNotEmpty()) return raw
                }
            }
            for (child in node.children) {
                findTexAnnotation(child)?.let { return it }
            }
            return null
        }

        private fun extractRawText(node: HtmlNode): String {
            node.text?.let { return it }
            if (skipHtmlTags.contains(node.tag)) return ""
            if (node.tag == "br") return "\n"
            val inner = node.children.joinToString("") { extractRawText(it) }
            return if (node.tag == "p" || node.tag == "div") "$inner\n" else inner
        }

        private fun allocateImg(src: String, alt: String): String {
            val id = nextImageId(allocatedIds, emittedSoFar)
            val cleanAlt = alt.trim().ifBlank { id }
            allocatedIds.add(id)
            emittedSoFar += " ${formatMarker(id)}"
            imageCount++
            val entry = PendingImage(id, src, cleanAlt)
            if (dataUriRegex.matches(src)) inlineImages.add(entry) else pendingImages.add(entry)
            return formatMarker(id)
        }

        private fun collectTableRows(node: HtmlNode, rows: MutableList<List<String>>) {
            if (skipHtmlTags.contains(node.tag)) return
            if (node.tag == "tr") {
                val cells = ArrayList<String>()
                node.children.forEach { child ->
                    if (child.tag == "th" || child.tag == "td") {
                        val rawCell = walk(child, true)
                            .replace(Regex("""\r?\n+"""), " ")
                            .replace(Regex("""[ \t\u00a0]+"""), " ")
                            .trim()
                            .replace("|", "\\|")
                        cells.add(rawCell)
                    }
                }
                if (cells.isNotEmpty()) rows.add(cells)
                return
            }
            node.children.forEach { collectTableRows(it, rows) }
        }

        private fun walk(node: HtmlNode, inTableCell: Boolean): String {
            node.text?.let { return it }
            val tag = node.tag
            if (skipHtmlTags.contains(tag)) return ""
            val classes = node.attrs["class"]?.split(Regex("""\s+""")).orEmpty()
            if ("katex-html" in classes) return ""
            if (tag == "math") {
                val tex = findTexAnnotation(node)
                if (tex != null) {
                    val isBlock = node.attrs["display"]?.equals("block", ignoreCase = true) == true
                    return if (isBlock) "\n\$\$\n$tex\n\$\$\n" else "\$$tex\$"
                }
            }
            if (tag == "pre") {
                val rawCode = extractRawText(node).replace("\r", "").trim('\n')
                if (rawCode.isBlank()) return ""
                val fenced = "```\n$rawCode\n```"
                val placeholder = "__SHIROHA_PRE_BLOCK_${preBlocks.size}__"
                preBlocks.add(fenced)
                return if (inTableCell) " $placeholder " else "\n$placeholder\n"
            }
            if (tag == "br") return if (inTableCell) " " else "\n"
            if (tag == "input") {
                val type = node.attrs["type"]?.lowercase() ?: "text"
                if (nonTextInputTypes.contains(type)) return ""
                inputCount++
                return "____"
            }
            if (tag == "img") {
                val src = resolveImgSrc(node.attrs)
                if (src.isEmpty()) return ""
                val w = node.attrs["width"]?.toIntOrNull() ?: 0
                val h = node.attrs["height"]?.toIntOrNull() ?: 0
                if (w in 1..16 && h in 1..16) return ""
                val marker = allocateImg(src, node.attrs["alt"] ?: node.attrs["title"] ?: "")
                return if (inTableCell) " $marker " else "\n$marker\n"
            }
            if (tag == "table") {
                val rows = ArrayList<List<String>>()
                collectTableRows(node, rows)
                if (rows.isEmpty()) return ""
                val maxCols = rows.maxOf { it.size }
                if (rows.size >= 2 && maxCols >= 2) {
                    tableCount++
                    fun pad(row: List<String>) = List(maxCols) { row.getOrNull(it) ?: "" }
                    val lines = buildList {
                        add("| ${pad(rows[0]).joinToString(" | ")} |")
                        add("| ${List(maxCols) { "---" }.joinToString(" | ")} |")
                        rows.drop(1).forEach { add("| ${pad(it).joinToString(" | ")} |") }
                    }
                    return if (inTableCell) lines.joinToString(" ") else "\n${lines.joinToString("\n")}\n"
                }
                return "\n" + rows.map { it.filter(String::isNotBlank).joinToString(" ") }.filter(String::isNotBlank).joinToString("\n") + "\n"
            }
            val inner = node.children.joinToString("") { walk(it, inTableCell) }
            return if (!inTableCell && blockHtmlTags.contains(tag)) "\n$inner\n" else inner
        }
    }
}
