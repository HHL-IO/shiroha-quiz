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

@Composable
internal fun LargeImportTextPreview(
    text: String,
    label: String,
    showEditButton: Boolean = true,
    onEditFullText: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(ShirohaRadius.Lg),
        color = ShirohaColors.CardWhite78,
        border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (showEditButton) {
                    Spacer(Modifier.width(10.dp))
                    ActionPillButton(
                        icon = Icons.Rounded.Edit,
                        text = "编辑全文",
                        primary = false,
                        onClick = onEditFullText
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            SelectionContainer {
                Text(
                    text = text.take(LARGE_TEXT_PREVIEW_CHARS).trimEnd() + if (text.length > LARGE_TEXT_PREVIEW_CHARS) "\n……" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun FullImportTextEditorScreen(
    title: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onBack: () -> Unit
) {
    var showFindReplaceDialog by rememberSaveable { mutableStateOf(false) }
    var findText by rememberSaveable { mutableStateOf("") }
    var replaceText by rememberSaveable { mutableStateOf("") }
    var useRegexFind by rememberSaveable { mutableStateOf(false) }
    var findReplaceError by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ShirohaSpacing.Xl, vertical = ShirohaSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)) {
            Text(
                text = "Edit",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                EditorSaveButton(onClick = onBack)
            }
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(ShirohaRadius.Lg),
            color = ShirohaColors.CardSoft,
            border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(ShirohaSpacing.Xl)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "全文编辑",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    ActionPillButton(
                        icon = Icons.Rounded.Search,
                        text = "查找",
                        primary = false,
                        onClick = { showFindReplaceDialog = true }
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    minLines = 16,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    placeholder = { Text(placeholder) }
                )
            }
        }
    }

    if (showFindReplaceDialog) {
        AlertDialog(
            onDismissRequest = { showFindReplaceDialog = false },
            title = { Text("查找 / 替换") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = findText,
                        onValueChange = { findText = it },
                        label = { Text("查找内容") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = replaceText,
                        onValueChange = { replaceText = it },
                        label = { Text("替换内容（留空则删除）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (useRegexFind) "正则模式已开启" else "普通文本匹配",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            useRegexFind = !useRegexFind
                            findReplaceError = null
                        }) {
                            Text(if (useRegexFind) "关闭正则" else "使用正则")
                        }
                    }
                    Text(
                        text = if (useRegexFind) {
                            "会按正则表达式替换全部匹配内容；替换内容不填时，将直接删除匹配文本。"
                        } else {
                            "会替换全部匹配内容；替换内容不填时，将直接删除匹配文本。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    findReplaceError?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = findText.isNotBlank(),
                    onClick = {
                        val updatedText = if (useRegexFind) {
                            runCatching { Regex(findText).replace(value, replaceText) }
                                .onFailure { error ->
                                    findReplaceError = "正则表达式无效：${error.message ?: "请检查语法"}"
                                }
                                .getOrNull()
                        } else {
                            value.replace(findText, replaceText)
                        }
                        if (updatedText != null) {
                            onValueChange(updatedText)
                            findReplaceError = null
                            showFindReplaceDialog = false
                        }
                    }
                ) {
                    Text(if (replaceText.isBlank()) "删除" else "全部替换")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFindReplaceDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
internal fun EditorSaveButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(ShirohaRadius.Pill)
    Surface(
        modifier = Modifier
            .height(38.dp)
            .shirohaNoRippleClickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.primary,
        border = BorderStroke(ShirohaDimens.Hairline, MaterialTheme.colorScheme.primary)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Save,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = ShirohaColors.TextOnBrand
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = "保存更改",
                color = ShirohaColors.TextOnBrand,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun ImportModeChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    ActionPillButton(
        icon = icon,
        text = text,
        primary = selected,
        modifier = modifier,
        fillWidthContent = true,
        onClick = onClick
    )
}


@Composable
private fun ReviewTypeChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .defaultMinSize(minHeight = 32.dp)
            .shirohaNoRippleClickable(onClick = onClick),
        shape = RoundedCornerShape(ShirohaRadius.Pill),
        color = if (selected) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardMuted,
        border = BorderStroke(
            1.dp,
            if (selected) ShirohaColors.LineSelected else ShirohaColors.LineSoft
        )
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.primary else ShirohaColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}


@Composable
private fun ReviewCompactButton(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 38.dp)
            .shirohaNoRippleClickable(onClick = onClick),
        shape = RoundedCornerShape(ShirohaRadius.Pill),
        color = if (primary) MaterialTheme.colorScheme.primary else ShirohaColors.CardWhite86,
        border = BorderStroke(ShirohaDimens.Hairline, if (primary) MaterialTheme.colorScheme.primary else ShirohaColors.LineStrong)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = if (primary) ShirohaColors.TextOnBrand else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = text,
                color = if (primary) ShirohaColors.TextOnBrand else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NativeImportSummary(
    result: ImportResult,
    aiSuggestions: List<AiReviewSuggestion>,
    aiReviewedQuestionIds: List<String>,
    aiAnalyzedQuestionIds: List<String>,
    aiAnalysisAppliedQuestionIds: List<String>
) {
    val hardCount = result.warnings.count { it.level == WarningLevel.ERROR }
    val softCount = result.warnings.count { it.level == WarningLevel.WARNING }
    val answeredCount = result.questions.count { it.answer.isNotEmpty() }
    val imageQuestionCount = result.questions.count { it.images.isNotEmpty() || it.options.any { o -> com.yiqiu.shirohaquiz.importer.model.OptionPictures.has(o.text) } }
    val missingAnalysisCount = result.questions.count(::shouldApplyAiAnalysis)
    val aiReviewedIdSet = aiReviewedQuestionIds.toSet()
    val aiAnalyzedIdSet = aiAnalyzedQuestionIds.toSet()
    val aiAnalysisAppliedIdSet = aiAnalysisAppliedQuestionIds.toSet()
    val aiReviewSuggestionCount = result.questions.count { question ->
        aiSuggestionsForQuestion(question, aiSuggestions).any(::isActionableAiSuggestion)
    }
    val aiApplicableCount = result.questions.count { question ->
        aiSuggestionsForQuestion(question, aiSuggestions).any(::canApplyAiSuggestion)
    }
    val aiNeedConfirmCount = result.questions.count { question ->
        aiSuggestionsForQuestion(question, aiSuggestions).any(::isNeedHumanReviewAiSuggestion)
    }
    val aiHardErrorCount = result.questions.count { question ->
        aiSuggestionsForQuestion(question, aiSuggestions).any(::isHardErrorAiSuggestion)
    }
    val aiReviewedCount = result.questions.count { it.id in aiReviewedIdSet }
    val aiAnalyzedCount = result.questions.count { it.id in aiAnalyzedIdSet }
    val aiAnalysisAppliedCount = result.questions.count { it.id in aiAnalysisAppliedIdSet }

    GlassCard {
        Text(
            text = "解析结果",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusChip("策略：${result.strategyName}", selected = true)
            StatusChip("识别题数：${result.questions.size}", selected = true)
            StatusChip("已识别答案：$answeredCount", selected = answeredCount == result.questions.size)
            if (imageQuestionCount > 0) StatusChip("图片题：$imageQuestionCount", selected = true)
            StatusChip("硬错误：$hardCount", selected = hardCount == 0)
            StatusChip("提示：$softCount", selected = softCount == 0)
            StatusChip("缺/短解析：$missingAnalysisCount", selected = missingAnalysisCount == 0)
            if (aiReviewedCount > 0) StatusChip("AI已核对：$aiReviewedCount", selected = true)
            if (aiReviewSuggestionCount > 0) StatusChip("AI建议：$aiReviewSuggestionCount", selected = true)
            if (aiApplicableCount > 0) StatusChip("可采纳：$aiApplicableCount", selected = true)
            if (aiNeedConfirmCount > 0) StatusChip("需确认：$aiNeedConfirmCount", selected = false)
            if (aiHardErrorCount > 0) StatusChip("AI硬错误：$aiHardErrorCount", selected = false)
            if (aiAnalyzedCount > 0) StatusChip("AI已尝试解析：$aiAnalyzedCount", selected = true)
            if (aiAnalysisAppliedCount > 0) StatusChip("AI已补解析：$aiAnalysisAppliedCount", selected = true)
        }
        if (result.warnings.isNotEmpty()) {
            val (globalWarnings, questionWarnings) = result.warnings.partition { warning ->
                result.questions.none { question -> warningBelongsToQuestion(warning, question) }
            }
            if (globalWarnings.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "全局提示",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                globalWarnings.forEach { warning ->
                    NoticeCard(
                        text = importWarningSummaryText(warning, result.questions),
                        warning = warning.level != WarningLevel.NORMAL
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (questionWarnings.isNotEmpty()) {
                Spacer(Modifier.height(if (globalWarnings.isEmpty()) 14.dp else 6.dp))
                Text(
                    text = "题目提示",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                questionWarnings.take(6).forEach { warning ->
                    NoticeCard(
                        text = importWarningSummaryText(warning, result.questions),
                        warning = warning.level != WarningLevel.NORMAL
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (questionWarnings.size > 6) {
                    Text(
                        text = "另有 ${questionWarnings.size - 6} 条题目提示，请在沉浸核对中查看对应题目。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (result.diagnostics.notes.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "候选策略诊断",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            result.diagnostics.notes.take(4).forEach { note ->
                Text(
                    text = "• $note",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
internal fun NativeImportPreview(
    questions: List<Question>,
    sources: BankImportSelection?,
    totalQuestionCount: Int,
    onlyShowAnomaly: Boolean,
    aiSuggestions: List<AiReviewSuggestion>,
    aiReviewedQuestionIds: List<String>,
    aiAnalyzedQuestionIds: List<String>,
    aiAnalysisAppliedQuestionIds: List<String>
) {
    GlassCard {
        Text(
            text = if (onlyShowAnomaly) "异常题预览" else if (sources != null) "已选题库预览" else "快速预览",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(12.dp))
        if (questions.isEmpty()) {
            NoticeCard(
                text = if (onlyShowAnomaly) "当前没有可预览的异常题。" else "当前没有可预览的题目。",
                warning = false
            )
            return@GlassCard
        }
        questions.take(8).forEachIndexed { index, question ->
            val answerText = importAnswerDisplayText(question)
            val hasFormula = BuildConfig.MATH_RENDERING_ENABLED &&
                remember(question.question) { LatexSegmenter.containsMath(question.question) }

            val sourceName = sources?.let { selection -> selection.owners[question.id]?.let { selection.sources[it].name } }
            val number = question.number.ifBlank { (index + 1).toString() }
            Text(
                text = listOfNotNull(sourceName, number + ". " + (if (question.isMatching) "B 型题" else importTypeLabel(question.type))).joinToString(" · "),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            SelectionContainer {
                QuestionRichContent(
                    text = question.question,
                    images = question.images,
                    excludeText = question.analysis,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxPreviewHeight = 220.dp,
                    showMeta = false
                )
            }
            if (hasFormula) {
                val clipboard = LocalClipboardManager.current
                TextButton(onClick = { clipboard.setText(AnnotatedString(question.question)) }) {
                    Text("复制题干")
                }
            }
            if (question.options.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                com.yiqiu.shirohaquiz.ui.components.OptionPreviewList(question.options)
            }
            Spacer(Modifier.height(6.dp))
            MathText(
                text = if (question.type == QuestionType.SHORT) {
                    "答案：\n$answerText"
                } else {
                    "答案：$answerText"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            val questionTags = importPreviewQuestionTags(
                question = question,
                aiSuggestions = aiSuggestionsForQuestion(question, aiSuggestions),
                aiReviewedQuestionIds = aiReviewedQuestionIds,
                aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds
            )
            if (questionTags.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = questionTags,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (question.analysis.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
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
            Spacer(Modifier.height(18.dp))
        }
        if (questions.size > 8) {
            NoticeCard("当前仅展示前 8 题用于快速预览，完整核对请进入沉浸核对。", warning = false)
        } else if (onlyShowAnomaly && questions.size < totalQuestionCount) {
            NoticeCard("当前仅预览异常题。点击上方“显示全部题”可恢复全部预览。", warning = false)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun NativeQuestionReviewScreen(
    questions: List<Question>,
    warnings: List<ImportWarning>,
    aiSuggestions: List<AiReviewSuggestion>,
    aiReviewedQuestionIds: List<String>,
    aiAnalyzedQuestionIds: List<String>,
    aiAnalysisAppliedQuestionIds: List<String>,
    filter: ReviewFilter,
    currentIndex: Int,
    focusFilterListTick: Int,
    unboundImages: List<QuestionImportAssetExtractor.ExtractedImportImage> = emptyList(),
    onBindUnboundImage: (Int, QuestionImportAssetExtractor.ExtractedImportImage, Boolean) -> Unit = { _, _, _ -> },
    onIgnoreUnboundImage: (String) -> Unit = {},
    onPasteIntoField: (Int, Boolean) -> EditorPasteResult = { _, _ -> EditorPasteResult("", emptyList(), "当前未启用剪贴板粘贴。", true) },
    onPickImagesIntoField: (Int, Boolean) -> Unit = { _, _ -> },
    onFilterChange: (ReviewFilter) -> Unit,
    onIndexChange: (Int) -> Unit,
    onQuestionChange: (Int, Question) -> Unit,
    onApplyAiSuggestion: (Int, AiReviewSuggestion) -> Unit,
    onDeleteQuestion: (Int) -> Unit,
    onEditQuestion: (Int, Boolean) -> Unit,
    onBack: () -> Unit
) {
    if (questions.isEmpty()) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ShirohaSpacing.Xl, vertical = ShirohaSpacing.Sm),
            verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
        ) {
            ShirohaHeader(
                kicker = "Review",
                title = "沉浸核对",
                subtitle = "当前没有可核对的题目。"
            )
        }
        return
    }

    val activeFilterCount = reviewFilterCount(
        questions = questions,
        warnings = warnings,
        aiSuggestions = aiSuggestions,
        aiReviewedQuestionIds = aiReviewedQuestionIds,
        aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
        aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
        filter = filter
    )
    val activeFilter = if (filter != ReviewFilter.ALL && activeFilterCount <= 0) ReviewFilter.ALL else filter
    val allIndices = questions.indices.toList()
    val filteredIndices = questions.indices.filter { index ->
        val candidate = questions[index]
        questionMatchesFilter(
            question = candidate,
            warnings = warningsForQuestion(candidate, warnings),
            filter = activeFilter,
            aiSuggestions = aiSuggestionsForQuestion(candidate, aiSuggestions),
            aiReviewedQuestionIds = aiReviewedQuestionIds,
            aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
            aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds
        )
    }
    val visibleIndices = if (activeFilter == ReviewFilter.ALL) allIndices else filteredIndices
    val safeIndex = when {
        questions.isEmpty() -> 0
        activeFilter == ReviewFilter.ALL -> currentIndex.coerceIn(0, questions.lastIndex)
        currentIndex in visibleIndices -> currentIndex
        visibleIndices.isNotEmpty() -> visibleIndices.first()
        else -> currentIndex.coerceIn(0, questions.lastIndex)
    }
    val question = questions[safeIndex]
    val questionWarnings = warningsForQuestion(question, warnings)
    val questionAiSuggestions = aiSuggestions.filter { it.questionId == question.id && isActionableAiSuggestion(it) }
    val visiblePosition = visibleIndices.indexOf(safeIndex).takeIf { it >= 0 } ?: 0
    val reviewScrollState = rememberScrollState()
    val filterListBringIntoViewRequester = remember { BringIntoViewRequester() }
    var filterListRootY by remember { mutableStateOf(0f) }
    val focusTopOffsetPx = with(LocalDensity.current) { 24.dp.toPx() }

    LaunchedEffect(focusFilterListTick, activeFilter, visibleIndices.size, safeIndex) {
        if (focusFilterListTick > 0 && activeFilter != ReviewFilter.ALL && visibleIndices.size > 1) {
            delay(120)
            val targetScroll = (reviewScrollState.value + filterListRootY - focusTopOffsetPx)
                .roundToInt()
                .coerceAtLeast(0)
            reviewScrollState.animateScrollTo(targetScroll)
            filterListBringIntoViewRequester.bringIntoView()
        }
    }

    Column(
        modifier = Modifier
            .verticalScroll(reviewScrollState)
            .padding(horizontal = ShirohaSpacing.Xl, vertical = ShirohaSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
    ) {
        ShirohaHeader(
            kicker = "Review",
            title = "沉浸核对",
            subtitle = "逐题核对导入结果，可先筛选异常或无答案。"
        )

        GlassCard {
            Text(
                text = "核对筛选",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReviewFilter.values().forEach { item ->
                    val count = reviewFilterCount(
                        questions = questions,
                        warnings = warnings,
                        aiSuggestions = aiSuggestions,
                        aiReviewedQuestionIds = aiReviewedQuestionIds,
                        aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                        aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
                        filter = item
                    )
                    if (item == ReviewFilter.ALL || count > 0) {
                        ReviewTypeChip(
                            text = "${reviewFilterLabel(item)} $count",
                            selected = activeFilter == item,
                            onClick = { onFilterChange(item) }
                        )
                    }
                }
            }
            if (activeFilter != ReviewFilter.ALL && visibleIndices.isEmpty()) {
                Spacer(Modifier.height(12.dp))
                NoticeCard("当前筛选下没有需要核对的题目，可以切换到“全部”继续浏览。", warning = false)
            }
        }

        if (activeFilter != ReviewFilter.ALL && visibleIndices.isEmpty()) {
            return@Column
        }

        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "第 ${safeIndex + 1} / ${questions.size} 题",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = buildString {
                            append((if (question.isMatching) "B 型题" else importTypeLabel(question.type)))
                            append(" · 答案：")
                            append(importAnswerDisplayText(question))
                            if (activeFilter != ReviewFilter.ALL) {
                                append(" · ${reviewFilterLabel(activeFilter)} ${visiblePosition + 1}/${visibleIndices.size}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ReviewCompactButton(
                    icon = Icons.Rounded.CheckCircle,
                    text = "保存返回",
                    primary = true,
                    onClick = onBack
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReviewCompactButton(
                    icon = Icons.Rounded.Edit,
                    text = "编辑本题",
                    modifier = Modifier.weight(1f),
                    onClick = { onEditQuestion(safeIndex, false) }
                )
                ReviewCompactButton(
                    icon = Icons.Rounded.ArrowBack,
                    text = if (activeFilter == ReviewFilter.ALL) "上一题" else "上一条",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val target = importPreviousIndexInList(visibleIndices, safeIndex) ?: (safeIndex - 1)
                        onIndexChange(target)
                    }
                )
                ReviewCompactButton(
                    icon = Icons.Rounded.ArrowForward,
                    text = if (activeFilter == ReviewFilter.ALL) "下一题" else "下一条",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val target = importNextIndexInList(visibleIndices, safeIndex) ?: (safeIndex + 1)
                        onIndexChange(target)
                    }
                )
            }
        }

        ReviewQuestionAssistBlocks(
            question = question,
            questionWarnings = questionWarnings,
            questionAiSuggestions = questionAiSuggestions,
            aiReviewedQuestionIds = aiReviewedQuestionIds,
            aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
            aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
            onApplyAiSuggestion = { suggestion -> onApplyAiSuggestion(safeIndex, suggestion) }
        )

        UnboundImportImagesCard(
            unboundImages = unboundImages,
            onBindToStem = { entry -> onBindUnboundImage(safeIndex, entry, false) },
            onBindToAnalysis = { entry -> onBindUnboundImage(safeIndex, entry, true) },
            onIgnore = onIgnoreUnboundImage
        )

        ReviewQuestionWysiwygPreviewCard(question = question)

        if (activeFilter != ReviewFilter.ALL && visibleIndices.size > 1) {
            ReviewFilteredJumpList(
                questions = questions,
                indices = visibleIndices,
                currentIndex = safeIndex,
                warnings = warnings,
                onIndexChange = onIndexChange,
                onEditQuestion = { index -> onEditQuestion(index, true) },
                modifier = Modifier
                    .bringIntoViewRequester(filterListBringIntoViewRequester)
                    .onGloballyPositioned { coordinates ->
                        filterListRootY = coordinates.positionInRoot().y
                    }
            )
        }

        ReviewQuestionEditorContent(
            question = question,
            onQuestionChange = { updatedQuestion -> onQuestionChange(safeIndex, updatedQuestion) },
            onDeleteQuestion = { onDeleteQuestion(safeIndex) },
            onPasteIntoField = { intoStem -> onPasteIntoField(safeIndex, intoStem) },
            onPickImagesIntoField = { intoStem -> onPickImagesIntoField(safeIndex, intoStem) }
        )
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewQuestionEditScreen(
    question: Question,
    questionIndex: Int,
    totalCount: Int,
    questionWarnings: List<ImportWarning>,
    questionAiSuggestions: List<AiReviewSuggestion>,
    aiReviewedQuestionIds: List<String>,
    aiAnalyzedQuestionIds: List<String>,
    aiAnalysisAppliedQuestionIds: List<String>,
    onQuestionChange: (Question) -> Unit,
    onApplyAiSuggestion: (AiReviewSuggestion) -> Unit,
    onDeleteQuestion: () -> Unit,
    onPasteIntoField: (Boolean) -> EditorPasteResult = { EditorPasteResult("", emptyList(), "当前未启用剪贴板粘贴。", true) },
    onPickImagesIntoField: (Boolean) -> Unit = {},
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ShirohaSpacing.Xl, vertical = ShirohaSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
    ) {
        ShirohaHeader(
            kicker = "Edit",
            title = "编辑题目",
            subtitle = "第 ${questionIndex + 1} / $totalCount 题 · ${(if (question.isMatching) "B 型题" else importTypeLabel(question.type))} · 答案：${importAnswerDisplayText(question)}"
        )

        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "题目编辑",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "修改内容会同步回沉浸核对列表。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ReviewCompactButton(
                    icon = Icons.Rounded.CheckCircle,
                    text = "保存更改",
                    primary = true,
                    onClick = onBack
                )
            }
        }

        ReviewQuestionAssistBlocks(
            question = question,
            questionWarnings = questionWarnings,
            questionAiSuggestions = questionAiSuggestions,
            aiReviewedQuestionIds = aiReviewedQuestionIds,
            aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
            aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
            onApplyAiSuggestion = onApplyAiSuggestion
        )

        ReviewQuestionWysiwygPreviewCard(question = question)

        ReviewQuestionEditorContent(
            question = question,
            onQuestionChange = onQuestionChange,
            onDeleteQuestion = onDeleteQuestion,
            onPasteIntoField = onPasteIntoField,
            onPickImagesIntoField = onPickImagesIntoField
        )
    }
}

@Composable
internal fun ReviewQuestionAssistBlocks(
    question: Question,
    questionWarnings: List<ImportWarning>,
    questionAiSuggestions: List<AiReviewSuggestion>,
    aiReviewedQuestionIds: List<String>,
    aiAnalyzedQuestionIds: List<String>,
    aiAnalysisAppliedQuestionIds: List<String>,
    onApplyAiSuggestion: (AiReviewSuggestion) -> Unit
) {
    if (questionWarnings.isNotEmpty()) {
        GlassCard {
            Text(
                text = "本题提示",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            questionWarnings.forEach { warning ->
                NoticeCard(displayImportWarningMessage(warning.message), warning = warning.level != WarningLevel.NORMAL)
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (question.id in aiReviewedQuestionIds.toSet() && questionAiSuggestions.isEmpty()) {
        GlassCard {
            Text(
                text = "AI 核对状态",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            NoticeCard("AI 已核对本题：未发现需要显示的重点问题。", warning = false)
        }
    }

    if (shouldApplyAiAnalysis(question) || question.id in aiAnalyzedQuestionIds.toSet() || question.id in aiAnalysisAppliedQuestionIds.toSet()) {
        GlassCard {
            Text(
                text = "AI 补解析状态",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            NoticeCard(
                text = analysisStatusText(
                    question = question,
                    aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                    aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds
                ),
                warning = shouldApplyAiAnalysis(question) && question.id !in aiAnalysisAppliedQuestionIds.toSet()
            )
        }
    }

    if (questionAiSuggestions.isNotEmpty()) {
        GlassCard {
            Text(
                text = "AI 核对建议",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            questionAiSuggestions.forEach { suggestion ->
                AiReviewSuggestionCard(
                    suggestion = suggestion,
                    onApply = { onApplyAiSuggestion(suggestion) }
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewQuestionEditorContent(
    question: Question,
    onQuestionChange: (Question) -> Unit,
    onDeleteQuestion: (() -> Unit)? = null,
    onPasteIntoField: (Boolean) -> EditorPasteResult = { EditorPasteResult("", emptyList(), "当前未启用剪贴板粘贴。", true) },
    onPickImagesIntoField: (Boolean) -> Unit = {}
) {
    var showRemoveImagesConfirm by remember(question.id) { mutableStateOf(false) }
    var showDeleteLastOptionConfirm by remember(question.id) { mutableStateOf(false) }
    var showDeleteQuestionConfirm by remember(question.id) { mutableStateOf(false) }

    if (showRemoveImagesConfirm) {
        ShirohaDangerConfirmDialog(
            title = "确认移除本题全部图片？",
            message = "这会从当前核对题目中移除已绑定图片并清理正文与解析中的图片锚点。保存题库时会使用移除后的题目。",
            confirmText = "确认移除",
            onDismiss = { showRemoveImagesConfirm = false },
            onConfirm = {
                onQuestionChange(ImportImageReviewSupport.removeAllImagesAndMarkers(question))
                showRemoveImagesConfirm = false
            }
        )
    }

    if (showDeleteLastOptionConfirm) {
        ShirohaDangerConfirmDialog(
            title = "确认删除最后一个选项？",
            message = "这会删除当前题目的最后一个选项。保存题库时会使用删除后的题目。",
            confirmText = "确认删除",
            onDismiss = { showDeleteLastOptionConfirm = false },
            onConfirm = {
                if (question.options.isNotEmpty()) {
                    onQuestionChange(question.copy(options = question.options.dropLast(1)))
                }
                showDeleteLastOptionConfirm = false
            }
        )
    }

    if (showDeleteQuestionConfirm) {
        ShirohaDangerConfirmDialog(
            title = "确认删除本题？",
            message = "这会从当前核对列表中删除本题。保存题库时会使用删除后的题目列表。",
            confirmText = "确认删除",
            onDismiss = { showDeleteQuestionConfirm = false },
            onConfirm = {
                onDeleteQuestion?.invoke()
                showDeleteQuestionConfirm = false
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)) {
        GlassCard {
            Text(
                text = "题目内容",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = question.number,
                    onValueChange = { value ->
                        onQuestionChange(question.copy(number = value))
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text("题号") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = question.category,
                    onValueChange = { value ->
                        onQuestionChange(question.copy(category = value))
                    },
                    modifier = Modifier.weight(1.4f),
                    label = { Text("分区/来源") },
                    singleLine = true
                )
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!question.isMatching) QuestionType.values().filter { it != QuestionType.CLOZE || question.type == QuestionType.CLOZE }.forEach { type ->
                    ReviewTypeChip(
                        text = importTypeLabel(type),
                        selected = question.type == type,
                        onClick = {
                            onQuestionChange(importNormalizeAfterTypeChange(question, type))
                        }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = question.question,
                onValueChange = { value ->
                    onQuestionChange(question.copy(question = value))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                minLines = 6,
                label = { Text("题干") },
                textStyle = MaterialTheme.typography.bodyLarge
            )
        }

        ReviewQuestionImagesWorkbenchCard(
            question = question,
            onQuestionChange = onQuestionChange,
            onPasteIntoField = onPasteIntoField,
            onPickImagesIntoField = onPickImagesIntoField,
            onRequestRemoveAllImages = { showRemoveImagesConfirm = true }
        )

        if (question.isMatching) GlassCard { MatchingEditor(question, onQuestionChange) } else if (question.type != QuestionType.CLOZE) GlassCard {
            Text(
                text = "选项",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(12.dp))
            if (question.options.isEmpty()) {
                NoticeCard("当前题目没有选项。判断题可以点击“补齐判断选项”，选择题可以点击“添加选项”。", warning = false)
                Spacer(Modifier.height(12.dp))
            }
            question.options.forEachIndexed { optionIndex, option ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = option.key,
                        onValueChange = { value ->
                            val updated = question.options.mapIndexed { currentIndex, item ->
                                if (currentIndex == optionIndex) item.copy(key = value.uppercase().take(2)) else item
                            }
                            onQuestionChange(question.copy(options = updated))
                        },
                        modifier = Modifier.width(74.dp),
                        label = { Text("项") },
                        singleLine = true
                    )
                    com.yiqiu.shirohaquiz.ui.components.OptionEditor(
                        value = option.text,
                        onValueChange = { value ->
                            val updated = question.options.mapIndexed { currentIndex, item ->
                                if (currentIndex == optionIndex) item.copy(text = value) else item
                            }
                            onQuestionChange(question.copy(options = updated))
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text("选项内容") }
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ActionPillButton(
                    icon = Icons.Rounded.Add,
                    text = "添加选项",
                    primary = false,
                    onClick = {
                        val key = importNextOptionKey(question.options)
                        onQuestionChange(question.copy(options = question.options + Option(key, "")))
                    }
                )
                ActionPillButton(
                    icon = Icons.Rounded.RemoveCircle,
                    text = "删除最后选项",
                    primary = false,
                    onClick = {
                        if (question.options.isNotEmpty()) {
                            showDeleteLastOptionConfirm = true
                        }
                    }
                )
                ActionPillButton(
                    icon = Icons.Rounded.CheckCircle,
                    text = "补齐判断选项",
                    primary = false,
                    onClick = {
                        onQuestionChange(
                            question.copy(
                                type = QuestionType.JUDGE,
                                options = importDefaultJudgeOptions(),
                                answer = if (question.answer.isEmpty()) listOf("A") else question.answer,
                                blankAnswers = emptyList(),
                                clozeItems = emptyList()
                            )
                        )
                    }
                )
            }
        }

        GlassCard {
            Text(
                text = "答案与解析",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "单选 A，多选 ABC，判断 正确/错误；多空填空可逐空配置主答案与备选答案。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            val detectedBlankCount = MultiBlankSupport.countExplicitBlanks(question.question)
            if (question.type == QuestionType.CLOZE) {
                ClozeAnswerEditor(question = question, onChange = onQuestionChange)
            } else if (question.type == QuestionType.BLANK && question.blankAnswers.isNotEmpty()) {
                MultiBlankAnswerEditor(
                    blankAnswers = question.blankAnswers,
                    detectedBlankCount = detectedBlankCount,
                    onChange = { groups -> onQuestionChange(MultiBlankSupport.withBlankAnswers(question, groups)) },
                    onDisable = {
                        onQuestionChange(
                            question.copy(
                                answer = MultiBlankSupport.compatibilityAnswer(question.blankAnswers),
                                blankAnswers = emptyList()
                            )
                        )
                    }
                )
            } else {
                OutlinedTextField(
                    value = importAnswerInputText(question),
                    onValueChange = { value ->
                        onQuestionChange(
                            question.copy(
                                answer = importParseReviewAnswer(value, question.type),
                                blankAnswers = emptyList()
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("答案") },
                    singleLine = question.type != QuestionType.SHORT,
                    minLines = if (question.type == QuestionType.SHORT) 6 else 1,
                    maxLines = if (question.type == QuestionType.SHORT) 16 else 1
                )
                if (question.type == QuestionType.BLANK && detectedBlankCount > 1) {
                    Spacer(Modifier.height(10.dp))
                    ActionPillButton(
                        icon = Icons.Rounded.Add,
                        text = "启用多空答案",
                        primary = false,
                        onClick = {
                            onQuestionChange(
                                MultiBlankSupport.withBlankAnswers(
                                    question,
                                    MultiBlankSupport.initialGroups(question.question, question.answer)
                                )
                            )
                        }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = question.analysis,
                onValueChange = { value ->
                    onQuestionChange(question.copy(analysis = value))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                minLines = 5,
                label = { Text("解析") },
                textStyle = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(10.dp))
            AiAnalysisFillPanel(
                question = question,
                currentAnalysis = question.analysis,
                onApplyAnalysis = { value ->
                    onQuestionChange(question.copy(analysis = value))
                }
            )
        }

        GlassCard {
            Text(
                text = "危险操作",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "误识别的说明、页眉页脚或碎片，可删除本题。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            ActionPillButton(
                icon = Icons.Rounded.Delete,
                text = "删除本题",
                primary = false,
                onClick = { showDeleteQuestionConfirm = true }
            )
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiReviewSuggestionCard(
    suggestion: AiReviewSuggestion,
    onApply: () -> Unit
) {
    val riskText = when (suggestion.riskLevel.lowercase()) {
        "auto_safe" -> "低风险"
        "hard_error" -> "硬错误"
        else -> "需确认"
    }
    val issueText = suggestion.issueTypes.takeIf { it.isNotEmpty() }?.joinToString("、").orEmpty()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ShirohaColors.CardWhite62,
        border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = buildString {
                    append("AI 建议")
                    append(" · ").append(riskText)
                    if (suggestion.confidence > 0.0) append(" · 置信度 ").append((suggestion.confidence * 100).toInt()).append("%")
                    if (issueText.isNotBlank()) append(" · ").append(issueText)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            if (suggestion.reason.isNotBlank()) {
                Text(
                    text = suggestion.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (suggestion.suggestion.isNotBlank()) {
                Text(
                    text = "建议：${suggestion.suggestion}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val applySummary = aiSuggestionApplySummary(suggestion)
            if (applySummary.isNotBlank()) {
                Text(
                    text = "可采纳内容：$applySummary",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ActionPillButton(
                    icon = Icons.Rounded.CheckCircle,
                    text = if (canApplyAiSuggestion(suggestion)) "采纳 AI 建议" else "仅提示，需手动处理",
                    primary = canApplyAiSuggestion(suggestion),
                    enabled = canApplyAiSuggestion(suggestion),
                    onClick = onApply
                )
            }
        }
    }
}



@Composable
internal fun ReviewFilteredJumpList(
    questions: List<Question>,
    indices: List<Int>,
    currentIndex: Int,
    warnings: List<ImportWarning>,
    onIndexChange: (Int) -> Unit,
    onEditQuestion: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier) {
        Text(
            text = "当前筛选列表",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(10.dp))
        val pageSize = 5
        val currentPosition = indices.indexOf(currentIndex).takeIf { it >= 0 } ?: 0
        val pageStart = (currentPosition / pageSize) * pageSize
        val pageEnd = (pageStart + pageSize).coerceAtMost(indices.size)
        val pageIndices = indices.subList(pageStart, pageEnd)

        pageIndices.forEach { index ->
            val question = questions[index]
            val warningCount = warningsForQuestion(question, warnings).count { it.level != WarningLevel.NORMAL }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(ShirohaRadius.Md),
                color = if (index == currentIndex) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardWhite78,
                border = BorderStroke(
                    1.dp,
                    if (index == currentIndex) ShirohaColors.LineSelected else ShirohaColors.LineStrong
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .shirohaNoRippleClickable { onIndexChange(index) }
                    ) {
                        Text(
                            text = "第 ${index + 1} 题 · ${(if (question.isMatching) "B 型题" else importTypeLabel(question.type))} · 答案：${importAnswerDisplayText(question)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = question.question.ifBlank { "题干为空" }.take(70),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (warningCount > 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "提示 $warningCount 条",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    ReviewCompactButton(
                        icon = Icons.Rounded.Edit,
                        text = "编辑",
                        onClick = { onEditQuestion(index) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (indices.size > pageSize) {
            NoticeCard(
                "当前筛选共有 ${indices.size} 题，正在显示第 ${pageStart + 1}-${pageEnd} 条；可用“上一条 / 下一条”继续核对。",
                warning = false
            )
        }
    }
}

