@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package com.yiqiu.shirohaquiz.ui

import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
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
import com.yiqiu.shirohaquiz.state.StudyQuestionResult
import com.yiqiu.shirohaquiz.state.StudyRecord
import com.yiqiu.shirohaquiz.ui.screens.StudyReport
import com.yiqiu.shirohaquiz.ui.theme.ShirohaQuizTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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
class StudyReportStatsAndExamUiTest {

    private fun epochOf(date: LocalDate): Long =
        date.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun makeQuestion(id: String) = Question(
        id = id,
        type = QuestionType.SINGLE,
        question = "题干 $id",
        options = listOf(Option("A", "甲"), Option("B", "乙")),
        answer = listOf("A")
    )

    private fun makeResult(q: Question, correct: Boolean, elapsedMs: Long) = StudyQuestionResult(
        question = q,
        userAnswer = if (correct) listOf("A") else listOf("B"),
        correct = correct,
        answerText = "A",
        autoScored = true,
        sourceBankId = "b1",
        sourceBankName = "网络原理",
        elapsedMs = elapsedMs
    )

    @Test
    fun statsAndExamTabsRenderTrendDropdownCalendarAndExamScores() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Q.init(activity)
        Q.banks.clear()
        Q.studyRecords.clear()
        Q.wrongBook.clear()
        Q.setCardAnimationEnabled(activity, false)

        val q1 = makeQuestion("q1")
        val q2 = makeQuestion("q2")
        val bank = QuizBank("b1", "网络原理", listOf(q1, q2), groupName = "专业课")
        Q.banks.add(bank)
        val today = LocalDate.now()
        Q.studyRecords.add(
            StudyRecord(
                id = "p1", source = "练习", bankId = "b1", bankName = "网络原理", title = "日常练习一",
                total = 2, correct = 1, timestamp = epochOf(today.minusDays(1)),
                questionResults = listOf(makeResult(q1, true, 12_000L), makeResult(q2, false, 18_000L))
            )
        )
        Q.studyRecords.add(
            StudyRecord(
                id = "e1", source = "考试", bankId = "b1", bankName = "网络原理", title = "期中模拟考",
                total = 2, correct = 2, timestamp = epochOf(today),
                earnedScore = 80.0, totalScore = 100.0, durationSeconds = 300,
                questionResults = listOf(makeResult(q1, true, 10_000L), makeResult(q2, true, 20_000L))
            )
        )
        val pool = bank.questions.map { PracticeQuestionSource("b1", "网络原理", "专业课", it) }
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
        fun allWindows(): List<SemanticsNode> {
            val extras = WindowInspector.getGlobalWindowViews().mapNotNull { root(it) }.filter { it != root(view) }
            return all() + extras.flatMap {
                it.measureAndLayoutForTest()
                nodes(it.semanticsOwner.rootSemanticsNode)
            }
        }

        fun hasText(substring: String, includeExtras: Boolean = false): Boolean =
            (if (includeExtras) allWindows() else all()).any { n ->
                n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { substring in it.text }
            }

        fun clickTag(tag: String) {
            val node = all().firstOrNull {
                it.config.getOrNull(SemanticsProperties.TestTag) == tag &&
                    it.config.getOrNull(SemanticsActions.OnClick) != null
            } ?: error("Missing clickable tag=$tag")
            node.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
            waitFrames()
        }

        try {
            waitFrames()
            assertTrue("Stats summary should be visible", hasText("累计学习"))
            assertTrue("Trend card should be visible", hasText("学习趋势"))
            assertTrue("Calendar card should be visible", hasText("学习日历"))
            assertTrue("Default trend metric should be duration", hasText("指标：用时"))

            clickTag("trend_metric_dropdown")
            val accOption = allWindows().firstOrNull {
                it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "正确率" } &&
                    it.config.getOrNull(SemanticsActions.OnClick) != null
            } ?: error("Missing accuracy dropdown item")
            accOption.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
            waitFrames()
            assertTrue("Metric should switch to accuracy", hasText("指标：正确率"))

            clickTag("study_report_tab_2")
            assertTrue("Exam summary should show average score rate", hasText("平均得分率"))
            assertTrue("Exam summary should show pass rate", hasText("及格率"))
            assertTrue("Exam trend should be visible", hasText("考试趋势"))
            assertTrue("Exam score should be shown", hasText("80/100 分"))
        } finally {
            view.disposeComposition()
            recomposer.cancel()
            job.cancel()
            Q.resetForTesting()
        }
    }

    @Test
    fun emptyExamTabShowsStartExamAction() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Q.init(activity)
        Q.banks.clear()
        Q.studyRecords.clear()
        Q.wrongBook.clear()
        Q.setCardAnimationEnabled(activity, false)

        val q1 = makeQuestion("q1")
        val bank = QuizBank("b1", "网络原理", listOf(q1), groupName = "专业课")
        Q.banks.add(bank)
        val pool = bank.questions.map { PracticeQuestionSource("b1", "网络原理", "专业课", it) }
        val groups = List(5) { emptySet<StudyKey>() }
        var examClicked = false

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
                    entry = 2,
                    pool = pool,
                    groups = groups,
                    ids = setOf("b1"),
                    keys = null,
                    all = true,
                    practice = {},
                    exam = { examClicked = true },
                    close = {}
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

        try {
            waitFrames()
            val action = all().firstOrNull {
                it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "去模拟考试" } &&
                    it.config.getOrNull(SemanticsActions.OnClick) != null
            } ?: error("Missing 去模拟考试 action")
            action.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
            waitFrames()
            assertTrue("Clicking start exam should invoke callback", examClicked)
        } finally {
            view.disposeComposition()
            recomposer.cancel()
            job.cancel()
            Q.resetForTesting()
        }
    }
}
