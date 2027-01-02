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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.state.ANALYTICS_TIME_BUCKETS
import com.yiqiu.shirohaquiz.state.Attempt
import com.yiqiu.shirohaquiz.state.PracticeQuestionSource
import com.yiqiu.shirohaquiz.state.StudyKey
import com.yiqiu.shirohaquiz.state.classifyAttemptQuadrant
import com.yiqiu.shirohaquiz.state.computeTypeEfficiency
import com.yiqiu.shirohaquiz.state.formatAnalyticsSeconds
import com.yiqiu.shirohaquiz.state.formatWholePercent
import com.yiqiu.shirohaquiz.state.medianTime
import com.yiqiu.shirohaquiz.state.timeBucketIndex
import com.yiqiu.shirohaquiz.ui.components.AnalyticsActiveFilterChip
import com.yiqiu.shirohaquiz.ui.components.AnalyticsBadge
import com.yiqiu.shirohaquiz.ui.components.AnalyticsEmptyStateCard
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricGrid
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricItem
import com.yiqiu.shirohaquiz.ui.components.AnalyticsTwoPane
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.analyticsSoftTint
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val efficiencyTimestamp = DateTimeFormatter.ofPattern("MM/dd HH:mm")
private val efficiencyClassLabels = listOf(
    "全部", "答错", "答对", "慢且错", "慢且对", "快且错", "快且对", "反复耗时"
)
private val efficiencySortLabels = listOf(
    "单次最长", "平均最长", "累计最长", "错误最多", "最近作答"
)
private val efficiencyPrimaryFilters = listOf(0, 3, 1, 7)
private val efficiencyMoreFilters = listOf(2, 4, 5, 6)

private fun efficiencyDateLabel(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).format(efficiencyTimestamp)

private fun quadrantBadgeColor(label: String): Color = when (label) {
    "慢且错", "答错" -> ShirohaColors.StateDanger
    "慢且对", "快且错" -> ShirohaColors.StateWarning
    "快且对", "答对" -> ShirohaColors.StateSuccess
    else -> ShirohaColors.BrandPrimary
}

