package com.yiqiu.shirohaquiz.ui.components

import kotlin.math.roundToInt

/**
 * 灯箱缩放/平移的纯 JVM 不可变状态：不依赖 Compose，便于单测与 UI 共用。
 * 所有变换方法返回新实例，Compose 端用 `mutableStateOf` 持有即可触发重组。
 */
data class QuestionImageLightboxState(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
) {
    val zoomPercent: Int get() = (scale * 100f).roundToInt()
    val canPan: Boolean get() = scale > FIT_EPSILON

    fun zoomBy(delta: Float): QuestionImageLightboxState {
        val next = (scale + delta).coerceIn(MIN_ZOOM, MAX_ZOOM)
        return if (next <= FIT_EPSILON) QuestionImageLightboxState(next) else copy(scale = next)
    }

    fun setScale(target: Float): QuestionImageLightboxState {
        val next = target.coerceIn(MIN_ZOOM, MAX_ZOOM)
        return if (next <= FIT_EPSILON) QuestionImageLightboxState(next) else copy(scale = next)
    }

    fun applyTransform(
        zoomChange: Float,
        panX: Float,
        panY: Float,
        viewWidthPx: Float,
        viewHeightPx: Float,
        paddingPx: Float = PAN_PADDING_PX
    ): QuestionImageLightboxState {
        val next = (scale * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (next <= FIT_EPSILON) return QuestionImageLightboxState(next)
        return copy(scale = next, offsetX = offsetX + panX, offsetY = offsetY + panY)
            .clamped(viewWidthPx, viewHeightPx, paddingPx)
    }

    fun clamped(
        viewWidthPx: Float,
        viewHeightPx: Float,
        paddingPx: Float = PAN_PADDING_PX
    ): QuestionImageLightboxState {
        if (!canPan) return copy(offsetX = 0f, offsetY = 0f)
        val maxX = viewWidthPx * (scale - 1f) / 2f + paddingPx
        val maxY = viewHeightPx * (scale - 1f) / 2f + paddingPx
        return copy(
            offsetX = offsetX.coerceIn(-maxX, maxX),
            offsetY = offsetY.coerceIn(-maxY, maxY)
        )
    }

    fun resetFit(): QuestionImageLightboxState = QuestionImageLightboxState()

    /**
     * 「1:1」：让图片按原始像素尺寸显示（1 图像像素 = 1dp），并限制在 MIN/MAX 缩放范围内。
     * 若容器恰好能完整容纳原图，则 fit 比例为 1，结果即 1x。
     */
    fun oneToOne(
        imageWidthPx: Int,
        imageHeightPx: Int,
        density: Float,
        screenWidthDp: Float,
        screenHeightDp: Float,
        toolbarDp: Float = TOOLBAR_HEIGHT_DP
    ): QuestionImageLightboxState {
        if (imageWidthPx <= 0 || imageHeightPx <= 0 || density <= 0f) return resetFit()
        val imageDpW = imageWidthPx / density
        val imageDpH = imageHeightPx / density
        val fit = minOf(
            screenWidthDp / imageDpW,
            (screenHeightDp - toolbarDp).coerceAtLeast(1f) / imageDpH
        )
        val target = if (fit > 0f) (1f / fit).coerceIn(MIN_ZOOM, MAX_ZOOM) else 1f
        return QuestionImageLightboxState(scale = target)
    }

    companion object {
        const val MIN_ZOOM = 0.5f
        const val MAX_ZOOM = 5f
        const val ZOOM_STEP = 0.25f
        const val FIT_EPSILON = 1.01f
        const val PAN_PADDING_PX = 16f
        const val TOOLBAR_HEIGHT_DP = 56f
    }
}
