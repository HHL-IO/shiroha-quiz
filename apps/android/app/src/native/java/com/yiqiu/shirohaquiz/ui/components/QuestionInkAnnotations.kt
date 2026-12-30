package com.yiqiu.shirohaquiz.ui.components

import android.os.Build
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PanToolAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.motionEventSpy
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.yiqiu.shirohaquiz.importer.model.InkGeometry
import com.yiqiu.shirohaquiz.importer.model.InkPoint
import com.yiqiu.shirohaquiz.importer.model.InkStroke
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.roundToInt

internal enum class InkTool { PEN, MARKER, ERASER }

enum class InkSizePreset(
    val label: String,
    val penWidthDp: Float,
    val markerWidthDp: Float,
    val eraserRadiusDp: Float
) {
    FINE("细", 1.6f, 10f, 10f),
    MEDIUM("中", 2.6f, 16f, 18f),
    BOLD("粗", 4.2f, 24f, 28f)
}

internal const val INK_SCRATCH_MIN_HEIGHT_DP = 120
internal const val INK_SCRATCH_MAX_HEIGHT_DP = 460
internal const val INK_SCRATCH_DEFAULT_HEIGHT_DP = 210

internal data class InkColorSwatch(val label: String, val argb: Long)

private val INK_LIGHT_SWATCHES = listOf(
    InkColorSwatch("炭黑", 0xFF1E293BL),
    InkColorSwatch("宝石蓝", 0xFF2563EBL),
    InkColorSwatch("批改红", 0xFFE11D48L),
    InkColorSwatch("琥珀黄", 0xFFF59E0BL),
    InkColorSwatch("翠绿", 0xFF10B981L),
    InkColorSwatch("紫罗兰", 0xFF7C3AEDL)
)

private val INK_DARK_SWATCHES = INK_LIGHT_SWATCHES + InkColorSwatch("云白", 0xFFF1F5F9L)

/** Session-level tool choices survive question switches; writing mode begins off on a fresh launch. */
private object InkSessionOptions {
    var enabled = false
    var tool = InkTool.PEN
    var lastBrushTool = InkTool.PEN
    var sizePreset = InkSizePreset.MEDIUM
    var color = 0xFF2563EBL
    var drawWithFinger = false
    var scratchExpanded = false
    var scratchHeight = INK_SCRATCH_DEFAULT_HEIGHT_DP
}

