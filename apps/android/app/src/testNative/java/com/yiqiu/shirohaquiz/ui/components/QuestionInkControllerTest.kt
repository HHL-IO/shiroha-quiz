package com.yiqiu.shirohaquiz.ui.components

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionInkControllerTest {
    @org.junit.Before
    fun resetSession() {
        val reset = QuestionInkController(emptyList()) { true }
        reset.setTool("pen")
        reset.chooseSize(InkSizePreset.MEDIUM)
        reset.changeFingerMode(false)
        reset.changeScratchExpanded(false)
        reset.setScratchHeightPreset(INK_SCRATCH_DEFAULT_HEIGHT_DP)
        reset.changeEnabled(false)
    }

    @org.junit.After
    fun restoreSession() {
        resetSession()
    }

    @Test
    fun anotherRegionCannotTakeOverAnActiveStroke() {
        val controller = QuestionInkController(emptyList()) { true }
        controller.changeEnabled(true)

        assertTrue(controller.begin(Offset(10f, 10f), 100, 100, 1f, false, "stem"))
        assertFalse(controller.begin(Offset(20f, 20f), 100, 100, 1f, false, "scratch"))
        controller.move(Offset(30f, 30f), 100, 100, 1f, "scratch")
        controller.finish("scratch")
        assertTrue(controller.strokes.isEmpty())

        controller.move(Offset(40f, 40f), 100, 100, 1f, "stem")
        controller.finish("stem")
        assertEquals(1, controller.strokes.size)
        assertEquals("stem", controller.strokes.single().anchor)
        assertEquals(2, controller.strokes.single().points.size)
    }

    @Test
    fun sizePresetsAndColorFromEraserRestoreLastBrush() {
        val controller = QuestionInkController(emptyList()) { true }
        controller.changeEnabled(true)

        controller.setTool("marker")
        controller.chooseSize(InkSizePreset.BOLD)
        assertEquals(24f, controller.currentStrokeWidthDp, 0.01f)
        assertEquals(28f, controller.currentEraserRadiusDp, 0.01f)

        controller.setTool("eraser")
        assertEquals(InkTool.ERASER, controller.tool)
        assertEquals(InkTool.MARKER, controller.lastBrushTool)

        controller.chooseColor(0xFFE11D48L)
        assertEquals(InkTool.MARKER, controller.tool)
        assertEquals(0xFFE11D48L, controller.colorArgb)

        controller.setTool("pen")
        controller.chooseSize(InkSizePreset.FINE)
        assertEquals(1.6f, controller.currentStrokeWidthDp, 0.01f)
    }

    @Test
    fun clearScratchOnlyAndClearAllSupportOneTapUndo() {
        val controller = QuestionInkController(emptyList()) { true }
        controller.changeEnabled(true)
        controller.setTool("pen")

        assertTrue(controller.begin(Offset(10f, 10f), 200, 200, 1f, false, "stem"))
        controller.move(Offset(30f, 30f), 200, 200, 1f, "stem")
        controller.finish("stem")

        assertTrue(controller.begin(Offset(10f, 10f), 200, 200, 1f, false, "scratch"))
        controller.move(Offset(40f, 40f), 200, 200, 1f, "scratch")
        controller.finish("scratch")
        assertEquals(2, controller.strokes.size)
        assertTrue(controller.hasScratchStrokes)

        controller.clearScratchOnly()
        assertEquals(1, controller.strokes.size)
        assertFalse(controller.hasScratchStrokes)
        assertEquals("stem", controller.strokes.single().anchor)

        controller.undo()
        assertEquals(2, controller.strokes.size)
        assertTrue(controller.hasScratchStrokes)

        controller.clear()
        assertTrue(controller.strokes.isEmpty())
        controller.undo()
        assertEquals(2, controller.strokes.size)
    }

    @Test
    fun scratchResizeClampsAndEraserTracksCursor() {
        val controller = QuestionInkController(emptyList()) { true }
        controller.changeEnabled(true)

        controller.setScratchHeightPreset(200)
        controller.resizeScratchBy(-500f)
        assertEquals(INK_SCRATCH_MIN_HEIGHT_DP, controller.scratchHeightDp)
        controller.resizeScratchBy(1000f)
        assertEquals(INK_SCRATCH_MAX_HEIGHT_DP, controller.scratchHeightDp)

        controller.setTool("eraser")
        assertTrue(controller.begin(Offset(50f, 60f), 200, 200, 1f, false, "stem"))
        assertNotNull(controller.eraserCursor)
        assertEquals("stem", controller.eraserAnchor)
        controller.move(Offset(70f, 80f), 200, 200, 1f, "stem")
        assertEquals(Offset(70f, 80f), controller.eraserCursor)
        controller.finish("stem")
        assertNull(controller.eraserCursor)
        assertEquals("", controller.eraserAnchor)
    }
}
