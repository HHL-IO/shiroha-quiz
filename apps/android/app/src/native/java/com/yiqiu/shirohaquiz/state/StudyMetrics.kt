package com.yiqiu.shirohaquiz.state

internal data class TimedAnswer(val recordId: String, val position: Int, val title: String, val ms: Long)
internal data class StudyMetrics(val practice: Int, val exams: Int, val timeMs: Long, val meanMs: Double?, val longest: TimedAnswer?)

internal val StudyRecord.isExamRecord: Boolean
    get() = source.contains("考试") || (source in listOf("web", "web-backup", "") && title.contains("考试"))

/** Practice duration prefers summed per-question active answering time over session wall-clock span. */
internal fun StudyRecord.effectiveDurationSeconds(): Int? {
    val stored = durationSeconds ?: return null
    if (isExamRecord) return stored
    val times = questionResults.mapNotNull { it.elapsedMs?.takeIf { ms -> ms > 0 } }
    return if (times.isEmpty()) stored else (times.sum() / 1000L).toInt()
}

internal fun studyMetrics(records: List<StudyRecord>, ids: Set<String>, keys: Set<Pair<String, String>>?, all: Boolean): StudyMetrics {
    val sessions = studySessions(records, ids, keys, all)
    val timed = sessions.flatMap { it.answers }.filter { it.ms != null }
    val slow = timed.maxByOrNull { it.ms!! }
    return StudyMetrics(sessions.count { !it.record.isExamRecord }, sessions.count { it.record.isExamRecord },
        sessions.sumOf { it.duration }, timed.takeIf { it.isNotEmpty() }?.map { it.ms!! }?.average(),
        slow?.let { TimedAnswer(it.record.id, it.position, "${it.bankName} · ${it.result.question.question}", it.ms!!) })
}

internal typealias StudyKey = Pair<String, String>

internal data class Attempt(val record: StudyRecord, val position: Int, val result: StudyQuestionResult) {
    val key = (result.sourceBankId ?: record.bankId.orEmpty()) to result.question.id
    val bankName = result.sourceBankName ?: record.bankName
    val answered = result.hasAnswer()
    val ms = result.elapsedMs?.takeIf { answered && it > 0 }
    val graded = answered && result.autoScored
}

internal class StudySession(val record: StudyRecord, val answers: List<Attempt>, val whole: Boolean) {
    val day = java.time.Instant.ofEpochMilli(record.timestamp).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    private val questionTimeSum: Long? =
        answers.mapNotNull { it.result.elapsedMs?.takeIf { ms -> ms > 0 } }.takeIf { it.isNotEmpty() }?.sum()
    val duration = when {
        record.isExamRecord && whole && record.durationSeconds != null -> record.durationSeconds * 1000L
        questionTimeSum != null -> questionTimeSum
        whole && record.durationSeconds != null -> record.durationSeconds * 1000L
        else -> 0L
    }
    val scoreRate = if (whole && record.earnedScore != null && (record.totalScore ?: 0.0) > 0)
        record.earnedScore * 100 / record.totalScore!! else null
}

internal fun studySessions(records: List<StudyRecord>, ids: Set<String>, keys: Set<StudyKey>?, all: Boolean) =
    records.distinctBy { it.id }.mapNotNull { record ->
        val answers = record.questionResults.mapIndexedNotNull { i, result ->
            val bank = result.sourceBankId ?: record.bankId
            if (all || (bank in ids && (keys == null || (bank to result.question.id) in keys)))
                Attempt(record, i + 1, result) else null
        }
        val legacy = record.questionResults.isEmpty() && keys == null && record.bankId in ids
        if (!all && !legacy && answers.isEmpty()) return@mapNotNull null
        val whole = all || legacy || (answers.size == record.questionResults.size &&
            (record.bankId in ids && keys == null || answers.size == record.total))
        StudySession(record, answers, whole)
    }.sortedByDescending { it.record.timestamp }

internal fun List<Attempt>.accuracy(): Double? {
    val graded = filter { it.graded }
    return if (graded.isEmpty()) null else 100.0 * graded.count { it.result.correct } / graded.size
}

internal fun List<Attempt>.medianTime(): Double? {
    val sorted = mapNotNull { it.ms }.sorted()
    return if (sorted.isEmpty()) null else (sorted[(sorted.size-1)/2].toDouble()+sorted[sorted.size/2])/2
}

internal fun List<Attempt>.repeatResults() = filter { it.graded }.groupBy { it.key }.values.flatMap { group ->
    group.sortedBy { it.record.timestamp }.zipWithNext().filter { !it.first.result.correct }.map { it.second }
}
