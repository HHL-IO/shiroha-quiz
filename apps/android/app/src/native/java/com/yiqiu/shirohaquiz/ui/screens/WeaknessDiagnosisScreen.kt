package com.yiqiu.shirohaquiz.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.ai.AiEndpointPolicy
import com.yiqiu.shirohaquiz.ai.PromptTemplates
import com.yiqiu.shirohaquiz.ai.diagnosis.WeakAreaItem
import com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessAggregator
import com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessDiagnosisReport
import com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessSnapshot
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.state.DEFAULT_BANK_GROUP_NAME
import com.yiqiu.shirohaquiz.state.PracticeQuestionSource
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.state.WeaknessReportStore
import com.yiqiu.shirohaquiz.ui.components.ActionPillButton
import com.yiqiu.shirohaquiz.ui.components.AnalyticsBadge
import com.yiqiu.shirohaquiz.ui.components.AnalyticsEmptyStateCard
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricGrid
import com.yiqiu.shirohaquiz.ui.components.AnalyticsMetricItem
import com.yiqiu.shirohaquiz.ui.components.AnalyticsScopeSheet
import com.yiqiu.shirohaquiz.ui.components.AnalyticsSegmentedBar
import com.yiqiu.shirohaquiz.ui.components.AnalyticsTopBar
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.NoticeCard
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeaknessDiagnosisScreen(
    onBack: () -> Unit,
    onGoPractice: () -> Unit,
    onOpenAiSettings: () -> Unit,
    initialBankId: String? = null,
    initialRangeMode: Int? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rangeMode by rememberSaveable(initialBankId, initialRangeMode) {
        mutableIntStateOf(initialRangeMode ?: if (initialBankId != null) 0 else 2)
    } // 2=全部, 1=练习范围, 0=指定题库
    var selectedBankId by rememberSaveable(initialBankId) { mutableStateOf(initialBankId) }
    var showBankPicker by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(WeaknessReportStore.loadAll(context)) }
    var activeReport by remember { mutableStateOf<WeaknessDiagnosisReport?>(null) }
    var variantTarget by remember { mutableStateOf<Triple<String, String?, List<Question>>?>(null) }

    val banks = when (rangeMode) {
        0 -> QuizRepository.banks.filter { it.id == selectedBankId }
        1 -> QuizRepository.currentPracticeScopeBanks()
        else -> QuizRepository.banks.toList()
    }
    val scopeLabel = when (rangeMode) {
        0 -> banks.firstOrNull()?.name ?: "指定题库"
        1 -> "当前练习范围"
        else -> "全部题库"
    }
    val currentScopeKey = when (rangeMode) {
        0 -> selectedBankId?.let { "bank:$it" } ?: "all"
        1 -> "practice"
        else -> "all"
    }
    LaunchedEffect(currentScopeKey, scopeLabel, history) {
        activeReport = WeaknessReportStore.findLatestForScope(
            reports = history,
            scopeKey = currentScopeKey,
            scopeLabel = scopeLabel,
            bankIds = banks.map { it.id }.toSet()
        )
    }
    val snapshot = remember(banks, currentScopeKey, scopeLabel, QuizRepository.wrongBook.size, QuizRepository.studyRecords.size) {
        WeaknessAggregator.buildSnapshot(
            scopeLabel = scopeLabel,
            banks = banks,
            wrongBook = QuizRepository.wrongBook.toList(),
            records = QuizRepository.studyRecords.toList(),
            scopeKey = currentScopeKey
        )
    }
    val aiConfigured = AiEndpointPolicy.isConfigured(
        QuizRepository.aiApiBaseUrl,
        QuizRepository.aiApiKey,
        QuizRepository.aiModelName
    )
    val wrongCountByBank = remember(QuizRepository.wrongBook.size) {
        QuizRepository.wrongBook.groupingBy { it.bankId }.eachCount()
    }

    if (showBankPicker) {
        AnalyticsScopeSheet(
            banks = QuizRepository.banks.toList(),
            practiceScopeBanks = QuizRepository.currentPracticeScopeBanks(),
            wrongCountByBank = wrongCountByBank,
            selectedRange = rangeMode,
            selectedBankId = selectedBankId,
            onSelectPracticeScope = { rangeMode = 1 },
            onSelectAllBanks = { rangeMode = 2 },
            onSelectBank = { id ->
                selectedBankId = id
                rangeMode = 0
            },
            onDismiss = { showBankPicker = false }
        )
    }

    fun startTargetedPractice(topic: String, keys: List<String>) {
        val keySet = keys.toSet()
        val sources = mutableListOf<PracticeQuestionSource>()
        QuizRepository.banks.forEach { bank ->
            bank.questions.forEach { q ->
                if (WeaknessAggregator.keyOf(bank.id, q.id) in keySet) {
                    sources += PracticeQuestionSource(
                        bankId = bank.id,
                        bankName = bank.name,
                        groupName = bank.groupName.ifBlank { DEFAULT_BANK_GROUP_NAME },
                        question = q
                    )
                }
            }
        }
        if (sources.isEmpty()) {
            status = "未找到该薄弱点对应的题目，可能已被删除。"
            isError = true
            return
        }
        val started = QuizRepository.startPracticeSession(
            questionCount = sources.size,
            allowedTypes = sources.map { it.question.type }.toSet(),
            sourceItems = sources,
            sourceLabel = "薄弱点：$topic",
            randomize = true
        )
        if (started) onGoPractice()
    }

    fun runDiagnosis() {
        running = true
        status = ""
        isError = false
        val endpoint = QuizRepository.aiApiBaseUrl
        val key = QuizRepository.aiApiKey
        val model = QuizRepository.aiModelName
        val timeout = QuizRepository.aiTimeoutSeconds
        val overrides = PromptTemplates.overrides
        scope.launch {
            try {
                val report = withContext(Dispatchers.IO) {
                    WeaknessAggregator.diagnoseWeaknesses(
                        snapshot = snapshot,
                        apiBaseUrl = endpoint,
                        apiKey = key,
                        modelName = model,
                        timeoutSeconds = timeout,
                        promptOverrides = overrides
                    )
                }
                history = WeaknessReportStore.save(context, report)
                activeReport = report
                status = "已完成诊断并保存至历史记录。"
            } catch (e: Exception) {
                status = e.message ?: "诊断失败，请重试。"
                isError = true
            } finally {
                running = false
            }
        }
    }

    fun openVariant(area: WeakAreaItem) {
        val keySet = area.questionKeys.toSet()
        val qs = mutableListOf<Question>()
        var targetBankId: String? = null
        QuizRepository.banks.forEach { bank ->
            bank.questions.forEach { q ->
                if (WeaknessAggregator.keyOf(bank.id, q.id) in keySet) {
                    if (targetBankId == null) targetBankId = bank.id
                    qs += q
                }
            }
        }
        if (qs.isNotEmpty()) {
            variantTarget = Triple(area.topic, targetBankId, qs)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ShirohaSpacing.Xl)
    ) {
        AnalyticsTopBar(
            title = "AI 薄弱点分析",
            subtitle = "基于错题频次、耗时与错因笔记生成诊断",
            scopeLabel = scopeLabel,
            onBack = onBack,
            onScopeClick = { showBankPicker = true }
        )

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 840.dp
            if (wide) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
                ) {
                    LazyColumn(
                        modifier = Modifier.weight(0.42f).fillMaxHeight(),
                        contentPadding = PaddingValues(top = ShirohaSpacing.Sm, bottom = ShirohaDimens.PageBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
                    ) {
                        if (!aiConfigured) {
                            item { AiNotConfiguredCard(onOpenAiSettings) }
                        }
                        item {
                            DiagnosisControlCard(
                                rangeMode = rangeMode,
                                banks = banks,
                                snapshot = snapshot,
                                aiConfigured = aiConfigured,
                                running = running,
                                status = status,
                                isError = isError,
                                onSelectRangeMode = { mode ->
                                    if (mode == 0) showBankPicker = true else rangeMode = mode
                                },
                                onRunDiagnosis = ::runDiagnosis
                            )
                        }
                        if (history.isNotEmpty()) {
                            item {
                                Text(
                                    text = "历史诊断记录",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            items(history, key = { "hist_l_${it.id}" }) { item ->
                                DiagnosisHistoryCard(
                                    item = item,
                                    isActive = activeReport?.id == item.id,
                                    matchesCurrent = (item.scopeKey.isNotBlank() && item.scopeKey == currentScopeKey) ||
                                        (item.scopeKey.isBlank() && item.scopeLabel == scopeLabel),
                                    onSelect = { activeReport = item },
                                    onDelete = {
                                        history = WeaknessReportStore.delete(context, item.id)
                                        if (activeReport?.id == item.id) {
                                            activeReport = WeaknessReportStore.findLatestForScope(history, currentScopeKey, scopeLabel)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(0.58f).fillMaxHeight(),
                        contentPadding = PaddingValues(top = ShirohaSpacing.Sm, bottom = ShirohaDimens.PageBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
                    ) {
                        val report = activeReport
                        if (report != null) {
                            item { DiagnosisReportHeaderCard(report) }
                            items(report.weakAreas) { area ->
                                DiagnosisWeakAreaCard(
                                    area = area,
                                    onPractice = { startTargetedPractice(area.topic, area.questionKeys) },
                                    onVariant = { openVariant(area) }
                                )
                            }
                        } else {
                            item {
                                AnalyticsEmptyStateCard(
                                    icon = Icons.Rounded.AutoAwesome,
                                    title = "「$scopeLabel」暂无专属诊断报告",
                                    message = if (snapshot.rankedItems.isNotEmpty()) {
                                        "点击左侧「开始 AI 薄弱点诊断」生成知识漏洞画像与复习计划。"
                                    } else {
                                        "当前范围内暂无错题，先完成几道练习或考试再来诊断吧。"
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = ShirohaSpacing.Sm, bottom = ShirohaDimens.PageBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
                ) {
                    if (!aiConfigured) {
                        item { AiNotConfiguredCard(onOpenAiSettings) }
                    }
                    item {
                        DiagnosisControlCard(
                            rangeMode = rangeMode,
                            banks = banks,
                            snapshot = snapshot,
                            aiConfigured = aiConfigured,
                            running = running,
                            status = status,
                            isError = isError,
                            onSelectRangeMode = { mode ->
                                if (mode == 0) showBankPicker = true else rangeMode = mode
                            },
                            onRunDiagnosis = ::runDiagnosis
                        )
                    }
                    val report = activeReport
                    if (report != null) {
                        item { DiagnosisReportHeaderCard(report) }
                        items(report.weakAreas) { area ->
                            DiagnosisWeakAreaCard(
                                area = area,
                                onPractice = { startTargetedPractice(area.topic, area.questionKeys) },
                                onVariant = { openVariant(area) }
                            )
                        }
                    } else if (history.isNotEmpty()) {
                        item {
                            GlassCard {
                                NoticeCard("「$scopeLabel」暂无专属诊断报告，可点击上方按钮生成，或在下方历史记录中切换查看。", warning = false)
                            }
                        }
                    }
                    if (history.size > 1 || (history.isNotEmpty() && activeReport == null)) {
                        item {
                            Text(
                                text = "历史诊断记录",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        items(history, key = { it.id }) { item ->
                            DiagnosisHistoryCard(
                                item = item,
                                isActive = activeReport?.id == item.id,
                                matchesCurrent = (item.scopeKey.isNotBlank() && item.scopeKey == currentScopeKey) ||
                                    (item.scopeKey.isBlank() && item.scopeLabel == scopeLabel),
                                onSelect = { activeReport = item },
                                onDelete = {
                                    history = WeaknessReportStore.delete(context, item.id)
                                    if (activeReport?.id == item.id) {
                                        activeReport = WeaknessReportStore.findLatestForScope(history, currentScopeKey, scopeLabel)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    variantTarget?.let { (topic, targetBankId, qs) ->
        com.yiqiu.shirohaquiz.ui.components.VariantQuestionsSheet(
            sourceQuestions = qs,
            targetBankId = targetBankId,
            topicLabel = topic,
            onStartPractice = {
                variantTarget = null
                onGoPractice()
            },
            onDismiss = { variantTarget = null }
        )
    }
}

@Composable
private fun AiNotConfiguredCard(onOpenAiSettings: () -> Unit) {
    GlassCard(contentPadding = ShirohaSpacing.Lg) {
        NoticeCard("尚未配置可用的 AI 接口，请先前往 AI 设置。")
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onOpenAiSettings) { Text("前往 AI 设置 ›") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiagnosisControlCard(
    rangeMode: Int,
    banks: List<com.yiqiu.shirohaquiz.state.QuizBank>,
    snapshot: WeaknessSnapshot,
    aiConfigured: Boolean,
    running: Boolean,
    status: String,
    isError: Boolean,
    onSelectRangeMode: (Int) -> Unit,
    onRunDiagnosis: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val topChapters = remember(snapshot.chapterDistribution) {
        snapshot.chapterDistribution.entries.sortedByDescending { it.value }.take(3)
    }
    val topReasons = remember(snapshot.rankedItems) {
        snapshot.rankedItems
            .flatMap { it.noteReasons }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(4)
    }

    GlassCard(contentPadding = ShirohaSpacing.Lg) {
        Text("分析范围与数据快照", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(ShirohaSpacing.Sm))
        AnalyticsSegmentedBar(
            labels = listOf(
                "全部题库",
                "练习范围",
                if (rangeMode == 0) (banks.firstOrNull()?.name ?: "指定题库") else "指定题库"
            ),
            selectedIndex = when (rangeMode) {
                2 -> 0
                1 -> 1
                else -> 2
            },
            onSelect = { idx ->
                when (idx) {
                    0 -> onSelectRangeMode(2)
                    1 -> onSelectRangeMode(1)
                    else -> onSelectRangeMode(0)
                }
            },
            testTagPrefix = "diagnosis_scope_tab"
        )
        Spacer(Modifier.height(ShirohaSpacing.Md))
        AnalyticsMetricGrid(
            items = listOf(
                AnalyticsMetricItem(
                    "错题总数",
                    "${snapshot.totalWrong} 题",
                    if (snapshot.totalWrong > 0) ShirohaColors.StateDanger else MaterialTheme.colorScheme.onSurface
                ),
                AnalyticsMetricItem(
                    "未掌握",
                    "${snapshot.unmasteredCount} 题",
                    if (snapshot.unmasteredCount > 0) ShirohaColors.StateDanger else MaterialTheme.colorScheme.onSurface
                ),
                AnalyticsMetricItem(
                    "反复错",
                    "${snapshot.repeatMissTotal} 次",
                    if (snapshot.repeatMissTotal > 0) ShirohaColors.StateWarning else MaterialTheme.colorScheme.onSurface
                ),
                AnalyticsMetricItem(
                    "含笔记",
                    "${snapshot.withNotesCount} 题",
                    accent
                )
            ),
            columns = 2
        )

        if (topChapters.isNotEmpty()) {
            Spacer(Modifier.height(ShirohaSpacing.Md))
            Text(
                text = "错题集中分布",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            val maxCount = (topChapters.maxOfOrNull { it.value } ?: 1).coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                topChapters.forEach { (name, count) ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = name,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$count 题",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ShirohaColors.StateDanger
                            )
                        }
                        LinearProgressIndicator(
                            progress = { count.toFloat() / maxCount },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = ShirohaColors.StateDanger.copy(alpha = 0.8f),
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )
                    }
                }
            }
        }

        if (topReasons.isNotEmpty()) {
            Spacer(Modifier.height(ShirohaSpacing.Md))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                topReasons.forEach { (reason, count) ->
                    AnalyticsBadge(text = "$reason · $count", color = ShirohaColors.StateWarning)
                }
            }
        }

        Spacer(Modifier.height(ShirohaSpacing.Md))
        if (running) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape))
            Spacer(Modifier.height(6.dp))
            Text("正在分析薄弱点，请稍候…", style = MaterialTheme.typography.bodySmall)
        } else {
            ActionPillButton(
                icon = Icons.Rounded.AutoAwesome,
                text = "开始 AI 薄弱点诊断",
                primary = true,
                enabled = aiConfigured && snapshot.rankedItems.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                fillWidthContent = true,
                onClick = onRunDiagnosis
            )
        }
        if (snapshot.rankedItems.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            NoticeCard("当前范围内暂无错题，先去做几道练习或考试吧。", warning = false)
        }
        if (status.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            NoticeCard(status, warning = isError)
        }
    }
}

@Composable
private fun DiagnosisReportHeaderCard(report: WeaknessDiagnosisReport) {
    val accent = MaterialTheme.colorScheme.primary
    GlassCard(contentPadding = ShirohaSpacing.Lg) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "诊断报告 · ${report.scopeLabel}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            AnalyticsBadge(text = formatDiagnosisTime(report.createdAt), color = accent)
        }
        Spacer(Modifier.height(ShirohaSpacing.Sm))
        Text(report.overallSummary, style = MaterialTheme.typography.bodyMedium)
        if (report.studyPlan.isNotEmpty()) {
            Spacer(Modifier.height(ShirohaSpacing.Md))
            Text("推荐复习计划", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                report.studyPlan.forEachIndexed { idx, step ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(ShirohaColors.BrandPrimarySoft, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                        Text(
                            text = step,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiagnosisWeakAreaCard(
    area: WeakAreaItem,
    onPractice: () -> Unit,
    onVariant: () -> Unit
) {
    val riskColor = when (area.severity) {
        "高" -> ShirohaColors.StateDanger
        "中" -> ShirohaColors.StateWarning
        else -> ShirohaColors.StateSuccess
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(ShirohaRadius.Lg),
        color = ShirohaColors.CardSoft,
        border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(ShirohaSpacing.Lg),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(84.dp)
                    .background(riskColor, CircleShape)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = area.topic,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsBadge(text = "风险：${area.severity}", color = riskColor)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(ShirohaRadius.Sm),
                    color = ShirohaColors.CardMuted,
                    border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSoft)
                ) {
                    Text(
                        text = "失分模式：${area.errorPattern}",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (area.advice.isNotBlank()) {
                    Text(text = "建议：${area.advice}", style = MaterialTheme.typography.bodyMedium)
                }
                if (area.questionKeys.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActionPillButton(
                            icon = Icons.Rounded.PlayArrow,
                            text = "靶向乱序刷题 (${area.questionKeys.size}题)",
                            primary = true,
                            modifier = Modifier.height(42.dp),
                            onClick = onPractice
                        )
                        ActionPillButton(
                            icon = Icons.Rounded.AutoAwesome,
                            text = "AI 变式题",
                            primary = false,
                            modifier = Modifier.height(42.dp),
                            onClick = onVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosisHistoryCard(
    item: WeaknessDiagnosisReport,
    isActive: Boolean,
    matchesCurrent: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ShirohaRadius.Md))
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(ShirohaRadius.Md),
        color = if (isActive) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardSoft,
        border = BorderStroke(
            ShirohaDimens.Hairline,
            if (isActive) ShirohaColors.LineSelected else ShirohaColors.LineSoft
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "${item.scopeLabel} · ${item.analyzedCount} 题",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isActive) accent else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatDiagnosisTime(item.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isActive) {
                AnalyticsBadge(text = "查看中", color = accent)
            } else if (matchesCurrent) {
                AnalyticsBadge(text = "当前范围", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除记录")
            }
        }
    }
}

private fun formatDiagnosisTime(ts: Long): String =
    SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(ts))
