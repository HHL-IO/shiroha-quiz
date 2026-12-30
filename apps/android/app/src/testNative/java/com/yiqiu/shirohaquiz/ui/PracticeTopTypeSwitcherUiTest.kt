package com.yiqiu.shirohaquiz.ui

import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import com.yiqiu.shirohaquiz.importer.model.Option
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
@Config(sdk = [34])
class PracticeTopTypeSwitcherUiTest {
    @After
    fun cleanup() = QuizRepository.resetForTesting()

    @Config(sdk = [34], qualifiers = "zh-rCN-sw600dp-w668dp-h1069dp-port-450dpi")
    @Test
    fun padShowsTopTypeCapsuleBarInsteadOfDropdown() {
        val tags = renderAndCollectTestTags(widthPx = 1880, heightPx = 3008)
        assertTrue("Expected PAD capsule bar in $tags", "practice_top_type_capsule_bar" in tags)
        assertFalse("Did not expect phone dropdown on PAD in $tags", "practice_top_type_dropdown" in tags)
    }

    @Config(sdk = [34], qualifiers = "zh-rCN-sw392dp-w392dp-h850dp-port-420dpi")
    @Test
    fun phoneShowsCompactDropdownInsteadOfCapsuleBar() {
        val tags = renderAndCollectTestTags(widthPx = 1029, heightPx = 2231)
        assertTrue("Expected phone dropdown in $tags", "practice_top_type_dropdown" in tags)
        assertFalse("Did not expect PAD capsule bar on phone in $tags", "practice_top_type_capsule_bar" in tags)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun renderAndCollectTestTags(widthPx: Int, heightPx: Int): Set<String> {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val dispatcher = StandardTestDispatcher()
        val clock = BroadcastFrameClock()
        val uiContext = dispatcher + clock
        val recomposer = Recomposer(uiContext)
        val job = CoroutineScope(uiContext).launch { recomposer.runRecomposeAndApplyChanges() }
        val composeView = ComposeView(activity)
        try {
            QuizRepository.init(activity)
            QuizRepository.banks.clear()
            val opts = listOf(Option("A", "对"), Option("B", "错"))
            QuizRepository.banks.add(
                QuizBank(
                    id = "ui_bank",
                    name = "UI 测试题库",
                    questions = listOf(
                        Question("j1", "1", QuestionType.JUDGE, "判断1", opts, listOf("A")),
                        Question("s1", "2", QuestionType.SINGLE, "单选1", opts, listOf("A"))
                    )
                )
            )
            QuizRepository.selectBanks(listOf("ui_bank"))
            assertTrue(QuizRepository.startBankSegmentedPractice("ui_bank", PracticeTypeBucket.JUDGE))

            composeView.setParentCompositionContext(recomposer)
            activity.setContentView(composeView)
            composeView.setContent {
                ShirohaQuizTheme {
                    PracticeScreen(temporaryBankId = "ui_bank")
                }
            }
            val looper = shadowOf(Looper.getMainLooper())
            repeat(5) {
                Snapshot.sendApplyNotifications()
                dispatcher.scheduler.runCurrent()
                clock.sendFrame((it + 1) * 16_000_000L)
                looper.idleFor(Duration.ofMillis(16))
                composeView.measure(
                    View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
                )
                composeView.layout(0, 0, widthPx, heightPx)
                (composeView.getChildAt(0) as? RootForTest)?.measureAndLayoutForTest()
            }
            val tags = mutableSetOf<String>()
            fun walk(node: SemanticsNode) {
                node.config.getOrNull(SemanticsProperties.TestTag)?.let { tags.add(it) }
                node.children.forEach(::walk)
            }
            val root = composeView.getChildAt(0) as? RootForTest
            if (root != null) {
                walk(root.semanticsOwner.rootSemanticsNode)
            }
            return tags
        } finally {
            composeView.disposeComposition()
            recomposer.cancel()
            job.cancel()
            dispatcher.scheduler.runCurrent()
            controller.pause().stop().destroy()
        }
    }
}
