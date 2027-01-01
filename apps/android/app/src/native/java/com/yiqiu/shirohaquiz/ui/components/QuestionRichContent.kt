package com.yiqiu.shirohaquiz.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.ui.text.QuestionImageProtocol

/**
 * 题干/解析富文本 + 原位图片混排 + 题尾兜底 + 解析配图隔离。
 *
 * 图片锚点通过 `__SHIROHA_IMG_n__` 哨兵穿透代码格式化与内联填空解析，
 * 因此调用方生成 [inlineBlank] 时必须使用 [QuestionImageProtocol.maskMarkers] 后的文本。
 * 旧版无 marker 的题尾图由 [QuestionImageProtocol.unreferencedImageIds] 兜底展示，
 * 不改写原题干任何字符。
 */
@Composable
fun QuestionRichContent(
    text: String,
    images: List<QuestionImage>,
    modifier: Modifier = Modifier,
    excludeText: String = "",
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    inlineBlank: InlineBlankUiState? = null,
    maxPreviewHeight: Dp = 360.dp,
    showMeta: Boolean = true,
    showImages: Boolean = true,
    onPinImage: ((Int) -> Unit)? = null
) {
    val masked = remember(text) { QuestionImageProtocol.maskMarkers(text) }
    val lookup = remember(images) { QuestionImageProtocol.buildLookup(images) }
    val excluded = remember(text, excludeText, images) {
        QuestionImageProtocol.collectExcludedImageRefs(text, excludeText, lookup)
    }
    val visibleImages = remember(images, excluded) {
        images.filter { image ->
            val src = QuestionImageProtocol.srcOf(image)
            src.isNotBlank() &&
                !excluded.ids.contains(image.id.lowercase()) &&
                !excluded.srcs.contains(src)
        }
    }
    val tailImageIds = remember(text, excludeText, images) {
        QuestionImageProtocol.unreferencedImageIds(text, excludeText, images)
    }
    val tailImages = remember(tailImageIds, lookup) {
        tailImageIds.mapNotNull { QuestionImageProtocol.resolveImage(lookup, it) }
    }
    var lightboxIndex by remember { mutableIntStateOf(-1) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CodeRichText(
            text = masked.text,
            modifier = Modifier.fillMaxWidth(),
            style = style,
            color = color,
            fontWeight = fontWeight,
            inlineBlank = inlineBlank,
            imageSlots = masked.slots,
            imageContent = if (masked.hasImages) { markerId ->
                if (!showImages) {
                    Spacer(Modifier.size(0.dp))
                } else {
                val resolved = QuestionImageProtocol.resolveImage(lookup, markerId)
                if (resolved == null) {
                    Text(
                        text = "[图片缺失：$markerId]",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("question_image_missing_$markerId")
                    )
                } else {
                    val index = visibleImages.indexOfFirst { it.localPath == resolved.localPath }
                        .takeIf { it >= 0 } ?: 0
                    QuestionImageInlineCard(
                        image = resolved,
                        onOpen = { lightboxIndex = index },
                        maxPreviewHeight = maxPreviewHeight,
                        showMeta = showMeta,
                        testTag = "question_inline_image_$markerId",
                        onPin = onPinImage?.let { cb -> { cb(index) } }
                    )
                }
                }
            } else null
        )

        if (showImages && tailImages.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            QuestionImagesBlock(
                images = tailImages,
                maxPreviewHeight = maxPreviewHeight,
                showMeta = showMeta,
                lightboxImages = visibleImages,
                onOpenLightbox = { lightboxIndex = it }
            )
        }
    }

    if (lightboxIndex >= 0 && visibleImages.isNotEmpty()) {
        QuestionImageLightbox(
            images = visibleImages,
            startIndex = lightboxIndex.coerceIn(visibleImages.indices),
            onDismiss = { lightboxIndex = -1 }
        )
    }
}
