package com.yiqiu.shirohaquiz.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.state.Attempt
import com.yiqiu.shirohaquiz.state.PracticeQuestionSource
import com.yiqiu.shirohaquiz.state.QuizRepository as Quiz
import com.yiqiu.shirohaquiz.state.StudyKey
import com.yiqiu.shirohaquiz.state.accuracy
import com.yiqiu.shirohaquiz.state.computeRepeatAnswerSummary
import com.yiqiu.shirohaquiz.state.formatAnalyticsPercent
import com.yiqiu.shirohaquiz.state.repeatResults
import com.yiqiu.shirohaquiz.ui.components.AnalyticsActiveFilterChip
import com.yiqiu.shirohaquiz.ui.components.AnalyticsBadge
import com.yiqiu.shirohaquiz.ui.components.AnalyticsEmptyStateCard
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricGrid
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricItem
import com.yiqiu.shirohaquiz.ui.components.AnalyticsSegmentedBar
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.analyticsAccuracyColor
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing

private val weaknessPatternLabels = listOf("高频错题", "连续答错", "错后仍错", "收藏错题", "全部题目")
private val weaknessStateLabels = listOf("普通已练", "已掌握", "待复习", "薄弱", "未做")

@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.weaknessAnalysisSection(
    answers: List<Attempt>,
    sources: Map<StudyKey, PracticeQuestionSource>,
    groups: List<Set<StudyKey>>,
    group: Int,
    onSelectGroup: (Int) -> Unit,
    segment: String,
    onSelectSegment: (String) -> Unit,
    weak: Int,
    onSelectWeak: (Int) -> Unit,
    category: Int,
    onSelectCategory: (Int) -> Unit,
    checked: List<StudyKey>,
    onToggleCheck: (StudyKey, Boolean) -> Unit,
    onSelectTop: (List<StudyKey>) -> Unit,
    onClearChecked: () -> Unit,
    practiceBusy: Boolean,
    onTrain: (List<StudyKey>, String) -> Unit,
    onOpenProfile: (StudyKey) -> Unit,
    onOpenWeaknessDiagnosis: (() -> Unit)? = null
) {
    val attempts = answers.groupBy { it.key }
    val misses = answers.filter { it.graded && !it.result.correct }
    val repeats = answers.repeatResults()
    val repeatSummary = computeRepeatAnswerSummary(answers)
    val bankById = Quiz.banks.associateBy { it.id }

    fun sectionNameOf(k: StudyKey): String {
        val bank = bankById[k.first]
        val q = sources[k]?.question ?: attempts[k]?.firstOrNull()?.result?.question
        val name = bank?.name ?: attempts[k]?.firstOrNull()?.bankName.orEmpty()
        return when (group) {
            1 -> "$name · " + (bank?.chapters?.find { it.id == q?.chapterId }?.title ?: "未分章节")
            2 -> q?.type?.let { typeLabelForRecord(it) }.orEmpty()
            else -> name
        }
    }

    // 1. 错后再答卡片
    item {
        GlassCard(contentPadding = ShirohaSpacing.Lg) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
            ) {
                Text(
                    text = "错后再答",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (onOpenWeaknessDiagnosis != null) {
                    val accent = MaterialTheme.colorScheme.primary
                    Surface(
                        modifier = Modifier
                            .clip(CircleShape)
                            .testTag("weakness_ai_diagnosis_btn")
                            .clickable(onClick = onOpenWeaknessDiagnosis),
                        shape = CircleShape,
                        color = ShirohaColors.BrandPrimarySoft,
                        border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSelected.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(14.dp), tint = accent)
                            Text(
                                text = "AI 深度诊断 ›",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = accent
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(ShirohaSpacing.Md))
            val wrongRateColor = when {
                repeatSummary.repeatWrongRate == null -> MaterialTheme.colorScheme.onSurfaceVariant
                repeatSummary.repeatWrongRate > 30.0 -> ShirohaColors.StateDanger
                repeatSummary.repeatWrongRate > 15.0 -> ShirohaColors.StateWarning
                else -> ShirohaColors.StateSuccess
            }
            AnalyticsMetricGrid(
                items = listOf(
                    AnalyticsMetricItem(
                        "错题数",
                        "${repeatSummary.distinctWrongCount} 题",
                        if (repeatSummary.distinctWrongCount > 0) ShirohaColors.StateDanger else MaterialTheme.colorScheme.onSurface
                    ),
                    AnalyticsMetricItem(
                        "再答正确率",
                        formatAnalyticsPercent(repeatSummary.repeatCorrectRate),
                        analyticsAccuracyColor(repeatSummary.repeatCorrectRate)
                    ),
                    AnalyticsMetricItem(
                        "重复错误率",
                        formatAnalyticsPercent(repeatSummary.repeatWrongRate),
                        wrongRateColor
                    )
                ),
                columns = 3
            )
            if (repeatSummary.repeatCount > 0) {
                Spacer(Modifier.height(ShirohaSpacing.Md))
                val total = repeatSummary.repeatCount.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(ShirohaColors.CardMuted)
                    ) {
                        if (repeatSummary.repeatCorrectCount > 0) {
                            Box(
                                Modifier
                                    .weight(repeatSummary.repeatCorrectCount.toFloat() / total)
                                    .height(10.dp)
                                    .background(ShirohaColors.StateSuccess)
                            )
                        }
                        if (repeatSummary.repeatWrongCount > 0) {
                            Box(
                                Modifier
                                    .weight(repeatSummary.repeatWrongCount.toFloat() / total)
                                    .height(10.dp)
                                    .background(ShirohaColors.StateDanger)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
                    ) {
                        RepeatLegendDot("再答对 ${repeatSummary.repeatCorrectCount} 次", ShirohaColors.StateSuccess)
                        RepeatLegendDot("再答仍错 ${repeatSummary.repeatWrongCount} 次", ShirohaColors.StateDanger)
                    }
                }
            }
            Spacer(Modifier.height(ShirohaSpacing.Sm))
            Text(
                text = "统计所选时期内答错后下一次已判分的作答，共 ${repeatSummary.repeatCount} 次。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // 2. 表现对比卡片（带进度条与折叠）
    val parts = answers.groupBy { sectionNameOf(it.key) }
        .entries
        .sortedBy { it.value.accuracy() ?: 101.0 }
        .map { (name, hits) ->
            ComparisonRowData(
                name = name,
                attemptCount = hits.size,
                wrongCount = hits.count { it.graded && !it.result.correct },
                accuracy = hits.accuracy()
            )
        }
    item {
        PerformanceComparisonCard(
            group = group,
            onSelectGroup = onSelectGroup,
            rows = parts,
            selectedSegment = segment,
            onToggleSegment = { name -> onSelectSegment(if (segment == name) "" else name) }
        )
    }

    // 3. 题目明细筛选头（互斥二级切换）
    val wrongCounts = misses.groupingBy { it.key }.eachCount()
    val stars = Quiz.favoriteQuestions.map { it.bankId to it.question.id }.toSet()
    val baseKeys = if (category >= 0) {
        groups[category]
    } else {
        when (weak) {
            1 -> attempts.filterValues { hits -> hits.filter { it.graded }.take(2).count { !it.result.correct } == 2 }.keys
            2 -> repeats.filter { !it.result.correct }.map { it.key }.toSet()
            3 -> stars.intersect(wrongCounts.keys)
            4 -> sources.keys
            else -> wrongCounts.keys
        }
    }
    val candidates = baseKeys
        .filter { segment.isEmpty() || sectionNameOf(it) == segment }
        .sortedByDescending { wrongCounts[it] ?: 0 }

    item {
        WeaknessDetailFilterHeader(
            count = candidates.size,
            segment = segment,
            onClearSegment = { onSelectSegment("") },
            weak = weak,
            onSelectWeak = onSelectWeak,
            category = category,
            onSelectCategory = onSelectCategory
        )
    }

    if (candidates.isEmpty()) {
        item {
            AnalyticsEmptyStateCard(
                icon = Icons.Rounded.TrackChanges,
                title = "当前条件下没有匹配的题目",
                message = "试试切换错因规律、掌握状态或清除聚焦范围。",
                actionLabel = if (segment.isNotEmpty()) "清除聚焦范围" else null,
                onAction = if (segment.isNotEmpty()) { { onSelectSegment("") } } else null
            )
        }
        return
    }

    // 4. 升级吸顶专项练习栏
    stickyHeader {
        val accent = MaterialTheme.colorScheme.primary
        val selectableTop = candidates.filter { it in sources }.take(20)
        val targetKeys = checked.ifEmpty { candidates.take(20) }
        val targetAvailable = targetKeys.distinct().count { it in sources }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            shape = RoundedCornerShape(ShirohaRadius.Md),
            color = ShirohaColors.CardSoft,
            border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft),
            shadowElevation = if (ShirohaColors.isDarkMode) 0.dp else 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (checked.isNotEmpty()) "已选 ${checked.size} 题" else "匹配 ${candidates.size} 题",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (checked.isNotEmpty()) {
                    TextButton(onClick = onClearChecked) { Text("清空") }
                } else if (selectableTop.isNotEmpty()) {
                    TextButton(onClick = { onSelectTop(selectableTop) }) {
                        Text(if (selectableTop.size >= 20) "选前20" else "全选")
                    }
                }
                Spacer(Modifier.weight(1f))
                if (targetAvailable > 0 || practiceBusy) {
                    val label = when {
                        practiceBusy -> "继续未结束的练习"
                        checked.isNotEmpty() -> "练习所选 · $targetAvailable 题"
                        else -> "专项练习 · $targetAvailable 题"
                    }
                    Surface(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onTrain(targetKeys, if (checked.isEmpty()) "专项练习" else "练习所选") },
                        shape = CircleShape,
                        color = accent
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(16.dp), tint = ShirohaColors.TextOnBrand)
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ShirohaColors.TextOnBrand
                            )
                        }
                    }
                }
            }
        }
    }

    // 5. 题目明细列表
    items(candidates, key = { k -> "weak_${k.first}_${k.second}" }) { key ->
        val hits = attempts[key].orEmpty()
        val acc = hits.accuracy()
        val accColor = analyticsAccuracyColor(acc)
        val wrongCount = wrongCounts[key] ?: 0

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ShirohaRadius.Lg))
                .clickable { onOpenProfile(key) },
            shape = RoundedCornerShape(ShirohaRadius.Lg),
            color = ShirohaColors.CardSoft,
            border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (key in sources) {
                    Checkbox(
                        checked = key in checked,
                        onCheckedChange = { onToggleCheck(key, it) },
                        modifier = Modifier.size(32.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = sources[key]?.question?.question
                            ?: hits.firstOrNull()?.result?.question?.question.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            val bankName = sources[key]?.bankName ?: hits.firstOrNull()?.bankName.orEmpty()
                            if (bankName.isNotBlank()) append("$bankName · ")
                            append("作答 ${hits.size} 次")
                            if (wrongCount > 0) append(" · 错 $wrongCount 次")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = when {
                            acc != null -> formatAnalyticsPercent(acc)
                            hits.isEmpty() -> "未练"
                            else -> "—"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accColor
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
}

private data class ComparisonRowData(
    val name: String,
    val attemptCount: Int,
    val wrongCount: Int,
    val accuracy: Double?
)

@Composable
private fun RepeatLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PerformanceComparisonCard(
    group: Int,
    onSelectGroup: (Int) -> Unit,
    rows: List<ComparisonRowData>,
    selectedSegment: String,
    onToggleSegment: (String) -> Unit
) {
    var expanded by rememberSaveable(group) { mutableStateOf(false) }
    val visibleRows = if (expanded || rows.size <= 5) rows else rows.take(5)
    val accent = MaterialTheme.colorScheme.primary

    GlassCard(contentPadding = ShirohaSpacing.Lg) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Md)
        ) {
            Text(
                text = "表现对比",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            AnalyticsSegmentedBar(
                labels = listOf("题库", "章节", "题型"),
                selectedIndex = group,
                onSelect = onSelectGroup,
                modifier = Modifier.weight(1f),
                testTagPrefix = "weakness_compare_group"
            )
        }
        Spacer(Modifier.height(ShirohaSpacing.Md))

        if (rows.isEmpty()) {
            Text(
                text = "当前时间范围内暂无对比记录",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleRows.forEach { row ->
                    val selected = selectedSegment == row.name
                    val color = analyticsAccuracyColor(row.accuracy)
                    val ratio = ((row.accuracy ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ShirohaRadius.Sm))
                            .clickable { onToggleSegment(row.name) },
                        shape = RoundedCornerShape(ShirohaRadius.Sm),
                        color = if (selected) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardMuted,
                        border = BorderStroke(
                            ShirohaDimens.Hairline,
                            if (selected) ShirohaColors.LineSelected else ShirohaColors.LineSoft
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "已聚焦",
                                        modifier = Modifier.size(16.dp),
                                        tint = accent
                                    )
                                }
                                Text(
                                    text = row.name,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatAnalyticsPercent(row.accuracy),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = color
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }
                            Text(
                                text = "作答 ${row.attemptCount} 次 · 错 ${row.wrongCount} 次",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = color,
                                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                            )
                        }
                    }
                }
            }
            if (rows.size > 5) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .clickable { expanded = !expanded }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (expanded) "收起列表" else "展开全部 ${rows.size} 项",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = accent
                    )
                }
            }
        }
    }
}

