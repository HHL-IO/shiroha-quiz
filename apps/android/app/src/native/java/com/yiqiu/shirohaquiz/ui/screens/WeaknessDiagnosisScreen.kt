package com.yiqiu.shirohaquiz.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.ai.AiEndpointPolicy
import com.yiqiu.shirohaquiz.ai.PromptTemplates
import com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessAggregator
import com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessDiagnosisReport
import com.yiqiu.shirohaquiz.state.DEFAULT_BANK_GROUP_NAME
import com.yiqiu.shirohaquiz.state.PracticeQuestionSource
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.state.WeaknessReportStore
import com.yiqiu.shirohaquiz.ui.components.ActionPillButton
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.NoticeCard
import com.yiqiu.shirohaquiz.ui.components.ShirohaHeader
import com.yiqiu.shirohaquiz.ui.components.StatusChip
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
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
    initialBankId: String? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rangeMode by rememberSaveable(initialBankId) { mutableIntStateOf(if (initialBankId != null) 0 else 2) } // 2=全部, 1=练习范围, 0=指定题库
    var selectedBankId by rememberSaveable(initialBankId) { mutableStateOf(initialBankId) }
    var showBankPicker by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(WeaknessReportStore.loadAll(context)) }
    var activeReport by remember { mutableStateOf<WeaknessDiagnosisReport?>(null) }
    var variantTarget by remember { mutableStateOf<Triple<String, String?, List<com.yiqiu.shirohaquiz.importer.model.Question>>?>(null) }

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

    if (showBankPicker) {
        AlertDialog(
            onDismissRequest = { showBankPicker = false },
            title = { Text("指定题库") },
            text = {
                Column {
                    QuizRepository.banks.forEach { b ->
                        TextButton(onClick = {
                            selectedBankId = b.id
                            rangeMode = 0
                            showBankPicker = false
                        }) {
                            Text(b.name, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBankPicker = false }) { Text("取消") }
            }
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ShirohaSpacing.Xl, vertical = ShirohaSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
    ) {
        item {
            ShirohaHeader(
                kicker = "AI Diagnosis",
                title = "AI 薄弱点分析",
                subtitle = "结合错题次数、耗时与错因笔记生成诊断与靶向练习"
            )
        }

        if (!aiConfigured) {
            item {
                GlassCard {
                    NoticeCard("尚未配置可用的 AI 接口，请先前往 AI 设置。")
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onOpenAiSettings) { Text("前往 AI 设置") }
                }
            }
        }

        item {
            GlassCard {
                Text("分析范围", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudyChoice(rangeMode == 2, { rangeMode = 2 }) { Text("全部题库") }
                    StudyChoice(rangeMode == 1, { rangeMode = 1 }) { Text("练习范围") }
                    StudyChoice(rangeMode == 0, { showBankPicker = true }) { Text("指定题库") }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "当前范围：$scopeLabel · 错题 ${snapshot.totalWrong}（未掌握 ${snapshot.unmasteredCount} · 反复错 ${snapshot.repeatMissTotal} · 含笔记 ${snapshot.withNotesCount}）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                if (running) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
                        onClick = {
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

        activeReport?.let { report ->
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("诊断报告 · ${report.scopeLabel}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(formatDiagnosisTime(report.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(report.overallSummary, style = MaterialTheme.typography.bodyMedium)
                    if (report.studyPlan.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("推荐复习计划", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        report.studyPlan.forEach { step ->
                            Text("• $step", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            items(report.weakAreas) { area ->
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(area.topic, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        StatusChip("风险：${area.severity}", selected = area.severity == "高")
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("失分模式：${area.errorPattern}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (area.advice.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("建议：${area.advice}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (area.questionKeys.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ActionPillButton(
                                icon = Icons.Rounded.PlayArrow,
                                text = "靶向乱序刷题 (${area.questionKeys.size}题)",
                                primary = true,
                                modifier = Modifier.height(42.dp),
                                onClick = { startTargetedPractice(area.topic, area.questionKeys) }
                            )
                            ActionPillButton(
                                icon = Icons.Rounded.AutoAwesome,
                                text = "AI 变式题",
                                primary = false,
                                modifier = Modifier.height(42.dp),
                                onClick = {
                                    val keySet = area.questionKeys.toSet()
                                    val qs = mutableListOf<com.yiqiu.shirohaquiz.importer.model.Question>()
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
                            )
                        }
                    }
                }
            }
        }

        if (activeReport == null && history.isNotEmpty()) {
            item {
                GlassCard {
                    NoticeCard("「$scopeLabel」暂无专属诊断报告，可点击上方按钮生成，或在下方历史记录中切换查看。", warning = false)
                }
            }
        }

        if (history.size > 1 || (history.isNotEmpty() && activeReport == null)) {
            item {
                Text("历史诊断记录", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            items(history, key = { it.id }) { item ->
                val matchesCurrent = (item.scopeKey.isNotBlank() && item.scopeKey == currentScopeKey) ||
                    (item.scopeKey.isBlank() && item.scopeLabel == scopeLabel)
                GlassCard(
                    modifier = Modifier.clickable { activeReport = item },
                    contentPadding = ShirohaSpacing.Md
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("${item.scopeLabel} · ${item.analyzedCount} 题", style = MaterialTheme.typography.titleSmall)
                            Text(formatDiagnosisTime(item.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (matchesCurrent) {
                            StatusChip("当前范围", selected = true)
                        }
                        IconButton(onClick = {
                            history = WeaknessReportStore.delete(context, item.id)
                            if (activeReport?.id == item.id) {
                                activeReport = WeaknessReportStore.findLatestForScope(history, currentScopeKey, scopeLabel)
                            }
                        }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除记录")
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(ShirohaDimens.PageBottomPadding))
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

private fun formatDiagnosisTime(ts: Long): String =
    SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(ts))