/** In-memory edits with debounced persistence; page exit/background enqueues pending changes. */
class QuestionInkController internal constructor(
    initial: List<InkStroke>,
    private val persist: (List<InkStroke>) -> Boolean
) {
    var enabled by mutableStateOf(InkSessionOptions.enabled)
        private set
    var drawWithFinger by mutableStateOf(InkSessionOptions.drawWithFinger)
        private set
    var colorArgb by mutableStateOf(InkSessionOptions.color)
        private set
    var sizePreset by mutableStateOf(InkSessionOptions.sizePreset)
        private set
    var scratchExpanded by mutableStateOf(InkSessionOptions.scratchExpanded)
        private set
    internal var tool by mutableStateOf(InkSessionOptions.tool)
        private set
    internal var lastBrushTool by mutableStateOf(InkSessionOptions.lastBrushTool)
        private set
    var visible by mutableStateOf(true)
    var scratchHeightDp by mutableStateOf(InkSessionOptions.scratchHeight)
        private set
    var strokes by mutableStateOf(initial)
        private set
    var pending by mutableStateOf<InkStroke?>(null)
        private set
    var eraserCursor by mutableStateOf<Offset?>(null)
        private set
    var eraserAnchor by mutableStateOf("")
        private set
    var warning by mutableStateOf("")
        private set
    var dirty by mutableStateOf(false)
        private set
    var stylusDown by mutableStateOf(false)
        private set

    private var undoStack = listOf<List<InkStroke>>()
    private var redoStack = listOf<List<InkStroke>>()
    private var gestureStart: List<InkStroke>? = null
    private var gestureEraser = false
    private var activeAnchor = ""

    val canUndo get() = undoStack.isNotEmpty()
    val canRedo get() = redoStack.isNotEmpty()
    val hasScratchStrokes get() = strokes.any { it.anchor == "scratch" }
    val currentStrokeWidthDp: Float
        get() = if (tool == InkTool.MARKER) sizePreset.markerWidthDp else sizePreset.penWidthDp
    val currentEraserRadiusDp: Float
        get() = sizePreset.eraserRadiusDp

    fun changeEnabled(value: Boolean) {
        enabled = value
        InkSessionOptions.enabled = value
        if (value) visible = true
        if (!value) cancelGesture()
    }

    fun changeFingerMode(value: Boolean) {
        drawWithFinger = value
        InkSessionOptions.drawWithFinger = value
        cancelGesture()
    }

    fun chooseColor(value: Long) {
        colorArgb = value
        InkSessionOptions.color = value
        if (tool == InkTool.ERASER) {
            tool = lastBrushTool
            InkSessionOptions.tool = lastBrushTool
        }
    }

    fun chooseSize(preset: InkSizePreset) {
        sizePreset = preset
        InkSessionOptions.sizePreset = preset
    }

    fun changeScratchExpanded(value: Boolean) {
        scratchExpanded = value
        InkSessionOptions.scratchExpanded = value
    }

    fun setTool(value: String) {
        val next = when (value) {
            "marker" -> InkTool.MARKER
            "eraser" -> InkTool.ERASER
            else -> InkTool.PEN
        }
        tool = next
        InkSessionOptions.tool = next
        if (next != InkTool.ERASER) {
            lastBrushTool = next
            InkSessionOptions.lastBrushTool = next
        }
    }

    fun setScratchHeightPreset(heightDp: Int) {
        scratchHeightDp = heightDp.coerceIn(INK_SCRATCH_MIN_HEIGHT_DP, INK_SCRATCH_MAX_HEIGHT_DP)
        InkSessionOptions.scratchHeight = scratchHeightDp
    }

    fun resizeScratchBy(deltaDp: Float) {
        scratchHeightDp = (scratchHeightDp + deltaDp).roundToInt()
            .coerceIn(INK_SCRATCH_MIN_HEIGHT_DP, INK_SCRATCH_MAX_HEIGHT_DP)
        InkSessionOptions.scratchHeight = scratchHeightDp
    }

    fun cycleScratchHeight() {
        val next = when {
            scratchHeightDp < 190 -> 230
            scratchHeightDp < 290 -> 330
            else -> 150
        }
        setScratchHeightPreset(next)
    }

    internal fun setStylusDown(value: Boolean) {
        stylusDown = value
    }

    internal fun begin(
        position: Offset,
        widthPx: Int,
        heightPx: Int,
        density: Float,
        hardwareEraser: Boolean,
        anchor: String
    ): Boolean {
        if (!enabled || !InkGeometry.validAnchor(anchor) || gestureStart != null) return false
        gestureStart = strokes
        gestureEraser = hardwareEraser || tool == InkTool.ERASER
        activeAnchor = anchor
        if (gestureEraser) {
            eraserCursor = position
            eraserAnchor = anchor
            eraseAt(position, widthPx, heightPx, density)
        } else if (
            strokes.size >= InkGeometry.MAX_STROKES ||
            strokes.sumOf { it.points.size } >= InkGeometry.MAX_NEW_DRAW_POINTS
        ) {
            warning = "本题笔迹已达容量上限，请擦除部分内容后再写。"
        } else {
            pending = InkStroke(
                tool = if (tool == InkTool.MARKER) "marker" else "pen",
                argb = colorArgb,
                widthDp = currentStrokeWidthDp,
                points = listOf(toPoint(position, widthPx, heightPx, density)),
                anchor = anchor,
                referenceHeightDp = (heightPx / density).coerceIn(1f, 20000f)
            )
        }
        return true
    }

    internal fun move(
        position: Offset,
        widthPx: Int,
        heightPx: Int,
        density: Float,
        anchor: String
    ) {
        if (gestureStart == null || activeAnchor != anchor) return
        if (gestureEraser) {
            eraserCursor = position
            eraserAnchor = anchor
            eraseAt(position, widthPx, heightPx, density)
        } else {
            val current = pending ?: return
            if (current.points.size >= InkGeometry.MAX_POINTS_PER_STROKE) {
                warning = "单笔已达点数上限，请抬笔后继续。"
                return
            }
            val point = toPoint(position, widthPx, heightPx, density)
            val previous = current.points.last()
            val widthDp = widthPx / density
            if (hypot((point.x - previous.x) * widthDp, point.yDp - previous.yDp) >= 0.6f) {
                pending = current.copy(points = current.points + point)
            }
        }
    }

    internal fun finish(anchor: String) {
        if (activeAnchor != anchor) return
        val before = gestureStart ?: return
        val completed = pending
        if (
            completed != null &&
            InkGeometry.isValid(completed) &&
            strokes.sumOf { it.points.size } + completed.points.size <= InkGeometry.MAX_NEW_DRAW_POINTS
        ) {
            strokes = strokes + completed
        } else if (completed != null) {
            warning = "本题笔迹已达容量上限，请擦除部分内容后再写。"
        }
        pending = null
        gestureStart = null
        activeAnchor = ""
        eraserCursor = null
        eraserAnchor = ""
        stylusDown = false
        if (before != strokes) commit(before)
    }

    /** System cancellation or two-finger scroll takeover: never commit a partial path. */
    internal fun cancelGesture(anchor: String? = null) {
        if (anchor != null && activeAnchor != anchor) return
        gestureStart?.let { strokes = it }
        gestureStart = null
        pending = null
        activeAnchor = ""
        eraserCursor = null
        eraserAnchor = ""
        stylusDown = false
    }

    private fun eraseAt(position: Offset, widthPx: Int, heightPx: Int, density: Float) {
        val widthDp = widthPx / density
        val heightDp = heightPx / density
        val x = position.x / density
        val y = position.y / density
        val radius = currentEraserRadiusDp
        strokes = strokes.filterNot { stroke ->
            stroke.anchor == activeAnchor &&
                InkGeometry.distanceToStrokeDp(x, y, InkGeometry.scaledForHeight(stroke, heightDp), widthDp) <=
                radius + stroke.widthDp / 2f
        }
    }

    private fun toPoint(position: Offset, widthPx: Int, heightPx: Int, density: Float): InkPoint = InkPoint(
        x = ((position.x / widthPx.coerceAtLeast(1)).coerceIn(0f, 1f) * 1000).roundToInt() / 1000f,
        yDp = (position.y / density).coerceIn(0f, (heightPx / density).coerceAtMost(20000f))
            .let { (it * 4).roundToInt() / 4f }
    )

    private fun commit(previous: List<InkStroke>) {
        undoStack = (undoStack + listOf(previous)).takeLast(15)
        redoStack = emptyList()
        dirty = true
    }

    fun flush(): Boolean {
        if (!dirty) return true
        if (gestureStart != null) return false
        val success = runCatching { persist(strokes) }.getOrDefault(false)
        if (success) {
            dirty = false
            warning = ""
        } else {
            warning = "笔迹尚未保存，请检查存储空间或题库状态，然后重试。"
        }
        return success
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val previous = undoStack.last()
        undoStack = undoStack.dropLast(1)
        redoStack = (redoStack + listOf(strokes)).takeLast(15)
        pending = null
        strokes = previous
        dirty = true
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack = (undoStack + listOf(strokes)).takeLast(15)
        strokes = redoStack.last()
        redoStack = redoStack.dropLast(1)
        dirty = true
    }

    fun clearScratchOnly() {
        if (strokes.none { it.anchor == "scratch" }) return
        val before = strokes
        strokes = strokes.filterNot { it.anchor == "scratch" }
        pending = null
        commit(before)
    }

    fun clear() {
        if (strokes.isEmpty()) return
        val before = strokes
        strokes = emptyList()
        pending = null
        commit(before)
    }
}

