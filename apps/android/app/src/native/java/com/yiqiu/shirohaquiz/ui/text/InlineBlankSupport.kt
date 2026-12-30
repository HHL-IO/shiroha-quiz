package com.yiqiu.shirohaquiz.ui.text

import com.yiqiu.shirohaquiz.importer.model.MultiBlankSupport
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.importer.parser.CodeLikeTextGuard
import java.text.Normalizer
import java.util.Locale

enum class InlineBlankVerdict {
    NEUTRAL,
    CORRECT,
    WRONG,
    MASKED,
    REVEALED
}

data class InlineBlankPlan(
    val segments: List<RichTextSegment>,
    val expectedCount: Int
)

/**
 * 填空题原位内联输入（Inline Fill-in-the-Blank）的纯 JVM 定位、哨兵穿透与逐空判分工具。
 *
 * 原则：
 * 1. 只在识别出的空位数量与期望空位数量严格 1:1 相等时启用原位输入，否则返回 null 安全回退底部输入框。
 * 2. 将挖空替换为合法 Java 标识符哨兵（__SHIROHA_BLANK_i__）穿透 JavaCodeFormatter，
 *    保证代码缩进、断行与 IDEA/Darcula 语法高亮零破坏；复制代码时再还原为 ____。
 * 3. 严格排除 LaTeX 公式内部、函数调用空括号 ()、Lambda () -> 等非挖空括号。
 */
object InlineBlankSupport {
    private const val SENTINEL_PREFIX = "__SHIROHA_BLANK_"
    val sentinelRegex: Regex = Regex("""__SHIROHA_BLANK_(\d+)__""")

    private val blankCandidateRegex = Regex("""_{3,}|＿{3,}|﹏{2,}|（\s*）|\(\s*\)""")
    private val lambdaArrowRegex = Regex("""^\s*->""")
    private val fenceLineRegex = Regex("""^\s*(`{3,}|~{3,})""")
    private val whitespaceRegex = Regex("""[\s　]+""")
    private val blankAnswerBoundaryPunctuation = setOf(
        '.', ',', ';', ':', '!', '?', '。', '，', '；', '：', '！', '？', '、'
    )

    fun sentinelToken(index: Int): String = "${SENTINEL_PREFIX}${index}__"

    fun restorePlaceholdersForCopy(text: String): String {
        if (!text.contains(SENTINEL_PREFIX)) return text
        return sentinelRegex.replace(text, "____")
    }

    fun expectedBlankCount(question: Question): Int {
        if (question.type != QuestionType.BLANK) return 0
        return if (MultiBlankSupport.hasStructuredAnswers(question)) {
            question.blankAnswers.size
        } else {
            1
        }
    }

    fun prepareInlineBlanks(
        rawText: String,
        expectedCount: Int,
        autoDetectCode: Boolean,
        mathRenderingActive: Boolean
    ): InlineBlankPlan? {
        if (expectedCount <= 0 || rawText.isBlank()) return null
        val text = rawText.replace("\r\n", "\n").replace('\r', '\n')
        if (text.contains(SENTINEL_PREFIX)) return null

        val mathRanges = computeMathRanges(text)
        val fencedCodeRanges = computeFencedCodeRanges(text)

        val candidates = blankCandidateRegex.findAll(text)
            .filter { match ->
                val range = match.range
                if (mathRanges.any { it.first <= range.last && range.first <= it.last }) {
                    return@filter false
                }
                if (match.value.startsWith('(')) {
                    !isExcludedAsciiEmptyParens(text, match, fencedCodeRanges)
                } else {
                    true
                }
            }
            .toList()

        if (candidates.size != expectedCount) return null

        val replaced = StringBuilder(text)
        for (index in candidates.indices.reversed()) {
            val range = candidates[index].range
            replaced.replace(range.first, range.last + 1, sentinelToken(index))
        }

        val segments = JavaCodeFormatter.splitSegments(replaced.toString(), autoDetectCode)
        if (segments.isEmpty()) return null

        val foundIndices = ArrayList<Int>(expectedCount)
        for (segment in segments) {
            val content = when (segment) {
                is RichTextSegment.Prose -> segment.text
                is RichTextSegment.Code -> segment.code
            }
            sentinelRegex.findAll(content).forEach { m ->
                m.groupValues[1].toIntOrNull()?.let(foundIndices::add)
            }
            if (mathRenderingActive && segment is RichTextSegment.Prose && content.contains(SENTINEL_PREFIX)) {
                val withoutSentinels = sentinelRegex.replace(content, " ")
                if (LatexSegmenter.containsMath(withoutSentinels)) {
                    return null
                }
            }
        }

        val expectedIndices = List(expectedCount) { it }
        if (foundIndices != expectedIndices) return null

        return InlineBlankPlan(segments = segments, expectedCount = expectedCount)
    }

