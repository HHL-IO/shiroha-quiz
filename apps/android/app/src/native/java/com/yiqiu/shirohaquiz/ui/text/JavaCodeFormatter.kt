package com.yiqiu.shirohaquiz.ui.text

/**
 * 富文本片段：普通文本走原有公式/文本渲染，代码片段走代码块渲染。
 */
sealed class RichTextSegment {
    data class Prose(val text: String) : RichTextSegment()
    data class Code(val code: String, val language: String = "java") : RichTextSegment()
}

/** 说明文字原位语法着色时使用的 token 类别。 */
enum class InlineCodeKind { KEYWORD, STRING, CHAR, COMMENT, ANNOTATION }

/** 原文中的一段待着色 token，区间为左闭右开 [start, end)。 */
data class InlineCodeSpan(val start: Int, val end: Int, val kind: InlineCodeKind)

/**
 * Java 代码自动切分与格式化引擎（纯 JVM，无 Android 依赖）。
 *
 * 设计原则：
 * 1. 只调整代码片段内部的空白与换行（缩进、断行、关键字间距），绝不改动任何非空白字符，
 *    避免把「找出语法错误」类题目中的错误代码悄悄改对。字符串/字符字面量内容原样保留。
 * 2. 优先识别显式 Markdown 代码围栏（```java ... ```），围栏始终按代码块渲染。
 * 3. 对没有换行符的拍平题干，保守识别高置信 Java 代码片段并与前后中文/英文题干文字分离。
 */
object JavaCodeFormatter {

    val KEYWORDS: Set<String> = setOf(
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
        "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "goto", "if",
        "implements", "import", "instanceof", "int", "interface", "long", "native", "new", "package", "private",
        "protected", "public", "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
        "throw", "throws", "transient", "try", "void", "volatile", "while", "true", "false", "null", "var"
    )

    private val CONTROL_KEYWORDS = setOf("if", "for", "while", "switch", "catch", "synchronized")
    private val BINARY_OPS = setOf(
        "=", "==", "!=", "+", "-", "*", "/", "%", "<", ">", "<=", ">=", "&&", "||", "&", "|", "^",
        "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<", ">>", ">>>", "?", ":"
    )
    private val MULTI_OPS = listOf(
        ">>>=", "<<=", ">>=", ">>>", "...", "==", "!=", "<=", ">=", "&&", "||", "++", "--",
        "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<", ">>", "->", "::"
    )

    private val START_PATTERNS = listOf(
        Regex("""(?:(?:public|private|protected|abstract|final)\s+)*(?:class|interface)\s+[A-Za-z_${'$'}][\w${'$'}]*"""),
        Regex("""(?:(?:public|private|protected|abstract|final|static|synchronized)\s+)+[A-Za-z_${'$'}][\w${'$'}]*(?:\s*\[\s*\])*\s+[A-Za-z_${'$'}][\w${'$'}]*\s*\("""),
        Regex("""(?:void|int|boolean|double|float|char|long|short|byte|String)\s+[A-Za-z_${'$'}][\w${'$'}]*\s*\([^)]*\)\s*\{"""),
        Regex("""import\s+(?:java|javax)\."""),
        Regex("""(?:int|long|short|byte|float|double|char|boolean|String|StringBuilder|StringBuffer|Object|var)\s*(?:\[\s*\]\s*)*[A-Za-z_${'$'}][\w${'$'}]*\s*(?:\[\s*\]\s*)*="""),
        Regex("""(?:for|while|switch|if)\s*\(""")
    )

    private val COMMENT_END_RE = Regex(
        """[\s\n]+(?=\{|\}|System\.|public\s|private\s|class\s|int\s|String\s|final\s|if\s*\(|for\s*\(|while\s*\(|switch\s*\(|catch|try\b|return\b|//|import\s)"""
    )
    private val EN_PROSE_SUFFIX_RE = Regex("""(?:What|Which|How|Why|Select|Choose|The result|Please)\b""")
    private val BLOCK_HEAD_KEYWORD_RE = Regex(
        """(class\s+\w|void\s+\w+\s*\(|if\s*\(|for\s*\(|while\s*\(|switch\s*\(|catch|try\s*\{|int\s+\w+\s*=)"""
    )
    private val TRAILING_CJK_PREFIXES = listOf(
        "请问", "下面", "下列", "则", "已知", "上述", "以上", "这段", "程序输出", "最终", "用该", "执行", "以下"
    )
    private val NUMBER_LINE_PREFIX_RE = Regex("""(?:^|[\s。；])(\d+)\.\s*$""")
    private val FENCE_OPEN_RE = Regex("""```([A-Za-z0-9_+#-]*)[ \t]*\n""")
    private val FENCE_LINE_RE = Regex("""^\s*(`{3,}|~{3,})\s*([A-Za-z0-9_+#-]*)\s*$""")
    private const val MAX_INLINE_STRING_LENGTH = 400

