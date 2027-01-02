package com.yiqiu.shirohaquiz.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.R
import com.yiqiu.shirohaquiz.state.AnalyticsDistribution
import com.yiqiu.shirohaquiz.state.PracticeQuestionSource
import com.yiqiu.shirohaquiz.state.QuizRepository as Quiz
import com.yiqiu.shirohaquiz.state.StudyKey
import com.yiqiu.shirohaquiz.state.WrongStatus
import com.yiqiu.shirohaquiz.state.accuracy
import com.yiqiu.shirohaquiz.state.buildAnalyticsHubSummaries
import com.yiqiu.shirohaquiz.state.formatAnalyticsDurationCompact
import com.yiqiu.shirohaquiz.state.formatAnalyticsPercent
import com.yiqiu.shirohaquiz.state.formatAnalyticsSeconds
import com.yiqiu.shirohaquiz.state.studyMetrics
import com.yiqiu.shirohaquiz.state.studySessions
import com.yiqiu.shirohaquiz.ui.components.AnalyticsHubCard
import com.yiqiu.shirohaquiz.ui.components.AnalyticsKpiTile
import com.yiqiu.shirohaquiz.ui.components.AnalyticsScopeSheet
import com.yiqiu.shirohaquiz.ui.components.AnalyticsSegmentedBar
import com.yiqiu.shirohaquiz.ui.components.AnalyticsTwoPane
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.ShirohaHeader
import com.yiqiu.shirohaquiz.ui.components.analyticsAccuracyColor
import com.yiqiu.shirohaquiz.ui.components.analyticsSoftTint
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing

private val PracticeQuestionSource.identity get() = bankId to question.id

