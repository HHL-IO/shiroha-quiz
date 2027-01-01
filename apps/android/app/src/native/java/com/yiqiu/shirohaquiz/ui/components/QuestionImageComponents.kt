package com.yiqiu.shirohaquiz.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import java.io.File

private const val PREVIEW_MAX_DIMENSION = 1600
private const val LIGHTBOX_MAX_DIMENSION = 4096

@Composable
fun QuestionImagesBlock(
    images: List<QuestionImage>,
    modifier: Modifier = Modifier,
    maxPreviewHeight: Dp = 320.dp,
    showMeta: Boolean = true,
    lightboxImages: List<QuestionImage> = images,
    onOpenLightbox: ((Int) -> Unit)? = null
) {
    if (images.isEmpty()) return
    var localLightboxIndex by remember { mutableIntStateOf(-1) }
    val openLightbox: (Int) -> Unit = onOpenLightbox ?: { localLightboxIndex = it }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        images.forEachIndexed { index, image ->
            val indexInLightbox = lightboxImages.indexOfFirst { it.localPath == image.localPath }
                .takeIf { it >= 0 } ?: 0
            QuestionImagePreview(
                image = image,
                maxPreviewHeight = maxPreviewHeight,
                showMeta = showMeta,
                testTag = "question_tail_image_$index",
                onOpen = { openLightbox(indexInLightbox) }
            )
        }
    }

    if (onOpenLightbox == null && localLightboxIndex >= 0 && lightboxImages.isNotEmpty()) {
        QuestionImageLightbox(
            images = lightboxImages,
            startIndex = localLightboxIndex.coerceIn(lightboxImages.indices),
            onDismiss = { localLightboxIndex = -1 }
        )
    }
}

