package com.yiqiu.shirohaquiz.importer.assets

import com.yiqiu.shirohaquiz.importer.model.ImportResult
import com.yiqiu.shirohaquiz.importer.model.ImportWarning
import com.yiqiu.shirohaquiz.importer.model.OptionPictures
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.importer.model.WarningLevel
import com.yiqiu.shirohaquiz.ui.text.QuestionImageProtocol

/**
 * 将导入assets中的图片绑定到题目。
 *
 * 与 Web Plus 图文协议对齐：题干与解析中的 `[[SHIROHA_IMAGE:id]]` 原位保留，
 * `images` 仅存一份资产；选项图仍以 OptionPictures 内嵌在选项文本中并清理选项 marker。
 * 旧版无 marker 的题尾图由渲染层兜底展示，不改写原题干。
 */
object QuestionImageBinder {
    private val materialRangeRegex = Regex("""回答\s*(\d+)\s*[~～\-—至到]\s*(\d+)\s*题""")

    fun attach(result: ImportResult, images: List<QuestionImportAssetExtractor.ExtractedImportImage>): ImportResult {
        if (images.isEmpty()) return result
        val markerToImage = images.associate { (QuestionImageMarker.markerId(it.marker) ?: it.marker) to it.image }
        val usedMarkers = mutableSetOf<String>()
        val optionIds = mutableSetOf<String>()
        val attached = result.questions.map { question ->
            val markers = markersInQuestion(question)
            usedMarkers += markers
            val options = question.options.map optionLoop@ { option ->
                val ids = QuestionImageMarker.idsIn(option.text)
                if (ids.isEmpty()) return@optionLoop option
                val urls = ids.mapNotNull { id ->
                    val image = markerToImage[id] ?: return@mapNotNull null
                    val file = java.io.File(image.localPath)
                    if (!file.isFile || file.length() !in 1..2_999_970L) return@mapNotNull null
                    val mime = when (file.extension.lowercase()) {
                        "jpg", "jpeg" -> "image/jpeg"
                        "webp" -> "image/webp"
                        "gif" -> "image/gif"
                        else -> "image/png"
                    }
                    optionIds += id
                    OptionPictures.encode(file.readBytes(), mime)
                }
                val hint = if (urls.size < ids.size) " [图片需核对]" else ""
                option.copy(text = OptionPictures.compose(cleanOptionText(option.text) + hint, urls))
            }
            val body = QuestionImageProtocol.extractMarkers(question.question).map { it.id } +
                QuestionImageProtocol.extractMarkers(question.analysis).map { it.id }
            val questionImages = markers.filter { it !in optionIds || it in body }.mapNotNull { markerToImage[it] }
            canonicalizeMarkers(question).copy(options = options).let { cleaned ->
                if (questionImages.isEmpty()) cleaned else cleaned.copy(images = mergeImages(cleaned.images, questionImages))
            }
        }.toMutableList()

        applyMaterialImageSharing(attached)

        val boundCount = attached.sumOf { it.images.size + it.options.sumOf { option -> OptionPictures.sources(option.text).size } }
        val uniqueBound = (attached.flatMap { it.images } + optionIds.mapNotNull(markerToImage::get)).map { it.localPath }.distinct().size
        val unboundCount = images.count { (QuestionImageMarker.markerId(it.marker) ?: it.marker) !in usedMarkers }
        val imageWarnings = buildList {
            add(
                ImportWarning(
                    level = if (unboundCount > 0) WarningLevel.WARNING else WarningLevel.NORMAL,
                    questionNumber = null,
                    message = "检测到 ${images.size} 张图片，已绑定 $uniqueBound 张。建议在沉浸核对中筛选图片题检查。"
                )
            )
            if (unboundCount > 0) {
                add(
                    ImportWarning(
                        level = WarningLevel.WARNING,
                        questionNumber = null,
                        message = "有 $unboundCount 张图片未能明确绑定到题目，可能来自封面、说明页、答案解析区或复杂图表。"
                    )
                )
            }
        }

        return result.copy(
            questions = attached,
            warnings = result.warnings + imageWarnings,
            diagnostics = result.diagnostics.copy(
                notes = result.diagnostics.notes + "图片导入：检测 ${images.size} 张，题目引用 $boundCount 次，唯一绑定 $uniqueBound 张。"
            )
        )
    }

    private fun markersInQuestion(question: Question): List<String> {
        return buildList {
            addAll(QuestionImageMarker.idsIn(question.question))
            question.options.forEach { option -> addAll(QuestionImageMarker.idsIn(option.text)) }
            addAll(QuestionImageMarker.idsIn(question.analysis))
        }.distinct()
    }

    /** 仅统一 marker 括号写法，不删除题干/解析中的原位锚点。 */
    private fun canonicalizeMarkers(question: Question): Question = question.copy(
        question = QuestionImageProtocol.canonicalize(question.question),
        analysis = QuestionImageProtocol.canonicalize(question.analysis)
    )

    private fun cleanOptionText(text: String): String = QuestionImageMarker.removeAll(text)
        .replace(Regex("""\n{3,}"""), "\n\n")
        .trim()

    private fun mergeImages(existing: List<QuestionImage>, incoming: List<QuestionImage>): List<QuestionImage> {
        return (existing + incoming).distinctBy { it.localPath }
    }

    private fun applyMaterialImageSharing(questions: MutableList<Question>) {
        questions.forEachIndexed { index, question ->
            if (question.images.isEmpty()) return@forEachIndexed
            val match = materialRangeRegex.find(question.question) ?: return@forEachIndexed
            val start = match.groupValues[1].toIntOrNull() ?: return@forEachIndexed
            val end = match.groupValues[2].toIntOrNull() ?: return@forEachIndexed
            if (end < start || end - start > 20) return@forEachIndexed
            val count = end - start + 1
            for (offset in 1 until count) {
                val targetIndex = index + offset
                if (targetIndex !in questions.indices) break
                questions[targetIndex] = questions[targetIndex].copy(
                    images = mergeImages(questions[targetIndex].images, question.images)
                )
            }
        }
    }
}
