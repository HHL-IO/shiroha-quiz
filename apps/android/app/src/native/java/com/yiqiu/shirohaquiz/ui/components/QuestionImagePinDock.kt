package com.yiqiu.shirohaquiz.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.ui.text.QuestionImageCompareSupport
import com.yiqiu.shirohaquiz.ui.text.QuestionImagePinMode
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import kotlin.math.roundToInt

/** 对照面板会话状态：切题同步、翻页、缩放与浮窗位置集中在纯状态操作中，便于测试与三态复用。 */
@Stable
class QuestionPinDockController {
    var pinned by mutableStateOf(false)
        private set
    var images by mutableStateOf<List<QuestionImage>>(emptyList())
        private set
    var index by mutableIntStateOf(0)
        private set
    var zoomState by mutableStateOf(QuestionImageLightboxState())
        private set
    var collapsed by mutableStateOf(false)
        private set
    // 外部通过 updateZoomState / setCollapsed 方法更新，避免属性 setter 与同名方法 JVM 签名冲突。
    var floatOffset by mutableStateOf(IntOffset(DEFAULT_FLOAT_X_DP, DEFAULT_FLOAT_Y_DP))
        private set
    private var floatPositionInitialized = false

    fun open(targetImages: List<QuestionImage>, startIndex: Int = 0) {
        if (targetImages.isEmpty()) return
        pinned = true
        images = targetImages
        index = startIndex.coerceIn(targetImages.indices)
        zoomState = QuestionImageLightboxState()
        collapsed = false
        floatPositionInitialized = false
    }

    fun close() {
        pinned = false
        images = emptyList()
        index = 0
        zoomState = QuestionImageLightboxState()
        collapsed = false
        floatPositionInitialized = false
    }

    fun toggleForQuestion(questionImages: List<QuestionImage>) {
        if (pinned) close() else open(questionImages, 0)
    }

    /** 对齐 Web syncPinForPractice：无图题收起；同组图保留缩放与页码；换组重置缩放与页码。 */
    fun syncWithQuestion(questionImages: List<QuestionImage>) {
        if (!pinned) return
        if (questionImages.isEmpty()) {
            close()
            return
        }
        val sameSet = QuestionImageCompareSupport.imageSetKey(images) ==
            QuestionImageCompareSupport.imageSetKey(questionImages)
        images = questionImages
        if (sameSet) {
            index = index.coerceIn(questionImages.indices)
        } else {
            index = 0
            zoomState = QuestionImageLightboxState()
        }
    }

    fun next() {
        if (images.size <= 1) return
        index = (index + 1) % images.size
        zoomState = QuestionImageLightboxState()
    }

    fun prev() {
        if (images.size <= 1) return
        index = (index - 1 + images.size) % images.size
        zoomState = QuestionImageLightboxState()
    }

    fun updateZoomState(newState: QuestionImageLightboxState) {
        zoomState = newState
    }

    fun selectIndex(newIndex: Int) {
        if (images.isEmpty()) return
        index = newIndex.coerceIn(images.indices)
        zoomState = QuestionImageLightboxState()
    }

    fun zoomBy(delta: Float) {
        zoomState = zoomState.zoomBy(delta)
    }

    fun resetFit() {
        zoomState = QuestionImageLightboxState()
    }

    fun applyTransform(zoomChange: Float, panX: Float, panY: Float, viewWidthPx: Float, viewHeightPx: Float) {
        zoomState = zoomState.applyTransform(zoomChange, panX, panY, viewWidthPx, viewHeightPx)
    }

    fun updateCollapsed(value: Boolean) {
        collapsed = value
    }

