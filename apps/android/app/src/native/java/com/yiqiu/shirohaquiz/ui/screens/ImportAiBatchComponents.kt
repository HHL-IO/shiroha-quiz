package com.yiqiu.shirohaquiz.ui.screens

import com.yiqiu.shirohaquiz.state.BankChapter
import com.yiqiu.shirohaquiz.state.BankOverwriteMatcher
import com.yiqiu.shirohaquiz.state.BankOverwritePreview
import com.yiqiu.shirohaquiz.state.BankOverwriteSummary
import com.yiqiu.shirohaquiz.state.BankImportSelection

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import android.content.ClipData
import android.content.ClipboardManager as SystemClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.ai.AiRefactorResult
import com.yiqiu.shirohaquiz.ai.AiAnalysisSuggestion
import com.yiqiu.shirohaquiz.ai.AiReviewSuggestion
import com.yiqiu.shirohaquiz.ai.ShirohaAiClient
import com.yiqiu.shirohaquiz.ai.RefactorSegments
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.suspendCancellableCoroutine
import com.yiqiu.shirohaquiz.document.DocumentImportDraft
import com.yiqiu.shirohaquiz.importer.model.ImportDiagnostics
import com.yiqiu.shirohaquiz.importer.model.ImportResult
import com.yiqiu.shirohaquiz.importer.model.ImportWarning
import com.yiqiu.shirohaquiz.importer.model.ClozeSupport
import com.yiqiu.shirohaquiz.importer.model.MultiBlankSupport
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.importer.assets.QuestionImageBinder
import com.yiqiu.shirohaquiz.importer.assets.QuestionImageAssetManager
import com.yiqiu.shirohaquiz.importer.assets.QuestionImageMarker
import com.yiqiu.shirohaquiz.importer.assets.QuestionImportAssetExtractor
import com.yiqiu.shirohaquiz.ui.text.QuestionImageProtocol
import java.io.File
import com.yiqiu.shirohaquiz.document.DocumentImageBinding
import com.yiqiu.shirohaquiz.document.DocumentRecognitionManager
import com.yiqiu.shirohaquiz.document.DocumentImportTarget
import com.yiqiu.shirohaquiz.importer.model.WarningLevel
import com.yiqiu.shirohaquiz.importer.parser.QuizImportParser
import com.yiqiu.shirohaquiz.importer.parser.TextImportDecoder
import com.yiqiu.shirohaquiz.importer.parser.readImportText
import com.yiqiu.shirohaquiz.importer.parser.LimitedImportStream
import com.yiqiu.shirohaquiz.importer.parser.MAX_IMPORT_BYTES
import com.yiqiu.shirohaquiz.importer.validate.ImportValidator
import com.yiqiu.shirohaquiz.state.DEFAULT_BANK_GROUP_NAME
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.ui.components.ActionPillButton
import com.yiqiu.shirohaquiz.ui.components.AiAnalysisFillPanel
import com.yiqiu.shirohaquiz.R
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.LoadingIllustration
import com.yiqiu.shirohaquiz.ui.components.ClozeAnswerEditor
import com.yiqiu.shirohaquiz.ui.components.MultiBlankAnswerEditor
import com.yiqiu.shirohaquiz.ui.components.NoticeCard
import com.yiqiu.shirohaquiz.ui.components.QuestionImagesBlock
import com.yiqiu.shirohaquiz.ui.components.QuestionRichContent
import com.yiqiu.shirohaquiz.ui.text.ImportImageReviewSupport
import com.yiqiu.shirohaquiz.ui.components.ShirohaDangerConfirmDialog
import com.yiqiu.shirohaquiz.ui.components.ShirohaHeader
import com.yiqiu.shirohaquiz.ui.components.StatusChip
import com.yiqiu.shirohaquiz.ui.components.shirohaNoRippleClickable
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaMotion
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing
import com.yiqiu.shirohaquiz.BuildConfig
import com.yiqiu.shirohaquiz.ui.components.MathText
import com.yiqiu.shirohaquiz.ui.text.LatexSegmenter
import com.yiqiu.shirohaquiz.ui.util.bankDisplayPath
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

import com.yiqiu.shirohaquiz.ai.AiImageMarkerGuard

internal const val AI_CUSTOM_TOTAL_CHOICE = -1

internal enum class AiImportTaskMode(val displayName: String) {
    REVIEW("AI 核对"),
    ANALYSIS("AI 补解析")
}

