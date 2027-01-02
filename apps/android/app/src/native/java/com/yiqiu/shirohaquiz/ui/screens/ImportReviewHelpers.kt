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

internal const val LARGE_TEXT_PREVIEW_THRESHOLD = 5000
internal const val AI_WARNING_ID_MARKER = "__AI_QID__="
internal const val IMPORT_WARNING_ID_MARKER = "__IMPORT_QID__="
internal const val LARGE_TEXT_PREVIEW_CHARS = 1200
internal const val IMPORT_FILE_WARN_BYTES = 30L * 1024L * 1024L
internal const val IMPORT_FILE_BLOCK_BYTES = MAX_IMPORT_BYTES

internal data class AiRefactorApplyResult(
    val refactorResult: AiRefactorResult,
    val reparsedResult: ImportResult?
)

internal fun shouldShowAiStatusInImport(text: String): Boolean {
    return text.startsWith("AI ") ||
        text.startsWith("AI核对") ||
        text.startsWith("AI解析") ||
        text.startsWith("AI补解析") ||
        text.contains("AI 重构") ||
        text.contains("AI 核对") ||
        text.contains("AI 解析") ||
        text.contains("AI 补解析")
}


internal fun aiRefactorImportWarnings(
    notes: List<String>,
    baseMessage: String = "AI重构已生成新的待核对结果，请人工确认题量、题干、选项、答案和解析后再保存。"
): List<ImportWarning> {
    val base = listOf(
        ImportWarning(
            level = WarningLevel.WARNING,
            questionNumber = null,
            message = baseMessage
        )
    )
    val noteWarnings = notes.map { note ->
        ImportWarning(
            level = WarningLevel.WARNING,
            questionNumber = null,
            message = "AI重构提示：$note"
        )
    }
    return dedupeImportWarnings(base + noteWarnings)
}

internal fun aiSuggestionsForQuestion(
    question: Question,
    suggestions: List<AiReviewSuggestion>
): List<AiReviewSuggestion> {
    return suggestions.filter { it.questionId == question.id && isActionableAiSuggestion(it) }
}

internal fun isHardErrorAiSuggestion(suggestion: AiReviewSuggestion): Boolean {
    return suggestion.riskLevel.equals("hard_error", ignoreCase = true)
}

internal fun isNeedHumanReviewAiSuggestion(suggestion: AiReviewSuggestion): Boolean {
    return isActionableAiSuggestion(suggestion) && (
        suggestion.needHumanReview ||
            !canApplyAiSuggestion(suggestion) ||
            (suggestion.riskLevel.equals("needs_confirm", ignoreCase = true) || suggestion.riskLevel.equals("needs_review", ignoreCase = true))
        )
}

internal fun importPreviewQuestionTags(
    question: Question,
    aiSuggestions: List<AiReviewSuggestion>,
    aiReviewedQuestionIds: List<String>,
    aiAnalyzedQuestionIds: List<String>,
    aiAnalysisAppliedQuestionIds: List<String>
): String {
    val tags = mutableListOf<String>()
    if (shouldApplyAiAnalysis(question)) tags += "缺/短解析"
    if (question.id in aiReviewedQuestionIds.toSet()) tags += "AI已核对"
    if (question.id in aiReviewedQuestionIds.toSet() && aiSuggestions.isEmpty()) tags += "未发现重点问题"
    if (question.id in aiAnalyzedQuestionIds.toSet()) tags += "AI已尝试解析"
    if (question.id in aiAnalysisAppliedQuestionIds.toSet()) tags += "AI已补解析"
    if (aiSuggestions.isNotEmpty()) tags += "AI建议"
    if (aiSuggestions.any(::canApplyAiSuggestion)) tags += "可采纳"
    if (aiSuggestions.any(::isNeedHumanReviewAiSuggestion)) tags += "需确认"
    if (aiSuggestions.any(::isHardErrorAiSuggestion)) tags += "AI硬错误"
    return tags.distinct().joinToString(" · ")
}

internal fun analysisStatusText(
    question: Question,
    aiAnalyzedQuestionIds: List<String>,
    aiAnalysisAppliedQuestionIds: List<String>
): String {
    val parts = mutableListOf<String>()
    if (shouldApplyAiAnalysis(question)) parts += "当前仍缺少有效解析或解析偏短"
    if (question.id in aiAnalyzedQuestionIds.toSet()) parts += "AI 已尝试解析本题"
    if (question.id in aiAnalysisAppliedQuestionIds.toSet()) parts += "AI 已写入补充解析，保存前请人工确认"
    if (parts.isEmpty()) parts += "当前解析长度基本正常"
    return parts.joinToString("；")
}