@Composable
internal fun InsightsScreen(
    initial: List<PracticeQuestionSource>?,
    practice: () -> Unit,
    settings: () -> Unit,
    exam: () -> Unit,
    onOpenWeaknessDiagnosis: () -> Unit = {},
    onOpenWeaknessDiagnosisWithScope: ((Int, String?) -> Unit)? = null
) {
    var range by rememberSaveable(initial) { mutableStateOf(1) } // 0=指定题库, 1=练习范围, 2=全部题库
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var useConditions by rememberSaveable(initial) { mutableStateOf(initial != null) }

    val wrongCountByBank = remember(Quiz.wrongBook.size) {
        Quiz.wrongBook.groupingBy { it.bankId }.eachCount()
    }
    if (choosing) {
        AnalyticsScopeSheet(
            banks = Quiz.banks.toList(),
            practiceScopeBanks = Quiz.currentPracticeScopeBanks(),
            wrongCountByBank = wrongCountByBank,
            selectedRange = range,
            selectedBankId = selectedId,
            onSelectPracticeScope = { range = 1 },
            onSelectAllBanks = { range = 2 },
            onSelectBank = { id ->
                selectedId = id
                range = 0
            },
            onDismiss = { choosing = false }
        )
    }

    val banks = when (range) {
        0 -> Quiz.banks.filter { it.id == selectedId }
        1 -> Quiz.currentPracticeScopeBanks()
        else -> Quiz.banks.toList()
    }
    val bankIds = remember(banks) { banks.map { it.id }.toSet() }
    val conditional = range == 1 && useConditions && initial != null
    val pool = remember(banks, conditional, initial, Quiz.slashedQuestions.toList()) {
        val subset = initial?.map { it.identity }?.toSet().orEmpty()
        banks.flatMap { Quiz.activePracticePoolSources(it) }.filter { !conditional || it.identity in subset }
    }
    val keys = remember(pool) { pool.map { it.identity }.toSet() }
    val untried = remember(pool, Quiz.studyRecords.size, Quiz.wrongBook.size) { Quiz.filterProgress(pool, 1) }
    val newKeys = remember(untried) { untried.map { it.identity }.toSet() }
    val mistakes = Quiz.wrongBook.filter { (it.bankId to it.question.id) in keys }
    val status = mistakes.associate { (it.bankId to it.question.id) to it.status }
    val favorites = Quiz.favoriteQuestions.filter { (it.bankId to it.question.id) in keys }
    val stars = favorites.map { it.bankId to it.question.id }.toSet()
    val freshStars = favorites.filter { (it.bankId to it.question.id) in newKeys }
    val priority = mistakes.filter { (it.bankId to it.question.id) in stars }
    val firstReview = mistakes.filter { it.reviewed == false }
    val due = Quiz.todayWrongBookSmartReviewEntries().filter { (it.bankId to it.question.id) in keys }

    val groups = remember(keys, newKeys, status) {
        val list = List(5) { mutableSetOf<StudyKey>() }
        keys.forEach { key ->
            val category = when {
                key in newKeys -> 4
                status[key] == WrongStatus.MASTERED.label -> 1
                status[key] == WrongStatus.REVIEWING.label -> 2
                status[key] == WrongStatus.NOT_MASTERED.label -> 3
                else -> 0
            }
            list[category].add(key)
        }
        list
    }
    val distribution = remember(groups) {
        AnalyticsDistribution.fromCounts(IntArray(5) { groups[it].size })
    }

    val scopeLabel = when (range) {
        0 -> banks.firstOrNull()?.name ?: "指定题库"
        1 -> "当前练习范围"
        else -> "全部题库"
    }
    val scopeShortChip = when (range) {
        0 -> banks.firstOrNull()?.name ?: "指定题库"
        else -> "指定题库"
    }

    val recordsSnapshot = Quiz.studyRecords.toList()
    val filterKeys = if (conditional) keys else null
    val scopeSessions = remember(recordsSnapshot, bankIds, filterKeys, range) {
        studySessions(recordsSnapshot, bankIds, filterKeys, range == 2)
    }
    val allSessionsCount = remember(recordsSnapshot) { recordsSnapshot.distinctBy { it.id }.size }
    val stats = remember(recordsSnapshot, bankIds, filterKeys, range) {
        studyMetrics(recordsSnapshot, bankIds, filterKeys, range == 2)
    }
    val scopeAccuracy = remember(scopeSessions) {
        scopeSessions.flatMap { it.answers }.filter { it.answered }.accuracy()
    }
    val hubSummaries = remember(scopeSessions, mistakes.size) {
        buildAnalyticsHubSummaries(scopeSessions, mistakes.size)
    }

    var report by rememberSaveable { mutableStateOf(-1) }
    val homeScroll = rememberScrollState()

    if (report >= 0) {
        StudyReport(
            entry = report,
            pool = pool,
            groups = groups,
            ids = bankIds,
            keys = filterKeys,
            all = range == 2,
            practice = practice,
            exam = exam,
            close = { report = -1 },
            scopeLabel = scopeLabel,
            onOpenScopePicker = { choosing = true },
            onOpenWeaknessDiagnosis = {
                if (onOpenWeaknessDiagnosisWithScope != null) {
                    onOpenWeaknessDiagnosisWithScope(range, selectedId)
                } else {
                    onOpenWeaknessDiagnosis()
                }
            }
        )
        return
    }

    val showEmptyScopeHint = range != 2 && scopeSessions.isEmpty() && allSessionsCount > 0
    val practicedCount = distribution.practicedCount
    val accent = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(homeScroll)
            .padding(
                start = ShirohaDimens.PageHorizontalPadding,
                end = ShirohaDimens.PageHorizontalPadding,
                top = ShirohaDimens.PageVerticalPadding,
                bottom = ShirohaDimens.PageBottomPadding
            ),
        verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
    ) {
        // 1. 页面头部
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShirohaHeader("Insights", "学习分析", "", Modifier.weight(1f))
            Surface(
                shape = CircleShape,
                color = ShirohaColors.BrandPrimarySoft,
                border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSelected.copy(alpha = 0.45f)),
                modifier = Modifier.clickable { choosing = true }
            ) {
                Text(
                    text = "${banks.size} 库 · ${keys.size} 题",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }
        }

        // 2. 分段式范围切换栏
        AnalyticsSegmentedBar(
            labels = listOf("练习范围", "全部题库", scopeShortChip),
            selectedIndex = when (range) {
                1 -> 0
                2 -> 1
                else -> 2
            },
            onSelect = { idx ->
                when (idx) {
                    0 -> range = 1
                    1 -> range = 2
                    2 -> choosing = true
                }
            },
            testTagPrefix = "insights_scope_tab"
        )

        if (conditional) {
            Surface(
                shape = RoundedCornerShape(ShirohaRadius.Md),
                color = ShirohaColors.CardMuted,
                border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft),
                modifier = Modifier.clickable { useConditions = false }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "已按当前练习参数筛选题目",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "清除条件 ×",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                }
            }
        }

        // 3. 空范围智能引导条
        if (showEmptyScopeHint) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ShirohaRadius.Md))
                    .testTag("insights_empty_scope_hint")
                    .clickable { range = 2 },
                shape = RoundedCornerShape(ShirohaRadius.Md),
                color = analyticsSoftTint(accent),
                border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSelected.copy(alpha = 0.65f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "当前范围暂无作答记录 · 全部题库已有 $allSessionsCount 场记录",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "查看全部 ›",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                }
            }
        }

        // 4. 精炼学习总览 Hero 卡
        GlassCard(contentPadding = ShirohaSpacing.Lg) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Md)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = scopeLabel,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (scopeAccuracy != null) {
                            val accColor = analyticsAccuracyColor(scopeAccuracy)
                            Surface(
                                shape = CircleShape,
                                color = analyticsSoftTint(accColor)
                            ) {
                                Text(
                                    text = "正确 ${formatAnalyticsPercent(scopeAccuracy)}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accColor
                                )
                            }
                        }
                    }
                    Text(
                        text = "已练 $practicedCount 题 · 未做 ${untried.size} 题",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { (distribution.coveragePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .weight(1f)
                                .height(7.dp)
                                .clip(CircleShape),
                            color = accent,
                            trackColor = accent.copy(alpha = 0.12f)
                        )
                        Text(
                            text = "覆盖率 ${formatAnalyticsPercent(distribution.coveragePercent)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (Quiz.shirohaModeEnabled) {
                    Image(
                        painter = painterResource(R.drawable.illus_thinking_state_webp),
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }

        // 5. 紧凑 4 格核心数据概览条
        GlassCard(contentPadding = 0.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ShirohaSpacing.Md, vertical = ShirohaSpacing.Sm)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ShirohaSpacing.Xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "核心概览",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { report = 0 }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "详情",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "查看学习统计",
                            modifier = Modifier.size(16.dp),
                            tint = accent
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    AnalyticsKpiTile(
                        label = "累计学习",
                        value = formatAnalyticsDurationCompact(stats.timeMs),
                        onClick = { report = 0 },
                        modifier = Modifier.weight(1.25f)
                    )
                    AnalyticsKpiTile(
                        label = "练习",
                        value = "${stats.practice} 次",
                        onClick = { report = 1 },
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsKpiTile(
                        label = "考试",
                        value = "${stats.exams} 次",
                        onClick = { report = 2 },
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsKpiTile(
                        label = "平均用时",
                        value = formatAnalyticsSeconds(stats.meanMs),
                        onClick = { report = 3 },
                        modifier = Modifier.weight(1.1f)
                    )
                }
            }
        }

        // 6. 今日待办 + 题目分布（宽屏并排 / 窄屏堆叠）
        AnalyticsTwoPane(
            first = {
                TodayTasksCard(
                    untried = untried,
                    freshStars = freshStars,
                    firstReview = firstReview,
                    priority = priority,
                    due = due,
                    hasUnknownReviewed = mistakes.any { it.reviewed == null },
                    practice = practice,
                    settings = settings
                )
            },
            second = {
                DistributionCard(distribution = distribution) { index -> report = 10 + index }
            }
        )

        // 7. 深度分析 2×2 专题入口
        Column(verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ShirohaSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "深度分析",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "点击进入专题",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cards = listOf(
                    HubEntry(Icons.Rounded.BarChart, "学习统计", hubSummaries.statsSubtitle, accent, 0),
                    HubEntry(Icons.Rounded.Speed, "答题效率", hubSummaries.efficiencySubtitle, Color(0xFF0EA5E9), 3),
                    HubEntry(Icons.AutoMirrored.Rounded.FactCheck, "考试分析", hubSummaries.examSubtitle, Color(0xFF10B981), 2),
                    HubEntry(Icons.Rounded.TrackChanges, "薄弱分析", hubSummaries.weaknessSubtitle, Color(0xFFF59E0B), 4)
                )
                if (maxWidth >= 820.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Md)
                    ) {
                        cards.forEach { entry ->
                            AnalyticsHubCard(
                                icon = entry.icon,
                                title = entry.title,
                                subtitle = entry.subtitle,
                                accent = entry.accent,
                                onClick = { report = entry.targetEntry },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("insights_hub_${entry.targetEntry}")
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Md)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Md)
                        ) {
                            cards.take(2).forEach { entry ->
                                AnalyticsHubCard(
                                    icon = entry.icon,
                                    title = entry.title,
                                    subtitle = entry.subtitle,
                                    accent = entry.accent,
                                    onClick = { report = entry.targetEntry },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("insights_hub_${entry.targetEntry}")
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Md)
                        ) {
                            cards.drop(2).forEach { entry ->
                                AnalyticsHubCard(
                                    icon = entry.icon,
                                    title = entry.title,
                                    subtitle = entry.subtitle,
                                    accent = entry.accent,
                                    onClick = { report = entry.targetEntry },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("insights_hub_${entry.targetEntry}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // 8. AI 薄弱点诊断专属横幅卡
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("study_metrics")
                .clip(RoundedCornerShape(ShirohaRadius.Lg))
                .clickable {
                    if (onOpenWeaknessDiagnosisWithScope != null) {
                        onOpenWeaknessDiagnosisWithScope(range, selectedId)
                    } else {
                        onOpenWeaknessDiagnosis()
                    }
                },
            shape = RoundedCornerShape(ShirohaRadius.Lg),
            color = Color.Transparent,
            border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSelected.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                ShirohaColors.BrandPrimarySoft,
                                ShirohaColors.CardSoft
                            )
                        )
                    )
                    .padding(horizontal = ShirohaSpacing.Lg, vertical = ShirohaSpacing.Lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Md)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(accent.copy(alpha = 0.16f), RoundedCornerShape(ShirohaRadius.Md)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = accent
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI 薄弱点诊断",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (mistakes.isNotEmpty()) {
                            "基于当前范围 ${mistakes.size} 道错题生成诊断与靶向练习"
                        } else {
                            "自动继承当前范围，分析薄弱知识点与复习计划"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = accent
                ) {
                    Text(
                        text = "去诊断 ›",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ShirohaColors.TextOnBrand
                    )
                }
            }
        }
    }
}

