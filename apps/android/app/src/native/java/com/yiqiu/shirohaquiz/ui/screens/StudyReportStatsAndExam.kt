package com.yiqiu.shirohaquiz.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.state.AnalyticsTrendMetric
import com.yiqiu.shirohaquiz.state.Attempt
import com.yiqiu.shirohaquiz.state.StudySession
import com.yiqiu.shirohaquiz.state.accuracy
import com.yiqiu.shirohaquiz.state.buildDailyTrendSeries
import com.yiqiu.shirohaquiz.state.computeExamAnalyticsSummary
import com.yiqiu.shirohaquiz.state.computeStreaks
import com.yiqiu.shirohaquiz.state.computeTrendAverage
import com.yiqiu.shirohaquiz.state.formatAnalyticsDuration
import com.yiqiu.shirohaquiz.state.formatAnalyticsPercent
import com.yiqiu.shirohaquiz.state.formatAnalyticsSeconds
import com.yiqiu.shirohaquiz.state.isExamRecord
import com.yiqiu.shirohaquiz.state.trendMetricsFor
import com.yiqiu.shirohaquiz.ui.components.AnalyticsActiveFilterChip
import com.yiqiu.shirohaquiz.ui.components.AnalyticsBadge
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricGrid
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricItem
import com.yiqiu.shirohaquiz.ui.components.AnalyticsTwoPane
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.analyticsAccuracyColor
import com.yiqiu.shirohaquiz.ui.components.analyticsSoftTint
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val statsShortDay = DateTimeFormatter.ofPattern("MM/dd")
private val statsTimestamp = DateTimeFormatter.ofPattern("MM/dd HH:mm")

private fun formatSessionTime(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).format(statsTimestamp)

private fun formatScoreNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)

internal fun LazyListScope.studyStatsSection(
    rows: List<StudySession>,
    answers: List<Attempt>,
    pickedDay: String,
    onPickDay: (String) -> Unit,
    onOpenSession: (StudySession) -> Unit,
    today: LocalDate = LocalDate.now()
) {
    val examCount = rows.count { it.record.isExamRecord }
    val practiceCount = rows.size - examCount
    val calendar = rows.groupingBy { it.day }.eachCount()
    val overallAcc = answers.accuracy()
    val meanMs = answers.mapNotNull { it.ms }.takeIf { it.isNotEmpty() }?.average()
    val totalDurationMs = rows.sumOf { it.duration }
    val visible = rows.filter { pickedDay.isEmpty() || it.day.toString() == pickedDay }

    item {
        GlassCard(contentPadding = ShirohaSpacing.Lg) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatAnalyticsDuration(totalDurationMs),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "累计学习 · ${rows.size} 场",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (overallAcc != null) {
                    AnalyticsBadge(
                        text = "正确率 ${formatAnalyticsPercent(overallAcc)}",
                        color = analyticsAccuracyColor(overallAcc)
                    )
                }
            }
            Spacer(Modifier.height(ShirohaSpacing.Md))
            AnalyticsMetricGrid(
                items = listOf(
                    AnalyticsMetricItem("练习", "$practiceCount 次"),
                    AnalyticsMetricItem("考试", "$examCount 次"),
                    AnalyticsMetricItem("活跃天数", "${calendar.size} 天"),
                    AnalyticsMetricItem("累计作答", "${answers.size} 次"),
                    AnalyticsMetricItem(
                        "正确率",
                        formatAnalyticsPercent(overallAcc),
                        valueColor = analyticsAccuracyColor(overallAcc)
                    ),
                    AnalyticsMetricItem("平均用时", formatAnalyticsSeconds(meanMs))
                ),
                columns = 3
            )
            Spacer(Modifier.height(ShirohaSpacing.Sm))
            Text(
                text = "按已保存记录统计，跨库仅计可归属用时。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    item {
        AnalyticsTwoPane(
            first = {
                AnalyticsTrendCard(
                    title = "学习趋势",
                    sessions = rows,
                    isExam = false,
                    pickedDay = pickedDay,
                    onPickDay = { day -> onPickDay(if (pickedDay == day) "" else day) }
                )
            },
            second = {
                AnalyticsCalendarCard(
                    days = calendar,
                    pickedDay = pickedDay,
                    today = today,
                    onPickDay = { day -> onPickDay(if (pickedDay == day) "" else day) }
                )
            }
        )
    }

    item {
        SectionHeaderRow(
            title = "学习记录",
            countLabel = "${visible.size} 场",
            pickedDay = pickedDay,
            onClearDay = { onPickDay("") }
        )
    }

    items(visible, key = { "stats_${it.record.id}" }) { row ->
        AnalyticsSessionCard(
            session = row,
            examEmphasis = false,
            onClick = { onOpenSession(row) }
        )
    }
}