    private enum class TokenKind { ID, NUM, STR, CHAR, COMMENT, OP, PUNCT, TEXT }

    private data class Token(val kind: TokenKind, val text: String, val spaceBefore: Boolean)

    private class BlockInfo(val isSwitch: Boolean, var caseActive: Boolean = false)

    // ---------------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------------

    /**
     * 把文本切分为普通文本片段与代码片段。显式 ``` 围栏始终识别；
     * autoDetect 控制是否在没有围栏的文本里自动识别拍平的代码段。
     */
    fun splitSegments(rawText: String, autoDetect: Boolean = true): List<RichTextSegment> {
        val text = rawText.replace("\r\n", "\n").replace('\r', '\n')
        if (text.isBlank()) return emptyList()
        val result = ArrayList<RichTextSegment>()
        var cursor = 0
        while (cursor < text.length) {
            val fenceMatch = FENCE_OPEN_RE.find(text, cursor) ?: break
            if (fenceMatch.range.first > cursor) {
                result.addAll(parsePlainSegment(text.substring(cursor, fenceMatch.range.first), autoDetect))
            }
            val contentStart = fenceMatch.range.last + 1
            val closeIdx = text.indexOf("\n```", contentStart)
            val codeEnd: Int
            val nextCursor: Int
            if (closeIdx >= 0) {
                codeEnd = closeIdx
                nextCursor = closeIdx + 4
            } else {
                codeEnd = text.length
                nextCursor = text.length
            }
            val rawCode = text.substring(contentStart, codeEnd).trim()
            if (rawCode.isNotEmpty()) {
                result.add(RichTextSegment.Code(format(rawCode), fenceMatch.groupValues[1].ifBlank { "java" }))
            }
            cursor = nextCursor
        }
        if (cursor < text.length) {
            result.addAll(parsePlainSegment(text.substring(cursor), autoDetect))
        }
        return result
    }

    /**
     * 解析 / 问 AI 等「说明文字」专用切分：
     * - 不自动识别拍平代码、不做缩进重排或断行，除显式围栏标记外所有字符原样保留；
     * - 显式 ``` / ~~~ 围栏去掉标记后，代码内容按原文放进 [RichTextSegment.Code]（不调用 [format]）。
     *
     * 这样解析里的说明文字（例如「接口方法默认 public abstract」）不会被误判成代码块而重排，
     * 显式围栏中的代码也不会被悄悄改动缩进或空白。
     */
    fun splitAnalysisSegments(rawText: String): List<RichTextSegment> {
        val text = rawText.replace("\r\n", "\n").replace('\r', '\n')
        if (text.isBlank()) return emptyList()
        val lines = text.split("\n")
        val out = ArrayList<RichTextSegment>()
        val prose = StringBuilder()

        fun flushProse() {
            val trimmed = prose.toString().trim()
            if (trimmed.isNotEmpty()) out.add(RichTextSegment.Prose(trimmed))
            prose.setLength(0)
        }

        var i = 0
        while (i < lines.size) {
            val open = matchFenceLine(lines[i])
            if (open == null) {
                if (prose.isNotEmpty()) prose.append('\n')
                prose.append(lines[i])
                i++
                continue
            }
            flushProse()
            val fenceMarker = open.first
            val language = open.second
            i++
            val codeLines = ArrayList<String>()
            while (i < lines.size) {
                val close = matchFenceLine(lines[i])
                if (close != null && close.second.isEmpty() && close.first[0] == fenceMarker[0]) {
                    i++
                    break
                }
                codeLines.add(lines[i])
                i++
            }
            // 未闭合的围栏也把剩余内容按代码展示
            val code = codeLines.joinToString("\n").trim('\n')
            if (code.isNotEmpty()) {
                out.add(RichTextSegment.Code(code, language.ifBlank { "java" }))
            }
        }
        flushProse()
        return out
    }

