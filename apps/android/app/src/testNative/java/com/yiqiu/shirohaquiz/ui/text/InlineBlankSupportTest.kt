package com.yiqiu.shirohaquiz.ui.text

import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineBlankSupportTest {

    private val loginServletStem = """
        以下是一个登录验证的 Servlet 程序，用于接收表单提交的用户名和密码，并进行登录验证。根据上下文要求，请补全代码：
        @WebServlet("/login")
        public class LoginServlet extends ____ {
            protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
                // 设置请求编码，防止中文乱码
                request.setCharacterEncoding("UTF-8");
                response.setContentType("text/html;charset=UTF-8");
                String username = request.____("username");
                String password = request.getParameter("password");
                if ("admin".equals(username) && "123456".equals(password)) {
                    // 登录成功，保存用户信息到session中
                    HttpSession session = request.____();
                    session.setAttribute("username", username);
                    // 请求转发到成功页面
                    request.getRequestDispatcher("/success.jsp").____(request, response);
                } else {
                    // 登录失败，重定向到登录页
                    response.____("login.jsp");
                }
            }
        }
    """.trimIndent()

    @Test
    fun loginServletFiveBlanksMatchExactlyWithoutConfusingEmptyParens() {
        val plan = InlineBlankSupport.prepareInlineBlanks(
            rawText = loginServletStem,
            expectedCount = 5,
            autoDetectCode = true,
            mathRenderingActive = true
        )
        assertNotNull("Expected valid 5-blank inline plan for LoginServlet", plan)
        assertEquals(5, plan!!.expectedCount)
        assertTrue(
            "Expected a code segment in formatted LoginServlet",
            plan.segments.any { it is RichTextSegment.Code }
        )

        val codeSegment = plan.segments.filterIsInstance<RichTextSegment.Code>().single()
        val found = InlineBlankSupport.sentinelRegex.findAll(codeSegment.code)
            .map { it.groupValues[1].toInt() }
            .toList()
        assertEquals(listOf(0, 1, 2, 3, 4), found)
        assertTrue(
            "Expected request.__SHIROHA_BLANK_2__() to keep its empty parens intact",
            codeSegment.code.contains("request.__SHIROHA_BLANK_2__()")
        )

        val restored = InlineBlankSupport.restorePlaceholdersForCopy(codeSegment.code)
        assertTrue(restored.contains("extends ____ {"))
        assertTrue(restored.contains("request.____(\"username\")"))
        assertTrue(restored.contains("request.____()"))
        assertTrue(restored.contains("response.____(\"login.jsp\")"))
        assertTrue(!restored.contains("__SHIROHA_BLANK_"))
    }

    @Test
    fun stringLiteralUnderlineAndChineseParensAreRecognized() {
        val codeWithStringBlank = """
            ```java
            String s = "____";
            Runnable r = () -> System.out.println("____");
            ```
        """.trimIndent()
        val codePlan = InlineBlankSupport.prepareInlineBlanks(
            rawText = codeWithStringBlank,
            expectedCount = 2,
            autoDetectCode = true,
            mathRenderingActive = true
        )
        assertNotNull(codePlan)
        val code = codePlan!!.segments.filterIsInstance<RichTextSegment.Code>().single().code
        assertTrue(code.contains("\"__SHIROHA_BLANK_0__\""))
        assertTrue(code.contains("\"__SHIROHA_BLANK_1__\""))
        assertTrue("Expected lambda empty parens preserved in: $code", code.contains("()->") || code.contains("() ->"))

        val chinesePlan = InlineBlankSupport.prepareInlineBlanks(
            rawText = "HTTP 默认端口是（  ），HTTPS 默认端口是（ ）。",
            expectedCount = 2,
            autoDetectCode = true,
            mathRenderingActive = true
        )
        assertNotNull(chinesePlan)
        val prose = chinesePlan!!.segments.filterIsInstance<RichTextSegment.Prose>().single().text
        assertTrue(prose.contains("__SHIROHA_BLANK_0__"))
        assertTrue(prose.contains("__SHIROHA_BLANK_1__"))
    }

    @Test
    fun singleBlankAndMathFallbackWorkProperly() {
        val singlePlan = InlineBlankSupport.prepareInlineBlanks(
            rawText = "DNS 域名解析服务默认使用的端口号是 ______。",
            expectedCount = 1,
            autoDetectCode = true,
            mathRenderingActive = true
        )
        assertNotNull(singlePlan)

        val mismatch = InlineBlankSupport.prepareInlineBlanks(
            rawText = "这里只有一个 ____ 空位。",
            expectedCount = 2,
            autoDetectCode = true,
            mathRenderingActive = true
        )
        assertNull(mismatch)

        val noBlank = InlineBlankSupport.prepareInlineBlanks(
            rawText = "请写出 Java 中常见的基本数据类型。",
            expectedCount = 1,
            autoDetectCode = true,
            mathRenderingActive = true
        )
        assertNull(noBlank)

        val mathWithBlank = InlineBlankSupport.prepareInlineBlanks(
            rawText = "若 \$x^2 = 4\$，则正根为 ____。",
            expectedCount = 1,
            autoDetectCode = true,
            mathRenderingActive = true
        )
        assertNull("Should fall back when inline blank shares prose segment with KaTeX math", mathWithBlank)
    }

    @Test
    fun evaluateBlankVerdictsSupportsAlternativesAndNormalization() {
        val q = Question(
            id = "b1",
            number = "1",
            type = QuestionType.BLANK,
            question = "Servlet 继承 ____ ，转发方法 ____ 。",
            blankAnswers = listOf(
                listOf("HttpServlet", "jakarta.servlet.http.HttpServlet"),
                listOf("forward")
            ),
            answer = listOf("HttpServlet；forward")
        )
        val verdicts = InlineBlankSupport.evaluateBlankVerdicts(
            question = q,
            userAnswers = listOf("  httpservlet ", "sendRedirect")
        )
        assertEquals(listOf(InlineBlankVerdict.CORRECT, InlineBlankVerdict.WRONG), verdicts)

        val singleQ = Question(
            id = "b2",
            number = "2",
            type = QuestionType.BLANK,
            question = "DNS 默认端口是 ____ 。",
            answer = listOf("53 / UDP53")
        )
        assertEquals(
            listOf(InlineBlankVerdict.CORRECT),
            InlineBlankSupport.evaluateBlankVerdicts(singleQ, listOf("udp53。"))
        )
        assertEquals(
            listOf(InlineBlankVerdict.WRONG),
            InlineBlankSupport.evaluateBlankVerdicts(singleQ, listOf("80"))
        )
    }
}