internal fun suggestionsToImportWarnings(
    suggestions: List<AiReviewSuggestion>,
    questions: List<Question>
): List<ImportWarning> {
    val questionById = questions.associateBy { it.id }
    return suggestions
        .filter(::isActionableAiSuggestion)
        .mapNotNull { suggestion ->
            val question = questionById[suggestion.questionId] ?: return@mapNotNull null
            val issueText = suggestion.issueTypes.takeIf { it.isNotEmpty() }?.joinToString("、").orEmpty()
            val message = buildString {
                append("AI建议")
                if (issueText.isNotBlank()) append("[").append(issueText).append("]")
                if (suggestion.reason.isNotBlank()) append("：").append(suggestion.reason)
                if (suggestion.suggestion.isNotBlank()) append("；建议：").append(suggestion.suggestion)
                val applySummary = aiSuggestionApplySummary(suggestion)
                if (applySummary.isNotBlank()) {
                    append(if (canApplyAiSuggestion(suggestion)) "；可采纳：" else "；建议内容：")
                    append(applySummary)
                }
                append("；").append(AI_WARNING_ID_MARKER).append(question.id)
            }
            val hard = suggestion.status.equals("error", ignoreCase = true) ||
                suggestion.riskLevel.equals("hard_error", ignoreCase = true)
            ImportWarning(
                level = if (hard) WarningLevel.ERROR else WarningLevel.WARNING,
                questionNumber = question.number,
                message = message.ifBlank { "AI 建议人工确认本题；$AI_WARNING_ID_MARKER${question.id}" }
            )
        }
}

internal fun importWarningSummaryText(warning: ImportWarning, questions: List<Question>): String {
    val question = questions.firstOrNull { warningBelongsToQuestion(warning, it) }
    val prefix = if (question != null) {
        buildString {
            append("第 ")
            append(question.number.ifBlank { warning.questionNumber ?: "-" })
            append(" 题")
            append(" · ")
            append((if (question.isMatching) "B 型题" else importTypeLabel(question.type)))
            val category = question.category.trim()
            if (category.isNotBlank()) {
                append(" · ")
                append(category)
            }
        }
    } else if (warning.questionNumber.isNullOrBlank()) {
        "全局提示"
    } else {
        "第 ${warning.questionNumber} 题"
    }
    return "$prefix：${displayImportWarningMessage(warning.message)}"
}

internal fun mergeAiWarnings(
    currentWarnings: List<ImportWarning>,
    aiWarnings: List<ImportWarning>,
    processedQuestions: List<Question>
): List<ImportWarning> {
    val processedIds = processedQuestions.map { it.id }.toSet()
    val processedNumbers = processedQuestions.map { normalizeQuestionNumber(it.number) }.toSet()
    val keptWarnings = currentWarnings.filterNot { warning ->
        if (!isAiImportWarning(warning)) return@filterNot false
        val warningQuestionId = aiWarningQuestionId(warning)
        if (warningQuestionId != null) warningQuestionId in processedIds
        else normalizeQuestionNumber(warning.questionNumber.orEmpty()) in processedNumbers
    }
    return dedupeImportWarnings(keptWarnings + aiWarnings)
}

internal fun dedupeImportWarnings(warnings: List<ImportWarning>): List<ImportWarning> {
    val seen = mutableSetOf<String>()
    return warnings.filter { warning ->
        val key = listOf(
            warning.level.name,
            normalizeQuestionNumber(warning.questionNumber.orEmpty()),
            importWarningQuestionId(warning) ?: aiWarningQuestionId(warning).orEmpty(),
            normalizeImportWarningForDedupe(warning.message)
        ).joinToString("|")
        seen.add(key)
    }
}

internal fun refreshImportWarningsForQuestions(
    currentWarnings: List<ImportWarning>,
    questions: List<Question>
): List<ImportWarning> {
    val preservedWarnings = currentWarnings.filterNot(::isReplaceableLocalImportWarning)
    return dedupeImportWarnings(
        preservedWarnings + validateQuestionsWithIdMarkers(questions) + duplicateQuestionNumberWarnings(questions)
    )
}

internal fun validateQuestionsWithIdMarkers(questions: List<Question>): List<ImportWarning> {
    return questions.flatMap { question ->
        ImportValidator.validate(listOf(question)).map { warning ->
            warning.copy(message = warning.message.withImportWarningQuestionId(question.id))
        }
    }
}

internal fun String.withImportWarningQuestionId(questionId: String): String {
    return "${displayImportWarningMessage(this)}；$IMPORT_WARNING_ID_MARKER$questionId"
}

