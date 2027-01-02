package com.yiqiu.shirohaquiz.ui.text

import com.yiqiu.shirohaquiz.importer.assets.QuestionImageMarker
import com.yiqiu.shirohaquiz.importer.assets.QuestionImportAssetExtractor
import com.yiqiu.shirohaquiz.importer.model.OptionPictures
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionImage

/**
 * 导入核对阶段的图文管理纯逻辑（纯 JVM，无磁盘/Android 依赖）。
 */
object ImportImageReviewSupport {
    fun isImageQuestion(question: Question): Boolean =
        question.images.isNotEmpty() ||
            QuestionImageProtocol.hasAnyImageToken(question.question) ||
            QuestionImageProtocol.hasAnyImageToken(question.analysis) ||
            question.options.any { OptionPictures.has(it.text) }

    fun missingImageMarkerIds(question: Question): List<String> {
        val lookup = QuestionImageProtocol.buildLookup(question.images)
        val markers = QuestionImageProtocol.extractMarkers(question.question) +
            QuestionImageProtocol.extractMarkers(question.analysis)
        return markers
            .map { it.id }
            .distinctBy { it.lowercase() }
            .filter { id -> QuestionImageProtocol.resolveImage(lookup, id) == null }
    }

    private fun markerIdsIn(text: String): Set<String> =
        QuestionImageProtocol.extractMarkers(text).map { it.id.lowercase() }.toSet()

    fun imageRoleLabel(question: Question, image: QuestionImage): String {
        val idLow = image.id.trim().lowercase()
        val inStem = if (idLow.isNotEmpty()) idLow in markerIdsIn(question.question) else false
        val inAnalysis = if (idLow.isNotEmpty()) idLow in markerIdsIn(question.analysis) else false
        return when {
            inStem && inAnalysis -> "题干+解析"
            inAnalysis -> "解析"
            inStem -> "题干"
            else -> "题尾兜底"
        }
    }

    fun removeImageAndMarkers(question: Question, imageId: String): Question {
        val targetId = imageId.trim()
        val remaining = question.images
            .filterNot { it.id.equals(targetId, ignoreCase = true) }
            .mapIndexed { index, img -> img.copy(order = index + 1) }
        val nextStem = QuestionImageProtocol.removeMarkerById(question.question, targetId)
        val nextAnalysis = QuestionImageProtocol.removeMarkerById(question.analysis, targetId)
        return question.copy(
            question = nextStem,
            analysis = nextAnalysis,
            images = remaining
        )
    }

    fun removeAllImagesAndMarkers(question: Question): Question {
        val ids = (question.images.map { it.id } +
            QuestionImageProtocol.extractMarkers(question.question).map { it.id } +
            QuestionImageProtocol.extractMarkers(question.analysis).map { it.id })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        var nextStem = question.question
        var nextAnalysis = question.analysis
        ids.forEach { id ->
            nextStem = QuestionImageProtocol.removeMarkerById(nextStem, id)
            nextAnalysis = QuestionImageProtocol.removeMarkerById(nextAnalysis, id)
        }
        return question.copy(
            question = nextStem,
            analysis = nextAnalysis,
            images = emptyList()
        )
    }

    fun moveImageOrder(question: Question, imageId: String, delta: Int): Question {
        val list = question.images.toMutableList()
        val index = list.indexOfFirst { it.id.equals(imageId, ignoreCase = true) }
        val target = index + delta
        if (index < 0 || target !in list.indices || target == index) return question
        val moved = list.removeAt(index)
        list.add(target, moved)
        return question.copy(images = list.mapIndexed { i, img -> img.copy(order = i + 1) })
    }

    fun moveImageBetweenStemAndAnalysis(question: Question, imageId: String, toAnalysis: Boolean): Question {
        val targetId = imageId.trim()
        if (targetId.isEmpty()) return question
        val marker = QuestionImageProtocol.formatMarker(targetId)
        return if (toAnalysis) {
            val nextStem = QuestionImageProtocol.removeMarkerById(question.question, targetId)
            val hasInAnalysis = targetId.lowercase() in markerIdsIn(question.analysis)
            val nextAnalysis = if (hasInAnalysis) {
                question.analysis
            } else {
                appendBlock(question.analysis, marker)
            }
            question.copy(question = nextStem, analysis = nextAnalysis)
        } else {
            val nextAnalysis = QuestionImageProtocol.removeMarkerById(question.analysis, targetId)
            val hasInStem = targetId.lowercase() in markerIdsIn(question.question)
            val nextStem = if (hasInStem) {
                question.question
            } else {
                appendBlock(question.question, marker)
            }
            question.copy(question = nextStem, analysis = nextAnalysis)
        }
    }

    fun attachImageToQuestion(
        question: Question,
        image: QuestionImage,
        intoAnalysis: Boolean
    ): Question {
        val existingByPath = question.images.firstOrNull {
            it.localPath.isNotBlank() && it.localPath == image.localPath
        }
        val assignedId = when {
            existingByPath != null && existingByPath.id.isNotBlank() -> existingByPath.id
            image.id.isNotBlank() && question.images.none { it.id.equals(image.id, ignoreCase = true) } -> image.id.trim()
            else -> QuestionImageProtocol.nextImageId(
                question.images.map { it.id },
                question.question + "\n" + question.analysis
            )
        }
        val mergedImages = if (existingByPath != null) {
            question.images
        } else {
            (question.images + image.copy(id = assignedId))
                .distinctBy { it.localPath }
                .mapIndexed { idx, img -> img.copy(order = idx + 1) }
        }
        val marker = QuestionImageProtocol.formatMarker(assignedId)
        return if (intoAnalysis) {
            val nextAnalysis = if (assignedId.lowercase() in markerIdsIn(question.analysis)) {
                question.analysis
            } else {
                appendBlock(question.analysis, marker)
            }
            question.copy(analysis = nextAnalysis, images = mergedImages)
        } else {
            val nextStem = if (assignedId.lowercase() in markerIdsIn(question.question)) {
                question.question
            } else {
                appendBlock(question.question, marker)
            }
            question.copy(question = nextStem, images = mergedImages)
        }
    }

    fun computeUnboundImages(
        allDraftImages: List<QuestionImportAssetExtractor.ExtractedImportImage>,
        questions: List<Question>,
        ignoredPaths: Set<String> = emptySet(),
        optionBoundPaths: Set<String> = emptySet()
    ): List<QuestionImportAssetExtractor.ExtractedImportImage> {
        if (allDraftImages.isEmpty()) return emptyList()
        val boundPaths = questions.flatMap { it.images }.map { it.localPath }.toSet() + optionBoundPaths
        val seen = mutableSetOf<String>()
        return allDraftImages.filter { entry ->
            val path = entry.image.localPath
            if (path.isBlank()) return@filter false
            if (path in boundPaths || path in ignoredPaths) return@filter false
            seen.add(path)
        }
    }

    /** 检查一个草稿图片的 marker 是否仍出现在文本中（忽略大小写）。 */
    fun isDraftReferencedInText(
        entry: QuestionImportAssetExtractor.ExtractedImportImage,
        text: String
    ): Boolean {
        val id = (QuestionImageMarker.markerId(entry.marker) ?: entry.image.id).trim()
        if (id.isEmpty()) return false
        return id.lowercase() in markerIdsIn(text)
    }

    private fun appendBlock(base: String, addition: String): String {
        if (addition.isBlank()) return base
        return if (base.isBlank()) addition else base.trimEnd() + "\n" + addition
    }
}