    /**
     * 找出说明文字中需要按 Java 语法着色的 token 范围（仅返回范围，不改动任何字符）。
     *
     * 解析里常见「A 对：接口方法默认 public abstract」这类中英混排，直接原地着色关键字、
     * 字符串、字符字面量、注释与注解即可；不需要判断整段是否是代码，因此不会误排版、
     * 不会重排换行，也不会把说明文字变成等宽代码块。数字不着色，避免给普通中文里的数字染色。
     */
    fun findInlineCodeHighlights(text: String): List<InlineCodeSpan> {
        val spans = ArrayList<InlineCodeSpan>()
        val n = text.length
        var i = 0
        while (i < n) {
            val ch = text[i]
            when {
                ch == '/' && i + 1 < n && text[i + 1] == '/' -> {
                    val prev = text.getOrNull(i - 1)
                    // 仅行首、空白后或左括号后的 // 视为注释，避免把 https:// 染成注释
                    if (prev == null || prev.isWhitespace() || prev == '(' || prev == '（') {
                        var end = text.indexOf('\n', i)
                        if (end < 0) end = n
                        spans.add(InlineCodeSpan(i, end, InlineCodeKind.COMMENT))
                        i = end
                    } else {
                        i++
                    }
                }

                ch == '/' && i + 1 < n && text[i + 1] == '*' -> {
                    val close = text.indexOf("*/", i + 2)
                    if (close >= 0) {
                        spans.add(InlineCodeSpan(i, close + 2, InlineCodeKind.COMMENT))
                        i = close + 2
                    } else {
                        i++
                    }
                }

                ch == '"' -> {
                    var j = i + 1
                    while (j < n && text[j] != '\n') {
                        if (text[j] == '\\') {
                            j += 2
                            continue
                        }
                        if (text[j] == '"') break
                        j++
                    }
                    if (j < n && text[j] == '"' && j - i <= MAX_INLINE_STRING_LENGTH) {
                        spans.add(InlineCodeSpan(i, j + 1, InlineCodeKind.STRING))
                        i = j + 1
                    } else {
                        i++
                    }
                }

                ch == '\'' -> {
                    var j = i + 1
                    if (j < n && text[j] == '\\') j += 2 else if (j < n) j++
                    // 只认 'a' / '\n' 这类单字符字面量，避免把英文撇号当成代码
                    if (j < n && text[j] == '\'' && j - i <= 8) {
                        spans.add(InlineCodeSpan(i, j + 1, InlineCodeKind.CHAR))
                        i = j + 1
                    } else {
                        i++
                    }
                }

                ch == '@' && i + 1 < n && isInlineIdentStart(text[i + 1]) && isAnnotationBoundary(text, i) -> {
                    var j = i + 2
                    while (j < n && isInlineIdentPart(text[j])) j++
                    spans.add(InlineCodeSpan(i, j, InlineCodeKind.ANNOTATION))
                    i = j
                }

                isInlineIdentStart(ch) -> {
                    var j = i + 1
                    while (j < n && isInlineIdentPart(text[j])) j++
                    val word = text.substring(i, j)
                    if (word in KEYWORDS) spans.add(InlineCodeSpan(i, j, InlineCodeKind.KEYWORD))
                    i = j
                }

                else -> i++
            }
        }
        return spans
    }

