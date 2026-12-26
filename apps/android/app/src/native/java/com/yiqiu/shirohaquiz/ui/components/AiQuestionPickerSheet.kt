package com.yiqiu.shirohaquiz.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.ai.AiEndpointPolicy
import com.yiqiu.shirohaquiz.ai.PromptTemplates
import com.yiqiu.shirohaquiz.ai.picker.AiPickGroupSummary
import com.yiqiu.shirohaquiz.ai.picker.AiQuestionPicker
import com.yiqiu.shirohaquiz.state.PracticeQuestionSource
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.state.WeaknessReportStore
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AiQuestionPickerSheet(
    candidates: List<PracticeQuestionSource>,
    targetBankIds: Set<String>,
    targetBankNames: Set<String>,
    isWrongBook: Boolean,
    onStartPickedPractice: (orderedSources: List<PracticeQuestionSource>, label: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val matchedReport = remember(targetBankIds, targetBankNames) {
        WeaknessReportStore.findLatestForBanks(context, targetBankIds, targetBankNames)
    }
    var useDiagnosis by remember(matchedReport?.id) { mutableStateOf(matchedReport != null) }
    var instruction by remember { mutableStateOf("") }
    var desiredCount by remember { mutableStateOf<Int?>(null) }
    var loading by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pickedSummary by remember { mutableStateOf("") }
    var pickedGroups by remember { mutableStateOf<List<AiPickGroupSummary>>(emptyList()) }
    var pickedSources by remember { mutableStateOf<List<PracticeQuestionSource>>(emptyList()) }

    val aiConfigured = AiEndpointPolicy.isConfigured(
        QuizRepository.aiApiBaseUrl,
        QuizRepository.aiApiKey,
        QuizRepository.aiModelName
    )
    val presets = remember(isWrongBook) {
        if (isWrongBook) {
            listOf("从易到难重建信心", "按知识点聚合攻克", "优先高风险反复错题", "按诊断报告优先级排序")
        } else {
            listOf("从简单到难排序", "按知识点归类排序", "优先薄弱与未做题", "精选高频核心考点")
        }
    }
    val canTrigger = aiConfigured && candidates.isNotEmpty() && !loading &&
        (instruction.isNotBlank() || (useDiagnosis && matchedReport != null))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AI 智能选题", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "仅生成本轮临时题序，不会修改或覆盖源题库 · 候选 ${candidates.size} 题",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }

            if (!aiConfigured) {
                NoticeCard("尚未配置可用的 AI 接口，请先前往「我的 → AI 设置」。")
            }

            if (matchedReport != null) {
                GlassCard(animated = false, contentPadding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "结合错题诊断报告",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${matchedReport.scopeLabel} · ${matchedReport.weakAreas.size} 个薄弱模块",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                matchedReport.overallSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(checked = useDiagnosis, onCheckedChange = { useDiagnosis = it })
                    }
                }
            } else {
                Text(
                    "当前范围暂无错题诊断报告，可直接输入选题要求。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (pickedSources.isEmpty()) {
                Text("快捷要求", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { preset ->
                        SuggestionChip(
                            onClick = { instruction = preset },
                            label = { Text(preset, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                OutlinedTextField(
                    value = instruction,
                    onValueChange = { instruction = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("告诉 AI 你想怎么选 / 排序") },
                    placeholder = { Text("例如：只选进程调度相关题目，先易后难") },
                    enabled = !loading,
                    maxLines = 3
                )

                Text("目标题量", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(null to "全部匹配", 10 to "10 题", 20 to "20 题", 30 to "30 题", 50 to "50 题").forEach { (count, label) ->
                        FilterChip(
                            selected = desiredCount == count,
                            onClick = { desiredCount = count },
                            label = { Text(label) }
                        )
                    }
                }

                error?.let { NoticeCard(it, warning = true) }
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        progressText.ifBlank { "AI 正在分析候选题目并生成临时题序…" },
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                ActionPillButton(
                    icon = Icons.Rounded.AutoAwesome,
                    text = if (loading) "正在选题…" else "开始 AI 选题",
                    primary = true,
                    enabled = canTrigger,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    fillWidthContent = true,
                    onClick = {
                        loading = true
                        progressText = ""
                        error = null
                        val sourceMap = candidates.associateBy(AiQuestionPicker::keyOf)
                        val wrongMap = QuizRepository.wrongBook.associateBy { "${it.bankId}#${it.question.id}" }
                        val practicedMap = QuizRepository.banks.associate { it.id to it.practicedIds }
                        val endpoint = QuizRepository.aiApiBaseUrl
                        val key = QuizRepository.aiApiKey
                        val model = QuizRepository.aiModelName
                        val timeout = QuizRepository.aiTimeoutSeconds
                        val overrides = PromptTemplates.overrides
                        val activeReport = matchedReport.takeIf { useDiagnosis }
                        scope.launch {
                            try {
                                val res = withContext(Dispatchers.IO) {
                                    AiQuestionPicker.pickQuestions(
                                        candidates = candidates,
                                        wrongEntriesByKey = wrongMap,
                                        practicedByBank = practicedMap,
                                        instruction = instruction,
                                        desiredCount = desiredCount,
                                        diagnosisReport = activeReport,
                                        isWrongBook = isWrongBook,
                                        apiBaseUrl = endpoint,
                                        apiKey = key,
                                        modelName = model,
                                        timeoutSeconds = timeout,
                                        promptOverrides = overrides,
                                        onProgress = { cur, tot ->
                                            val msg = if (tot > 1) {
                                                "正在分析第 $cur / $tot 批（共 ${candidates.size} 题）…"
                                            } else {
                                                "AI 正在分析 ${candidates.size} 道候选题目…"
                                            }
                                            scope.launch { progressText = msg }
                                        }
                                    )
                                }
                                pickedSummary = res.summary
                                pickedGroups = res.groups
                                pickedSources = res.orderedKeys.mapNotNull(sourceMap::get)
                            } catch (e: Exception) {
                                error = e.message ?: "AI 选题失败，请稍后重试。"
                            } finally {
                                loading = false
                                progressText = ""
                            }
                        }
                    }
                )
            } else {
                GlassCard(animated = false, contentPadding = 14.dp) {
                    Text(
                        "已生成临时题库：${pickedSources.size} 题（不影响源题库）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(pickedSummary, style = MaterialTheme.typography.bodyMedium)
                    if (pickedGroups.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        val groupPreview = pickedGroups.take(4).joinToString(" · ") { "${it.name}(${it.count})" } +
                            if (pickedGroups.size > 4) " · …" else ""
                        Text(
                            "分组预览：$groupPreview",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ActionPillButton(
                        icon = Icons.Rounded.Refresh,
                        text = "重新选题",
                        primary = false,
                        modifier = Modifier.weight(1f).height(48.dp),
                        fillWidthContent = true,
                        onClick = { pickedSources = emptyList() }
                    )
                    ActionPillButton(
                        icon = Icons.Rounded.PlayArrow,
                        text = "开始刷 ${pickedSources.size} 题",
                        primary = true,
                        modifier = Modifier.weight(1f).height(48.dp),
                        fillWidthContent = true,
                        onClick = {
                            val label = if (isWrongBook) "AI 错题选题" else "AI 智能选题"
                            onStartPickedPractice(pickedSources, label)
                        }
                    )
                }
            }
        }
    }
}