internal fun isReplaceableLocalImportWarning(warning: ImportWarning): Boolean {
    val message = displayImportWarningMessage(warning.message)
    return message in replaceableLocalImportWarningMessages ||
        message.startsWith("同一分区/题型内题号重复") ||
        message.startsWith("图片标记 [[SHIROHA_IMAGE:") ||
        (message.startsWith("本题绑定了 ") && message.contains("张图片")) ||
        isMultiBlankLocalWarning(message)
}

internal fun isMultiBlankLocalWarning(message: String): Boolean {
    return (message.contains("个题空") && (
        message.contains("未识别逐空答案") ||
            message.contains("答案数量无法对应") ||
            message.contains("当前配置了")
        )) || message == "多空填空题存在未配置答案的题空"
}

internal val replaceableLocalImportWarningMessages = setOf(
    "题干为空",
    "单选题缺少足够选项",
    "单选题未识别到答案",
    "单选题出现多个答案",
    "多选题缺少足够选项",
    "多选题未识别到答案",
    "答案选项不在当前题目选项范围内",
    "判断题缺少对/错选项，已尝试自动补全",
    "判断题未识别到答案",
    "判断题答案不是标准对/错标记",
    "主观题未识别到参考答案"
)

internal fun normalizeImportWarningForDedupe(message: String): String {
    return displayImportWarningMessage(message)
        .replace(Regex("\\s+"), "")
        .trim('；', ';', '。', ' ', '\n', '\t')
}

internal fun isAiImportWarning(warning: ImportWarning): Boolean {
    return warning.message.startsWith("AI建议") || warning.message.startsWith("AI 建议")
}

internal fun aiWarningQuestionId(warning: ImportWarning): String? {
    return markerValue(warning.message, AI_WARNING_ID_MARKER)
}

internal fun importWarningQuestionId(warning: ImportWarning): String? {
    return markerValue(warning.message, IMPORT_WARNING_ID_MARKER)
}

internal fun markerValue(message: String, marker: String): String? {
    val markerIndex = message.indexOf(marker)
    if (markerIndex < 0) return null
    return message.substring(markerIndex + marker.length)
        .substringBefore(' ')
        .substringBefore('；')
        .substringBefore(';')
        .trim()
        .takeIf { it.isNotBlank() }
}

internal fun warningBelongsToQuestion(warning: ImportWarning, question: Question): Boolean {
    val warningQuestionId = importWarningQuestionId(warning) ?: aiWarningQuestionId(warning)
    if (warningQuestionId != null) return warningQuestionId == question.id
    return normalizeQuestionNumber(warning.questionNumber.orEmpty()) == normalizeQuestionNumber(question.number)
}

internal fun aiWarningBelongsToQuestion(warning: ImportWarning, question: Question): Boolean {
    return warningBelongsToQuestion(warning, question)
}

internal fun displayImportWarningMessage(message: String): String {
    val markerIndex = listOf(
        message.indexOf(AI_WARNING_ID_MARKER),
        message.indexOf(IMPORT_WARNING_ID_MARKER)
    ).filter { it >= 0 }.minOrNull() ?: return message
    return message.substring(0, markerIndex).trimEnd('；', ';', ' ', '\n', '\t')
}

internal fun canApplyAiSuggestion(suggestion: AiReviewSuggestion): Boolean {
    return suggestion.canApply && !suggestion.riskLevel.equals("hard_error", ignoreCase = true)
}

internal fun isActionableAiSuggestion(suggestion: AiReviewSuggestion): Boolean {
    val hasStructuredSuggestion = suggestion.suggestedType != null ||
        suggestion.suggestedAnswer.isNotEmpty() ||
        suggestion.suggestedQuestion != null ||
        suggestion.suggestedOptions.isNotEmpty() ||
        suggestion.suggestedAnalysis != null
    val pureOk = suggestion.status.equals("ok", ignoreCase = true) &&
        suggestion.issueTypes.isEmpty() &&
        !suggestion.needHumanReview &&
        !canApplyAiSuggestion(suggestion) &&
        !hasStructuredSuggestion
    return !pureOk && (
        !suggestion.status.equals("ok", ignoreCase = true) ||
            suggestion.needHumanReview ||
            canApplyAiSuggestion(suggestion) ||
            suggestion.issueTypes.isNotEmpty() ||
            hasStructuredSuggestion
        )
}

