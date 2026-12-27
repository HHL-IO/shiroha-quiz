package com.yiqiu.shirohaquiz.ui.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JavaCodeFormatterTest {

    @Test
    fun flattenedClassStemSeparatesChinesePrefixAndFormatsAllClasses() {
        val raw = "某Java源文件代码如下，该源文件应如何命名？ class A { int a; } class B { int b; } class C { public static void main(String[] args) { System.out.print(\"HELLO!\"); } }"
        val segs = JavaCodeFormatter.splitSegments(raw)
        assertEquals(2, segs.size)
        val prose = segs[0] as RichTextSegment.Prose
        val code = segs[1] as RichTextSegment.Code
        assertEquals("某Java源文件代码如下，该源文件应如何命名？", prose.text)
        assertTrue(code.code.contains("class A {\n    int a;\n}"))
        assertTrue(code.code.contains("\n\nclass B {\n    int b;\n}"))
        assertTrue(code.code.contains("public static void main(String[] args) {"))
        assertTrue(code.code.contains("        System.out.print(\"HELLO!\");"))
        assertCodeOnlyWhitespaceChanged(raw.substring(raw.indexOf("class A")), code.code)
    }

    @Test
    fun codeInMiddleKeepsTrailingChineseQuestionAsProse() {
        val raw = "假设有如下程序： public class Demo { public static void main(String args[]) { int num = 68 ; char c = (char) num ; System.out.println(c) ; } } 最终的执行结果是什么？"
        val segs = JavaCodeFormatter.splitSegments(raw)
        assertEquals(3, segs.size)
        assertEquals("假设有如下程序：", (segs[0] as RichTextSegment.Prose).text)
        val code = (segs[1] as RichTextSegment.Code).code
        assertTrue(code.contains("char c = (char) num;"))
        assertEquals("最终的执行结果是什么？", (segs[2] as RichTextSegment.Prose).text)
    }

    @Test
    fun forLoopSemicolonsInsideParensStayOnOneLine() {
        val formatted = JavaCodeFormatter.format("for (int i = 0; i < 10; i++) { if (i == 10 - i) { break; } if (i % 3 != 0) { continue; } System.out.print(i + \" \"); }")
        val lines = formatted.lines()
        assertEquals("for (int i = 0; i < 10; i++) {", lines[0])
        assertEquals("    if (i == 10 - i) {", lines[1])
        assertEquals("        break;", lines[2])
    }

    @Test
    fun switchCasesAndStackedDefaultFormatCleanlyWithoutDuplicates() {
        val raw = "switch(m) { case 0: System.out.println(\"case 0\"); case 1: System.out.println(\"case 1\");break; case 2: default:System.out.println(\"default\"); }"
        val formatted = JavaCodeFormatter.format(raw)
        assertTrue(formatted.contains("switch (m) {"))
        assertTrue(formatted.contains("    case 0:\n        System.out.println(\"case 0\");"))
        assertTrue(formatted.contains("    case 2:\n    default:\n        System.out.println(\"default\");"))
        assertFalse(formatted.contains("case 1 :"))
        val defaultLines = formatted.lines().count { it.trim() == "default:" }
        assertEquals(1, defaultLines)
        assertCodeOnlyWhitespaceChanged(raw, formatted)
    }

    @Test
    fun lineCommentsInFlattenedCodeDoNotSwallowFollowingStatements() {
        val raw = "class Dog{ } class Cat { } public class Test{ public static void main(String[] args) { System.out.println(cat instanceof Dog); //A System.out.println(dog instanceof Dog); //B } }"
        val segs = JavaCodeFormatter.splitSegments("有如下程序代码： $raw")
        val code = segs.filterIsInstance<RichTextSegment.Code>().single().code
        assertTrue(code.contains("//A\n"))
        assertTrue(code.contains("System.out.println(dog instanceof Dog);"))
        assertTrue(code.contains("//B\n"))
        // 非空白校验对行尾注释另起一行的情况单独核对两条语句都在
        assertEquals(2, code.lines().count { it.contains("System.out.println(") })
    }

    @Test
    fun trailingLineCommentStaysOnStatementLine() {
        val formatted = JavaCodeFormatter.format("int a = 100; // A\npublic void print() { int b = 1; }")
        assertTrue(formatted.contains("int a = 100; // A"))
        assertTrue(formatted.contains("int b = 1;"))
    }

    @Test
    fun optionDoubleNewlineSplitsCodeFromExplanation() {
        val segs = JavaCodeFormatter.splitSegments("int a=20;a++;\n\na的值是21。")
        assertEquals(2, segs.size)
        assertEquals("int a = 20;\na++;", (segs[0] as RichTextSegment.Code).code)
        assertEquals("a的值是21。", (segs[1] as RichTextSegment.Prose).text)
    }

    @Test
    fun englishQuestionSuffixIsSeparatedFromCode() {
        val raw = "Given code below: String s1 = \"Hello\"; String s2 = \"Hell\"+\"o\"; s3 = s3+\"o\"; Which one below is correct?"
        val segs = JavaCodeFormatter.splitSegments(raw)
        assertTrue(segs.last() is RichTextSegment.Prose)
        assertEquals("Which one below is correct?", (segs.last() as RichTextSegment.Prose).text)
        assertFalse((segs.last() as RichTextSegment.Prose).text.contains("String"))
    }

    @Test
    fun syntaxErrorCodeIsNotFixedByFormatter() {
        val raw = "int i = 1+1/2+1/4；"
        val formatted = JavaCodeFormatter.format(raw)
        assertCodeOnlyWhitespaceChanged(raw, formatted)
        assertTrue(formatted.endsWith("；"))

        val badAssign = JavaCodeFormatter.format("char c=\"a\"; System.Out.Println(1);")
        assertTrue(badAssign.contains("char c = \"a\";"))
        assertTrue(badAssign.contains("System.Out.Println(1);"))
    }

    @Test
    fun explicitFencedBlocksAlwaysBecomeCodeEvenWhenAutoDetectDisabled() {
        val raw = "请看代码：\n```java\npublic class A{int x=1;}\n```\n是否正确？"
        val segs = JavaCodeFormatter.splitSegments(raw, autoDetect = false)
        assertEquals(3, segs.size)
        assertEquals("请看代码：", (segs[0] as RichTextSegment.Prose).text)
        val code = segs[1] as RichTextSegment.Code
        assertEquals("java", code.language)
        assertEquals("public class A {\n    int x = 1;\n}", code.code)
        assertFalse(code.code.contains("```"))
        assertEquals("是否正确？", (segs[2] as RichTextSegment.Prose).text)
    }

    @Test
    fun autoDetectDisabledLeavesPlainTextUntouched() {
        val raw = "某Java源文件代码如下？ public class A { int a; }"
        val segs = JavaCodeFormatter.splitSegments(raw, autoDetect = false)
        assertEquals(1, segs.size)
        assertTrue(segs[0] is RichTextSegment.Prose)
    }

    @Test
    fun formatIsIdempotentAndPreservesNonWhitespaceOnRealBankSnippets() {
        val samples = listOf(
            "public class Main{ public static void main(String args[]) { one: two: for(int i=0; i<3; i++) { three: for(int j=10; j<30; j+=10) { System.out.println(i+j); if(i>0) break one; } } } }",
            "String str1 = \"\t sdut@sdut.edu.cn \t \"; System.out.println(str1.trim());",
            "if(  ) { } else { }",
            "public int getValue(int i) { int result = 0; switch (i) { case 1: result = result + i; case 2: result = result + i * 2; default: return result; } }",
            "int a[][]={{123,345,334},{1,2},{3,4}};",
            "Person p = new Person() { public void eat() { System.out.println(\"eat something\"); } }; p.eat();",
            "1. String s1 = \"abc\"+\"def\"; 2. String s2 = new String(s1);"
        )
        for (s in samples) {
            val once = JavaCodeFormatter.format(s)
            val twice = JavaCodeFormatter.format(once)
            assertEquals("Idempotence failed for:\n$s\n", once, twice)
            assertEquals("Non-whitespace changed for:\n$s\n", JavaCodeFormatter.stripNonLiteralWhitespace(s), JavaCodeFormatter.stripNonLiteralWhitespace(once))
        }
    }

    private fun assertCodeOnlyWhitespaceChanged(original: String, formatted: String) {
        assertEquals(
            JavaCodeFormatter.stripNonLiteralWhitespace(original),
            JavaCodeFormatter.stripNonLiteralWhitespace(formatted)
        )
    }
}
