package com.yiqiu.shirohaquiz.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.state.*
import com.yiqiu.shirohaquiz.state.QuizRepository as Quiz
import com.yiqiu.shirohaquiz.ui.components.AnalyticsBadge
import com.yiqiu.shirohaquiz.ui.components.AnalyticsCompactFilterRow
import com.yiqiu.shirohaquiz.ui.components.AnalyticsEmptyStateCard
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricGrid
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricItem
import com.yiqiu.shirohaquiz.ui.components.AnalyticsSegmentedBar
import com.yiqiu.shirohaquiz.ui.components.AnalyticsTopBar
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.analyticsAccuracyColor
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import java.time.*
import java.time.format.DateTimeFormatter

private fun Double?.percent() = this?.let { "%.1f%%".format(it) } ?: "—"
private fun Number?.sec() = this?.let { "%.1f 秒".format(it.toDouble()/1000) } ?: "—"
private fun Long.span(): String = when {
    this >= 3600000 -> "${this/3600000} 时 ${this/60000%60} 分"
    this >= 60000 -> "${this/60000} 分 ${this/1000%60} 秒"
    this > 0 -> sec()
    else -> "—"
}
private val timeStamp = DateTimeFormatter.ofPattern("MM/dd HH:mm")
private fun StudyRecord.dateLabel() = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).format(timeStamp)
private fun List<Attempt>.mean() = mapNotNull { it.ms }.takeIf { it.isNotEmpty() }?.average()
private fun Attempt.outcome() = when {
    !answered -> "未答"
    !graded -> "未判分"
    result.correct -> "答对"
    else -> "答错"
}