internal fun mergeAiReviewSuggestions(
    current: List<AiReviewSuggestion>,
    incoming: List<AiReviewSuggestion>,
    processedQuestions: List<Question>
): List<AiReviewSuggestion> {
    val processedIds = processedQuestions.map { it.id }.toSet()
    val kept = current.filterNot { it.questionId in processedIds }
    return kept + incoming.filter(::isActionableAiSuggestion)
}

internal fun aiSuggestionApplySummary(suggestion: AiReviewSuggestion): String {
    val parts = mutableListOf<String>()
    suggestion.suggestedType?.let { parts += "题型→${suggestedTypeLabel(it)}" }
    if (suggestion.suggestedAnswer.isNotEmpty()) parts += "答案→${suggestion.suggestedAnswer.joinToString("")}"
    if (suggestion.suggestedQuestion != null) parts += "题干"
    if (suggestion.suggestedOptions.isNotEmpty()) parts += "选项 ${suggestion.suggestedOptions.size} 项"
    if (suggestion.suggestedAnalysis != null) parts += "解析"
    return parts.joinToString("、")
}

internal fun suggestedTypeLabel(type: String): String = when (type.lowercase()) {
    "single" -> "单选题"
    "multiple" -> "多选题"
    "judge" -> "判断题"
    "blank" -> "填空题"
    "short" -> "简答题"
    else -> type
}

internal fun applyAiReviewSuggestion(question: Question, suggestion: AiReviewSuggestion): Question {
    // 复合题必须逐空校验，普通单题 AI 建议不能覆盖其答案结构。
    if (question.type == QuestionType.CLOZE) return question
    var next = question
    suggestion.suggestedType?.let { typeText ->
        suggestedQuestionType(typeText)?.let { targetType ->
            next = importNormalizeAfterTypeChange(next, targetType)
        }
    }
    suggestion.suggestedQuestion?.let { suggestedQuestion ->
        next = next.copy(question = suggestedQuestion)
    }
    if (suggestion.suggestedOptions.isNotEmpty() &&
        next.options.none { com.yiqiu.shirohaquiz.importer.model.OptionPictures.has(it.text) }) {
        next = next.copy(options = suggestion.suggestedOptions)
    } else if (next.type == QuestionType.JUDGE && next.options.isEmpty()) {
        next = next.copy(options = importDefaultJudgeOptions())
    }
    if (suggestion.suggestedAnswer.isNotEmpty()) {
        next = next.copy(
            answer = normalizeSuggestedAnswer(suggestion.suggestedAnswer, next.type),
            blankAnswers = emptyList()
        )
    }
    suggestion.suggestedAnalysis?.let { suggestedAnalysis ->
        next = next.copy(analysis = suggestedAnalysis)
    }
    return AiImageMarkerGuard.preserveQuestionMarkers(question, next)
}

internal fun suggestedQuestionType(type: String): QuestionType? = when (type.trim().lowercase()) {
    "single", "单选", "单选题" -> QuestionType.SINGLE
    "multiple", "multi", "多选", "多选题" -> QuestionType.MULTIPLE
    "judge", "true_false", "判断", "判断题" -> QuestionType.JUDGE
    "blank", "填空", "填空题" -> QuestionType.BLANK
    "short", "essay", "简答", "简答题" -> QuestionType.SHORT
    else -> null
}

internal fun normalizeSuggestedAnswer(answer: List<String>, type: QuestionType): List<String> {
    val normalized = answer
        .flatMap { item -> item.split(',', '，', '、', '/', ' ') }
        .map { it.trim().uppercase() }
        .filter { it.isNotBlank() }
    return when (type) {
        QuestionType.SINGLE -> normalized.take(1)
        QuestionType.JUDGE -> normalized.map { value ->
            when (value) {
                "正确", "对", "TRUE", "T" -> "A"
                "错误", "错", "FALSE", "F" -> "B"
                else -> value.take(1)
            }
        }.take(1)
        QuestionType.MULTIPLE -> normalized.distinct().sorted()
        else -> normalized
    }
}

internal fun analysisTargetQuestions(
    questions: List<Question>,
    anomalyQuestions: List<Question>,
    onlyAnomaly: Boolean
): List<Question> {
    val source = if (onlyAnomaly) anomalyQuestions else questions
    return source.filter(::shouldApplyAiAnalysis)
}

internal fun shouldApplyAiAnalysis(question: Question): Boolean {
    val clean = question.analysis.trim()
    val textWithoutImages = QuestionImageMarker.removeAll(clean).trim()
    val missingOrShortAnalysis = textWithoutImages.isBlank() ||
        textWithoutImages.length < 20 ||
        textWithoutImages == "无" ||
        textWithoutImages == "暂无解析"
    val subjectiveMissingAnswer = question.type == QuestionType.SHORT && question.answer.isEmpty() && question.options.isEmpty()
    return missingOrShortAnalysis || subjectiveMissingAnswer
}

