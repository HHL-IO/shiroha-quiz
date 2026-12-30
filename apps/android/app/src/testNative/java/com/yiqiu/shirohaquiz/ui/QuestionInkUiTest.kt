package com.yiqiu.shirohaquiz.ui

import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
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
import com.yiqiu.shirohaquiz.ui.components.InkSizePreset
import com.yiqiu.shirohaquiz.ui.components.QuestionInkController
import com.yiqiu.shirohaquiz.ui.components.QuestionInkScratchPad
import com.yiqiu.shirohaquiz.ui.components.QuestionInkToolbar
import com.yiqiu.shirohaquiz.ui.theme.ShirohaQuizTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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
class QuestionInkUiTest {

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun inkToolbarExpandsSwitchesToolsModesAndTogglesScratchPad() {
        val controller = QuestionInkController(emptyList()) { true }
        controller.changeEnabled(false)
        controller.changeFingerMode(false)
        controller.changeScratchExpanded(false)

        val activityController = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = activityController.get()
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

        fun nodes(): List<SemanticsNode> {
            val out = mutableListOf<SemanticsNode>()
            fun walk(node: SemanticsNode) {
                out.add(node)
                node.children.forEach(::walk)
            }
            (composeView.getChildAt(0) as? RootForTest)?.let { walk(it.semanticsOwner.rootSemanticsNode) }
            return out
        }

        fun tags(): Set<String> = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.toSet()

        fun clickTag(tag: String) {
            val target = nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            target.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            pump()
        }

        try {
            composeView.setParentCompositionContext(recomposer)
            activity.setContentView(composeView)
            composeView.setContent {
                ShirohaQuizTheme {
                    Column {
                        QuestionInkToolbar(controller = controller, showForDevice = true)
                        QuestionInkScratchPad(controller = controller, showForDevice = true)
                    }
                }
            }
            pump()

            assertTrue("Expected collapsed toggle pill in ${tags()}", "ink_toggle_pill" in tags())
            assertFalse("Toolbar should be collapsed initially", "ink_toolbar_card" in tags())
            assertFalse("Scratch pad should be hidden initially", "ink_scratch_pad" in tags())

            clickTag("ink_toggle_pill")
            assertTrue(controller.enabled)
            assertTrue("ink_toolbar_card" in tags())
            assertFalse("Scratch pad stays collapsed until toggled", "ink_scratch_pad" in tags())

            clickTag("ink_tool_marker")
            assertEquals("marker", controller.tool.name.lowercase())

            clickTag("ink_size_2")
            assertEquals(InkSizePreset.BOLD, controller.sizePreset)

            clickTag("ink_mode_toggle")
            assertTrue(controller.drawWithFinger)

            clickTag("ink_scratch_toggle")
            assertTrue(controller.scratchExpanded)
            assertTrue("ink_scratch_pad" in tags())

            clickTag("ink_close_button")
            assertFalse(controller.enabled)
            assertTrue("ink_toggle_pill" in tags())
        } finally {
            controller.changeEnabled(false)
            controller.changeFingerMode(false)
            controller.changeScratchExpanded(false)
            composeView.disposeComposition()
            recomposer.cancel()
            job.cancel()
            dispatcher.scheduler.runCurrent()
            activityController.pause().stop().destroy()
        }
    }
}