    /**
     * 将 Java 代码格式化为带缩进的 IDE 风格文本。只改非字面量空白，不改任何非空白字符。
     */
    fun format(code: String): String {
        if (code.isBlank()) return ""
        val tokens = tokenize(code)
        if (tokens.isEmpty()) return ""

        val n = tokens.size
        val outLines = ArrayList<String>()
        val line = StringBuilder()
        var lastTok: Token? = null
        var last2Tok: Token? = null
        var lineQuestionMarks = 0
        var indent = 0
        var parenDepth = 0
        val bstack = ArrayList<BlockInfo>()

        fun caseExtra(): Int = if (bstack.any { it.isSwitch && it.caseActive }) 1 else 0
        fun curIndent(): Int = (indent + caseExtra()).coerceAtLeast(0)

        fun emitLine() {
            val txt = line.toString().trimEnd()
            if (txt.isNotEmpty()) {
                outLines.add("    ".repeat(curIndent()) + txt)
            }
            line.setLength(0)
            lastTok = null
            last2Tok = null
            lineQuestionMarks = 0
        }

        fun appendTok(t: Token) {
            if (needsSpace(last2Tok, lastTok, t, lineQuestionMarks > 0, inLabel = false)) {
                line.append(' ')
            }
            line.append(t.text)
            if (t.kind == TokenKind.OP && t.text == "?") lineQuestionMarks++
            last2Tok = lastTok
            lastTok = t
        }

        var i = 0
        while (i < n) {
            val tok = tokens[i]
            val kind = tok.kind
            val value = tok.text
            val next = tokens.getOrNull(i + 1)

            // 空块 {} 紧凑显示在同一行（保留 { 与 } 两个字符）
            if (value == "{" && next != null && next.text == "}") {
                appendTok(tok)
                line.append('}')
                last2Tok = lastTok
                lastTok = next
                val after = tokens.getOrNull(i + 2)
                if (after != null && !keepsAfterClosingBraceOnSameLine(after)) {
                    emitLine()
                    maybeInsertTopLevelBlankLine(outLines, indent, after)
                }
                i += 2
                continue
            }

            if (value == "{") {
                val isSwitch = lineHasKeywordBefore(tokens, i, "switch")
                appendTok(tok)
                emitLine()
                bstack.add(BlockInfo(isSwitch))
                indent++
                i++
                continue
            }

            if (value == "}") {
                emitLine()
                indent = (indent - 1).coerceAtLeast(0)
                if (bstack.isNotEmpty()) bstack.removeAt(bstack.lastIndex)
                line.append('}')
                last2Tok = null
                lastTok = tok
                if (next != null && !keepsAfterClosingBraceOnSameLine(next)) {
                    emitLine()
                    maybeInsertTopLevelBlankLine(outLines, indent, next)
                }
                i++
                continue
            }

            if (value == ";") {
                val curTrim = line.toString().trimStart()
                val isPkgImport = curTrim.startsWith("import ") || curTrim.startsWith("package ")
                line.append(';')
                last2Tok = lastTok
                lastTok = tok
                if (parenDepth == 0) {
                    if (next != null && next.kind == TokenKind.COMMENT) {
                        // 行尾注释跟在语句后面，例如 `int a = 100; // A`
                        val combined = line.toString().trimEnd() + " " + next.text.trim()
                        outLines.add("    ".repeat(curIndent()) + combined)
                        line.setLength(0)
                        lastTok = null
                        last2Tok = null
                        lineQuestionMarks = 0
                        i += 2
                        continue
                    }
                    emitLine()
                    if (isPkgImport && next != null && next.text != "import" && outLines.lastOrNull() != "") {
                        outLines.add("")
                    }
                } else {
                    line.append(' ')
                    lastTok = null
                    last2Tok = null
                }
                i++
                continue
            }

            if (kind == TokenKind.COMMENT) {
                appendTok(tok)
                emitLine()
                i++
                continue
            }

            if (kind == TokenKind.ID && (value == "case" || value == "default") && line.toString().isBlank()) {
                var j = i + 1
                var pd = 0
                while (j < n) {
                    val tv = tokens[j].text
                    when {
                        tv == "(" -> pd++
                        tv == ")" -> pd = (pd - 1).coerceAtLeast(0)
                        tv == ":" && pd == 0 -> break
                        (tv == ";" || tv == "{" || tv == "}") && pd == 0 -> break
                    }
                    j++
                }
                if (j < n && tokens[j].text == ":") {
                    val label = joinInline(tokens.subList(i, j + 1))
                    outLines.add("    ".repeat(indent.coerceAtLeast(0)) + label)
                    line.setLength(0)
                    lastTok = null
                    last2Tok = null
                    lineQuestionMarks = 0
                    for (k in bstack.indices.reversed()) {
                        if (bstack[k].isSwitch) {
                            bstack[k].caseActive = true
                            break
                        }
                    }
                    i = j + 1
                    continue
                }
            }

            when (value) {
                "(" -> parenDepth++
                ")" -> parenDepth = (parenDepth - 1).coerceAtLeast(0)
            }
            appendTok(tok)
            i++
        }
        emitLine()

        val cleaned = ArrayList<String>(outLines.size)
        for (l in outLines) {
            if (l.isEmpty() && (cleaned.isEmpty() || cleaned.last().isEmpty())) continue
            cleaned.add(l)
        }
        return cleaned.joinToString("\n").trim()
    }

