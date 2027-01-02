@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package com.yiqiu.shirohaquiz.ui

import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.PracticeQuestionSource
import com.yiqiu.shirohaquiz.state.QuizBank
import com.yiqiu.shirohaquiz.state.QuizRepository as Q
import com.yiqiu.shirohaquiz.state.StudyKey
import com.yiqiu.shirohaquiz.state.StudyNote
import com.yiqiu.shirohaquiz.state.StudyQuestionResult
import com.yiqiu.shirohaquiz.state.StudyRecord
import com.yiqiu.shirohaquiz.state.WrongQuestionEntry
import com.yiqiu.shirohaquiz.ui.screens.StudyReport
import com.yiqiu.shirohaquiz.ui.screens.WeaknessDiagnosisScreen
import com.yiqiu.shirohaquiz.ui.theme.ShirohaQuizTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w412dp-h915dp-normal-port-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudyReportReviewAndDiagnosisUiTest {

    private fun epochOf(date: LocalDate): Long =
        date.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun sessionReviewFiltersWrongSortsByIndexAndOpensRichQuestionProfile() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Q.init(activity)
        Q.banks.clear()
        Q.studyRecords.clear()
        Q.wrongBook.clear()
        Q.setCardAnimationEnabled(activity, false)

        val q1 = Question(
            id = "q1",
            type = QuestionType.SINGLE,
            question = "TCP 三次握手 `SYN+ACK` 属于第几次握手？",
            options = listOf(Option("A", "第二次"), Option("B", "第三次")),
            answer = listOf("A")
        )
        val q2 = Question(
            id = "q2",
            type = QuestionType.SINGLE,
            question = "UDP 协议是面向无连接的吗？",
            options = listOf(Option("A", "是"), Option("B", "否")),
            answer = listOf("A")
        )
        val bank = QuizBank(
            id = "b1",
            name = "计算机网络",
            questions = listOf(q1, q2),
            groupName = "专业课",
            studyNotes = mapOf("q1" to StudyNote("注意区分三次握手", setOf("概念混淆"), emptyList()))
        )
        Q.banks.add(bank)
        val now = epochOf(LocalDate.now())
        Q.studyRecords.add(
            StudyRecord(
                id = "r1",
                source = "练习",
                bankId = "b1",
                bankName = "计算机网络",
                title = "计网复盘练习",
                total = 2,
                correct = 1,
                timestamp = now,
                questionResults = listOf(
                    StudyQuestionResult(q1, listOf("B"), correct = false, answerText = "A", autoScored = true, sourceBankId = "b1", sourceBankName = "计算机网络", elapsedMs = 20_000L),
                    StudyQuestionResult(q2, listOf("A"), correct = true, answerText = "A", autoScored = true, sourceBankId = "b1", sourceBankName = "计算机网络", elapsedMs = 40_000L)
                )
            )
        )
        Q.wrongBook.add(WrongQuestionEntry("b1", "计算机网络", q1, listOf("B"), "练习", now, reviewed = false))

        val pool = bank.questions.map { PracticeQuestionSource("b1", "计算机网络", "专业课", it) }
        val groups = List(5) { emptySet<StudyKey>() }

        val view = ComposeView(activity)
        val clock = BroadcastFrameClock()
        val dispatcher = StandardTestDispatcher()
        val ctx = dispatcher + clock
        val recomposer = Recomposer(ctx)
        val job = CoroutineScope(ctx).launch { recomposer.runRecomposeAndApplyChanges() }
        view.setParentCompositionContext(recomposer)
        activity.setContentView(view)
        view.setContent {
            ShirohaQuizTheme {
                StudyReport(
                    entry = 0,
                    pool = pool,
                    groups = groups,
                    ids = setOf("b1"),
                    keys = null,
                    all = true,
                    practice = {},
                    exam = {},
                    close = {}
                )
            }
        }

        fun root(v: View): RootForTest? {
            if (v is RootForTest) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
            return null
        }

        fun waitFrames(count: Int = 14) {
            repeat(count) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS)
                Snapshot.sendApplyNotifications()
                dispatcher.scheduler.runCurrent()
                clock.sendFrame(SystemClock.uptimeMillis() * 1_000_000)
                dispatcher.scheduler.runCurrent()
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, 1080, 2400)
                root(view)?.measureAndLayoutForTest()
            }
        }

        fun nodes(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::nodes)
        fun all() = nodes(root(view)!!.semanticsOwner.rootSemanticsNode)
        fun visible() = all().filter { it.layoutInfo.isPlaced && it.boundsInRoot.height > 0f }
        fun hasText(substring: String): Boolean = visible().any { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { substring in it.text }
        }
        fun clickTag(tag: String) {
            val node = visible().firstOrNull {
                it.config.getOrNull(SemanticsProperties.TestTag) == tag &&
                    it.config.getOrNull(SemanticsActions.OnClick) != null
            } ?: error("Missing clickable tag=$tag")
            node.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
            waitFrames()
        }

        try {
            waitFrames()
            // Scroll to session card and click it
            val scroll = visible().firstOrNull { it.config.getOrNull(SemanticsActions.ScrollBy) != null }
            scroll?.config?.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, 1800f)
            waitFrames()
            val sessionCard = visible().firstOrNull {
                it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "计网复盘练习" } &&
                    it.config.getOrNull(SemanticsActions.OnClick) != null
            } ?: error("Missing session card 计网复盘练习")
            sessionCard.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
            waitFrames()

            assertTrue("Should show type breakdown", hasText("题型表现"))
            assertTrue("Should show per-question review", hasText("逐题复盘"))
            assertTrue("Default sort label should be 按用时", hasText("按用时"))
            assertTrue("Both questions should be visible initially", hasText("UDP 协议"))

            clickTag("review_sort_toggle")
            assertTrue("Sort label should switch to 按题号", hasText("按题号"))

            clickTag("review_filter_tab_1")
            val textsAfterFilter = visible().mapNotNull { it.config.getOrNull(SemanticsProperties.Text) }.flatten().map { it.text }
            assertTrue("Filtered count badge should update to 1 题, got=$textsAfterFilter", hasText("1 题"))
            assertFalse(
                "Correct question should be hidden when filtering wrong only, got=$textsAfterFilter",
                hasText("UDP 协议")
            )
            assertTrue("Wrong question should remain visible", hasText("三次握手"))

            clickTag("review_open_profile_1")
            assertTrue("Question profile should render note reason", hasText("概念混淆"))
            assertTrue("Question profile should show history header", hasText("历次作答 · 全部日期"))
            assertTrue("Question profile should render stem", hasText("SYN+ACK"))
        } finally {
            view.disposeComposition()
            recomposer.cancel()
            job.cancel()
            Q.resetForTesting()
        }
    }

    @Test
    fun weaknessDiagnosisShowsLocalSnapshotAndBackCallback() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Q.init(activity)
        Q.banks.clear()
        Q.studyRecords.clear()
        Q.wrongBook.clear()
        Q.setCardAnimationEnabled(activity, false)

        val q1 = Question(
            id = "q1",
            type = QuestionType.SINGLE,
            question = "TCP 拥塞窗口初始化值？",
            options = listOf(Option("A", "1 MSS"), Option("B", "2 MSS")),
            answer = listOf("A")
        )
        val bank = QuizBank(
            id = "b1",
            name = "计算机网络",
            questions = listOf(q1),
            groupName = "专业课",
            studyNotes = mapOf("q1" to StudyNote("概念容易记混", setOf("遗忘"), emptyList()))
        )
        Q.banks.add(bank)
        val now = epochOf(LocalDate.now())
        Q.wrongBook.add(WrongQuestionEntry("b1", "计算机网络", q1, listOf("B"), "练习", now, reviewed = false))

        var backed = false
        val view = ComposeView(activity)
        val clock = BroadcastFrameClock()
        val dispatcher = StandardTestDispatcher()
        val ctx = dispatcher + clock
        val recomposer = Recomposer(ctx)
        val job = CoroutineScope(ctx).launch { recomposer.runRecomposeAndApplyChanges() }
        view.setParentCompositionContext(recomposer)
        activity.setContentView(view)
        view.setContent {
            ShirohaQuizTheme {
                WeaknessDiagnosisScreen(
                    onBack = { backed = true },
                    onGoPractice = {},
                    onOpenAiSettings = {},
                    initialBankId = "b1",
                    initialRangeMode = 0
                )
            }
        }

        fun root(v: View): RootForTest? {
            if (v is RootForTest) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
            return null
        }

        fun waitFrames(count: Int = 12) {
            repeat(count) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS)
                Snapshot.sendApplyNotifications()
                dispatcher.scheduler.runCurrent()
                clock.sendFrame(SystemClock.uptimeMillis() * 1_000_000)
                dispatcher.scheduler.runCurrent()
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, 1080, 2400)
                root(view)?.measureAndLayoutForTest()
            }
        }

        fun nodes(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::nodes)
        fun all() = nodes(root(view)!!.semanticsOwner.rootSemanticsNode)
        fun hasText(substring: String): Boolean = all().any { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { substring in it.text }
        }

        try {
            waitFrames()
            assertTrue("Should show snapshot card", hasText("错题总数"))
            assertTrue("Should show unmastered count", hasText("未掌握"))
            assertTrue("Should show repeat miss count", hasText("反复错"))
            assertTrue("Should show notes count", hasText("含笔记"))
            assertTrue("Should show top reason badge", hasText("遗忘"))

            val back = all().firstOrNull {
                it.config.getOrNull(SemanticsProperties.TestTag) == "analytics_back_button" &&
                    it.config.getOrNull(SemanticsActions.OnClick) != null
            } ?: error("Missing analytics_back_button")
            back.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
            waitFrames()
            assertTrue("Back button should invoke onBack", backed)
        } finally {
            view.disposeComposition()
            recomposer.cancel()
            job.cancel()
            Q.resetForTesting()
        }
    }
}
