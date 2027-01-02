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
import com.yiqiu.shirohaquiz.importer.assets.QuestionImportAssetExtractor
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.ui.screens.ImportScreen
import com.yiqiu.shirohaquiz.ui.screens.ImportSourceDraft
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
import java.io.File
import java.time.Duration
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-sw600dp-w668dp-h1069dp-port-450dpi")
class ImportImageWorkbenchUiTest {

    @After
    fun cleanup() = QuizRepository.resetForTesting()

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun previewRendersInlineAndReviewWorkbenchMovesDeletesAndBindsUnboundImages() {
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

        fun pump(cycles: Int = 8) {
            repeat(cycles) {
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

        fun clickByTag(tag: String) {
            val node = collectNodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            node.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            pump()
        }

        fun clickByText(label: String) {
            val node = collectNodes().first { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true &&
                    n.config.getOrNull(SemanticsActions.OnClick) != null
            }
            node.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            pump()
        }

        fun allTexts(): List<String> = collectNodes().flatMap { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
        }

        fun allTags(): Set<String> = collectNodes().mapNotNull { n ->
            n.config.getOrNull(SemanticsProperties.TestTag)
        }.toSet()

        // Create two draft images: img_0001 referenced in stem, img_0002 unbound
        val pngBytes = Base64.getDecoder().decode(ONE_PIXEL_PNG_B64)
        val f1 = File(activity.filesDir, "wb_1.png").apply { writeBytes(pngBytes) }
        val f2 = File(activity.filesDir, "wb_2.png").apply { writeBytes(pngBytes) }
        draft.importedImages.value = listOf(
            QuestionImportAssetExtractor.ExtractedImportImage(
                "[[SHIROHA_IMAGE:img_0001]]",
                QuestionImage(id = "img_0001", localPath = f1.absolutePath, sourceName = "stem.png", order = 1, width = 1, height = 1)
            ),
            QuestionImportAssetExtractor.ExtractedImportImage(
                "[[SHIROHA_IMAGE:img_0002]]",
                QuestionImage(id = "img_0002", localPath = f2.absolutePath, sourceName = "extra.png", order = 2, width = 1, height = 1)
            )
        )
        draft.rawText.value = "1. 看图作答 [[SHIROHA_IMAGE:img_0001]]\nA. 甲\nB. 乙\n答案：A\n解析：示例解析"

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

            // Draft thumbnail strip visible on import input page
            assertTrue("Draft thumbnail strip should be rendered", "import_draft_thumbnails" in allTags())

            // Parse text and wait for background Dispatchers.Default parse
            clickByTag("import_start_parse_button")
            repeat(20) {
                Thread.sleep(30)
                pump(3)
                if (allTexts().any { it.contains("进入沉浸核对") }) return@repeat
            }

            // Quick preview should render inline image card instead of raw marker text
            assertTrue("Inline preview card should exist", "question_inline_image_img_0001" in allTags())

            // Enter immersive review
            clickByText("进入沉浸核对")
            pump(10)

            // Unbound pool shows img_0002 and binds cleanly to analysis
            assertTrue("Unbound images card should be visible", "review_unbound_images_card" in allTags())
            assertTrue("WYSIWYG preview card should be visible", "review_wysiwyg_preview_card" in allTags())
            assertTrue("Workbench card should be visible", "review_images_workbench_card" in allTags())

            clickByTag("unbound_bind_analysis_0")
            assertFalse("Unbound card should disappear after binding last unbound image", "review_unbound_images_card" in allTags())
            assertTrue("img_0002 should now be labeled as analysis", allTexts().any { it.contains("img_0002") && it.contains("解析") })

            // Move img_0001 from stem to analysis
            clickByTag("review_image_toggle_role_img_0001")
            assertTrue("img_0001 should now be labeled as analysis", allTexts().any { it.contains("img_0001") && it.contains("解析") })

            // Delete img_0001 and verify marker cleaned from editors
            clickByTag("review_image_delete_img_0001")
            pump(10)
            assertFalse("img_0001 meta should be removed after delete", "review_image_meta_img_0001" in allTags())
            val remainingMatches = (allTexts() + collectNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.EditableText)?.text })
                .filter { it.contains("[[SHIROHA_IMAGE:img_0001]]") }
            assertFalse(
                "img_0001 marker should not remain in editable fields or preview, found: $remainingMatches",
                remainingMatches.isNotEmpty()
            )
        } finally {
            f1.delete()
            f2.delete()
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
    }
}
