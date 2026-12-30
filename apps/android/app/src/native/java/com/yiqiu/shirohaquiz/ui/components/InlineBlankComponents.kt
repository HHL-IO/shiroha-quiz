package com.yiqiu.shirohaquiz.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yiqiu.shirohaquiz.ui.text.InlineBlankPlan
import com.yiqiu.shirohaquiz.ui.text.InlineBlankSupport
import com.yiqiu.shirohaquiz.ui.text.InlineBlankVerdict
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class InlineBlankUiState(
    val questionId: String,
    val plan: InlineBlankPlan,
    val values: List<String>,
    val enabled: Boolean,
    val verdicts: List<InlineBlankVerdict>,
    val revealedAnswers: List<String> = emptyList(),
    val onValueChange: (Int, String) -> Unit,
    val onMaskedClick: (() -> Unit)? = null
)

internal fun inlineBlankContentId(index: Int): String = "inline_blank_$index"

internal data class InlineBlankAnnotatedResult(
    val text: AnnotatedString,
    val blankIndices: List<Int>,
    val placeholderRanges: List<IntRange>
)

/**
 * 将带 __SHIROHA_BLANK_i__ 哨兵的 AnnotatedString 替换为 Compose inlineContent 占位符，
 * 同时完整保留哨兵前后原有的语法高亮 SpanStyle 区间。
 */
internal fun buildInlineBlankAnnotatedString(
    source: AnnotatedString,
    totalBlankCount: Int
): InlineBlankAnnotatedResult {
    val raw = source.text
    val matches = InlineBlankSupport.sentinelRegex.findAll(raw).toList()
    if (matches.isEmpty()) {
        return InlineBlankAnnotatedResult(source, emptyList(), emptyList())
    }
    val blankIndices = ArrayList<Int>(matches.size)
    val placeholderRanges = ArrayList<IntRange>(matches.size)

    val out = buildAnnotatedString {
        var cursor = 0
        for (match in matches) {
            val start = match.range.first
            val end = match.range.last + 1
            if (start > cursor) {
                val sliceStart = length
                append(raw.substring(cursor, start))
                for (span in source.spanStyles) {
                    val overlapStart = maxOf(span.start, cursor)
                    val overlapEnd = minOf(span.end, start)
                    if (overlapStart < overlapEnd) {
                        addStyle(
                            style = span.item,
                            start = sliceStart + (overlapStart - cursor),
                            end = sliceStart + (overlapEnd - cursor)
                        )
                    }
                }
            }
            val index = match.groupValues[1].toIntOrNull()
            if (index != null && index in 0 until totalBlankCount) {
                val placeholderStart = length
                val altText = if (totalBlankCount == 1) "[填空]" else "[第${index + 1}空]"
                appendInlineContent(inlineBlankContentId(index), altText)
                placeholderRanges.add(placeholderStart until length)
                blankIndices.add(index)
            } else {
                append(match.value)
            }
            cursor = end
        }
        if (cursor < raw.length) {
            val sliceStart = length
            append(raw.substring(cursor))
            for (span in source.spanStyles) {
                val overlapStart = maxOf(span.start, cursor)
                val overlapEnd = minOf(span.end, raw.length)
                if (overlapStart < overlapEnd) {
                    addStyle(
                        style = span.item,
                        start = sliceStart + (overlapStart - cursor),
                        end = sliceStart + (overlapEnd - cursor)
                    )
                }
            }
        }
    }
    return InlineBlankAnnotatedResult(out, blankIndices, placeholderRanges)
}

internal data class InlineBlankContentBundle(
    val contentMap: Map<String, InlineTextContent>,
    val measurementPlaceholders: List<AnnotatedString.Range<Placeholder>>
)

