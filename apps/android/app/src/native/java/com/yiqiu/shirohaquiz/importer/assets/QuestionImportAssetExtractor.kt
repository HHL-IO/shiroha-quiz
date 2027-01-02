package com.yiqiu.shirohaquiz.importer.assets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.importer.parser.ExcelQuestionTableParser
import com.yiqiu.shirohaquiz.importer.parser.QuestionTextNormalizer
import com.yiqiu.shirohaquiz.importer.parser.TextImportDecoder
import com.yiqiu.shirohaquiz.util.SafeZipReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLDecoder
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Android-only importer helper for DOCX files that contain inline images.
 *
 * The normal parser still receives text. Images are represented in the text as stable markers,
 * then QuestionImageBinder removes those markers and attaches the extracted files to questions.
 */
object QuestionImportAssetExtractor {
    data class ImportedContent(
        val text: String,
        val images: List<ExtractedImportImage> = emptyList(),
        val warnings: List<String> = emptyList()
    )

    sealed class DecodeResult {
        data class Success(val content: ImportedContent) : DecodeResult()
        data class Failure(
            val userMessage: String,
            val technicalMessage: String? = null
        ) : DecodeResult()
    }

    data class ExtractedImportImage(
        val marker: String,
        val image: QuestionImage
    )

    private data class RawZipEntry(
        val name: String,
        val bytes: ByteArray
    )

    fun decode(context: Context, bytes: ByteArray, fileName: String, markerPrefix: String = "img"): ImportedContent? {
        return when (val result = decodeDetailed(context, bytes, fileName, markerPrefix)) {
            is DecodeResult.Success -> result.content
            is DecodeResult.Failure -> null
        }
    }

    fun decodeDetailed(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        markerPrefix: String = "img"
    ): DecodeResult {
        if (bytes.isEmpty()) return DecodeResult.Success(ImportedContent(""))
        val lowerName = fileName.lowercase(Locale.ROOT)
        return when {
            lowerName.endsWith(".docx") || (looksLikeDocx(bytes) && !lowerName.endsWith(".xlsx") && !lowerName.endsWith(".zip")) ->
                decodeDocxWithImagesDetailed(context, bytes, fileName, markerPrefix)
            lowerName.endsWith(".xlsx") ->
                decodeXlsxWithImagesDetailed(context, bytes, fileName, markerPrefix)
            lowerName.endsWith(".zip") || looksLikeDocx(bytes) -> {
                val probe = runCatching { readZipEntries(bytes) }.getOrNull()
                when {
                    probe?.any { it.name == "word/document.xml" } == true ->
                        decodeDocxWithImagesDetailed(context, bytes, fileName, markerPrefix)
                    probe?.any { it.name.startsWith("xl/worksheets/") } == true ->
                        decodeXlsxWithImagesDetailed(context, bytes, fileName, markerPrefix)
                    else -> decodeMarkdownZipDetailed(context, bytes, fileName, markerPrefix, probe)
                }
            }
            else -> TextImportDecoder.decodeDetailed(bytes, fileName).toImportedContentResult()
        }
    }

