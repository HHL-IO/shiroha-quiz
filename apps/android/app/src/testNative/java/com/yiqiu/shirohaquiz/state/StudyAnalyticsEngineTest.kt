package com.yiqiu.shirohaquiz.state

import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StudyAnalyticsEngineTest {

    private fun epochOf(date: LocalDate): Long =
        date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun makeResult(
        id: String,
        bankId: String = "b1",
        correct: Boolean = true,
        elapsedMs: Long = 10_000L
    ) = StudyQuestionResult(
        question = Question(
            id = id,
            type = QuestionType.SINGLE,
            question = "Q $id",
            options = listOf(Option("A", "甲"), Option("B", "乙")),
            answer = listOf("A")
        ),
        userAnswer = if (correct) listOf("A") else listOf("B"),
        correct = correct,
        answerText = "A",
        autoScored = true,
        sourceBankId = bankId,
        sourceBankName = "题库1",
        elapsedMs = elapsedMs
    )

    @Test
    fun resolveDateBoundsHandlesAllRangesAndReversedCustom() {
        val today = LocalDate.of(2027, 1, 2)
        assertEquals(today to today, AnalyticsTimeRange.TODAY.resolveDateBounds(today))
        assertEquals(today.minusDays(6) to today, AnalyticsTimeRange.LAST_7_DAYS.resolveDateBounds(today))
        assertEquals(today.minusDays(29) to today, AnalyticsTimeRange.LAST_30_DAYS.resolveDateBounds(today))
        assertEquals(LocalDate.MIN to today, AnalyticsTimeRange.ALL.resolveDateBounds(today))

        val start = LocalDate.of(2026, 12, 20)
        val end = LocalDate.of(2026, 12, 28)
        assertEquals(start to end, AnalyticsTimeRange.CUSTOM.resolveDateBounds(today, end, start))
        assertEquals("时间：近7天", AnalyticsTimeRange.LAST_7_DAYS.compactLabel())
        assertEquals("12/20–12/28", AnalyticsTimeRange.CUSTOM.compactLabel(end, start))
    }

    @Test
    fun distributionComputesTotalsAndCoverage() {
        val empty = AnalyticsDistribution(0, 0, 0, 0, 0)
        assertEquals(0, empty.total)
        assertEquals(0.0, empty.coveragePercent, 0.0001)
        assertEquals(0f, empty.ratioAt(0), 0.0001f)

        val partial = AnalyticsDistribution(ordinaryPracticed = 10, mastered = 20, reviewing = 5, weak = 15, untried = 50)
        assertEquals(100, partial.total)
        assertEquals(50, partial.practicedCount)
        assertEquals(50.0, partial.coveragePercent, 0.0001)
        assertEquals(0.20f, partial.ratioAt(1), 0.0001f)
        assertEquals(0.50f, partial.ratioAt(4), 0.0001f)

        val full = AnalyticsDistribution.fromCounts(intArrayOf(2, 3, 0, 0, 0))
        assertEquals(100.0, full.coveragePercent, 0.0001)
    }

    @Test
    fun computeStreaksHandlesEmptyBrokenActiveAndLongest() {
        val today = LocalDate.of(2027, 1, 2)
        assertEquals(AnalyticsStreakSummary(0, 0, 0), computeStreaks(emptySet(), today))

        val broken = setOf(
            today.minusDays(10),
            today.minusDays(9),
            today.minusDays(8),
            today.minusDays(2)
        )
        assertEquals(AnalyticsStreakSummary(4, 0, 3), computeStreaks(broken, today))

        val active = setOf(
            today.minusDays(12),
            today.minusDays(11),
            today.minusDays(10),
            today.minusDays(9),
            today.minusDays(1),
            today
        )
        assertEquals(AnalyticsStreakSummary(6, 2, 4), computeStreaks(active, today))
    }

    @Test
    fun hubSummariesCoverEmptyAndMixedSessions() {
        val empty = buildAnalyticsHubSummaries(emptyList(), wrongCount = 0)
        assertEquals("暂无学习记录", empty.statsSubtitle)
        assertEquals("暂无计时数据", empty.efficiencySubtitle)
        assertEquals("暂无考试记录", empty.examSubtitle)
        assertEquals("当前范围暂无错题", empty.weaknessSubtitle)

        val day1 = LocalDate.of(2027, 1, 1)
        val day2 = LocalDate.of(2027, 1, 2)
        val practice = StudyRecord(
            id = "p1",
            source = "练习",
            bankId = "b1",
            bankName = "题库1",
            title = "练习1",
            total = 2,
            correct = 1,
            timestamp = epochOf(day1),
            questionResults = listOf(
                makeResult("q1", correct = false, elapsedMs = 10_000L),
                makeResult("q2", correct = true, elapsedMs = 20_000L)
            )
        )
        val exam = StudyRecord(
            id = "e1",
            source = "考试",
            bankId = "b1",
            bankName = "题库1",
            title = "模拟考试",
            total = 1,
            correct = 1,
            timestamp = epochOf(day2),
            earnedScore = 80.0,
            totalScore = 100.0,
            durationSeconds = 120,
            questionResults = listOf(
                makeResult("q1", correct = true, elapsedMs = 30_000L)
            )
        )
        val sessions = studySessions(listOf(practice, exam), setOf("b1"), null, all = false)
        val summaries = buildAnalyticsHubSummaries(sessions, wrongCount = 1)
        assertTrue(summaries.statsSubtitle.contains("2 天活跃"))
        assertTrue(summaries.statsSubtitle.contains("2 场记录"))
        assertTrue(summaries.efficiencySubtitle.contains("均时 20.0 秒"))
        assertTrue(summaries.efficiencySubtitle.contains("中位 20.0 秒"))
        assertTrue(summaries.examSubtitle.contains("1 场考试"))
        assertTrue(summaries.examSubtitle.contains("80.0%"))
        assertTrue(summaries.weaknessSubtitle.contains("1 道错题"))
        assertTrue(summaries.weaknessSubtitle.contains("100.0%"))
    }

    @Test
    fun durationFormattingHandlesBoundaries() {
        assertEquals("—", formatAnalyticsDuration(0L))
        assertEquals("—", formatAnalyticsDuration(-500L))
        assertEquals("5.5 秒", formatAnalyticsDuration(5_500L))
        assertEquals("2 分 5 秒", formatAnalyticsDuration(125_000L))
        assertEquals("1 时 3 分", formatAnalyticsDuration(3_780_000L))
        assertEquals("—", formatAnalyticsDurationCompact(0L))
        assertEquals("45 秒", formatAnalyticsDurationCompact(45_000L))
        assertEquals("12 分", formatAnalyticsDurationCompact(720_000L))
        assertEquals("2时5分", formatAnalyticsDurationCompact(7_500_000L))
    }

    @Test
    fun scopeSelectionConvertsToAndFromLegacyRange() {
        val single = AnalyticsScopeSelection.fromLegacyRange(0, "bank-1")
        assertEquals(AnalyticsScopeMode.SINGLE_BANK, single.mode)
        assertEquals("bank-1", single.bankId)
        assertEquals(0, single.toLegacyRange())

        val practice = AnalyticsScopeSelection.fromLegacyRange(1, null)
        assertEquals(AnalyticsScopeMode.PRACTICE_SCOPE, practice.mode)
        assertEquals(1, practice.toLegacyRange())

        val all = AnalyticsScopeSelection.fromLegacyRange(2, null)
        assertEquals(AnalyticsScopeMode.ALL_BANKS, all.mode)
        assertEquals(2, all.toLegacyRange())
    }

    @Test
    fun examSummaryHandlesEmptyUnscoredAndMixedLevels() {
        val empty = computeExamAnalyticsSummary(emptyList())
        assertEquals(0, empty.examCount)
        assertEquals(0, empty.scoredCount)
        assertEquals(null, empty.avgScoreRate)
        assertEquals(null, empty.passRate)

        val d1 = LocalDate.of(2027, 1, 1)
        val d2 = LocalDate.of(2027, 1, 2)
        val d3 = LocalDate.of(2027, 1, 3)
        val e1 = StudyRecord(
            id = "e1", source = "考试", bankId = "b1", bankName = "题库1", title = "优秀卷",
            total = 1, correct = 1, timestamp = epochOf(d1),
            earnedScore = 90.0, totalScore = 100.0, durationSeconds = 300,
            questionResults = listOf(makeResult("q1", correct = true, elapsedMs = 20_000L))
        )
        val e2 = StudyRecord(
            id = "e2", source = "考试", bankId = "b1", bankName = "题库1", title = "及格卷",
            total = 1, correct = 1, timestamp = epochOf(d2),
            earnedScore = 70.0, totalScore = 100.0, durationSeconds = 200,
            questionResults = listOf(makeResult("q2", correct = true, elapsedMs = 10_000L))
        )
        val e3 = StudyRecord(
            id = "e3", source = "考试", bankId = "b1", bankName = "题库1", title = "不及格卷",
            total = 1, correct = 0, timestamp = epochOf(d3),
            earnedScore = 50.0, totalScore = 100.0, durationSeconds = 100,
            questionResults = listOf(makeResult("q3", correct = false, elapsedMs = 30_000L))
        )
        val e4 = StudyRecord(
            id = "e4", source = "考试", bankId = "b1", bankName = "题库1", title = "无满分卷",
            total = 1, correct = 0, timestamp = epochOf(d3),
            earnedScore = null, totalScore = null, durationSeconds = 60,
            questionResults = listOf(makeResult("q4", correct = false, elapsedMs = 12_000L))
        )
        val practice = StudyRecord(
            id = "p1", source = "练习", bankId = "b1", bankName = "题库1", title = "普通练习",
            total = 1, correct = 1, timestamp = epochOf(d3),
            questionResults = listOf(makeResult("q5", correct = true, elapsedMs = 5_000L))
        )
        val sessions = studySessions(listOf(e1, e2, e3, e4, practice), setOf("b1"), null, all = false)
        val summary = computeExamAnalyticsSummary(sessions)
        assertEquals(4, summary.examCount)
        assertEquals(3, summary.scoredCount)
        assertEquals(1, summary.excellentCount)
        assertEquals(2, summary.passCount)
        assertEquals(1, summary.belowPassCount)
        assertEquals(70.0, summary.avgScoreRate!!, 0.001)
        assertEquals(90.0, summary.maxScoreRate!!, 0.001)
        assertEquals(50.0, summary.minScoreRate!!, 0.001)
        assertEquals(66.666, summary.passRate!!, 0.01)
        assertEquals(660_000L, summary.totalDurationMs)
        assertEquals(4, summary.totalAnswered)
        assertEquals(50.0, summary.overallAccuracy!!, 0.001)
        assertEquals(18_000.0, summary.meanQuestionMs!!, 0.001)
    }

    @Test
    fun dailyTrendSeriesAndAverageSupportAllFiveMetrics() {
        val d1 = LocalDate.of(2027, 1, 1)
        val d2 = LocalDate.of(2027, 1, 2)
        val e1 = StudyRecord(
            id = "e1", source = "考试", bankId = "b1", bankName = "题库1", title = "考试1",
            total = 2, correct = 1, timestamp = epochOf(d1),
            earnedScore = 60.0, totalScore = 100.0, durationSeconds = 120,
            questionResults = listOf(
                makeResult("q1", correct = true, elapsedMs = 10_000L),
                makeResult("q2", correct = false, elapsedMs = 20_000L)
            )
        )
        val e2 = StudyRecord(
            id = "e2", source = "考试", bankId = "b1", bankName = "题库1", title = "考试2",
            total = 1, correct = 1, timestamp = epochOf(d2),
            earnedScore = 80.0, totalScore = 100.0, durationSeconds = 60,
            questionResults = listOf(makeResult("q3", correct = true, elapsedMs = 30_000L))
        )
        val sessions = studySessions(listOf(e1, e2), setOf("b1"), null, all = false)

        val scoreSeries = buildDailyTrendSeries(sessions, AnalyticsTrendMetric.SCORE_RATE)
        assertEquals(listOf(d1, d2), scoreSeries.map { it.day })
        assertEquals(60.0, scoreSeries[0].value!!, 0.001)
        assertEquals(80.0, scoreSeries[1].value!!, 0.001)
        assertEquals("70.0%", computeTrendAverage(scoreSeries, AnalyticsTrendMetric.SCORE_RATE)?.second)

        val accSeries = buildDailyTrendSeries(sessions, AnalyticsTrendMetric.ACCURACY)
        assertEquals(50.0, accSeries[0].value!!, 0.001)
        assertEquals(100.0, accSeries[1].value!!, 0.001)
        assertEquals("75.0%", computeTrendAverage(accSeries, AnalyticsTrendMetric.ACCURACY)?.second)

        val durSeries = buildDailyTrendSeries(sessions, AnalyticsTrendMetric.DURATION)
        assertEquals("2 分", durSeries[0].displayLabel)
        assertEquals("1 分", durSeries[1].displayLabel)
        assertEquals("1 分", computeTrendAverage(durSeries, AnalyticsTrendMetric.DURATION)?.second)

        val volSeries = buildDailyTrendSeries(sessions, AnalyticsTrendMetric.VOLUME)
        assertEquals("2 题", volSeries[0].displayLabel)
        assertEquals("1 题", volSeries[1].displayLabel)
        assertEquals("2 题", computeTrendAverage(volSeries, AnalyticsTrendMetric.VOLUME)?.second)

        val meanSeries = buildDailyTrendSeries(sessions, AnalyticsTrendMetric.MEAN_TIME)
        assertEquals("15.0 秒", meanSeries[0].displayLabel)
        assertEquals("30.0 秒", meanSeries[1].displayLabel)
        assertEquals("22.5 秒", computeTrendAverage(meanSeries, AnalyticsTrendMetric.MEAN_TIME)?.second)
    }

    @Test
    fun timeBucketsTypeEfficiencyQuadrantAndRepeatSummary() {
        assertEquals(0, timeBucketIndex(10_000L))
        assertEquals(1, timeBucketIndex(10_001L))
        assertEquals(1, timeBucketIndex(30_000L))
        assertEquals(2, timeBucketIndex(45_000L))
        assertEquals(3, timeBucketIndex(120_000L))
        assertEquals(4, timeBucketIndex(120_001L))

        val day1 = LocalDate.of(2027, 1, 1)
        val day2 = LocalDate.of(2027, 1, 2)
        val judgeQ = Question(
            id = "j1", type = QuestionType.JUDGE, question = "判断1",
            options = emptyList(), answer = listOf("对")
        )
        val r1 = StudyRecord(
            id = "r1", source = "练习", bankId = "b1", bankName = "题库1", title = "练习1",
            total = 6, correct = 3, timestamp = epochOf(day1),
            questionResults = listOf(
                makeResult("q1", correct = false, elapsedMs = 20_000L),
                makeResult("q2", correct = false, elapsedMs = 5_000L),
                makeResult("q3", correct = true, elapsedMs = 30_000L),
                makeResult("q4", correct = true, elapsedMs = 10_000L),
                makeResult("q5", correct = true, elapsedMs = 15_000L),
                StudyQuestionResult(
                    question = judgeQ, userAnswer = listOf("对"), correct = true,
                    answerText = "对", autoScored = true, sourceBankId = "b1",
                    sourceBankName = "题库1", elapsedMs = 4_000L
                )
            )
        )
        val r2 = StudyRecord(
            id = "r2", source = "练习", bankId = "b1", bankName = "题库1", title = "练习2",
            total = 2, correct = 1, timestamp = epochOf(day2),
            questionResults = listOf(
                makeResult("q1", correct = true, elapsedMs = 12_000L),
                makeResult("q2", correct = false, elapsedMs = 18_000L)
            )
        )
        val answers = studySessions(listOf(r1, r2), setOf("b1"), null, all = false)
            .flatMap { it.answers }.filter { it.answered }
        val efficiency = computeTypeEfficiency(answers)
        assertEquals(2, efficiency.size)
        assertEquals(QuestionType.SINGLE, efficiency[0].type)
        assertEquals(7, efficiency[0].count)
        assertEquals(true, efficiency[0].qualifiesForSpeedSplit)
        assertEquals(QuestionType.JUDGE, efficiency[1].type)
        assertEquals(1, efficiency[1].count)
        assertEquals(false, efficiency[1].qualifiesForSpeedSplit)

        val singleMedian = efficiency[0].medianMs!!
        val slowWrong = answers.first { it.result.question.id == "q1" && it.record.id == "r1" }
        val fastWrong = answers.first { it.result.question.id == "q2" && it.record.id == "r1" }
        val slowRight = answers.first { it.result.question.id == "q3" }
        val fastRight = answers.first { it.result.question.id == "q4" }
        assertEquals("慢且错", classifyAttemptQuadrant(slowWrong, singleMedian))
        assertEquals("快且错", classifyAttemptQuadrant(fastWrong, singleMedian))
        assertEquals("慢且对", classifyAttemptQuadrant(slowRight, singleMedian))
        assertEquals("快且对", classifyAttemptQuadrant(fastRight, singleMedian))
        assertEquals(null, classifyAttemptQuadrant(answers.first { it.result.question.id == "j1" }, null))

        val repeat = computeRepeatAnswerSummary(answers)
        assertEquals(2, repeat.distinctWrongCount)
        assertEquals(2, repeat.repeatCount)
        assertEquals(1, repeat.repeatCorrectCount)
        assertEquals(1, repeat.repeatWrongCount)
        assertEquals(50.0, repeat.repeatCorrectRate!!, 0.001)
        assertEquals(50.0, repeat.repeatWrongRate!!, 0.001)

        val emptyRepeat = computeRepeatAnswerSummary(emptyList())
        assertEquals(0, emptyRepeat.distinctWrongCount)
        assertEquals(null, emptyRepeat.repeatCorrectRate)
    }
}
