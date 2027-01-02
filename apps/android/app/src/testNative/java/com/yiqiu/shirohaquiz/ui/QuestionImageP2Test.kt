package com.yiqiu.shirohaquiz.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.yiqiu.shirohaquiz.importer.assets.QuestionImportAssetExtractor
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.QuestionImageComparePrefsStore
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.ui.components.QuestionImageLightboxContent
import com.yiqiu.shirohaquiz.ui.components.QuestionImagePinDock
import com.yiqiu.shirohaquiz.ui.components.QuestionImageLightboxState
import com.yiqiu.shirohaquiz.ui.components.QuestionPinDockController
import com.yiqiu.shirohaquiz.ui.screens.BankReviewScreen
import com.yiqiu.shirohaquiz.ui.screens.EditorImagePasteSupport
import com.yiqiu.shirohaquiz.ui.screens.IMAGE_DEMO_GROUP_NAME
import com.yiqiu.shirohaquiz.ui.screens.ImportSourceDraft
import com.yiqiu.shirohaquiz.ui.screens.loadImageDemoBank
import com.yiqiu.shirohaquiz.ui.text.QuestionImageComparePrefs
import com.yiqiu.shirohaquiz.ui.text.QuestionImagePinMode
import com.yiqiu.shirohaquiz.ui.theme.ShirohaQuizTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
@Config(sdk = [34], qualifiers = "zh-rCN-sw600dp-w668dp-h1069dp-port-450dpi")
class QuestionImageP2Test {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun cleanup() {
        QuizRepository.resetForTesting()
    }

    private fun pngFile(name: String): File {
        val file = tempFolder.newFile(name)
        file.writeBytes(Base64.getDecoder().decode(ONE_PIXEL_PNG_B64))
        return file
    }

    private fun image(id: String, file: File, order: Int = 1) = QuestionImage(
        id = id,
        localPath = file.absolutePath,
        sourceName = "$id.png",
        order = order,
        width = 1,
        height = 1,
        sizeBytes = file.length()
    )

    @Test
    fun pinDockControllerKeepsZoomForSameSetAndClosesOnImagelessQuestion() {
        val c = QuestionPinDockController()
        val img1 = image("img_0001", pngFile("c1.png"), 1)
        val img2 = image("img_0002", pngFile("c2.png"), 2)
        c.open(listOf(img1, img2), 0)
        assertTrue(c.pinned)
        c.next()
        assertEquals(1, c.index)
        c.updateZoomState(QuestionImageLightboxState().zoomBy(0.5f))
        assertEquals(150, c.zoomState.zoomPercent)

        // 同一组图同步：保留页码与缩放
        c.syncWithQuestion(listOf(img1, img2))
        assertEquals(1, c.index)
        assertEquals(150, c.zoomState.zoomPercent)

        // 换成另一组图：重置页码与缩放
        c.syncWithQuestion(listOf(img2))
        assertEquals(0, c.index)
        assertEquals(100, c.zoomState.zoomPercent)

        // 切到无图题：收起对照
        c.syncWithQuestion(emptyList())
        assertFalse(c.pinned)
        assertTrue(c.images.isEmpty())
    }

    @Test
    fun newFloatingDockStartsBesideQuestionAtRightAndStaysInViewport() {
        val c = QuestionPinDockController()
        c.placeFloatDockAtRight(
            containerW = 1880,
            containerH = 3008,
            dockW = 900,
            dockH = 500,
            density = 2.8125f
        )
        assertTrue("New float should open at right side", c.floatOffset.x > 800)
        assertTrue("Float should sit below the title area", c.floatOffset.y > 300)
        assertTrue(c.floatOffset.x + 900 <= 1880)
        assertTrue(c.floatOffset.y + 500 <= 3008)
    }

