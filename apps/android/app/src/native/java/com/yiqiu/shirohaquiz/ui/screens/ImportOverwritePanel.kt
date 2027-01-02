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

internal enum class ImportSaveMode {
    NEW_BANK,
    APPEND_TO_BANK,
    OVERWRITE_BANK
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OverwriteBankImportPanel(
    questions: List<Question>,
    chapters: List<BankChapter>,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var targetBankId by rememberSaveable { mutableStateOf<String?>(null) }
    var keepUnmatched by rememberSaveable { mutableStateOf(true) }
    var preview by remember { mutableStateOf<BankOverwritePreview?>(null) }
    var previewComputing by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var showUndoConfirm by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var resultText by remember { mutableStateOf<String?>(null) }
    var resultIsWarn by remember { mutableStateOf(false) }

    val target = QuizRepository.banks.firstOrNull { it.id == targetBankId }
        ?: QuizRepository.activeBank()
        ?: QuizRepository.banks.firstOrNull()
    val resolvedTargetId = target?.id

    LaunchedEffect(resolvedTargetId, target?.questions, questions) {
        val currentTarget = QuizRepository.banks.firstOrNull { it.id == resolvedTargetId }
        if (currentTarget == null || questions.isEmpty()) {
            preview = null
            return@LaunchedEffect
        }
        previewComputing = true
        val oldQuestions = currentTarget.questions.toList()
        preview = withContext(Dispatchers.Default) {
            BankOverwriteMatcher.preview(oldQuestions, questions)
        }
        previewComputing = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        NoticeCard(
            "用本次导入的题目替换目标题库内容。系统按题干与题号自动对齐原题，保留错题集（含掌握状态）、收藏、笔记与已练进度，并在覆盖前自动留存可撤销快照。",
            warning = false
        )
        if (QuizRepository.banks.isEmpty()) {
            NoticeCard("当前还没有题库可更新，请先选择「新建题库」保存。", warning = true)
        } else {
            Text(
                text = "选择要覆盖更新的目标题库",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuizRepository.banks.forEach { bank ->
                    val selected = bank.id == resolvedTargetId
                    ActionPillButton(
                        icon = Icons.Rounded.Done,
                        text = bankDisplayPath(bank.groupName, bank.name),
                        primary = selected,
                        onClick = {
                            targetBankId = bank.id
                            resultText = null
                        }
                    )
                }
            }

            if (target != null) {
                val currentTarget = target
                val bankWrongCount = QuizRepository.wrongBook.count { it.bankId == currentTarget.id }
                val bankFavoriteCount = QuizRepository.favoriteQuestions.count { it.bankId == currentTarget.id }
                val p = preview
                NoticeCard(
                    buildString {
                        append("原题库 ${currentTarget.questions.size} 题 → 新题库 ${questions.size} 题\n")
                        if (previewComputing || p == null) {
                            append("正在计算新旧题匹配关系…")
                        } else {
                            append("匹配原题 ${p.matchedCount} 题 · 新增题 ${p.addedCount} 题 · 未匹配旧题 ${p.unmatchedOldCount} 题\n")
                        }
                        append("当前本库错题 $bankWrongCount 道、收藏 $bankFavoriteCount 道")
                    },
                    warning = false
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("保留未匹配的旧错题与收藏", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "开启：新文件中未匹配到的旧错题/收藏仍保留（推荐）；关闭：随未匹配旧题一并清理。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = keepUnmatched,
                        onCheckedChange = { keepUnmatched = it }
                    )
                }
                if (!keepUnmatched && p != null && p.unmatchedOldCount > 0) {
                    NoticeCard(
                        "已关闭保护：未匹配的 ${p.unmatchedOldCount} 道旧题若有对应错题/收藏将被移除。",
                        warning = true
                    )
                }

                resultText?.let { NoticeCard(it, warning = resultIsWarn) }

                ActionPillButton(
                    icon = Icons.Rounded.Refresh,
                    text = if (isWorking) "正在更新题库…" else "更新选中题库（保留错题）",
                    primary = true,
                    enabled = questions.isNotEmpty() && !isWorking && !previewComputing,
                    onClick = {
                        resultText = null
                        showConfirm = true
                    }
                )
                if (resultText != null && resultIsWarn == false) {
                    ActionPillButton(
                        icon = Icons.Rounded.PlayArrow,
                        text = "完成并返回",
                        primary = false,
                        onClick = onFinished
                    )
                }
            }
        }

        if (QuizRepository.hasBankOverwriteSnapshot) {
            NoticeCard(
                "可撤销快照：${QuizRepository.lastBankOverwriteSnapshotLabel.orEmpty()}",
                warning = false
            )
            ActionPillButton(
                icon = Icons.Rounded.Refresh,
                text = "撤销上次题库覆盖",
                primary = false,
                enabled = !isWorking,
                onClick = { showUndoConfirm = true }
            )
        }
    }

    if (showConfirm && target != null) {
        val t = target
        val p = preview
        AlertDialog(
            onDismissRequest = { if (!isWorking) showConfirm = false },
            title = { Text("确认覆盖更新题库？") },
            text = {
                Text(
                    buildString {
                        append("目标：${bankDisplayPath(t.groupName, t.name)}\n")
                        append("题量：${t.questions.size} → ${questions.size} 题\n")
                        if (p != null) {
                            append("匹配原题：${p.matchedCount} 题（继承原错题/收藏/笔记关联）\n")
                            append("全新题目：${p.addedCount} 题\n")
                            append("未匹配旧题：${p.unmatchedOldCount} 题\n")
                        }
                        append(
                            if (keepUnmatched) "错题策略：匹配的更新题目内容，未匹配的旧错题继续保留。\n"
                            else "错题策略：匹配的更新题目内容，未匹配的旧错题将被清理。\n"
                        )
                        append("原题库与错题会先自动留存快照，覆盖后可一键撤销。")
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isWorking,
                    onClick = {
                        showConfirm = false
                        isWorking = true
                        scope.launch {
                            val summary = runCatching {
                                withContext(Dispatchers.Default) {
                                    QuizRepository.overwriteBankWithImportedQuestions(
                                        context = context,
                                        bankId = t.id,
                                        newQuestions = questions,
                                        chapters = chapters,
                                        keepUnmatchedEntries = keepUnmatched
                                    )
                                }
                            }.getOrNull()
                            isWorking = false
                            if (summary != null) {
                                resultIsWarn = false
                                resultText = buildString {
                                    append("更新成功：目标题库现为 ${summary.totalNew} 题。\n")
                                    append("匹配并刷新 ${summary.alignedCount} 题，新增 ${summary.addedCount} 题，未匹配旧题 ${summary.unmatchedOldCount} 题。\n")
                                    append("错题集现存 ${summary.keptWrongCount} 题")
                                    if (summary.removedUnmatchedWrongCount > 0) append("（已清理未匹配 ${summary.removedUnmatchedWrongCount} 题）")
                                    append("，收藏现存 ${summary.keptFavoriteCount} 题。")
                                }
                            } else {
                                resultIsWarn = true
                                resultText = "更新失败：题库不存在或导入题目为空，原题库数据未改动。"
                            }
                        }
                    }
                ) { Text("确认更新") }
            },
            dismissButton = {
                TextButton(enabled = !isWorking, onClick = { showConfirm = false }) { Text("取消") }
            }
        )
    }

    if (showUndoConfirm) {
        AlertDialog(
            onDismissRequest = { showUndoConfirm = false },
            title = { Text("撤销上次题库覆盖？") },
            text = {
                Text("将恢复到覆盖前的题库题目、错题与收藏状态（${QuizRepository.lastBankOverwriteSnapshotLabel.orEmpty()}），本次覆盖引入的改动会被还原。")
            },
            confirmButton = {
                TextButton(onClick = {
                    showUndoConfirm = false
                    val ok = QuizRepository.undoLastBankOverwrite(context)
                    resultIsWarn = !ok
                    resultText = if (ok) {
                        preview = null
                        "已撤销上次覆盖：题库、错题与收藏已恢复至覆盖前状态。"
                    } else {
                        "撤销失败：未找到有效的覆盖快照文件。"
                    }
                }) { Text("确认撤销") }
            },
            dismissButton = {
                TextButton(onClick = { showUndoConfirm = false }) { Text("取消") }
            }
        )
    }
}

internal fun defaultImportBankName(fileName: String): String {
    return fileName
        .takeIf { it.isNotBlank() && it != "未选择文件" }
        ?.substringBeforeLast('.')
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?: "导入题库"
}