internal fun applyAiAnalysisSuggestion(question: Question, generatedAnalysis: String): Question {
    val clean = generatedAnalysis.trim()
    if (clean.isBlank()) return question
    val preservedAnalysis = AiImageMarkerGuard.preserveFieldMarkers(question.analysis, clean)
    return if (question.type == QuestionType.SHORT && question.answer.isEmpty() && question.options.isEmpty()) {
        question.copy(
            answer = listOf(clean),
            analysis = preservedAnalysis
        )
    } else {
        question.copy(analysis = preservedAnalysis)
    }
}



internal fun duplicateQuestionNumberWarnings(questions: List<Question>): List<ImportWarning> {
    val duplicateGroups = questions
        .filter { it.number.trim().isNotBlank() }
        .groupBy { duplicateQuestionNumberScopeKey(it) }
        .filterValues { it.size > 1 }
    return duplicateGroups.values.flatten().map { question ->
        ImportWarning(
            level = WarningLevel.WARNING,
            questionNumber = question.number,
            message = "同一分区/题型内题号重复：建议人工确认。导入预览已按内部题目ID区分，避免仅按题号混淆。；$IMPORT_WARNING_ID_MARKER${question.id}"
        )
    }
}

internal fun duplicateQuestionNumberScopeKey(question: Question): String {
    return listOf(
        normalizeQuestionCategoryScope(question.category),
        question.type.name,
        normalizeQuestionNumber(question.number)
    ).joinToString("|")
}

internal fun normalizeQuestionCategoryScope(category: String): String {
    return category.trim().replace(Regex("""\s+"""), " ")
}

internal fun normalizeQuestionNumber(number: String): String {
    val clean = number.trim()
    val trimmedZero = clean.trimStart('0')
    return trimmedZero.ifBlank { clean }
}

internal enum class ReviewFilter {
    ALL,
    ANOMALY,
    NO_ANSWER,
    MISSING_ANALYSIS,
    IMAGE,
    IMAGE_ISSUE,
    HARD_ERROR,
    AI_REVIEWED,
    AI_SUGGESTION,
    AI_APPLICABLE,
    AI_NEED_REVIEW,
    AI_HARD_ERROR,
    AI_ANALYZED
}

internal fun reviewFilterFromName(name: String): ReviewFilter {
    return runCatching { ReviewFilter.valueOf(name) }.getOrDefault(ReviewFilter.ALL)
}

internal fun reviewFilterLabel(filter: ReviewFilter): String = when (filter) {
    ReviewFilter.ALL -> "全部"
    ReviewFilter.ANOMALY -> "仅异常"
    ReviewFilter.NO_ANSWER -> "仅无答案"
    ReviewFilter.MISSING_ANALYSIS -> "缺/短解析"
    ReviewFilter.IMAGE -> "仅图片题"
    ReviewFilter.IMAGE_ISSUE -> "图片异常"
    ReviewFilter.HARD_ERROR -> "仅硬错误"
    ReviewFilter.AI_REVIEWED -> "AI已核对"
    ReviewFilter.AI_SUGGESTION -> "仅AI建议"
    ReviewFilter.AI_APPLICABLE -> "仅可采纳"
    ReviewFilter.AI_NEED_REVIEW -> "仅需确认"
    ReviewFilter.AI_HARD_ERROR -> "AI硬错误"
    ReviewFilter.AI_ANALYZED -> "AI已补解析"
}

internal fun reviewFilterCount(
    questions: List<Question>,
    warnings: List<ImportWarning>,
    aiSuggestions: List<AiReviewSuggestion> = emptyList(),
    aiReviewedQuestionIds: List<String> = emptyList(),
    aiAnalyzedQuestionIds: List<String> = emptyList(),
    aiAnalysisAppliedQuestionIds: List<String> = emptyList(),
    filter: ReviewFilter
): Int {
    if (filter == ReviewFilter.ALL) return questions.size
    return questions.indices.count { index ->
        val question = questions[index]
        questionMatchesFilter(
            question = question,
            warnings = warningsForQuestion(question, warnings),
            filter = filter,
            aiSuggestions = aiSuggestionsForQuestion(question, aiSuggestions),
            aiReviewedQuestionIds = aiReviewedQuestionIds,
            aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
            aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds
        )
    }
}