    private fun decodeXlsxWithImagesDetailed(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        markerPrefix: String = "img"
    ): DecodeResult {
        val textFallback = { TextImportDecoder.decodeDetailed(bytes, fileName).toImportedContentResult() }
        val entries = runCatching { readZipEntries(bytes) }.getOrElse { return textFallback() }
        val byPath = entries.associateBy { it.name }
        val markerColumns = mutableMapOf<String, Int>()
        val markersBySheetRow = mutableMapOf<String, MutableMap<Int, MutableList<String>>>()
        val dispImgMarkers = mutableMapOf<String, String>()
        val extracted = mutableListOf<ExtractedImportImage>()
        val locations = mutableMapOf<String, String>()
        val warnings = mutableListOf<String>()
        val digestCache = mutableMapOf<String, QuestionImage>()
        val sessionDir = File(context.filesDir, "question_assets/import_${UUID.randomUUID()}").apply { mkdirs() }

        fun saveOrReuseImage(sourceName: String, rawBytes: ByteArray): QuestionImage {
            val order = extracted.size + 1
            val digest = sha256Hex(rawBytes)
            val cached = digestCache[digest]
            if (cached != null && File(cached.localPath).isFile) {
                return cached.copy(
                    id = "${markerPrefix}_${order.toString().padStart(4, '0')}",
                    sourceName = sourceName,
                    order = order
                )
            }
            val saved = saveQuestionImage(sessionDir, sourceName, order, rawBytes)
            val withId = saved.copy(id = "${markerPrefix}_${order.toString().padStart(4, '0')}")
            digestCache[digest] = withId
            return withId
        }

        // 1. Floating drawing anchors (oneCellAnchor / twoCellAnchor)
        entries.filter { it.name.matches(Regex("""xl/worksheets/sheet\d+\.xml""")) }.forEach { sheet ->
            val sheetXml = sheet.bytes.toString(Charsets.UTF_8)
            val sheetName = sheet.name.substringAfterLast('/')
            val sheetRelsPath = sheet.name.replaceAfterLast('/', "_rels/$sheetName.rels")
            val sheetRels = parseXlsxRelationships(byPath[sheetRelsPath]?.bytes?.toString(Charsets.UTF_8).orEmpty())
            val drawingIds = Regex("""<(?:\w+:)?drawing\b[^>]*\br:id="([^"]+)"""")
                .findAll(sheetXml).map { it.groupValues[1] }.toList()
            drawingIds.forEach drawingLoop@ { drawingId ->
                val relation = sheetRels[drawingId] ?: return@drawingLoop
                if (!relation.first.endsWith("/drawing")) return@drawingLoop
                val drawingPath = resolveXlsxPart(sheet.name, relation.second) ?: return@drawingLoop
                val drawingXml = byPath[drawingPath]?.bytes?.toString(Charsets.UTF_8) ?: return@drawingLoop
                val drawingName = drawingPath.substringAfterLast('/')
                val drawingRelsPath = drawingPath.replaceAfterLast('/', "_rels/$drawingName.rels")
                val mediaRels = parseXlsxRelationships(byPath[drawingRelsPath]?.bytes?.toString(Charsets.UTF_8).orEmpty())
                val anchors = Regex("""<(?:\w+:)?(?:oneCellAnchor|twoCellAnchor)\b[\s\S]*?</(?:\w+:)?(?:oneCellAnchor|twoCellAnchor)>""")
                    .findAll(drawingXml)
                anchors.forEach anchorLoop@ { match ->
                    val anchor = match.value
                    val row = Regex("""<(?:\w+:)?from>\s*[\s\S]*?<(?:\w+:)?row>(\d+)</(?:\w+:)?row>""")
                        .find(anchor)?.groupValues?.get(1)?.toIntOrNull()?.plus(1)
                    val lastRow = Regex("""<(?:\w+:)?to>\s*[\s\S]*?<(?:\w+:)?row>(\d+)</(?:\w+:)?row>""")
                        .find(anchor)?.groupValues?.get(1)?.toIntOrNull()?.plus(1)
                    val location = "$sheetName 第 ${row ?: "?"} 行"
                    val embed = Regex("""<(?:\w+:)?blip\b[^>]*\br:embed="([^"]+)"""")
                        .find(anchor)?.groupValues?.get(1)
                    if (embed == null) {
                        warnings += "$location：图片未内嵌或使用外部链接，需人工核对"
                        return@anchorLoop
                    }
                    if (row == null || row < 1) {
                        warnings += "$location：图片锚点无效，需人工核对"
                        return@anchorLoop
                    }
                    if (lastRow != null && lastRow > row + 1) {
                        warnings += "$location：图片跨第 ${row}–${lastRow} 行，已暂归第 $row 行，请核对归属"
                    }
                    val mediaRel = mediaRels[embed]
                    val mediaPath = mediaRel?.takeIf { it.first.endsWith("/image") }
                        ?.let { resolveXlsxPart(drawingPath, it.second) }
                    val media = mediaPath?.takeIf { it.startsWith("xl/media/") }?.let(byPath::get)
                    if (media == null || !media.name.lowercase(Locale.ROOT).matches(Regex(""".*\.(png|jpe?g|webp|gif|bmp)"""))) {
                        warnings += "$location：图片资源缺失或格式不支持"
                        return@anchorLoop
                    }
                    val markerId = "${markerPrefix}_${(extracted.size + 1).toString().padStart(4, '0')}"
                    val marker = QuestionImageMarker.canonical(markerId)
                    val image = runCatching { saveOrReuseImage(File(media.name).name, media.bytes) }.getOrNull()
                    if (image?.width == null || image.height == null) {
                        image?.localPath?.let { path ->
                            if (digestCache.values.count { it.localPath == path } <= 1) File(path).delete()
                        }
                        warnings += "$location：图片无法解码"
                        return@anchorLoop
                    }
                    extracted += ExtractedImportImage(marker, image)
                    locations[marker] = location
                    Regex("""<(?:\w+:)?from>[\s\S]*?<(?:\w+:)?col>(\d+)</(?:\w+:)?col>""")
                        .find(anchor)?.groupValues?.get(1)?.toIntOrNull()?.let { markerColumns[marker] = it }
                    markersBySheetRow.getOrPut(sheet.name) { mutableMapOf() }
                        .getOrPut(row) { mutableListOf() }.add(marker)
                }
            }
        }

        // 2. WPS / Excel 365 cellimages.xml (DISPIMG("ID_xxx", 1))
        val cellImagesEntry = byPath["xl/cellimages.xml"]
        if (cellImagesEntry != null) {
            val cellImagesXml = cellImagesEntry.bytes.toString(Charsets.UTF_8)
            val cellRels = parseXlsxRelationships(byPath["xl/_rels/cellimages.xml.rels"]?.bytes?.toString(Charsets.UTF_8).orEmpty())
            val cellImageBlocks = Regex("""<(?:\w+:)?cellImage\b[\s\S]*?</(?:\w+:)?cellImage>""")
                .findAll(cellImagesXml).toList()
                .ifEmpty { Regex("""<(?:\w+:)?pic\b[\s\S]*?</(?:\w+:)?pic>""").findAll(cellImagesXml).toList() }
            cellImageBlocks.forEach cellImgLoop@ { blockMatch ->
                val block = blockMatch.value
                val idAttr = Regex("""<(?:\w+:)?cNvPr\b[^>]*\bname="([^"]+)"""").find(block)?.groupValues?.get(1)
                    ?: Regex("""\bname="(ID_[^"]+)"""").find(block)?.groupValues?.get(1)
                    ?: return@cellImgLoop
                val embed = Regex("""<(?:\w+:)?blip\b[^>]*\br:embed="([^"]+)"""").find(block)?.groupValues?.get(1)
                    ?: return@cellImgLoop
                val mediaRel = cellRels[embed] ?: return@cellImgLoop
                val mediaPath = resolveXlsxPart("xl/cellimages.xml", mediaRel.second) ?: return@cellImgLoop
                val media = byPath[mediaPath] ?: return@cellImgLoop
                if (!media.name.lowercase(Locale.ROOT).matches(Regex(""".*\.(png|jpe?g|webp|gif|bmp)"""))) return@cellImgLoop
                val markerId = "${markerPrefix}_${(extracted.size + 1).toString().padStart(4, '0')}"
                val marker = QuestionImageMarker.canonical(markerId)
                val image = runCatching { saveOrReuseImage(File(media.name).name, media.bytes) }.getOrNull()
                if (image?.width == null || image.height == null) return@cellImgLoop
                extracted += ExtractedImportImage(marker, image)
                locations[marker] = "DISPIMG($idAttr)"
                dispImgMarkers[idAttr] = marker
            }
        }

        if (extracted.isEmpty()) {
            sessionDir.delete()
            return when (val fallback = textFallback()) {
                is DecodeResult.Success -> fallback.copy(content = fallback.content.copy(warnings = warnings))
                is DecodeResult.Failure -> fallback
            }
        }
        val text = TextImportDecoder.decodeXlsxWithMarkers(bytes, markersBySheetRow, markerColumns, dispImgMarkers) ?: run {
            extracted.map { it.image.localPath }.distinct().forEach { File(it).delete() }
            sessionDir.delete()
            return textFallback()
        }
        val parsedQuestions = ExcelQuestionTableParser.parse(text)
        val attached = extracted.filter { image ->
            parsedQuestions.any { q ->
                q.question.contains(image.marker) ||
                    q.analysis.contains(image.marker) ||
                    q.options.any { it.text.contains(image.marker) }
            }
        }
        val attachedPaths = attached.map { it.image.localPath }.toSet()
        extracted.filterNot { it in attached }.forEach {
            if (it.image.localPath !in attachedPaths) File(it.image.localPath).delete()
            warnings += "${locations[it.marker]}：图片未能对应标准表格题目，需人工核对"
        }
        if (attached.isEmpty()) sessionDir.delete()
        return DecodeResult.Success(ImportedContent(text, attached, warnings))
    }

    private fun decodeMarkdownZipDetailed(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        markerPrefix: String = "img",
        preloadedEntries: List<RawZipEntry>? = null
    ): DecodeResult {
        val entries = preloadedEntries ?: runCatching { readZipEntries(bytes) }.getOrElse { error ->
            return DecodeResult.Failure(
                userMessage = "ZIP 压缩包无法读取，可能已损坏。",
                technicalMessage = error.message
            )
        }
        val validEntries = entries.filterNot { entry ->
            val clean = entry.name.replace('\\', '/')
            clean.startsWith("__MACOSX/") || clean.split('/').any { it.startsWith('.') && it != "." && it != ".." }
        }
        val mdEntries = validEntries.filter { it.name.lowercase(Locale.ROOT).endsWith(".md") }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
        if (mdEntries.isEmpty()) {
            val isBackup = validEntries.any {
                val base = it.name.substringAfterLast('/').lowercase(Locale.ROOT)
                base == "backup.json" || base == "banks.json"
            }
            return if (isBackup) {
                DecodeResult.Failure("这是题库备份 ZIP，请到 设置 → 数据管理 恢复备份。")
            } else {
                DecodeResult.Failure("ZIP 中未找到可用的 Markdown（.md）题库文件。")
            }
        }

        val imageEntries = validEntries.filter {
            it.name.lowercase(Locale.ROOT).matches(Regex(""".*\.(png|jpe?g|webp|gif|bmp)$"""))
        }
        val byLowerPath = imageEntries.associateBy { it.name.replace('\\', '/').lowercase(Locale.ROOT) }
        val byBaseName = imageEntries.groupBy { it.name.replace('\\', '/').substringAfterLast('/').lowercase(Locale.ROOT) }

        val sessionDir = File(context.filesDir, "question_assets/import_mdzip_${UUID.randomUUID()}").apply { mkdirs() }
        val extracted = mutableListOf<ExtractedImportImage>()
        val warnings = mutableListOf<String>()
        val digestCache = mutableMapOf<String, QuestionImage>()
        val pathToMarker = mutableMapOf<String, String>()
        val mdImageRegex = Regex("""!\[([^\]]*)]\(([^)]+)\)""")
        var order = 0

        fun resolveZipImage(mdPath: String, rawRef: String): RawZipEntry? {
            val trimmed = rawRef.trim().substringBefore(" \"").trim('<', '>')
            if (trimmed.isEmpty() || trimmed.startsWith("http://", true) ||
                trimmed.startsWith("https://", true) || trimmed.startsWith("data:image/", true)
            ) return null
            val decoded = runCatching { URLDecoder.decode(trimmed.replace("+", "%2B"), "UTF-8") }
                .getOrDefault(trimmed)
                .replace('\\', '/')
                .substringBefore('?')
                .substringBefore('#')
            val mdDir = mdPath.replace('\\', '/').substringBeforeLast('/', "")
            val combined = if (mdDir.isBlank() || decoded.startsWith('/')) decoded.removePrefix("/") else "$mdDir/$decoded"
            val parts = mutableListOf<String>()
            combined.split('/').forEach { part ->
                when (part) {
                    "", "." -> Unit
                    ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                    else -> parts += part
                }
            }
            val normalized = parts.joinToString("/").lowercase(Locale.ROOT)
            byLowerPath[normalized]?.let { return it }
            byLowerPath[decoded.removePrefix("./").removePrefix("/").lowercase(Locale.ROOT)]?.let { return it }
            val base = decoded.substringAfterLast('/').lowercase(Locale.ROOT)
            return byBaseName[base]?.singleOrNull()
        }

        val combinedMarkdown = mdEntries.joinToString("\n\n") { mdEntry ->
            val rawMd = mdEntry.bytes.toString(Charsets.UTF_8)
                .removePrefix("\uFEFF")
                .replace("\r\n", "\n")
                .replace('\r', '\n')
            mdImageRegex.replace(rawMd) { match ->
                val ref = match.groupValues[2].trim()
                if (ref.startsWith("data:image/", ignoreCase = true) ||
                    ref.startsWith("http://", ignoreCase = true) ||
                    ref.startsWith("https://", ignoreCase = true)
                ) {
                    return@replace match.value
                }
                val resolved = resolveZipImage(mdEntry.name, ref)
                if (resolved == null) {
                    warnings += "${mdEntry.name}：图片未找到（${ref.take(80)}）"
                    return@replace "【图片缺失：${match.groupValues[1].ifBlank { ref.take(40) }}】"
                }
                val canonicalKey = resolved.name.lowercase(Locale.ROOT)
                pathToMarker[canonicalKey]?.let { return@replace it }
                order += 1
                val markerId = "${markerPrefix}_${order.toString().padStart(4, '0')}"
                val marker = QuestionImageMarker.canonical(markerId)
                val digest = sha256Hex(resolved.bytes)
                val cached = digestCache[digest]
                val image = if (cached != null && File(cached.localPath).isFile) {
                    cached.copy(id = markerId, sourceName = File(resolved.name).name, order = order)
                } else {
                    saveQuestionImage(sessionDir, File(resolved.name).name, order, resolved.bytes)
                        .copy(id = markerId)
                        .also { digestCache[digest] = it }
                }
                extracted += ExtractedImportImage(marker, image)
                pathToMarker[canonicalKey] = marker
                marker
            }
        }.replace(Regex("""\n{3,}"""), "\n\n").trim()

        if (extracted.isEmpty()) sessionDir.delete()
        if (combinedMarkdown.isBlank()) {
            return DecodeResult.Failure("Markdown 题库文件为空。")
        }
        return DecodeResult.Success(ImportedContent(combinedMarkdown, extracted, warnings))
    }

    private fun parseXlsxRelationships(xml: String): Map<String, Pair<String, String>> =
        Regex("""<Relationship\b[^>]*>""").findAll(xml).mapNotNull { match ->
            val attrs = Regex("""\b([A-Za-z]+)="([^"]*)"""").findAll(match.value)
                .associate { it.groupValues[1] to it.groupValues[2] }
            val id = attrs["Id"] ?: return@mapNotNull null
            if (attrs["TargetMode"].equals("External", ignoreCase = true)) return@mapNotNull null
            id to ((attrs["Type"].orEmpty()) to (attrs["Target"].orEmpty()))
        }.toMap()

    private fun resolveXlsxPart(base: String, target: String): String? {
        if (target.isBlank() || target.contains(':') || target.startsWith("//")) return null
        val raw = if (target.startsWith('/')) target.removePrefix("/") else base.substringBeforeLast('/') + "/" + target
        val parts = mutableListOf<String>()
        raw.replace('\\', '/').split('/').forEach { part ->
            when (part) {
                "", "." -> Unit
                ".." -> if (parts.isEmpty()) return null else parts.removeAt(parts.lastIndex)
                else -> parts += part
            }
        }
        return parts.joinToString("/").takeIf { it.startsWith("xl/") }
    }

    private fun decodeDocxWithImagesDetailed(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        markerPrefix: String = "img"
    ): DecodeResult {
        val entries = runCatching { readZipEntries(bytes) }.getOrElse { error ->
            return DecodeResult.Failure(
                userMessage = "文件无法读取，可能已损坏。请重新导出或另存为 docx 后再试。",
                technicalMessage = error.message
            )
        }
        val rawDocumentXml = entries.firstOrNull { it.name == "word/document.xml" }?.bytes?.toString(Charsets.UTF_8)
            ?: return TextImportDecoder.decodeDetailed(bytes, fileName).toImportedContentResult()
        // Strip Office compatibility fallback blocks so AlternateContent images are not extracted twice.
        val documentXml = Regex("""<mc:Fallback\b[\s\S]*?</mc:Fallback>""", RegexOption.IGNORE_CASE)
            .replace(rawDocumentXml, "")
        val relationshipsXml = entries.firstOrNull { it.name == "word/_rels/document.xml.rels" }?.bytes?.toString(Charsets.UTF_8).orEmpty()
        val relationshipTargets = parseRelationships(relationshipsXml)
        val mediaByName = entries
            .filter { it.name.startsWith("word/media/") }
            .associateBy { it.name }

        if (mediaByName.isEmpty()) {
            return TextImportDecoder.decodeDetailed(bytes, fileName).toImportedContentResult()
        }

        val sessionDir = File(context.filesDir, "question_assets/import_${UUID.randomUUID()}").apply { mkdirs() }
        val extracted = mutableListOf<ExtractedImportImage>()
        val digestCache = mutableMapOf<String, QuestionImage>()
        val builder = StringBuilder()
        var order = 0

        val imageTagRegex = Regex(
            """<a:blip\b[^>]*\br:embed="([^"]+)"[^>]*>|<v:imagedata\b[^>]*\b(?:r:id|o:relid)="([^"]+)"[^>]*>""",
            RegexOption.IGNORE_CASE
        )

        fun processParagraph(paragraphXml: String): String {
            val markers = mutableMapOf<String, String>()
            imageTagRegex.findAll(paragraphXml).forEach { hit ->
                val relationId = hit.groupValues[1].ifBlank { hit.groupValues[2] }
                if (relationId.isBlank() || relationId in markers) return@forEach
                val target = relationshipTargets[relationId] ?: return@forEach
                val mediaName = normalizeWordTarget(target)
                val imageBytes = mediaByName[mediaName]?.bytes ?: return@forEach
                order += 1
                val markerId = "${markerPrefix}_${order.toString().padStart(4, '0')}"
                val marker = QuestionImageMarker.canonical(markerId)
                val digest = sha256Hex(imageBytes)
                val cached = digestCache[digest]
                val image = if (cached != null && File(cached.localPath).isFile) {
                    cached.copy(id = markerId, sourceName = File(mediaName).name, order = order)
                } else {
                    saveQuestionImage(
                        dir = sessionDir,
                        sourceName = File(mediaName).name,
                        order = order,
                        bytes = imageBytes
                    ).copy(id = markerId).also { digestCache[digest] = it }
                }
                extracted += ExtractedImportImage(marker = marker, image = image)
                markers[relationId] = marker
            }
            val withMarkers = imageTagRegex.replace(paragraphXml) { hit ->
                val relId = hit.groupValues[1].ifBlank { hit.groupValues[2] }
                val marker = markers[relId]
                if (marker == null) hit.value else hit.value + "<w:t> $marker </w:t>"
            }
            val paragraphText = extractTextFromParagraph(withMarkers).trimEnd()
            val missing = markers.values.filter { it !in paragraphText }
            return buildString {
                if (paragraphText.isNotBlank()) append(paragraphText)
                missing.forEach { m ->
                    if (isNotEmpty()) append('\n')
                    append(m)
                }
            }
        }

        fun processTable(tableXml: String): String {
            val rows = mutableListOf<List<String>>()
            Regex("""<w:tr\b[\s\S]*?</w:tr>""").findAll(tableXml).forEach { rowMatch ->
                val cells = mutableListOf<String>()
                Regex("""<w:tc\b[\s\S]*?</w:tc>""").findAll(rowMatch.value).forEach { cellMatch ->
                    val cellText = Regex("""<w:p\b[\s\S]*?</w:p>""")
                        .findAll(cellMatch.value)
                        .map { processParagraph(it.value).trim() }
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                    cells.add(cellText)
                }
                if (cells.any { it.isNotBlank() }) rows.add(cells)
            }
            if (rows.isEmpty()) return ""
            val maxCols = rows.maxOf { it.size }
            val hasNestedQuizStructure = rows.any { row ->
                row.any { cell ->
                    '\n' in cell ||
                        Regex("""^(?:[A-H]\s*[.、．:：)）]|\d{1,3}\s*[.、．:：)）])""").containsMatchIn(cell.trim())
                }
            }
            return if (rows.size >= 2 && maxCols >= 2 && !hasNestedQuizStructure) {
                fun pad(row: List<String>) = List(maxCols) { row.getOrNull(it).orEmpty().replace("|", "\\|").trim() }
                buildList {
                    add("| ${pad(rows[0]).joinToString(" | ")} |")
                    add("| ${List(maxCols) { "---" }.joinToString(" | ") } |")
                    rows.drop(1).forEach { add("| ${pad(it).joinToString(" | ")} |") }
                }.joinToString("\n")
            } else {
                rows.flatten().filter { it.isNotBlank() }.joinToString("\n")
            }
        }

        val bodyXml = Regex("""<w:body\b[^>]*>([\s\S]*)</w:body>""").find(documentXml)?.groupValues?.get(1) ?: documentXml
        val topLevelTables = findTopLevelBlockRanges(bodyXml, "w:tbl")
        var cursor = 0
        val paragraphRegex = Regex("""<w:p\b[\s\S]*?</w:p>""")

        fun appendParagraphChunk(chunk: String) {
            paragraphRegex.findAll(chunk).forEach { match ->
                val text = processParagraph(match.value)
                if (text.isNotBlank()) builder.append(text).append('\n')
            }
        }

        topLevelTables.forEach { range ->
            if (range.first > cursor) appendParagraphChunk(bodyXml.substring(cursor, range.first))
            val tableText = processTable(bodyXml.substring(range.first, range.last + 1))
            if (tableText.isNotBlank()) builder.append(tableText).append('\n')
            cursor = range.last + 1
        }
        if (cursor < bodyXml.length) appendParagraphChunk(bodyXml.substring(cursor))

        val normalized = QuestionTextNormalizer.normalize(builder.toString())
        return if (normalized.isBlank()) {
            sessionDir.delete()
            TextImportDecoder.decodeDetailed(bytes, fileName).toImportedContentResult()
        } else {
            if (extracted.isEmpty()) sessionDir.delete()
            DecodeResult.Success(ImportedContent(normalized, extracted))
        }
    }

    private fun findTopLevelBlockRanges(xml: String, tagName: String): List<IntRange> {
        val tokenRegex = Regex("""<(/?)$tagName(?:\s[^>]*)?>""")
        val ranges = mutableListOf<IntRange>()
        var depth = 0
        var start = -1
        tokenRegex.findAll(xml).forEach { match ->
            val isClose = match.groupValues[1] == "/"
            val isSelfClose = !isClose && match.value.endsWith("/>")
            if (isSelfClose) return@forEach
            if (!isClose) {
                if (depth == 0) start = match.range.first
                depth++
            } else if (depth > 0) {
                depth--
                if (depth == 0 && start >= 0) {
                    ranges.add(start..match.range.last)
                    start = -1
                }
            }
        }
        return ranges
    }

    private fun TextImportDecoder.DecodeResult.toImportedContentResult(): DecodeResult {
        return when (this) {
            is TextImportDecoder.DecodeResult.Success -> DecodeResult.Success(ImportedContent(text))
            is TextImportDecoder.DecodeResult.Failure -> DecodeResult.Failure(userMessage, technicalMessage)
        }
    }

    private fun readZipEntries(bytes: ByteArray): List<RawZipEntry> {
        val maxTotalSize = 50L * 1024 * 1024
        val maxEntrySize = 10L * 1024 * 1024
        val maxEntries = 500
        var totalSize = 0L
        return buildList {
            ZipInputStream(bytes.inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    if (size >= maxEntries) break
                    val name = SafeZipReader.normalizeEntryName(entry.name)
                    val data = SafeZipReader.readEntryBytes(
                        zip = zip,
                        entry = entry,
                        maxSize = maxEntrySize,
                        maxTotalRemaining = maxTotalSize - totalSize
                    )
                    totalSize += data.size
                    add(RawZipEntry(name, data))
                }
            }
        }
    }

    private fun looksLikeDocx(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 'P'.code.toByte() &&
            bytes[1] == 'K'.code.toByte() &&
            bytes[2] == 3.toByte() &&
            bytes[3] == 4.toByte()
    }

    private fun parseRelationships(xml: String): Map<String, String> {
        if (xml.isBlank()) return emptyMap()
        return Regex("""<Relationship\b[^>]*>""").findAll(xml).mapNotNull { match ->
            val attrs = Regex("""\b([A-Za-z]+)="([^"]*)"""").findAll(match.value)
                .associate { it.groupValues[1] to it.groupValues[2] }
            if (attrs["TargetMode"].equals("External", ignoreCase = true)) return@mapNotNull null
            val id = attrs["Id"] ?: return@mapNotNull null
            val target = attrs["Target"] ?: return@mapNotNull null
            id to target
        }.toMap()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun compressForOptionLimit(file: File, maxBytes: Int = 2_800_000): Pair<ByteArray, String>? {
        if (!file.isFile || file.length() <= 0L) return null
        if (file.length() <= maxBytes) {
            val mime = when (file.extension.lowercase(Locale.ROOT)) {
                "jpg", "jpeg" -> "image/jpeg"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                else -> "image/png"
            }
            return file.readBytes() to mime
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val maxDim = max(bounds.outWidth, bounds.outHeight)
        if (maxDim <= 0) return null
        var sample = 1
        while (maxDim / sample > 1600) sample *= 2
        val decoded = runCatching {
            BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull() ?: return null
        try {
            val out = ByteArrayOutputStream()
            for (quality in listOf(85, 72, 60)) {
                out.reset()
                if (decoded.compress(Bitmap.CompressFormat.JPEG, quality, out) && out.size() <= maxBytes) {
                    return out.toByteArray() to "image/jpeg"
                }
            }
            return null
        } finally {
            decoded.recycle()
        }
    }

    private fun normalizeWordTarget(target: String): String {
        val clean = target.replace("\\", "/").removePrefix("/")
        return when {
            clean.startsWith("word/") -> clean
            clean.startsWith("media/") -> "word/$clean"
            clean.startsWith("../") -> "word/${clean.removePrefix("../")}".replace("word/word/", "word/")
            else -> "word/$clean"
        }
    }

    private fun extractEmbedIds(xml: String): List<String> {
        val embedRegex = Regex("""r:embed="([^"]+)"""")
        return embedRegex.findAll(xml).map { it.groupValues[1] }.distinct().toList()
    }

    private fun extractTextFromParagraph(xml: String): String {
        return TextImportDecoder.extractTextFromWordParagraphXml(xml)
    }

    fun saveQuestionImage(
        dir: File,
        sourceName: String,
        order: Int,
        bytes: ByteArray
    ): QuestionImage {
        val lower = sourceName.lowercase(Locale.ROOT)
        val ext = when {
            lower.endsWith(".png") -> "png"
            lower.endsWith(".webp") -> "webp"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "jpg"
            else -> "png"
        }
        val processed = processImageBytes(bytes, ext)
        val outFile = File(dir, "img_${order.toString().padStart(4, '0')}.${processed.extension}")
        outFile.writeBytes(processed.bytes)
        return QuestionImage(
            localPath = outFile.absolutePath,
            sourceName = sourceName,
            order = order,
            width = processed.width,
            height = processed.height,
            sizeBytes = outFile.length()
        )
    }

    private data class ProcessedImage(
        val bytes: ByteArray,
        val extension: String,
        val width: Int?,
        val height: Int?
    )

    private fun exifOrientationMatrix(bytes: ByteArray): Matrix? {
        val orientation = runCatching {
            ExifInterface(bytes.inputStream()).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> Matrix().apply { postRotate(90f) }
            ExifInterface.ORIENTATION_ROTATE_180 -> Matrix().apply { postRotate(180f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> Matrix().apply { postRotate(270f) }
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Matrix().apply { preScale(-1f, 1f) }
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> Matrix().apply { preScale(1f, -1f) }
            ExifInterface.ORIENTATION_TRANSPOSE -> Matrix().apply {
                postRotate(90f)
                preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> Matrix().apply {
                postRotate(270f)
                preScale(-1f, 1f)
            }
            else -> null
        }
    }

    private fun processImageBytes(bytes: ByteArray, ext: String): ProcessedImage {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val originalWidth = bounds.outWidth.takeIf { it > 0 }
        val originalHeight = bounds.outHeight.takeIf { it > 0 }
        val maxDimension = max(originalWidth ?: 0, originalHeight ?: 0)
        val orientationMatrix = exifOrientationMatrix(bytes)

        val shouldKeepOriginal = orientationMatrix == null && bytes.size <= 800_000 && maxDimension <= 1400
        if (shouldKeepOriginal || originalWidth == null || originalHeight == null) {
            return ProcessedImage(bytes, ext, originalWidth, originalHeight)
        }

        val targetMax = 1200
        var sampleSize = 1
        while (maxDimension / sampleSize > targetMax * 2) sampleSize *= 2
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val rawDecoded = try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
        } catch (_: OutOfMemoryError) {
            null
        } ?: return ProcessedImage(bytes, ext, originalWidth, originalHeight)

        val decoded = if (orientationMatrix != null) {
            try {
                Bitmap.createBitmap(rawDecoded, 0, 0, rawDecoded.width, rawDecoded.height, orientationMatrix, true).also {
                    if (it !== rawDecoded) rawDecoded.recycle()
                }
            } catch (_: OutOfMemoryError) {
                rawDecoded
            }
        } else {
            rawDecoded
        }

        val scale = targetMax.toFloat() / max(decoded.width, decoded.height).toFloat()
        val scaled = try {
            if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).roundToInt().coerceAtLeast(1),
                    (decoded.height * scale).roundToInt().coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }
        } catch (_: OutOfMemoryError) {
            decoded.recycle()
            return ProcessedImage(bytes, ext, originalWidth, originalHeight)
        }

        val output = ByteArrayOutputStream()
        val format = if (ext == "png" && decoded.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val extension = if (format == Bitmap.CompressFormat.PNG) "png" else "jpg"
        val quality = if (format == Bitmap.CompressFormat.PNG) 100 else 88
        scaled.compress(format, quality, output)
        val finalWidth = scaled.width
        val finalHeight = scaled.height
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()

        return ProcessedImage(
            bytes = output.toByteArray(),
            extension = extension,
            width = finalWidth,
            height = finalHeight
        )
    }
}
