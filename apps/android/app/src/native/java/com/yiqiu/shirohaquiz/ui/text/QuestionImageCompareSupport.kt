package com.yiqiu.shirohaquiz.ui.text

import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import kotlin.math.max
import kotlin.math.min

/** 固定对照看图三态：吸顶（STICKY）/ 横屏左图右题分栏（SPLIT）/ 浮窗（FLOAT）。 */
enum class QuestionImagePinMode(val storageKey: String, val label: String) {
    STICKY("sticky", "吸顶"),
    SPLIT("split", "分栏"),
    FLOAT("float", "浮窗");

    companion object {
        fun fromStorageKey(raw: String?): QuestionImagePinMode =
            entries.firstOrNull { it.storageKey == raw } ?: STICKY
    }
}

data class QuestionImageComparePrefs(
    val whitePlate: Boolean = true,
    val inverted: Boolean = false,
    val mode: QuestionImagePinMode = QuestionImagePinMode.STICKY
)

/**
 * 对照看图纯逻辑：模式降级、题干可见图集合（不含解析专属图）、同图键判断与浮窗位置约束。
 * 与 Web `plus-image.js` 的 `renderPinDock` / `extractQuestionImagesForDisplay` / `syncPinForPractice` 对齐。
 */
object QuestionImageCompareSupport {
    /** 低于该宽度时左图右题会导致题干过窄，回退吸顶（对齐 Web canSplitMode 回退策略）。 */
    const val SPLIT_MIN_SCREEN_WIDTH_DP = 960

    fun canUseSplitMode(screenWidthDp: Int, isLandscapeTwoPane: Boolean): Boolean =
        isLandscapeTwoPane && screenWidthDp >= SPLIT_MIN_SCREEN_WIDTH_DP

    fun resolveEffectiveMode(
        preferred: QuestionImagePinMode,
        canSplit: Boolean,
        forceFloat: Boolean = false
    ): QuestionImagePinMode = when {
        forceFloat -> QuestionImagePinMode.FLOAT
        preferred == QuestionImagePinMode.SPLIT && !canSplit -> QuestionImagePinMode.STICKY
        else -> preferred
    }

    /**
     * 题干可见图片（含旧版题尾兜底图，排除解析专属配图）。
     * 顺序：题干 marker 首次引用顺序 → 未被引用的题尾兜底图；按 localPath 去重。
     */
    fun stemVisibleImages(
        questionText: String,
        analysisText: String,
        images: List<QuestionImage>
    ): List<QuestionImage> {
        if (images.isEmpty()) return emptyList()
        val lookup = QuestionImageProtocol.buildLookup(images)
        val out = LinkedHashMap<String, QuestionImage>()
        QuestionImageProtocol.extractMarkers(questionText).forEach { hit ->
            val resolved = QuestionImageProtocol.resolveImage(lookup, hit.id) ?: return@forEach
            if (QuestionImageProtocol.srcOf(resolved).isNotBlank()) {
                out.putIfAbsent(resolved.localPath, resolved)
            }
        }
        QuestionImageProtocol.unreferencedImageIds(questionText, analysisText, images).forEach { id ->
            val resolved = QuestionImageProtocol.resolveImage(lookup, id) ?: return@forEach
            if (QuestionImageProtocol.srcOf(resolved).isNotBlank()) {
                out.putIfAbsent(resolved.localPath, resolved)
            }
        }
        return out.values.toList()
    }

    /** 同一组图键：作答后整卡重组但图片集合未变时保留缩放与当前页。 */
    fun imageSetKey(images: List<QuestionImage>): String =
        images.joinToString("|") { "${it.id}:${it.localPath}" }

    /** 浮窗偏移约束：保证至少 header 区域留在可视容器内，不会拖出屏幕找不回来。 */
    fun clampFloatOffset(
        offsetX: Float,
        offsetY: Float,
        containerWidthPx: Int,
        containerHeightPx: Int,
        dockWidthPx: Int,
        dockHeightPx: Int,
        marginPx: Float = 8f
    ): Pair<Int, Int> {
        if (containerWidthPx <= 0 || containerHeightPx <= 0) return Pair(offsetX.toInt(), offsetY.toInt())
        val visibleX = min(dockWidthPx.toFloat() - marginPx, containerWidthPx * 0.5f).coerceAtLeast(marginPx)
        val minX = marginPx
        val maxX = max(marginPx, containerWidthPx - visibleX)
        val minY = marginPx
        val headerKeepPx = min(dockHeightPx.toFloat(), 72f).coerceAtLeast(36f)
        val maxY = max(marginPx, containerHeightPx - marginPx - headerKeepPx)
        return Pair(
            offsetX.coerceIn(minX, maxX).toInt(),
            offsetY.coerceIn(minY, maxY).toInt()
        )
    }
}