@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.answerEfficiencySection(
    answers: List<Attempt>,
    sources: Map<StudyKey, PracticeQuestionSource>,
    band: Int,
    onSelectBand: (Int) -> Unit,
    classification: Int,
    onSelectClassification: (Int) -> Unit,
    sorting: Int,
    onSelectSorting: (Int) -> Unit,
    checked: List<StudyKey>,
    onToggleCheck: (StudyKey, Boolean) -> Unit,
    onClearChecked: () -> Unit,
    practiceBusy: Boolean,
    onTrain: (List<StudyKey>, String) -> Unit,
    onOpenProfile: (StudyKey) -> Unit,
    onOpenOriginal: (String, Int) -> Unit
) {
    val timed = answers.filter { it.ms != null }
    if (timed.isEmpty()) {
        item {
            AnalyticsEmptyStateCard(
                icon = Icons.Rounded.Speed,
                title = "当前条件下暂无计时数据",
                message = "完成练习或考试时会自动记录单题耗时，稍后再来查看效率分析。"
            )
        }
        return
    }

    val bucketCounts = timed.groupingBy { timeBucketIndex(it.ms!!) }.eachCount()
    val meanMs = timed.mapNotNull { it.ms }.average()
    val medianMs = timed.medianTime()
    val maxMs = timed.maxOfOrNull { it.ms!! }
    val typeRows = computeTypeEfficiency(timed)
    val mediansByType = typeRows.associate { row ->
        row.type to if (row.qualifiesForSpeedSplit) row.medianMs else null
    }

    item {
        AnalyticsTwoPane(
            first = {
                GlassCard(contentPadding = ShirohaSpacing.Lg) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "单题作答用时",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        AnalyticsBadge(
                            text = "已计时 ${timed.size}/${answers.size}",
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(ShirohaSpacing.Md))
                    AnalyticsMetricGrid(
                        items = listOf(
                            AnalyticsMetricItem("平均", formatAnalyticsSeconds(meanMs)),
                            AnalyticsMetricItem("中位数", formatAnalyticsSeconds(medianMs), MaterialTheme.colorScheme.primary),
                            AnalyticsMetricItem("最长", formatAnalyticsSeconds(maxMs))
                        ),
                        columns = 3
                    )
                    Spacer(Modifier.height(ShirohaSpacing.Md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (band < 0) "点按下方区间可筛选耗时排行" else "已按用时区间筛选排行",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (band >= 0) {
                            AnalyticsActiveFilterChip(
                                label = "区间：${ANALYTICS_TIME_BUCKETS[band]}",
                                onClear = { onSelectBand(-1) }
                            )
                        }
                    }
                    Spacer(Modifier.height(ShirohaSpacing.Sm))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ANALYTICS_TIME_BUCKETS.forEachIndexed { i, label ->
                            val count = bucketCounts[i] ?: 0
                            val ratio = count.toFloat() / timed.size.coerceAtLeast(1)
                            val selected = band == i
                            val accent = MaterialTheme.colorScheme.primary
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ShirohaRadius.Sm))
                                    .testTag("efficiency_bucket_$i")
                                    .clickable { onSelectBand(if (selected) -1 else i) },
                                shape = RoundedCornerShape(ShirohaRadius.Sm),
                                color = if (selected) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardMuted,
                                border = BorderStroke(
                                    ShirohaDimens.Hairline,
                                    if (selected) ShirohaColors.LineSelected else ShirohaColors.LineSoft
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 42.dp)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = label,
                                        modifier = Modifier.width(82.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                                    )
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(7.dp)
                                            .clip(CircleShape),
                                        color = accent.copy(alpha = if (band < 0 || selected) 1f else 0.30f),
                                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                    )
                                    Text(
                                        text = "$count 次 · ${count.formatWholePercent(timed.size)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            second = {
                GlassCard(contentPadding = ShirohaSpacing.Lg) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "题型用时",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "满 5 次按中位判快慢",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(ShirohaSpacing.Md))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "题型",
                            modifier = Modifier.weight(1.45f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "平均",
                            modifier = Modifier.weight(0.95f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End
                        )
                        Text(
                            text = "中位",
                            modifier = Modifier.weight(0.95f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    val peakMean = (typeRows.maxOfOrNull { it.meanMs } ?: 1.0).coerceAtLeast(1.0)
                    val accent = MaterialTheme.colorScheme.primary
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        typeRows.forEach { row ->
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
                                            modifier = Modifier.weight(1.45f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = typeLabelForRecord(row.type),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            AnalyticsBadge(
                                                text = "${row.count} 次",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = formatAnalyticsSeconds(row.meanMs),
                                            modifier = Modifier.weight(0.95f),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.End,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = formatAnalyticsSeconds(row.medianMs),
                                            modifier = Modifier.weight(0.95f),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = accent,
                                            textAlign = TextAlign.End,
                                            maxLines = 1
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (row.meanMs / peakMean).toFloat().coerceIn(0.04f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(CircleShape),
                                        color = accent.copy(alpha = 0.75f),
                                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        )
    }

    val filtered = timed.filter { attempt ->
        val median = mediansByType[attempt.result.question.type]
        (band < 0 || timeBucketIndex(attempt.ms!!) == band) && when (classification) {
            0 -> true
            7 -> median != null && attempt.ms!! > median
            else -> attempt.graded && attempt.result.correct == (classification % 2 == 0) &&
                (classification <= 2 || (median != null && (attempt.ms!! > median) == (classification <= 4)))
        }
    }.groupBy { it.key }.filterValues { classification != 7 || it.size >= 2 }

    fun rankValue(hits: List<Attempt>): Long = when (sorting) {
        1 -> hits.mapNotNull { it.ms }.average().toLong()
        2 -> hits.sumOf { it.ms ?: 0L }
        3 -> hits.count { it.graded && !it.result.correct }.toLong()
        4 -> hits.maxOf { it.record.timestamp }
        else -> hits.maxOf { it.ms ?: 0L }
    }

    val candidates = filtered.keys.sortedByDescending { rankValue(filtered.getValue(it)) }

    item {
        EfficiencyRankingControls(
            count = candidates.size,
            band = band,
            onClearBand = { onSelectBand(-1) },
            classification = classification,
            onSelectClassification = onSelectClassification,
            sorting = sorting,
            onSelectSorting = onSelectSorting
        )
    }

    if (candidates.isEmpty()) {
        item {
            AnalyticsEmptyStateCard(
                icon = Icons.Rounded.Speed,
                title = "当前筛选下没有匹配题目",
                message = "试试切换分类筛选或清除用时区间限制。",
                actionLabel = if (band >= 0 || classification != 0) "清除筛选" else null,
                onAction = if (band >= 0 || classification != 0) {
                    {
                        onSelectBand(-1)
                        onSelectClassification(0)
                    }
                } else null
            )
        }
        return
    }

    stickyHeader {
        val accent = MaterialTheme.colorScheme.primary
        val targetKeys = checked.ifEmpty { candidates.take(5) }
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (checked.isNotEmpty()) "已选 ${checked.size} 题" else "共 ${candidates.size} 题",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (checked.isNotEmpty()) {
                    TextButton(onClick = onClearChecked) { Text("清空") }
                }
                Spacer(Modifier.weight(1f))
                if (targetAvailable > 0 || practiceBusy) {
                    val label = when {
                        practiceBusy -> "继续未结束的练习"
                        checked.isNotEmpty() -> "练习所选 · $targetAvailable 题"
                        candidates.size >= 5 -> "重练前 5 名"
                        else -> "重练耗时题 · $targetAvailable 题"
                    }
                    Surface(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                onTrain(
                                    targetKeys,
                                    if (checked.isNotEmpty()) "练习所选" else if (candidates.size >= 5) "重练前 5 名" else "重练耗时题"
                                )
                            },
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

    itemsIndexed(candidates, key = { _, k -> "eff_${k.first}_${k.second}" }) { index, key ->
        val hits = filtered.getValue(key)
        val hit = if (sorting == 4) hits.maxBy { it.record.timestamp } else hits.maxBy { it.ms ?: 0L }
        val median = mediansByType[hit.result.question.type]
        val quadrant = classifyAttemptQuadrant(hit, median)
        val outcomeTag = quadrant ?: when {
            !hit.graded -> "未判分"
            hit.result.correct -> "答对"
            else -> "答错"
        }
        val metricValue = when (sorting) {
            3 -> "${rankValue(hits)} 错"
            4 -> formatAnalyticsSeconds(hit.ms)
            else -> formatAnalyticsSeconds(rankValue(hits))
        }
        val rankColor = when (index) {
            0 -> ShirohaColors.StateDanger
            1 -> ShirohaColors.StateWarning
            2 -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ShirohaRadius.Lg))
                .clickable { onOpenProfile(key) },
            shape = RoundedCornerShape(ShirohaRadius.Lg),
            color = ShirohaColors.CardSoft,
            border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(analyticsSoftTint(rankColor), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = rankColor
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = hit.result.question.question,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AnalyticsBadge(text = outcomeTag, color = quadrantBadgeColor(outcomeTag))
                            Text(
                                text = "${hit.bankName} · ${hits.size} 次",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = metricValue,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (sorting == 3) ShirohaColors.StateDanger else MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "查看原题 · ${efficiencyDateLabel(hit.record.timestamp)} ›",
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onOpenOriginal(hit.record.id, hit.position) }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun EfficiencyRankingControls(
    count: Int,
    band: Int,
    onClearBand: () -> Unit,
    classification: Int,
    onSelectClassification: (Int) -> Unit,
    sorting: Int,
    onSelectSorting: (Int) -> Unit
) {
    var sortExpanded by remember { mutableStateOf(false) }
    var moreExpanded by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val inMore = classification in efficiencyMoreFilters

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
                text = "耗时排行",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            AnalyticsBadge(text = "$count 题", color = accent)
            Spacer(Modifier.weight(1f))
            Box {
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .testTag("efficiency_sort_dropdown")
                        .clickable { sortExpanded = true },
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
                            text = "排序：${efficiencySortLabels.getOrElse(sorting) { efficiencySortLabels.first() }}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(Icons.Rounded.ExpandMore, "切换排序", Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                    efficiencySortLabels.forEachIndexed { idx, label ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    fontWeight = if (idx == sorting) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (idx == sorting) accent else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                onSelectSorting(idx)
                                sortExpanded = false
                            }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            efficiencyPrimaryFilters.forEach { id ->
                StudyChoice(classification == id, { onSelectClassification(id) }) {
                    Text(efficiencyClassLabels[id])
                }
            }
            Box {
                Surface(
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .testTag("efficiency_more_filter")
                        .clickable { moreExpanded = true },
                    shape = RoundedCornerShape(8.dp),
                    color = if (inMore) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardSoft,
                    border = BorderStroke(
                        ShirohaDimens.Hairline,
                        if (inMore) ShirohaColors.LineSelected else ShirohaColors.LineSoft
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (inMore) efficiencyClassLabels[classification] else "更多",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (inMore) accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "更多分类筛选",
                            modifier = Modifier.size(16.dp),
                            tint = if (inMore) accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                DropdownMenu(expanded = moreExpanded, onDismissRequest = { moreExpanded = false }) {
                    efficiencyMoreFilters.forEach { id ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = efficiencyClassLabels[id],
                                    fontWeight = if (classification == id) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (classification == id) accent else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                onSelectClassification(id)
                                moreExpanded = false
                            }
                        )
                    }
                }
            }
        }

        if (band >= 0) {
            AnalyticsActiveFilterChip(
                label = "区间：${ANALYTICS_TIME_BUCKETS[band]}",
                onClear = onClearBand
            )
        }
    }
}
