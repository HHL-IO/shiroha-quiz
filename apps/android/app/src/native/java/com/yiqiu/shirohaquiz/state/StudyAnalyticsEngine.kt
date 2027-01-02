package com.yiqiu.shirohaquiz.state

import com.yiqiu.shirohaquiz.importer.model.QuestionType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal enum class AnalyticsScopeMode {
    PRACTICE_SCOPE,
    ALL_BANKS,
    SINGLE_BANK
}

internal data class AnalyticsScopeSelection(
    val mode: AnalyticsScopeMode,
    val bankId: String? = null
) {
    fun toLegacyRange(): Int = when (mode) {
        AnalyticsScopeMode.SINGLE_BANK -> 0
        AnalyticsScopeMode.PRACTICE_SCOPE -> 1
        AnalyticsScopeMode.ALL_BANKS -> 2
    }

    companion object {
        fun fromLegacyRange(range: Int, bankId: String?): AnalyticsScopeSelection = when (range) {
            0 -> AnalyticsScopeSelection(AnalyticsScopeMode.SINGLE_BANK, bankId)
            1 -> AnalyticsScopeSelection(AnalyticsScopeMode.PRACTICE_SCOPE)
            else -> AnalyticsScopeSelection(AnalyticsScopeMode.ALL_BANKS)
        }
    }
}

internal enum class AnalyticsTimeRange(val label: String) {
    TODAY("今日"),
    LAST_7_DAYS("近7天"),
    LAST_30_DAYS("近30天"),
    ALL("全部"),
    CUSTOM("自定义");

    fun resolveDateBounds(
        today: LocalDate,
        customStart: LocalDate? = null,
        customEnd: LocalDate? = null
    ): Pair<LocalDate, LocalDate> = when (this) {
        TODAY -> today to today
        LAST_7_DAYS -> today.minusDays(6) to today
        LAST_30_DAYS -> today.minusDays(29) to today
        ALL -> LocalDate.MIN to today
        CUSTOM -> {
            val a = customStart ?: today.minusDays(29)
            val b = customEnd ?: today
            if (a <= b) a to b else b to a
        }
    }

    fun compactLabel(
        customStart: LocalDate? = null,
        customEnd: LocalDate? = null
    ): String = if (this == CUSTOM && customStart != null && customEnd != null) {
        val (start, end) = if (customStart <= customEnd) customStart to customEnd else customEnd to customStart
        val fmt = DateTimeFormatter.ofPattern("MM/dd")
        "${start.format(fmt)}–${end.format(fmt)}"
    } else {
        "时间：$label"
    }
}

internal enum class AnalyticsRecordFilter(val label: String, val shortLabel: String) {
    ALL("全部记录", "全部"),
    PRACTICE_ONLY("练习", "练习"),
    EXAM_ONLY("考试", "考试")
}

internal data class AnalyticsDistribution(
    val ordinaryPracticed: Int,
    val mastered: Int,
    val reviewing: Int,
    val weak: Int,
    val untried: Int
) {
    val total: Int = ordinaryPracticed + mastered + reviewing + weak + untried
    val practicedCount: Int = total - untried
    val coveragePercent: Double = if (total == 0) 0.0 else practicedCount * 100.0 / total

    fun counts(): IntArray = intArrayOf(ordinaryPracticed, mastered, reviewing, weak, untried)

    fun ratioAt(index: Int): Float {
        if (total <= 0) return 0f
        val count = when (index) {
            0 -> ordinaryPracticed
            1 -> mastered
            2 -> reviewing
            3 -> weak
            4 -> untried
            else -> 0
        }
        return (count.toFloat() / total).coerceIn(0f, 1f)
    }

    fun percentAt(index: Int): Double = ratioAt(index) * 100.0

    companion object {
        fun fromCounts(counts: IntArray): AnalyticsDistribution = AnalyticsDistribution(
            ordinaryPracticed = counts.getOrElse(0) { 0 },
            mastered = counts.getOrElse(1) { 0 },
            reviewing = counts.getOrElse(2) { 0 },
            weak = counts.getOrElse(3) { 0 },
            untried = counts.getOrElse(4) { 0 }
        )
    }
}