internal fun firstMatchingQuestionIndex(
    questions: List<Question>,
    warnings: List<ImportWarning>,
    aiSuggestions: List<AiReviewSuggestion> = emptyList(),
    aiReviewedQuestionIds: List<String> = emptyList(),
    aiAnalyzedQuestionIds: List<String> = emptyList(),
    aiAnalysisAppliedQuestionIds: List<String> = emptyList(),
    filter: ReviewFilter
): Int? {
    if (filter == ReviewFilter.ALL) return questions.indices.firstOrNull()
    return questions.indices.firstOrNull { index ->
        val question = questions[index]
        questionMatchesFilter(
            question = question,
            warnings = warningsForQuestion(question, warnings),
            filter = filter,
            aiSuggestions = aiSuggestionsForQuestion(question, aiSuggestions),
            aiReviewedQuestionIds = aiReviewedQuestionIds,
            aiAnalyzedQuestionIds = aiAnalyzedQuestionIds,
            aiAnalysisAppliedQuestionIds = aiAnalysisAppliedQuestionIds
        )
    }
}

internal fun warningsForQuestion(question: Question, warnings: List<ImportWarning>): List<ImportWarning> {
    return dedupeImportWarnings(
        warnings.filter { warning ->
            warningBelongsToQuestion(warning, question)
        }
    )
}

internal fun questionMatchesFilter(
    question: Question,
    warnings: List<ImportWarning>,
    filter: ReviewFilter,
    aiSuggestions: List<AiReviewSuggestion> = emptyList(),
    aiReviewedQuestionIds: List<String> = emptyList(),
    aiAnalyzedQuestionIds: List<String> = emptyList(),
    aiAnalysisAppliedQuestionIds: List<String> = emptyList()
): Boolean {
    return when (filter) {
        ReviewFilter.ALL -> true
        ReviewFilter.ANOMALY -> hasReviewAnomaly(question, warnings)
        ReviewFilter.NO_ANSWER -> question.answer.isEmpty()
        ReviewFilter.MISSING_ANALYSIS -> shouldApplyAiAnalysis(question)
        ReviewFilter.IMAGE -> ImportImageReviewSupport.isImageQuestion(question)
        ReviewFilter.IMAGE_ISSUE -> ImportValidator.hasImageIssue(question)
        ReviewFilter.HARD_ERROR -> hasHardReviewError(question, warnings)
        ReviewFilter.AI_REVIEWED -> question.id in aiReviewedQuestionIds.toSet()
        ReviewFilter.AI_SUGGESTION -> aiSuggestions.any(::isActionableAiSuggestion)
        ReviewFilter.AI_APPLICABLE -> aiSuggestions.any(::canApplyAiSuggestion)
        ReviewFilter.AI_NEED_REVIEW -> aiSuggestions.any(::isNeedHumanReviewAiSuggestion)
        ReviewFilter.AI_HARD_ERROR -> aiSuggestions.any(::isHardErrorAiSuggestion)
        ReviewFilter.AI_ANALYZED -> question.id in aiAnalysisAppliedQuestionIds.toSet()
    }
}

internal fun hasReviewAnomaly(question: Question, warnings: List<ImportWarning>): Boolean {
    return hasSoftReviewWarning(question, warnings) || hasHardReviewError(question, warnings)
}

internal fun hasSoftReviewWarning(question: Question, warnings: List<ImportWarning>): Boolean {
    val hasWarning = warnings.any { it.level == WarningLevel.WARNING }
    val choiceType = question.type in listOf(QuestionType.SINGLE, QuestionType.MULTIPLE)
    val optionCountWarning = choiceType && question.options.size == 1
    return hasWarning || question.answer.isEmpty() || optionCountWarning
}

internal fun hasHardReviewError(question: Question, warnings: List<ImportWarning>): Boolean {
    if (warnings.any { it.level == WarningLevel.ERROR }) return true
    if (question.question.isBlank()) return true
    val choiceType = question.type in listOf(QuestionType.SINGLE, QuestionType.MULTIPLE)
    if (choiceType && question.options.isEmpty()) return true
    if (question.type == QuestionType.SINGLE && question.answer.size > 1) return true
    if (choiceType && question.answer.isNotEmpty()) {
        val optionKeys = question.options.map { it.key.uppercase() }.toSet()
        if (optionKeys.isNotEmpty() && question.answer.any { it.uppercase() !in optionKeys }) return true
    }
    if (question.type == QuestionType.JUDGE && question.answer.isNotEmpty()) {
        val allowed = setOf("A", "B", "正确", "错误", "对", "错")
        if (question.answer.any { it.uppercase() !in allowed }) return true
    }
    return false
}