    /**
     * 供「非空白字符零改动」校验使用：去掉字符串/注释以外的所有空白后比较。
     */
    internal fun stripNonLiteralWhitespace(source: String): String {
        return tokenize(source).joinToString("") { t ->
            if (t.kind == TokenKind.COMMENT) t.text.trim() else t.text
        }
    }

    // ---------------------------------------------------------------------
    // Tokenizer & spacing
    // ---------------------------------------------------------------------

    private fun tokenize(src: String): List<Token> {
        val tokens = ArrayList<Token>()
        val n = src.length
        var i = 0
        var spaceBefore = false
        val hasNewline = src.indexOf('\n') >= 0
        while (i < n) {
            val ch = src[i]
            if (ch.isWhitespace()) {
                spaceBefore = true
                i++
                continue
            }
            val hadSpace = spaceBefore
            spaceBefore = false
            when {
                ch == '"' -> {
                    var j = i + 1
                    while (j < n) {
                        if (src[j] == '\\') {
                            j += 2
                            continue
                        }
                        if (src[j] == '"') {
                            j++
                            break
                        }
                        j++
                    }
                    j = j.coerceAtMost(n)
                    tokens.add(Token(TokenKind.STR, src.substring(i, j), hadSpace))
                    i = j
                }
                ch == '\'' -> {
                    var j = i + 1
                    while (j < n) {
                        if (src[j] == '\\') {
                            j += 2
                            continue
                        }
                        if (src[j] == '\'') {
                            j++
                            break
                        }
                        j++
                    }
                    j = j.coerceAtMost(n)
                    tokens.add(Token(TokenKind.CHAR, src.substring(i, j), hadSpace))
                    i = j
                }
                ch == '/' && i + 1 < n && src[i + 1] == '/' -> {
                    val end = findLineCommentEnd(src, i, hasNewline).coerceAtLeast(i + 2).coerceAtMost(n)
                    tokens.add(Token(TokenKind.COMMENT, src.substring(i, end).trim(), hadSpace))
                    i = end
                }
                ch == '/' && i + 1 < n && src[i + 1] == '*' -> {
                    val close = src.indexOf("*/", i + 2)
                    val end = if (close < 0) n else close + 2
                    tokens.add(Token(TokenKind.COMMENT, src.substring(i, end), hadSpace))
                    i = end
                }
                isAsciiLetter(ch) || ch == '_' || ch == '$' -> {
                    var j = i + 1
                    while (j < n && (isAsciiAlnum(src[j]) || src[j] == '_' || src[j] == '$')) j++
                    tokens.add(Token(TokenKind.ID, src.substring(i, j), hadSpace))
                    i = j
                }
                ch.isDigit() -> {
                    var j = i + 1
                    while (j < n && (src[j].isLetterOrDigit() || src[j] == '.')) {
                        if (src[j] == '.' && (j + 1 >= n || !src[j + 1].isDigit())) break
                        j++
                    }
                    tokens.add(Token(TokenKind.NUM, src.substring(i, j), hadSpace))
                    i = j
                }
                else -> {
                    val matched = MULTI_OPS.firstOrNull { src.startsWith(it, i) }
                    if (matched != null) {
                        tokens.add(Token(TokenKind.OP, matched, hadSpace))
                        i += matched.length
                    } else {
                        val kind = when {
                            ch in "{}()[];," || ch == '.' -> TokenKind.PUNCT
                            ch.code > 127 && ch !in "，；：（）。？！" -> TokenKind.TEXT
                            else -> TokenKind.OP
                        }
                        tokens.add(Token(kind, ch.toString(), hadSpace))
                        i++
                    }
                }
            }
        }
        return tokens
    }