    @Test
    fun pinDockComposableSupportsModeSwitchCollapsePagingAndAppearance() {
        val img1 = image("img_0001", pngFile("p1.png"), 1)
        val img2 = image("img_0002", pngFile("p2.png"), 2)
        var selectedMode: QuestionImagePinMode? = null
        val dockWidth = androidx.compose.runtime.mutableStateOf(660.dp)
        var fullscreenAt = -1
        var closed = false
        val zoomHolder = androidx.compose.runtime.mutableStateOf(QuestionImageLightboxState())
        val indexHolder = androidx.compose.runtime.mutableStateOf(0)
        val collapsedHolder = androidx.compose.runtime.mutableStateOf(false)
        val whiteHolder = androidx.compose.runtime.mutableStateOf(true)
        val invertHolder = androidx.compose.runtime.mutableStateOf(false)

        withComposeContent({
            ShirohaQuizTheme {
                val z by zoomHolder
                val idx by indexHolder
                val collapsed by collapsedHolder
                val white by whiteHolder
                val invert by invertHolder
                QuestionImagePinDock(
                    modifier = Modifier.width(dockWidth.value),
                    images = listOf(img1, img2),
                    index = idx,
                    zoomState = z,
                    effectiveMode = QuestionImagePinMode.STICKY,
                    whitePlate = white,
                    inverted = invert,
                    collapsed = collapsed,
                    canSplit = true,
                    onSelectMode = { selectedMode = it },
                    onWhitePlateChange = { whiteHolder.value = it },
                    onInvertedChange = { invertHolder.value = it },
                    onIndexChange = { indexHolder.value = it; zoomHolder.value = QuestionImageLightboxState() },
                    onZoomStateChange = { zoomHolder.value = it },
                    onCollapseChange = { collapsedHolder.value = it },
                    onOpenFullscreen = { fullscreenAt = it },
                    onClose = { closed = true }
                )
            }
        }) { scope ->
            assertTrue("pin_image" in scope.tags())
            assertTrue("pin_mode_split" in scope.tags())
            assertTrue("pin_mode_float" in scope.tags())
            assertFalse("pin_mode_sticky" in scope.tags())

            fun checkHeader(vararg actions: String) {
                val close = scope.bounds("pin_close")
                for (tag in listOf("pin_title", "pin_collapse") + actions) {
                    val bounds = scope.bounds(tag)
                    assertTrue("$tag must be visible", bounds.width > 0f)
                    assertEquals(tag, close.center.y, bounds.center.y, 1f)
                }
                assertTrue(scope.bounds("pin_collapse").right <= close.left)
                assertTrue(close.right <= scope.bounds("question_pin_dock").right)
            }
            checkHeader("pin_zoom_in", "pin_fit", "pin_fullscreen", "pin_mode_float")
            dockWidth.value = 320.dp
            scope.refresh()
            checkHeader("pin_prev", "pin_zoom_out", "pin_zoom_in")

            scope.click("pin_zoom_in")
            assertEquals("125%", scope.tagText("pin_zoom_label"))
            scope.click("pin_next")
            assertTrue(scope.tagText("pin_title").contains("2/2"))
            assertEquals("100%", scope.tagText("pin_zoom_label"))

            assertFalse(scope.isSelected("pin_invert"))
            scope.click("pin_invert")
            assertTrue(scope.isSelected("pin_invert"))
            scope.click("pin_plate")
            assertEquals("深底", scope.tagText("pin_plate"))

            scope.click("pin_fullscreen")
            assertEquals(1, fullscreenAt)

            scope.click("pin_mode_float")
            assertEquals(QuestionImagePinMode.FLOAT, selectedMode)
            scope.click("pin_mode_split")
            assertEquals(QuestionImagePinMode.SPLIT, selectedMode)

            scope.click("pin_collapse")
            assertFalse("Collapsed dock must hide image body", "pin_image" in scope.tags())
            scope.click("pin_collapse")
            assertTrue("pin_image" in scope.tags())

            scope.click("pin_close")
            assertTrue(closed)
        }
    }

