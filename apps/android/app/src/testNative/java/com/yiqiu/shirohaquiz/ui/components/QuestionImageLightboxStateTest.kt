package com.yiqiu.shirohaquiz.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionImageLightboxStateTest {

    @Test
    fun zoomStepsStayWithinBoundsAndResetPanAtFit() {
        var state = QuestionImageLightboxState()
        state = state.zoomBy(0.25f)
        assertEquals(1.25f, state.scale, 0.0001f)
        assertEquals(125, state.zoomPercent)
        assertTrue(state.canPan)

        state = state.applyTransform(1f, 40f, -30f, viewWidthPx = 1000f, viewHeightPx = 600f)
        assertTrue(state.offsetX > 0f && state.offsetY < 0f)

        state = state.zoomBy(-0.25f)
        assertEquals(1f, state.scale, 0.0001f)
        assertEquals(0f, state.offsetX, 0.0001f)
        assertEquals(0f, state.offsetY, 0.0001f)
        assertFalse(state.canPan)

        state = state.zoomBy(100f)
        assertEquals(QuestionImageLightboxState.MAX_ZOOM, state.scale, 0.0001f)
        state = state.zoomBy(-100f)
        assertEquals(QuestionImageLightboxState.MIN_ZOOM, state.scale, 0.0001f)
    }

    @Test
    fun applyTransformClampsPanToScaledBounds() {
        val scaled = QuestionImageLightboxState(scale = 2f)
        val result = scaled.applyTransform(
            zoomChange = 1f,
            panX = 1200f,
            panY = -900f,
            viewWidthPx = 1000f,
            viewHeightPx = 600f
        )
        // 允许的额外位移 = view * (scale - 1) / 2 + 16
        assertEquals(516f, result.offsetX, 0.001f)
        assertEquals(-316f, result.offsetY, 0.001f)
    }

    @Test
    fun resetFitRestoresUnitScaleAndZeroPan() {
        val state = QuestionImageLightboxState(scale = 3f, offsetX = 50f, offsetY = 20f).resetFit()
        assertEquals(QuestionImageLightboxState(), state)
    }

    @Test
    fun oneToOneMatchesOriginalPixelDimensions() {
        // 1200x800 原图、density=2 -> 600x400dp；屏幕 668x1069dp（减去 56dp 工具栏）
        val state = QuestionImageLightboxState().oneToOne(
            imageWidthPx = 1200,
            imageHeightPx = 800,
            density = 2f,
            screenWidthDp = 668f,
            screenHeightDp = 1069f
        )
        val fit = minOf(668f / 600f, (1069f - 56f) / 400f)
        assertEquals((1f / fit).coerceIn(0.5f, 5f), state.scale, 0.001f)
        assertEquals(0f, state.offsetX, 0.0001f)
        assertEquals(0f, state.offsetY, 0.0001f)
    }

    @Test
    fun oneToOneClampsTinyAndHugeImagesAndHandlesInvalidSize() {
        val tiny = QuestionImageLightboxState().oneToOne(20, 20, 2f, 668f, 1069f)
        assertEquals(QuestionImageLightboxState.MIN_ZOOM, tiny.scale, 0.001f)

        val huge = QuestionImageLightboxState().oneToOne(20000, 12000, 2f, 668f, 1069f)
        assertEquals(QuestionImageLightboxState.MAX_ZOOM, huge.scale, 0.001f)

        val invalid = QuestionImageLightboxState().oneToOne(0, 100, 2f, 668f, 1069f)
        assertEquals(QuestionImageLightboxState(), invalid)
    }
}