/** 原位混排使用的单图卡片；[onOpen] 由外层统一打开灯箱并定位到正确的全局索引。 */
@Composable
fun QuestionImageInlineCard(
    image: QuestionImage,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    maxPreviewHeight: Dp = 360.dp,
    showMeta: Boolean = false,
    testTag: String? = null,
    onPin: (() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        QuestionImagePreview(
            image = image,
            maxPreviewHeight = maxPreviewHeight,
            showMeta = showMeta,
            modifier = Modifier.fillMaxWidth(),
            testTag = testTag,
            onOpen = onOpen
        )
        if (onPin != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = onPin,
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .then(if (testTag != null) Modifier.testTag("${testTag}_pin") else Modifier)
                        .semantics { contentDescription = "固定对照看图" }
                ) {
                    Text("固定对照", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun QuestionImagePreview(
    image: QuestionImage,
    maxPreviewHeight: Dp,
    showMeta: Boolean,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    onOpen: () -> Unit
) {
    val bitmap = remember(image.localPath) {
        decodeSampledQuestionImage(image.localPath, PREVIEW_MAX_DIMENSION)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        shape = RoundedCornerShape(ShirohaRadius.Lg),
        color = Color.White.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, ShirohaColors.LineStrong)
    ) {
        Column(Modifier.padding(10.dp)) {
            if (bitmap == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "图片文件无法读取，请在沉浸核对中检查。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            } else {
                Image(
                    bitmap = bitmap,
                    contentDescription = image.sourceName.ifBlank { "题目图片" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxPreviewHeight)
                        .shirohaNoRippleClickable(onClick = onOpen)
                        .then(if (testTag != null) Modifier.testTag("${testTag}_image") else Modifier)
                        .semantics { role = Role.Button },
                    contentScale = ContentScale.Fit
                )
            }

            if (showMeta) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = imageMetaText(image),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/** 高清缩放灯箱：50%–500% 捏合/滚轮锚点缩放、有界平移、白底托盘、1:1、反色与多图翻页；外观偏好默认记忆。 */
@Composable
fun QuestionImageLightbox(
    images: List<QuestionImage>,
    startIndex: Int,
    onDismiss: () -> Unit,
    initialWhitePlate: Boolean? = null,
    initialInverted: Boolean? = null,
    onAppearanceChange: ((whitePlate: Boolean, inverted: Boolean) -> Unit)? = null
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        QuestionImageLightboxContent(
            images = images,
            startIndex = startIndex,
            onDismiss = onDismiss,
            initialWhitePlate = initialWhitePlate,
            initialInverted = initialInverted,
            onAppearanceChange = onAppearanceChange
        )
    }
}

/** 灯箱主体内容（不含 Dialog 壳），便于在 Robolectric 中直接挂载测试。 */
@Composable
fun QuestionImageLightboxContent(
    images: List<QuestionImage>,
    startIndex: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    initialWhitePlate: Boolean? = null,
    initialInverted: Boolean? = null,
    onAppearanceChange: ((whitePlate: Boolean, inverted: Boolean) -> Unit)? = null
) {
    if (images.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val persistedPrefs = remember { com.yiqiu.shirohaquiz.state.QuestionImageComparePrefsStore.load(appContext) }
    var index by remember(images) {
        mutableIntStateOf(startIndex.coerceIn(images.indices))
    }
    var zoomState by remember(images) { mutableStateOf(QuestionImageLightboxState()) }
    var whitePlate by remember { mutableStateOf(initialWhitePlate ?: persistedPrefs.whitePlate) }
    var inverted by remember { mutableStateOf(initialInverted ?: persistedPrefs.inverted) }
    val updateAppearance: (Boolean, Boolean) -> Unit = { plate, inv ->
        if (onAppearanceChange != null) onAppearanceChange(plate, inv)
        else com.yiqiu.shirohaquiz.state.QuestionImageComparePrefsStore.saveAppearance(appContext, plate, inv)
    }
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val current = images[index.coerceIn(images.indices)]

    val bitmap = remember(current.localPath) {
        decodeSampledQuestionImage(current.localPath, LIGHTBOX_MAX_DIMENSION)
    }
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            .testTag("question_image_lightbox")
            .semantics { contentDescription = "图片放大查看" }
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = current.sourceName.ifBlank { "题目图片" } +
                        if (images.size > 1) "  (${index + 1}/${images.size})" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lightbox_title")
                )
                LightboxAction("−", "lightbox_zoom_out") { zoomState = zoomState.zoomBy(-QuestionImageLightboxState.ZOOM_STEP) }
                Text(
                    text = "${zoomState.zoomPercent}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .testTag("lightbox_zoom_label")
                )
                LightboxAction("+", "lightbox_zoom_in") { zoomState = zoomState.zoomBy(QuestionImageLightboxState.ZOOM_STEP) }
                LightboxAction("适应", "lightbox_fit") { zoomState = zoomState.resetFit() }
                LightboxAction("1:1", "lightbox_one") {
                    val bmp = bitmap
                    zoomState = if (bmp != null) {
                        zoomState.oneToOne(
                            imageWidthPx = bmp.width,
                            imageHeightPx = bmp.height,
                            density = density.density,
                            screenWidthDp = configuration.screenWidthDp.toFloat(),
                            screenHeightDp = configuration.screenHeightDp.toFloat()
                        )
                    } else {
                        zoomState.resetFit()
                    }
                }
                LightboxAction(
                    label = if (whitePlate) "白底" else "深底",
                    tag = "lightbox_plate",
                    selected = whitePlate
                ) {
                    whitePlate = !whitePlate
                    updateAppearance(whitePlate, inverted)
                }
                LightboxAction("反色", "lightbox_invert", selected = inverted) {
                    inverted = !inverted
                    updateAppearance(whitePlate, inverted)
                }
                LightboxAction("关闭", "lightbox_close", onClick = onDismiss)
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                val viewW = maxWidth
                val viewH = maxHeight
                val viewWidthPx = with(density) { viewW.toPx() }
                val viewHeightPx = with(density) { viewH.toPx() }
                val latestState = rememberUpdatedState(zoomState)
                val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                    zoomState = latestState.value.applyTransform(
                        zoomChange = zoomChange,
                        panX = panChange.x,
                        panY = panChange.y,
                        viewWidthPx = viewWidthPx,
                        viewHeightPx = viewHeightPx
                    )
                }

                if (bitmap == null) {
                    Text("图片文件无法读取", color = Color.White)
                } else {
                    // 缩放/平移作用于整块白底托盘（而非仅图片），透明黑线 PNG 放大时白底同步跟随。
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .transformable(transformState)
                            .graphicsLayer(
                                scaleX = zoomState.scale,
                                scaleY = zoomState.scale,
                                translationX = zoomState.offsetX,
                                translationY = zoomState.offsetY
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = viewH)
                                .background(if (whitePlate) Color.White else Color(0xFF1C1C1E)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = current.sourceName.ifBlank { "题目图片大图" },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = viewH),
                                contentScale = ContentScale.Fit,
                                colorFilter = invertFilter
                            )
                        }
                    }
                }

                if (images.size > 1) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        LightboxAction("上一张", "lightbox_prev") {
                            index = (index - 1 + images.size) % images.size
                            zoomState = zoomState.resetFit()
                        }
                        LightboxAction("下一张", "lightbox_next") {
                            index = (index + 1) % images.size
                            zoomState = zoomState.resetFit()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LightboxAction(
    label: String,
    tag: String,
    selected: Boolean? = null,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .testTag(tag)
            .then(
                if (selected != null) Modifier.semantics { this.selected = selected } else Modifier
            )
    ) {
        Text(text = label, color = Color.White)
    }
}

internal fun decodeSampledQuestionImage(path: String, maxDimension: Int): ImageBitmap? {
    val file = File(path)
    if (!file.isFile) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (longest / sample > maxDimension) sample *= 2
    val decodeOptions = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeFile(path, decodeOptions)?.asImageBitmap()
}

private fun imageMetaText(image: QuestionImage): String {
    val size = if (image.sizeBytes > 0) formatBytes(image.sizeBytes) else File(image.localPath).length().takeIf { it > 0 }?.let(::formatBytes) ?: "未知大小"
    val dimension = if (image.width != null && image.height != null) "${image.width}×${image.height}" else "尺寸未知"
    return "图片 ${image.order.takeIf { it > 0 } ?: ""} · $dimension · $size · 点击放大"
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "${bytes}B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${kb.toInt()}KB"
    val mb = kb / 1024.0
    return "${String.format("%.1f", mb)}MB"
}