internal fun LazyListScope.examAnalysisSection(
    rows: List<StudySession>,
    pickedDay: String,
    onPickDay: (String) -> Unit,
    onOpenSession: (StudySession) -> Unit
) {
    val summary = computeExamAnalyticsSummary(rows)
    val visible = rows.filter { pickedDay.isEmpty() || it.day.toString() == pickedDay }

    item {
        GlassCard(contentPadding = ShirohaSpacing.Lg) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (summary.avgScoreRate != null) {
                        Text(
                            text = formatAnalyticsPercent(summary.avgScoreRate),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = analyticsAccuracyColor(summary.avgScoreRate)
                        )
                        Text(
                            text = "平均得分率 · ${summary.examCount} 场考试",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "${summary.examCount} 场考试",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "累计用时 ${formatAnalyticsDuration(summary.totalDurationMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (summary.passRate != null) {
                    AnalyticsBadge(
                        text = "及格率 ${formatAnalyticsPercent(summary.passRate)}",
                        color = analyticsAccuracyColor(summary.passRate)
                    )
                }
            }

            if (summary.scoredCount > 0) {
                val midCount = (summary.passCount - summary.excellentCount).coerceAtLeast(0)
                Spacer(Modifier.height(ShirohaSpacing.Md))
                ScoreTierBar(
                    excellent = summary.excellentCount,
                    pass = midCount,
                    belowPass = summary.belowPassCount
                )
            }

            Spacer(Modifier.height(ShirohaSpacing.Md))
            AnalyticsMetricGrid(
                items = listOf(
                    AnalyticsMetricItem(
                        "最高得分率",
                        formatAnalyticsPercent(summary.maxScoreRate),
                        valueColor = analyticsAccuracyColor(summary.maxScoreRate)
                    ),
                    AnalyticsMetricItem(
                        "最低得分率",
                        formatAnalyticsPercent(summary.minScoreRate),
                        valueColor = analyticsAccuracyColor(summary.minScoreRate)
                    ),
                    AnalyticsMetricItem(
                        "及格场次",
                        if (summary.scoredCount > 0) "${summary.passCount}/${summary.scoredCount}" else "—"
                    ),
                    AnalyticsMetricItem("累计用时", formatAnalyticsDuration(summary.totalDurationMs)),
                    AnalyticsMetricItem("总作答题数", "${summary.totalAnswered} 题"),
                    AnalyticsMetricItem("平均单题用时", formatAnalyticsSeconds(summary.meanQuestionMs))
                ),
                columns = 3
            )
        }
    }

    item {
        AnalyticsTrendCard(
            title = "考试趋势",
            sessions = rows,
            isExam = true,
            pickedDay = pickedDay,
            onPickDay = { day -> onPickDay(if (pickedDay == day) "" else day) }
        )
    }

    item {
        SectionHeaderRow(
            title = "考试记录",
            countLabel = "${visible.size} 场",
            pickedDay = pickedDay,
            onClearDay = { onPickDay("") }
        )
    }

    items(visible, key = { "exam_${it.record.id}" }) { row ->
        AnalyticsSessionCard(
            session = row,
            examEmphasis = true,
            onClick = { onOpenSession(row) }
        )
    }
}