    /** Place a newly opened float beside the question image instead of over the page heading. */
    fun placeFloatDockAtRight(
        containerW: Int,
        containerH: Int,
        dockW: Int,
        dockH: Int,
        density: Float
    ) {
        if (floatPositionInitialized || containerW <= 0 || containerH <= 0 || dockW <= 0 || dockH <= 0) return
        val margin = (16.dp.value * density).roundToInt()
        val preferredTop = (DEFAULT_FLOAT_Y_DP * density).roundToInt()
        val (x, y) = QuestionImageCompareSupport.clampFloatOffset(
            offsetX = (containerW - dockW - margin).toFloat(),
            offsetY = preferredTop.toFloat(),
            containerWidthPx = containerW,
            containerHeightPx = containerH,
            dockWidthPx = dockW,
            dockHeightPx = dockH
        )
        floatOffset = IntOffset(x, y)
        floatPositionInitialized = true
    }

    fun moveFloatBy(dxPx: Float, dyPx: Float, containerW: Int, containerH: Int, dockW: Int, dockH: Int) {
        val (x, y) = QuestionImageCompareSupport.clampFloatOffset(
            offsetX = floatOffset.x + dxPx,
            offsetY = floatOffset.y + dyPx,
            containerWidthPx = containerW,
            containerHeightPx = containerH,
            dockWidthPx = dockW,
            dockHeightPx = dockH
        )
        floatOffset = IntOffset(x, y)
        floatPositionInitialized = true
    }

    companion object {
        const val DEFAULT_FLOAT_X_DP = 0
        const val DEFAULT_FLOAT_Y_DP = 156
    }
}