@Composable
fun rememberQuestionInkController(question: Question, onSave: (List<InkStroke>) -> Boolean): QuestionInkController {
    val latestSave by rememberUpdatedState(onSave)
    val controller = remember(question.id) { QuestionInkController(question.inkStrokes) { latestSave(it) } }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(controller, controller.strokes, controller.dirty) {
        if (controller.dirty) {
            delay(800)
            if (!controller.flush()) {
                delay(1600)
                controller.flush()
            }
        }
    }
    DisposableEffect(controller, lifecycleOwner) {
        val listener = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                controller.cancelGesture()
                controller.flush()
            }
        }
        lifecycleOwner.lifecycle.addObserver(listener)
        onDispose {
            controller.cancelGesture()
            controller.flush()
            lifecycleOwner.lifecycle.removeObserver(listener)
        }
    }
    return controller
}

@Composable
fun QuestionInkToolbar(controller: QuestionInkController, showForDevice: Boolean = true) {
    if (!showForDevice) return
    val isDark = ShirohaColors.isDarkMode
    val accent = MaterialTheme.colorScheme.primary
    val swatches = if (isDark) INK_DARK_SWATCHES else INK_LIGHT_SWATCHES

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!controller.enabled) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(ShirohaRadius.Pill))
                        .clickable { controller.changeEnabled(true) }
                        .testTag("ink_toggle_pill"),
                    shape = RoundedCornerShape(ShirohaRadius.Pill),
                    color = ShirohaColors.BrandPrimarySoft,
                    border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSelected.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Draw,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "手写批注",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            maxLines = 1
                        )
                    }
                }
                if (controller.strokes.isNotEmpty()) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(ShirohaRadius.Pill))
                            .clickable { controller.visible = !controller.visible },
                        shape = RoundedCornerShape(ShirohaRadius.Pill),
                        color = ShirohaColors.CardWhite78,
                        border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (controller.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = if (controller.visible) "隐藏笔迹" else "显示笔迹",
                                tint = ShirohaColors.TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${controller.strokes.size} 笔",
                                style = MaterialTheme.typography.labelMedium,
                                color = ShirohaColors.TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ink_toolbar_card"),
                shape = RoundedCornerShape(16.dp),
                color = ShirohaColors.CardWhite86,
                border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineStrong.copy(alpha = 0.72f))
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                val wideToolbar = maxWidth >= 540.dp
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 第一行：工具分段 + 笔写/手写切换 + 草稿纸开关 + 撤销/重做/清空/完成
                    Row(
                        modifier = if (wideToolbar) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InkToolChip(
                            icon = Icons.Rounded.Edit,
                            label = "钢笔",
                            selected = controller.tool == InkTool.PEN,
                            accent = accent,
                            modifier = Modifier.testTag("ink_tool_pen"),
                            onClick = { controller.setTool("pen") }
                        )
                        InkToolChip(
                            icon = Icons.Rounded.BorderColor,
                            label = "荧光笔",
                            selected = controller.tool == InkTool.MARKER,
                            accent = accent,
                            modifier = Modifier.testTag("ink_tool_marker"),
                            onClick = { controller.setTool("marker") }
                        )
                        InkToolChip(
                            icon = Icons.Rounded.AutoFixHigh,
                            label = "橡皮",
                            selected = controller.tool == InkTool.ERASER,
                            accent = accent,
                            modifier = Modifier.testTag("ink_tool_eraser"),
                            onClick = { controller.setTool("eraser") }
                        )

                        InkToolbarDivider()

                        // 笔写 vs 手写（全域手指圈画）
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { controller.changeFingerMode(!controller.drawWithFinger) }
                                .testTag("ink_mode_toggle"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (controller.drawWithFinger) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardMuted,
                            border = BorderStroke(
                                ShirohaDimens.Hairline,
                                if (controller.drawWithFinger) accent.copy(alpha = 0.5f) else ShirohaColors.LineSoft
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (controller.drawWithFinger) Icons.Rounded.PanToolAlt else Icons.Rounded.Draw,
                                    contentDescription = null,
                                    tint = if (controller.drawWithFinger) accent else ShirohaColors.TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (controller.drawWithFinger) "手写" else "笔写",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (controller.drawWithFinger) accent else ShirohaColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }

                        // 草稿纸开关
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { controller.changeScratchExpanded(!controller.scratchExpanded) }
                                .testTag("ink_scratch_toggle"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (controller.scratchExpanded) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardMuted,
                            border = BorderStroke(
                                ShirohaDimens.Hairline,
                                if (controller.scratchExpanded) accent.copy(alpha = 0.5f) else ShirohaColors.LineSoft
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.NoteAdd,
                                    contentDescription = null,
                                    tint = if (controller.scratchExpanded) accent else ShirohaColors.TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "草稿",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (controller.scratchExpanded) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (controller.scratchExpanded) accent else ShirohaColors.TextSecondary,
                                    maxLines = 1
                                )
                                if (controller.hasScratchStrokes && !controller.scratchExpanded) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(accent)
                                    )
                                }
                            }
                        }

                        if (wideToolbar) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            InkToolbarDivider()
                        }

                        InkIconAction(
                            icon = Icons.AutoMirrored.Rounded.Undo,
                            contentDesc = "撤销",
                            enabled = controller.canUndo,
                            onClick = controller::undo
                        )
                        InkIconAction(
                            icon = Icons.AutoMirrored.Rounded.Redo,
                            contentDesc = "重做",
                            enabled = controller.canRedo,
                            onClick = controller::redo
                        )
                        InkIconAction(
                            icon = Icons.Rounded.DeleteSweep,
                            contentDesc = "清空本题笔迹",
                            enabled = controller.strokes.isNotEmpty(),
                            tint = ShirohaColors.StateDanger,
                            onClick = controller::clear
                        )

                        Spacer(Modifier.width(2.dp))

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { controller.changeEnabled(false) }
                                .testTag("ink_close_button"),
                            shape = RoundedCornerShape(10.dp),
                            color = accent
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = ShirohaColors.TextOnBrand,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "完成",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ShirohaColors.TextOnBrand,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // 第二行：实体色卡圆点 + 三档粗细圆点 + 极简状态提示
                    Row(
                        modifier = if (wideToolbar) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        swatches.forEach { swatch ->
                            val selected = controller.tool != InkTool.ERASER && controller.colorArgb == swatch.argb
                            val swatchColor = Color(swatch.argb.toInt())
                            val needsLightRing = swatch.argb == 0xFFF1F5F9L || (isDark && swatch.argb == 0xFF1E293BL)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { controller.chooseColor(swatch.argb) }
                                    .semantics {
                                        contentDescription = "${swatch.label}画笔"
                                        this.selected = selected
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .size(27.dp)
                                            .border(2.dp, accent, CircleShape)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(if (selected) 19.dp else 21.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (needsLightRing) 1.dp else 0.5.dp,
                                            color = if (needsLightRing) ShirohaColors.LineStrong else Color.Black.copy(alpha = 0.14f),
                                            shape = CircleShape
                                        )
                                )
                            }
                        }

                        InkToolbarDivider()

                        InkSizePreset.values().forEachIndexed { index, preset ->
                            val isSelected = controller.sizePreset == preset
                            val dotDiameter: Dp = when (preset) {
                                InkSizePreset.FINE -> 6.dp
                                InkSizePreset.MEDIUM -> 10.dp
                                InkSizePreset.BOLD -> 14.dp
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) ShirohaColors.BrandPrimarySoft else Color.Transparent)
                                    .border(
                                        width = if (isSelected) 1.dp else 0.dp,
                                        color = if (isSelected) accent.copy(alpha = 0.45f) else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { controller.chooseSize(preset) }
                                    .testTag("ink_size_$index")
                                    .semantics {
                                        contentDescription = "粗细${preset.label}"
                                        this.selected = isSelected
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(dotDiameter)
                                        .clip(CircleShape)
                                        .background(if (isSelected) accent else ShirohaColors.TextSecondary)
                                )
                            }
                        }

                        if (wideToolbar) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            Spacer(Modifier.width(4.dp))
                        }

                        Text(
                            text = if (controller.drawWithFinger) "手指直写 · 双指滚动" else "笔尖直写 · 手指滚动",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = ShirohaColors.TextTertiary,
                            maxLines = 1
                        )
                    }
                }
                }
            }
        }

        if (controller.warning.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = controller.warning,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f)
                )
                if (controller.dirty) {
                    Text(
                        text = "重试保存",
                        color = accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { controller.flush() }
                    )
                }
            }
        }
    }
}

