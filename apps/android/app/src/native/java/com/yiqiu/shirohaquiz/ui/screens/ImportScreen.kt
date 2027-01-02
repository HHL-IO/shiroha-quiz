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
import com.yiqiu.shirohaquiz.ai.AiImageMarkerGuard
import com.yiqiu.shirohaquiz.ai.AiRefactorResult
import com.yiqiu.shirohaquiz.ai.AiAnalysisSuggestion
import com.yiqiu.shirohaquiz.ai.AiReviewSuggestion
import com.yiqiu.shirohaquiz.ai.ShirohaAiClient
import com.yiqiu.shirohaquiz.ai.RefactorSegments
import com.yiqiu.shirohaquiz.ai.VisionImportImage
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ImportScreen(
    sourceDraft: ImportSourceDraft,
    onImportSaved: () -> Unit,
    onOpenPreference: () -> Unit,
    onOpenDocumentRecognition: () -> Unit,
    ocrImportDraft: DocumentImportDraft? = null,
    onOcrImportDraftConsumed: (String) -> Unit = {},
    onDemoPractice: () -> Unit = onImportSaved
) {
    val context = LocalContext.current
    val importScope = rememberCoroutineScope()
    var rawText by sourceDraft.rawText
    var answerText by sourceDraft.answerText
    var importedImages by sourceDraft.importedImages
    var answerImportedImages by sourceDraft.answerImportedImages
    var importedImageAssignments by sourceDraft.importedImageAssignments
    var ocrImportActive by sourceDraft.ocrImportActive
    var selectedFileName by sourceDraft.selectedFileName
    var selectedAnswerFileName by sourceDraft.selectedAnswerFileName
    var pasteDraftImages by remember { mutableStateOf<List<QuestionImportAssetExtractor.ExtractedImportImage>>(emptyList()) }
    var pastePendingImages by remember { mutableStateOf<List<QuestionImageProtocol.PendingImage>>(emptyList()) }
    var pasteSessionDir by remember { mutableStateOf<File?>(null) }
    var activePendingFillId by remember { mutableStateOf<String?>(null) }
    var ignoredUnboundImagePaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var reviewPickIntoAnalysis by remember { mutableStateOf(false) }
    var reviewPickQuestionIndex by remember { mutableStateOf<Int?>(null) }
    var remoteFetchEnabled by rememberSaveable { mutableStateOf(false) }
    var pasteStorageStats by remember { mutableStateOf(QuestionImageAssetManager.measureStorage(context)) }
    var importResult by remember { mutableStateOf<ImportResult?>(null) }
    var editableQuestions by remember { mutableStateOf<List<Question>>(emptyList()) }
    var bankSelection by remember { mutableStateOf<BankImportSelection?>(null) }
    var importedChapters by remember { mutableStateOf(emptyList<BankChapter>()) }
    var keepImportChapters by remember { mutableStateOf(true) }
    var reviewMode by rememberSaveable { mutableStateOf(false) }
    var reviewIndex by rememberSaveable { mutableStateOf(0) }
    var reviewEditingIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var reviewEditFromFilterList by rememberSaveable { mutableStateOf(false) }
    var reviewFilterListFocusTick by rememberSaveable { mutableStateOf(0) }
    var reviewFilterName by rememberSaveable { mutableStateOf(ReviewFilter.ALL.name) }
    var statusText by rememberSaveable {
        mutableStateOf("")
    }
    var isStatusWarn by rememberSaveable { mutableStateOf(false) }
    var useDualImport by sourceDraft.useDualImport
    var isImportBusy by remember { mutableStateOf(false) }
    var busyText by remember { mutableStateOf("") }
    var rawTextEditorExpanded by rememberSaveable { mutableStateOf(true) }
    var answerTextEditorExpanded by rememberSaveable { mutableStateOf(true) }
    var previewOnlyAnomaly by rememberSaveable { mutableStateOf(false) }
    var showAiConfigPrompt by rememberSaveable { mutableStateOf(false) }
    var rawFullEditorMode by rememberSaveable { mutableStateOf(false) }
    var answerFullEditorMode by rememberSaveable { mutableStateOf(false) }
    var aiReviewedQuestionIds by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var aiAnalyzedQuestionIds by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var aiAnalysisAppliedQuestionIds by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var aiReviewSuggestions by remember { mutableStateOf<List<AiReviewSuggestion>>(emptyList()) }
    var aiTaskSheetModeName by rememberSaveable { mutableStateOf<String?>(null) }
    var aiTaskScopeName by rememberSaveable { mutableStateOf(AiImportScope.CURRENT_FILTER.name) }
    var aiTaskTotalChoice by rememberSaveable { mutableIntStateOf(20) }
    var aiTaskCustomTotal by rememberSaveable { mutableIntStateOf(20) }
    var aiTaskRangeStart by rememberSaveable { mutableIntStateOf(1) }
    var aiTaskRangeEnd by rememberSaveable { mutableIntStateOf(1) }
    var aiTaskSkipProcessed by rememberSaveable { mutableStateOf(true) }
    var showAiCustomTotalDialog by rememberSaveable { mutableStateOf(false) }
    var showAiCustomRangeDialog by rememberSaveable { mutableStateOf(false) }
    var aiCustomTotalInput by rememberSaveable { mutableStateOf("") }
    var aiRangeStartInput by rememberSaveable { mutableStateOf("") }
    var aiRangeEndInput by rememberSaveable { mutableStateOf("") }
    var aiDialogError by rememberSaveable { mutableStateOf<String?>(null) }
    var aiBatchState by remember { mutableStateOf<AiImportBatchState?>(null) }
    var refactorJob by remember { mutableStateOf<Job?>(null) }
    var visionJob by remember { mutableStateOf<Job?>(null) }
    var consent by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    var consentMessage by remember { mutableStateOf("") }
    consent?.let { decision ->
        AlertDialog(
            onDismissRequest = { decision.complete(false) },
            title = { Text("开始分段整理？") },
            text = { Text(consentMessage, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton({ decision.complete(true) }) { Text("开始分段整理") } },
            dismissButton = { TextButton({ decision.complete(false) }) { Text("取消") } }
        )
    }
    var aiBatchJob by remember { mutableStateOf<Job?>(null) }
    var aiStopRequested by remember { mutableStateOf(false) }
    var saveMode by rememberSaveable { mutableStateOf(ImportSaveMode.NEW_BANK.name) }
    var newBankGroupName by rememberSaveable { mutableStateOf(DEFAULT_BANK_GROUP_NAME) }
    var showNewBankGroupPicker by rememberSaveable { mutableStateOf(false) }
    var newBankName by rememberSaveable { mutableStateOf("导入题库") }
    var appendTargetBankId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedFileName) {
        val defaultBankName = defaultImportBankName(selectedFileName)
        if (newBankName.isBlank() || newBankName == "导入题库" || newBankName == "未选择文件") {
            newBankName = defaultBankName
        }
    }

    LaunchedEffect(aiBatchState?.status) {
        while (
            aiBatchState?.status == AiImportBatchStatus.RUNNING ||
            aiBatchState?.status == AiImportBatchStatus.STOPPING
        ) {
            delay(1_000)
            aiBatchState = aiBatchState?.copy(
                elapsedSeconds = (aiBatchState?.elapsedSeconds ?: 0) + 1
            )
        }
    }

    fun clearParsedResult(clearImages: Boolean = false) {
        if (aiBatchJob != null) {
            aiBatchJob?.cancel()
            aiBatchJob = null
            isImportBusy = false
            busyText = ""
        }
        bankSelection = null
        importedChapters = emptyList()
        keepImportChapters = true
        importResult = null
        editableQuestions = emptyList()
        reviewMode = false
        reviewIndex = 0
        reviewEditingIndex = null
        reviewFilterName = ReviewFilter.ALL.name
        previewOnlyAnomaly = false
        aiReviewedQuestionIds = emptyList()
        aiAnalyzedQuestionIds = emptyList()
        aiAnalysisAppliedQuestionIds = emptyList()
        aiReviewSuggestions = emptyList()
        aiTaskSheetModeName = null
        aiBatchState = null
        aiStopRequested = false
        if (clearImages) {
            importedImages = emptyList()
            answerImportedImages = emptyList()
            importedImageAssignments = emptyMap()
            ocrImportActive = false
            pasteDraftImages = emptyList()
            pastePendingImages = emptyList()
            pasteSessionDir = null
            ignoredUnboundImagePaths = emptySet()
        }
    }

    LaunchedEffect(ocrImportDraft?.id) {
        val draft = ocrImportDraft ?: return@LaunchedEffect
        clearParsedResult()
        sourceDraft.accept(draft)
        val isAnswer = draft.target == DocumentImportTarget.ANSWERS
        if (isAnswer) {
            answerTextEditorExpanded = draft.text.length <= LARGE_TEXT_PREVIEW_THRESHOLD
        } else {
            rawTextEditorExpanded = draft.text.length <= LARGE_TEXT_PREVIEW_THRESHOLD
        }
        statusText = if (isAnswer) {
            if (rawText.isBlank()) "已接收在线 OCR 答案，请再选择题目文件或识别题目 PDF。"
            else "已接收在线 OCR 答案，题目原文已保留，请核对后开始双文件解析。"
        } else if (draft.hasImageReferences) {
            "已接收在线 OCR 文本和 ${draft.images.size} 张图片，请核对后解析，并在沉浸核对中检查图片归属。"
        } else {
            "已接收在线 OCR 文本，请核对后开始解析。"
        }
        isStatusWarn = draft.hasImageReferences
        onOcrImportDraftConsumed(draft.id)
    }

    fun ensurePasteSessionDir(): File {
        val existing = pasteSessionDir
        if (existing != null && existing.isDirectory) return existing
        return QuestionImageAssetManager.newSessionDir(context).also { pasteSessionDir = it }
    }

    fun appendToRawText(addition: String) {
        if (addition.isBlank()) return
        rawText = if (rawText.isBlank()) addition else rawText.trimEnd() + "\n" + addition.trimStart()
    }

    fun ingestImageBytes(bytes: ByteArray, sourceName: String, preferredId: String? = null): String? {
        val id = preferredId ?: QuestionImageAssetManager.nextId(importedImages, rawText)
        val ingested = QuestionImageAssetManager.ingest(
            context, bytes, sourceName, id, importedImages, ensurePasteSessionDir()
        ) ?: return null
        importedImages = importedImages + ingested.entry
        pasteDraftImages = pasteDraftImages + ingested.entry
        pasteStorageStats = QuestionImageAssetManager.measureStorage(context)
        return QuestionImageProtocol.formatMarker(id)
    }

    fun fillPendingImage(pendingId: String, bytes: ByteArray, sourceName: String) {
        if (ingestImageBytes(bytes, sourceName, pendingId) == null) return
        pastePendingImages = pastePendingImages.filterNot { it.id.equals(pendingId, ignoreCase = true) }
        statusText = "已补全 $pendingId 的待补图，解析时自动按原位标记绑定。"
        isStatusWarn = pastePendingImages.isNotEmpty()
    }

    fun systemClipboard(): ClipData? = runCatching {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as? SystemClipboardManager)?.primaryClip
    }.getOrNull()

    fun readClipboardImage(): Pair<ByteArray, String>? {
        val clip = systemClipboard() ?: return null
        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            val uri = item.uri
            if (uri != null) {
                val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
                if (mime.startsWith("image/")) {
                    val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) return bytes to "paste_image_${i + 1}.png"
                }
            }
            val text = item.text?.toString()?.trim().orEmpty()
            if (text.startsWith("data:image/", ignoreCase = true)) {
                val bytes = QuestionImageAssetManager.decodeDataUri(text)
                if (bytes != null) return bytes to "paste_data_uri_${i + 1}.png"
            }
        }
        return null
    }

    fun fetchPendingRemoteImages(targets: List<QuestionImageProtocol.PendingImage>) {
        if (isImportBusy || targets.isEmpty()) return
        val sessionDir = ensurePasteSessionDir()
        val existingSnapshot = importedImages
        isImportBusy = true
        busyText = "正在抓取外链图片（0/${targets.size}）……"
        importScope.launch {
            val newlyIngested = mutableListOf<QuestionImportAssetExtractor.ExtractedImportImage>()
            val fetchedIds = mutableSetOf<String>()
            val workingExisting = existingSnapshot.toMutableList()
            withContext(Dispatchers.IO) {
                targets.forEachIndexed { idx, pending ->
                    val bytes = QuestionImageAssetManager.fetchRemoteImage(pending.src)
                    if (bytes != null) {
                        val ingested = QuestionImageAssetManager.ingest(
                            context, bytes, "${pending.alt}.png", pending.id, workingExisting, sessionDir
                        )
                        if (ingested != null) {
                            workingExisting.add(ingested.entry)
                            newlyIngested.add(ingested.entry)
                            fetchedIds.add(pending.id.lowercase(Locale.ROOT))
                        }
                    }
                    withContext(Dispatchers.Main) {
                        busyText = "正在抓取外链图片（${idx + 1}/${targets.size}）……"
                    }
                }
            }
            if (newlyIngested.isNotEmpty()) {
                val existingIds = importedImages.mapNotNull { QuestionImageMarker.markerId(it.marker)?.lowercase(Locale.ROOT) }.toSet()
                val deduped = newlyIngested.filter {
                    val id = QuestionImageMarker.markerId(it.marker)?.lowercase(Locale.ROOT)
                    id == null || id !in existingIds
                }
                importedImages = importedImages + deduped
                pasteDraftImages = pasteDraftImages + deduped
                pastePendingImages = pastePendingImages.filterNot { it.id.lowercase(Locale.ROOT) in fetchedIds }
                pasteStorageStats = withContext(Dispatchers.IO) { QuestionImageAssetManager.measureStorage(context) }
            }
            val remaining = pastePendingImages.size
            statusText = when {
                newlyIngested.isEmpty() -> "未能抓取到有效外链图片（可能需登录鉴权、防盗链或网络受限），请点选待补图手动补全。"
                remaining > 0 -> "已抓取 ${newlyIngested.size} 张外链图，仍有 $remaining 张待补图。"
                else -> "已全部抓取 ${newlyIngested.size} 张外链图，点击「开始解析」自动绑定。"
            }
            isStatusWarn = remaining > 0 || newlyIngested.isEmpty()
            busyText = ""
            isImportBusy = false
        }
    }

    fun handlePaste() {
        if (isImportBusy) return
        val image = readClipboardImage()
        if (image != null) {
            val targetId = pastePendingImages.firstOrNull()?.id
            if (targetId != null) {
                fillPendingImage(targetId, image.first, image.second)
            } else {
                val marker = ingestImageBytes(image.first, image.second)
                if (marker != null) {
                    appendToRawText(marker)
                    statusText = "已粘贴截图并插入 $marker，点击「开始解析」自动绑定。"
                    isStatusWarn = false
                } else {
                    statusText = "截图读取失败，请改用「选择图片插入」。"
                    isStatusWarn = true
                }
            }
            return
        }
        val html = systemClipboard()?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.htmlText
        if (!html.isNullOrBlank() && QuestionImageProtocol.hasRichHtmlStructure(html)) {
            val converted = QuestionImageProtocol.convertRichHtmlToStructuredText(
                html,
                existingIds = (importedImages.mapNotNull { QuestionImageMarker.markerId(it.marker) } + pastePendingImages.map { it.id }).distinct(),
                existingText = rawText
            )
            converted.inlineImages.forEach { inline ->
                val bytes = QuestionImageAssetManager.decodeDataUri(inline.src)
                if (bytes != null) ingestImageBytes(bytes, "${inline.alt}.png", inline.id)
            }
            appendToRawText(converted.text)
            if (converted.pendingImages.isNotEmpty()) {
                pastePendingImages = pastePendingImages + converted.pendingImages
            }
            statusText = "已转换网页富文本：${converted.tableCount} 个表格、${converted.inputCount} 个空位、${converted.imageCount} 张图" +
                if (converted.pendingImages.isNotEmpty()) {
                    if (remoteFetchEnabled) "，正在后台抓取 ${converted.pendingImages.size} 张外链图……"
                    else "，其中 ${converted.pendingImages.size} 张外链待补图（点选补全或开启自动抓取）。"
                } else "。"
            isStatusWarn = converted.pendingImages.isNotEmpty()
            if (remoteFetchEnabled && converted.pendingImages.isNotEmpty()) {
                fetchPendingRemoteImages(converted.pendingImages)
            }
            return
        }
        statusText = "剪贴板中没有可识别的图片或富文本 HTML。可先在 PTA / 超星 / 智慧树页面复制题目，或截图后粘贴。"
        isStatusWarn = true
    }

    fun clearPasteDrafts() {
        var nextText = rawText
        (importedImages.mapNotNull { QuestionImageMarker.markerId(it.marker) } + pastePendingImages.map { it.id })
            .distinct()
            .forEach { nextText = QuestionImageProtocol.removeMarkerById(nextText, it) }
        rawText = nextText
        clearParsedResult(clearImages = true)
        statusText = "已清空粘贴草稿图片。"
        isStatusWarn = false
    }

    fun removeSingleDraftImage(id: String) {
        importedImages = importedImages.filterNot {
            (QuestionImageMarker.markerId(it.marker) ?: it.image.id).equals(id, ignoreCase = true)
        }
        answerImportedImages = answerImportedImages.filterNot {
            (QuestionImageMarker.markerId(it.marker) ?: it.image.id).equals(id, ignoreCase = true)
        }
        pasteDraftImages = pasteDraftImages.filterNot {
            (QuestionImageMarker.markerId(it.marker) ?: it.image.id).equals(id, ignoreCase = true)
        }
        rawText = QuestionImageProtocol.removeMarkerById(rawText, id)
        answerText = QuestionImageProtocol.removeMarkerById(answerText, id)
        statusText = "已移除草稿图片 $id。"
        isStatusWarn = false
    }

    val pasteImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isEmpty() || isImportBusy) return@rememberLauncherForActivityResult
        val requestedPendingId = activePendingFillId
        activePendingFillId = null
        val sessionDir = ensurePasteSessionDir()
        val existingSnapshot = importedImages
        val pendingSnapshot = pastePendingImages
        val rawTextSnapshot = rawText
        isImportBusy = true
        busyText = "正在读取并处理所选图片……"
        importScope.launch {
            val addedEntries = mutableListOf<QuestionImportAssetExtractor.ExtractedImportImage>()
            val addedMarkers = mutableListOf<String>()
            val filledPendingIds = mutableListOf<String>()
            var remainingPending = pendingSnapshot
            val workingExisting = existingSnapshot.toMutableList()
            withContext(Dispatchers.IO) {
                uris.forEach { uri ->
                    val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                    if (bytes == null || bytes.isEmpty()) return@forEach
                    val name = uri.lastPathSegment?.takeIf { it.contains('.') } ?: "pasted_image.png"
                    val pendingId = requestedPendingId?.takeIf { id -> remainingPending.any { it.id.equals(id, ignoreCase = true) } }
                        ?: remainingPending.firstOrNull()?.id
                    val id = pendingId ?: QuestionImageAssetManager.nextId(workingExisting, rawTextSnapshot + "\n" + addedMarkers.joinToString("\n"))
                    val ingested = QuestionImageAssetManager.ingest(context, bytes, name, id, workingExisting, sessionDir) ?: return@forEach
                    workingExisting.add(ingested.entry)
                    addedEntries.add(ingested.entry)
                    if (pendingId != null) {
                        filledPendingIds.add(pendingId)
                        remainingPending = remainingPending.filterNot { it.id.equals(pendingId, ignoreCase = true) }
                    } else {
                        addedMarkers.add(QuestionImageProtocol.formatMarker(id))
                    }
                }
            }
            if (addedEntries.isNotEmpty()) {
                importedImages = importedImages + addedEntries
                pasteDraftImages = pasteDraftImages + addedEntries
                if (filledPendingIds.isNotEmpty()) {
                    val filledSet = filledPendingIds.map { it.lowercase(Locale.ROOT) }.toSet()
                    pastePendingImages = pastePendingImages.filterNot { it.id.lowercase(Locale.ROOT) in filledSet }
                }
                if (addedMarkers.isNotEmpty()) {
                    appendToRawText(addedMarkers.joinToString("\n"))
                }
                pasteStorageStats = withContext(Dispatchers.IO) { QuestionImageAssetManager.measureStorage(context) }
                statusText = when {
                    filledPendingIds.isNotEmpty() && addedMarkers.isNotEmpty() ->
                        "已补全 ${filledPendingIds.size} 张待补图并插入 ${addedMarkers.size} 张图片锚点。"
                    filledPendingIds.isNotEmpty() ->
                        "已补全 ${filledPendingIds.joinToString("、")} 的待补图，解析时自动按原位标记绑定。"
                    else ->
                        "已插入 ${addedMarkers.size} 张图片锚点，点击「开始解析」自动绑定。"
                }
                isStatusWarn = pastePendingImages.isNotEmpty()
            } else {
                statusText = "未能读取所选图片，请确认文件格式有效。"
                isStatusWarn = true
            }
            busyText = ""
            isImportBusy = false
        }
    }

    fun applyParsedResult(result: ImportResult) {
        val allImages = if (useDualImport) importedImages + answerImportedImages else importedImages
        val assigned = if (ocrImportActive || importedImageAssignments.isNotEmpty()) {
            DocumentImageBinding.applyAssignments(result, allImages, importedImageAssignments)
        } else {
            result
        }
        val resultWithExtraWarnings = assigned.copy(
            warnings = refreshImportWarningsForQuestions(assigned.warnings, assigned.questions)
        )
        importResult = resultWithExtraWarnings
        editableQuestions = resultWithExtraWarnings.questions
        reviewIndex = 0
        reviewEditingIndex = null
        reviewFilterName = ReviewFilter.ALL.name
        aiReviewedQuestionIds = emptyList()
        aiAnalyzedQuestionIds = emptyList()
        aiAnalysisAppliedQuestionIds = emptyList()
        aiReviewSuggestions = emptyList()
        aiTaskSheetModeName = null
        aiBatchState = null
        aiStopRequested = false
        val hardCount = resultWithExtraWarnings.warnings.count { it.level == WarningLevel.ERROR }
        val softCount = resultWithExtraWarnings.warnings.count { it.level == WarningLevel.WARNING }
        statusText = "已完成${if (useDualImport) "双文件" else "原生"}解析：${resultWithExtraWarnings.questions.size} 题，硬错误 $hardCount 条，可确认提示 $softCount 条。"
        isStatusWarn = hardCount > 0 || softCount > 0
    }

    fun syncEditableQuestions(
        nextQuestions: List<Question>,
        baseWarnings: List<ImportWarning> = importResult?.warnings.orEmpty()
    ) {
        editableQuestions = nextQuestions
        importResult = importResult?.copy(
            questions = nextQuestions,
            warnings = refreshImportWarningsForQuestions(baseWarnings, nextQuestions)
        )
    }

    val reviewImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        val targetIndex = reviewPickQuestionIndex
        val intoAnalysis = reviewPickIntoAnalysis
        reviewPickQuestionIndex = null
        if (uris.isEmpty() || targetIndex == null || targetIndex !in editableQuestions.indices || isImportBusy) {
            return@rememberLauncherForActivityResult
        }
        val sessionDir = ensurePasteSessionDir()
        val existingSnapshot = importedImages
        val baseQuestion = editableQuestions[targetIndex]
        isImportBusy = true
        busyText = "正在读取并插入图片到本题……"
        importScope.launch {
            val workingExisting = existingSnapshot.toMutableList()
            val addedEntries = mutableListOf<QuestionImportAssetExtractor.ExtractedImportImage>()
            var updatedQuestion = baseQuestion
            withContext(Dispatchers.IO) {
                uris.forEach { uri ->
                    val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                    if (bytes == null || bytes.isEmpty()) return@forEach
                    val name = uri.lastPathSegment?.takeIf { it.contains('.') } ?: "review_image.png"
                    val id = QuestionImageAssetManager.nextId(
                        workingExisting,
                        updatedQuestion.question + "\n" + updatedQuestion.analysis
                    )
                    val ingested = QuestionImageAssetManager.ingest(context, bytes, name, id, workingExisting, sessionDir)
                        ?: return@forEach
                    workingExisting.add(ingested.entry)
                    addedEntries.add(ingested.entry)
                    updatedQuestion = ImportImageReviewSupport.attachImageToQuestion(
                        updatedQuestion,
                        ingested.entry.image,
                        intoAnalysis = intoAnalysis
                    )
                }
            }
            if (addedEntries.isNotEmpty() && targetIndex in editableQuestions.indices) {
                importedImages = importedImages + addedEntries
                pasteDraftImages = pasteDraftImages + addedEntries
                syncEditableQuestions(
                    editableQuestions.mapIndexed { idx, item ->
                        if (idx == targetIndex) updatedQuestion else item.withSharedFieldsFrom(updatedQuestion)
                    }
                )
                pasteStorageStats = withContext(Dispatchers.IO) { QuestionImageAssetManager.measureStorage(context) }
                statusText = "已插入 ${addedEntries.size} 张图片到本题${if (intoAnalysis) "解析" else "题干"}。"
                isStatusWarn = false
            } else {
                statusText = "未能读取所选图片，请确认文件格式有效。"
                isStatusWarn = true
            }
            busyText = ""
            isImportBusy = false
        }
    }

    fun pasteClipboardIntoReviewQuestion(index: Int, intoStem: Boolean): EditorPasteResult {
        val target = editableQuestions.getOrNull(index)
            ?: return EditorPasteResult("", emptyList(), "未找到当前题目。", warning = true)
        val result = EditorImagePasteSupport.pasteClipboard(
            context = context,
            targetDir = ensurePasteSessionDir(),
            currentText = if (intoStem) target.question else target.analysis,
            otherText = if (intoStem) target.analysis else target.question,
            existingImages = target.images
        )
        if (result.addedImages.isNotEmpty() || result.updatedText != (if (intoStem) target.question else target.analysis)) {
            val mergedImages = (target.images + result.addedImages)
                .distinctBy { it.localPath }
                .mapIndexed { i, img -> img.copy(order = i + 1) }
            val updated = if (intoStem) {
                target.copy(question = result.updatedText, images = mergedImages)
            } else {
                target.copy(analysis = result.updatedText, images = mergedImages)
            }
            if (result.addedImages.isNotEmpty()) {
                val addedEntries = result.addedImages.map { img ->
                    QuestionImportAssetExtractor.ExtractedImportImage(
                        QuestionImageProtocol.formatMarker(img.id),
                        img
                    )
                }
                importedImages = importedImages + addedEntries
                pasteDraftImages = pasteDraftImages + addedEntries
                pasteStorageStats = QuestionImageAssetManager.measureStorage(context)
            }
            syncEditableQuestions(
                editableQuestions.mapIndexed { i, item ->
                    if (i == index) updated else item.withSharedFieldsFrom(updated)
                }
            )
        }
        return result
    }

    fun changeBankSelection(next: BankImportSelection) {
        val current = bankSelection ?: return
        if (next.sources == current.sources) {
            bankSelection = next
            return
        }
        val interrupted = aiBatchJob?.isActive == true
        if (isImportBusy && !interrupted) return
        val (selection, selectedRows) = current.select(next.sources, editableQuestions)
        aiBatchJob?.cancel()
        aiBatchJob = null
        aiBatchState = null
        aiStopRequested = false
        aiTaskSheetModeName = null
        aiDialogError = null
        isImportBusy = false
        busyText = ""
        reviewIndex = 0
        reviewEditingIndex = null
        reviewFilterName = ReviewFilter.ALL.name
        previewOnlyAnomaly = false
        bankSelection = selection
        syncEditableQuestions(selectedRows, suggestionsToImportWarnings(aiReviewSuggestions, selectedRows))
        statusText = if (interrupted) "题库勾选已更改，已停止后续请求，未完成批次不会写入。" else ""
        isStatusWarn = interrupted
    }

    fun openAiTaskSheet(mode: AiImportTaskMode) {
        if (!QuizRepository.isAiConfigured()) {
            showAiConfigPrompt = true
            statusText = "${mode.displayName}：请先在个人偏好 → AI 设置中配置接口。"
            isStatusWarn = true
            return
        }
        val enabled = when (mode) {
            AiImportTaskMode.REVIEW -> QuizRepository.aiReviewEnabled
            AiImportTaskMode.ANALYSIS -> QuizRepository.aiAnalysisEnabled
        }
        if (!enabled) {
            statusText = "${mode.displayName}未启用，请先在个人偏好 → AI 设置中开启。"
            isStatusWarn = true
            return
        }
        if (editableQuestions.isEmpty()) {
            statusText = "${mode.displayName}：当前没有可处理的题目。"
            isStatusWarn = true
            return
        }
        aiTaskSheetModeName = mode.name
        aiTaskScopeName = AiImportScope.CURRENT_FILTER.name
        aiTaskTotalChoice = if (mode == AiImportTaskMode.REVIEW) 20 else 10
        aiTaskCustomTotal = aiTaskTotalChoice
        aiTaskRangeStart = 1
        aiTaskRangeEnd = editableQuestions.size.coerceAtLeast(1)
        aiTaskSkipProcessed = true
        aiDialogError = null
    }

    fun launchAiBatch(
        mode: AiImportTaskMode,
        targetQuestions: List<Question>,
        scopeLabel: String,
        previousState: AiImportBatchState? = null
    ) {
        if (targetQuestions.isEmpty() || isImportBusy) return
        val selection = bankSelection
        if (selection != null && targetQuestions.any { !selection.includes(it.id) }) return
        val batchSize = aiImportBatchSize(mode)
        val overallTotal = previousState?.total ?: targetQuestions.size
        val initialCompleted = previousState?.completed ?: 0
        val initialGenerated = previousState?.generated ?: 0
        val initialMissing = if (selection == null) previousState?.missing ?: 0 else 0
        val initialFailedBatches = previousState?.failedBatches ?: 0
        val initialElapsedSeconds = previousState?.elapsedSeconds ?: 0
        val totalBatches = ((overallTotal + batchSize - 1) / batchSize).coerceAtLeast(1)
        val completedBatches = initialCompleted / batchSize

        aiStopRequested = false
        isImportBusy = true
        busyText = "${mode.displayName}处理中……"
        statusText = ""
        isStatusWarn = false
        aiBatchState = AiImportBatchState(
            mode = mode,
            scopeLabel = scopeLabel,
            status = AiImportBatchStatus.RUNNING,
            total = overallTotal,
            completed = initialCompleted,
            generated = initialGenerated,
            missing = initialMissing,
            currentBatch = (completedBatches + 1).coerceAtMost(totalBatches),
            totalBatches = totalBatches,
            failedBatches = initialFailedBatches,
            elapsedSeconds = initialElapsedSeconds,
            pendingQuestionIds = targetQuestions.map { it.id },
            message = "正在发送第 ${(completedBatches + 1).coerceAtMost(totalBatches)} 批。"
        )

        aiBatchJob = importScope.launch {
            var currentQuestions = editableQuestions
            var currentWarnings = importResult?.warnings.orEmpty()
            val prompts = QuizRepository.aiInstructions
            val endpoint = QuizRepository.aiApiBaseUrl
            val key = QuizRepository.aiApiKey
            val model = QuizRepository.aiModelName
            val timeout = QuizRepository.aiTimeoutSeconds
            var currentReviewSuggestions = aiReviewSuggestions
            var currentReviewedIds = aiReviewedQuestionIds
            var currentAnalyzedIds = aiAnalyzedQuestionIds
            var currentAppliedIds = aiAnalysisAppliedQuestionIds
            var completed = initialCompleted
            var generated = initialGenerated
            var missing = initialMissing
            var failedBatches = initialFailedBatches
            var pendingIds = targetQuestions.map { it.id }
            val unanswered = mutableListOf<String>()
            var terminalStatus = AiImportBatchStatus.COMPLETED
            var terminalMessage = ""

            targetQuestions.chunked(batchSize).forEachIndexed { localBatchIndex, batch ->
                if (terminalStatus != AiImportBatchStatus.COMPLETED) return@forEachIndexed
                val currentBatchNumber = (completedBatches + localBatchIndex + 1).coerceAtMost(totalBatches)
                aiBatchState = aiBatchState?.copy(
                    status = if (aiStopRequested) AiImportBatchStatus.STOPPING else AiImportBatchStatus.RUNNING,
                    currentBatch = currentBatchNumber,
                    pendingQuestionIds = pendingIds,
                    message = "本批正在处理 ${batch.size} 题。"
                )

                val requestResult = runCatching {
                    withContext(Dispatchers.IO) {
                        suspendCancellableCoroutine<AiImportBatchResponse> { continuation ->
                            val onCall: (okhttp3.Call) -> Unit = { call ->
                                continuation.invokeOnCancellation { call.cancel() }
                            }
                            continuation.resumeWith(runCatching {
                                when (mode) {
                                    AiImportTaskMode.REVIEW -> AiImportBatchResponse.Review(
                                        ShirohaAiClient.reviewQuestions(endpoint, key, model, batch, timeout,
                                            prompts = prompts, onCall = onCall)
                                    )
                                    AiImportTaskMode.ANALYSIS -> AiImportBatchResponse.Analysis(
                                        ShirohaAiClient.generateAnalysis(endpoint, key, model, batch, timeout,
                                            prompts = prompts, onCall = onCall)
                                    )
                                }
                            })
                        }
                    }
                }
                if (!isActive || bankSelection !== selection) return@launch

                requestResult.onSuccess { response ->
                    when (response) {
                        is AiImportBatchResponse.Review -> {
                            val suggestions = response.suggestions
                            currentReviewSuggestions = mergeAiReviewSuggestions(currentReviewSuggestions, suggestions, batch)
                            val aiWarnings = suggestionsToImportWarnings(suggestions, currentQuestions)
                            currentWarnings = mergeAiWarnings(
                                currentWarnings = currentWarnings,
                                aiWarnings = aiWarnings,
                                processedQuestions = batch
                            )
                            currentReviewedIds = (currentReviewedIds + batch.map { it.id }).distinct()
                            aiReviewSuggestions = currentReviewSuggestions
                            aiReviewedQuestionIds = currentReviewedIds
                            importResult = importResult?.copy(
                                questions = currentQuestions,
                                warnings = currentWarnings
                            )
                            generated += aiWarnings.size
                            previewOnlyAnomaly = aiWarnings.isNotEmpty() || previewOnlyAnomaly
                        }
                        is AiImportBatchResponse.Analysis -> {
                            val suggestions = response.suggestions
                            val suggestionMap = suggestions.associateBy { it.questionId }
                            val appliedIds = mutableListOf<String>()
                            currentQuestions = currentQuestions.map { question ->
                                val suggestion = suggestionMap[question.id]
                                if (suggestion != null && shouldApplyAiAnalysis(question) && suggestion.analysis.trim().isNotBlank()) {
                                    appliedIds += question.id
                                    applyAiAnalysisSuggestion(question, suggestion.analysis)
                                } else {
                                    question
                                }
                            }
                            val attempted = batch.map { it.id }
                            if (selection != null) unanswered += attempted - appliedIds.toSet()
                            currentAnalyzedIds = (currentAnalyzedIds + if (selection == null) attempted else appliedIds).distinct()
                            currentAppliedIds = (currentAppliedIds + appliedIds).distinct()
                            currentWarnings = refreshImportWarningsForQuestions(currentWarnings, currentQuestions)
                            editableQuestions = currentQuestions
                            importResult = importResult?.copy(
                                questions = currentQuestions,
                                warnings = currentWarnings
                            )
                            aiAnalyzedQuestionIds = currentAnalyzedIds
                            aiAnalysisAppliedQuestionIds = currentAppliedIds
                            generated += appliedIds.size
                            missing += (batch.size - appliedIds.size).coerceAtLeast(0)
                        }
                    }
                    completed += batch.size
                    pendingIds = pendingIds.drop(batch.size)
                    aiBatchState = aiBatchState?.copy(
                        completed = completed,
                        generated = generated,
                        missing = missing,
                        failedBatches = failedBatches,
                        pendingQuestionIds = pendingIds,
                        message = "第 $currentBatchNumber/$totalBatches 批已完成。"
                    )
                    if (aiStopRequested && pendingIds.isNotEmpty()) {
                        terminalStatus = AiImportBatchStatus.STOPPED
                        terminalMessage = "已按要求停止后续批次，已完成结果全部保留。"
                    }
                }.onFailure { error ->
                    failedBatches += 1
                    terminalStatus = AiImportBatchStatus.FAILED
                    terminalMessage = error.message ?: "请检查接口配置"
                    aiBatchState = aiBatchState?.copy(
                        failedBatches = failedBatches,
                        pendingQuestionIds = pendingIds,
                        message = "当前批次请求失败：$terminalMessage"
                    )
                }
            }

            if (unanswered.isNotEmpty()) {
                completed -= unanswered.size
                pendingIds = unanswered + pendingIds
                if (terminalStatus == AiImportBatchStatus.COMPLETED) {
                    terminalStatus = AiImportBatchStatus.FAILED
                    terminalMessage = "有 ${unanswered.size} 题未返回有效解析，可继续处理这些题目。"
                }
            }
            val finalStatus = when {
                terminalStatus == AiImportBatchStatus.FAILED -> AiImportBatchStatus.FAILED
                terminalStatus == AiImportBatchStatus.STOPPED -> AiImportBatchStatus.STOPPED
                pendingIds.isEmpty() -> AiImportBatchStatus.COMPLETED
                else -> AiImportBatchStatus.STOPPED
            }
            val finalMessage = when (finalStatus) {
                AiImportBatchStatus.COMPLETED -> "本次计划已全部处理完成。"
                AiImportBatchStatus.STOPPED -> terminalMessage.ifBlank { "已停止后续批次，已完成结果全部保留。" }
                AiImportBatchStatus.FAILED -> "请求失败：${terminalMessage.ifBlank { "请检查接口配置" }}"
                else -> terminalMessage
            }
            aiBatchState = aiBatchState?.copy(
                status = finalStatus,
                completed = completed,
                generated = generated,
                missing = missing,
                failedBatches = failedBatches,
                pendingQuestionIds = pendingIds,
                message = finalMessage
            )
            statusText = when (mode) {
                AiImportTaskMode.REVIEW -> when (finalStatus) {
                    AiImportBatchStatus.COMPLETED -> "AI 核对完成：已处理 $completed 题，生成 $generated 条建议。"
                    AiImportBatchStatus.STOPPED -> "AI 核对已停止：已完成 $completed/$overallTotal 题，已完成结果全部保留。"
                    AiImportBatchStatus.FAILED -> "AI 核对失败：已完成 $completed/$overallTotal 题，${terminalMessage.ifBlank { "请检查接口配置" }}。"
                    else -> ""
                }
                AiImportTaskMode.ANALYSIS -> when (finalStatus) {
                    AiImportBatchStatus.COMPLETED -> "AI 补解析完成：已处理 $completed 题，成功写入 $generated 题，未写入 $missing 题。"
                    AiImportBatchStatus.STOPPED -> "AI 补解析已停止：已完成 $completed/$overallTotal 题，已完成结果全部保留。"
                    AiImportBatchStatus.FAILED -> "AI 补解析失败：已完成 $completed/$overallTotal 题，${terminalMessage.ifBlank { "请检查接口配置" }}。"
                    else -> ""
                }
            }
            isStatusWarn = finalStatus == AiImportBatchStatus.FAILED ||
                (mode == AiImportTaskMode.REVIEW && generated > 0)
            isImportBusy = false
            busyText = ""
            aiStopRequested = false
            aiBatchJob = null
        }
    }

    fun continueAiBatch(state: AiImportBatchState) {
        if (state !== aiBatchState) return
        val pendingQuestions = state.pendingQuestionIds.mapNotNull { id ->
            editableQuestions.firstOrNull { it.id == id }
        }
        if (pendingQuestions.isEmpty()) {
            statusText = "${state.mode.displayName}：没有可继续处理的题目。"
            isStatusWarn = false
            aiBatchState = state.copy(status = AiImportBatchStatus.COMPLETED, message = "没有剩余题目。")
            return
        }
        launchAiBatch(
            mode = state.mode,
            targetQuestions = pendingQuestions,
            scopeLabel = state.scopeLabel,
            previousState = state
        )
    }

    if (rawFullEditorMode) {
        BackHandler { rawFullEditorMode = false }
        FullImportTextEditorScreen(
            title = if (useDualImport) "编辑题目文本" else "编辑原始文本",
            value = rawText,
            placeholder = "把标准题库文本粘贴到这里，或通过文件导入后在这里调整。",
            onValueChange = {
                rawText = it
                if (importResult != null || editableQuestions.isNotEmpty() || reviewMode) {
                    clearParsedResult(clearImages = false)
                }
            },
            onBack = { rawFullEditorMode = false }
        )
        return
    }

    if (answerFullEditorMode) {
        BackHandler { answerFullEditorMode = false }
        FullImportTextEditorScreen(
            title = "编辑答案文本",
            value = answerText,
            placeholder = "粘贴答案文本，或通过上方按钮选择答案文件。",
            onValueChange = {
                answerText = it
                if (importResult != null || editableQuestions.isNotEmpty() || reviewMode) {
                    clearParsedResult()
                }
            },
            onBack = { answerFullEditorMode = false }
        )
        return
    }

    val visionImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty() || isImportBusy) return@rememberLauncherForActivityResult
        if (!QuizRepository.isAiConfigured()) {
            showAiConfigPrompt = true
            statusText = "AI 识图录题：请先在设置 → AI 设置中配置支持视觉（Vision）的模型接口。"
            isStatusWarn = true
            return@rememberLauncherForActivityResult
        }
        val selectedUris = uris.take(6)
        val truncatedNote = if (uris.size > 6) "（单次最多 6 张，已取前 6 张）" else ""
        val endpoint = QuizRepository.aiApiBaseUrl
        val key = QuizRepository.aiApiKey
        val model = QuizRepository.aiModelName
        val timeout = QuizRepository.aiTimeoutSeconds
        val sessionDir = ensurePasteSessionDir()
        val existingSnapshot = importedImages
        val rawSnapshot = rawText

        isImportBusy = true
        busyText = "正在压缩并识别 ${selectedUris.size} 张图片……"
        statusText = busyText
        isStatusWarn = false

        visionJob = importScope.launch {
            runCatching {
                val prepared = withContext(Dispatchers.IO) {
                    val workingExisting = existingSnapshot.toMutableList()
                    val staged = mutableListOf<Pair<QuestionImportAssetExtractor.ExtractedImportImage, VisionImportImage>>()
                    selectedUris.forEachIndexed { idx, uri ->
                        val name = queryFileName(context, uri).ifBlank { "vision_${idx + 1}.jpg" }
                        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: return@forEachIndexed
                        if (rawBytes.isEmpty()) return@forEachIndexed
                        val id = QuestionImageAssetManager.nextId(workingExisting, rawSnapshot)
                        val ingested = QuestionImageAssetManager.ingest(
                            context = context,
                            bytes = rawBytes,
                            sourceName = name,
                            id = id,
                            existing = workingExisting,
                            sessionDir = sessionDir
                        ) ?: return@forEachIndexed
                        val payload = QuestionImageAssetManager.prepareVisionPayloadImage(rawBytes)
                            ?: return@forEachIndexed
                        workingExisting.add(ingested.entry)
                        staged += ingested.entry to VisionImportImage(
                            mimeType = payload.mimeType,
                            base64Data = payload.base64Data,
                            markerId = id,
                            fileName = name
                        )
                    }
                    staged
                }
                if (prepared.isEmpty()) {
                    error("所选图片无法读取或解码，请重试。")
                }
                val visionResult = withContext(Dispatchers.IO) {
                    suspendCancellableCoroutine { continuation ->
                        val activeCall = java.util.concurrent.atomic.AtomicReference<okhttp3.Call>()
                        continuation.invokeOnCancellation { activeCall.get()?.cancel() }
                        continuation.resumeWith(runCatching {
                            ShirohaAiClient.recognizeQuestionsFromImages(
                                apiBaseUrl = endpoint,
                                apiKey = key,
                                modelName = model,
                                images = prepared.map { it.second },
                                timeoutSeconds = timeout,
                                onCall = { call ->
                                    activeCall.set(call)
                                    if (!continuation.isActive) {
                                        call.cancel()
                                        throw CancellationException()
                                    }
                                }
                            )
                        })
                    }
                }
                prepared to visionResult
            }.onSuccess { (prepared, visionResult) ->
                val referencedIds = AiImageMarkerGuard.extractMarkers(visionResult.text)
                    .map { it.first.lowercase(Locale.ROOT) }
                    .toSet()
                val keptEntries = when {
                    referencedIds.isNotEmpty() -> prepared
                        .filter { it.second.markerId.lowercase(Locale.ROOT) in referencedIds }
                        .map { it.first }
                    visionResult.hasDiagram -> prepared.map { it.first }
                    else -> emptyList()
                }
                if (keptEntries.isNotEmpty()) {
                    val existingIds = importedImages
                        .mapNotNull { QuestionImageMarker.markerId(it.marker)?.lowercase(Locale.ROOT) }
                        .toSet()
                    val uniqueNew = keptEntries.filter {
                        val id = QuestionImageMarker.markerId(it.marker)?.lowercase(Locale.ROOT)
                        id == null || id !in existingIds
                    }
                    importedImages = importedImages + uniqueNew
                    pasteDraftImages = pasteDraftImages + uniqueNew
                }
                appendToRawText(visionResult.text)
                rawTextEditorExpanded = rawText.length <= LARGE_TEXT_PREVIEW_THRESHOLD
                pasteStorageStats = withContext(Dispatchers.IO) { QuestionImageAssetManager.measureStorage(context) }
                val noteSummary = visionResult.notes.take(2).joinToString("；")
                statusText = buildString {
                    append("AI 识图完成：已识别 ${prepared.size} 张图片$truncatedNote")
                    if (keptEntries.isNotEmpty()) append("，保留配图 ${keptEntries.size} 张")
                    append("。")
                    if (noteSummary.isNotBlank()) append(" 提示：$noteSummary")
                    append(" 请核对文本后点击「开始解析」。")
                }
                isStatusWarn = visionResult.notes.isNotEmpty()
            }.onFailure { error ->
                statusText = if (error is CancellationException) {
                    "已取消 AI 识图。"
                } else {
                    "AI 识图失败：${error.message ?: "请检查模型是否支持视觉（Vision）输入"}"
                }
                isStatusWarn = true
            }
            visionJob = null
            isImportBusy = false
            busyText = ""
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || isImportBusy) return@rememberLauncherForActivityResult
        selectedFileName = queryFileName(context, uri)
        val fileSizeCheck = checkImportFileSize(context, uri, selectedFileName)
        if (fileSizeCheck.blockMessage != null) {
            statusText = fileSizeCheck.blockMessage
            isStatusWarn = true
            return@rememberLauncherForActivityResult
        }
        isImportBusy = true
        busyText = "正在读取题库文件……"
        statusText = fileSizeCheck.warnMessage ?: "正在读取：$selectedFileName"
        isStatusWarn = fileSizeCheck.warnMessage != null
        clearParsedResult(clearImages = true)
        importScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    readImportedContent(context, uri, selectedFileName)
                }
            }
            isImportBusy = false
            when (val decodeResult = result.getOrElse {
                QuestionImportAssetExtractor.DecodeResult.Failure((it as? IllegalArgumentException)?.message ?: "文件无法读取，请检查编码和访问权限。")
            }) {
                is QuestionImportAssetExtractor.DecodeResult.Success -> {
                    val content = decodeResult.content
                    if (content.text.isBlank()) {
                        statusText = "已读取文件，但没有发现可用文本内容。请确认文档不是空白、扫描图片或旧版 xls。"
                        isStatusWarn = true
                    } else {
                        rawText = content.text
                        importedImages = content.images
                        rawTextEditorExpanded = content.text.length <= LARGE_TEXT_PREVIEW_THRESHOLD
                        statusText = if (content.images.isNotEmpty()) {
                            "已读取：$selectedFileName，含 ${content.images.size} 张图片。"
                        } else {
                            "已读取：$selectedFileName。"
                        }
                        if (content.warnings.isNotEmpty()) {
                            statusText += " ${content.warnings.take(3).joinToString("；")}" +
                                if (content.warnings.size > 3) "；另有 ${content.warnings.size - 3} 条图片提示" else ""
                        }
                        isStatusWarn = content.warnings.isNotEmpty()
                    }
                }
                is QuestionImportAssetExtractor.DecodeResult.Failure -> {
                    statusText = decodeResult.userMessage
                    isStatusWarn = true
                }
            }
        }
    }

    val answerFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || isImportBusy) return@rememberLauncherForActivityResult
        selectedAnswerFileName = queryFileName(context, uri)
        val fileSizeCheck = checkImportFileSize(context, uri, selectedAnswerFileName)
        if (fileSizeCheck.blockMessage != null) {
            statusText = fileSizeCheck.blockMessage
            isStatusWarn = true
            return@rememberLauncherForActivityResult
        }
        isImportBusy = true
        busyText = "正在读取答案文件……"
        statusText = fileSizeCheck.warnMessage ?: "正在读取答案文件：$selectedAnswerFileName"
        isStatusWarn = fileSizeCheck.warnMessage != null
        importScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    readImportedContent(context, uri, selectedAnswerFileName, markerPrefix = "ans_img")
                }
            }
            isImportBusy = false
            when (val decodeResult = result.getOrElse {
                QuestionImportAssetExtractor.DecodeResult.Failure("答案文件无法读取，可能已损坏或没有访问权限。")
            }) {
                is QuestionImportAssetExtractor.DecodeResult.Success -> {
                    val content = decodeResult.content
                    if (content.text.isBlank()) {
                        statusText = "已读取答案文件，但没有发现可用文本内容。请确认文件不是空白、扫描图片或旧版 xls。"
                        isStatusWarn = true
                    } else {
                        answerText = content.text
                        answerImportedImages = content.images
                        answerTextEditorExpanded = content.text.length <= LARGE_TEXT_PREVIEW_THRESHOLD
                        clearParsedResult()
                        statusText = if (content.images.isNotEmpty()) {
                            "已读取答案文件：$selectedAnswerFileName，含 ${content.images.size} 张解析图片。"
                        } else {
                            "已读取答案文件：$selectedAnswerFileName。"
                        }
                        if (content.warnings.isNotEmpty()) {
                            statusText += " ${content.warnings.take(3).joinToString("；")}"
                        }
                        isStatusWarn = content.warnings.isNotEmpty()
                    }
                }
                is QuestionImportAssetExtractor.DecodeResult.Failure -> {
                    statusText = decodeResult.userMessage
                    isStatusWarn = true
                }
            }
        }
    }

    var importEditorTopInRootPx by remember { mutableIntStateOf(0) }
    var importScrollContainerTopInRootPx by remember { mutableIntStateOf(0) }
    var importScrollStateRef by remember { mutableStateOf<androidx.compose.foundation.ScrollState?>(null) }

    /** 解析触发与完成时把编辑器头部和按钮滚回视口上方，避免状态卡插入 + 键盘收起导致按钮大幅下移造成“点击无反应”观感。 */
    fun scrollImportToEditor() {
        val scrollState = importScrollStateRef ?: return
        importScope.launch {
            delay(60)
            val target = (scrollState.value + (importEditorTopInRootPx - importScrollContainerTopInRootPx) - 32).coerceAtLeast(0)
            scrollState.animateScrollTo(target)
        }
    }

    fun startParse() {
        if (isImportBusy) return
        if (rawText.isBlank() || (useDualImport && answerText.isBlank())) {
            statusText = if (useDualImport) {
                "请同时提供题目文本和答案文本，再开始双文件解析。"
            } else {
                "请先提供题库文本，再开始原生解析。"
            }
            isStatusWarn = true
            return
        }

        val rawSnapshot = rawText
        val answerSnapshot = answerText
        val imagesSnapshot = importedImages
        val answerImagesSnapshot = if (useDualImport) answerImportedImages else emptyList()
        val dualSnapshot = useDualImport
        isImportBusy = true
        busyText = if (dualSnapshot) "正在合并题目和答案……" else "正在解析题库文本……"
        statusText = busyText
        isStatusWarn = false
        clearParsedResult()
        scrollImportToEditor()
        importScope.launch {
            val result = runCatching {
                withContext(Dispatchers.Default) {
                    val jsonPreview = if (!dualSnapshot) QuizRepository.parseImportJsonPreview(rawSnapshot) else null
                    if (jsonPreview?.kind in setOf("web_backup", "full_backup")) {
                        error("请在 我的 → 数据管理 中恢复完整备份，保留学习记录。")
                    }
                    val multi = jsonPreview?.banks?.takeIf { it.size > 1 }?.let { BankImportSelection.from(it) }
                    val jsonBank = jsonPreview?.banks?.singleOrNull()
                    val jsonRows = multi?.second ?: jsonBank?.questions
                    val parsedResult = if (jsonRows != null) {
                        ImportResult(
                            questions = jsonRows,
                            strategyName = "JSON题库导入",
                            warnings = emptyList(),
                            diagnostics = ImportDiagnostics(
                                normalizedLength = rawSnapshot.length,
                                blockCount = jsonRows.size,
                                answeredCount = jsonRows.count { it.answer.isNotEmpty() },
                                candidateCount = 1,
                                notes = listOf(requireNotNull(jsonPreview).message)
                            )
                        )
                    } else if (dualSnapshot) {
                        QuizImportParser.parseDualText(rawSnapshot, answerSnapshot)
                    } else {
                        QuizImportParser.parseStandardText(rawSnapshot)
                    }
                    val allImages = imagesSnapshot + answerImagesSnapshot
                    val finalResult = if (jsonBank == null && allImages.isNotEmpty()) {
                        QuestionImageBinder.attach(parsedResult, allImages)
                    } else {
                        parsedResult
                    }
                    Triple(finalResult, jsonPreview, multi?.first)
                }
            }
            isImportBusy = false
            result.onSuccess { (finalResult, jsonPreview, selection) ->
                bankSelection = selection
                val jsonBank = jsonPreview?.banks?.singleOrNull()
                if (jsonBank != null) {
                    newBankName = jsonBank.name.ifBlank { defaultImportBankName(selectedFileName) }
                    newBankGroupName = jsonBank.groupName.trim().ifBlank { DEFAULT_BANK_GROUP_NAME }
                    importedChapters = jsonBank.chapters
                }
                applyParsedResult(finalResult)
                if (jsonPreview != null) {
                    statusText = jsonPreview.message
                    isStatusWarn = false
                }
            }.onFailure { error ->
                statusText = "解析失败：${error.message ?: "请检查题库文件格式"}"
                isStatusWarn = true
            }
            scrollImportToEditor()
        }
    }

    fun deleteReviewQuestionAt(index: Int) {
        val deletedQuestionId = editableQuestions.getOrNull(index)?.id
        val nextQuestions = editableQuestions.filterIndexed { currentIndex, _ -> currentIndex != index }
        val baseWarnings = importResult?.warnings.orEmpty().filterNot { warning ->
            deletedQuestionId != null && (importWarningQuestionId(warning) ?: aiWarningQuestionId(warning)) == deletedQuestionId
        }
        syncEditableQuestions(nextQuestions, baseWarnings)
        if (deletedQuestionId != null) {
            bankSelection = bankSelection?.let { it.copy(owners = it.owners - deletedQuestionId) }
            aiReviewSuggestions = aiReviewSuggestions.filterNot { it.questionId == deletedQuestionId }
            aiReviewedQuestionIds = aiReviewedQuestionIds.filterNot { it == deletedQuestionId }
            aiAnalyzedQuestionIds = aiAnalyzedQuestionIds.filterNot { it == deletedQuestionId }
            aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds.filterNot { it == deletedQuestionId }
        }
        reviewEditingIndex = null
        reviewEditFromFilterList = false
        reviewIndex = index.coerceAtMost((nextQuestions.size - 1).coerceAtLeast(0))
        firstMatchingQuestionIndex(
            questions = nextQuestions,
            warnings = importResult?.warnings.orEmpty(),
            aiSuggestions = aiReviewSuggestions,
            aiReviewedQuestionIds = aiReviewedQuestionIds,
            aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
            aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
            filter = reviewFilterFromName(reviewFilterName)
        )?.let { reviewIndex = it }
        statusText = "已从核对列表中移除 1 题。保存题库时会使用当前核对后的题目。"
        isStatusWarn = false
    }

    val editingReviewIndex = reviewEditingIndex
    if (reviewMode && importResult != null && editingReviewIndex != null && editableQuestions.isNotEmpty()) {
        BackHandler {
            reviewEditingIndex = null
            if (reviewEditFromFilterList) {
                reviewFilterListFocusTick += 1
            }
            reviewEditFromFilterList = false
        }
        val safeEditingIndex = editingReviewIndex.coerceIn(0, editableQuestions.lastIndex)
        val editingQuestion = editableQuestions[safeEditingIndex]
        ReviewQuestionEditScreen(
            question = editingQuestion,
            questionIndex = safeEditingIndex,
            totalCount = editableQuestions.size,
            questionWarnings = warningsForQuestion(editingQuestion, importResult?.warnings.orEmpty()),
            questionAiSuggestions = aiReviewSuggestions.filter { it.questionId == editingQuestion.id && isActionableAiSuggestion(it) },
            aiReviewedQuestionIds = aiReviewedQuestionIds,
            aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
            aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
            onQuestionChange = { question ->
                syncEditableQuestions(
                    editableQuestions.mapIndexed { currentIndex, item ->
                        if (currentIndex == safeEditingIndex) question else item.withSharedFieldsFrom(question)
                    }
                )
            },
            onApplyAiSuggestion = { suggestion ->
                val currentQuestion = editableQuestions.getOrNull(safeEditingIndex)
                if (currentQuestion != null && canApplyAiSuggestion(suggestion)) {
                    val nextQuestion = applyAiReviewSuggestion(currentQuestion, suggestion)
                    val nextQuestions = editableQuestions.mapIndexed { currentIndex, item ->
                        if (currentIndex == safeEditingIndex) nextQuestion else item
                    }
                    val baseWarnings = importResult?.warnings.orEmpty().filterNot { warning ->
                        isAiImportWarning(warning) && aiWarningBelongsToQuestion(warning, currentQuestion)
                    }
                    syncEditableQuestions(nextQuestions, baseWarnings)
                    aiReviewSuggestions = aiReviewSuggestions.filterNot { it.questionId == suggestion.questionId }
                    statusText = "已采纳 1 条 AI 核对建议，保存题库前仍可继续人工调整。"
                    isStatusWarn = false
                }
            },
            onDeleteQuestion = { deleteReviewQuestionAt(safeEditingIndex) },
            onPasteIntoField = { intoStem -> pasteClipboardIntoReviewQuestion(safeEditingIndex, intoStem) },
            onPickImagesIntoField = { intoStem ->
                reviewPickQuestionIndex = safeEditingIndex
                reviewPickIntoAnalysis = !intoStem
                reviewImagePicker.launch("image/*")
            },
            onBack = {
                reviewEditingIndex = null
                if (reviewEditFromFilterList) {
                    reviewFilterListFocusTick += 1
                }
                reviewEditFromFilterList = false
            }
        )
        return
    }

    if (reviewMode && importResult != null) {
        BackHandler {
            reviewEditingIndex = null
            reviewMode = false
        }
        val warnings = importResult?.warnings.orEmpty()
        val reviewFilter = reviewFilterFromName(reviewFilterName)
        val allSessionImages = importedImages + if (useDualImport) answerImportedImages else emptyList()
        val unboundImages = remember(allSessionImages, editableQuestions, ignoredUnboundImagePaths) {
            ImportImageReviewSupport.computeUnboundImages(
                allDraftImages = allSessionImages,
                questions = editableQuestions,
                ignoredPaths = ignoredUnboundImagePaths
            )
        }
        NativeQuestionReviewScreen(
            questions = editableQuestions,
            warnings = warnings,
            aiSuggestions = aiReviewSuggestions,
            aiReviewedQuestionIds = aiReviewedQuestionIds,
            aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
            aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
            filter = reviewFilter,
            currentIndex = reviewIndex.coerceIn(0, (editableQuestions.size - 1).coerceAtLeast(0)),
            focusFilterListTick = reviewFilterListFocusTick,
            unboundImages = unboundImages,
            onBindUnboundImage = { targetIndex, entry, intoAnalysis ->
                val target = editableQuestions.getOrNull(targetIndex) ?: return@NativeQuestionReviewScreen
                val updated = ImportImageReviewSupport.attachImageToQuestion(target, entry.image, intoAnalysis)
                syncEditableQuestions(
                    editableQuestions.mapIndexed { idx, item ->
                        if (idx == targetIndex) updated else item.withSharedFieldsFrom(updated)
                    }
                )
            },
            onIgnoreUnboundImage = { localPath ->
                ignoredUnboundImagePaths = ignoredUnboundImagePaths + localPath
            },
            onPasteIntoField = { targetIndex, intoStem ->
                pasteClipboardIntoReviewQuestion(targetIndex, intoStem)
            },
            onPickImagesIntoField = { targetIndex, intoStem ->
                reviewPickQuestionIndex = targetIndex
                reviewPickIntoAnalysis = !intoStem
                reviewImagePicker.launch("image/*")
            },
            onFilterChange = { filter ->
                reviewFilterName = filter.name
                firstMatchingQuestionIndex(
                    questions = editableQuestions,
                    warnings = warnings,
                    aiSuggestions = aiReviewSuggestions,
                    aiReviewedQuestionIds = aiReviewedQuestionIds,
                    aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                    aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
                    filter = filter
                )?.let { reviewIndex = it }
            },
            onIndexChange = { index ->
                if (editableQuestions.isNotEmpty()) {
                    reviewIndex = index.coerceIn(0, editableQuestions.lastIndex)
                }
            },
            onQuestionChange = { index, question ->
                syncEditableQuestions(
                    editableQuestions.mapIndexed { currentIndex, item ->
                        if (currentIndex == index) question else item.withSharedFieldsFrom(question)
                    }
                )
            },
            onApplyAiSuggestion = { index, suggestion ->
                val currentQuestion = editableQuestions.getOrNull(index)
                if (currentQuestion != null && canApplyAiSuggestion(suggestion)) {
                    val nextQuestion = applyAiReviewSuggestion(currentQuestion, suggestion)
                    val nextQuestions = editableQuestions.mapIndexed { currentIndex, item ->
                        if (currentIndex == index) nextQuestion else item
                    }
                    val baseWarnings = importResult?.warnings.orEmpty().filterNot { warning ->
                        isAiImportWarning(warning) && aiWarningBelongsToQuestion(warning, currentQuestion)
                    }
                    syncEditableQuestions(nextQuestions, baseWarnings)
                    aiReviewSuggestions = aiReviewSuggestions.filterNot { it.questionId == suggestion.questionId }
                    statusText = "已采纳 1 条 AI 核对建议，保存题库前仍可继续人工调整。"
                    isStatusWarn = false
                }
            },
            onDeleteQuestion = { index -> deleteReviewQuestionAt(index) },
            onEditQuestion = { index, focusFilterListOnBack ->
                if (editableQuestions.isNotEmpty()) {
                    reviewIndex = index.coerceIn(0, editableQuestions.lastIndex)
                    reviewEditingIndex = index.coerceIn(0, editableQuestions.lastIndex)
                    reviewEditFromFilterList = focusFilterListOnBack
                }
            },
            onBack = {
                reviewEditingIndex = null
                reviewMode = false
            }
        )
        return
    }

    val shouldPickAnswerFile = useDualImport && selectedFileName != "未选择文件"
    val importScrollState = rememberScrollState()
    importScrollStateRef = importScrollState
    var importViewportHeightPx by remember { mutableIntStateOf(0) }
    var importTopContentHeightPx by remember { mutableIntStateOf(0) }
    var importEditorCardHeightPx by remember { mutableIntStateOf(0) }
    var importEditorFieldHeightPx by remember { mutableIntStateOf(0) }
    val importLayoutDensity = LocalDensity.current
    val isAiBatchActive = aiBatchState?.status == AiImportBatchStatus.RUNNING ||
        aiBatchState?.status == AiImportBatchStatus.STOPPING
    val useAdaptiveInitialEditorHeight = !isImportBusy &&
        !useDualImport &&
        importResult == null &&
        rawText.isBlank() &&
        selectedFileName == "未选择文件"
    val adaptiveInitialEditorHeight = if (
        useAdaptiveInitialEditorHeight &&
        importViewportHeightPx > 0 &&
        importTopContentHeightPx > 0 &&
        importEditorCardHeightPx > 0 &&
        importEditorFieldHeightPx > 0
    ) {
        with(importLayoutDensity) {
            val targetCardHeight = importViewportHeightPx - importTopContentHeightPx -
                ShirohaSpacing.Sm.roundToPx() - ShirohaDimens.PageBottomPadding.roundToPx() - ShirohaSpacing.Lg.roundToPx()
            val cardOutsideField = importEditorCardHeightPx - importEditorFieldHeightPx
            (targetCardHeight - cardOutsideField).coerceAtLeast(84.dp.roundToPx()).toDp()
        }
    } else {
        104.dp
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("import_viewport")
            .onSizeChanged { importViewportHeightPx = it.height }
            .onGloballyPositioned { importScrollContainerTopInRootPx = it.positionInRoot().y.toInt() }
            .verticalScroll(importScrollState)
            .padding(
                start = ShirohaSpacing.Xl,
                top = ShirohaSpacing.Sm,
                end = ShirohaSpacing.Xl,
                bottom = ShirohaDimens.PageBottomPadding
            ),
        verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { importTopContentHeightPx = it.height },
            verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
        ) {
            ShirohaHeader(
                kicker = "Import",
                title = "导入题库",
                subtitle = ""
            )

            ImportStepHeroCard(activeStep = if (importResult != null) 2 else 1)

            GlassCard(contentPadding = ShirohaSpacing.Lg) {
            Text(
                text = "导入方式",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "支持 docx / txt / json / xlsx / csv / zip(md)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (useDualImport || selectedFileName != "未选择文件") {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (useDualImport) {
                        "题库文件：$selectedFileName · 答案文件：$selectedAnswerFileName"
                    } else {
                        "当前文件：$selectedFileName"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ActionPillButton(
                    icon = Icons.Rounded.FileOpen,
                    text = if (shouldPickAnswerFile) "选择答案文件" else "选择题库文件",
                    primary = true,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    fillWidthContent = true,
                    onClick = {
                        if (!isImportBusy) {
                            if (shouldPickAnswerFile) {
                                answerFilePicker.launch(arrayOf("*/*"))
                            } else {
                                filePicker.launch(arrayOf("*/*"))
                            }
                        }
                    }
                )
                ActionPillButton(
                    icon = Icons.Rounded.DocumentScanner,
                    text = "在线解析 PDF",
                    primary = false,
                    enabled = !isImportBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    fillWidthContent = true,
                    onClick = onOpenDocumentRecognition
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ImportModeChip(
                    icon = Icons.Rounded.Description,
                    text = "标准导入",
                    selected = !useDualImport,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    onClick = {
                        if (!isImportBusy) {
                            useDualImport = false
                            clearParsedResult()
                            statusText = "已切换到标准导入。"
                            isStatusWarn = false
                        }
                    }
                )
                ImportModeChip(
                    icon = Icons.Rounded.AutoAwesome,
                    text = "双文件导入",
                    selected = useDualImport,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    onClick = {
                        if (!isImportBusy) {
                            useDualImport = true
                            clearParsedResult()
                            statusText = "已切换到双文件导入。先选择题库文件，再选择答案文件。"
                            isStatusWarn = false
                        }
                    }
                )
            }
        }

            ImportImagePasteCard(
                draftCount = importedImages.size + if (useDualImport) answerImportedImages.size else 0,
                pendingImages = pastePendingImages,
                storageStats = pasteStorageStats,
                remoteFetchEnabled = remoteFetchEnabled,
                onRemoteFetchToggle = { remoteFetchEnabled = it },
                onPaste = ::handlePaste,
                onPickImages = { pasteImagePicker.launch("image/*") },
                onFillPending = { pendingId ->
                    activePendingFillId = pendingId
                    pasteImagePicker.launch("image/*")
                },
                onDropPending = { pendingId ->
                    rawText = QuestionImageProtocol.removeMarkerById(rawText, pendingId)
                    pastePendingImages = pastePendingImages.filterNot { it.id.equals(pendingId, ignoreCase = true) }
                },
                onClearDrafts = ::clearPasteDrafts,
                onRefreshStorage = { pasteStorageStats = QuestionImageAssetManager.measureStorage(context) },
                onLoadDemoBank = {
                    val bank = loadImageDemoBank(context, startPractice = true)
                    if (bank != null) {
                        pasteStorageStats = QuestionImageAssetManager.measureStorage(context)
                        onDemoPractice()
                    } else {
                        statusText = "加载图文测试题库失败：内置题库资源缺失或数据无效。"
                        isStatusWarn = true
                    }
                },
                onCleanupOrphans = {
                    QuizRepository.cleanupOrphanImages(context, minAgeMs = 60_000L)
                },
                onRetryFetchPending = {
                    if (!isImportBusy && pastePendingImages.isNotEmpty()) {
                        fetchPendingRemoteImages(pastePendingImages)
                    }
                },
                onVisionRecognize = {
                    if (!isImportBusy) {
                        if (!QuizRepository.isAiConfigured()) {
                            showAiConfigPrompt = true
                            statusText = "AI 识图录题：请先在设置 → AI 设置中配置支持视觉（Vision）的模型接口。"
                            isStatusWarn = true
                        } else {
                            visionImagePicker.launch("image/*")
                        }
                    }
                },
                draftImages = importedImages + if (useDualImport) answerImportedImages else emptyList(),
                rawText = if (useDualImport) rawText + "\n" + answerText else rawText,
                onInsertMarker = { marker -> appendToRawText(marker) },
                onRemoveDraftImage = ::removeSingleDraftImage,
                enabled = !isImportBusy
            )

            val generalStatusText = statusText.takeIf {
                it.isNotBlank() && (importResult == null || !shouldShowAiStatusInImport(it))
            }
            if (generalStatusText != null && (isStatusWarn || !isImportBusy)) {
                NoticeCard(generalStatusText, warning = isStatusWarn)
            }
        }

        if (isImportBusy) {
            val activeBatchState = aiBatchState
            if (isAiBatchActive && activeBatchState != null) {
                AiImportBatchProgressCard(
                    state = activeBatchState,
                    onStop = {
                        aiStopRequested = true
                        aiBatchState = aiBatchState?.copy(
                            status = AiImportBatchStatus.STOPPING,
                            message = "当前批次完成后停止，不再发送下一批。"
                        )
                    },
                    onContinue = {}
                )
                bankSelection?.let { selection ->
                    GlassCard {
                        Text("处理范围", style = MaterialTheme.typography.titleMedium)
                        Text("更改勾选将停止当前任务，已发送的内容无法撤回。", style = MaterialTheme.typography.bodySmall)
                        BankSourceChoices(selection, ::changeBankSelection)
                    }
                }
            } else {
                LoadingIllustration(
                    text = busyText.ifBlank { "正在处理导入任务……" },
                    imageRes = R.drawable.illus_loading_state_webp
                )
                if (refactorJob != null) {
                    TextButton({ refactorJob?.cancel() }) { Text("取消整理，保留原预览") }
                }
                if (visionJob != null) {
                    TextButton({ visionJob?.cancel() }) { Text("取消识图") }
                }
            }
        } else {
            GlassCard(modifier = Modifier.testTag("import_editor_card").onSizeChanged { importEditorCardHeightPx = it.height }.onGloballyPositioned { importEditorTopInRootPx = it.positionInRoot().y.toInt() }) {
                val hasRawText = rawText.isNotBlank()
                val hasSelectedFile = selectedFileName != "未选择文件"
                val rawTextTitle = when {
                    useDualImport -> "题目文本"
                    hasRawText || hasSelectedFile -> "原始文本"
                    else -> "粘贴导入"
                }
                val rawTextHint = when {
                    useDualImport -> "题库文件内容，可在解析前核对调整。"
                    hasRawText || hasSelectedFile -> "可在解析前核对或调整导入文本。"
                    else -> "粘贴题库文本后解析。"
                }
                val rawTextActionButtonWidth = 128.dp
                val rawTextActionButtonHeight = ShirohaDimens.ActionButtonMinHeight
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rawTextTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = rawTextHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    ActionPillButton(
                        icon = Icons.Rounded.PlayArrow,
                        text = "开始解析",
                        primary = true,
                        modifier = Modifier
                            .width(rawTextActionButtonWidth)
                            .height(rawTextActionButtonHeight)
                            .testTag("import_start_parse_button")
                            .semantics { contentDescription = "开始解析" },
                        fillWidthContent = true,
                        onClick = { startParse() }
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (!rawTextEditorExpanded && rawText.length > LARGE_TEXT_PREVIEW_THRESHOLD) {
                    LargeImportTextPreview(
                        text = rawText,
                        label = "题目文本较长，已收起全文编辑以减少卡顿。",
                        showEditButton = false,
                        onEditFullText = { rawFullEditorMode = true }
                    )
                } else {
                    OutlinedTextField(
                        value = rawText,
                        onValueChange = {
                            rawText = it
                            rawTextEditorExpanded = it.length <= LARGE_TEXT_PREVIEW_THRESHOLD
                            if (importResult != null || editableQuestions.isNotEmpty() || reviewMode) {
                                clearParsedResult(clearImages = false)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { importEditorFieldHeightPx = it.height }
                            .height(
                                when {
                                    useDualImport -> 160.dp
                                    hasRawText || hasSelectedFile -> 190.dp
                                    else -> adaptiveInitialEditorHeight
                                }
                            ),
                        enabled = true,
                        minLines = when {
                            useDualImport -> 7
                            hasRawText || hasSelectedFile -> 9
                            else -> 2
                        },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        placeholder = { Text("把标准题库文本粘贴到这里，或通过上方选择文件导入。") }
                    )
                }
                if (hasRawText) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        ActionPillButton(
                            icon = Icons.Rounded.Edit,
                            text = "编辑全文",
                            primary = false,
                            modifier = Modifier
                                .width(rawTextActionButtonWidth)
                                .height(rawTextActionButtonHeight),
                            fillWidthContent = true,
                            onClick = { rawFullEditorMode = true }
                        )
                    }
                }

                if (useDualImport) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "答案文本",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    if (!answerTextEditorExpanded && answerText.length > LARGE_TEXT_PREVIEW_THRESHOLD) {
                        LargeImportTextPreview(
                            text = answerText,
                            label = "答案文本较长，已收起全文编辑以减少卡顿。",
                            onEditFullText = { answerFullEditorMode = true }
                        )
                    } else {
                        OutlinedTextField(
                            value = answerText,
                            onValueChange = {
                                answerText = it
                                answerTextEditorExpanded = it.length <= LARGE_TEXT_PREVIEW_THRESHOLD
                                if (importResult != null || editableQuestions.isNotEmpty() || reviewMode) {
                                    clearParsedResult()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            enabled = true,
                            minLines = 7,
                            textStyle = MaterialTheme.typography.bodyMedium,
                            placeholder = { Text("粘贴答案文本，或通过上方按钮选择答案文件。") }
                        )
                    }
                }
            }

            importResult?.let { result ->
                val displayResult = result.copy(questions = editableQuestions)
                NativeImportSummary(
                    result = displayResult,
                    aiSuggestions = aiReviewSuggestions,
                    aiReviewedQuestionIds = aiReviewedQuestionIds,
                    aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                    aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds
                )
                val matchingItems = remember(editableQuestions) { editableQuestions.filter { it.isMatching } }
                if (matchingItems.isNotEmpty()) {
                    val groups = matchingItems.distinctBy { it.matchingGroupId }.size
                    NoticeCard("识别 B 型题 $groups 组，共 ${matchingItems.size} 道小题。练习时按单选题筛选。", warning = false)
                }
                val recognizedChapters = remember(importedChapters, editableQuestions) {
                    importedChapters.size + editableQuestions.map { it.importChapterTitle }
                        .filter { it.isNotBlank() }.distinct().size
                }
                if (recognizedChapters > 0) {
                    val unassigned = editableQuestions.count { it.chapterId.isBlank() && it.importChapterTitle.isBlank() }
                    NoticeCard(
                        if (keepImportChapters) "识别 $recognizedChapters 个章节 · $unassigned 题未分章节"
                        else "本次导入的题目将保持未分章节。",
                        warning = false
                    )
                    TextButton(onClick = { keepImportChapters = !keepImportChapters }) {
                        Text(if (keepImportChapters) "本次不分章节" else "保留识别的章节")
                    }
                }
                val questionsToSave = if (keepImportChapters) editableQuestions else editableQuestions.map {
                    it.copy(chapterId = "", importChapterTitle = "")
                }
                val chaptersToSave = if (keepImportChapters) importedChapters else emptyList()

                val warnings = importResult?.warnings.orEmpty()
                val anomalyQuestions = editableQuestions.filter { question ->
                    questionMatchesFilter(question, warningsForQuestion(question, warnings), ReviewFilter.ANOMALY)
                }
                val aiSuggestionCount = editableQuestions.count { question ->
                    aiSuggestionsForQuestion(question, aiReviewSuggestions).any(::isActionableAiSuggestion)
                }
                val aiApplicableCount = editableQuestions.count { question ->
                    aiSuggestionsForQuestion(question, aiReviewSuggestions).any(::canApplyAiSuggestion)
                }
                val missingAnalysisCount = editableQuestions.count(::shouldApplyAiAnalysis)
                val appliedIds = aiAnalysisAppliedQuestionIds.toSet()
                val aiAnalysisAppliedCount = editableQuestions.count { it.id in appliedIds }
                val previewQuestions = if (previewOnlyAnomaly) anomalyQuestions else editableQuestions

                GlassCard {
                    Text(
                        text = "核对与写入",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "人工核对，可用AI辅助，最后确认保存",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "人工核对",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionPillButton(
                            icon = Icons.Rounded.Edit,
                            text = "进入沉浸核对",
                            primary = false,
                            onClick = {
                                if (editableQuestions.isNotEmpty()) {
                                    reviewFilterName = ReviewFilter.ALL.name
                                    reviewIndex = reviewIndex.coerceIn(0, editableQuestions.lastIndex)
                                    reviewMode = true
                                }
                            }
                        )
                        ActionPillButton(
                            icon = Icons.Rounded.CheckCircle,
                            text = if (previewOnlyAnomaly) "显示全部题" else "仅看异常题",
                            primary = previewOnlyAnomaly,
                            onClick = {
                                val nextOnlyAnomaly = !previewOnlyAnomaly
                                previewOnlyAnomaly = nextOnlyAnomaly
                                statusText = if (nextOnlyAnomaly) {
                                    "快速预览已切换为仅显示异常题，共 ${anomalyQuestions.size} 题。"
                                } else {
                                    "快速预览已切换为全部题目。"
                                }
                                isStatusWarn = false
                            }
                        )
                        ActionPillButton(
                            icon = Icons.Rounded.Description,
                            text = "看缺解析 $missingAnalysisCount",
                            primary = false,
                            enabled = missingAnalysisCount > 0,
                            onClick = {
                                reviewFilterName = ReviewFilter.MISSING_ANALYSIS.name
                                firstMatchingQuestionIndex(
                                    questions = editableQuestions,
                                    warnings = warnings,
                                    aiSuggestions = aiReviewSuggestions,
                                    aiReviewedQuestionIds = aiReviewedQuestionIds,
                                    aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                                    aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
                                    filter = ReviewFilter.MISSING_ANALYSIS
                                )?.let { reviewIndex = it }
                                reviewMode = true
                            }
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "AI 辅助",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    if (bankSelection != null) {
                        Text("多题库可按题核对或补解析。为保留题目归属，整库重构已停用。", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                        ActionPillButton(
                            icon = Icons.Rounded.AutoAwesome,
                            text = if (statusText.startsWith("AI 重构失败")) "重试整理" else if (rawText.length + (if (useDualImport) answerText.length else 0) >
                                QuizRepository.aiRefactorMaxChars) "分段整理" else "AI 重构",
                            textMaxLines = 2,
                            primary = QuizRepository.isAiConfigured() && QuizRepository.aiRefactorEnabled,
                            modifier = Modifier
                                .weight(1f)
                                .alpha(if (QuizRepository.isAiConfigured() && QuizRepository.aiRefactorEnabled) 1f else ShirohaDimens.DisabledAlpha),
                            fillWidthContent = true,
                            enabled = rawText.isNotBlank() && !isImportBusy && bankSelection == null,
                            onClick = {
                                if (!QuizRepository.isAiConfigured()) {
                                    showAiConfigPrompt = true
                                    statusText = "AI 重构：请先在个人偏好 → AI 设置中配置接口。"
                                    isStatusWarn = true
                                    return@ActionPillButton
                                }
                                if (!QuizRepository.aiRefactorEnabled) {
                                    statusText = "AI 重构未启用，请先在个人偏好 → AI 设置中开启。"
                                    isStatusWarn = true
                                    return@ActionPillButton
                                }
                                val sourceText = rawText.trim()
                                val answerSourceText = if (useDualImport) answerText.trim() else ""
                                if (sourceText.isBlank()) {
                                    statusText = "AI 重构需要原始文本，请先导入或粘贴题库文本。"
                                    isStatusWarn = true
                                    return@ActionPillButton
                                }
                                val sourceLength = sourceText.length + answerSourceText.length
                                val limit = QuizRepository.aiRefactorMaxChars
                                val endpoint = QuizRepository.aiApiBaseUrl
                                val key = QuizRepository.aiApiKey
                                val model = QuizRepository.aiModelName
                                val timeout = QuizRepository.aiTimeoutSeconds
                                val prompts = QuizRepository.aiInstructions
                                val original = editableQuestions
                                val rawSnapshot = rawText
                                val answerSnapshot = answerText
                                val warningTexts = displayResult.warnings.map { warning ->
                                    val numberText = warning.questionNumber?.takeIf { it.isNotBlank() }?.let { "题号$it：" }.orEmpty()
                                    "${warning.level.name}：$numberText${warning.message}"
                                }.distinct().take(120)
                                val beforeCount = editableQuestions.size
                                val refactorSessionImages = importedImages + if (useDualImport) answerImportedImages else emptyList()
                                aiBatchState = null
                                statusText = "AI 重构中：优先生成结构化题目 JSON；结构化校验失败时自动退回标准文本重解析。"
                                isStatusWarn = false
                                isImportBusy = true
                                busyText = "正在检查题目边界……"
                                refactorJob = importScope.launch {
                                    runCatching {
                                        val plan = if (sourceLength > limit) withContext(Dispatchers.Default) {
                                            RefactorSegments.plan(sourceText, answerSourceText, limit)
                                        } else null
                                        if (plan != null) {
                                            val decision = CompletableDeferred<Boolean>()
                                            consentMessage = "题目和答案共 $sourceLength 字，超过单次 $limit 字。将向 $model 依次发送 ${plan.size} 段题目，独立答案在本地匹配。分段与重试可能增加费用。结果仅更新预览。"
                                            consent = decision
                                            val accepted = decision.await()
                                            consent = null
                                            if (!accepted) throw CancellationException()
                                        }
                                        withContext(Dispatchers.IO) {
                                            suspend fun request(part: String): AiRefactorResult =
                                                suspendCancellableCoroutine { continuation ->
                                                    val activeCall = java.util.concurrent.atomic.AtomicReference<okhttp3.Call>()
                                                    continuation.invokeOnCancellation { activeCall.get()?.cancel() }
                                                    continuation.resumeWith(runCatching {
                                                        ShirohaAiClient.refactorQuestions(
                                                            apiBaseUrl = endpoint, apiKey = key, modelName = model,
                                                            rawText = part, answerText = if (plan == null) answerSourceText else "",
                                                            currentQuestions = if (plan == null) original else emptyList(),
                                                            warnings = if (plan == null) warningTexts else emptyList(),
                                                            timeoutSeconds = timeout, prompts = prompts,
                                                            onCall = { call ->
                                                                activeCall.set(call)
                                                                if (!continuation.isActive) {
                                                                    call.cancel()
                                                                    throw CancellationException()
                                                                }
                                                            }
                                                        )
                                                    })
                                                }
                                            if (plan == null) busyText = "AI 重构中……"
                                            val refactorResult = if (plan == null) request(sourceText) else
                                                plan.run({ index, total, count ->
                                                    busyText = "AI 重构第 $index / $total 段 · 已识别 $count 题"
                                                }, ::request)
                                            val cleanedText = refactorResult.cleanedText.orEmpty().trim()
                                            val cleanedAnswerText = refactorResult.cleanedAnswerText.orEmpty().trim()
                                            val reparsedResult = if (cleanedText.isNotBlank()) {
                                                val parsed = if (cleanedAnswerText.isNotBlank()) {
                                                    QuizImportParser.parseDualText(cleanedText, cleanedAnswerText)
                                                } else {
                                                    QuizImportParser.parseStandardText(cleanedText)
                                                }
                                                if (refactorSessionImages.isNotEmpty()) {
                                                    QuestionImageBinder.attach(parsed, refactorSessionImages)
                                                } else {
                                                    parsed
                                                }
                                            } else {
                                                null
                                            }
                                            AiRefactorApplyResult(refactorResult = refactorResult, reparsedResult = reparsedResult)
                                        }
                                    }.onSuccess { applyResult ->
                                        if (rawSnapshot != rawText || answerSnapshot != answerText || original !== editableQuestions) {
                                            statusText = "原文或预览已更改，已丢弃本次整理结果。"
                                            isStatusWarn = true
                                            return@onSuccess
                                        }
                                        val refactorResult = applyResult.refactorResult
                                        val reparsedResult = applyResult.reparsedResult
                                        val directQuestions = refactorResult.questions
                                        val refactorNotes = (
                                            refactorResult.notes +
                                                refactorResult.structuredValidationIssues.map { "结构化校验：$it" }
                                            ).distinct()

                                        if (refactorResult.structuredUsable && directQuestions.isNotEmpty()) {
                                            val restoreResult = if (sourceLength <= limit) {
                                                AiImageMarkerGuard.restoreMissingRefactorMarkers(
                                                    sourceText = sourceText,
                                                    answerText = answerSourceText,
                                                    outputQuestions = directQuestions
                                                )
                                            } else {
                                                AiImageMarkerGuard.RefactorMarkerRestoreResult(
                                                    questions = directQuestions,
                                                    restoredNotes = emptyList(),
                                                    unresolvedMarkerIds = emptyList()
                                                )
                                            }
                                            val restoredQuestions = restoreResult.questions
                                            val unresolvedNotes = restoreResult.unresolvedMarkerIds.map { id ->
                                                "AI 重构后图片标记 [[SHIROHA_IMAGE:$id]] 未能自动归位，请在沉浸核对的未绑定图片栏手动补绑。"
                                            }
                                            val allRefactorNotes = (refactorNotes + restoreResult.restoredNotes + unresolvedNotes).distinct()
                                            val countNote = if (beforeCount > 0 && restoredQuestions.size != beforeCount) {
                                                listOf("结构化重构题数由 $beforeCount 题变为 ${restoredQuestions.size} 题，请重点核对是否存在合并、漏题或原解析碎片。")
                                            } else {
                                                emptyList()
                                            }
                                            val directBaseResult = displayResult.copy(
                                                questions = restoredQuestions,
                                                strategyName = "${displayResult.strategyName} + AI结构化重构",
                                                warnings = emptyList(),
                                                diagnostics = displayResult.diagnostics.copy(
                                                    blockCount = restoredQuestions.size,
                                                    answeredCount = restoredQuestions.count { it.answer.isNotEmpty() || it.blankAnswers.any { group -> group.isNotEmpty() } },
                                                    candidateCount = restoredQuestions.size,
                                                    notes = (
                                                        displayResult.diagnostics.notes +
                                                            "AI重构：优先采用结构化 JSON，由 $beforeCount 题重整为 ${restoredQuestions.size} 题。" +
                                                            allRefactorNotes +
                                                            countNote
                                                        ).distinct()
                                                )
                                            )
                                            val directBoundResult = if (refactorSessionImages.isNotEmpty()) {
                                                QuestionImageBinder.attach(directBaseResult, refactorSessionImages)
                                            } else {
                                                directBaseResult
                                            }
                                            val refactoredQuestions = directBoundResult.questions
                                            val nextWarnings = refreshImportWarningsForQuestions(
                                                aiRefactorImportWarnings(
                                                    allRefactorNotes + countNote,
                                                    "AI重构已采用结构化题目 JSON，并通过基础结构校验。请人工确认题量、题干、选项、答案和解析后再保存。"
                                                ) + directBoundResult.warnings,
                                                refactoredQuestions
                                            )
                                            val nextResult = directBoundResult.copy(
                                                warnings = nextWarnings
                                            )
                                            importResult = nextResult
                                            editableQuestions = refactoredQuestions
                                            reviewIndex = 0
                                            reviewFilterName = ReviewFilter.ALL.name
                                            previewOnlyAnomaly = false
                                            aiReviewedQuestionIds = emptyList()
                                            aiAnalyzedQuestionIds = emptyList()
                                            aiAnalysisAppliedQuestionIds = emptyList()
                                            aiReviewSuggestions = emptyList()
                                            statusText = if (sourceLength > limit) "AI 重构完成。${refactorNotes.firstOrNull().orEmpty()} 请核对题数和答案后保存。" else "AI 重构完成：已采用结构化 JSON，由 $beforeCount 题得到 ${refactoredQuestions.size} 题；未再次经过题块切割。请先人工核对，再继续 AI 核对或 AI 补解析。"
                                            isStatusWarn = nextWarnings.isNotEmpty()
                                        } else if (reparsedResult != null && reparsedResult.questions.isNotEmpty()) {
                                            val refactoredQuestions = reparsedResult.questions
                                            val fallbackLabel = if (refactorResult.usedCleanTextFallback) {
                                                "结构化 JSON 校验失败后已自动使用 clean_text 兜底，并重新本地解析。"
                                            } else {
                                                "AI 返回 clean_text，已重新本地解析。"
                                            }
                                            val nextWarnings = refreshImportWarningsForQuestions(
                                                aiRefactorImportWarnings(
                                                    refactorNotes,
                                                    "$fallbackLabel 请人工确认题量、题干、选项、答案和解析后再保存。"
                                                ) + reparsedResult.warnings,
                                                refactoredQuestions
                                            )
                                            val nextResult = reparsedResult.copy(
                                                strategyName = "AI文本兜底重解析 + ${reparsedResult.strategyName}",
                                                warnings = nextWarnings,
                                                diagnostics = reparsedResult.diagnostics.copy(
                                                    notes = (
                                                        reparsedResult.diagnostics.notes +
                                                            "AI重构：结构化结果未直接采用，已走 clean_text 兜底，由 $beforeCount 题解析为 ${refactoredQuestions.size} 题。" +
                                                            refactorNotes
                                                        ).distinct()
                                                )
                                            )
                                            importResult = nextResult
                                            editableQuestions = refactoredQuestions
                                            reviewIndex = 0
                                            reviewFilterName = ReviewFilter.ALL.name
                                            previewOnlyAnomaly = false
                                            aiReviewedQuestionIds = emptyList()
                                            aiAnalyzedQuestionIds = emptyList()
                                            aiAnalysisAppliedQuestionIds = emptyList()
                                            aiReviewSuggestions = emptyList()
                                            statusText = "AI 重构完成：结构化结果不可直接采用，已自动退回标准文本重解析，由 $beforeCount 题得到 ${refactoredQuestions.size} 题。请先人工核对。"
                                            isStatusWarn = true
                                        } else if (reparsedResult != null) {
                                            statusText = "AI 重构已退回标准文本，但本地重解析仍未得到可用题目，当前待核对结果未改动。"
                                            isStatusWarn = true
                                        } else {
                                            statusText = "AI 重构没有得到通过校验的结构化题目或可用文本兜底，当前待核对结果未改动。"
                                            isStatusWarn = true
                                        }
                                    }.onFailure { error ->
                                        statusText = if (error is CancellationException) "AI 重构已取消，原预览已保留。"
                                            else "AI 重构失败：" + (error.message ?: "请检查接口配置")
                                                .removePrefix("AI 接口请求失败：").trimEnd('。') + "。原预览已保留。"
                                        isStatusWarn = true
                                    }
                                    consent = null
                                    refactorJob = null
                                    isImportBusy = false
                                    busyText = ""
                                }
                            }
                        )
                        ActionPillButton(
                            icon = Icons.Rounded.AutoAwesome,
                            text = "AI 核对",
                            primary = QuizRepository.isAiConfigured() && QuizRepository.aiReviewEnabled,
                            modifier = Modifier
                                .weight(1f)
                                .alpha(if (QuizRepository.isAiConfigured() && QuizRepository.aiReviewEnabled) 1f else ShirohaDimens.DisabledAlpha),
                            fillWidthContent = true,
                            enabled = editableQuestions.isNotEmpty() && !isImportBusy,
                            onClick = { openAiTaskSheet(AiImportTaskMode.REVIEW) }
                        )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                        ActionPillButton(
                            icon = Icons.Rounded.AutoAwesome,
                            text = "AI 补解析",
                            primary = QuizRepository.isAiConfigured() && QuizRepository.aiAnalysisEnabled,
                            modifier = Modifier
                                .weight(1f)
                                .alpha(if (QuizRepository.isAiConfigured() && QuizRepository.aiAnalysisEnabled) 1f else ShirohaDimens.DisabledAlpha),
                            fillWidthContent = true,
                            enabled = editableQuestions.isNotEmpty() && !isImportBusy,
                            onClick = { openAiTaskSheet(AiImportTaskMode.ANALYSIS) }
                        )

                        ActionPillButton(
                            icon = Icons.Rounded.CheckCircle,
                            text = "看AI建议 $aiSuggestionCount",
                            primary = aiSuggestionCount > 0,
                            modifier = Modifier.weight(1f),
                            fillWidthContent = true,
                            enabled = aiSuggestionCount > 0,
                            onClick = {
                                reviewFilterName = ReviewFilter.AI_SUGGESTION.name
                                firstMatchingQuestionIndex(
                                    questions = editableQuestions,
                                    warnings = warnings,
                                    aiSuggestions = aiReviewSuggestions,
                                    aiReviewedQuestionIds = aiReviewedQuestionIds,
                                    aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                                    aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
                                    filter = ReviewFilter.AI_SUGGESTION
                                )?.let { reviewIndex = it }
                                reviewMode = true
                            }
                        )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                        ActionPillButton(
                            icon = Icons.Rounded.CheckCircle,
                            text = "看可采纳 $aiApplicableCount",
                            primary = aiApplicableCount > 0,
                            enabled = aiApplicableCount > 0,
                            onClick = {
                                reviewFilterName = ReviewFilter.AI_APPLICABLE.name
                                firstMatchingQuestionIndex(
                                    questions = editableQuestions,
                                    warnings = warnings,
                                    aiSuggestions = aiReviewSuggestions,
                                    aiReviewedQuestionIds = aiReviewedQuestionIds,
                                    aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                                    aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
                                    filter = ReviewFilter.AI_APPLICABLE
                                )?.let { reviewIndex = it }
                                reviewMode = true
                            }
                        )
                        ActionPillButton(
                            icon = Icons.Rounded.Description,
                            text = "看AI补解析 $aiAnalysisAppliedCount",
                            primary = aiAnalysisAppliedCount > 0,
                            enabled = aiAnalysisAppliedCount > 0,
                            onClick = {
                                reviewFilterName = ReviewFilter.AI_ANALYZED.name
                                firstMatchingQuestionIndex(
                                    questions = editableQuestions,
                                    warnings = warnings,
                                    aiSuggestions = aiReviewSuggestions,
                                    aiReviewedQuestionIds = aiReviewedQuestionIds,
                                    aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                                    aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds,
                                    filter = ReviewFilter.AI_ANALYZED
                                )?.let { reviewIndex = it }
                                reviewMode = true
                            }
                        )
                        }
                    }
                    aiBatchState?.let { state ->
                        Spacer(Modifier.height(10.dp))
                        AiImportBatchProgressCard(
                            state = state,
                            onStop = {
                                aiStopRequested = true
                                aiBatchState = aiBatchState?.copy(
                                    status = AiImportBatchStatus.STOPPING,
                                    message = "当前批次完成后停止，不再发送下一批。"
                                )
                            },
                            onContinue = {
                                if (state.status == AiImportBatchStatus.COMPLETED) {
                                    openAiTaskSheet(state.mode)
                                } else {
                                    continueAiBatch(state)
                                }
                            }
                        )
                    }
                    val aiStatusText = statusText.takeIf {
                        aiBatchState == null && shouldShowAiStatusInImport(it)
                    }
                    if (aiStatusText != null) {
                        Spacer(Modifier.height(10.dp))
                        NoticeCard(aiStatusText, warning = isStatusWarn)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "确认写入",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    val selection = bankSelection
                    if (selection != null) {
                        BankImportPanel(selection, questionsToSave, ::changeBankSelection) { planned ->
                            if (bankSelection !== selection || isImportBusy) return@BankImportPanel
                            isImportBusy = true
                            busyText = "正在保存选中的题库……"
                            importScope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) { QuizRepository.importSelectedBanks(context, planned) }
                                }
                                isImportBusy = false
                                busyText = ""
                                result.onSuccess { onImportSaved() }.onFailure {
                                    statusText = it.message ?: "保存失败，预览已保留。"
                                    isStatusWarn = true
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ActionPillButton(
                                icon = Icons.Rounded.Save,
                                text = "新建题库",
                                primary = saveMode == ImportSaveMode.NEW_BANK.name,
                                modifier = Modifier.weight(1f),
                                fillWidthContent = true,
                                onClick = { saveMode = ImportSaveMode.NEW_BANK.name }
                            )
                            ActionPillButton(
                                icon = Icons.Rounded.Add,
                                text = "追加题目",
                                primary = saveMode == ImportSaveMode.APPEND_TO_BANK.name,
                                modifier = Modifier.weight(1f),
                                fillWidthContent = true,
                                onClick = {
                                    saveMode = ImportSaveMode.APPEND_TO_BANK.name
                                    if (appendTargetBankId == null) {
                                        appendTargetBankId = QuizRepository.activeBank()?.id ?: QuizRepository.banks.firstOrNull()?.id
                                    }
                                }
                            )
                            ActionPillButton(
                                icon = Icons.Rounded.Refresh,
                                text = "更新题库",
                                primary = saveMode == ImportSaveMode.OVERWRITE_BANK.name,
                                modifier = Modifier.weight(1f),
                                fillWidthContent = true,
                                onClick = { saveMode = ImportSaveMode.OVERWRITE_BANK.name }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        if (saveMode == ImportSaveMode.OVERWRITE_BANK.name) {
                            OverwriteBankImportPanel(
                                questions = questionsToSave,
                                chapters = chaptersToSave,
                                onFinished = onImportSaved
                            )
                        } else if (saveMode == ImportSaveMode.NEW_BANK.name) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = newBankName,
                                    onValueChange = { newBankName = it },
                                    label = { Text("二级题库名") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                val bankGroups = QuizRepository.banks.map { it.groupName.trim() }
                                val isNewGroup = newBankGroupName != DEFAULT_BANK_GROUP_NAME && newBankGroupName !in bankGroups
                                SelectionField("一级分组", newBankGroupName, detail = "新分组".takeIf { isNewGroup }) {
                                    showNewBankGroupPicker = true
                                }
                                if (showNewBankGroupPicker) {
                                    ImportGroupPicker(
                                        currentGroup = newBankGroupName,
                                        bankGroups = bankGroups,
                                        onDismiss = { showNewBankGroupPicker = false },
                                        onApply = { group ->
                                            newBankGroupName = group
                                            showNewBankGroupPicker = false
                                        }
                                    )
                                }
                                ActionPillButton(
                                    icon = Icons.Rounded.Save,
                                    text = "保存新题库",
                                    primary = true,
                                    onClick = {
                                        val cleanGroupName = newBankGroupName.trim().ifBlank { DEFAULT_BANK_GROUP_NAME }
                                        val bankName = newBankName.trim().ifBlank { defaultImportBankName(selectedFileName) }
                                        QuizRepository.importBank(context, bankName, questionsToSave, cleanGroupName, chaptersToSave)
                                        statusText = "已新建题库：$cleanGroupName / $bankName，共 ${editableQuestions.size} 题。"
                                        isStatusWarn = false
                                        if (ocrImportActive) DocumentRecognitionManager.onQuestionBankImportSaved()
                                        onImportSaved()
                                    }
                                )
                            }
                        } else {
                            val appendTargetBank = QuizRepository.banks.firstOrNull { it.id == appendTargetBankId }
                                ?: QuizRepository.activeBank()
                                ?: QuizRepository.banks.firstOrNull()
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                NoticeCard("追加导入会保留旧题并添加新题；本版不会自动去重，也不会替换原题库。", warning = false)
                                if (QuizRepository.banks.isEmpty()) {
                                    NoticeCard("当前没有可追加的旧题库，请先保存为新题库。", warning = true)
                                } else {
                                    Text(
                                        text = "选择目标题库",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        QuizRepository.banks.forEach { bank ->
                                            val selected = bank.id == appendTargetBank?.id
                                            ActionPillButton(
                                                icon = Icons.Rounded.Done,
                                                text = bankDisplayPath(bank.groupName, bank.name),
                                                primary = selected,
                                                onClick = { appendTargetBankId = bank.id }
                                            )
                                        }
                                    }
                                    ActionPillButton(
                                        icon = Icons.Rounded.Add,
                                        text = "追加到选中题库",
                                        primary = true,
                                        enabled = appendTargetBank != null,
                                        onClick = {
                                            val target = appendTargetBank ?: return@ActionPillButton
                                            val oldCount = target.questions.size
                                            val success = QuizRepository.appendQuestionsToBank(context, target.id, questionsToSave, chaptersToSave)
                                            statusText = if (success) {
                                                "已追加到：${bankDisplayPath(target.groupName, target.name)}，新增 ${editableQuestions.size} 题，当前共 ${oldCount + editableQuestions.size} 题。"
                                            } else {
                                                "追加失败：没有找到目标题库。"
                                            }
                                            isStatusWarn = !success
                                            if (success) {
                                                if (ocrImportActive) DocumentRecognitionManager.onQuestionBankImportSaved()
                                                onImportSaved()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                NativeImportPreview(
                    questions = previewQuestions,
                    sources = bankSelection,
                    totalQuestionCount = editableQuestions.size,
                    onlyShowAnomaly = previewOnlyAnomaly,
                    aiSuggestions = aiReviewSuggestions,
                    aiReviewedQuestionIds = aiReviewedQuestionIds,
                    aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                    aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds
                )
            }

            if (importResult == null && rawText.isNotBlank()) {
                LoadingIllustration(
                    text = "准备好以后，点击“开始解析”。",
                    imageRes = R.drawable.illus_loading_state_webp
                )
            }
        }
    }

    val aiTaskSheetMode = aiTaskSheetModeName?.let { name: String ->
        runCatching { AiImportTaskMode.valueOf(name) }.getOrNull()
    }
    if (aiTaskSheetMode != null) {
        val selectedScope = runCatching { AiImportScope.valueOf(aiTaskScopeName) }
            .getOrDefault(AiImportScope.CURRENT_FILTER)
        val currentFilter = if (previewOnlyAnomaly) ReviewFilter.ANOMALY else reviewFilterFromName(reviewFilterName)
        val currentWarnings = importResult?.warnings.orEmpty()
        val processedIds = when (aiTaskSheetMode) {
            AiImportTaskMode.REVIEW -> aiReviewedQuestionIds.toSet()
            AiImportTaskMode.ANALYSIS -> aiAnalyzedQuestionIds.toSet()
        }
        fun eligibleFor(scope: AiImportScope): List<Question> {
            val scoped = aiImportScopeQuestions(
                mode = aiTaskSheetMode,
                scope = scope,
                questions = editableQuestions,
                warnings = currentWarnings,
                currentFilter = currentFilter,
                currentIndex = reviewIndex,
                customStart = aiTaskRangeStart,
                customEnd = aiTaskRangeEnd,
                aiSuggestions = aiReviewSuggestions,
                aiReviewedQuestionIds = aiReviewedQuestionIds,
                aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds
            )
            return if (aiTaskSkipProcessed) scoped.filterNot { it.id in processedIds } else scoped
        }
        val scopeCounts = AiImportScope.values().associateWith { scope -> eligibleFor(scope).size }
        val selectedEligibleQuestions = eligibleFor(selectedScope)
        val requestedTotal = when (aiTaskTotalChoice) {
            10, 20, 50 -> aiTaskTotalChoice
            else -> aiTaskCustomTotal
        }.coerceAtLeast(1)
        val plannedCount = requestedTotal.coerceAtMost(selectedEligibleQuestions.size)
        val batchSize = aiImportBatchSize(aiTaskSheetMode)
        val estimatedBatches = if (plannedCount == 0) 0 else (plannedCount + batchSize - 1) / batchSize
        val currentFilterLabel = reviewFilterLabel(currentFilter)
        val selectedScopeLabel = aiImportScopeLabel(
            mode = aiTaskSheetMode,
            scope = selectedScope,
            currentFilterLabel = currentFilterLabel,
            customStart = aiTaskRangeStart,
            customEnd = aiTaskRangeEnd
        )

        AiImportRangeSheet(
            mode = aiTaskSheetMode,
            selectedScope = selectedScope,
            scopeCounts = scopeCounts,
            currentFilterLabel = currentFilterLabel,
            customRangeStart = aiTaskRangeStart,
            customRangeEnd = aiTaskRangeEnd,
            skipProcessed = aiTaskSkipProcessed,
            totalChoice = aiTaskTotalChoice,
            customTotal = aiTaskCustomTotal,
            eligibleCount = selectedEligibleQuestions.size,
            plannedCount = plannedCount,
            estimatedBatches = estimatedBatches,
            batchSize = batchSize,
            onScopeChange = { scope ->
                if (scope == AiImportScope.CUSTOM_RANGE) {
                    aiRangeStartInput = aiTaskRangeStart.toString()
                    aiRangeEndInput = aiTaskRangeEnd.toString()
                    aiDialogError = null
                    showAiCustomRangeDialog = true
                } else {
                    aiTaskScopeName = scope.name
                }
            },
            onSkipProcessedChange = { aiTaskSkipProcessed = it },
            onTotalChoiceChange = { choice ->
                if (choice == AI_CUSTOM_TOTAL_CHOICE) {
                    aiCustomTotalInput = aiTaskCustomTotal.coerceAtMost(selectedEligibleQuestions.size.coerceAtLeast(1)).toString()
                    aiDialogError = null
                    showAiCustomTotalDialog = true
                } else {
                    aiTaskTotalChoice = choice
                }
            },
            onDismiss = { aiTaskSheetModeName = null },
            onStart = {
                if (plannedCount > 0) {
                    val plannedQuestions = selectedEligibleQuestions.take(plannedCount)
                    aiTaskSheetModeName = null
                    launchAiBatch(
                        mode = aiTaskSheetMode,
                        targetQuestions = plannedQuestions,
                        scopeLabel = selectedScopeLabel
                    )
                }
            }
        )
    }

    if (showAiCustomTotalDialog) {
        val mode = aiTaskSheetMode
        val selectedScope = runCatching { AiImportScope.valueOf(aiTaskScopeName) }
            .getOrDefault(AiImportScope.CURRENT_FILTER)
        val currentFilter = if (previewOnlyAnomaly) ReviewFilter.ANOMALY else reviewFilterFromName(reviewFilterName)
        val currentWarnings = importResult?.warnings.orEmpty()
        val processedIds = when (mode) {
            AiImportTaskMode.REVIEW -> aiReviewedQuestionIds.toSet()
            AiImportTaskMode.ANALYSIS -> aiAnalyzedQuestionIds.toSet()
            null -> emptySet()
        }
        val maxCount = if (mode == null) 0 else {
            aiImportScopeQuestions(
                mode = mode,
                scope = selectedScope,
                questions = editableQuestions,
                warnings = currentWarnings,
                currentFilter = currentFilter,
                currentIndex = reviewIndex,
                customStart = aiTaskRangeStart,
                customEnd = aiTaskRangeEnd,
                aiSuggestions = aiReviewSuggestions,
                aiReviewedQuestionIds = aiReviewedQuestionIds,
                aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
                aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds
            ).let { questions: List<Question> ->
                if (aiTaskSkipProcessed) questions.count { question: Question -> question.id !in processedIds } else questions.size
            }
        }
        AiNumberInputDialog(
            title = "自定义处理数量",
            message = "本次处理多少题？当前范围内可处理 $maxCount 题。",
            value = aiCustomTotalInput,
            label = "处理题数",
            error = aiDialogError,
            onValueChange = {
                aiCustomTotalInput = it.filter { ch -> ch.isDigit() }.take(6)
                aiDialogError = null
            },
            onDismiss = {
                showAiCustomTotalDialog = false
                aiDialogError = null
            },
            onConfirm = {
                val value = aiCustomTotalInput.toIntOrNull()
                when {
                    maxCount <= 0 -> aiDialogError = "当前范围没有可处理题目。"
                    value == null || value < 1 -> aiDialogError = "请输入不少于1的整数。"
                    value > maxCount -> aiDialogError = "不能超过当前可处理的 $maxCount 题。"
                    else -> {
                        aiTaskCustomTotal = value
                        aiTaskTotalChoice = AI_CUSTOM_TOTAL_CHOICE
                        showAiCustomTotalDialog = false
                        aiDialogError = null
                    }
                }
            }
        )
    }

    if (showAiCustomRangeDialog) {
        AiRangeInputDialog(
            startValue = aiRangeStartInput,
            endValue = aiRangeEndInput,
            maxQuestionCount = editableQuestions.size,
            error = aiDialogError,
            onStartValueChange = {
                aiRangeStartInput = it.filter { ch -> ch.isDigit() }.take(6)
                aiDialogError = null
            },
            onEndValueChange = {
                aiRangeEndInput = it.filter { ch -> ch.isDigit() }.take(6)
                aiDialogError = null
            },
            onDismiss = {
                showAiCustomRangeDialog = false
                aiDialogError = null
            },
            onConfirm = {
                val start = aiRangeStartInput.toIntOrNull()
                val end = aiRangeEndInput.toIntOrNull()
                when {
                    editableQuestions.isEmpty() -> aiDialogError = "当前没有可选择的题目。"
                    start == null || end == null -> aiDialogError = "请输入完整的起始题和结束题。"
                    start !in 1..editableQuestions.size || end !in 1..editableQuestions.size -> {
                        aiDialogError = "范围必须在1～${editableQuestions.size}之间。"
                    }
                    start > end -> aiDialogError = "起始题不能大于结束题。"
                    else -> {
                        aiTaskRangeStart = start
                        aiTaskRangeEnd = end
                        aiTaskScopeName = AiImportScope.CUSTOM_RANGE.name
                        showAiCustomRangeDialog = false
                        aiDialogError = null
                    }
                }
            }
        )
    }

    if (showAiConfigPrompt) {
        AlertDialog(
            onDismissRequest = { showAiConfigPrompt = false },
            title = { Text("需要配置 AI 接口") },
            text = { Text("请先在 我的 → AI 设置 中配置接口。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAiConfigPrompt = false
                        onOpenPreference()
                    }
                ) {
                    Text("去配置")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiConfigPrompt = false }) {
                    Text("稍后再说")
                }
            }
        )
    }
}

@Composable
private fun ImportStepHeroCard(activeStep: Int = 1) {
    val stepLabel = when (activeStep) {
        2 -> "核对结果"
        3 -> "创建题库"
        else -> "导入文件"
    }
    val heroModifier = if (QuizRepository.screenReaderAssistEnabled) {
        Modifier.clearAndSetSemantics {
            contentDescription = "导入流程：第一步导入文件，第二步核对结果，第三步创建题库。当前步骤：$stepLabel。"
        }
    } else {
        Modifier
    }

    GlassCard(
        modifier = heroModifier,
        contentPadding = ShirohaSpacing.Md
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
        ) {
            ImportStepPill(index = "1", text = "导入文件", selected = activeStep == 1, modifier = Modifier.weight(1f))
            Text("›", style = MaterialTheme.typography.titleMedium, color = ShirohaColors.TextSecondary)
            ImportStepPill(index = "2", text = "核对结果", selected = activeStep == 2, modifier = Modifier.weight(1f))
            Text("›", style = MaterialTheme.typography.titleMedium, color = ShirohaColors.TextSecondary)
            ImportStepPill(index = "3", text = "创建题库", selected = activeStep == 3, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ImportStepPill(
    index: String,
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(ShirohaRadius.Pill),
        color = if (selected) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardMuted,
        border = BorderStroke(
            ShirohaDimens.Hairline,
            if (selected) ShirohaColors.LineSelected else ShirohaColors.LineSoft
        ),
        modifier = modifier.defaultMinSize(minHeight = 32.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "$index $text",
                color = if (selected) MaterialTheme.colorScheme.primary else ShirohaColors.TextSecondary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