internal enum class AiImportScope {
    CURRENT_FILTER,
    CURRENT_QUESTION,
    ANOMALY,
    ALL,
    CUSTOM_RANGE
}

internal enum class AiImportBatchStatus {
    RUNNING,
    STOPPING,
    STOPPED,
    COMPLETED,
    FAILED
}

internal data class AiImportBatchState(
    val mode: AiImportTaskMode,
    val scopeLabel: String,
    val status: AiImportBatchStatus,
    val total: Int,
    val completed: Int,
    val generated: Int,
    val missing: Int,
    val currentBatch: Int,
    val totalBatches: Int,
    val failedBatches: Int,
    val elapsedSeconds: Int,
    val pendingQuestionIds: List<String>,
    val message: String
)

internal sealed interface AiImportBatchResponse {
    data class Review(val suggestions: List<AiReviewSuggestion>) : AiImportBatchResponse
    data class Analysis(val suggestions: List<AiAnalysisSuggestion>) : AiImportBatchResponse
}

internal fun aiImportBatchSize(mode: AiImportTaskMode): Int {
    val configuredSize = QuizRepository.aiMaxQuestions.coerceIn(5, 100)
    return when (mode) {
        AiImportTaskMode.REVIEW -> configuredSize
        AiImportTaskMode.ANALYSIS -> configuredSize.coerceAtMost(10)
    }
}

internal fun aiImportScopeQuestions(
    mode: AiImportTaskMode,
    scope: AiImportScope,
    questions: List<Question>,
    warnings: List<ImportWarning>,
    currentFilter: ReviewFilter,
    currentIndex: Int,
    customStart: Int,
    customEnd: Int,
    aiSuggestions: List<AiReviewSuggestion>,
    aiReviewedQuestionIds: List<String>,
    aiAnalyzedQuestionIds: List<String>,
    aiAnalysisAppliedQuestionIds: List<String>
): List<Question> {
    val scopedQuestions = when (scope) {
        AiImportScope.CURRENT_FILTER -> questions.filter { question: Question ->
            questionMatchesFilter(
                question = question,
                warnings = warningsForQuestion(question, warnings),
                filter = currentFilter,
                aiSuggestions = aiSuggestionsForQuestion(question, aiSuggestions),
                aiReviewedQuestionIds = aiReviewedQuestionIds,
                aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds
            )
        }
        AiImportScope.CURRENT_QUESTION -> questions.getOrNull(currentIndex)?.let { listOf(it) }.orEmpty()
        AiImportScope.ANOMALY -> questions.filter { question: Question ->
            hasReviewAnomaly(question, warningsForQuestion(question, warnings))
        }
        AiImportScope.ALL -> questions
        AiImportScope.CUSTOM_RANGE -> {
            if (questions.isEmpty() || customStart < 1 || customEnd < customStart) {
                emptyList()
            } else {
                val startIndex = (customStart - 1).coerceIn(0, questions.lastIndex)
                val endExclusive = customEnd.coerceIn(startIndex + 1, questions.size)
                questions.subList(startIndex, endExclusive)
            }
        }
    }
    return when (mode) {
        AiImportTaskMode.REVIEW -> scopedQuestions
        AiImportTaskMode.ANALYSIS -> scopedQuestions.filter(::shouldApplyAiAnalysis)
    }
}

internal fun aiImportScopeLabel(
    mode: AiImportTaskMode,
    scope: AiImportScope,
    currentFilterLabel: String,
    customStart: Int,
    customEnd: Int
): String {
    return when (mode) {
        AiImportTaskMode.REVIEW -> when (scope) {
            AiImportScope.CURRENT_FILTER -> "当前筛选：$currentFilterLabel"
            AiImportScope.CURRENT_QUESTION -> "当前题"
            AiImportScope.ANOMALY -> "仅异常题"
            AiImportScope.ALL -> "全部题目"
            AiImportScope.CUSTOM_RANGE -> "第${customStart}～${customEnd}题"
        }
        AiImportTaskMode.ANALYSIS -> when (scope) {
            AiImportScope.CURRENT_FILTER -> "当前筛选中的缺/短解析题"
            AiImportScope.CURRENT_QUESTION -> "当前题"
            AiImportScope.ANOMALY -> "异常题中的缺/短解析题"
            AiImportScope.ALL -> "全部缺/短解析题"
            AiImportScope.CUSTOM_RANGE -> "第${customStart}～${customEnd}题中的缺/短解析题"
        }
    }
}