/** 仿真点阵演算草稿纸：按需展开，支持小/中/大快捷档位 + 底部无级拖拽高度手柄。 */
@Composable
fun QuestionInkScratchPad(
    controller: QuestionInkController,
    showForDevice: Boolean,
    modifier: Modifier = Modifier
) {
    if (!showForDevice) return
    val shouldShow = controller.scratchExpanded || (controller.hasScratchStrokes && controller.visible)
    if (!shouldShow) return

    val isDark = ShirohaColors.isDarkMode
    val density = LocalDensity.current
    val accent = MaterialTheme.colorScheme.primary
    val paperBg = if (isDark) Color(0xFF131E34) else Color(0xFFFAFBFD)
    val dotColor = if (isDark) Color(0xFF2B3B59) else Color(0xFFCFD8E6)
    val headerBg = if (isDark) Color(0xFF192642) else Color(0xFFF1F4FA)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ink_scratch_pad"),
        shape = RoundedCornerShape(14.dp),
        color = paperBg,
        border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineStrong)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 顶部紧凑栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Draw,
                    contentDescription = null,
                    tint = ShirohaColors.TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "演算草稿纸",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ShirohaColors.TextSecondary
                )
                Spacer(Modifier.weight(1f))
                listOf("小" to 150, "中" to 230, "大" to 330).forEach { (label, presetDp) ->
                    val active = kotlin.math.abs(controller.scratchHeightDp - presetDp) <= 25
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { controller.setScratchHeightPreset(presetDp) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (active) ShirohaColors.BrandPrimarySoft else Color.Transparent
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) accent else ShirohaColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                if (controller.hasScratchStrokes) {
                    InkIconAction(
                        icon = Icons.Rounded.DeleteSweep,
                        contentDesc = "清空草稿",
                        enabled = true,
                        tint = ShirohaColors.StateDanger,
                        size = 26.dp,
                        onClick = controller::clearScratchOnly
                    )
                }
                InkIconAction(
                    icon = Icons.Rounded.Close,
                    contentDesc = "收起草稿纸",
                    enabled = true,
                    size = 26.dp,
                    onClick = { controller.changeScratchExpanded(false) }
                )
            }

            // 点阵绘图区
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(controller.scratchHeightDp.dp)
                    .questionInkLayer(controller, "scratch")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stepPx = 18.dp.toPx()
                    val radiusPx = 1.15.dp.toPx()
                    var y = stepPx
                    while (y < size.height) {
                        var x = stepPx
                        while (x < size.width) {
                            drawCircle(color = dotColor, radius = radiusPx, center = Offset(x, y))
                            x += stepPx
                        }
                        y += stepPx
                    }
                }
                if (!controller.hasScratchStrokes && controller.pending?.anchor != "scratch") {
                    Text(
                        text = if (controller.enabled) {
                            if (controller.drawWithFinger) "在此用手指自由演算" else "在此用触控笔自由演算"
                        } else {
                            "开启「手写批注」即可在此演算"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ShirohaColors.TextTertiary.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            // 底部无级拖拽调高手柄
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .pointerInput(controller, density) {
                        detectVerticalDragGestures { change, dragAmount ->
                            change.consume()
                            controller.resizeScratchBy(dragAmount / density.density)
                        }
                    }
                    .semantics { contentDescription = "拖拽调整草稿纸高度" },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(ShirohaColors.LineStrong)
                )
            }
        }
    }
}