private data class HubEntry(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val accent: Color,
    val targetEntry: Int
)

@Composable
private fun TodayTasksCard(
    untried: List<PracticeQuestionSource>,
    freshStars: List<com.yiqiu.shirohaquiz.state.FavoriteQuestionEntry>,
    firstReview: List<com.yiqiu.shirohaquiz.state.WrongQuestionEntry>,
    priority: List<com.yiqiu.shirohaquiz.state.WrongQuestionEntry>,
    due: List<com.yiqiu.shirohaquiz.state.WrongQuestionEntry>,
    hasUnknownReviewed: Boolean,
    practice: () -> Unit,
    settings: () -> Unit
) {
    val ready = Quiz.practiceQuestions.isEmpty()
    val accent = MaterialTheme.colorScheme.primary
    GlassCard(contentPadding = ShirohaSpacing.Lg) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "今日待办",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (Quiz.wrongBookSmartReviewEnabled) {
                Surface(
                    shape = CircleShape,
                    color = if (due.isNotEmpty() && ready) accent else ShirohaColors.CardMuted,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = ready && due.isNotEmpty()) {
                            if (Quiz.startWrongBookPractice(due, true, "今日复习", randomize = Quiz.wrongBookShuffleEnabled)) {
                                practice()
                            }
                        }
                ) {
                    Text(
                        text = "今日复习 ${due.size} ›",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (due.isNotEmpty() && ready) ShirohaColors.TextOnBrand else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                TextButton(onClick = settings) {
                    Text("开启智能复习 ›", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (!ready) {
            Spacer(Modifier.height(ShirohaSpacing.Sm))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ShirohaRadius.Md))
                    .clickable(onClick = practice),
                shape = RoundedCornerShape(ShirohaRadius.Md),
                color = analyticsSoftTint(accent),
                border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSelected.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp), tint = accent)
                    Text(
                        text = "你有未结束的练习，点此继续",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = accent)
                }
            }
        }

        Spacer(Modifier.height(ShirohaSpacing.Md))

        Column(verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)) {
            TaskTilePair(
                first = {
                    TaskTile(Icons.Rounded.Layers, "未练新题", untried.size, accent, ready) {
                        if (Quiz.startPracticeSession(
                                minOf(20, untried.size),
                                untried.map { it.question.type }.toSet(),
                                sourceItems = untried,
                                sourceLabel = "未练新题"
                            )
                        ) practice()
                    }
                },
                second = {
                    TaskTile(Icons.Rounded.Bookmark, "收藏未练", freshStars.size, Color(0xFF8B5CF6), ready) {
                        if (Quiz.startFavoritePractice(freshStars)) practice()
                    }
                }
            )
            TaskTilePair(
                first = {
                    TaskTile(Icons.Rounded.School, "错后未复习", firstReview.size, ShirohaColors.StateWarning, ready) {
                        if (Quiz.startWrongBookPractice(firstReview, true, randomize = Quiz.wrongBookShuffleEnabled)) practice()
                    }
                },
                second = {
                    TaskTile(Icons.Rounded.Star, "重点错题", priority.size, ShirohaColors.StateDanger, ready) {
                        if (Quiz.startWrongBookPractice(priority, true, randomize = Quiz.wrongBookShuffleEnabled)) practice()
                    }
                }
            )
        }

        if (hasUnknownReviewed) {
            Spacer(Modifier.height(ShirohaSpacing.Sm))
            Text(
                text = "旧错题中复习情况不明的题目未计入「错后未复习」。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TaskTilePair(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth.value / androidx.compose.ui.platform.LocalDensity.current.fontScale < 280f) {
            Column(verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)) {
                first()
                second()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
            ) {
                Box(Modifier.weight(1f)) { first() }
                Box(Modifier.weight(1f)) { second() }
            }
        }
    }
}