internal fun importPreviousIndexInList(indices: List<Int>, currentIndex: Int): Int? {
    if (indices.isEmpty()) return null
    return indices.lastOrNull { it < currentIndex } ?: indices.lastOrNull()
}

internal fun importNextIndexInList(indices: List<Int>, currentIndex: Int): Int? {
    if (indices.isEmpty()) return null
    return indices.firstOrNull { it > currentIndex } ?: indices.firstOrNull()
}


internal fun importNormalizeAfterTypeChange(question: Question, type: QuestionType): Question {
    return when (type) {
        QuestionType.JUDGE -> question.copy(
            type = type,
            options = if (question.options.isEmpty()) importDefaultJudgeOptions() else question.options,
            answer = importNormalizeJudgeAnswer(question.answer),
            blankAnswers = emptyList(),
            clozeItems = emptyList()
        )
        QuestionType.SINGLE,
        QuestionType.MULTIPLE -> question.copy(type = type, blankAnswers = emptyList(), clozeItems = emptyList())
        QuestionType.CLOZE -> question.copy(type = type, options = emptyList(), blankAnswers = emptyList())
        QuestionType.BLANK -> question.copy(type = type, clozeItems = emptyList())
        QuestionType.SHORT -> question.copy(type = type, blankAnswers = emptyList(), clozeItems = emptyList())
    }
}

internal fun importNormalizeJudgeAnswer(answer: List<String>): List<String> {
    if (answer.isEmpty()) return emptyList()
    return answer.mapNotNull { value ->
        when (value.trim().uppercase()) {
            "A", "正确", "对", "是", "TRUE", "T", "√", "✓", "✔", "✅", "☑" -> "A"
            "B", "错误", "错", "否", "FALSE", "F", "×", "X", "✘", "✖", "❌", "❎" -> "B"
            else -> value.trim().takeIf { it.isNotBlank() }
        }
    }
}

internal fun importDefaultJudgeOptions(): List<Option> = listOf(
    Option("A", "正确"),
    Option("B", "错误")
)

internal fun importNextOptionKey(options: List<Option>): String {
    val used = options.map { it.key.uppercase() }.toSet()
    return ('A'..'H').firstOrNull { it.toString() !in used }?.toString() ?: "${options.size + 1}"
}

internal fun importParseReviewAnswer(text: String, type: QuestionType): List<String> {
    val clean = if (type == QuestionType.SHORT) normalizeMultilineEditorText(text) else text.trim()
    if (clean.isBlank()) return emptyList()

    if (type == QuestionType.BLANK || type == QuestionType.SHORT) return listOf(clean)

    if (type == QuestionType.JUDGE) {
        importNormalizeJudgeAnswer(listOf(clean)).takeIf { it.isNotEmpty() }?.let { return it }
    }

    val compactLetters = clean.uppercase().replace(Regex("[\\s,，、/／;；]+"), "")
    if (compactLetters.matches(Regex("^[A-H]{1,8}$"))) {
        return compactLetters.map { it.toString() }.distinct()
    }

    return clean
        .replace("，", ",")
        .replace("、", ",")
        .replace("/", ",")
        .replace("／", ",")
        .replace("；", ",")
        .replace(";", ",")
        .split(Regex("[\\s,]+"))
        .map { token -> token.trim() }
        .filter { it.isNotBlank() }
        .flatMap { token ->
            if (token.uppercase().matches(Regex("^[A-H]{2,8}$"))) {
                token.uppercase().map { it.toString() }
            } else {
                importNormalizeJudgeAnswer(listOf(token)).ifEmpty { listOf(token.uppercase()) }
            }
        }
        .distinct()
}

internal fun normalizeMultilineEditorText(value: String): String {
    val normalized = value.replace("\r\n", "\n").replace('\r', '\n')
    if ('\n' !in normalized && '\t' !in normalized && "```" !in normalized) return normalized.trim()
    val rows = normalized.split('\n').toMutableList()
    while (rows.isNotEmpty() && rows.first().isBlank()) rows.removeAt(0)
    while (rows.isNotEmpty() && rows.last().isBlank()) rows.removeAt(rows.lastIndex)
    return rows.joinToString("\n")
}

internal fun importAnswerInputText(question: Question): String {
    if (question.type == QuestionType.JUDGE && question.answer.size == 1) {
        return when (question.answer.first().trim().uppercase()) {
            "A", "正确", "对", "是", "TRUE", "T", "√", "✓", "✔", "✅", "☑" -> "正确"
            "B", "错误", "错", "否", "FALSE", "F", "×", "X", "✘", "✖", "❌", "❎" -> "错误"
            else -> question.answer.first()
        }
    }
    return question.answer.joinToString(if (question.type == QuestionType.SHORT) "\n\n" else ",")
}