@Composable
private fun InkToolChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(10.dp),
        color = if (selected) ShirohaColors.BrandPrimarySoft else Color.Transparent,
        border = BorderStroke(
            ShirohaDimens.Hairline,
            if (selected) accent.copy(alpha = 0.55f) else Color.Transparent
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else ShirohaColors.TextSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) accent else ShirohaColors.TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InkIconAction(
    icon: ImageVector,
    contentDesc: String,
    enabled: Boolean,
    tint: Color = ShirohaColors.TextSecondary,
    size: Dp = 30.dp,
    onClick: () -> Unit
) {
    val resolvedTint = if (enabled) tint else ShirohaColors.TextTertiary.copy(alpha = 0.4f)
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = resolvedTint,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun InkToolbarDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(18.dp)
            .background(ShirohaColors.LineStrong.copy(alpha = 0.7f))
    )
}

/** One independent drawing region: stem, image, each original option, cloze block or scratch pad. */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.questionInkLayer(controller: QuestionInkController, anchor: String): Modifier {
    val density = LocalDensity.current.density
    val slopPx = with(LocalDensity.current) { 6.dp.toPx() }
    val shouldClip = anchor == "scratch"
    return this
        .motionEventSpy { event ->
            val action = event.actionMasked
            val rejectedStylus = Build.VERSION.SDK_INT >= 33 &&
                action in listOf(MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP) &&
                (event.flags and MotionEvent.FLAG_CANCELED) != 0 &&
                event.getToolType(event.actionIndex) in
                listOf(MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER)
            if (action == MotionEvent.ACTION_CANCEL || rejectedStylus) controller.cancelGesture()
        }
        .pointerInput(controller, controller.enabled, controller.drawWithFinger, anchor, density) {
            awaitPointerEventScope {
                var active: PointerId? = null
                var activeType: PointerType? = null
                var starting = Offset.Zero
                var drawing = false
                var waitForAllUp = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (!controller.enabled) continue
                        val pressedCount = event.changes.count { it.pressed }
                        if (waitForAllUp) {
                            if (pressedCount == 0) waitForAllUp = false
                            continue
                        }
                        if (pressedCount >= 2 && activeType == PointerType.Touch) {
                            // 双指触屏：立即取消未落成单指笔迹，放行双指滚动
                            if (drawing) controller.cancelGesture(anchor)
                            active = null
                            activeType = null
                            drawing = false
                            waitForAllUp = true
                            continue
                        }
                        if (active == null) {
                            val down = event.changes.firstOrNull { change ->
                                change.pressed && !change.previousPressed && !change.isConsumed &&
                                    (change.type == PointerType.Stylus || change.type == PointerType.Eraser ||
                                        (controller.drawWithFinger &&
                                            pressedCount == 1 &&
                                            !controller.stylusDown &&
                                            event.changes.none {
                                                it.pressed && (it.type == PointerType.Stylus || it.type == PointerType.Eraser)
                                            } &&
                                            change.type == PointerType.Touch))
                            }
                            if (down != null) {
                                active = down.id
                                activeType = down.type
                                starting = down.position
                                drawing = false
                                if (down.type == PointerType.Stylus || down.type == PointerType.Eraser) {
                                    controller.setStylusDown(true)
                                }
                                // 不消费 DOWN：短轻点仍可正常选选项或点填空框
                            }
                        } else {
                            val change = event.changes.firstOrNull { it.id == active }
                            if (change == null || !change.pressed) {
                                if (drawing && change != null && event.type == PointerEventType.Release) {
                                    controller.finish(anchor)
                                    change.consume()
                                } else if (drawing) {
                                    controller.cancelGesture(anchor)
                                }
                                if (activeType == PointerType.Stylus || activeType == PointerType.Eraser) {
                                    controller.setStylusDown(false)
                                }
                                active = null
                                activeType = null
                                drawing = false
                            } else {
                                if (!drawing && !change.isConsumed &&
                                    (change.position - starting).getDistance() > slopPx
                                ) {
                                    drawing = controller.begin(
                                        starting,
                                        size.width,
                                        size.height,
                                        density,
                                        change.type == PointerType.Eraser,
                                        anchor
                                    )
                                }
                                if (drawing) {
                                    // 读取高刷新率历史采样点，使曲线更加丝滑
                                    change.historical.forEach { sample ->
                                        controller.move(sample.position, size.width, size.height, density, anchor)
                                    }
                                    controller.move(change.position, size.width, size.height, density, anchor)
                                    change.consume()
                                }
                            }
                        }
                    }
                } finally {
                    if (drawing) controller.cancelGesture(anchor)
                }
            }
        }
        .drawWithContent {
            drawContent()
            if (!controller.visible) return@drawWithContent
            val heightDp = size.height / density
            val layerStrokes = (controller.strokes + listOfNotNull(controller.pending))
                .filter { it.anchor == anchor }
                .map { InkGeometry.scaledForHeight(it, heightDp) }
            if (shouldClip) {
                clipRect {
                    drawInkStrokes(layerStrokes, density)
                    drawEraserCursor(controller, anchor, density)
                }
            } else {
                drawInkStrokes(layerStrokes, density)
                drawEraserCursor(controller, anchor, density)
            }
        }
}

