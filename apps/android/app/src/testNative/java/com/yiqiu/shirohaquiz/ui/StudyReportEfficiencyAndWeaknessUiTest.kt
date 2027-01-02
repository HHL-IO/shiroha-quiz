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
class StudyReportEfficiencyAndWeaknessUiTest {

    private fun epochOf(date: LocalDate): Long =
        date.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun seedRichData(activity: ComponentActivity): Pair<List<PracticeQuestionSource>, List<Set<StudyKey>>> {
        Q.init(activity)
        Q.banks.clear()
        Q.studyRecords.clear()
        Q.wrongBook.clear()
        Q.setCardAnimationEnabled(activity, false)

        val singles = (1..5).map { i ->
            Question(
                id = "s$i",
                type = QuestionType.SINGLE,
                question = "单选题干 $i",
                options = listOf(Option("A", "甲"), Option("B", "乙")),
                answer = listOf("A")
            )
        }
        val judge = Question(
            id = "j1",
            type = QuestionType.JUDGE,
            question = "判断题干 1",
            options = emptyList(),
            answer = listOf("对")
        )
        val b1 = QuizBank("b1", "计算机网络", singles, groupName = "专业课")
        val b2 = QuizBank("b2", "Java 程序设计", listOf(judge), groupName = "专业课")
        Q.banks.addAll(listOf(b1, b2))

        val today = LocalDate.now()
        Q.studyRecords.add(
            StudyRecord(
                id = "r1", source = "练习", bankId = "b1", bankName = "计算机网络", title = "网络练习一",
                total = 6, correct = 3, timestamp = epochOf(today.minusDays(1)),
                questionResults = listOf(
                    StudyQuestionResult(singles[0], listOf("B"), correct = false, answerText = "A", autoScored = true, sourceBankId = "b1", sourceBankName = "计算机网络", elapsedMs = 45_000L),
                    StudyQuestionResult(singles[1], listOf("A"), correct = true, answerText = "A", autoScored = true, sourceBankId = "b1", sourceBankName = "计算机网络", elapsedMs = 15_000L),
                    StudyQuestionResult(singles[2], listOf("B"), correct = false, answerText = "A", autoScored = true, sourceBankId = "b1", sourceBankName = "计算机网络", elapsedMs = 8_000L),
                    StudyQuestionResult(singles[3], listOf("A"), correct = true, answerText = "A", autoScored = true, sourceBankId = "b1", sourceBankName = "计算机网络", elapsedMs = 20_000L),
                    StudyQuestionResult(singles[4], listOf("A"), correct = true, answerText = "A", autoScored = true, sourceBankId = "b1", sourceBankName = "计算机网络", elapsedMs = 35_000L),
                    StudyQuestionResult(judge, listOf("错"), correct = false, answerText = "对", autoScored = true, sourceBankId = "b2", sourceBankName = "Java 程序设计", elapsedMs = 5_000L)
                )
            )
        )
        Q.studyRecords.add(
            StudyRecord(
                id = "r2", source = "练习", bankId = "b1", bankName = "计算机网络", title = "网络练习二",
                total = 1, correct = 1, timestamp = epochOf(today),
                questionResults = listOf(
                    StudyQuestionResult(singles[0], listOf("A"), correct = true, answerText = "A", autoScored = true, sourceBankId = "b1", sourceBankName = "计算机网络", elapsedMs = 18_000L)
                )
            )
        )
        val pool = (b1.questions.map { PracticeQuestionSource("b1", "计算机网络", "专业课", it) } +
            b2.questions.map { PracticeQuestionSource("b2", "Java 程序设计", "专业课", it) })
        val groups = listOf(
            setOf("b1" to "s2"),
            setOf("b1" to "s4"),
            setOf("b1" to "s5"),
            setOf("b1" to "s1", "b2" to "j1"),
            emptySet()
        )
        return pool to groups
    }

    @Test
    fun efficiencyTabSupportsStructuredTypesSortDropdownMoreFilterAndBucketChip() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val (pool, groups) = seedRichData(activity)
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
                    entry = 3,
                    pool = pool,
                    groups = groups,
                    ids = setOf("b1", "b2"),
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
            assertTrue("Should show time distribution card", hasText("单题作答用时"))
            assertTrue("Should show structured type table", hasText("题型用时"))
            assertTrue("Should show single choice type", hasText("单选题"))
            assertTrue("Should show judge type", hasText("判断题"))
            assertTrue("Default sort should be longest single attempt", hasText("排序：单次最长"))

            clickTag("efficiency_bucket_1")
            assertTrue("Selected bucket should show active chip", hasText("区间：10–30 秒"))

            clickTag("efficiency_sort_dropdown")
            val sortItem = allWindows().firstOrNull {
                it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "错误最多" } &&
                    it.config.getOrNull(SemanticsActions.OnClick) != null
            } ?: error("Missing sort dropdown option 错误最多")
            sortItem.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
            waitFrames()
            assertTrue("Sort label should update", hasText("排序：错误最多"))

            clickTag("efficiency_more_filter")
            assertTrue("More filter menu should show 慢且对", hasText("慢且对", includeExtras = true))
            val slowRight = allWindows().firstOrNull {
                it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "慢且对" } &&
                    it.config.getOrNull(SemanticsActions.OnClick) != null
            } ?: error("Missing more filter option 慢且对")
            slowRight.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
            waitFrames()
            assertTrue("More button should display selected label 慢且对", hasText("慢且对"))
        } finally {
            view.disposeComposition()
            recomposer.cancel()
            job.cancel()
            Q.resetForTesting()
        }
    }

    @Test
    fun weaknessTabSeparatesPatternAndStateModesSupportsFocusChipAndAiDiagnosis() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val (pool, groups) = seedRichData(activity)
        var aiClicked = false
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
                    entry = 4,
                    pool = pool,
                    groups = groups,
                    ids = setOf("b1", "b2"),
                    keys = null,
                    all = true,
                    practice = {},
                    exam = {},
                    close = {},
                    onOpenWeaknessDiagnosis = { aiClicked = true }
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
            assertTrue("Should show repeat card", hasText("错后再答"))
            assertTrue("Should show comparison card", hasText("表现对比"))
            assertTrue("Pattern mode should show 高频错题", hasText("高频错题"))
            assertFalse("Pattern mode should NOT show state chip 已掌握", hasText("已掌握"))

            clickTag("weakness_ai_diagnosis_btn")
            assertTrue("AI diagnosis callback should fire", aiClicked)

            val focusBank = all().firstOrNull {
                it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "Java 程序设计" } &&
                    it.config.getOrNull(SemanticsActions.OnClick) != null
            } ?: error("Missing clickable comparison row Java 程序设计")
            focusBank.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
            waitFrames()
            assertTrue("Focus chip should appear", hasText("已聚焦：Java 程序设计"))

            clickTag("weakness_mode_tab_1")
            assertTrue("State mode should show 已掌握", hasText("已掌握"))
            assertFalse("State mode should NOT show pattern chip 高频错题", hasText("高频错题"))
        } finally {
            view.disposeComposition()
            recomposer.cancel()
            job.cancel()
            Q.resetForTesting()
        }
    }
}