internal fun importAnswerDisplayText(question: Question): String {
    if (question.type == QuestionType.CLOZE) return ClozeSupport.answerSummary(question)
    if (MultiBlankSupport.hasStructuredAnswers(question)) {
        return MultiBlankSupport.expectedAnswerText(question.blankAnswers)
    }
    val value = importAnswerInputText(question)
    return value.ifBlank { "未识别答案" }
}

internal fun importTypeLabel(type: QuestionType): String = when (type) {
    QuestionType.SINGLE -> "单选题"
    QuestionType.MULTIPLE -> "多选题"
    QuestionType.JUDGE -> "判断题"
    QuestionType.CLOZE -> "完形填空"
    QuestionType.BLANK -> "填空题"
    QuestionType.SHORT -> "简答题"
}

internal fun queryFileName(context: Context, uri: Uri): String {
    val cursor = context.contentResolver.query(uri, null, null, null, null)
    cursor?.use {
        val index = it.getColumnIndex("_display_name")
        if (index >= 0 && it.moveToFirst()) {
            return it.getString(index) ?: "未命名文件"
        }
    }
    return uri.lastPathSegment ?: "未命名文件"
}

internal data class ImportFileSizeCheck(
    val warnMessage: String? = null,
    val blockMessage: String? = null
)

internal fun checkImportFileSize(context: Context, uri: Uri, fileName: String): ImportFileSizeCheck {
    val size = queryFileSize(context, uri) ?: return ImportFileSizeCheck()
    return when {
        size > IMPORT_FILE_BLOCK_BYTES -> ImportFileSizeCheck(
            blockMessage = "文件过大：$fileName（约 ${formatFileSize(size)}）。建议先压缩图片、拆分题库，或改用标准文本/Excel/JSON 导入。"
        )
        size > IMPORT_FILE_WARN_BYTES -> ImportFileSizeCheck(
            warnMessage = "文件较大：$fileName（约 ${formatFileSize(size)}），含大图或复杂 Word 内容时可能读取较慢。"
        )
        else -> ImportFileSizeCheck()
    }
}

private fun queryFileSize(context: Context, uri: Uri): Long? {
    val cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
    cursor?.use {
        val index = it.getColumnIndex(OpenableColumns.SIZE)
        if (index >= 0 && it.moveToFirst()) {
            val size = it.getLong(index)
            if (size > 0) return size
        }
    }
    return null
}

internal fun formatFileSize(bytes: Long): String {
    val mb = bytes.toDouble() / 1024.0 / 1024.0
    return if (mb >= 10) {
        "${mb.roundToInt()} MB"
    } else {
        String.format(Locale.ROOT, "%.1f MB", mb)
    }
}

internal fun readPlainImport(context: Context, uri: Uri, name: String): String? {
    val extension = name.substringAfterLast('.').lowercase()
    if (extension !in setOf("txt", "json", "csv", "md")) return null
    return readImportText(extension == "json") {
        requireNotNull(context.contentResolver.openInputStream(uri)) { "无法打开文件，请重新选择。" }
    }
}

internal fun readImportedContent(
    context: Context,
    uri: Uri,
    fileName: String,
    markerPrefix: String = "img"
): QuestionImportAssetExtractor.DecodeResult {
    readPlainImport(context, uri, fileName)?.let { return QuestionImportAssetExtractor.DecodeResult.Success(QuestionImportAssetExtractor.ImportedContent(it)) }
    val bytes = context.contentResolver.openInputStream(uri)?.use { LimitedImportStream(it).readBytes() }
        ?: return QuestionImportAssetExtractor.DecodeResult.Failure("文件无法读取，请确认文件仍可访问。")
    return QuestionImportAssetExtractor.decodeDetailed(context, bytes, fileName, markerPrefix)
}

internal fun readImportedText(context: Context, uri: Uri, fileName: String): TextImportDecoder.DecodeResult {
    readPlainImport(context, uri, fileName)?.let { return TextImportDecoder.DecodeResult.Success(it) }
    val bytes = context.contentResolver.openInputStream(uri)?.use { LimitedImportStream(it).readBytes() }
        ?: return TextImportDecoder.DecodeResult.Failure("文件无法读取，请确认文件仍可访问。")
    return TextImportDecoder.decodeDetailed(bytes, fileName)
}


internal fun sampleAnswerText(): String = """
1. A
2. AB
3. 对
""".trimIndent()

