package com.yiqiu.shirohaquiz.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.ui.text.InlineCodeKind
import com.yiqiu.shirohaquiz.ui.text.InlineBlankSupport
import com.yiqiu.shirohaquiz.ui.text.JavaCodeFormatter
import com.yiqiu.shirohaquiz.ui.text.LatexSegmenter
import com.yiqiu.shirohaquiz.ui.text.QuestionImageProtocol
import com.yiqiu.shirohaquiz.ui.text.RichTextSegment
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors

/**
 * 支持代码块展示的富文本组件。
 *
 * - 显式 ```java ... ``` 围栏始终渲染为独立代码卡片（代码底色框、等宽字体、语法高亮、复制按钮）。
 * - 当 [QuizRepository.codeBlockAutoFormatEnabled] 开启时，自动识别拍平混排在题干中的 Java 代码并重新缩进排版。
 * - [inOption] 为 true 时（选择题选项内），代码使用透明背景 + 等宽字体，保留选项卡片本身的对错/选中状态底色。
 * - 没有代码片段的文本完全回退给原有 MathText，保持数学公式与纯文本渲染零变化。
 *
 * 解析与问 AI 内容请使用 [AnalysisRichText]：那里不会把说明文字自动排版成代码卡片。
 */
@Composable
fun CodeRichText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    inOption: Boolean = false,
    inlineBlank: InlineBlankUiState? = null,
    imageSlots: Map<String, String> = emptyMap(),
    imageContent: (@Composable (String) -> Unit)? = null
) {
    val autoDetect = QuizRepository.codeBlockAutoFormatEnabled
    val segments = remember(text, autoDetect, inlineBlank?.plan) {
        inlineBlank?.plan?.segments ?: JavaCodeFormatter.splitSegments(text, autoDetect)
    }
    val hasCode = remember(segments) { segments.any { it is RichTextSegment.Code } }

    if (!hasCode && inlineBlank == null && (imageSlots.isEmpty() || imageContent == null)) {
        MathText(
            text = text,
            modifier = modifier,
            style = style,
            color = color,
            fontWeight = fontWeight,
            maxLines = maxLines
        )
        return
    }

    val isDark = ShirohaColors.isDarkMode
    // 读取 MaterialTheme 颜色以保证主题切换时高亮颜色随之刷新
    val themeSurface = MaterialTheme.colorScheme.surface
    val resolvedColor = color.takeOrElse {
        style.color.takeOrElse { LocalContentColor.current }
    }
    val focusRequesters = if (inlineBlank != null) {
        remember(inlineBlank.questionId, inlineBlank.plan.expectedCount) {
            List(inlineBlank.plan.expectedCount) { FocusRequester() }
        }
    } else {
        emptyList()
    }
    val localTexts = if (inlineBlank != null) {
        remember(inlineBlank.questionId) { mutableStateMapOf<Int, String>() }
    } else {
        null
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (inOption) 4.dp else 8.dp)
    ) {
        for (segment in segments) {
            when (segment) {
                is RichTextSegment.Prose -> {
                    if (imageSlots.isNotEmpty() && imageContent != null) {
                        ProseWithInlineImages(
                            text = segment.text,
                            imageSlots = imageSlots,
                            imageContent = imageContent,
                            inlineBlank = inlineBlank,
                            localTexts = localTexts,
                            focusRequesters = focusRequesters,
                            style = style,
                            color = color,
                            resolvedColor = resolvedColor,
                            fontWeight = fontWeight,
                            maxLines = maxLines,
                            isDark = isDark
                        )
                    } else if (inlineBlank != null && localTexts != null && InlineBlankSupport.sentinelRegex.containsMatchIn(segment.text)) {
                        InlineBlankProseText(
                            text = segment.text,
                            state = inlineBlank,
                            localTexts = localTexts,
                            focusRequesters = focusRequesters,
                            style = style,
                            color = resolvedColor,
                            fontWeight = fontWeight,
                            isDark = isDark
                        )
                    } else {
                        MathText(
                            text = segment.text,
                            modifier = Modifier.fillMaxWidth(),
                            style = style,
                            color = color,
                            fontWeight = fontWeight,
                            maxLines = maxLines
                        )
                    }
                }
                is RichTextSegment.Code -> {
                    val baseTextColor = if (inOption) resolvedColor else defaultCodeTextColor(isDark)
                    val configuredCodeSp = QuizRepository.codeFontSizeSp()
                    if (inOption) {
                        val highlighted = remember(segment.code, isDark, baseTextColor, themeSurface) {
                            highlightJavaCode(segment.code, baseTextColor, isDark)
                        }
                        Text(
                            text = highlighted,
                            modifier = Modifier.fillMaxWidth(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = configuredCodeSp.sp,
                            lineHeight = (configuredCodeSp * 1.42f).sp,
                            color = baseTextColor,
                            textAlign = TextAlign.Start
                        )
                    } else {
                        CodeBlockCard(
                            code = segment.code,
                            language = segment.language,
                            isDark = isDark,
                            themeSurface = themeSurface,
                            configuredCodeSp = configuredCodeSp,
                            inlineBlank = inlineBlank,
                            localTexts = localTexts,
                            focusRequesters = focusRequesters
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProseWithInlineImages(
    text: String,
    imageSlots: Map<String, String>,
    imageContent: @Composable (String) -> Unit,
    inlineBlank: InlineBlankUiState?,
    localTexts: MutableMap<Int, String>?,
    focusRequesters: List<FocusRequester>,
    style: TextStyle,
    color: Color,
    resolvedColor: Color,
    fontWeight: FontWeight?,
    maxLines: Int,
    isDark: Boolean
) {
    val hits = QuestionImageProtocol.sentinelRegex.findAll(text).toList()
    if (hits.isEmpty()) {
        PlainProseSegment(
            text = text,
            inlineBlank = inlineBlank,
            localTexts = localTexts,
            focusRequesters = focusRequesters,
            style = style,
            color = color,
            resolvedColor = resolvedColor,
            fontWeight = fontWeight,
            maxLines = maxLines,
            isDark = isDark
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var cursor = 0
        for (hit in hits) {
            if (hit.range.first > cursor) {
                PlainProseSegment(
                    text = text.substring(cursor, hit.range.first).trimEnd(),
                    inlineBlank = inlineBlank,
                    localTexts = localTexts,
                    focusRequesters = focusRequesters,
                    style = style,
                    color = color,
                    resolvedColor = resolvedColor,
                    fontWeight = fontWeight,
                    maxLines = maxLines,
                    isDark = isDark
                )
            }
            val markerId = imageSlots[hit.value]
            if (!markerId.isNullOrBlank()) imageContent(markerId)
            cursor = hit.range.last + 1
        }
        if (cursor < text.length) {
            PlainProseSegment(
                text = text.substring(cursor).trimStart(),
                inlineBlank = inlineBlank,
                localTexts = localTexts,
                focusRequesters = focusRequesters,
                style = style,
                color = color,
                resolvedColor = resolvedColor,
                fontWeight = fontWeight,
                maxLines = maxLines,
                isDark = isDark
            )
        }
    }
}

@Composable
private fun PlainProseSegment(
    text: String,
    inlineBlank: InlineBlankUiState?,
    localTexts: MutableMap<Int, String>?,
    focusRequesters: List<FocusRequester>,
    style: TextStyle,
    color: Color,
    resolvedColor: Color,
    fontWeight: FontWeight?,
    maxLines: Int,
    isDark: Boolean
) {
    if (text.isBlank()) return
    if (inlineBlank != null && localTexts != null && InlineBlankSupport.sentinelRegex.containsMatchIn(text)) {
        InlineBlankProseText(
            text = text,
            state = inlineBlank,
            localTexts = localTexts,
            focusRequesters = focusRequesters,
            style = style,
            color = resolvedColor,
            fontWeight = fontWeight,
            isDark = isDark
        )
    } else {
        MathText(
            text = text,
            modifier = Modifier.fillMaxWidth(),
            style = style,
            color = color,
            fontWeight = fontWeight,
            maxLines = maxLines
        )
    }
}

@Composable
private fun InlineBlankProseText(
    text: String,
    state: InlineBlankUiState,
    localTexts: MutableMap<Int, String>,
    focusRequesters: List<FocusRequester>,
    style: TextStyle,
    color: Color,
    fontWeight: FontWeight?,
    isDark: Boolean
) {
    val density = LocalDensity.current
    val resolvedStyle = remember(style, color, fontWeight) {
        val baseLineHeight = if (style.lineHeight.isSpecified && style.fontSize.isSpecified) {
            maxOf(style.lineHeight.value, style.fontSize.value * 1.65f).sp
        } else if (style.fontSize.isSpecified) {
            (style.fontSize.value * 1.65f).sp
        } else {
            style.lineHeight
        }
        style.copy(
            color = color,
            fontWeight = fontWeight ?: style.fontWeight,
            lineHeight = baseLineHeight
        )
    }
    val annotatedResult = remember(text, state.plan.expectedCount) {
        buildInlineBlankAnnotatedString(AnnotatedString(text), state.plan.expectedCount)
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val availableWidthPx = if (constraints.hasBoundedWidth) {
            with(density) { maxWidth.roundToPx() }
        } else {
            0
        }
        val bundle = rememberInlineBlankContents(
            state = state,
            blankIndices = annotatedResult.blankIndices,
            placeholderRanges = annotatedResult.placeholderRanges,
            localTexts = localTexts,
            focusRequesters = focusRequesters,
            textStyle = resolvedStyle,
            inCodeBlock = false,
            isDark = isDark,
            availableWidthPx = availableWidthPx,
            horizontalScrollActive = false
        )
        Text(
            text = annotatedResult.text,
            inlineContent = bundle.contentMap,
            modifier = Modifier.fillMaxWidth(),
            style = resolvedStyle,
            color = color,
            fontWeight = fontWeight
        )
    }
}

/**
 * 解析 / AI 回答专用富文本：
 * - 不再自动识别或重排代码，也不生成带头部栏、横滑切换、折叠条的代码卡片；
 * - 普通文本保持原有排版（含 LaTeX 公式渲染），仅在原文上给 Java 关键字、字符串、注释等着色；
 * - 显式 ``` / ~~~ 围栏会去掉围栏标记，按原始空白渲染为轻量高亮代码块（不重缩进、不折叠）。
 * - 「代码块智能排版」关闭时整体回退为普通 MathText。
 */
@Composable
internal fun AnalysisRichText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null
) {
    if (!QuizRepository.codeBlockAutoFormatEnabled) {
        MathText(
            text = text,
            modifier = modifier,
            style = style,
            color = color,
            fontWeight = fontWeight
        )
        return
    }
    val segments = remember(text) { JavaCodeFormatter.splitAnalysisSegments(text) }
    if (segments.isEmpty()) return
    val hasCodeBlock = segments.any { it is RichTextSegment.Code }
    val isDark = ShirohaColors.isDarkMode
    val themeSurface = MaterialTheme.colorScheme.surface
    val configuredCodeSp = QuizRepository.codeFontSizeSp()

    if (!hasCodeBlock) {
        AnalysisProseText(
            text = segments.joinToString("\n") { (it as RichTextSegment.Prose).text },
            modifier = modifier,
            style = style,
            color = color,
            fontWeight = fontWeight,
            isDark = isDark
        )
        return
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (segment in segments) {
            when (segment) {
                is RichTextSegment.Prose -> AnalysisProseText(
                    text = segment.text,
                    modifier = Modifier.fillMaxWidth(),
                    style = style,
                    color = color,
                    fontWeight = fontWeight,
                    isDark = isDark
                )
                is RichTextSegment.Code -> AnalysisCodeBlock(
                    code = segment.code,
                    isDark = isDark,
                    themeSurface = themeSurface,
                    configuredCodeSp = configuredCodeSp
                )
            }
        }
    }
}

/** 解析中的普通文本：有公式时仍走 MathText，无公式时做原位语法着色。 */
@Composable
private fun AnalysisProseText(
    text: String,
    modifier: Modifier,
    style: TextStyle,
    color: Color,
    fontWeight: FontWeight?,
    isDark: Boolean
) {
    // 含公式（$...$ 等）或未加定界符的常见 LaTeX 命令时，继续交给 MathText 排版，避免公式退化
    if (remember(text) { LatexSegmenter.containsMath(text) || BARE_LATEX_HINT_RE.containsMatchIn(text) }) {
        MathText(
            text = text,
            modifier = modifier,
            style = style,
            color = color,
            fontWeight = fontWeight
        )
        return
    }
    val highlighted = remember(text, isDark) { highlightInlineCode(text, isDark) }
    Text(
        text = highlighted,
        modifier = modifier,
        style = style,
        color = color,
        fontWeight = fontWeight
    )
}

/**
 * 解析中显式围栏代码的轻量展示：只做语法高亮与复制。
 * 不重排、不折叠、不提供横滑切换，原文空白与换行原样保留。
 */
@Composable
private fun AnalysisCodeBlock(
    code: String,
    isDark: Boolean,
    themeSurface: Color,
    configuredCodeSp: Int
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val cardBg = if (isDark) Color(0xFF2B2B2B) else Color(0xFFF4F6FA)
    val cardBorder = if (isDark) Color(0xFF3C3F41) else Color(0xFFDEE4F0)
    val mutedText = if (isDark) Color(0xFF8C8F96) else Color(0xFF6E7781)
    val codeSp = configuredCodeSp.toFloat().coerceIn(10f, 26f)
    val highlighted = remember(code, isDark, themeSurface) {
        highlightJavaCode(code, defaultCodeTextColor(isDark), isDark)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        Toast.makeText(context, "代码已复制", Toast.LENGTH_SHORT).show()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "复制",
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedText
                    )
                }
            }
            Text(
                text = highlighted,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                fontFamily = FontFamily.Monospace,
                fontSize = codeSp.sp,
                lineHeight = (codeSp * 1.48f).sp,
                color = defaultCodeTextColor(isDark),
                textAlign = TextAlign.Start
            )
        }
    }
}

/** 在原文上原位着色，不增删任何字符（保证解析排版与题库原文一致）。 */
private fun highlightInlineCode(text: String, isDark: Boolean): AnnotatedString {
    val spans = JavaCodeFormatter.findInlineCodeHighlights(text)
    if (spans.isEmpty()) return AnnotatedString(text)
    val palette = javaSyntaxPalette(isDark)
    return buildAnnotatedString {
        append(text)
        for (span in spans) {
            val color = when (span.kind) {
                InlineCodeKind.KEYWORD -> palette.keyword
                InlineCodeKind.STRING, InlineCodeKind.CHAR -> palette.string
                InlineCodeKind.COMMENT -> palette.comment
                InlineCodeKind.ANNOTATION -> palette.annotation
            }
            addStyle(
                SpanStyle(
                    color = color,
                    fontWeight = if (span.kind == InlineCodeKind.KEYWORD) FontWeight.Medium else null
                ),
                span.start,
                span.end
            )
        }
    }
}

private const val CODE_COLLAPSE_LINE_THRESHOLD = 22
private const val CODE_COLLAPSED_PREVIEW_LINES = 20
private const val CODE_HORIZONTAL_PADDING_DP = 24
private val BARE_LATEX_HINT_RE = Regex(
    """\\(?:frac|sqrt|sum|prod|int|lim|alpha|beta|gamma|delta|theta|lambda|mu|sigma|omega|pi|times|cdot|div|pm|mp|leq|geq|neq|approx|sim|to|rightarrow|leftarrow|infty|left|right|begin|end|text|overline|vec|hat|bar|partial|nabla|ldots|dots)\b|\^\{|_\{"""
)

@Composable
private fun CodeBlockCard(
    code: String,
    language: String,
    isDark: Boolean,
    themeSurface: Color,
    configuredCodeSp: Int,
    inlineBlank: InlineBlankUiState? = null,
    localTexts: MutableMap<Int, String>? = null,
    focusRequesters: List<FocusRequester> = emptyList()
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val cardBg = if (isDark) Color(0xFF2B2B2B) else Color(0xFFF4F6FA)
    val cardBorder = if (isDark) Color(0xFF3C3F41) else Color(0xFFDEE4F0)
    // 折叠条上方的分隔线比卡片描边略深一点，作为整行可点击的提示
    val expandDividerColor = if (isDark) Color(0xFF4A4E52) else Color(0xFFCBD3E1)
    val mutedText = if (isDark) Color(0xFF8C8F96) else Color(0xFF6E7781)
    val accentColor = MaterialTheme.colorScheme.primary
    val codeSp = configuredCodeSp.toFloat().coerceIn(10f, 26f)

    var horizontalMode by remember(code) { mutableStateOf(false) }
    var expanded by remember(code) { mutableStateOf(false) }
    val codeScrollState = rememberScrollState()

    val hasInlineBlanks = remember(code, inlineBlank) {
        inlineBlank != null && localTexts != null && InlineBlankSupport.sentinelRegex.containsMatchIn(code)
    }
    val allLines = remember(code) { code.lines() }
    // 含内联填空的代码块默认完整展开，避免后部题空被折叠隐藏
    val isLongBlock = !hasInlineBlanks && allLines.size > CODE_COLLAPSE_LINE_THRESHOLD
    val displayedCode = remember(code, expanded, isLongBlock) {
        if (isLongBlock && !expanded) allLines.take(CODE_COLLAPSED_PREVIEW_LINES).joinToString("\n") else code
    }
    val highlighted = remember(displayedCode, isDark, themeSurface) {
        highlightJavaCode(displayedCode, defaultCodeTextColor(isDark), isDark)
    }
    val inlineAnnotated = remember(highlighted, hasInlineBlanks, inlineBlank?.plan?.expectedCount) {
        if (hasInlineBlanks && inlineBlank != null) {
            buildInlineBlankAnnotatedString(highlighted, inlineBlank.plan.expectedCount)
        } else {
            null
        }
    }
    val codeTextStyle = remember(codeSp, hasInlineBlanks) {
        TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = codeSp.sp,
            lineHeight = (codeSp * if (hasInlineBlanks) 1.78f else 1.48f).sp
        )
    }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val availableTextWidthPx = if (constraints.hasBoundedWidth) {
                with(density) {
                    (maxWidth - CODE_HORIZONTAL_PADDING_DP.dp).coerceAtLeast(0.dp).roundToPx()
                }
            } else {
                0
            }
            val inlineBundle = if (hasInlineBlanks && inlineBlank != null && localTexts != null && inlineAnnotated != null) {
                rememberInlineBlankContents(
                    state = inlineBlank,
                    blankIndices = inlineAnnotated.blankIndices,
                    placeholderRanges = inlineAnnotated.placeholderRanges,
                    localTexts = localTexts,
                    focusRequesters = focusRequesters,
                    textStyle = codeTextStyle,
                    inCodeBlock = true,
                    isDark = isDark,
                    availableWidthPx = availableTextWidthPx,
                    horizontalScrollActive = horizontalMode
                )
            } else {
                null
            }
            // 只有当前显示出来的代码里确实存在「一行放不下」的长行时，才提供横滑切换
            val widestLineWidthPx = remember(
                highlighted,
                inlineAnnotated,
                inlineBundle,
                codeTextStyle,
                availableTextWidthPx,
                density
            ) {
                if (availableTextWidthPx <= 0) {
                    0
                } else if (inlineAnnotated != null && inlineBundle != null) {
                    textMeasurer.measure(
                        text = inlineAnnotated.text,
                        style = codeTextStyle,
                        softWrap = false,
                        maxLines = Int.MAX_VALUE,
                        placeholders = inlineBundle.measurementPlaceholders
                    ).size.width
                } else {
                    textMeasurer.measure(
                        text = highlighted,
                        style = codeTextStyle,
                        softWrap = false,
                        maxLines = Int.MAX_VALUE
                    ).size.width
                }
            }
            val hasOverflowingLine = availableTextWidthPx > 0 && widestLineWidthPx > availableTextWidthPx + 1
            val horizontalActive = horizontalMode && hasOverflowingLine

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 6.dp, top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = language.ifBlank { "java" }.replaceFirstChar { it.uppercaseChar() } +
                            if (isLongBlock) " · ${allLines.size} 行" else "",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = mutedText
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (hasOverflowingLine) {
                        TextButton(
                            onClick = { horizontalMode = !horizontalMode },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(
                                text = if (horizontalActive) "自动换行" else "横滑查看",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (horizontalActive) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (horizontalActive) accentColor else mutedText
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            val copiedCode = InlineBlankSupport.restorePlaceholdersForCopy(code)
                            clipboard.setText(AnnotatedString(copiedCode))
                            Toast.makeText(context, "代码已复制", Toast.LENGTH_SHORT).show()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(
                            text = "复制",
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedText
                        )
                    }
                }

                val codeText: AnnotatedString = inlineAnnotated?.text ?: highlighted
                val codeInlineContent = inlineBundle?.contentMap ?: emptyMap()

                if (horizontalActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(codeScrollState)
                            .padding(
                                start = 12.dp,
                                end = 12.dp,
                                bottom = if (isLongBlock) 8.dp else 10.dp
                            )
                    ) {
                        Text(
                            text = codeText,
                            inlineContent = codeInlineContent,
                            style = codeTextStyle,
                            color = defaultCodeTextColor(isDark),
                            textAlign = TextAlign.Start,
                            softWrap = false
                        )
                    }
                } else {
                    Text(
                        text = codeText,
                        inlineContent = codeInlineContent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 12.dp,
                                end = 12.dp,
                                bottom = if (isLongBlock) 8.dp else 10.dp
                            ),
                        style = codeTextStyle,
                        color = defaultCodeTextColor(isDark),
                        textAlign = TextAlign.Start
                    )
                }

                if (isLongBlock) {
                    val toggleLabel = if (expanded) "收起代码" else "展开全部（共 ${allLines.size} 行）"
                    // 整条底栏（含上方略深的分隔线）都是点击热区，而不是只有中间的文字按钮
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (expanded) "收起代码" else "展开全部代码"
                            ) { expanded = !expanded }
                            .semantics {
                                stateDescription = if (expanded) "代码已展开" else "代码已折叠，点击展开"
                            }
                    ) {
                        HorizontalDivider(thickness = 1.dp, color = expandDividerColor)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 40.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = toggleLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = accentColor
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun defaultCodeTextColor(isDark: Boolean): Color =
    if (isDark) Color(0xFFA9B7C6) else Color(0xFF1F2328)

/** IDEA 风格配色：浅色为 IntelliJ 经典配色，深色为 Darcula 配色。 */
private data class JavaSyntaxPalette(
    val keyword: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val annotation: Color
)

private fun javaSyntaxPalette(isDark: Boolean): JavaSyntaxPalette = if (isDark) {
    JavaSyntaxPalette(
        keyword = Color(0xFFCC7832),
        string = Color(0xFF6A8759),
        number = Color(0xFF6897BB),
        comment = Color(0xFF808080),
        annotation = Color(0xFFBBB529)
    )
} else {
    JavaSyntaxPalette(
        keyword = Color(0xFF0033B3),
        string = Color(0xFF067D17),
        number = Color(0xFF1750EB),
        comment = Color(0xFF7D8794),
        annotation = Color(0xFF9E880D)
    )
}

/**
 * IDEA 风格语法高亮：浅色采用 IntelliJ 经典蓝关键字/绿字符串，深色采用 Darcula 配色。
 */
internal fun highlightJavaCode(code: String, baseColor: Color, isDark: Boolean): AnnotatedString {
    val palette = javaSyntaxPalette(isDark)
    val keywordColor = palette.keyword
    val stringColor = palette.string
    val numberColor = palette.number
    val commentColor = palette.comment
    val annotationColor = palette.annotation

    return buildAnnotatedString {
        val n = code.length
        var i = 0
        while (i < n) {
            val ch = code[i]
            when {
                ch == '/' && i + 1 < n && code[i + 1] == '/' -> {
                    val start = i
                    var end = code.indexOf('\n', i + 2)
                    if (end < 0) end = n
                    pushStyle(SpanStyle(color = commentColor))
                    append(code.substring(start, end))
                    pop()
                    i = end
                }
                ch == '/' && i + 1 < n && code[i + 1] == '*' -> {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close < 0) n else close + 2
                    pushStyle(SpanStyle(color = commentColor))
                    append(code.substring(i, end))
                    pop()
                    i = end
                }
                ch == '"' || ch == '\'' -> {
                    val quote = ch
                    val start = i
                    var j = i + 1
                    while (j < n) {
                        if (code[j] == '\\') {
                            j += 2
                            continue
                        }
                        if (code[j] == quote) {
                            j++
                            break
                        }
                        j++
                    }
                    j = j.coerceAtMost(n)
                    pushStyle(SpanStyle(color = stringColor))
                    append(code.substring(start, j))
                    pop()
                    i = j
                }
                ch == '@' && i + 1 < n && isIdentStart(code[i + 1]) -> {
                    val start = i
                    var j = i + 2
                    while (j < n && isIdentPart(code[j])) j++
                    pushStyle(SpanStyle(color = annotationColor))
                    append(code.substring(start, j))
                    pop()
                    i = j
                }
                isIdentStart(ch) -> {
                    val start = i
                    var j = i + 1
                    while (j < n && isIdentPart(code[j])) j++
                    val word = code.substring(start, j)
                    if (word in JavaCodeFormatter.KEYWORDS) {
                        pushStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.Medium))
                        append(word)
                        pop()
                    } else {
                        append(word)
                    }
                    i = j
                }
                ch.isDigit() -> {
                    val start = i
                    var j = i + 1
                    while (j < n && (code[j].isLetterOrDigit() || code[j] == '.')) j++
                    pushStyle(SpanStyle(color = numberColor))
                    append(code.substring(start, j))
                    pop()
                    i = j
                }
                else -> {
                    append(ch)
                    i++
                }
            }
        }
    }
}

private fun isIdentStart(ch: Char): Boolean = ch in 'a'..'z' || ch in 'A'..'Z' || ch == '_' || ch == '$'
private fun isIdentPart(ch: Char): Boolean = isIdentStart(ch) || ch.isDigit()
