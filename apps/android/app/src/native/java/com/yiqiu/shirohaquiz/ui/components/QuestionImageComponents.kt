package com.yiqiu.shirohaquiz.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.draw.clip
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.widget.Toast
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
    Box(modifier = modifier.fillMaxWidth()) {
        QuestionImagePreview(
            image = image,
            maxPreviewHeight = maxPreviewHeight,
            showMeta = showMeta,
            modifier = Modifier.fillMaxWidth(),
            testTag = testTag,
            onOpen = onOpen
        )
        if (onPin != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            CircleShape
                        )
                        .clickable(role = Role.Button, onClick = onPin)
                        .then(if (testTag != null) Modifier.testTag("${testTag}_pin") else Modifier)
                        .semantics { contentDescription = "悬浮查看图片" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    // Image's intrinsic pixel height can remain small even after fillMaxWidth,
                    // making a wide chart occupy only a narrow strip. Give the cropped bitmap
                    // an explicit aspect-ratio size so the preview actually uses the card width.
                    val aspectRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
                    val displayWidth = minOf(maxWidth, maxPreviewHeight * aspectRatio)
                    val displayHeight = displayWidth / aspectRatio
                    Image(
                        bitmap = bitmap,
                        contentDescription = image.sourceName.ifBlank { "题目图片" },
                        modifier = Modifier
                            .size(displayWidth, displayHeight)
                            .shirohaNoRippleClickable(onClick = onOpen)
                            .then(if (testTag != null) Modifier.testTag("${testTag}_image") else Modifier)
                            .semantics { role = Role.Button },
                        contentScale = ContentScale.Fit
                    )
                }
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

/** 高清缩放灯箱：侧边工具列、双指缩放/平移、白底/反色与多图翻页；长按图片显示信息及分享操作。 */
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
@OptIn(ExperimentalFoundationApi::class)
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val actionScope = rememberCoroutineScope()
    val updateAppearance: (Boolean, Boolean) -> Unit = { plate, inv ->
        if (onAppearanceChange != null) onAppearanceChange(plate, inv)
        else com.yiqiu.shirohaquiz.state.QuestionImageComparePrefsStore.saveAppearance(appContext, plate, inv)
    }
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val current = images[index.coerceIn(images.indices)]
    var showImageActions by remember(current.localPath) { mutableStateOf(false) }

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
            .semantics { contentDescription = "图片放大查看，点击空白关闭" }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onDismiss)
        )
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.64f))
                    .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = current.sourceName.ifBlank { "题目图片" } +
                        if (images.size > 1) "  (${index + 1}/${images.size})" else "",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lightbox_title")
                )
                LightboxAction("×", "lightbox_close", onClick = onDismiss)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.64f))
                    .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LightboxAction("−", "lightbox_zoom_out") {
                        zoomState = zoomState.zoomBy(-QuestionImageLightboxState.ZOOM_STEP)
                    }
                    LightboxAction("${zoomState.zoomPercent}%", "lightbox_zoom_label") { }
                    LightboxAction("+", "lightbox_zoom_in") {
                        zoomState = zoomState.zoomBy(QuestionImageLightboxState.ZOOM_STEP)
                    }
                    LightboxAction("适应", "lightbox_fit") { zoomState = zoomState.resetFit() }
                    LightboxAction("1:1", "lightbox_one") {
                        zoomState = bitmap?.let {
                            zoomState.oneToOne(
                                imageWidthPx = it.width,
                                imageHeightPx = it.height,
                                density = density.density,
                                screenWidthDp = configuration.screenWidthDp.toFloat(),
                                screenHeightDp = configuration.screenHeightDp.toFloat()
                            )
                        } ?: zoomState.resetFit()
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
                    if (images.size > 1) {
                        LightboxAction("‹", "lightbox_prev") {
                            index = (index - 1 + images.size) % images.size
                            zoomState = zoomState.resetFit()
                        }
                        LightboxAction("›", "lightbox_next") {
                            index = (index + 1) % images.size
                            zoomState = zoomState.resetFit()
                        }
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 4.dp, bottom = 4.dp)
                    .clickable(onClick = onDismiss)
                    .testTag("lightbox_backdrop"),
                contentAlignment = Alignment.Center
            ) {
                val viewH = maxHeight
                val viewWidthPx = with(density) { maxWidth.toPx() }
                val viewHeightPx = with(density) { viewH.toPx() }
                val bitmapFitScale = bitmap?.let {
                    minOf(viewWidthPx / it.width, viewHeightPx / it.height)
                } ?: 1f
                val fittedImageWidth = bitmap?.let {
                    with(density) { (it.width * bitmapFitScale).toDp() }
                } ?: 0.dp
                val fittedImageHeight = bitmap?.let {
                    with(density) { (it.height * bitmapFitScale).toDp() }
                } ?: 0.dp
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
                    // 手势层覆盖可用视口；图片本体显式按可用视口等比放大到最大适配尺寸。
                    // 仅设置 fillMaxWidth + heightIn 会让位图有时按像素原尺寸居中，
                    // 在高密度平板上因此出现两侧大片空白、图内文字难读。
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .transformable(transformState),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = fittedImageWidth, height = fittedImageHeight)
                                .graphicsLayer(
                                    scaleX = zoomState.scale,
                                    scaleY = zoomState.scale,
                                    translationX = zoomState.offsetX,
                                    translationY = zoomState.offsetY
                                )
                                .background(if (whitePlate) Color.White else Color(0xFF1C1C1E))
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { showImageActions = true }
                                )
                                .testTag("lightbox_image"),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = current.sourceName.ifBlank { "题目图片大图，长按查看信息和分享" },
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit,
                                colorFilter = invertFilter
                            )
                        }
                    }
                }
            }
        }

    }

    if (showImageActions) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable { showImageActions = false }
                .testTag("lightbox_image_actions"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .padding(24.dp)
                    .clickable { },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, ShirohaColors.LineStrong),
                shadowElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = current.sourceName.ifBlank { "题目图片" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(imageMetaText(current), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showImageActions = false }) { Text("取消") }
                        TextButton(
                            modifier = Modifier.testTag("lightbox_save"),
                            onClick = {
                                showImageActions = false
                                actionScope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        runCatching { saveQuestionImageToGallery(context, current) }.getOrDefault(false)
                                    }
                                    Toast.makeText(
                                        context,
                                        when {
                                            saved -> "已保存到相册"
                                            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> "保存到相册需要 Android 10 或更新版本"
                                            else -> "保存失败，请检查图片文件"
                                        },
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        ) { Text("保存到相册") }
                        TextButton(
                            modifier = Modifier.testTag("lightbox_share"),
                            onClick = {
                                showImageActions = false
                                runCatching { shareQuestionImage(context, current) }
                                    .onFailure {
                                        Toast.makeText(context, "暂时无法分享这张图片", Toast.LENGTH_LONG).show()
                                    }
                            }
                        ) { Text("分享图片") }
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
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(width = 58.dp, height = 42.dp)
            .testTag(tag)
            .then(if (selected != null) Modifier.semantics { this.selected = selected } else Modifier),
        shape = RoundedCornerShape(13.dp),
        color = if (selected == true) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, if (selected == true) Color.White else Color.White.copy(alpha = 0.42f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (tag == "lightbox_close") {
                Icon(Icons.Rounded.Close, contentDescription = label, tint = Color.White)
            } else {
                Text(
                    text = label,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }
        }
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
        // Keep alpha so transparent padding can be detected and cropped; RGB_565 turns
        // transparent pixels black and incorrectly treats the entire image as content.
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeFile(path, decodeOptions)
        ?.let(::trimQuestionImageWhitespace)
        ?.asImageBitmap()
}

/**
 * Trims outer near-white/transparent margins in the display bitmap. The original asset is never
 * rewritten; a small safety pad protects labels and thin strokes near the content boundary.
 */
internal fun trimQuestionImageWhitespace(bitmap: Bitmap): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width < 32 || height < 32) return bitmap

    var left = width
    var top = height
    var right = -1
    var bottom = -1
    val row = IntArray(width)
    for (y in 0 until height) {
        bitmap.getPixels(row, 0, width, 0, y, width, 1)
        for (x in 0 until width) {
            val pixel = row[x]
            val isContent = android.graphics.Color.alpha(pixel) > 16 &&
                (android.graphics.Color.red(pixel) < 242 ||
                    android.graphics.Color.green(pixel) < 242 ||
                    android.graphics.Color.blue(pixel) < 242)
            if (isContent) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
    }
    if (right < left || bottom < top) return bitmap

    val padX = maxOf(8, (width * 0.025f).toInt())
    val padY = maxOf(8, (height * 0.025f).toInt())
    left = (left - padX).coerceAtLeast(0)
    top = (top - padY).coerceAtLeast(0)
    right = (right + padX + 1).coerceAtMost(width)
    bottom = (bottom + padY + 1).coerceAtMost(height)
    val cropWidth = right - left
    val cropHeight = bottom - top

    if (cropWidth == width && cropHeight == height) return bitmap
    return Bitmap.createBitmap(bitmap, left, top, cropWidth, cropHeight)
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