@Composable
private fun PinActionButton(
    label: String,
    tag: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
        modifier = Modifier
            .width(if (label.length == 1) 40.dp else 48.dp)
            .height(40.dp)
            .testTag(tag)
            .semantics {
                contentDescription = label
                if (selected) this.selected = true
            },
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
            contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, maxLines = 1, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

/**
 * 固定对照看图面板（吸顶 / 分栏 / 浮窗三种布局壳共用同一内容）。
 * 缩放与平移作用于整块白底/深底托盘，支持反色、翻页、全屏灯箱与三态切换。
 */
@Composable
fun QuestionImagePinDock(
    images: List<QuestionImage>,
    index: Int,
    zoomState: QuestionImageLightboxState,
    effectiveMode: QuestionImagePinMode,
    whitePlate: Boolean,
    inverted: Boolean,
    collapsed: Boolean,
    canSplit: Boolean,
    onSelectMode: (QuestionImagePinMode) -> Unit,
    onWhitePlateChange: (Boolean) -> Unit,
    onInvertedChange: (Boolean) -> Unit,
    onIndexChange: (Int) -> Unit,
    onZoomStateChange: (QuestionImageLightboxState) -> Unit,
    onCollapseChange: (Boolean) -> Unit,
    onOpenFullscreen: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    headerDragModifier: Modifier = Modifier,
    allowSticky: Boolean = true,
    showModeSwitcher: Boolean = true,
    fillBodyHeight: Boolean = false,
    bodyMaxHeight: Dp = 260.dp
) {
    if (images.isEmpty()) return
    val safeIndex = index.coerceIn(images.indices)
    val current = images[safeIndex]
    val bitmap = remember(current.localPath) {
        decodeSampledQuestionImage(current.localPath, 1600)
    }
    val density = LocalDensity.current
    val invertFilter = remember(inverted) {
        if (!inverted) null else ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("question_pin_dock")
            .semantics {
                contentDescription = "固定看图对照面板（${effectiveMode.label}模式）"
            },
        shape = RoundedCornerShape(ShirohaRadius.Lg),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (effectiveMode == QuestionImagePinMode.FLOAT) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else ShirohaColors.LineStrong),
        shadowElevation = if (effectiveMode == QuestionImagePinMode.FLOAT) 10.dp else 3.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val titleMaxWidth = maxWidth * 0.25f
                val compact = !collapsed && maxWidth < 480.dp
                val page = if (images.size > 1) "${safeIndex + 1}/${images.size}" else ""
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Only the title moves the window. Horizontal swipes over actions scroll them.
                    Box(
                        modifier = Modifier
                            .then(if (collapsed) Modifier.weight(1f) else Modifier.widthIn(max = titleMaxWidth))
                            .then(headerDragModifier)
                            .height(40.dp)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = if (compact) page.ifEmpty { "对照" } else "对照看图 $page".trimEnd(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("pin_title")
                        )
                    }
                    if (!collapsed) {
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            if (images.size > 1) {
                                PinActionButton("‹", "pin_prev") {
                                    val nextIndex = (safeIndex - 1 + images.size) % images.size
                                    onIndexChange(nextIndex)
                                }
                            }
                            PinActionButton("−", "pin_zoom_out") {
                                onZoomStateChange(zoomState.zoomBy(-QuestionImageLightboxState.ZOOM_STEP))
                            }
                            Text(
                                text = "${zoomState.zoomPercent}%",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 4.dp).testTag("pin_zoom_label")
                            )
                            PinActionButton("+", "pin_zoom_in") {
                                onZoomStateChange(zoomState.zoomBy(QuestionImageLightboxState.ZOOM_STEP))
                            }
                            PinActionButton("适应", "pin_fit") { onZoomStateChange(zoomState.resetFit()) }
                            if (images.size > 1) {
                                PinActionButton("›", "pin_next") {
                                    onIndexChange((safeIndex + 1) % images.size)
                                }
                            }
                            PinActionButton("反色", "pin_invert", onClick = { onInvertedChange(!inverted) }, selected = inverted)
                            PinActionButton(
                                label = if (whitePlate) "白底" else "深底",
                                tag = "pin_plate",
                                onClick = { onWhitePlateChange(!whitePlate) },
                                selected = whitePlate
                            )
                            PinActionButton("全屏", "pin_fullscreen") { onOpenFullscreen(safeIndex) }
                            if (showModeSwitcher) {
                                if (allowSticky && effectiveMode != QuestionImagePinMode.STICKY) {
                                    PinActionButton("吸顶", "pin_mode_sticky") { onSelectMode(QuestionImagePinMode.STICKY) }
                                }
                                if (canSplit && effectiveMode != QuestionImagePinMode.SPLIT) {
                                    PinActionButton("分栏", "pin_mode_split") { onSelectMode(QuestionImagePinMode.SPLIT) }
                                }
                                if (effectiveMode != QuestionImagePinMode.FLOAT) {
                                    PinActionButton("浮窗", "pin_mode_float") { onSelectMode(QuestionImagePinMode.FLOAT) }
                                }
                            }
                        }
                    }
                    PinActionButton(
                        label = if (collapsed) "展开" else "收起",
                        tag = "pin_collapse"
                    ) { onCollapseChange(!collapsed) }
                    PinActionButton(label = "×", tag = "pin_close", onClick = onClose)
                }
            }

            if (!collapsed) {
                BoxWithConstraints(
                    modifier = if (fillBodyHeight) {
                        Modifier.weight(1f).fillMaxWidth()
                    } else {
                        Modifier.fillMaxWidth().heightIn(min = 150.dp, max = bodyMaxHeight)
                    },
                    contentAlignment = Alignment.Center
                ) {
                    val viewW = maxWidth
                    val viewH = maxHeight
                    val viewWidthPx = with(density) { viewW.toPx() }
                    val viewHeightPx = with(density) { viewH.toPx() }
                    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                        onZoomStateChange(
                            zoomState.applyTransform(zoomChange, panChange.x, panChange.y, viewWidthPx, viewHeightPx)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .transformable(transformState)
                            .graphicsLayer(
                                scaleX = zoomState.scale,
                                scaleY = zoomState.scale,
                                translationX = zoomState.offsetX,
                                translationY = zoomState.offsetY
                            )
                            .background(if (whitePlate) Color.White else Color(0xFF1C1C1E)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = current.sourceName.ifBlank { "对照图片" },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                                    .testTag("pin_image"),
                                contentScale = ContentScale.Fit,
                                colorFilter = invertFilter
                            )
                        } else {
                            Text("图片文件无法读取", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}
