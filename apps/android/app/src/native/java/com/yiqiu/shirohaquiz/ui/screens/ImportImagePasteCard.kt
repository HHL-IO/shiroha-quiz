package com.yiqiu.shirohaquiz.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.importer.assets.QuestionImageAssetManager
import com.yiqiu.shirohaquiz.importer.assets.QuestionImageMarker
import com.yiqiu.shirohaquiz.importer.assets.QuestionImportAssetExtractor
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.QuestionImagePreview
import com.yiqiu.shirohaquiz.ui.text.ImportImageReviewSupport
import com.yiqiu.shirohaquiz.ui.text.QuestionImageProtocol
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImportImagePasteCard(
    draftCount: Int,
    pendingImages: List<QuestionImageProtocol.PendingImage>,
    storageStats: QuestionImageAssetManager.StorageStats,
    remoteFetchEnabled: Boolean,
    onRemoteFetchToggle: (Boolean) -> Unit,
    onPaste: () -> Unit,
    onPickImages: () -> Unit,
    onFillPending: (String) -> Unit,
    onDropPending: (String) -> Unit,
    onClearDrafts: () -> Unit,
    onRefreshStorage: () -> Unit,
    onLoadDemoBank: (() -> Unit)? = null,
    onCleanupOrphans: (() -> QuestionImageAssetManager.OrphanCleanupResult)? = null,
    onRetryFetchPending: (() -> Unit)? = null,
    onVisionRecognize: (() -> Unit)? = null,
    draftImages: List<QuestionImportAssetExtractor.ExtractedImportImage> = emptyList(),
    rawText: String = "",
    onInsertMarker: ((String) -> Unit)? = null,
    onRemoveDraftImage: ((String) -> Unit)? = null,
    enabled: Boolean = true
) {
    var cleanupFeedback by remember { mutableStateOf<String?>(null) }
    var advancedExpanded by remember { mutableStateOf(false) }

    GlassCard(contentPadding = ShirohaSpacing.Lg) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "图文粘贴与录入",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { advancedExpanded = !advancedExpanded },
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .height(32.dp)
                        .testTag("import_paste_advanced_toggle")
                ) {
                    Text(
                        text = if (advancedExpanded) "收起工具" else "更多图文工具",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Icon(
                        imageVector = if (advancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = "支持网页富文本、截图、选图及 AI 识图（按内容去重存储）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPaste,
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .testTag("import_paste_button")
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("粘贴网页 / 截图", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onPickImages,
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .testTag("import_pick_button")
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("选择图片插入", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (onVisionRecognize != null) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onVisionRecognize,
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .testTag("import_vision_recognize")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("AI 识图录题（拍照/截图）", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (advancedExpanded) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(ShirohaRadius.Md),
                    color = ShirohaColors.CardWhite62,
                    border = BorderStroke(1.dp, ShirohaColors.LineSoft)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "自动抓取外链图（默认关闭，仅导入期请求）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = remoteFetchEnabled,
                                onCheckedChange = onRemoteFetchToggle,
                                enabled = enabled
                            )
                        }
                        if (onLoadDemoBank != null) {
                            OutlinedButton(
                                onClick = onLoadDemoBank,
                                enabled = enabled,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("import_load_image_demo_bank")
                            ) {
                                Text("一键加载图文测试题库（5 题内置样例）")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = onRefreshStorage, enabled = enabled) {
                                Text(
                                    "本地图片 ${formatImageBytes(storageStats.imageBytes)} · ${storageStats.imageCount} 张",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            if (onCleanupOrphans != null) {
                                TextButton(
                                    onClick = {
                                        val result = onCleanupOrphans.invoke()
                                        onRefreshStorage()
                                        cleanupFeedback = if (result.deletedCount > 0) {
                                            "已清理 ${result.deletedCount} 张未引用图片，释放 ${formatImageBytes(result.reclaimedBytes)}"
                                        } else {
                                            "当前没有可回收的未引用图片"
                                        }
                                    },
                                    enabled = enabled,
                                    modifier = Modifier.testTag("import_cleanup_orphans")
                                ) {
                                    Text("清理未引用图片", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        cleanupFeedback?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("import_cleanup_orphans_result")
                            )
                        }
                    }
                }
            }

            if (draftCount > 0 || pendingImages.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(ShirohaRadius.Md),
                    color = ShirohaColors.CardWhite62,
                    border = BorderStroke(1.dp, ShirohaColors.LineSoft)
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "就绪 $draftCount 张${if (pendingImages.isNotEmpty()) " · 待补图 ${pendingImages.size} 张" else ""}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            if (pendingImages.isNotEmpty() && onRetryFetchPending != null) {
                                TextButton(
                                    onClick = onRetryFetchPending,
                                    enabled = enabled,
                                    modifier = Modifier.testTag("import_retry_fetch_pending")
                                ) { Text("抓取外链") }
                            }
                            TextButton(
                                onClick = onClearDrafts,
                                enabled = enabled,
                                modifier = Modifier.testTag("import_clear_drafts")
                            ) { Text("清空草稿图片") }
                        }
                        if (draftImages.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .testTag("import_draft_thumbnails"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                draftImages.forEach { entry ->
                                    val id = QuestionImageMarker.markerId(entry.marker) ?: entry.image.id.ifBlank { "img" }
                                    val referenced = ImportImageReviewSupport.isDraftReferencedInText(entry, rawText)
                                    Surface(
                                        modifier = Modifier.width(128.dp),
                                        shape = RoundedCornerShape(ShirohaRadius.Md),
                                        color = ShirohaColors.CardWhite62,
                                        border = BorderStroke(1.dp, ShirohaColors.LineSoft)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            QuestionImagePreview(
                                                image = entry.image,
                                                maxPreviewHeight = 64.dp,
                                                showMeta = false,
                                                onOpen = {}
                                            )
                                            Text(
                                                text = "$id · ${if (referenced) "已引用" else "未引用"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (referenced) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                if (onInsertMarker != null) {
                                                    TextButton(
                                                        onClick = { onInsertMarker(entry.marker) },
                                                        enabled = enabled
                                                    ) {
                                                        Text("插入", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                                if (onRemoveDraftImage != null) {
                                                    TextButton(
                                                        onClick = { onRemoveDraftImage(id) },
                                                        enabled = enabled,
                                                        modifier = Modifier.testTag("import_draft_remove_$id")
                                                    ) {
                                                        Text(
                                                            "删",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.error
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (pendingImages.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                pendingImages.forEach { pending ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { onFillPending(pending.id) },
                                        enabled = enabled,
                                        label = {
                                            Text("${pending.id} 待补图 · 点此补全",
                                                style = MaterialTheme.typography.labelSmall)
                                        },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { onDropPending(pending.id) },
                                                enabled = enabled,
                                                modifier = Modifier.size(20.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "丢弃 ${pending.id}",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatImageBytes(bytes: Long): String {
    if (bytes < 1024) return "${bytes}B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${kb.toInt()}KB"
    return "${String.format("%.1f", kb / 1024.0)}MB"
}