    fun evaluateBlankVerdicts(
        question: Question,
        userAnswers: List<String>,
        temporaryReferenceAnswer: List<String>? = null
    ): List<InlineBlankVerdict> {
        val count = expectedBlankCount(question)
        if (count <= 0) return emptyList()

        val tempRef = temporaryReferenceAnswer
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
        val structured = MultiBlankSupport.hasStructuredAnswers(question) && tempRef == null

        return if (structured) {
            val padded = MultiBlankSupport.padUserAnswers(userAnswers, count)
            List(count) { index ->
                val user = normalizeBlankAnswer(padded[index])
                val accepted = question.blankAnswers.getOrNull(index).orEmpty()
                    .map(::normalizeBlankAnswer)
                    .filter { it.isNotBlank() }
                if (user.isNotBlank() && accepted.any { it == user }) {
                    InlineBlankVerdict.CORRECT
                } else {
                    InlineBlankVerdict.WRONG
                }
            }
        } else {
            val accepted = (tempRef ?: question.answer)
                .flatMap(::splitAcceptedBlankAnswers)
                .map(::normalizeBlankAnswer)
                .filter { it.isNotBlank() }
            val user = normalizeBlankAnswer(userAnswers.firstOrNull().orEmpty())
            val verdict = if (user.isNotBlank() && accepted.any { it == user }) {
                InlineBlankVerdict.CORRECT
            } else {
                InlineBlankVerdict.WRONG
            }
            List(count) { verdict }
        }
    }

    fun primaryReferenceAnswers(
        question: Question,
        expectedCount: Int,
        temporaryReferenceAnswer: List<String>? = null
    ): List<String> {
        if (expectedCount <= 0) return emptyList()
        val tempRef = temporaryReferenceAnswer
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
        return if (MultiBlankSupport.hasStructuredAnswers(question) && tempRef == null) {
            List(expectedCount) { index ->
                question.blankAnswers.getOrNull(index).orEmpty()
                    .firstOrNull { it.isNotBlank() }
                    ?.trim()
                    .orEmpty()
            }
        } else {
            val single = (tempRef ?: question.answer)
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                .orEmpty()
            List(expectedCount) { index -> if (index == 0) single else "" }
        }
    }

    fun normalizeBlankAnswer(value: String): String {
        val compactAnswer = Normalizer.normalize(value, Normalizer.Form.NFKC)
            .trim()
            .lowercase(Locale.ROOT)
            .replace('，', ',')
            .replace('。', '.')
            .replace('；', ';')
            .replace('：', ':')
            .replace('（', '(')
            .replace('）', ')')
            .replace('！', '!')
            .replace('？', '?')
            .replace(whitespaceRegex, "")
        return compactAnswer.trim { it in blankAnswerBoundaryPunctuation }
    }

    private fun splitAcceptedBlankAnswers(answer: String): List<String> {
        return answer
            .split("/", "／", "|", "｜")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .ifEmpty { listOf(answer.trim()) }
    }

    private fun isExcludedAsciiEmptyParens(
        text: String,
        match: MatchResult,
        fencedCodeRanges: List<IntRange>
    ): Boolean {
        val openIndex = match.range.first
        val closeIndex = match.range.last
        // 紧邻前一个字符是标识符/成员/数组/括号结尾，如 getSession()、request.____()、arr[0]()
        val prev = text.getOrNull(openIndex - 1)
        if (prev != null && (prev.isLetterOrDigit() || prev == '_' || prev == '$' || prev == ']' || prev == ')')) {
            return true
        }
        // 复用 CodeLikeTextGuard（字符串、注释、control keyword / 方法调用）
        if (CodeLikeTextGuard.isProtectedParenthesizedToken(text, match.range, "")) {
            return true
        }
        // Lambda 表达式 () ->
        val after = text.substring((closeIndex + 1).coerceAtMost(text.length))
        if (lambdaArrowRegex.containsMatchIn(after)) {
            return true
        }
        // 显式代码围栏内且括号之间没有任何空白的 "()" 一律视为代码语法
        if (match.value == "()" && fencedCodeRanges.any { openIndex in it }) {
            return true
        }
        return false
    }

    private fun computeMathRanges(text: String): List<IntRange> {
        if (!LatexSegmenter.looksLikeMathSource(text)) return emptyList()
        val ranges = ArrayList<IntRange>()
        var cursor = 0
        for (segment in LatexSegmenter.split(text)) {
            val raw = when (segment) {
                is LatexSegment.PlainText -> segment.text
                is LatexSegment.Math -> segment.raw
            }
            if (segment is LatexSegment.Math && raw.isNotEmpty()) {
                ranges.add(cursor until (cursor + raw.length))
            }
            cursor += raw.length
        }
        return ranges
    }

    private fun computeFencedCodeRanges(text: String): List<IntRange> {
        val ranges = ArrayList<IntRange>()
        var lineStart = 0
        var openFenceStart = -1
        var openFenceChar = '\u0000'
        while (lineStart < text.length) {
            val nl = text.indexOf('\n', lineStart)
            val lineEnd = if (nl >= 0) nl else text.length
            val line = text.substring(lineStart, lineEnd)
            val m = fenceLineRegex.find(line)
            if (m != null) {
                val marker = m.groupValues[1]
                if (openFenceStart < 0) {
                    openFenceStart = lineStart
                    openFenceChar = marker[0]
                } else if (marker[0] == openFenceChar && line.substring(m.range.last + 1).isBlank()) {
                    ranges.add(openFenceStart until lineEnd)
                    openFenceStart = -1
                    openFenceChar = '\u0000'
                }
            }
            lineStart = if (nl >= 0) nl + 1 else text.length
        }
        if (openFenceStart >= 0) {
            ranges.add(openFenceStart until text.length)
        }
        return ranges
    }
}