internal data class AnalyticsStreakSummary(
    val activeDays: Int,
    val currentStreak: Int,
    val longestStreak: Int
)

internal fun computeStreaks(days: Set<LocalDate>, today: LocalDate): AnalyticsStreakSummary {
    if (days.isEmpty()) return AnalyticsStreakSummary(0, 0, 0)
    val sorted = days.sorted()
    var longest = 1
    var run = 1
    for (i in 1 until sorted.size) {
        if (sorted[i] == sorted[i - 1].plusDays(1)) {
            run++
            if (run > longest) longest = run
        } else {
            run = 1
        }
    }
    val current = if (today in days) {
        var c = 0
        var cursor = today
        while (cursor in days) {
            c++
            cursor = cursor.minusDays(1)
        }
        c
    } else {
        0
    }
    return AnalyticsStreakSummary(
        activeDays = days.size,
        currentStreak = current,
        longestStreak = longest
    )
}

internal data class AnalyticsHubSummaries(
    val statsSubtitle: String,
    val efficiencySubtitle: String,
    val examSubtitle: String,
    val weaknessSubtitle: String
)

internal fun buildAnalyticsHubSummaries(
    sessions: List<StudySession>,
    wrongCount: Int
): AnalyticsHubSummaries {
    val activeDays = sessions.map { it.day }.toSet().size
    val statsSubtitle = if (sessions.isNotEmpty()) {
        "$activeDays 天活跃 · ${sessions.size} 场记录"
    } else {
        "暂无学习记录"
    }

    val answers = sessions.flatMap { it.answers }.filter { it.answered }
    val timed = answers.filter { it.ms != null }
    val efficiencySubtitle = if (timed.isNotEmpty()) {
        val meanMs = timed.mapNotNull { it.ms }.average()
        val medianMs = timed.medianTime()
        "均时 ${formatAnalyticsSeconds(meanMs)} · 中位 ${formatAnalyticsSeconds(medianMs)}"
    } else {
        "暂无计时数据"
    }

    val examSessions = sessions.filter { it.record.isExamRecord }
    val examScores = examSessions.mapNotNull { it.scoreRate }
    val examSubtitle = when {
        examSessions.isEmpty() -> "暂无考试记录"
        examScores.isNotEmpty() -> "${examSessions.size} 场考试 · 均分 ${formatAnalyticsPercent(examScores.average())}"
        else -> "${examSessions.size} 场考试"
    }

    val repeatAcc = answers.repeatResults().accuracy()
    val weaknessSubtitle = when {
        wrongCount <= 0 -> "当前范围暂无错题"
        repeatAcc != null -> "$wrongCount 道错题 · 再答正确 ${formatAnalyticsPercent(repeatAcc)}"
        else -> "$wrongCount 道待巩固错题"
    }

    return AnalyticsHubSummaries(
        statsSubtitle = statsSubtitle,
        efficiencySubtitle = efficiencySubtitle,
        examSubtitle = examSubtitle,
        weaknessSubtitle = weaknessSubtitle
    )
}

internal fun formatAnalyticsPercent(value: Double?): String =
    value?.let { "%.1f%%".format(it) } ?: "—"

internal fun formatAnalyticsSeconds(ms: Double?): String =
    ms?.let { "%.1f 秒".format(it / 1000.0) } ?: "—"

internal fun formatAnalyticsSeconds(ms: Long?): String =
    ms?.let { formatAnalyticsSeconds(it.toDouble()) } ?: "—"

internal fun formatAnalyticsDuration(ms: Long): String {
    if (ms <= 0L) return "—"
    val totalSeconds = ms / 1000L
    return when {
        ms >= 3_600_000L -> "${ms / 3_600_000L} 时 ${ms / 60_000L % 60L} 分"
        ms >= 60_000L -> "${ms / 60_000L} 分 ${totalSeconds % 60L} 秒"
        else -> "%.1f 秒".format(ms / 1000.0)
    }
}