@Composable
private fun ScoreTierBar(excellent: Int, pass: Int, belowPass: Int) {
    val total = (excellent + pass + belowPass).coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(ShirohaColors.CardMuted)
        ) {
            if (excellent > 0) {
                Box(
                    Modifier
                        .weight(excellent.toFloat() / total)
                        .height(10.dp)
                        .background(ShirohaColors.StateSuccess)
                )
            }
            if (pass > 0) {
                Box(
                    Modifier
                        .weight(pass.toFloat() / total)
                        .height(10.dp)
                        .background(ShirohaColors.StateWarning)
                )
            }
            if (belowPass > 0) {
                Box(
                    Modifier
                        .weight(belowPass.toFloat() / total)
                        .height(10.dp)
                        .background(ShirohaColors.StateDanger)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Md)
        ) {
            TierLegendDot("优秀 ≥85%", excellent, ShirohaColors.StateSuccess)
            TierLegendDot("及格 60–84%", pass, ShirohaColors.StateWarning)
            TierLegendDot("待提升 <60%", belowPass, ShirohaColors.StateDanger)
        }
    }
}

@Composable
private fun TierLegendDot(label: String, count: Int, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(
            text = "$label · $count",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    countLabel: String,
    pickedDay: String,
    onClearDay: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = ShirohaSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        AnalyticsBadge(text = countLabel, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.weight(1f))
        if (pickedDay.isNotEmpty()) {
            AnalyticsActiveFilterChip(label = "日期：$pickedDay", onClear = onClearDay)
        }
    }
}

