package com.yiqiu.shirohaquiz.ui

import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.PracticeTypeBucket
import com.yiqiu.shirohaquiz.state.QuizBank
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.ui.screens.PracticeScreen
import com.yiqiu.shirohaquiz.ui.theme.ShirohaQuizTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-sw600dp-w668dp-h1069dp-port-450dpi")
class InlineBlankPracticeUiTest {
    @After
    fun cleanup() = QuizRepository.resetForTesting()

    @Test
    fun loginServletRendersFiveInlineInputsAndHidesBottomFallbackFields() {
        val servletQuestion = Question(
            id = "servlet_1",
            number = "1",
            type = QuestionType.BLANK,
            question = """
                补全登录 Servlet：
                ```java
                public class LoginServlet extends ____ {
                    protected void doPost(HttpServletRequest request, HttpServletResponse response) {
                        String username = request.____("username");
                        HttpSession session = request.____();
                        request.getRequestDispatcher("/success.jsp").____(request, response);
                        response.____("login.jsp");
                    }
                }
                ```
            """.trimIndent(),
            blankAnswers = listOf(
                listOf("HttpServlet"),
                listOf("getParameter"),
                listOf("getSession"),
                listOf("forward"),
                listOf("sendRedirect")
            ),
            answer = listOf("HttpServlet；getParameter；getSession；forward；sendRedirect")
        )

        withPracticeScreen(servletQuestion) { nodes, pump ->
            val tags = nodes.mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.toSet()
            for (i in 0..4) {
                assertTrue("Missing inline_blank_input_$i in $tags", "inline_blank_input_$i" in tags)
            }
            val texts = nodes.flatMap { node ->
                buildList {
                    node.config.getOrNull(SemanticsProperties.Text)?.forEach { add(it.text) }
                }
            }
            assertFalse("Should not render legacy bottom placeholder", texts.any { it.contains("请输入第1空答案") })
            assertTrue("Empty inline blanks use a short numeric placeholder", texts.any { it == "1" })

            // Simulate typing into blank 0 (including trailing space to ensure spaces aren't swallowed)
            val input0 = nodes.first { it.config.getOrNull(SemanticsProperties.TestTag) == "inline_blank_input_0" }
            input0.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString("HttpServlet "))
            pump()
            assertEquals("HttpServlet", QuizRepository.selectedAnswer.getOrNull(0))

            // Simulate wrong input for blank 1 and submit
            val input1 = nodes.first { it.config.getOrNull(SemanticsProperties.TestTag) == "inline_blank_input_1" }
            input1.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString("getParam"))
            pump()
            QuizRepository.submitPracticeQuestion()
            pump()

            val postNodes = collectNodes()
            val postTexts = postNodes.flatMap { it.config.getOrNull(SemanticsProperties.Text)?.map { text -> text.text }.orEmpty() }
            val postDescs = postNodes.mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("") }
            assertFalse("Empty submitted blanks should be an empty red box, not '未填'", postTexts.any { it == "未填" })
            assertTrue("Expected blank 0 marked correct in $postDescs", postDescs.any { it.contains("第1空，答对") })
            assertTrue("Expected blank 1 marked wrong in $postDescs", postDescs.any { it.contains("第2空，答错") })
            assertTrue("Expected blank 2 marked empty in $postDescs", postDescs.any { it.contains("第3空，未填") })
        }
    }

    @Test
    fun blankQuestionWithoutMarkersFallsBackToBottomEditor() {
        val noMarkerQuestion = Question(
            id = "fallback_1",
            number = "2",
            type = QuestionType.BLANK,
            question = "请直接写出 DNS 服务默认端口号。",
            answer = listOf("53")
        )

        withPracticeScreen(noMarkerQuestion) { nodes, _ ->
            val tags = nodes.mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.toSet()
            assertFalse("Did not expect inline_blank_input_0 when no markers exist", "inline_blank_input_0" in tags)
            val allText = nodes.flatMap {
                it.config.getOrNull(SemanticsProperties.Text)?.map { t -> t.text }.orEmpty()
            }
            assertTrue(
                "Expected legacy bottom editor label in $allText",
                allText.any { it.contains("你的答案") || it.contains("请输入填空内容") }
            )
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun withPracticeScreen(
        question: Question,
        block: FallbackScope.(nodes: List<SemanticsNode>, pump: () -> Unit) -> Unit
    ) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val dispatcher = StandardTestDispatcher()
        val clock = BroadcastFrameClock()
        val uiContext = dispatcher + clock
        val recomposer = Recomposer(uiContext)
        val job = CoroutineScope(uiContext).launch { recomposer.runRecomposeAndApplyChanges() }
        val composeView = ComposeView(activity)
        val looper = shadowOf(Looper.getMainLooper())
        var frame = 0L

        fun pump() {
            repeat(4) {
                Snapshot.sendApplyNotifications()
                dispatcher.scheduler.runCurrent()
                frame += 1
                clock.sendFrame(frame * 16_000_000L)
                looper.idleFor(Duration.ofMillis(16))
                composeView.measure(
                    View.MeasureSpec.makeMeasureSpec(1880, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(3008, View.MeasureSpec.EXACTLY)
                )
                composeView.layout(0, 0, 1880, 3008)
                (composeView.getChildAt(0) as? RootForTest)?.measureAndLayoutForTest()
            }
        }

        val scope = object : FallbackScope {
            override fun collectNodes(): List<SemanticsNode> {
                val out = mutableListOf<SemanticsNode>()
                fun walk(node: SemanticsNode) {
                    out.add(node)
                    node.children.forEach(::walk)
                }
                val root = composeView.getChildAt(0) as? RootForTest
                if (root != null) walk(root.semanticsOwner.rootSemanticsNode)
                return out
            }
        }

        try {
            QuizRepository.init(activity)
            QuizRepository.banks.clear()
            QuizRepository.banks.add(
                QuizBank(
                    id = "inline_bank",
                    name = "内联填空测试",
                    questions = listOf(question)
                )
            )
            QuizRepository.selectBanks(listOf("inline_bank"))
            assertTrue(QuizRepository.startBankSegmentedPractice("inline_bank", PracticeTypeBucket.BLANK))

            composeView.setParentCompositionContext(recomposer)
            activity.setContentView(composeView)
            composeView.setContent {
                ShirohaQuizTheme {
                    PracticeScreen(temporaryBankId = "inline_bank")
                }
            }
            pump()
            scope.block(scope.collectNodes(), ::pump)
        } finally {
            composeView.disposeComposition()
            recomposer.cancel()
            job.cancel()
            dispatcher.scheduler.runCurrent()
            controller.pause().stop().destroy()
        }
    }

    private interface FallbackScope {
        fun collectNodes(): List<SemanticsNode>
    }
}