    private fun needsSpace(
        prev2: Token?,
        prev: Token?,
        cur: Token,
        ternaryContext: Boolean,
        inLabel: Boolean
    ): Boolean {
        prev ?: return false
        val pk = prev.kind
        val pv = prev.text
        val ck = cur.kind
        val cv = cur.text

        if (pk == TokenKind.COMMENT || ck == TokenKind.COMMENT) return true
        if (cv == ";" || cv == "," || cv == ")" || cv == "]" || cv == "." || cv == "::") return false
        if (pv == "(" || pv == "[" || pv == "::" || pv == "@") return false
        if (pv == ".") return prev2?.kind == TokenKind.NUM && (ck == TokenKind.ID || ck == TokenKind.TEXT)

        if (cv == "(") return pv in CONTROL_KEYWORDS || (pk == TokenKind.OP && pv != "++" && pv != "--" && pv != "!")
        if (cv == "[") return false
        if (cv == "{") return pv != "(" && pv != "{"
        if (pv == "{") return false
        if (pv == "}") return cv != ";" && cv != "," && cv != ")" && cv != "]" && cv != "."

        if (cv == "++" || cv == "--") return false
        if (pv == "++" || pv == "--") return ck == TokenKind.OP && cv in BINARY_OPS

        if (cv == "!") return pv == "return" || pv == "case"
        if (pv == "!") return false

        // 一元正负号：前面紧贴括号/二元运算符时视作一元，与后一个数字不加空格
        if (cv == "-" || cv == "+") {
            if (pk == TokenKind.OP || pv == "(" || pv == "[" || pv == "{" || pv == ",") return true
        }
        if (pv == "-" || pv == "+") {
            val p2v = prev2?.text
            if (prev2 == null || p2v in setOf("(", "[", "{", "=", ",", ":", "?", ";") || prev2.kind == TokenKind.OP) {
                return false
            }
        }

        if (cv == ":") return !inLabel && ternaryContext
        if (pv == ":") return true

        if (ck == TokenKind.OP && cv in BINARY_OPS) return true
        if (pk == TokenKind.OP && pv in BINARY_OPS) return true
        if (pv == ",") return true
        if (pv == "]" && (ck == TokenKind.ID || ck == TokenKind.NUM)) return true
        if (pv == ")" && ck == TokenKind.ID) return true

        val wordKinds = setOf(TokenKind.ID, TokenKind.NUM, TokenKind.STR, TokenKind.CHAR, TokenKind.TEXT)
        return pk in wordKinds && ck in wordKinds
    }

    private fun joinInline(tokens: List<Token>): String {
        val sb = StringBuilder()
        var prev: Token? = null
        var prev2: Token? = null
        for (t in tokens) {
            if (needsSpace(prev2, prev, t, ternaryContext = false, inLabel = true)) sb.append(' ')
            sb.append(t.text)
            prev2 = prev
            prev = t
        }
        return sb.toString()
    }

    private fun keepsAfterClosingBraceOnSameLine(after: Token): Boolean {
        if (after.text in setOf(";", ",", ")", "]", ".")) return true
        return after.kind == TokenKind.ID && after.text in setOf("else", "catch", "finally", "while")
    }

    private fun maybeInsertTopLevelBlankLine(outLines: MutableList<String>, indent: Int, next: Token) {
        if (indent == 0 && next.text in setOf("class", "public", "abstract", "interface", "final")) {
            if (outLines.isNotEmpty() && outLines.last().isNotEmpty()) outLines.add("")
        }
    }

    private fun lineHasKeywordBefore(tokens: List<Token>, index: Int, keyword: String): Boolean {
        var j = index - 1
        while (j >= 0 && j >= index - 16) {
            val tv = tokens[j].text
            if (tv == ";" || tv == "{" || tv == "}") return false
            if (tv == keyword) return true
            j--
        }
        return false
    }

    // ---------------------------------------------------------------------
    // Segmentation (prose vs code)
    // ---------------------------------------------------------------------

    private fun parsePlainSegment(text: String, autoDetect: Boolean): List<RichTextSegment> {
        if (!autoDetect || text.isBlank()) {
            return if (text.isBlank()) emptyList() else listOf(RichTextSegment.Prose(text.trim()))
        }
        val spans = findCodeSpans(text)
        if (spans.isEmpty()) return listOf(RichTextSegment.Prose(text.trim()))

        val out = ArrayList<RichTextSegment>()
        var last = 0
        for ((s, e) in spans) {
            val pre = text.substring(last, s).trim()
            if (pre.isNotEmpty()) out.add(RichTextSegment.Prose(pre))
            val code = text.substring(s, e).trim()
            if (code.isNotEmpty()) out.add(RichTextSegment.Code(format(code), "java"))
            last = e
        }
        val post = text.substring(last).trim()
        if (post.isNotEmpty()) out.add(RichTextSegment.Prose(post))
        return out
    }

