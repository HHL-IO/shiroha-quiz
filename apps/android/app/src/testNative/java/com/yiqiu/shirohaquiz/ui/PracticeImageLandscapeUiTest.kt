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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.importer.model.QuestionType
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class PracticeImageLandscapeUiTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun cleanup() = QuizRepository.resetForTesting()

    @OptIn(ExperimentalComposeUiApi::class)
    @Config(sdk = [34], qualifiers = "zh-rCN-sw600dp-w1069dp-h668dp-land-450dpi")
    @Test
    fun landscapeAnalysisRendersInlineImageAndPinDockSwitchesThreeModes() {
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
            repeat(8) {
                Snapshot.sendApplyNotifications()
                dispatcher.scheduler.runCurrent()
                frame += 1
                clock.sendFrame(frame * 16_000_000L)
                looper.idleFor(Duration.ofMillis(16))
                composeView.measure(
                    View.MeasureSpec.makeMeasureSpec(3008, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1880, View.MeasureSpec.EXACTLY)
                )
                composeView.layout(0, 0, 3008, 1880)
                (composeView.getChildAt(0) as? RootForTest)?.measureAndLayoutForTest()
            }
        }

        fun collectNodes(): List<SemanticsNode> {
            val out = mutableListOf<SemanticsNode>()
            fun walk(node: SemanticsNode) {
                out.add(node)
                node.children.forEach(::walk)
            }
            (composeView.getChildAt(0) as? RootForTest)?.let { walk(it.semanticsOwner.rootSemanticsNode) }
            return out
        }

        fun tags(): Set<String> = collectNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.toSet()

        fun click(tag: String) {
            val node = collectNodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            node.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            pump()
        }

        try {
            QuizRepository.init(activity)
            QuizRepository.banks.clear()
            val stemFile = tempFolder.newFile("stem_pic.png").apply {
                writeBytes(Base64.getDecoder().decode(PNG_B64))
            }
            val analysisFile = tempFolder.newFile("analysis_pic.png").apply {
                writeBytes(Base64.getDecoder().decode(PNG_B64))
            }
            val q = Question(
                id = "q_img_1",
                number = "1",
                type = QuestionType.SINGLE,
                question = "观察下图作答：\n[[SHIROHA_IMAGE:img_0001]]",
                options = listOf(Option("A", "选项甲"), Option("B", "选项乙")),
                answer = listOf("A"),
                analysis = "解析依据下图：\n[[SHIROHA_IMAGE:img_0002]]",
                images = listOf(
                    QuestionImage(id = "img_0001", localPath = stemFile.absolutePath, order = 1, width = 1, height = 1),
                    QuestionImage(id = "img_0002", localPath = analysisFile.absolutePath, order = 2, width = 1, height = 1)
                )
            )
            val q2 = q.copy(
                id = "q_img_2",
                number = "2",
                question = "第二题（无图）",
                images = emptyList()
            )
            QuizRepository.importBank(activity, "横屏图文测试库", listOf(q, q2), "默认分组")
            val bank = QuizRepository.banks.first { it.name == "横屏图文测试库" }
            assertTrue(
                QuizRepository.startPracticeSession(
                    questionCount = 2,
                    allowedTypes = setOf(QuestionType.SINGLE),
                    sourceQuestions = bank.questions,
                    sourceLabel = bank.name,
                    randomize = false
                )
            )

            composeView.setParentCompositionContext(recomposer)
            activity.setContentView(composeView)
            composeView.setContent {
                ShirohaQuizTheme {
                    PracticeScreen(temporaryBankId = bank.id)
                }
            }
            pump()

            assertTrue("Stem inline image should render in landscape", "question_inline_image_img_0001_image" in tags())
            assertFalse("Analysis image must stay hidden before submit", "question_inline_image_img_0002_image" in tags())

            click("question_inline_image_img_0001_pin")
            assertTrue("Image-corner action should open the floating dock", "question_pin_dock" in tags())
            assertTrue("Floating mode should be selected directly from the image", "pin_mode_float" !in tags())
            assertFalse("Floating dock must replace the duplicate inline stem image", "question_inline_image_img_0001_image" in tags())
            assertFalse("Floating mode should hide the practice heading", "practice_mode_heading" in tags())

            // 吸顶与分栏也复用浮窗内容，因此题干原位不应保留重复图。
            click("pin_mode_sticky")
            assertFalse("Sticky dock must also replace the inline stem image", "question_inline_image_img_0001_image" in tags())
            assertTrue("Sticky mode should expose split mode on a wide landscape display", "pin_mode_split" in tags())

            // 切换到横屏分栏（左图右题）
            click("pin_mode_split")
            assertTrue("Already split so split button hidden", "pin_mode_split" !in tags())
            assertFalse("Split dock must not duplicate the inline stem image", "question_inline_image_img_0001_image" in tags())
            assertTrue("pin_mode_float" in tags())

            // 提交答案后横屏右侧解析面板原位渲染解析图，且不泄露进题干
            QuizRepository.toggleAnswer("A", false)
            QuizRepository.submitPracticeQuestion()
            pump()

            assertTrue("Landscape right pane must render analysis inline image", "question_inline_image_img_0002_image" in tags())
            assertFalse("Stem image must remain hidden while the comparison dock is active", "question_inline_image_img_0001_image" in tags())

            val dockNode = collectNodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == "question_pin_dock" }
            val desc = dockNode.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("") { it }
                ?: ""
            assertTrue("Expected effective mode in dock description: $desc", desc.contains("分栏") || desc.contains("模式"))
        } finally {
            composeView.disposeComposition()
            recomposer.cancel()
            job.cancel()
            dispatcher.scheduler.runCurrent()
            controller.pause().stop().destroy()
        }
    }

    companion object {
        private const val PNG_B64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAC0lEQVR4nGNgAAIAAAUAAXpeqz8AAAAASUVORK5CYII="
    }
}