@Composable
private fun TaskTile(
    icon: ImageVector,
    label: String,
    count: Int,
    accent: Color,
    ready: Boolean,
    onClick: () -> Unit
) {
    val active = ready && count > 0
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(ShirohaRadius.Md))
            .clickable(enabled = active, onClick = onClick),
        shape = RoundedCornerShape(ShirohaRadius.Md),
        color = if (active) analyticsSoftTint(accent) else ShirohaColors.CardMuted,
        border = BorderStroke(
            ShirohaDimens.Hairline,
            if (active) accent.copy(alpha = 0.25f) else ShirohaColors.LineSoft
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(
                        if (active) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                        RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$count 题",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
            if (active) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = accent
                )
            }
        }
    }
}

@Composable
private fun DistributionCard(
    distribution: AnalyticsDistribution,
    open: (Int) -> Unit
) {
    val total = distribution.total
    val counts = distribution.counts()
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        Color(0xFF43AE91),
        Color(0xFFE9A547),
        Color(0xFFE86E80),
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    )
    val labels = listOf("普通已练", "已掌握", "待复习", "薄弱", "未做")

    GlassCard(contentPadding = ShirohaSpacing.Lg) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "题目分布",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (total > 0) {
                Text(
                    text = "覆盖率 ${formatAnalyticsPercent(distribution.coveragePercent)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(ShirohaSpacing.Md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = 104.dp, max = 132.dp)
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                    var start = -90f
                    val stroke = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Butt)
                    if (total == 0) {
                        drawArc(colors.last(), 0f, 360f, false, style = stroke)
                    } else {
                        counts.forEachIndexed { i, n ->
                            val sweep = 360f * n / total
                            if (n > 0) drawArc(colors[i], start, sweep, false, style = stroke)
                            start += sweep
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$total",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "可练题目",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                labels.forEachIndexed { i, label ->
                    val ratio = distribution.ratioAt(i)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { open(i) }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(colors[i], CircleShape)
                            )
                            Text(
                                text = label,
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${counts[i]}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "${(ratio * 100f).toInt()}% ›",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = if (i == 4) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f) else colors[i],
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                        )
                    }
                }
            }
        }
    }
}
