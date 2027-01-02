package com.yiqiu.shirohaquiz.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.ui.screens.ImportScreen
import com.yiqiu.shirohaquiz.ui.screens.ImportSourceDraft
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
class ImportPasteUiTest {
    @After
    fun cleanup() = QuizRepository.resetForTesting()

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun pastingRichHtmlConvertsTableInputsAndImagesThenClearDraftsRemovesMarkers() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val dispatcher = StandardTestDispatcher()
        val clock = BroadcastFrameClock()
        val uiContext = dispatcher + clock
        val recomposer = Recomposer(uiContext)
        val job = CoroutineScope(uiContext).launch { recomposer.runRecomposeAndApplyChanges() }
        val composeView = ComposeView(activity)
        val looper = shadowOf(Looper.getMainLooper())
        val draft = ImportSourceDraft()
        var frame = 0L

        fun pump() {
            repeat(6) {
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

        fun collectNodes(): List<SemanticsNode> {
            val out = mutableListOf<SemanticsNode>()
            fun walk(node: SemanticsNode) {
                out.add(node)
                node.children.forEach(::walk)
            }
            (composeView.getChildAt(0) as? RootForTest)?.let { walk(it.semanticsOwner.rootSemanticsNode) }
            return out
        }

        fun click(tag: String) {
            val node = collectNodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            node.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            pump()
        }

        val html = """
            <p>阅读下表并补全空位：<img src="$PNG_DATA_URI" alt="E-R图"></p>
            <table><tr><th>关系</th><th>主码</th></tr><tr><td>运动员</td><td><input type="text"></td></tr></table>
            <p><img src="https://example.edu.cn/fig.png" alt="外链图"></p>
        """.trimIndent()
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newHtmlText("题目", "纯文本兜底", html))

        try {
            QuizRepository.init(activity)
            composeView.setParentCompositionContext(recomposer)
            activity.setContentView(composeView)
            composeView.setContent {
                ShirohaQuizTheme {
                    ImportScreen(
                        sourceDraft = draft,
                        onImportSaved = {},
                        onOpenPreference = {},
                        onOpenDocumentRecognition = {}
                    )
                }
            }
            pump()

            click("import_paste_button")

            val text = draft.rawText.value
            assertTrue("Should contain inline image marker: $text", text.contains("[[SHIROHA_IMAGE:img_0001]]"))
            assertTrue("Should contain remote pending marker: $text", text.contains("[[SHIROHA_IMAGE:img_0002]]"))
            assertTrue("Should convert table to markdown: $text", text.contains("| 关系 | 主码 |"))
            assertTrue("Should convert input to blank: $text", text.contains("____"))
            assertEquals("Inline data image should be ingested to disk", 1, draft.importedImages.value.size)

            val texts = collectNodes().flatMap { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
            }
            assertTrue("Pending refill chip should be visible in $texts", texts.any { it.contains("就绪 1 张") && it.contains("待补图 1 张") })

            click("import_clear_drafts")
            assertFalse("Markers should be removed after clearing drafts", draft.rawText.value.contains("SHIROHA_IMAGE"))
            assertTrue("Draft images should be cleared", draft.importedImages.value.isEmpty())
        } finally {
            composeView.disposeComposition()
            recomposer.cancel()
            job.cancel()
            dispatcher.scheduler.runCurrent()
            controller.pause().stop().destroy()
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun editingRawTextAfterPastingImagePreservesDraftImages() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val dispatcher = StandardTestDispatcher()
        val clock = BroadcastFrameClock()
        val uiContext = dispatcher + clock
        val recomposer = Recomposer(uiContext)
        val job = CoroutineScope(uiContext).launch { recomposer.runRecomposeAndApplyChanges() }
        val composeView = ComposeView(activity)
        val looper = shadowOf(Looper.getMainLooper())
        val draft = ImportSourceDraft()
        var frame = 0L

        fun pump() {
            repeat(6) {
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

        fun collectNodes(): List<SemanticsNode> {
            val out = mutableListOf<SemanticsNode>()
            fun walk(node: SemanticsNode) {
                out.add(node)
                node.children.forEach(::walk)
            }
            (composeView.getChildAt(0) as? RootForTest)?.let { walk(it.semanticsOwner.rootSemanticsNode) }
            return out
        }

        val html = """<p>1. 读图选择：<img src="$PNG_DATA_URI" alt="电路图"></p><p>A. 甲</p><p>B. 乙</p>"""
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newHtmlText("题目", "纯文本兜底", html))

        try {
            QuizRepository.init(activity)
            composeView.setParentCompositionContext(recomposer)
            activity.setContentView(composeView)
            composeView.setContent {
                ShirohaQuizTheme {
                    ImportScreen(
                        sourceDraft = draft,
                        onImportSaved = {},
                        onOpenPreference = {},
                        onOpenDocumentRecognition = {}
                    )
                }
            }
            pump()

            val pasteBtn = collectNodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == "import_paste_button" }
            pasteBtn.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            pump()
            assertEquals(1, draft.importedImages.value.size)

            val editor = collectNodes().first { it.config.getOrNull(SemanticsActions.SetText) != null }
            val updated = draft.rawText.value + "\n答案：A"
            editor.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString(updated))
            pump()

            assertEquals("Editing raw text must not clear pasted draft images", 1, draft.importedImages.value.size)
            assertTrue(draft.rawText.value.contains("[[SHIROHA_IMAGE:img_0001]]"))
            assertTrue(draft.rawText.value.contains("答案：A"))
        } finally {
            composeView.disposeComposition()
            recomposer.cancel()
            job.cancel()
            dispatcher.scheduler.runCurrent()
            controller.pause().stop().destroy()
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun compactPasteCardExpandsAdvancedToolsAndGuardsUnconfiguredVisionImport() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val dispatcher = StandardTestDispatcher()
        val clock = BroadcastFrameClock()
        val uiContext = dispatcher + clock
        val recomposer = Recomposer(uiContext)
        val job = CoroutineScope(uiContext).launch { recomposer.runRecomposeAndApplyChanges() }
        val composeView = ComposeView(activity)
        val looper = shadowOf(Looper.getMainLooper())
        val draft = ImportSourceDraft()
        var frame = 0L

        fun pump() {
            repeat(6) {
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
            composeView.setParentCompositionContext(recomposer)
            activity.setContentView(composeView)
            composeView.setContent {
                ShirohaQuizTheme {
                    ImportScreen(
                        sourceDraft = draft,
                        onImportSaved = {},
                        onOpenPreference = {},
                        onOpenDocumentRecognition = {}
                    )
                }
            }
            pump()

            assertTrue("Vision button should be visible", "import_vision_recognize" in tags())
            assertFalse("Demo bank button should start collapsed", "import_load_image_demo_bank" in tags())
            assertFalse("Cleanup button should start collapsed", "import_cleanup_orphans" in tags())

            click("import_paste_advanced_toggle")
            assertTrue("Demo bank button should show when expanded", "import_load_image_demo_bank" in tags())
            assertTrue("Cleanup button should show when expanded", "import_cleanup_orphans" in tags())

            click("import_vision_recognize")
            val texts = collectNodes().flatMap { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
            }
            assertTrue(
                "Unconfigured AI vision click should show guidance without crashing, got: $texts",
                texts.any { it.contains("AI 识图录题") && it.contains("Vision") }
            )
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            assertTrue("AI config prompt dialog should be shown", dialog != null && dialog.isShowing)
        } finally {
            composeView.disposeComposition()
            recomposer.cancel()
            job.cancel()
            dispatcher.scheduler.runCurrent()
            controller.pause().stop().destroy()
        }
    }

    companion object {
        private const val ONE_PIXEL_PNG_B64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAC0lEQVR4nGNgAAIAAAUAAXpeqz8AAAAASUVORK5CYII="
        private const val PNG_DATA_URI = "data:image/png;base64,$ONE_PIXEL_PNG_B64"
    }
}
