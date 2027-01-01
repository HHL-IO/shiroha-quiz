package com.yiqiu.shirohaquiz.ui

import android.os.Looper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.ui.components.QuestionImageLightboxContent
import com.yiqiu.shirohaquiz.ui.components.trimQuestionImageWhitespace
import com.yiqiu.shirohaquiz.ui.components.QuestionRichContent
import com.yiqiu.shirohaquiz.ui.theme.ShirohaQuizTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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
import java.time.Duration
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-sw600dp-w668dp-h1069dp-port-450dpi")
class QuestionImageUiTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun pngImage(id: String, order: Int = 1): QuestionImage {
        val file = tempFolder.newFile("$id.png")
        file.writeBytes(Base64.getDecoder().decode(ONE_PIXEL_PNG_B64))
        return QuestionImage(
            id = id,
            localPath = file.absolutePath,
            sourceName = "$id.png",
            order = order,
            width = 1,
            height = 1,
            sizeBytes = file.length()
        )
    }

    @Test
    fun inlineMarkerRendersImageCardAndNeverShowsRawMarkerText() {
        val img1 = pngImage("img_0001")
        withComposeContent({
            ShirohaQuizTheme {
                QuestionRichContent(
                    text = "看图 [[SHIROHA_IMAGE:img_0001]] 作答",
                    images = listOf(img1)
                )
            }
        }) { scope ->
            val tags = scope.tags()
            assertTrue("Expected inline image card in $tags", "question_inline_image_img_0001_image" in tags)
            assertFalse("Referenced image must not duplicate at tail", "question_tail_image_0_image" in tags)
            val allTexts = scope.texts().joinToString("\n")
            assertFalse("Raw marker text must not leak", allTexts.contains("SHIROHA_IMAGE"))
        }
    }

    @Test
    fun previewUsesWideImageViewportAndKeepsFloatActionSubtle() {
        val source = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.WHITE)
            Canvas(this).drawRect(
                250f,
                95f,
                550f,
                305f,
                Paint().apply { color = android.graphics.Color.BLACK }
            )
        }
        val file = tempFolder.newFile("wide_chart.png")
        file.outputStream().use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val image = QuestionImage(
            id = "wide_chart",
            localPath = file.absolutePath,
            sourceName = "wide_chart.png",
            order = 1,
            width = source.width,
            height = source.height
        )

        withComposeContent({
            ShirohaQuizTheme {
                QuestionRichContent(
                    text = "看图 [[SHIROHA_IMAGE:wide_chart]]",
                    images = listOf(image),
                    onPinImage = {}
                )
            }
        }) { scope ->
            val imageWidth = scope.width("question_inline_image_wide_chart_image")
            val imageHeight = scope.height("question_inline_image_wide_chart_image")
            assertTrue("Cropped preview should use nearly the full card width: $imageWidth", imageWidth > 1300f)
            assertTrue(
                "Preview height should follow cropped content aspect ratio: $imageHeight x $imageWidth",
                imageHeight > imageWidth * 0.5f
            )

            val pinWidth = scope.width("question_inline_image_wide_chart_pin")
            assertTrue("Image-corner action should be a small icon target: $pinWidth", pinWidth <= 140f)
            assertFalse("Floating action should not show a large text pill", scope.texts().contains("悬浮"))
        }
    }

    @Test
    fun analysisImageIsIsolatedFromStemAndRenderedOnlyInAnalysis() {
        val img1 = pngImage("img_0001", 1)
        val img2 = pngImage("img_0002", 2)
        val images = listOf(img1, img2)
        val analysis = "解析配图 [[SHIROHA_IMAGE:img_0002]]"

        withComposeContent({
            ShirohaQuizTheme {
                QuestionRichContent(
                    text = "题干配图 [[SHIROHA_IMAGE:img_0001]]",
                    images = images,
                    excludeText = analysis
                )
            }
        }) { scope ->
            val tags = scope.tags()
            assertTrue(tags.contains("question_inline_image_img_0001_image"))
            assertFalse("Analysis image must stay hidden before submission", tags.any { it.contains("img_0002") || it.startsWith("question_tail_image_") })
        }

        withComposeContent({
            ShirohaQuizTheme {
                QuestionRichContent(text = analysis, images = images)
            }
        }) { scope ->
            val tags = scope.tags()
            assertTrue("Analysis rendering should show its own image", "question_inline_image_img_0002_image" in tags)
        }
    }

    @Test
    fun legacyUnreferencedImageFallsBackToTailOnce() {
        val img1 = pngImage("img_0001")
        withComposeContent({
            ShirohaQuizTheme {
                QuestionRichContent(text = "旧版无 marker 题干", images = listOf(img1))
            }
        }) { scope ->
            val tags = scope.tags()
            assertTrue("Legacy tail image should still render", "question_tail_image_0_image" in tags)
            assertFalse(tags.any { it.startsWith("question_inline_image_") })
        }
    }

    @Test
    fun floatingImageCanBeHiddenWithoutLeakingMarkersOrMetadata() {
        val img = pngImage("img_hidden")
        withComposeContent({
            ShirohaQuizTheme {
                QuestionRichContent(
                    text = "看图 [[SHIROHA_IMAGE:img_hidden]] 继续作答",
                    images = listOf(img),
                    showImages = false,
                    showMeta = false
                )
            }
        }) { scope ->
            assertFalse(scope.tags().any { it.startsWith("question_inline_image_") })
            assertFalse(scope.tags().any { it.startsWith("question_tail_image_") })
            val text = scope.texts().joinToString("\n")
            assertTrue(text.contains("看图"))
            assertTrue(text.contains("继续作答"))
            assertFalse(text.contains("SHIROHA_IMAGE"))
            assertFalse(text.contains("1×1"))
        }
    }

    @Test
    fun missingMarkerShowsErrorChipInsteadOfRawMarker() {
        withComposeContent({
            ShirohaQuizTheme {
                QuestionRichContent(text = "见图 [[SHIROHA_IMAGE:img_9999]]", images = emptyList())
            }
        }) { scope ->
            val tags = scope.tags()
            assertTrue("Expected missing chip tag in $tags", "question_image_missing_img_9999" in tags)
            assertTrue(scope.texts().any { it.contains("[图片缺失：img_9999]") })
            assertFalse(scope.texts().any { it.contains("[[SHIROHA_IMAGE:img_9999]]") })
        }
    }

    @Test
    fun lightboxButtonsDriveZoomStatePagingAndDismiss() {
        val img1 = pngImage("img_0001", 1)
        val img2 = pngImage("img_0002", 2)
        var dismissed = false
        withComposeContent({
            ShirohaQuizTheme {
                QuestionImageLightboxContent(
                    images = listOf(img1, img2),
                    startIndex = 0,
                    onDismiss = { dismissed = true }
                )
            }
        }) { scope ->
            assertTrue(
                "The image viewport should use the full display width instead of reserving a side toolbar",
                scope.width("lightbox_backdrop") >= 1800f
            )
            assertEquals("100%", scope.tagText("lightbox_zoom_label"))
            assertTrue(scope.tagText("lightbox_title").contains("(1/2)"))

            scope.click("lightbox_zoom_in")
            assertEquals("125%", scope.tagText("lightbox_zoom_label"))
            scope.click("lightbox_zoom_out")
            assertEquals("100%", scope.tagText("lightbox_zoom_label"))

            assertFalse(scope.isSelected("lightbox_invert"))
            scope.click("lightbox_invert")
            assertTrue(scope.isSelected("lightbox_invert"))

            assertEquals("白底", scope.nodeText("lightbox_plate"))
            scope.click("lightbox_plate")
            assertEquals("深底", scope.nodeText("lightbox_plate"))

            scope.click("lightbox_next")
            assertTrue(scope.tagText("lightbox_title").contains("(2/2)"))
            scope.click("lightbox_prev")
            assertTrue(scope.tagText("lightbox_title").contains("(1/2)"))

            scope.click("lightbox_close")
            assertTrue("Close button must invoke onDismiss", dismissed)
        }
    }

    @Test
    fun longPressImageShowsMetadataSaveAndShareActions() {
        val img = pngImage("img_long_press")
        withComposeContent({
            ShirohaQuizTheme {
                QuestionImageLightboxContent(images = listOf(img), startIndex = 0, onDismiss = {})
            }
        }) { scope ->
            assertFalse("Image details stay hidden until long press", "lightbox_image_actions" in scope.tags())
            scope.longClick("lightbox_image")
            assertTrue("Long press should show image details", "lightbox_image_actions" in scope.tags())
            assertTrue("Save action should be available", "lightbox_save" in scope.tags())
            assertTrue("Share action should be available", "lightbox_share" in scope.tags())
        }
    }

    @Test
    fun tappingLightboxBlankAreaDismissesIt() {
        val img = pngImage("img_backdrop")
        var dismissed = false
        withComposeContent({
            ShirohaQuizTheme {
                QuestionImageLightboxContent(
                    images = listOf(img),
                    startIndex = 0,
                    onDismiss = { dismissed = true }
                )
            }
        }) { scope ->
            scope.click("lightbox_backdrop")
            assertTrue("Tap on the blank viewing area should close the lightbox", dismissed)
        }
    }

    @Test
    fun displayImageTrimsLargeWhiteMarginsWithoutMutatingSource() {
        val source = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        source.eraseColor(android.graphics.Color.WHITE)
        Canvas(source).drawRect(110f, 55f, 290f, 145f, Paint().apply { color = android.graphics.Color.BLACK })

        val trimmed = trimQuestionImageWhitespace(source)

        assertTrue("Large side margins should be trimmed for display", trimmed.width < source.width * 0.7f)
        assertTrue(trimmed.height < source.height * 0.7f)
        assertEquals("Original image remains intact", 400, source.width)
        assertEquals("Original image remains intact", 200, source.height)
    }

    @Test
    fun displayImageTrimsTransparentMarginsWithoutTurningThemIntoContent() {
        val source = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        source.eraseColor(android.graphics.Color.TRANSPARENT)
        Canvas(source).drawRect(100f, 50f, 300f, 150f, Paint().apply { color = android.graphics.Color.BLACK })

        val trimmed = trimQuestionImageWhitespace(source)

        assertTrue("Transparent side margins should be removed", trimmed.width < source.width * 0.7f)
        assertTrue("Transparent top and bottom margins should be removed", trimmed.height < source.height * 0.7f)
        assertEquals("Transparent canvas is preserved in the source asset", 400, source.width)
        assertEquals("Transparent canvas is preserved in the source asset", 200, source.height)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun withComposeContent(
        content: @Composable () -> Unit,
        block: (ComposeScope) -> Unit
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

        val scope = ComposeScope(::collectNodes, ::pump)
        try {
            composeView.setParentCompositionContext(recomposer)
            activity.setContentView(composeView)
            composeView.setContent { content() }
            pump()
            block(scope)
        } finally {
            composeView.disposeComposition()
            recomposer.cancel()
            job.cancel()
            dispatcher.scheduler.runCurrent()
            controller.pause().stop().destroy()
        }
    }

    private class ComposeScope(
        private val collectNodes: () -> List<SemanticsNode>,
        private val pump: () -> Unit
    ) {
        fun tags(): Set<String> = collectNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.toSet()

        fun texts(): List<String> = collectNodes().flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
        }

        private fun nodeByTag(tag: String): SemanticsNode =
            collectNodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
                ?: error("Missing semantics tag $tag in ${tags()}")

        fun tagText(tag: String): String {
            val node = nodeByTag(tag)
            return node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
        }

        fun nodeText(tag: String): String = tagText(tag)

        fun width(tag: String): Float = nodeByTag(tag).boundsInRoot.width

        fun height(tag: String): Float = nodeByTag(tag).boundsInRoot.height

        fun isSelected(tag: String): Boolean = nodeByTag(tag).config.getOrNull(SemanticsProperties.Selected) == true

        fun click(tag: String) {
            val node = collectNodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
                ?: error("Missing click node $tag in ${tags()}")
            node.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
                ?: error("Node $tag has no click action: ${node.config}")
            pump()
        }

        fun longClick(tag: String) {
            val node = collectNodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
                ?: error("Missing long-click node $tag in ${tags()}")
            node.config.getOrNull(SemanticsActions.OnLongClick)?.action?.invoke()
                ?: error("Node $tag has no long-click action: ${node.config}")
            pump()
        }
    }

    companion object {
        private const val ONE_PIXEL_PNG_B64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAC0lEQVR4nGNgAAIAAAUAAXpeqz8AAAAASUVORK5CYII="
    }
}
