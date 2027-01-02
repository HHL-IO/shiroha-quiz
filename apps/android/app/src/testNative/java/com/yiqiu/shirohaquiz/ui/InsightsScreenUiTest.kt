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
import com.yiqiu.shirohaquiz.state.QuizBank
import com.yiqiu.shirohaquiz.state.QuizRepository as Q
import com.yiqiu.shirohaquiz.state.StudyQuestionResult
import com.yiqiu.shirohaquiz.state.StudyRecord
import com.yiqiu.shirohaquiz.state.WrongQuestionEntry
import com.yiqiu.shirohaquiz.ui.screens.InsightsScreen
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
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w412dp-h915dp-normal-port-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InsightsScreenUiTest {

    @Test
    fun emptyScopeHintSwitchesToAllAndHubNavigatesWithBackAndScopePicker() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Q.init(activity)
        Q.banks.clear()
        Q.studyRecords.clear()
        Q.wrongBook.clear()
        Q.setCardAnimationEnabled(activity, false)
        Q.setShirohaModeEnabled(activity, true)

        val q1 = Question(
            id = "q1",
            type = QuestionType.SINGLE,
            question = "测试题1",
            options = listOf(Option("A", "甲"), Option("B", "乙")),
            answer = listOf("A")
        )
        val q2 = Question(
            id = "q2",
            type = QuestionType.SINGLE,
            question = "测试题2",
            options = listOf(Option("A", "甲"), Option("B", "乙")),
            answer = listOf("A")
        )
        Q.banks.add(QuizBank("b1", "新题库", listOf(q1), groupName = "默认"))
        Q.banks.add(QuizBank("b2", "已练题库", listOf(q2), groupName = "专业课"))
        Q.selectBanks(listOf("b1"))
        val now = System.currentTimeMillis()
        Q.studyRecords.add(
            StudyRecord(
                id = "r1",
                source = "练习",
                bankId = "b2",
                bankName = "已练题库",
                title = "已练测试",
                total = 1,
                correct = 0,
                timestamp = now,
                questionResults = listOf(
                    StudyQuestionResult(
                        question = q2,
                        userAnswer = listOf("B"),
                        correct = false,
                        answerText = "A",
                        autoScored = true,
                        sourceBankId = "b2",
                        sourceBankName = "已练题库",
                        elapsedMs = 15_000L
                    )
                )
            )
        )
        Q.wrongBook.add(WrongQuestionEntry("b2", "已练题库", q2, listOf("B"), "练习", now, reviewed = false))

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
                InsightsScreen(
                    initial = null,
                    practice = {},
                    settings = {},
                    exam = {}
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

        fun hasText(substring: String, includeExtras: Boolean = false): Boolean {
            val pool = if (includeExtras) allWindows() else all()
            return pool.any { n ->
                n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { substring in it.text }
            }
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
            assertTrue("Should show empty scope hint", hasText("当前范围暂无作答记录"))
            clickTag("insights_empty_scope_hint")
            assertFalse("Hint should disappear after switching to all banks", hasText("当前范围暂无作答记录"))
            assertTrue("Hub card should reflect all-bank records", hasText("1 场记录"))
            assertTrue("Weakness card should reflect wrong question", hasText("1 道待巩固错题"))

            clickTag("insights_hub_4")
            assertTrue("Should open weakness analysis tab", hasText("错后再答"))

            clickTag("analytics_scope_pill")
            assertTrue("Scope picker sheet should open", hasText("选择分析范围", includeExtras = true))
            val cancel = allWindows().firstOrNull {
                it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "关闭" } &&
                    it.config.getOrNull(SemanticsActions.OnClick) != null
            }
            cancel?.config?.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            waitFrames()

            clickTag("analytics_back_button")
            assertTrue("Back button should return to insights hub", hasText("深度分析"))
        } finally {
            view.disposeComposition()
            recomposer.cancel()
            job.cancel()
            Q.resetForTesting()
        }
    }
}