@Composable
private fun ReportLine(title: String, sub: String, value: String, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = action).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("$value  ›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Values(vararg pairs: Pair<String,String>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pairs.forEach { (label, value) ->
            Column(Modifier.weight(1f)) {
                Text(value,style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(label,style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun StudyReport(entry: Int, pool: List<PracticeQuestionSource>, groups: List<Set<StudyKey>>,
    ids: Set<String>, keys: Set<StudyKey>?, all: Boolean, practice: () -> Unit, exam: () -> Unit, close: () -> Unit,
    scopeLabel: String = if (all) "全部题库" else "${ids.size} 个题库",
    onOpenScopePicker: (() -> Unit)? = null,
    onOpenWeaknessDiagnosis: (() -> Unit)? = null) {
    val records = Quiz.studyRecords.toList()
    val sessions = remember(records,ids,keys,all) { studySessions(records,ids,keys,all) }
    val sources = remember(pool) { pool.associateBy { it.bankId to it.question.id } }
    var tab by rememberSaveable { mutableStateOf(when(entry){2 -> 2; 3 -> 1; 4, in 10..14 -> 3; else -> 0}) }
    var mode by rememberSaveable { mutableStateOf(if(entry == 1) 1 else 0) }
    var category by rememberSaveable { mutableStateOf(if (entry in 10..14) entry - 10 else -1) }
    var days by rememberSaveable { mutableStateOf(3) }
    var first by rememberSaveable { mutableStateOf("") }
    var last by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf("") }
    var focusId by rememberSaveable { mutableStateOf("") }
    var position by rememberSaveable { mutableStateOf(0) }
    var profile by remember { mutableStateOf<StudyKey?>(null) }
    var sessionId by rememberSaveable { mutableStateOf("") }
    var reviewOnlyWrong by rememberSaveable(sessionId) { mutableStateOf(false) }
    var reviewSortByTime by rememberSaveable(sessionId) { mutableStateOf(true) }
    var band by rememberSaveable { mutableStateOf(-1) }
    var classification by rememberSaveable { mutableStateOf(0) }
    var sorting by rememberSaveable { mutableStateOf(0) }
    var segment by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf(0) }
    var weak by rememberSaveable { mutableStateOf(0) }
    val checked = remember { mutableStateListOf<StudyKey>() }
    fun reset() {
        picked = ""; category = -1; band = -1; segment = ""; classification = 0; weak = 0; checked.clear()
    }
    val today = LocalDate.now()
    val from = when(days) { 0 -> today; 1 -> today.minusDays(6); 2 -> today.minusDays(29); 4 -> LocalDate.parse(first); else -> LocalDate.MIN }
    val to = if (days == 4) LocalDate.parse(last) else today
    val rows = remember(sessions,from,to,mode,tab) {
        sessions.filter { it.day in from..to && when { tab == 2 -> it.record.isExamRecord
            mode == 0 -> true; else -> it.record.isExamRecord == (mode == 2) } }
    }
    val answers = remember(rows) { rows.flatMap { it.answers }.filter { it.answered } }
    val full = remember(sessions) { sessions.flatMap { it.answers }.filter { it.answered }.groupBy { it.key } }
    val session = rows.firstOrNull { it.record.id == sessionId }
    val list = rememberLazyListState()
    val nested = rememberLazyListState()
    val profileList = rememberLazyListState()
    val key = profile
    fun original(id: String, pos: Int = 0) { focusId = id; position = pos }
    fun back() {
        when {
            focusId.isNotEmpty() -> focusId = ""
            profile != null -> profile = null
            session != null -> sessionId = ""
            else -> close()
        }
    }
    BackHandler { back() }
    if (focusId.isNotEmpty()) {
        RecordDetailScreen(position,focusId) { back() }
        return
    }
    var ask by remember { mutableStateOf(false) }
    if (ask && key != null) sources[key]?.let { AskDialog(it.question, false, it.bankId) { ask = false } }
    var retry by remember { mutableStateOf(false) }
    if (retry && session != null) {
        val items = session.answers.mapNotNull { sources[it.key] }
        var minutes by remember { mutableStateOf("60") }
        AlertDialog(onDismissRequest = { retry = false },title = { Text("再次考试") },
            text = { Column {
                Text("按当前范围的 ${items.size} 道题重新组卷，采用当前题库版本和默认分值。")
                OutlinedTextField(minutes,{ minutes = it.filter(Char::isDigit).take(3) },label = { Text("考试时长（分钟）") },singleLine = true)
            } },
            confirmButton = { TextButton({
                if (Quiz.repeatExam(items,minutes.toInt())) { retry = false; exam() }
            },enabled = (minutes.toIntOrNull() ?: 0) > 0) { Text("开始考试") } },
            dismissButton = { TextButton({ retry = false }) { Text("取消") } })
    }
    val title = when { key != null -> "单题学习档案"; session != null -> if (session.record.isExamRecord) "考试复盘" else "练习复盘"; else -> "学习详情" }
    val context = androidx.compose.ui.platform.LocalContext.current
    fun custom() {
        fun date(start: LocalDate, done: (LocalDate)->Unit) {
            android.app.DatePickerDialog(context,{ _,y,m,d -> done(LocalDate.of(y,m+1,d)) },
                start.year,start.monthValue-1,start.dayOfMonth).also { it.datePicker.maxDate = System.currentTimeMillis() }.show()
        }
        date(if (from == LocalDate.MIN) today.minusDays(29) else from) { a ->
            date(today) { b -> first = minOf(a,b).toString(); last = maxOf(a,b).toString(); days = 4; reset() }
        }
    }
    @Composable fun train(items: List<StudyKey>, name: String) {
        val available = items.distinct().mapNotNull { sources[it] }
        if (available.isNotEmpty()) {
            val busy = Quiz.practiceQuestions.isNotEmpty()
            Button(onClick = {
                if (busy || Quiz.startPracticeSession(available.size,available.map { it.question.type }.toSet(),
                        sourceItems = available,sourceLabel = name,randomize = false)) practice()
            }) { Text(if (busy) "继续未结束的练习" else "$name · ${available.size} 题") }
        }
    }
    LaunchedEffect(tab,mode,days,first,last) { list.scrollToItem(0) }
    LaunchedEffect(sessionId) { nested.scrollToItem(0) }
    LaunchedEffect(key) { profileList.scrollToItem(0) }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        AnalyticsTopBar(
            title = title,
            scopeLabel = scopeLabel,
            onBack = ::back,
            onScopeClick = onOpenScopePicker
        )
        if (key == null && session == null) {
            AnalyticsSegmentedBar(
                labels = listOf("学习统计", "答题效率", "考试分析", "薄弱分析"),
                selectedIndex = tab,
                onSelect = { tab = it; reset() },
                modifier = Modifier.padding(bottom = 4.dp),
                testTagPrefix = "study_report_tab"
            )
        }
        if (key != null) {
            LazyColumn(
                state = profileList,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                val history = full[key].orEmpty()
                val item = sources[key]
                questionProfileSection(
                    key = key,
                    history = history,
                    source = item,
                    practiceBusy = Quiz.practiceQuestions.isNotEmpty(),
                    onTrainSingle = {
                        if (item != null) {
                            val busy = Quiz.practiceQuestions.isNotEmpty()
                            if (busy || Quiz.startPracticeSession(
                                    1,
                                    setOf(item.question.type),
                                    sourceItems = listOf(item),
                                    sourceLabel = "单题练习",
                                    randomize = false
                                )
                            ) practice()
                        }
                    },
                    onAskAi = { ask = true },
                    onOpenOriginal = { id, pos -> original(id, pos) }
                )
            }
        } else if (session != null) {
            LazyColumn(
                state = nested,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                sessionReviewSection(
                    session = session,
                    sources = sources,
                    onlyWrong = reviewOnlyWrong,
                    onToggleOnlyWrong = { reviewOnlyWrong = it },
                    sortByTime = reviewSortByTime,
                    onToggleSortByTime = { reviewSortByTime = it },
                    practiceBusy = Quiz.practiceQuestions.isNotEmpty(),
                    examBusy = Quiz.examQuestions.isNotEmpty() && !Quiz.examFinished,
                    onTrain = { items, name ->
                        val available = items.distinct().mapNotNull { sources[it] }
                        if (available.isNotEmpty()) {
                            val busy = Quiz.practiceQuestions.isNotEmpty()
                            if (busy || Quiz.startPracticeSession(
                                    available.size,
                                    available.map { it.question.type }.toSet(),
                                    sourceItems = available,
                                    sourceLabel = name,
                                    randomize = false
                                )
                            ) practice()
                        }
                    },
                    onRepeatExam = { retry = true },
                    onOpenExam = exam,
                    onOpenOriginal = { id, pos -> original(id, pos) },
                    onOpenProfile = { profile = it }
                )
            }
        } else {
            LazyColumn(
                state = list,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
            item {
                val timeRange = AnalyticsTimeRange.entries.getOrElse(days) { AnalyticsTimeRange.ALL }
                val recordFilter = AnalyticsRecordFilter.entries.getOrElse(mode) { AnalyticsRecordFilter.ALL }
                val customStart = first.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val customEnd = last.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                AnalyticsCompactFilterRow(
                    selectedRange = timeRange,
                    onSelectRange = { selected -> days = selected.ordinal; reset() },
                    onPickCustomDate = ::custom,
                    customStart = customStart,
                    customEnd = customEnd,
                    showModeFilter = tab != 2,
                    recordFilter = recordFilter,
                    onSelectRecordFilter = { selected -> mode = selected.ordinal; reset() }
                )
            }
            if (rows.isEmpty() && tab != 3) {
                item {
                    if (tab == 2) {
                        AnalyticsEmptyStateCard(
                            icon = Icons.AutoMirrored.Rounded.FactCheck,
                            title = "当前条件下暂无考试记录",
                            message = "完成模拟考试后，这里会自动统计得分趋势与及格分布。",
                            actionLabel = "去模拟考试",
                            onAction = exam
                        )
                    } else {
                        AnalyticsEmptyStateCard(
                            icon = Icons.Rounded.BarChart,
                            title = "当前条件下暂无学习记录",
                            message = "试试切换时间范围或题库范围查看历史数据。",
                            actionLabel = if (onOpenScopePicker != null) "切换题库范围" else null,
                            onAction = onOpenScopePicker
                        )
                    }
                }
                return@LazyColumn
            }
            if (tab == 0) {
                studyStatsSection(
                    rows = rows,
                    answers = answers,
                    pickedDay = picked,
                    onPickDay = { picked = it },
                    onOpenSession = { row ->
                        if (row.answers.isEmpty()) original(row.record.id) else sessionId = row.record.id
                    },
                    today = today
                )
                return@LazyColumn
            }
            if (tab == 2) {
                examAnalysisSection(
                    rows = rows,
                    pickedDay = picked,
                    onPickDay = { picked = it },
                    onOpenSession = { row ->
                        if (row.answers.isEmpty()) original(row.record.id) else sessionId = row.record.id
                    }
                )
                return@LazyColumn
            }
            if (tab == 1) {
                answerEfficiencySection(
                    answers = answers,
                    sources = sources,
                    band = band,
                    onSelectBand = { band = it; checked.clear() },
                    classification = classification,
                    onSelectClassification = { classification = it; checked.clear() },
                    sorting = sorting,
                    onSelectSorting = { sorting = it },
                    checked = checked,
                    onToggleCheck = { k, isChecked -> if (isChecked) checked.add(k) else checked.remove(k) },
                    onClearChecked = { checked.clear() },
                    practiceBusy = Quiz.practiceQuestions.isNotEmpty(),
                    onTrain = { items, name ->
                        val available = items.distinct().mapNotNull { sources[it] }
                        if (available.isNotEmpty()) {
                            val busy = Quiz.practiceQuestions.isNotEmpty()
                            if (busy || Quiz.startPracticeSession(
                                    available.size,
                                    available.map { it.question.type }.toSet(),
                                    sourceItems = available,
                                    sourceLabel = name,
                                    randomize = false
                                )
                            ) practice()
                        }
                    },
                    onOpenProfile = { profile = it },
                    onOpenOriginal = { id, pos -> original(id, pos) }
                )
            } else {
                weaknessAnalysisSection(
                    answers = answers,
                    sources = sources,
                    groups = groups,
                    group = group,
                    onSelectGroup = { group = it; segment = ""; checked.clear() },
                    segment = segment,
                    onSelectSegment = { segment = it; checked.clear() },
                    weak = weak,
                    onSelectWeak = { weak = it; category = -1; checked.clear() },
                    category = category,
                    onSelectCategory = { category = it; checked.clear() },
                    checked = checked,
                    onToggleCheck = { k, isChecked -> if (isChecked) checked.add(k) else checked.remove(k) },
                    onSelectTop = { top ->
                        checked.clear()
                        checked.addAll(top)
                    },
                    onClearChecked = { checked.clear() },
                    practiceBusy = Quiz.practiceQuestions.isNotEmpty(),
                    onTrain = { items, name ->
                        val available = items.distinct().mapNotNull { sources[it] }
                        if (available.isNotEmpty()) {
                            val busy = Quiz.practiceQuestions.isNotEmpty()
                            if (busy || Quiz.startPracticeSession(
                                    available.size,
                                    available.map { it.question.type }.toSet(),
                                    sourceItems = available,
                                    sourceLabel = name,
                                    randomize = false
                                )
                            ) practice()
                        }
                    },
                    onOpenProfile = { profile = it },
                    onOpenWeaknessDiagnosis = onOpenWeaknessDiagnosis
                )
            }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudyCardHeader(
    bank: String?, questionId: String,
    trailing: @Composable () -> Unit = {},
    labels: @Composable () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val narrow = maxWidth.value / androidx.compose.ui.platform.LocalDensity.current.fontScale < 320f
        @Composable fun Tags(modifier: Modifier) {
            FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) { labels() }
        }
        @Composable fun Actions() {
            NoteLink(bank, questionId)
            HistoryLink(bank, questionId)
            trailing()
        }
        if (narrow) {
            Column {
                Tags(Modifier.fillMaxWidth())
                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) { Actions() }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Tags(Modifier.weight(1f))
                Actions()
            }
        }
    }
}

@Composable
private fun HistoryAction(open: () -> Unit) {
    TextButton(onClick = open, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Text("学习档案 ›", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun HistoryLink(bank: String?, questionId: String) {
    if (bank.isNullOrBlank()) return
    var open by remember { mutableStateOf(false) }
    HistoryAction { open = true }
    if (!open) return
    val hits = remember(bank, questionId, Quiz.studyRecords.toList()) {
        studySessions(Quiz.studyRecords, setOf(bank), setOf(bank to questionId), false)
            .flatMap { it.answers }.filter { it.answered }
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("单题学习档案", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val acc = hits.accuracy()
                AnalyticsMetricGrid(
                    items = listOf(
                        AnalyticsMetricItem("作答", "${hits.size} 次"),
                        AnalyticsMetricItem("正确率", acc.percent(), analyticsAccuracyColor(acc)),
                        AnalyticsMetricItem("平均", hits.mean().sec())
                    ),
                    columns = 3
                )
                NoteLink(bank, questionId, expanded = true)
                if (hits.isEmpty()) {
                    Text("暂无保留的作答记录", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(hits) { h ->
                            var expanded by remember { mutableStateOf(false) }
                            val statusColor = when {
                                !h.graded -> MaterialTheme.colorScheme.onSurfaceVariant
                                h.result.correct -> ShirohaColors.StateSuccess
                                else -> ShirohaColors.StateDanger
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expanded = !expanded },
                                shape = RoundedCornerShape(ShirohaRadius.Sm),
                                color = ShirohaColors.CardMuted,
                                border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = h.record.dateLabel(),
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        AnalyticsBadge(text = h.outcome(), color = statusColor)
                                        Text(
                                            text = h.ms.sec(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (expanded) {
                                        Text(
                                            text = "来源：${h.record.source}\n作答：${(h.result.userAnswer + h.result.userBlankAnswers).joinToString(" / ").ifBlank { "未作答" }}\n答案：${h.result.answerText}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ open = false }) { Text("关闭") } }
    )
}