internal fun aiImportScopeOptionLabel(
    mode: AiImportTaskMode,
    scope: AiImportScope
): String = when (mode) {
    AiImportTaskMode.REVIEW -> when (scope) {
        AiImportScope.CURRENT_FILTER -> "当前筛选结果"
        AiImportScope.CURRENT_QUESTION -> "当前题"
        AiImportScope.ANOMALY -> "仅异常题"
        AiImportScope.ALL -> "全部题目"
        AiImportScope.CUSTOM_RANGE -> "自定义范围"
    }
    AiImportTaskMode.ANALYSIS -> when (scope) {
        AiImportScope.CURRENT_FILTER -> "当前筛选中的缺/短解析题"
        AiImportScope.CURRENT_QUESTION -> "当前题"
        AiImportScope.ANOMALY -> "异常题中的缺/短解析题"
        AiImportScope.ALL -> "全部缺/短解析题"
        AiImportScope.CUSTOM_RANGE -> "自定义范围内缺/短解析题"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AiImportRangeSheet(
    mode: AiImportTaskMode,
    selectedScope: AiImportScope,
    scopeCounts: Map<AiImportScope, Int>,
    currentFilterLabel: String,
    customRangeStart: Int,
    customRangeEnd: Int,
    skipProcessed: Boolean,
    totalChoice: Int,
    customTotal: Int,
    eligibleCount: Int,
    plannedCount: Int,
    estimatedBatches: Int,
    batchSize: Int,
    onScopeChange: (AiImportScope) -> Unit,
    onSkipProcessedChange: (Boolean) -> Unit,
    onTotalChoiceChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    onStart: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = ShirohaSpacing.Xl)
                .padding(bottom = ShirohaSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            Text(
                text = mode.displayName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "选择本次需要处理的题目",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "处理范围",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            AiImportScope.values().forEach { scope ->
                val subtitle = when (scope) {
                    AiImportScope.CURRENT_FILTER -> "当前筛选：$currentFilterLabel"
                    AiImportScope.CUSTOM_RANGE -> "按导入列表顺序：第${customRangeStart}～${customRangeEnd}题"
                    else -> null
                }
                AiImportScopeOptionRow(
                    label = aiImportScopeOptionLabel(
                        mode = mode,
                        scope = scope
                    ),
                    subtitle = subtitle,
                    count = scopeCounts[scope] ?: 0,
                    selected = selectedScope == scope,
                    onClick = { onScopeChange(scope) }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (mode == AiImportTaskMode.REVIEW) "跳过已经核对的题目" else "跳过已经尝试过的题目",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (mode == AiImportTaskMode.REVIEW) {
                            "关闭后可重新核对当前范围。"
                        } else {
                            "关闭后可重试仍缺少解析的题目。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = skipProcessed,
                    onCheckedChange = onSkipProcessedChange
                )
            }

            Text(
                text = "本次最多处理",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(10, 20, 50, AI_CUSTOM_TOTAL_CHOICE).forEach { choice ->
                    val label = when {
                        choice == AI_CUSTOM_TOTAL_CHOICE && totalChoice == AI_CUSTOM_TOTAL_CHOICE -> "${customTotal}题"
                        choice == AI_CUSTOM_TOTAL_CHOICE -> "自定义"
                        else -> choice.toString()
                    }
                    AiImportTotalChoice(
                        label = label,
                        selected = totalChoice == choice,
                        modifier = Modifier.weight(1f),
                        onClick = { onTotalChoiceChange(choice) }
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(ShirohaRadius.Md),
                color = ShirohaColors.CardMuted,
                border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "当前可处理：$eligibleCount 题",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "预计本次处理：$plannedCount 题${if (plannedCount > 0) " · $estimatedBatches 批" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "每批最多 $batchSize 题，由软件自动分批。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (mode == AiImportTaskMode.ANALYSIS) {
                        Text(
                            text = "只处理缺少或过短的解析，不覆盖已有完整解析。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    modifier = Modifier.weight(0.35f),
                    onClick = onDismiss
                ) {
                    Text("取消")
                }
                ActionPillButton(
                    icon = Icons.Rounded.PlayArrow,
                    text = if (mode == AiImportTaskMode.REVIEW) "开始核对" else "开始补解析",
                    primary = true,
                    modifier = Modifier
                        .weight(0.65f)
                        .height(ShirohaDimens.ActionButtonMinHeight),
                    fillWidthContent = true,
                    enabled = plannedCount > 0,
                    onClick = onStart
                )
            }
        }
    }
}

@Composable
internal fun AiImportScopeOptionRow(
    label: String,
    subtitle: String?,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .shirohaNoRippleClickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = "$count 题",
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun AiImportTotalChoice(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .shirohaNoRippleClickable(onClick = onClick),
        shape = RoundedCornerShape(ShirohaRadius.Pill),
        color = if (selected) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardWhite86,
        border = BorderStroke(
            ShirohaDimens.Hairline,
            if (selected) ShirohaColors.LineSelected else ShirohaColors.LineSoft
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
internal fun AiImportBatchProgressCard(
    state: AiImportBatchState,
    onStop: () -> Unit,
    onContinue: () -> Unit
) {
    val progress = if (state.total <= 0) 0f else state.completed.toFloat() / state.total.toFloat()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(ShirohaRadius.Lg),
        color = ShirohaColors.CardMuted,
        border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (state.status) {
                        AiImportBatchStatus.RUNNING -> "${state.mode.displayName}中"
                        AiImportBatchStatus.STOPPING -> "正在停止${state.mode.displayName}"
                        AiImportBatchStatus.STOPPED -> "${state.mode.displayName}已停止"
                        AiImportBatchStatus.COMPLETED -> "${state.mode.displayName}完成"
                        AiImportBatchStatus.FAILED -> "${state.mode.displayName}失败"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${state.completed}/${state.total}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = state.scopeLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LinearProgressIndicator(
                progress = progress.coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "当前批次 ${state.currentBatch}/${state.totalBatches} · 已用时 ${formatElapsedSeconds(state.elapsedSeconds)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = when (state.mode) {
                    AiImportTaskMode.REVIEW -> "生成建议 ${state.generated} 条${if (state.failedBatches > 0) " · 失败批次 ${state.failedBatches}" else ""}"
                    AiImportTaskMode.ANALYSIS -> "成功写入 ${state.generated} 题 · 未写入 ${state.missing} 题${if (state.failedBatches > 0) " · 失败批次 ${state.failedBatches}" else ""}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = state.message,
                style = MaterialTheme.typography.bodySmall,
                color = if (state.status == AiImportBatchStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            when (state.status) {
                AiImportBatchStatus.RUNNING -> {
                    TextButton(onClick = onStop) {
                        Text("停止处理")
                    }
                }
                AiImportBatchStatus.STOPPING -> {
                    Text(
                        text = "当前请求完成后停止，已完成结果不会丢失。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                AiImportBatchStatus.STOPPED,
                AiImportBatchStatus.FAILED -> {
                    if (state.pendingQuestionIds.isNotEmpty()) {
                        ActionPillButton(
                            icon = Icons.Rounded.Refresh,
                            text = "继续处理",
                            primary = true,
                            onClick = onContinue
                        )
                    }
                }
                AiImportBatchStatus.COMPLETED -> {
                    ActionPillButton(
                        icon = Icons.Rounded.Refresh,
                        text = "继续处理",
                        primary = false,
                        onClick = onContinue
                    )
                }
            }
        }
    }
}

@Composable
internal fun AiNumberInputDialog(
    title: String,
    message: String,
    value: String,
    label: String,
    error: String?,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = { Text(label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    isError = error != null
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
internal fun AiRangeInputDialog(
    startValue: String,
    endValue: String,
    maxQuestionCount: Int,
    error: String?,
    onStartValueChange: (String) -> Unit,
    onEndValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义题目范围") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "按当前导入列表顺序计算，共 $maxQuestionCount 题。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = startValue,
                        onValueChange = onStartValueChange,
                        label = { Text("起始题") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        isError = error != null
                    )
                    OutlinedTextField(
                        value = endValue,
                        onValueChange = onEndValueChange,
                        label = { Text("结束题") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        isError = error != null
                    )
                }
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

internal fun formatElapsedSeconds(totalSeconds: Int): String {
    val safeSeconds = totalSeconds.coerceAtLeast(0)
    val minutes = safeSeconds / 60
    val seconds = safeSeconds % 60
    return if (minutes > 0) "${minutes}分${seconds}秒" else "${seconds}秒"
}