@Composable
internal fun AnalyticsTrendCard(
    title: String,
    sessions: List<StudySession>,
    isExam: Boolean,
    pickedDay: String,
    onPickDay: (String) -> Unit
) {
    val metrics = remember(isExam) { trendMetricsFor(isExam) }
    var metricIndex by rememberSaveable(isExam) { mutableIntStateOf(0) }
    val activeMetric = metrics.getOrElse(metricIndex) { metrics.first() }
    var menuExpanded by remember { mutableStateOf(false) }

    val series = remember(sessions, activeMetric) {
        buildDailyTrendSeries(sessions, activeMetric)
    }
    val average = remember(series, activeMetric) {
        computeTrendAverage(series, activeMetric)
    }
    val peak = remember(series, activeMetric) {
        if (activeMetric.isRate) {
            100.0
        } else {
            (series.maxOfOrNull { it.value ?: 0.0 } ?: 0.0).coerceAtLeast(1.0)
        }
    }
    val brand = MaterialTheme.colorScheme.primary
    val lineColor = ShirohaColors.LineSoft
    val scroll = rememberLazyListState()
    LaunchedEffect(series.size) {
        if (series.isNotEmpty()) {
            scroll.scrollToItem((series.size - 5).coerceAtLeast(0))
        }
    }

    GlassCard(contentPadding = ShirohaSpacing.Lg) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Box {
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .testTag("trend_metric_dropdown")
                        .clickable { menuExpanded = true },
                    shape = CircleShape,
                    color = ShirohaColors.BrandPrimarySoft,
                    border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSelected.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "指标：${activeMetric.label}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = brand
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "切换趋势指标",
                            modifier = Modifier.size(16.dp),
                            tint = brand
                        )
                    }
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    metrics.forEachIndexed { i, metric ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = metric.label,
                                    fontWeight = if (i == metricIndex) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (i == metricIndex) brand else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                metricIndex = i
                                menuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        if (average != null || (isExam && activeMetric == AnalyticsTrendMetric.SCORE_RATE)) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (average != null) {
                    Text(
                        text = "虚线均值：${average.second}",
                        style = MaterialTheme.typography.labelSmall,
                        color = brand,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (isExam && activeMetric == AnalyticsTrendMetric.SCORE_RATE) {
                    Text(
                        text = "及格线：60%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ShirohaColors.StateWarning,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(ShirohaSpacing.Sm))

        val barAreaHeight = 104.dp
        val avgRatio = average?.first?.let { (it / peak).toFloat().coerceIn(0f, 1f) }
        val passLineRatio = if (isExam && activeMetric == AnalyticsTrendMetric.SCORE_RATE) 0.6f else null

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barAreaHeight + 52.dp)
        ) {
            // 背景参考线（对齐柱体区域）
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 28.dp)
                    .height(barAreaHeight)
            ) {
                val h = size.height
                val w = size.width
                listOf(0f, 0.5f, 1f).forEach { fraction ->
                    val y = h * fraction
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                if (passLineRatio != null) {
                    val y = h * (1f - passLineRatio)
                    drawLine(
                        color = ShirohaColors.StateWarning.copy(alpha = 0.7f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = dash
                    )
                }
                if (avgRatio != null) {
                    val y = h * (1f - avgRatio)
                    drawLine(
                        color = brand.copy(alpha = 0.7f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = dash
                    )
                }
            }

            LazyRow(
                modifier = Modifier.fillMaxSize(),
                state = scroll,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(series, key = { it.day.toString() }) { point ->
                    val active = point.day.toString() == pickedDay
                    val barFraction = point.value?.let { (it / peak).toFloat().coerceIn(0.03f, 1f) } ?: 0f
                    val barColor = when {
                        point.value == null -> Color.Transparent
                        activeMetric.isRate -> analyticsAccuracyColor(point.value)
                        else -> brand
                    }
                    Column(
                        modifier = Modifier
                            .width(68.dp)
                            .clip(RoundedCornerShape(ShirohaRadius.Sm))
                            .clickable { onPickDay(point.day.toString()) }
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = point.displayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) brand else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier.height(barAreaHeight),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (point.value != null) {
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height((barAreaHeight * barFraction).coerceAtLeast(4.dp))
                                        .background(
                                            color = barColor.copy(alpha = if (active || pickedDay.isEmpty()) 0.95f else 0.35f),
                                            shape = RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 2.dp, bottomEnd = 2.dp)
                                        )
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = CircleShape,
                            color = if (active) brand else Color.Transparent
                        ) {
                            Text(
                                text = point.day.format(statsShortDay),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) ShirohaColors.TextOnBrand else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(ShirohaSpacing.Xs))
        Text(
            text = "共 ${series.size} 个活跃日 · 点选柱条筛选当日场次",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun AnalyticsCalendarCard(
    days: Map<LocalDate, Int>,
    pickedDay: String,
    today: LocalDate,
    onPickDay: (String) -> Unit
) {
    var monthText by rememberSaveable {
        mutableStateOf((days.keys.maxOrNull() ?: today).withDayOfMonth(1).toString())
    }
    val start = LocalDate.parse(monthText)
    val peak = (days.values.maxOrNull() ?: 1).coerceAtLeast(1)
    val streaks = remember(days.keys, today) { computeStreaks(days.keys, today) }
    val brand = MaterialTheme.colorScheme.primary
    val canGoNext = start.plusMonths(1) <= today.withDayOfMonth(1)

    GlassCard(contentPadding = ShirohaSpacing.Lg) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "学习日历",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Surface(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable { monthText = start.minusMonths(1).toString() },
                shape = CircleShape,
                color = ShirohaColors.CardMuted
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.ChevronLeft, "上个月", Modifier.size(18.dp))
                }
            }
            Text(
                text = "${start.year}年${start.monthValue}月",
                modifier = Modifier.padding(horizontal = 10.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Surface(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canGoNext) { monthText = start.plusMonths(1).toString() },
                shape = CircleShape,
                color = ShirohaColors.CardMuted
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        "下个月",
                        Modifier.size(18.dp),
                        tint = if (canGoNext) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(ShirohaSpacing.Sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
        ) {
            StreakPill("累计活跃", "${streaks.activeDays} 天", highlight = false, modifier = Modifier.weight(1f))
            StreakPill(
                "连续至今",
                "${streaks.currentStreak} 天",
                highlight = streaks.currentStreak > 0,
                modifier = Modifier.weight(1f)
            )
            StreakPill("最长连续", "${streaks.longestStreak} 天", highlight = false, modifier = Modifier.weight(1f))
        }

        Spacer(Modifier.height(ShirohaSpacing.Md))

        Row(modifier = Modifier.fillMaxWidth()) {
            "一二三四五六日".forEach { label ->
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$label",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))

        val offset = start.dayOfWeek.value - 1
        val weeks = (start.lengthOfMonth() + offset + 6) / 7
        repeat(weeks) { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                repeat(7) { weekday ->
                    val day = start.plusDays((week * 7 + weekday - offset).toLong())
                    val inMonth = day.month == start.month
                    val count = days[day] ?: 0
                    val active = day.toString() == pickedDay
                    val isToday = day == today
                    val heatAlpha = if (count == 0) {
                        0f
                    } else {
                        val ratio = count.toFloat() / peak
                        when {
                            ratio >= 0.75f -> 0.58f
                            ratio >= 0.50f -> 0.40f
                            ratio >= 0.25f -> 0.26f
                            else -> 0.14f
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                when {
                                    !inMonth -> Color.Transparent
                                    active -> brand
                                    count > 0 -> brand.copy(alpha = heatAlpha)
                                    else -> Color.Transparent
                                }
                            )
                            .then(
                                if (inMonth && isToday && !active) {
                                    Modifier.border(1.5.dp, brand, RoundedCornerShape(9.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(enabled = inMonth && count > 0) { onPickDay(day.toString()) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (inMonth) {
                            Text(
                                text = day.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active || isToday || count > 0) FontWeight.SemiBold else FontWeight.Normal,
                                color = when {
                                    active -> ShirohaColors.TextOnBrand
                                    isToday -> brand
                                    count > 0 -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(ShirohaSpacing.Sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .border(1.5.dp, brand, RoundedCornerShape(3.dp))
            )
            Text(
                text = " 今日",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "少 ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            listOf(0.14f, 0.26f, 0.40f, 0.58f).forEach { alpha ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .size(11.dp)
                        .background(brand.copy(alpha = alpha), RoundedCornerShape(3.dp))
                )
            }
            Text(
                text = " 多",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StreakPill(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(ShirohaRadius.Sm),
        color = if (highlight) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardMuted,
        border = BorderStroke(
            ShirohaDimens.Hairline,
            if (highlight) ShirohaColors.LineSelected.copy(alpha = 0.5f) else ShirohaColors.LineSoft
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (highlight) accent else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AnalyticsSessionCard(
    session: StudySession,
    examEmphasis: Boolean,
    onClick: () -> Unit
) {
    val record = session.record
    val isExam = record.isExamRecord
    val accuracy = session.answers.accuracy()
    val scoreRate = session.scoreRate
    val mainRate = scoreRate ?: accuracy
    val stripColor = if (mainRate != null) analyticsAccuracyColor(mainRate) else MaterialTheme.colorScheme.primary
    val answeredCount = session.answers.count { it.answered }
    val wrongCount = session.answers.count { it.graded && !it.result.correct }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ShirohaRadius.Lg))
            .clickable(onClick = onClick),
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
                    .height(if (examEmphasis && scoreRate != null) 54.dp else 40.dp)
                    .background(stripColor, CircleShape)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!examEmphasis) {
                        AnalyticsBadge(
                            text = if (isExam) "考试" else "练习",
                            color = if (isExam) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = record.title.ifBlank { record.bankName },
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!session.whole) {
                        AnalyticsBadge(text = "部分", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (record.autoSubmitted) {
                        AnalyticsBadge(text = "自动交卷", color = ShirohaColors.StateWarning)
                    }
                }
                Text(
                    text = buildString {
                        append(formatSessionTime(record.timestamp))
                        append(" · ")
                        append(formatAnalyticsDuration(session.duration))
                        append(" · 作答 $answeredCount 题")
                        if (examEmphasis && wrongCount > 0) append(" · 错 $wrongCount 题")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (examEmphasis && scoreRate != null) {
                    LinearProgressIndicator(
                        progress = { (scoreRate / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = stripColor,
                        trackColor = stripColor.copy(alpha = 0.14f)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = when {
                        scoreRate != null -> if (examEmphasis) formatAnalyticsPercent(scoreRate) else "得分 ${formatAnalyticsPercent(scoreRate)}"
                        accuracy != null -> if (examEmphasis) formatAnalyticsPercent(accuracy) else "正确 ${formatAnalyticsPercent(accuracy)}"
                        else -> "—"
                    },
                    style = if (examEmphasis) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = stripColor
                )
                if (examEmphasis && record.earnedScore != null && record.totalScore != null) {
                    Text(
                        text = "${formatScoreNumber(record.earnedScore)}/${formatScoreNumber(record.totalScore)} 分",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            )
        }
    }
}