internal fun formatAnalyticsDurationCompact(ms: Long): String {
    if (ms <= 0L) return "—"
    val seconds = ms / 1000L
    return when {
        seconds < 60L -> "$seconds 秒"
        seconds < 3_600L -> "${seconds / 60L} 分"
        else -> "${seconds / 3_600L}时${seconds / 60L % 60L}分"
    }
}

internal fun Int.formatWholePercent(total: Int): String =
    if (total <= 0) "0%" else "${(this * 100f / total).roundToInt()}%"

internal data class ExamAnalyticsSummary(
    val examCount: Int,
    val scoredCount: Int,
    val avgScoreRate: Double?,
    val maxScoreRate: Double?,
    val minScoreRate: Double?,
    val passCount: Int,
    val excellentCount: Int,
    val belowPassCount: Int,
    val passRate: Double?,
    val totalDurationMs: Long,
    val totalAnswered: Int,
    val overallAccuracy: Double?,
    val meanQuestionMs: Double?
)

internal fun computeExamAnalyticsSummary(sessions: List<StudySession>): ExamAnalyticsSummary {
    val exams = sessions.filter { it.record.isExamRecord }
    val scores = exams.mapNotNull { it.scoreRate }
    val excellent = scores.count { it >= 85.0 }
    val pass = scores.count { it >= 60.0 }
    val belowPass = scores.count { it < 60.0 }
    val answers = exams.flatMap { it.answers }.filter { it.answered }
    val timed = answers.mapNotNull { it.ms }
    return ExamAnalyticsSummary(
        examCount = exams.size,
        scoredCount = scores.size,
        avgScoreRate = scores.takeIf { it.isNotEmpty() }?.average(),
        maxScoreRate = scores.maxOrNull(),
        minScoreRate = scores.minOrNull(),
        passCount = pass,
        excellentCount = excellent,
        belowPassCount = belowPass,
        passRate = if (scores.isNotEmpty()) pass * 100.0 / scores.size else null,
        totalDurationMs = exams.sumOf { it.duration },
        totalAnswered = answers.size,
        overallAccuracy = answers.accuracy(),
        meanQuestionMs = timed.takeIf { it.isNotEmpty() }?.average()
    )
}

internal enum class AnalyticsTrendMetric(val label: String, val isRate: Boolean) {
    SCORE_RATE("得分率", true),
    ACCURACY("正确率", true),
    DURATION("用时", false),
    VOLUME("作答量", false),
    MEAN_TIME("平均用时", false)
}

internal fun trendMetricsFor(isExam: Boolean): List<AnalyticsTrendMetric> = if (isExam) {
    listOf(
        AnalyticsTrendMetric.SCORE_RATE,
        AnalyticsTrendMetric.ACCURACY,
        AnalyticsTrendMetric.DURATION,
        AnalyticsTrendMetric.VOLUME,
        AnalyticsTrendMetric.MEAN_TIME
    )
} else {
    listOf(
        AnalyticsTrendMetric.DURATION,
        AnalyticsTrendMetric.VOLUME,
        AnalyticsTrendMetric.ACCURACY,
        AnalyticsTrendMetric.MEAN_TIME
    )
}

internal data class DailyTrendPoint(
    val day: LocalDate,
    val value: Double?,
    val displayLabel: String,
    val sessionCount: Int
)

private fun formatTrendValue(metric: AnalyticsTrendMetric, value: Double?): String = when (metric) {
    AnalyticsTrendMetric.DURATION -> value?.toLong()?.let(::formatAnalyticsDurationCompact) ?: "—"
    AnalyticsTrendMetric.MEAN_TIME -> formatAnalyticsSeconds(value)
    AnalyticsTrendMetric.VOLUME -> value?.let { "${it.roundToInt()} 题" } ?: "—"
    AnalyticsTrendMetric.SCORE_RATE, AnalyticsTrendMetric.ACCURACY -> formatAnalyticsPercent(value)
}