    @Test
    fun prefsStoreAndLightboxAppearancePersistAcrossInstances() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        QuestionImageComparePrefsStore.save(
            context,
            QuestionImageComparePrefs(whitePlate = false, inverted = true, mode = QuestionImagePinMode.FLOAT)
        )
        val loaded = QuestionImageComparePrefsStore.load(context)
        assertFalse(loaded.whitePlate)
        assertTrue(loaded.inverted)
        assertEquals(QuestionImagePinMode.FLOAT, loaded.mode)

        val img1 = image("img_0001", pngFile("pref1.png"))
        withComposeContent({
            ShirohaQuizTheme {
                QuestionImageLightboxContent(images = listOf(img1), startIndex = 0, onDismiss = {})
            }
        }) { scope ->
            assertEquals("Deep plate persisted from prefs", "深底", scope.tagText("lightbox_plate"))
            assertTrue(scope.isSelected("lightbox_invert"))
        }
    }

    @Test
    fun demoBankLoadsFromBundledAssetsAndReusesExistingBank() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        QuizRepository.init(context)
        val bank = loadImageDemoBank(context, startPractice = true)
        assertNotNull(bank)
        bank!!
        assertEquals("图文与表格适配测试题库", bank.name)
        assertEquals(IMAGE_DEMO_GROUP_NAME, bank.groupName)
        assertEquals(5, bank.questions.size)
        val imagePaths = bank.questions.flatMap { it.images }.map { it.localPath }
        assertTrue("Demo bank should include images", imagePaths.isNotEmpty())
        imagePaths.forEach { path ->
            assertFalse("Image must be persisted to disk not data URI", path.startsWith("data:"))
            assertTrue("Image file must exist: $path", File(path).isFile)
        }
        assertEquals(5, QuizRepository.practiceQuestions.size)
        assertEquals(bank.id, QuizRepository.activeBank()?.id)

        val second = loadImageDemoBank(context, startPractice = false)
        assertNotNull(second)
        assertEquals(bank.id, second!!.id)
        assertEquals(1, QuizRepository.banks.count { it.name == "图文与表格适配测试题库" })
    }

    @Test
    fun jsonImportDoesNotOverwriteSameLocalImageIdsAcrossQuestions() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        QuizRepository.init(context)
        val bytesA = byteArrayOf(1, 2, 3, 4)
        val bytesB = byteArrayOf(9, 8, 7, 6, 5)
        val uriA = "data:image/png;base64," + android.util.Base64.encodeToString(bytesA, android.util.Base64.NO_WRAP)
        val uriB = "data:image/png;base64," + android.util.Base64.encodeToString(bytesB, android.util.Base64.NO_WRAP)
        val json = """
            {"questions":[
              {"type":"SINGLE","question":"题1 [[SHIROHA_IMAGE:img_0001]]","options":[{"key":"A","text":"x"}],"answer":["A"],
               "images":[{"id":"img_0001","dataUrl":"$uriA","order":1}]},
              {"type":"SINGLE","question":"题2 [[SHIROHA_IMAGE:img_0001]]","options":[{"key":"A","text":"y"}],"answer":["A"],
               "images":[{"id":"img_0001","dataUrl":"$uriB","order":1}]}
            ]}
        """.trimIndent()
        val fixture = QuizRepository.parseImportJsonBank(json)
        assertNotNull(fixture)
        QuizRepository.importBank(context, "同名图片ID测试", fixture!!.questions, "默认分组")
        val bank = QuizRepository.banks.first { it.name == "同名图片ID测试" }
        val p0 = bank.questions[0].images[0].localPath
        val p1 = bank.questions[1].images[0].localPath
        assertTrue("Two questions with local img_0001 must have distinct files: $p0 vs $p1", p0 != p1)
        assertTrue(bytesA.contentEquals(File(p0).readBytes()))
        assertTrue(bytesB.contentEquals(File(p1).readBytes()))
    }

    @Test
    fun deleteBankReclaimsOrphansWhileKeepingSharedAndDraftImages() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        QuizRepository.init(context)
        val dir = File(context.filesDir, "question_assets/test_manual_${System.nanoTime()}").apply { mkdirs() }
        val onlyA = File(dir, "only_a.png").apply { writeBytes(Base64.getDecoder().decode(ONE_PIXEL_PNG_B64)) }
        val shared = File(dir, "shared.png").apply { writeBytes(Base64.getDecoder().decode(ONE_PIXEL_PNG_B64)) }
        val draftOnly = File(dir, "draft_only.png").apply { writeBytes(Base64.getDecoder().decode(ONE_PIXEL_PNG_B64)) }

        val draft = ImportSourceDraft()
        draft.importedImages.value = listOf(
            QuestionImportAssetExtractor.ExtractedImportImage("[[SHIROHA_IMAGE:img_0001]]", image("img_0001", draftOnly))
        )

        val qA = Question(
            type = QuestionType.SINGLE,
            question = "A [[SHIROHA_IMAGE:img_0001]] [[SHIROHA_IMAGE:img_0002]]",
            options = listOf(com.yiqiu.shirohaquiz.importer.model.Option("A", "x")),
            answer = listOf("A"),
            images = listOf(image("img_0001", onlyA, 1), image("img_0002", shared, 2))
        )
        QuizRepository.importBank(context, "测试库A", listOf(qA), "默认分组")
        val bankA = QuizRepository.banks.first { it.name == "测试库A" }
        val qB = Question(
            type = QuestionType.SINGLE,
            question = "B [[SHIROHA_IMAGE:img_0002]]",
            options = listOf(com.yiqiu.shirohaquiz.importer.model.Option("A", "x")),
            answer = listOf("A"),
            images = listOf(image("img_0002", shared, 1))
        )
        QuizRepository.importBank(context, "测试库B", listOf(qB), "默认分组")
        assertTrue(File(onlyA.absolutePath).isFile)
        assertTrue(File(shared.absolutePath).isFile)

        QuizRepository.deleteBank(context, bankA.id)

        assertFalse("Only-A image should be deleted by deleteBank orphan cleanup", onlyA.exists())
        assertTrue("Shared image referenced by bank B must survive", shared.exists())
        assertTrue("Active unsaved draft image must survive", draftOnly.exists())

        draft.importedImages.value = emptyList()
        val cleanResult = QuizRepository.cleanupOrphanImages(context, minAgeMs = 0L)
        assertFalse("Once draft released, orphan image should be reclaimed", draftOnly.exists())
        assertTrue(cleanResult.deletedCount >= 1)
        assertTrue(shared.exists())
    }

    @Test
    fun editorPasteSupportAllocatesUniqueIdsForRepeatedScreenshotPastes() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val targetDir = tempFolder.newFolder("editor_paste_dir")
        val uri = ClipData.newPlainText("png", PNG_DATA_URI)

        val first = EditorImagePasteSupport.pasteClipboard(context, targetDir, "题干", "", emptyList(), uri)
        assertEquals(false, first.warning)
        assertEquals(1, first.addedImages.size)
        assertTrue(first.updatedText.contains("[[SHIROHA_IMAGE:img_0001]]"))
        assertTrue(File(first.addedImages[0].localPath).isFile)

        val second = EditorImagePasteSupport.pasteClipboard(
            context, targetDir, first.updatedText, "", first.addedImages, uri
        )
        assertEquals(1, second.addedImages.size)
        assertTrue("Repeated paste must not reuse img_0001 id: ${second.updatedText}",
            second.updatedText.contains("[[SHIROHA_IMAGE:img_0002]]"))
        assertEquals(2, targetDir.listFiles()?.size)

        val html = "<p>表格 <img src=\"$PNG_DATA_URI\" alt=\"图\"></p><table><tr><th>列A</th><th>列B</th></tr><tr><td>甲</td><td>乙</td></tr></table>"
        val htmlClip = ClipData.newHtmlText("t", "fallback", html)
        val fromHtml = EditorImagePasteSupport.pasteClipboard(context, targetDir, "前文", "", emptyList(), htmlClip)
        assertEquals(1, fromHtml.addedImages.size)
        assertTrue(fromHtml.updatedText.contains("[[SHIROHA_IMAGE:"))
        assertTrue(fromHtml.updatedText.contains("| 甲 | 乙 |"))
        assertTrue(File(fromHtml.addedImages[0].localPath).isFile)
    }

    @Test
    fun bankReviewPasteStemButtonAddsMarkerAndPersistsOnSave() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        QuizRepository.init(context)
        QuizRepository.importBank(
            context,
            "编辑粘贴测试库",
            listOf(
                Question(
                    type = QuestionType.SINGLE,
                    question = "原始题干",
                    options = listOf(com.yiqiu.shirohaquiz.importer.model.Option("A", "对"), com.yiqiu.shirohaquiz.importer.model.Option("B", "错")),
                    answer = listOf("A")
                )
            ),
            "默认分组"
        )
        val bankId = QuizRepository.banks.first { it.name == "编辑粘贴测试库" }.id
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("png", PNG_DATA_URI))

        withComposeContent({
            ShirohaQuizTheme {
                BankReviewScreen(bankId = bankId, onBack = {})
            }
        }) { scope ->
            scope.click("bank_review_paste_stem")
            assertTrue(scope.tags().contains("bank_review_paste_feedback"))
            assertTrue(scope.texts().any { it.contains("已粘贴图片并插入锚点") })
            scope.clickText("保存修改")

            val saved = QuizRepository.banks.first { it.id == bankId }.questions.first()
            assertTrue("Saved stem should contain marker: ${saved.question}",
                saved.question.contains("[[SHIROHA_IMAGE:img_0001]]"))
            assertEquals(1, saved.images.size)
            assertTrue(File(saved.images[0].localPath).isFile)
        }
    }

    @Test
    fun importStartParseButtonParsesRawTextIntoPreview() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        QuizRepository.init(context)
        val draft = ImportSourceDraft().apply {
            rawText.value = "1. 1+1=?\nA. 1\nB. 2\n答案：B\n"
        }
        withComposeContent({
            ShirohaQuizTheme {
                com.yiqiu.shirohaquiz.ui.screens.ImportScreen(
                    sourceDraft = draft,
                    onImportSaved = {},
                    onOpenPreference = {},
                    onOpenDocumentRecognition = {}
                )
            }
        }) { scope ->
            scope.click("import_start_parse_button")
            repeat(25) {
                Thread.sleep(20)
                scope.pumpOnce()
            }
            val allText = scope.texts().joinToString("\n")
            assertTrue("Expected parse completion status or review result in $allText",
                allText.contains("已完成原生解析") || allText.contains("核对结果") || allText.contains("第 2 步"))
        }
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
            collectNodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == tag }

        fun refresh() = pump()

        fun bounds(tag: String) = nodeByTag(tag).boundsInRoot

        fun tagText(tag: String): String {
            val node = nodeByTag(tag)
            return node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
        }

        fun isSelected(tag: String): Boolean = nodeByTag(tag).config.getOrNull(SemanticsProperties.Selected) == true

        fun click(tag: String) {
            val node = nodeByTag(tag)
            node.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            pump()
        }

        fun clickText(text: String) {
            val node = collectNodes().first {
                it.config.getOrNull(SemanticsActions.OnClick) != null &&
                    it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == text } == true
            }
            node.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            pump()
        }

        fun pumpOnce() = pump()
    }

    companion object {
        private const val ONE_PIXEL_PNG_B64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAC0lEQVR4nGNgAAIAAAUAAXpeqz8AAAAASUVORK5CYII="
        private val PNG_DATA_URI = "data:image/png;base64,$ONE_PIXEL_PNG_B64"
    }
}