    private fun findCodeSpans(text: String): List<Pair<Int, Int>> {
        val spans = ArrayList<Pair<Int, Int>>()
        val n = text.length
        var searchFrom = 0
        while (searchFrom < n) {
            var bestStart = -1
            var bestEnd = -1
            var pos = searchFrom
            while (pos < n && bestStart < 0) {
                var earliest: MatchResult? = null
                for (pat in START_PATTERNS) {
                    val m = pat.find(text, pos) ?: continue
                    if (earliest == null || m.range.first < earliest.range.first) earliest = m
                }
                val match = earliest ?: break
                var s = match.range.first
                if (!isBoundaryBefore(text, s)) {
                    pos = s + 1
                    continue
                }

                // 紧邻的前置行注释（例如占位声明注释）一并纳入代码块
                val backLimit = (searchFrom.coerceAtMost(s - 90)).coerceAtLeast(0)
                val ls = text.lastIndexOf("//", s - 1).takeIf { it in backLimit until s } ?: -1
                if (ls >= searchFrom && ls >= 0) {
                    val slice = text.substring(ls, s)
                    if (!slice.contains('\n') && !slice.contains(';') && isBoundaryBefore(text, ls)) {
                        if (slice.contains('{') || slice.contains("声明") || slice.contains("代码") ||
                            (slice.length < 35 && isCjkChar(text.getOrNull(ls + 2))) && s - ls < 30
                        ) {
                            s = ls
                        }
                    }
                }

                // 支持带行号的代码行：把紧贴代码前的 `1. ` 行号前缀并入代码块
                val numMatch = NUMBER_LINE_PREFIX_RE.find(text.substring(0, s))
                if (numMatch != null) {
                    val groupRange = numMatch.groups[1]!!.range
                    if (isBoundaryBefore(text, groupRange.first)) s = groupRange.first
                }

                var end = scanCodeEnd(text, s).coerceAtMost(n)
                while (end > s && text[end - 1].isWhitespace()) end--
                val cand = text.substring(s, end)
                if (isStrongCode(cand)) {
                    bestStart = s
                    bestEnd = end
                } else {
                    pos = match.range.first + 1
                }
            }
            if (bestStart < 0 || bestEnd <= bestStart) break
            spans.add(Pair(bestStart, bestEnd))
            searchFrom = bestEnd
        }
        return spans
    }

    private fun isAsciiLetter(ch: Char): Boolean = ch in 'a'..'z' || ch in 'A'..'Z'
    private fun isAsciiAlnum(ch: Char): Boolean = isAsciiLetter(ch) || ch in '0'..'9'

    private fun matchFenceLine(line: String): Pair<String, String>? {
        val match = FENCE_LINE_RE.matchEntire(line) ?: return null
        return match.groupValues[1] to match.groupValues[2]
    }

