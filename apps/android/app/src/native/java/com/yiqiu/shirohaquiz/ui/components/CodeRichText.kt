package com.yiqiu.shirohaquiz.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.ui.text.JavaCodeFormatter
import com.yiqiu.shirohaquiz.ui.text.RichTextSegment
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors

/**
 * 支持代码块展示的富文本组件。
 *
 * - 显式 ```java ... ``` 围栏始终渲染为独立代码卡片（代码底色框、等宽字体、语法高亮、复制按钮）。
 * - 当 [QuizRepository.codeBlockAutoFormatEnabled] 开启时，自动识别拍平混排在题干/解析中的 Java 代码并重新缩进排版。
 * - [inOption] 为 true 时（选择题选项内），代码使用透明背景 + 等宽字体，保留选项卡片本身的对错/选中状态底色。
 * - 没有代码片段的文本完全回退给原有 MathText，保持数学公式与纯文本渲染零变化。
 */
@Composable
fun CodeRichText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    inOption: Boolean = false
) {
    val autoDetect = QuizRepository.codeBlockAutoFormatEnabled
    val segments = remember(text, autoDetect) {
        JavaCodeFormatter.splitSegments(text, autoDetect)
    }
    val hasCode = remember(segments) { segments.any { it is RichTextSegment.Code } }

    if (!hasCode) {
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

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (inOption) 4.dp else 8.dp)
    ) {
        for (segment in segments) {
            when (segment) {
                is RichTextSegment.Prose -> {
                    MathText(
                        text = segment.text,
                        modifier = Modifier.fillMaxWidth(),
                        style = style,
                        color = color,
                        fontWeight = fontWeight,
                        maxLines = maxLines
                    )
                }
                is RichTextSegment.Code -> {
                    val baseTextColor = if (inOption) resolvedColor else defaultCodeTextColor(isDark)
                    if (inOption) {
                        val highlighted = remember(segment.code, isDark, baseTextColor, themeSurface) {
                            highlightJavaCode(segment.code, baseTextColor, isDark)
                        }
                        val codeFontSize = ((if (style.fontSize.isSpecified) style.fontSize.value else 15f) * 0.88f).coerceIn(11f, 20f)
                        Text(
                            text = highlighted,
                            modifier = Modifier.fillMaxWidth(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = codeFontSize.sp,
                            lineHeight = (codeFontSize * 1.42f).sp,
                            color = baseTextColor,
                            textAlign = TextAlign.Start
                        )
                    } else {
                        CodeBlockCard(
                            code = segment.code,
                            language = segment.language,
                            isDark = isDark,
                            themeSurface = themeSurface,
                            baseFontSize = style.fontSize
                        )
                    }
                }
            }
        }
    }
}

private const val CODE_COLLAPSE_LINE_THRESHOLD = 22
private const val CODE_COLLAPSED_PREVIEW_LINES = 20

@Composable
private fun CodeBlockCard(
    code: String,
    language: String,
    isDark: Boolean,
    themeSurface: Color,
    baseFontSize: TextUnit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val cardBg = if (isDark) Color(0xFF2B2B2B) else Color(0xFFF4F6FA)
    val cardBorder = if (isDark) Color(0xFF3C3F41) else Color(0xFFDEE4F0)
    val mutedText = if (isDark) Color(0xFF8C8F96) else Color(0xFF6E7781)
    val accentColor = MaterialTheme.colorScheme.primary
    val codeSp = ((if (baseFontSize.isSpecified) baseFontSize.value else 15f) * 0.8f).coerceIn(12f, 18f)

    var horizontalMode by remember(code) { mutableStateOf(false) }
    var expanded by remember(code) { mutableStateOf(false) }

    val allLines = remember(code) { code.lines() }
    val isLongBlock = allLines.size > CODE_COLLAPSE_LINE_THRESHOLD
    val displayedCode = remember(code, expanded, isLongBlock) {
        if (isLongBlock && !expanded) allLines.take(CODE_COLLAPSED_PREVIEW_LINES).joinToString("\n") else code
    }
    val highlighted = remember(displayedCode, isDark, themeSurface) {
        highlightJavaCode(displayedCode, defaultCodeTextColor(isDark), isDark)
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
                TextButton(
                    onClick = { horizontalMode = !horizontalMode },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = if (horizontalMode) "自动换行" else "横滑查看",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (horizontalMode) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (horizontalMode) accentColor else mutedText
                    )
                }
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

            if (horizontalMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 12.dp, bottom = if (isLongBlock) 2.dp else 10.dp)
                ) {
                    Text(
                        text = highlighted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = codeSp.sp,
                        lineHeight = (codeSp * 1.48f).sp,
                        color = defaultCodeTextColor(isDark),
                        textAlign = TextAlign.Start,
                        softWrap = false
                    )
                }
            } else {
                Text(
                    text = highlighted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = if (isLongBlock) 2.dp else 10.dp),
                    fontFamily = FontFamily.Monospace,
                    fontSize = codeSp.sp,
                    lineHeight = (codeSp * 1.48f).sp,
                    color = defaultCodeTextColor(isDark),
                    textAlign = TextAlign.Start
                )
            }

            if (isLongBlock) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = if (expanded) "收起代码" else "展开全部（共 ${allLines.size} 行）",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = accentColor
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}

private fun defaultCodeTextColor(isDark: Boolean): Color =
    if (isDark) Color(0xFFA9B7C6) else Color(0xFF1F2328)

/**
 * IDEA 风格语法高亮：浅色采用 IntelliJ 经典蓝关键字/绿字符串，深色采用 Darcula 配色。
 */
private fun highlightJavaCode(code: String, baseColor: Color, isDark: Boolean): AnnotatedString {
    val keywordColor = if (isDark) Color(0xFFCC7832) else Color(0xFF0033B3)
    val stringColor = if (isDark) Color(0xFF6A8759) else Color(0xFF067D17)
    val numberColor = if (isDark) Color(0xFF6897BB) else Color(0xFF1750EB)
    val commentColor = if (isDark) Color(0xFF808080) else Color(0xFF7D8794)
    val annotationColor = if (isDark) Color(0xFFBBB529) else Color(0xFF9E880D)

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
