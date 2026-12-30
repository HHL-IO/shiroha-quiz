package com.yiqiu.shirohaquiz.state

import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import kotlin.math.roundToInt

/**
 * PTA-style question type buckets used for bank completion overview
 * and one-tap in-practice type switching.
 * Order matches the common exam/PTA review flow.
 */
enum class PracticeTypeBucket(val label: String, val shortLabel: String) {
    JUDGE("判断题", "判断"),
    SINGLE("单选题", "单选"),
    MULTIPLE("多选题", "多选"),
    MATCHING("B 型题", "B型"),
    CLOZE("完形填空", "完形"),
    BLANK("填空题", "填空"),
    SHORT("简答题", "简答");

    companion object {
        fun fromNameOrNull(name: String?): PracticeTypeBucket? {
            if (name.isNullOrBlank()) return null
            return entries.firstOrNull { it.name == name }
        }
    }
}

fun Question.practiceTypeBucket(): PracticeTypeBucket =
    if (isMatching) PracticeTypeBucket.MATCHING
    else when (type) {
        QuestionType.JUDGE -> PracticeTypeBucket.JUDGE
        QuestionType.SINGLE -> PracticeTypeBucket.SINGLE
        QuestionType.MULTIPLE -> PracticeTypeBucket.MULTIPLE
        QuestionType.CLOZE -> PracticeTypeBucket.CLOZE
        QuestionType.BLANK -> PracticeTypeBucket.BLANK
        QuestionType.SHORT -> PracticeTypeBucket.SHORT
    }

data class BankTypeProgressItem(
    val bucket: PracticeTypeBucket,
    val totalCount: Int,
    val answeredCount: Int,
    val gradedCount: Int = 0,
    val correctCount: Int = 0,
    val wrongBookCount: Int = 0
) {
    val progressRatio: Float
        get() = if (totalCount <= 0) 0f else (answeredCount.toFloat() / totalCount).coerceIn(0f, 1f)

    val progressPercent: Int
        get() = computeProgressPercent(answeredCount, totalCount)

    val accuracyPercent: Int?
        get() = if (gradedCount <= 0) null else ((correctCount * 100f) / gradedCount).roundToInt().coerceIn(0, 100)

    val isCompleted: Boolean
        get() = totalCount > 0 && answeredCount >= totalCount
}

data class BankOverviewProgress(
    val bankId: String,
    val totalCount: Int,
    val answeredCount: Int,
    val elapsedMinutes: Int,
    val overallAccuracyPercent: Int?,
    val items: List<BankTypeProgressItem>
) {
    val progressRatio: Float
        get() = if (totalCount <= 0) 0f else (answeredCount.toFloat() / totalCount).coerceIn(0f, 1f)

    val progressPercent: Int
        get() = computeProgressPercent(answeredCount, totalCount)

    val statusLabel: String
        get() = when {
            answeredCount <= 0 -> "未开始"
            totalCount > 0 && answeredCount >= totalCount -> "已完成"
            else -> "答题中"
        }
}

internal fun computeProgressPercent(answeredCount: Int, totalCount: Int): Int = when {
    totalCount <= 0 -> 0
    answeredCount <= 0 -> 0
    answeredCount >= totalCount -> 100
    else -> ((answeredCount * 100f) / totalCount).roundToInt().coerceIn(1, 99)
}

internal fun computeElapsedMinutes(totalMs: Long): Int = when {
    totalMs <= 0L -> 0
    totalMs < 60_000L -> 1
    else -> ((totalMs + 30_000L) / 60_000L).toInt()
}
