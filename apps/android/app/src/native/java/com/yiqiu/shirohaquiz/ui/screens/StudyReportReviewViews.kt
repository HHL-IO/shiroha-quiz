package com.yiqiu.shirohaquiz.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.state.Attempt
import com.yiqiu.shirohaquiz.state.PracticeQuestionSource
import com.yiqiu.shirohaquiz.state.QuizRepository as Quiz
import com.yiqiu.shirohaquiz.state.StudyKey
import com.yiqiu.shirohaquiz.state.StudySession
import com.yiqiu.shirohaquiz.state.WrongStatus
import com.yiqiu.shirohaquiz.state.accuracy
import com.yiqiu.shirohaquiz.state.formatAnalyticsDuration
import com.yiqiu.shirohaquiz.state.formatAnalyticsPercent
import com.yiqiu.shirohaquiz.state.formatAnalyticsSeconds
import com.yiqiu.shirohaquiz.state.isExamRecord
import com.yiqiu.shirohaquiz.ui.components.AnalyticsBadge
import com.yiqiu.shirohaquiz.ui.components.AnalyticsEmptyStateCard
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricGrid
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricItem
import com.yiqiu.shirohaquiz.ui.components.AnalyticsSegmentedBar
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.QuestionRichContent
import com.yiqiu.shirohaquiz.ui.components.analyticsAccuracyColor
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val reviewTimestamp = DateTimeFormatter.ofPattern("MM/dd HH:mm")

private fun formatReviewDate(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).format(reviewTimestamp)

private fun attemptOutcomeLabel(attempt: Attempt): String = when {
    !attempt.answered -> "未答"
    !attempt.graded -> "未判分"
    attempt.result.correct -> "答对"
    else -> "答错"
}

