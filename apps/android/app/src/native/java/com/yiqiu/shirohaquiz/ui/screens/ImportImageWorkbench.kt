package com.yiqiu.shirohaquiz.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.importer.assets.QuestionImageMarker
import com.yiqiu.shirohaquiz.importer.assets.QuestionImportAssetExtractor
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.ui.components.ActionPillButton
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.NoticeCard
import com.yiqiu.shirohaquiz.ui.components.QuestionImageLightbox
import com.yiqiu.shirohaquiz.ui.components.QuestionImagePreview
import com.yiqiu.shirohaquiz.ui.components.QuestionRichContent
import com.yiqiu.shirohaquiz.ui.text.ImportImageReviewSupport
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius

@Composable
internal fun UnboundImportImagesCard(
    unboundImages: List<QuestionImportAssetExtractor.ExtractedImportImage>,
    onBindToStem: (QuestionImportAssetExtractor.ExtractedImportImage) -> Unit,
    onBindToAnalysis: (QuestionImportAssetExtractor.ExtractedImportImage) -> Unit,
    onIgnore: (String) -> Unit
) {
    if (unboundImages.isEmpty()) return
    GlassCard(modifier = Modifier.testTag("review_unbound_images_card")) {
        Text(
            text = "未绑定图片池 · ${unboundImages.size} 张",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "以下图片来自导入文档或粘贴草稿，尚未归属到任何题目，可一键绑定到当前题。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            unboundImages.forEachIndexed { index, entry ->
                val labelId = QuestionImageMarker.markerId(entry.marker) ?: entry.image.id.ifBlank { "img_${index + 1}" }
                Surface(
                    modifier = Modifier.width(232.dp),
                    shape = RoundedCornerShape(ShirohaRadius.Md),
                    color = ShirohaColors.CardWhite62,
                    border = BorderStroke(1.dp, ShirohaColors.LineSoft)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = labelId,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        QuestionImagePreview(
                            image = entry.image,
                            maxPreviewHeight = 96.dp,
                            showMeta = false,
                            onOpen = {}
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            TextButton(
                                onClick = { onBindToStem(entry) },
                                modifier = Modifier.testTag("unbound_bind_stem_$index")
                            ) {
                                Text("绑到当前题干", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(
                                onClick = { onBindToAnalysis(entry) },
                                modifier = Modifier.testTag("unbound_bind_analysis_$index")
                            ) {
                                Text("绑到当前解析", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        TextButton(
                            onClick = { onIgnore(entry.image.localPath) },
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("unbound_ignore_$index")
                        ) {
                            Text("忽略", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReviewQuestionWysiwygPreviewCard(
    question: Question
) {
    val isImageQ = remember(question.id, question.question, question.analysis, question.images) {
        ImportImageReviewSupport.isImageQuestion(question)
    }
    var expanded by remember(question.id) { mutableStateOf(isImageQ) }
    GlassCard(modifier = Modifier.testTag("review_wysiwyg_preview_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "所见即所得预览",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "收起" else "展开", style = MaterialTheme.typography.labelMedium)
            }
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            QuestionRichContent(
                text = question.question,
                images = question.images,
                excludeText = question.analysis,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxPreviewHeight = 240.dp,
                showMeta = false
            )
            if (question.analysis.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                QuestionRichContent(
                    text = "解析：${question.analysis}",
                    images = question.images,
                    excludeText = question.question,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxPreviewHeight = 200.dp,
                    showMeta = false
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewQuestionImagesWorkbenchCard(
    question: Question,
    onQuestionChange: (Question) -> Unit,
    onPasteIntoField: (Boolean) -> EditorPasteResult,
    onPickImagesIntoField: (Boolean) -> Unit,
    onRequestRemoveAllImages: () -> Unit
) {
    var pasteFeedback by remember(question.id) { mutableStateOf<String?>(null) }
    var pasteWarn by remember(question.id) { mutableStateOf(false) }
    var lightboxIndex by remember(question.id) { mutableIntStateOf(-1) }
    val missingIds = remember(question.question, question.analysis, question.images) {
        ImportImageReviewSupport.missingImageMarkerIds(question)
    }

    GlassCard(modifier = Modifier.testTag("review_images_workbench_card")) {
        Text(
            text = "题目图片工作台（${question.images.size} 张）",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "支持单题粘贴截图/富文本、从相册补图、题干⇄解析迁移、调整顺序及逐张删除（同步清理正文锚点）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (missingIds.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            NoticeCard(
                "检测到缺失图片标记：${missingIds.joinToString("、")}，可点击下方粘贴/选图补全或删除无效标记。",
                warning = true
            )
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            EditorPasteButton(
                fieldLabel = "题干",
                tag = "review_paste_stem",
                onPaste = { onPasteIntoField(true) },
                onResult = { res ->
                    pasteFeedback = res.message
                    pasteWarn = res.warning
                }
            )
            EditorPasteButton(
                fieldLabel = "解析",
                tag = "review_paste_analysis",
                onPaste = { onPasteIntoField(false) },
                onResult = { res ->
                    pasteFeedback = res.message
                    pasteWarn = res.warning
                }
            )
            TextButton(
                onClick = { onPickImagesIntoField(true) },
                modifier = Modifier.testTag("review_pick_stem")
            ) {
                Text("选图到题干", style = MaterialTheme.typography.labelMedium)
            }
            TextButton(
                onClick = { onPickImagesIntoField(false) },
                modifier = Modifier.testTag("review_pick_analysis")
            ) {
                Text("选图到解析", style = MaterialTheme.typography.labelMedium)
            }
        }
        pasteFeedback?.let {
            Spacer(Modifier.height(4.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = if (pasteWarn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("review_paste_feedback")
            )
        }

        if (question.images.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                question.images.forEachIndexed { index, image ->
                    val roleLabel = ImportImageReviewSupport.imageRoleLabel(question, image)
                    val moveToAnalysis = roleLabel != "解析"
                    val imgId = image.id.ifBlank { "img_${index + 1}" }
                    Surface(
                        shape = RoundedCornerShape(ShirohaRadius.Md),
                        color = ShirohaColors.CardWhite62,
                        border = BorderStroke(1.dp, ShirohaColors.LineSoft)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${index + 1} · $imgId · $roleLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("review_image_meta_$imgId"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (image.width != null && image.height != null) {
                                    Text(
                                        text = "${image.width}×${image.height}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            QuestionImagePreview(
                                image = image,
                                maxPreviewHeight = 220.dp,
                                showMeta = false,
                                onOpen = { lightboxIndex = index }
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TextButton(
                                    onClick = {
                                        onQuestionChange(
                                            ImportImageReviewSupport.moveImageBetweenStemAndAnalysis(
                                                question,
                                                imgId,
                                                toAnalysis = moveToAnalysis
                                            )
                                        )
                                    },
                                    modifier = Modifier.testTag("review_image_toggle_role_$imgId")
                                ) {
                                    Text(
                                        if (moveToAnalysis) "移至解析" else "移至题干",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                if (question.images.size > 1) {
                                    TextButton(
                                        enabled = index > 0,
                                        onClick = {
                                            onQuestionChange(
                                                ImportImageReviewSupport.moveImageOrder(question, imgId, -1)
                                            )
                                        }
                                    ) {
                                        Text("上移", style = MaterialTheme.typography.labelMedium)
                                    }
                                    TextButton(
                                        enabled = index < question.images.lastIndex,
                                        onClick = {
                                            onQuestionChange(
                                                ImportImageReviewSupport.moveImageOrder(question, imgId, 1)
                                            )
                                        }
                                    ) {
                                        Text("下移", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        onQuestionChange(
                                            ImportImageReviewSupport.removeImageAndMarkers(question, imgId)
                                        )
                                    },
                                    modifier = Modifier.testTag("review_image_delete_$imgId")
                                ) {
                                    Text(
                                        "删除此图",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            ActionPillButton(
                icon = Icons.Rounded.Delete,
                text = "移除本题全部图片",
                primary = false,
                onClick = onRequestRemoveAllImages
            )
        }
    }

    if (lightboxIndex >= 0 && question.images.isNotEmpty()) {
        QuestionImageLightbox(
            images = question.images,
            startIndex = lightboxIndex.coerceIn(question.images.indices),
            onDismiss = { lightboxIndex = -1 }
        )
    }
}