    private fun isInlineIdentStart(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z' || ch == '_' || ch == '$'

    private fun isInlineIdentPart(ch: Char): Boolean = isInlineIdentStart(ch) || ch in '0'..'9'

    private fun isAnnotationBoundary(text: String, at: Int): Boolean {
        val prev = text.getOrNull(at - 1) ?: return true
        return prev.isWhitespace() || prev == '(' || prev == '（' || prev == '{'
    }

    private fun isCjkChar(ch: Char?): Boolean {
        ch ?: return false
        return ch in '\u4e00'..'\u9fff' || ch in "；。，：？！（）【】"
    }

    private fun isBoundaryBefore(text: String, pos: Int): Boolean {
        if (pos <= 0) return true
        val prev = text[pos - 1]
        if (isAsciiAlnum(prev) || prev in "._$") return false
        if (prev == ' ' || prev == '\t' || prev == '\n') {
            var j = pos - 1
            while (j >= 0 && (text[j] == ' ' || text[j] == '\t' || text[j] == '\n')) j--
            if (j < 0) return true
            val c = text[j]
            return isCjkChar(c) || c in ":：;；?？。!！.\n({})])"
        }
        return isCjkChar(prev) || prev in ":：;；?？。!！.\n({})])"
    }

    private fun findLineCommentEnd(text: String, slashIdx: Int, lineHasNewline: Boolean): Int {
        if (lineHasNewline) {
            val nl = text.indexOf('\n', slashIdx + 2)
            return if (nl >= 0) nl else text.length
        }
        val rest = text.substring(slashIdx)
        val m = COMMENT_END_RE.find(rest, 2)
        if (m != null) return slashIdx + m.range.first
        val tail = rest.substring(2)
        val punct = tail.indexOfFirst { it == '?' || it == '？' || it == '。' }
        if (punct >= 0) {
            val absPunct = slashIdx + 2 + punct
            if (absPunct + 1 < text.length && text[absPunct + 1].isWhitespace()) {
                return absPunct + 1
            }
        }
        return text.length
    }

    private fun prevNonSpace(text: String, i: Int, start: Int): Char {
        var j = i - 1
        while (j >= start && text[j].isWhitespace()) j--
        return if (j >= start) text[j] else '\u0000'
    }

    private fun scanCodeEnd(text: String, start: Int, initialParen: Int = 0, initialBrace: Int = 0): Int {
        var i = start
        val n = text.length
        var parenDepth = initialParen
        var braceDepth = initialBrace
        val hasNl = text.indexOf('\n') >= 0

        while (i < n) {
            val ch = text[i]
            when (ch) {
                '"' -> {
                    i++
                    while (i < n) {
                        if (text[i] == '\\') {
                            i += 2
                            continue
                        }
                        if (text[i] == '"') {
                            i++
                            break
                        }
                        i++
                    }
                    continue
                }
                '\'' -> {
                    i++
                    while (i < n) {
                        if (text[i] == '\\') {
                            i += 2
                            continue
                        }
                        if (text[i] == '\'') {
                            i++
                            break
                        }
                        i++
                    }
                    continue
                }
                '/' -> {
                    if (i + 1 < n && text[i + 1] == '*') {
                        val close = text.indexOf("*/", i + 2)
                        i = if (close < 0) n else close + 2
                        continue
                    }
                    if (i + 1 < n && text[i + 1] == '/') {
                        i = findLineCommentEnd(text, i, hasNl)
                        continue
                    }
                }
            }

            when (ch) {
                '(' -> parenDepth++
                ')' -> parenDepth = (parenDepth - 1).coerceAtLeast(0)
                '{' -> braceDepth++
                '}' -> {
                    if (braceDepth == 0) return i
                    braceDepth--
                }
            }

            // 显式段落换行：代码与下方解释段之间通常有空行
            if (ch == '\n' && parenDepth == 0 && braceDepth == 0) {
                var jn = i + 1
                while (jn < n && (text[jn] == ' ' || text[jn] == '\t')) jn++
                if (jn < n && text[jn] == '\n') return i
                if (jn < n && isCjkChar(text[jn])) return i
            }

            if (parenDepth == 0 && braceDepth <= 1 && isCjkChar(ch)) {
                val prev = prevNonSpace(text, i, start)
                val tail = text.substring(i, (i + 18).coerceAtMost(n))
                if (prev == ';' || prev == '；' || prev == '}' || (braceDepth == 1 && prev == ')')) return i
                if (TRAILING_CJK_PREFIXES.any { tail.startsWith(it) }) return i
            }
            if (parenDepth == 0 && braceDepth == 0 && isAsciiLetter(ch)) {
                val prev = prevNonSpace(text, i, start)
                if (prev == '}' || prev == ';') {
                    if (EN_PROSE_SUFFIX_RE.find(text, i)?.range?.first == i) return i
                }
            }
            i++
        }
        return n
    }

    private fun isStrongCode(cand: String): Boolean {
        val c = cand.trim()
        if (c.length < 8) return false
        val hasKwBlock = c.contains('{') && c.contains('}') && BLOCK_HEAD_KEYWORD_RE.containsMatchIn(c)
        val hasStmt = (c.contains(';') || c.contains('；')) && listOf(
            "System.", "public ", "class ", "int ", "String ", "boolean ", "float ", "char ", "double ",
            "long ", "short ", "byte ", "return ", "void ", "import ", "i++", "x++"
        ).any { c.contains(it) }
        return hasKwBlock || hasStmt
    }
}