@Composable
internal fun rememberInlineBlankContents(
    state: InlineBlankUiState,
    blankIndices: List<Int>,
    placeholderRanges: List<IntRange>,
    localTexts: MutableMap<Int, String>,
    focusRequesters: List<FocusRequester>,
    textStyle: TextStyle,
    inCodeBlock: Boolean,
    isDark: Boolean,
    availableWidthPx: Int,
    horizontalScrollActive: Boolean
): InlineBlankContentBundle {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val totalCount = state.plan.expectedCount
    val boxFontSize = remember(textStyle.fontSize, inCodeBlock) {
        val rawSp = if (textStyle.fontSize.isSp) textStyle.fontSize.value else 16f
        if (inCodeBlock) rawSp.coerceIn(11f, 22f).sp else (rawSp * 0.9f).coerceIn(13f, 20f).sp
    }
    val boxTextStyle = remember(boxFontSize, inCodeBlock) {
        TextStyle(
            fontFamily = if (inCodeBlock) FontFamily.Monospace else FontFamily.Default,
            fontSize = boxFontSize,
            lineHeight = (boxFontSize.value * 1.25f).sp,
            fontWeight = FontWeight.Medium
        )
    }

    val contentMap = HashMap<String, InlineTextContent>(blankIndices.size)
    val measurementPlaceholders = ArrayList<AnnotatedString.Range<Placeholder>>(blankIndices.size)

    val heightDp = with(density) { (boxFontSize.toDp() + 14.dp).coerceAtLeast(30.dp) }
    val heightSp = with(density) { heightDp.toSp() }
    val horizontalPadPx = with(density) { 24.dp.toPx() }
    val minEditWidthPx = with(density) { 68.dp.toPx() }
    val minMaskedWidthPx = with(density) { 52.dp.toPx() }
    val maxWidthPx = if (horizontalScrollActive) {
        with(density) { 320.dp.toPx() }
    } else if (availableWidthPx > 0) {
        (availableWidthPx - with(density) { 8.dp.toPx() }).coerceAtLeast(minEditWidthPx)
    } else {
        with(density) { 220.dp.toPx() }
    }

    blankIndices.forEachIndexed { pos, blankIndex ->
        val verdict = state.verdicts.getOrElse(blankIndex) { InlineBlankVerdict.NEUTRAL }
        val externalValue = state.values.getOrNull(blankIndex).orEmpty()
        val liveText = localTexts[blankIndex] ?: externalValue
        val placeholderHint = if (totalCount == 1) "点击填写" else "第${blankIndex + 1}空"
        val displaySample = when (verdict) {
            InlineBlankVerdict.MASKED -> " ? "
            InlineBlankVerdict.REVEALED -> state.revealedAnswers.getOrNull(blankIndex).orEmpty().ifBlank { "未配置" }
            InlineBlankVerdict.CORRECT,
            InlineBlankVerdict.WRONG -> externalValue.ifBlank { "未填" }
            InlineBlankVerdict.NEUTRAL -> if (state.enabled) {
                liveText.ifEmpty { placeholderHint }
            } else {
                externalValue.ifBlank { "未填" }
            }
        }
        val measuredWidthPx = textMeasurer.measure(
            text = displaySample,
            style = boxTextStyle.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            softWrap = false
        ).size.width.toFloat()

        val minWidth = if (verdict == InlineBlankVerdict.MASKED) minMaskedWidthPx else minEditWidthPx
        val widthPx = (measuredWidthPx + horizontalPadPx).coerceIn(minWidth, maxOf(minWidth, maxWidthPx))
        val widthSp = with(density) { widthPx.toSp() }
        val placeholder = Placeholder(
            width = widthSp,
            height = heightSp,
            placeholderVerticalAlign = PlaceholderVerticalAlign.Center
        )

        val range = placeholderRanges.getOrNull(pos)
        if (range != null) {
            measurementPlaceholders.add(AnnotatedString.Range(placeholder, range.first, range.last + 1))
        }

        contentMap[inlineBlankContentId(blankIndex)] = InlineTextContent(placeholder = placeholder) {
            InlineBlankBox(
                state = state,
                blankIndex = blankIndex,
                totalCount = totalCount,
                verdict = verdict,
                placeholderHint = placeholderHint,
                localTexts = localTexts,
                focusRequester = focusRequesters.getOrNull(blankIndex),
                nextFocusRequester = focusRequesters.getOrNull(blankIndex + 1),
                boxTextStyle = boxTextStyle,
                inCodeBlock = inCodeBlock,
                isDark = isDark
            )
        }
    }

    return InlineBlankContentBundle(contentMap, measurementPlaceholders)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InlineBlankBox(
    state: InlineBlankUiState,
    blankIndex: Int,
    totalCount: Int,
    verdict: InlineBlankVerdict,
    placeholderHint: String,
    localTexts: MutableMap<Int, String>,
    focusRequester: FocusRequester?,
    nextFocusRequester: FocusRequester?,
    boxTextStyle: TextStyle,
    inCodeBlock: Boolean,
    isDark: Boolean
) {
    val externalValue = state.values.getOrNull(blankIndex).orEmpty()
    val shape = RoundedCornerShape(6.dp)
    val accent = MaterialTheme.colorScheme.primary
    val blankLabel = if (totalCount == 1) "填空" else "第${blankIndex + 1}空"

    // 只有未提交且处于作答中（NEUTRAL）且允许编辑时渲染可输入 BasicTextField
    val isEditable = state.enabled && verdict == InlineBlankVerdict.NEUTRAL

    if (!isEditable) {
        val displayText: String
        val bgColor: Color
        val borderColor: Color
        val textColor: Color
        val semDesc: String
        val isMutedEmpty = (verdict == InlineBlankVerdict.WRONG || verdict == InlineBlankVerdict.NEUTRAL) &&
            externalValue.isBlank()

        when (verdict) {
            InlineBlankVerdict.CORRECT -> {
                displayText = externalValue
                bgColor = ShirohaColors.StateSuccessSoft
                borderColor = ShirohaColors.StateSuccess
                textColor = ShirohaColors.StateSuccess
                semDesc = "$blankLabel，答对：$displayText"
            }
            InlineBlankVerdict.WRONG -> {
                displayText = externalValue.ifBlank { "未填" }
                bgColor = ShirohaColors.StateDangerSoft
                borderColor = ShirohaColors.StateDanger
                textColor = if (isMutedEmpty) ShirohaColors.StateDanger.copy(alpha = 0.78f) else ShirohaColors.StateDanger
                semDesc = if (externalValue.isBlank()) "$blankLabel，未填" else "$blankLabel，答错：$displayText"
            }
            InlineBlankVerdict.MASKED -> {
                displayText = "?"
                bgColor = ShirohaColors.BrandPrimarySoft
                borderColor = ShirohaColors.LineSelected
                textColor = accent
                semDesc = "$blankLabel，已隐藏，点击查看答案"
            }
            InlineBlankVerdict.REVEALED -> {
                displayText = state.revealedAnswers.getOrNull(blankIndex).orEmpty().ifBlank { "未配置" }
                bgColor = ShirohaColors.BrandPrimarySoft
                borderColor = accent
                textColor = accent
                semDesc = "$blankLabel，参考答案：$displayText"
            }
            InlineBlankVerdict.NEUTRAL -> {
                displayText = externalValue.ifBlank { "未填" }
                bgColor = if (inCodeBlock) {
                    if (isDark) Color(0xFF1E2228) else Color(0xFFFFFFFF)
                } else {
                    if (isDark) Color(0xFF17233D) else ShirohaColors.CardSoft
                }
                borderColor = ShirohaColors.LineStrong
                textColor = if (isMutedEmpty) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                } else if (inCodeBlock) {
                    defaultCodeTextColor(isDark)
                } else {
                    ShirohaColors.TextPrimary
                }
                semDesc = "$blankLabel：$displayText"
            }
        }

        val clickModifier = if (verdict == InlineBlankVerdict.MASKED && state.onMaskedClick != null) {
            Modifier.clickable { state.onMaskedClick.invoke() }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 2.dp)
                .clip(shape)
                .background(bgColor)
                .border(BorderStroke(1.dp, borderColor), shape)
                .then(clickModifier)
                .testTag("inline_blank_box_$blankIndex")
                .semantics { contentDescription = semDesc }
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displayText,
                style = boxTextStyle.copy(
                    color = textColor,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        return
    }

    var fieldValue by remember(state.questionId, blankIndex) {
        mutableStateOf(
            TextFieldValue(
                text = externalValue,
                selection = TextRange(externalValue.length)
            )
        )
    }
    LaunchedEffect(externalValue) {
        if (externalValue.trim() != fieldValue.text.trim()) {
            fieldValue = TextFieldValue(
                text = externalValue,
                selection = TextRange(externalValue.length)
            )
        }
        if (localTexts[blankIndex] != fieldValue.text) {
            localTexts[blankIndex] = fieldValue.text
        }
    }

    var isFocused by remember(state.questionId, blankIndex) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()

    val idleBg = if (inCodeBlock) {
        if (isDark) Color(0xFF1E2228) else Color(0xFFFFFFFF)
    } else {
        if (isDark) Color(0xFF17233D) else ShirohaColors.CardSoft
    }
    val focusedBg = if (isDark) {
        Color(0xFF243A63)
    } else {
        ShirohaColors.BrandPrimarySoft.copy(alpha = 0.65f)
    }
    val bgColor = if (isFocused) focusedBg else idleBg
    val borderColor = if (isFocused) accent else accent.copy(alpha = 0.45f)
    val borderWidth = if (isFocused) 1.5.dp else 1.dp
    val inputTextColor = if (inCodeBlock) defaultCodeTextColor(isDark) else ShirohaColors.TextPrimary
    val hintColor = if (isDark) Color(0xFF8C98AF) else Color(0xFF8A94A6)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 2.dp)
            .bringIntoViewRequester(bringIntoViewRequester)
            .clip(shape)
            .background(bgColor)
            .border(BorderStroke(borderWidth, borderColor), shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                focusRequester?.requestFocus()
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicTextField(
            value = fieldValue,
            onValueChange = { next ->
                val sanitized = if (next.text.contains('\n') || next.text.contains('\r')) {
                    val cleaned = next.text.replace("\r", "").replace("\n", "")
                    next.copy(
                        text = cleaned,
                        selection = TextRange(cleaned.length.coerceAtMost(next.selection.end))
                    )
                } else {
                    next
                }
                fieldValue = sanitized
                localTexts[blankIndex] = sanitized.text
                state.onValueChange(blankIndex, sanitized.text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                    if (focusState.isFocused) {
                        scope.launch {
                            delay(120)
                            bringIntoViewRequester.bringIntoView()
                        }
                    }
                }
                .testTag("inline_blank_input_$blankIndex")
                .semantics { contentDescription = "$blankLabel 输入框" },
            singleLine = true,
            textStyle = boxTextStyle.copy(
                color = inputTextColor,
                textAlign = TextAlign.Center
            ),
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrect = false,
                keyboardType = KeyboardType.Text,
                imeAction = if (nextFocusRequester != null) ImeAction.Next else ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onNext = {
                    if (nextFocusRequester != null) {
                        nextFocusRequester.requestFocus()
                    } else {
                        focusManager.clearFocus()
                    }
                },
                onDone = { focusManager.clearFocus() }
            ),
            decorationBox = { innerTextField ->
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (fieldValue.text.isEmpty()) {
                        Text(
                            text = placeholderHint,
                            style = boxTextStyle.copy(
                                color = hintColor,
                                fontWeight = FontWeight.Normal,
                                textAlign = TextAlign.Center
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                    }
                    innerTextField()
                }
            }
        )
    }
}