private fun attemptOutcomeColor(attempt: Attempt): Color = when {
    !attempt.answered || !attempt.graded -> Color(0xFF94A3B8)
    attempt.result.correct -> ShirohaColors.StateSuccess
    else -> ShirohaColors.StateDanger
}

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.sessionReviewSection(
    session: StudySession,
    sources: Map<StudyKey, PracticeQuestionSource>,
    onlyWrong: Boolean,
    onToggleOnlyWrong: (Boolean) -> Unit,
    sortByTime: Boolean,
    onToggleSortByTime: (Boolean) -> Unit,
    practiceBusy: Boolean,
    examBusy: Boolean,
    onTrain: (List<StudyKey>, String) -> Unit,
    onRepeatExam: () -> Unit,
    onOpenExam: () -> Unit,
    onOpenOriginal: (String, Int) -> Unit,
    onOpenProfile: (StudyKey) -> Unit
) {
    val record = session.record
    val hits = session.answers
    val wrong = hits.filter { it.graded && !it.result.correct }
    val unansweredCount = hits.count { !it.answered }
    val slow = hits.filter { it.ms != null }.sortedByDescending { it.ms }.take(5)
    val meanMs = hits.mapNotNull { it.ms }.takeIf { it.isNotEmpty() }?.average()
    val overallAcc = hits.accuracy()

    // 1. 场次总览 Hero 卡
    item {
        val accent = MaterialTheme.colorScheme.primary
        GlassCard(contentPadding = ShirohaSpacing.Lg) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnalyticsBadge(
                    text = if (record.isExamRecord) "考试" else "练习",
                    color = if (record.isExamRecord) Color(0xFF10B981) else accent
                )
                if (!session.whole) {
                    AnalyticsBadge(text = "仅当前范围", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (record.autoSubmitted) {
                    AnalyticsBadge(text = "自动交卷", color = ShirohaColors.StateWarning)
                }
            }
            Spacer(Modifier.height(ShirohaSpacing.Sm))
            Text(
                text = record.title.ifBlank { record.bankName },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = formatReviewDate(record.timestamp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(ShirohaSpacing.Md))
            AnalyticsMetricGrid(
                items = listOf(
                    AnalyticsMetricItem("总用时", formatAnalyticsDuration(session.duration)),
                    AnalyticsMetricItem("正确率", formatAnalyticsPercent(overallAcc), analyticsAccuracyColor(overallAcc)),
                    AnalyticsMetricItem("得分率", formatAnalyticsPercent(session.scoreRate), analyticsAccuracyColor(session.scoreRate)),
                    AnalyticsMetricItem("答错", "${wrong.size} 题", if (wrong.isNotEmpty()) ShirohaColors.StateDanger else MaterialTheme.colorScheme.onSurface),
                    AnalyticsMetricItem("未答", "$unansweredCount 题"),
                    AnalyticsMetricItem("平均用时", formatAnalyticsSeconds(meanMs))
                ),
                columns = 3
            )
            Spacer(Modifier.height(ShirohaSpacing.Md))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
            ) {
                ReviewActionPill(
                    label = "查看整场答题详情 ›",
                    primary = true,
                    onClick = { onOpenOriginal(record.id, 0) }
                )
                val wrongAvailable = wrong.count { it.key in sources }
                if (wrongAvailable > 0 || (practiceBusy && wrong.isNotEmpty())) {
                    ReviewActionPill(
                        label = if (practiceBusy) "继续练习" else "重练错题 · $wrongAvailable 题",
                        icon = Icons.Rounded.PlayArrow,
                        primary = false,
                        onClick = { onTrain(wrong.map { it.key }, "重练错题") }
                    )
                }
                val slowAvailable = slow.count { it.key in sources }
                if (slowAvailable > 0 && !practiceBusy) {
                    ReviewActionPill(
                        label = "重练耗时题 · $slowAvailable 题",
                        primary = false,
                        onClick = { onTrain(slow.map { it.key }, "重练耗时题") }
                    )
                }
                if (record.isExamRecord && hits.isNotEmpty() && hits.all { it.key in sources }) {
                    ReviewActionPill(
                        label = if (examBusy) "继续当前考试" else "再次考试",
                        icon = Icons.Rounded.Replay,
                        primary = false,
                        onClick = { if (examBusy) onOpenExam() else onRepeatExam() }
                    )
                }
            }
        }
    }

    // 2. 结构化题型表现卡
    val typeGroups = hits.groupBy { it.result.question.type }.entries.sortedByDescending { it.value.size }
    if (typeGroups.isNotEmpty()) {
        item {
            GlassCard(contentPadding = ShirohaSpacing.Lg) {
                Text(
                    text = "题型表现",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(ShirohaSpacing.Sm))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("题型", Modifier.weight(1.4f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("正确率", Modifier.weight(0.95f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                    Text("用时", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                }
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    typeGroups.forEach { (type, entries) ->
                        val acc = entries.accuracy()
                        val accColor = analyticsAccuracyColor(acc)
                        val durationMs = entries.sumOf { it.result.elapsedMs ?: 0L }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(ShirohaRadius.Sm),
                            color = ShirohaColors.CardMuted,
                            border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1.4f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = typeLabelForRecord(type),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        AnalyticsBadge(text = "${entries.size} 题", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        text = formatAnalyticsPercent(acc),
                                        modifier = Modifier.weight(0.95f),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = accColor,
                                        textAlign = TextAlign.End
                                    )
                                    Text(
                                        text = formatAnalyticsDuration(durationMs),
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.End
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ((acc ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape),
                                    color = accColor,
                                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 3. 逐题复盘列表（支持只看错题 + 按用时/按题号）
    val filtered = if (onlyWrong) wrong else hits
    val displayed = if (sortByTime) {
        filtered.sortedWith(compareByDescending<Attempt> { it.ms ?: -1L }.thenBy { it.position })
    } else {
        filtered.sortedBy { it.position }
    }

    item {
        val accent = MaterialTheme.colorScheme.primary
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = ShirohaSpacing.Xs),
            verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
            ) {
                Text(
                    text = "逐题复盘",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                AnalyticsBadge(text = "${displayed.size} 题", color = accent)
                Spacer(Modifier.weight(1f))
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .testTag("review_sort_toggle")
                        .clickable { onToggleSortByTime(!sortByTime) },
                    shape = CircleShape,
                    color = ShirohaColors.CardSoft,
                    border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, null, Modifier.size(15.dp), tint = accent)
                        Text(
                            text = if (sortByTime) "按用时" else "按题号",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            AnalyticsSegmentedBar(
                labels = listOf("全部 (${hits.size})", "只看错题 (${wrong.size})"),
                selectedIndex = if (onlyWrong) 1 else 0,
                onSelect = { onToggleOnlyWrong(it == 1) },
                testTagPrefix = "review_filter_tab"
            )
        }
    }

    if (displayed.isEmpty()) {
        item {
            AnalyticsEmptyStateCard(
                icon = Icons.Rounded.History,
                title = "没有符合条件的题目",
                message = if (onlyWrong) "太棒了！本场记录没有答错的题目。" else "本场记录暂无逐题作答明细。"
            )
        }
        return
    }

    items(displayed, key = { "rev_${record.id}_${it.position}" }) { hit ->
        val accent = MaterialTheme.colorScheme.primary
        val stripColor = attemptOutcomeColor(hit)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ShirohaRadius.Lg))
                .clickable { onOpenOriginal(record.id, hit.position) },
            shape = RoundedCornerShape(ShirohaRadius.Lg),
            color = ShirohaColors.CardSoft,
            border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(54.dp)
                        .background(stripColor, CircleShape)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AnalyticsBadge(text = "第 ${hit.position} 题", color = accent)
                        AnalyticsBadge(text = attemptOutcomeLabel(hit), color = stripColor)
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = formatAnalyticsSeconds(hit.ms),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = hit.result.question.question,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "查看原题 ›",
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onOpenOriginal(record.id, hit.position) }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "学习档案 ›",
                            modifier = Modifier
                                .clip(CircleShape)
                                .testTag("review_open_profile_${hit.position}")
                                .clickable { onOpenProfile(hit.key) }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.questionProfileSection(
    key: StudyKey,
    history: List<Attempt>,
    source: PracticeQuestionSource?,
    practiceBusy: Boolean,
    onTrainSingle: () -> Unit,
    onAskAi: () -> Unit,
    onOpenOriginal: (String, Int) -> Unit
) {
    val question = source?.question ?: history.firstOrNull()?.result?.question
    val bankName = source?.bankName ?: history.firstOrNull()?.bankName.orEmpty()
    val wrongEntry = Quiz.wrongBook.firstOrNull { it.bankId == key.first && it.question.id == key.second }
    val note = Quiz.noteFor(key.first, key.second)
    val acc = history.accuracy()
    val meanMs = history.mapNotNull { it.ms }.takeIf { it.isNotEmpty() }?.average()
    val latestMs = history.maxByOrNull { it.record.timestamp }?.ms
    val maxMs = history.mapNotNull { it.ms }.maxOrNull()

    // 1. 单题富文本档案卡
    item {
        val accent = MaterialTheme.colorScheme.primary
        GlassCard(contentPadding = ShirohaSpacing.Lg) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (bankName.isNotBlank()) {
                    AnalyticsBadge(text = bankName, color = accent)
                }
                if (question != null) {
                    AnalyticsBadge(
                        text = typeLabelForRecord(question.type),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (wrongEntry != null) {
                    val statusColor = when (wrongEntry.status) {
                        WrongStatus.MASTERED.label -> ShirohaColors.StateSuccess
                        WrongStatus.REVIEWING.label -> ShirohaColors.StateWarning
                        else -> ShirohaColors.StateDanger
                    }
                    AnalyticsBadge(text = wrongEntry.status, color = statusColor)
                }
            }

            if (question != null) {
                Spacer(Modifier.height(ShirohaSpacing.Md))
                QuestionRichContent(
                    text = question.question,
                    images = question.images,
                    excludeText = question.analysis,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxPreviewHeight = 220.dp,
                    showMeta = false
                )
            }

            if (note != null && !note.empty) {
                Spacer(Modifier.height(ShirohaSpacing.Md))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(ShirohaRadius.Md),
                    color = ShirohaColors.CardMuted,
                    border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (note.reasons.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                note.reasons.forEach { reason ->
                                    AnalyticsBadge(text = reason, color = ShirohaColors.StateWarning)
                                }
                            }
                        }
                        if (note.text.isNotBlank()) {
                            Text(
                                text = note.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(ShirohaSpacing.Md))
            AnalyticsMetricGrid(
                items = listOf(
                    AnalyticsMetricItem("历次作答", "${history.size} 次"),
                    AnalyticsMetricItem("正确率", formatAnalyticsPercent(acc), analyticsAccuracyColor(acc)),
                    AnalyticsMetricItem("平均用时", formatAnalyticsSeconds(meanMs))
                ),
                columns = 3
            )
            Spacer(Modifier.height(ShirohaSpacing.Sm))
            AnalyticsMetricGrid(
                items = listOf(
                    AnalyticsMetricItem("最近用时", formatAnalyticsSeconds(latestMs)),
                    AnalyticsMetricItem("最长用时", formatAnalyticsSeconds(maxMs))
                ),
                columns = 2
            )

            Spacer(Modifier.height(ShirohaSpacing.Md))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
            ) {
                if (source != null) {
                    Box(Modifier.align(Alignment.CenterVertically)) {
                        ReviewActionPill(
                            label = if (practiceBusy) "继续未结束的练习" else "单题练习",
                            icon = Icons.Rounded.PlayArrow,
                            primary = true,
                            onClick = onTrainSingle
                        )
                    }
                    Box(Modifier.align(Alignment.CenterVertically)) {
                        NoteLink(source.bankId, source.question.id, expanded = true)
                    }
                    Box(Modifier.align(Alignment.CenterVertically)) {
                        ReviewActionPill(
                            label = "问 AI",
                            icon = Icons.Rounded.AutoAwesome,
                            primary = false,
                            onClick = onAskAi
                        )
                    }
                }
            }
        }
    }

    // 2. 历次作答时间轴
    item {
        val accent = MaterialTheme.colorScheme.primary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = ShirohaSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
        ) {
            Text(
                text = "历次作答 · 全部日期",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            AnalyticsBadge(text = "${history.size} 次", color = accent)
        }
    }

    if (history.isEmpty()) {
        item {
            AnalyticsEmptyStateCard(
                icon = Icons.Rounded.History,
                title = "暂无保留的作答记录",
                message = "完成一次包含此题的练习或考试后，记录会自动汇总到这里。"
            )
        }
        return
    }

    items(history.sortedByDescending { it.record.timestamp }, key = { "prof_${it.record.id}_${it.position}" }) { hit ->
        val stripColor = attemptOutcomeColor(hit)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ShirohaRadius.Lg))
                .clickable { onOpenOriginal(hit.record.id, hit.position) },
            shape = RoundedCornerShape(ShirohaRadius.Lg),
            color = ShirohaColors.CardSoft,
            border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(38.dp)
                        .background(stripColor, CircleShape)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = formatReviewDate(hit.record.timestamp),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        AnalyticsBadge(text = attemptOutcomeLabel(hit), color = stripColor)
                    }
                    Text(
                        text = "${hit.record.title.ifBlank { hit.bankName }} · 第 ${hit.position} 题",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatAnalyticsSeconds(hit.ms),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
private fun ReviewActionPill(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (primary) accent else ShirohaColors.CardMuted,
        border = if (primary) null else BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineStrong)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = if (primary) ShirohaColors.TextOnBrand else accent
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (primary) ShirohaColors.TextOnBrand else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