/**
 * 整卡级兜底手写层：
 * - 渲染旧版/留白区域（anchor == ""）的笔迹；
 * - 在 PointerEventPass.Main 捕获未被子区域（题干/选项/草稿纸）消费的拖拽手势，彻底消除题卡留白死区。
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.questionLegacyInkLayer(controller: QuestionInkController): Modifier {
    val density = LocalDensity.current.density
    val slopPx = with(LocalDensity.current) { 6.dp.toPx() }
    return this
        .pointerInput(controller) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (controller.stylusDown) {
                        event.changes.filter { it.type == PointerType.Touch && it.pressed }.forEach { it.consume() }
                    }
                }
            }
        }
        .pointerInput(controller, controller.enabled, controller.drawWithFinger, density) {
            awaitPointerEventScope {
                var active: PointerId? = null
                var activeType: PointerType? = null
                var starting = Offset.Zero
                var drawing = false
                var waitForAllUp = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (!controller.enabled) continue
                        val pressedCount = event.changes.count { it.pressed }
                        if (waitForAllUp) {
                            if (pressedCount == 0) waitForAllUp = false
                            continue
                        }
                        if (pressedCount >= 2 && activeType == PointerType.Touch) {
                            if (drawing) controller.cancelGesture("")
                            active = null
                            activeType = null
                            drawing = false
                            waitForAllUp = true
                            continue
                        }
                        if (active == null) {
                            val down = event.changes.firstOrNull { change ->
                                change.pressed && !change.previousPressed && !change.isConsumed &&
                                    (change.type == PointerType.Stylus || change.type == PointerType.Eraser ||
                                        (controller.drawWithFinger &&
                                            pressedCount == 1 &&
                                            !controller.stylusDown &&
                                            change.type == PointerType.Touch))
                            }
                            if (down != null) {
                                active = down.id
                                activeType = down.type
                                starting = down.position
                                drawing = false
                                if (down.type == PointerType.Stylus || down.type == PointerType.Eraser) {
                                    controller.setStylusDown(true)
                                }
                            }
                        } else {
                            val change = event.changes.firstOrNull { it.id == active }
                            if (change == null || !change.pressed) {
                                if (drawing && change != null && event.type == PointerEventType.Release) {
                                    controller.finish("")
                                    change.consume()
                                } else if (drawing) {
                                    controller.cancelGesture("")
                                }
                                if (activeType == PointerType.Stylus || activeType == PointerType.Eraser) {
                                    controller.setStylusDown(false)
                                }
                                active = null
                                activeType = null
                                drawing = false
                            } else {
                                if (!drawing && !change.isConsumed &&
                                    (change.position - starting).getDistance() > slopPx
                                ) {
                                    drawing = controller.begin(
                                        starting,
                                        size.width,
                                        size.height,
                                        density,
                                        change.type == PointerType.Eraser,
                                        ""
                                    )
                                }
                                if (drawing) {
                                    change.historical.forEach { sample ->
                                        controller.move(sample.position, size.width, size.height, density, "")
                                    }
                                    controller.move(change.position, size.width, size.height, density, "")
                                    change.consume()
                                }
                            }
                        }
                    }
                } finally {
                    if (drawing) controller.cancelGesture("")
                }
            }
        }
        .drawWithContent {
            drawContent()
            if (!controller.visible) return@drawWithContent
            val heightDp = size.height / density
            val cardStrokes = (controller.strokes + listOfNotNull(controller.pending))
                .filter { it.anchor.isEmpty() }
                .map { InkGeometry.scaledForHeight(it, heightDp) }
            drawInkStrokes(cardStrokes, density)
            drawEraserCursor(controller, "", density)
        }
}

private fun DrawScope.drawEraserCursor(controller: QuestionInkController, anchor: String, density: Float) {
    val cursor = controller.eraserCursor ?: return
    if (controller.eraserAnchor != anchor) return
    val radiusPx = controller.currentEraserRadiusDp * density
    drawCircle(
        color = Color(0x2864748B),
        radius = radiusPx,
        center = cursor
    )
    drawCircle(
        color = Color(0xAA475569),
        radius = radiusPx,
        center = cursor,
        style = Stroke(width = 1.5f * density)
    )
}

/** 中点二次贝塞尔平滑渲染，消除快速书写与画圈时的折线棱角。 */
private fun DrawScope.drawInkStrokes(strokes: List<InkStroke>, density: Float) {
    strokes.forEach { stroke ->
        val points = stroke.points
        if (points.isEmpty()) return@forEach
        val color = Color(stroke.argb.toInt()).copy(alpha = if (stroke.tool == "marker") 0.32f else 1f)
        val width = stroke.widthDp * density
        if (points.size == 1) {
            drawCircle(color, width / 2f, Offset(points[0].x * size.width, points[0].yDp * density))
        } else if (points.size == 2) {
            drawLine(
                color = color,
                start = Offset(points[0].x * size.width, points[0].yDp * density),
                end = Offset(points[1].x * size.width, points[1].yDp * density),
                strokeWidth = width,
                cap = StrokeCap.Round
            )
        } else {
            val path = Path().apply {
                var prevX = points[0].x * size.width
                var prevY = points[0].yDp * density
                moveTo(prevX, prevY)
                for (i in 1 until points.lastIndex) {
                    val curX = points[i].x * size.width
                    val curY = points[i].yDp * density
                    val midX = (prevX + curX) * 0.5f
                    val midY = (prevY + curY) * 0.5f
                    quadraticBezierTo(prevX, prevY, midX, midY)
                    prevX = curX
                    prevY = curY
                }
                val last = points.last()
                lineTo(last.x * size.width, last.yDp * density)
            }
            drawPath(
                path,
                color,
                style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}