internal fun buildDailyTrendSeries(
    sessions: List<StudySession>,
    metric: AnalyticsTrendMetric
): List<DailyTrendPoint> = sessions
    .groupBy { it.day }
    .entries
    .sortedBy { it.key }
    .map { (day, rows) ->
        val answers = rows.flatMap { it.answers }.filter { it.answered }
        val value = when (metric) {
            AnalyticsTrendMetric.SCORE_RATE -> rows.mapNotNull { it.scoreRate }.takeIf { it.isNotEmpty() }?.average()
            AnalyticsTrendMetric.ACCURACY -> answers.accuracy()
            AnalyticsTrendMetric.DURATION -> rows.sumOf { it.duration }.toDouble().takeIf { it > 0.0 }
            AnalyticsTrendMetric.VOLUME -> answers.size.toDouble()
            AnalyticsTrendMetric.MEAN_TIME -> answers.mapNotNull { it.ms }.takeIf { it.isNotEmpty() }?.average()
        }
        DailyTrendPoint(
            day = day,
            value = value,
            displayLabel = formatTrendValue(metric, value),
            sessionCount = rows.size
        )
    }

internal fun computeTrendAverage(
    points: List<DailyTrendPoint>,
    metric: AnalyticsTrendMetric
): Pair<Double, String>? {
    val valid = points.mapNotNull { it.value }
    if (valid.isEmpty()) return null
    val avg = valid.average()
    return avg to formatTrendValue(metric, avg)
}

internal val ANALYTICS_TIME_BUCKETS = listOf(
    "10 秒以内",
    "10–30 秒",
    "30–60 秒",
    "1–2 分钟",
    "超过 2 分钟"
)

internal fun timeBucketIndex(ms: Long): Int =
    listOf(10_000L, 30_000L, 60_000L, 120_000L).count { ms > it }

internal data class TypeEfficiencyRow(
    val type: QuestionType,
    val count: Int,
    val meanMs: Double,
    val medianMs: Double?,
    val accuracy: Double?,
    val qualifiesForSpeedSplit: Boolean
)

internal fun computeTypeEfficiency(timedAttempts: List<Attempt>): List<TypeEfficiencyRow> =
    timedAttempts
        .filter { it.ms != null }
        .groupBy { it.result.question.type }
        .entries
        .map { (type, entries) ->
            TypeEfficiencyRow(
                type = type,
                count = entries.size,
                meanMs = entries.mapNotNull { it.ms }.average(),
                medianMs = entries.medianTime(),
                accuracy = entries.accuracy(),
                qualifiesForSpeedSplit = entries.size >= 5
            )
        }
        .sortedWith(compareByDescending<TypeEfficiencyRow> { it.count }.thenByDescending { it.meanMs })

internal fun classifyAttemptQuadrant(attempt: Attempt, typeMedianMs: Double?): String? {
    val ms = attempt.ms ?: return null
    if (!attempt.graded || typeMedianMs == null) return null
    val slow = ms > typeMedianMs
    val correct = attempt.result.correct
    return when {
        slow && !correct -> "慢且错"
        slow && correct -> "慢且对"
        !slow && !correct -> "快且错"
        else -> "快且对"
    }
}

internal data class RepeatAnswerSummary(
    val distinctWrongCount: Int,
    val repeatCount: Int,
    val repeatCorrectCount: Int,
    val repeatWrongCount: Int,
    val repeatCorrectRate: Double?,
    val repeatWrongRate: Double?
)

internal fun computeRepeatAnswerSummary(answers: List<Attempt>): RepeatAnswerSummary {
    val distinctWrong = answers.filter { it.graded && !it.result.correct }.distinctBy { it.key }.size
    val repeats = answers.repeatResults()
    val correctCount = repeats.count { it.result.correct }
    val wrongCount = repeats.size - correctCount
    val correctRate = repeats.accuracy()
    return RepeatAnswerSummary(
        distinctWrongCount = distinctWrong,
        repeatCount = repeats.size,
        repeatCorrectCount = correctCount,
        repeatWrongCount = wrongCount,
        repeatCorrectRate = correctRate,
        repeatWrongRate = correctRate?.let { 100.0 - it }
    )
}