@Composable
private fun WeaknessDetailFilterHeader(
    count: Int,
    segment: String,
    onClearSegment: () -> Unit,
    weak: Int,
    onSelectWeak: (Int) -> Unit,
    category: Int,
    onSelectCategory: (Int) -> Unit
) {
    val byStateMode = category >= 0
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
                text = "题目明细",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            AnalyticsBadge(text = "$count 题", color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.weight(1f))
            if (segment.isNotEmpty()) {
                AnalyticsActiveFilterChip(label = "已聚焦：$segment", onClear = onClearSegment)
            }
        }

        AnalyticsSegmentedBar(
            labels = listOf("按错因规律", "按掌握状态"),
            selectedIndex = if (byStateMode) 1 else 0,
            onSelect = { mode ->
                if (mode == 0) {
                    onSelectCategory(-1)
                } else if (category < 0) {
                    onSelectCategory(3) // 默认落在“薄弱”
                }
            },
            testTagPrefix = "weakness_mode_tab"
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
        ) {
            if (!byStateMode) {
                weaknessPatternLabels.forEachIndexed { idx, label ->
                    StudyChoice(weak == idx, { onSelectWeak(idx) }) { Text(label) }
                }
            } else {
                weaknessStateLabels.forEachIndexed { idx, label ->
                    StudyChoice(category == idx, { onSelectCategory(idx) }) { Text(label) }
                }
            }
        }

        if (byStateMode) {
            Text(
                text = "按当前题目状态列出，作答数据依照上方筛选。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
