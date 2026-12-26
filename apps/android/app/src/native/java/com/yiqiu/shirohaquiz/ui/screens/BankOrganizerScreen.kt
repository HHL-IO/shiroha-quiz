package com.yiqiu.shirohaquiz.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.yiqiu.shirohaquiz.ai.organizer.BankOrganizePlan
import com.yiqiu.shirohaquiz.ai.organizer.BankOrganizerEngine
import com.yiqiu.shirohaquiz.ai.organizer.OrganizeGoal
import com.yiqiu.shirohaquiz.state.BankOrganizerDrafts
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.ui.components.ActionPillButton
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.NoticeCard
import com.yiqiu.shirohaquiz.ui.components.ShirohaHeader
import com.yiqiu.shirohaquiz.ui.components.StatusChip
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BankOrganizerScreen(
    bankId: String?,
    onBack: () -> Unit,
    onOpenAiSettings: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val bank = if (bankId == null) QuizRepository.activeBank() else QuizRepository.banks.firstOrNull { it.id == bankId }
    if (bank == null) {
        Column(Modifier.padding(ShirohaSpacing.Xl), verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Md)) {
            NoticeCard("找不到需要整理的题库。")
            TextButton(onClick = onBack) { Text("返回") }
        }
        return
    }

    val scope = rememberCoroutineScope()
    var goals by remember(bank.id) { mutableStateOf(OrganizeGoal.entries.toSet()) }
    var running by remember(bank.id) { mutableStateOf(false) }
    var job by remember(bank.id) { mutableStateOf<Job?>(null) }
    var processed by remember(bank.id) { mutableIntStateOf(0) }
    var total by remember(bank.id) { mutableIntStateOf(bank.questions.size) }
    var plan by remember(bank.id) { mutableStateOf<BankOrganizePlan?>(null) }
    var removeDupIds by remember(bank.id) { mutableStateOf(emptySet<String>()) }
    var status by remember(bank.id) { mutableStateOf("") }
    var isError by remember(bank.id) { mutableStateOf(false) }
    var hasUndo by remember(bank.id) { mutableStateOf(BankOrganizerDrafts.hasUndoSnapshot(context, bank.id)) }
    var showApplyConfirm by remember(bank.id) { mutableStateOf(false) }
    val aiConfigured = AiEndpointPolicy.isConfigured(
        QuizRepository.aiApiBaseUrl,
        QuizRepository.aiApiKey,
        QuizRepository.aiModelName
    )
    val byId = remember(bank.questions) { bank.questions.associateBy { it.id } }

    fun startOrganize() {
        if (running || goals.isEmpty()) return
        running = true
        processed = 0
        total = bank.questions.size
        status = ""
        isError = false
        val snapshotGoals = goals.toSet()
        val endpoint = QuizRepository.aiApiBaseUrl
        val key = QuizRepository.aiApiKey
        val model = QuizRepository.aiModelName
        val timeout = QuizRepository.aiTimeoutSeconds
        val promptOverrides = PromptTemplates.overrides
        job = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    BankOrganizerEngine.organizeBank(
                        bank = bank,
                        goals = snapshotGoals,
                        apiBaseUrl = endpoint,
                        apiKey = key,
                        modelName = model,
                        timeoutSeconds = timeout,
                        promptOverrides = promptOverrides,
                        onProgress = { p, t ->
                            processed = p
                            total = t
                        }
                    )
                }
                plan = result
                removeDupIds = emptySet()
                status = result.summary
                isError = false
            } catch (_: CancellationException) {
                status = "已取消 AI 整理。"
                isError = false
            } catch (e: Exception) {
                status = e.message ?: "AI 整理失败，请检查网络或模型配置。"
                isError = true
            } finally {
                running = false
            }
        }
    }

    if (showApplyConfirm) {
        val currentPlan = plan
        if (currentPlan != null) {
            AlertDialog(
                onDismissRequest = { showApplyConfirm = false },
                title = { Text("应用 AI 整理方案？") },
                text = {
                    Text(
                        buildString {
                            append("将按所选目标（${goals.joinToString("、") { it.label }}）更新题库元数据与顺序。")
                            if (removeDupIds.isNotEmpty()) {
                                append("\n同时移除你勾选的 ${removeDupIds.size} 道重复题。")
                            }
                            append("\n原题干、选项、答案与解析不会被修改，且会自动保存一次撤销快照。")
                        }
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showApplyConfirm = false
                        val snapshot = QuizRepository.exportBankSnapshotJson(bank.id)
                        if (snapshot != null) {
                            BankOrganizerDrafts.saveUndoSnapshot(context, bank.id, snapshot)
                        }
                        val updated = BankOrganizerEngine.applyOrganizePlan(
                            bank = bank,
                            plan = currentPlan,
                            goals = goals,
                            removeDuplicateIds = removeDupIds
                        )
                        val ok = QuizRepository.applyOrganizedBank(context, updated)
                        if (ok) {
                            hasUndo = BankOrganizerDrafts.hasUndoSnapshot(context, bank.id)
                            status = "已应用整理方案（当前共 ${updated.questions.size} 题，${updated.chapters.size} 个章节）。"
                            isError = false
                            plan = null
                            removeDupIds = emptySet()
                        } else {
                            status = "应用失败，请重试。"
                            isError = true
                        }
                    }) { Text("确认应用") }
                },
                dismissButton = {
                    TextButton(onClick = { showApplyConfirm = false }) { Text("取消") }
                }
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ShirohaSpacing.Xl, vertical = ShirohaSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
    ) {
        item {
            ShirohaHeader(
                kicker = "AI Organizer",
                title = "AI 整理与排序",
                subtitle = "${bank.name} · ${bank.questions.size} 题"
            )
        }

        if (!aiConfigured) {
            item {
                GlassCard {
                    NoticeCard("尚未配置可用的 AI 接口，请先前往 AI 设置填写地址和模型。")
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = onOpenAiSettings) { Text("前往 AI 设置") }
                }
            }
        }

        item {
            GlassCard {
                Text("整理目标", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OrganizeGoal.entries.forEach { goal ->
                        val selected = goal in goals
                        StudyChoice(
                            selected = selected,
                            onClick = {
                                if (!running) {
                                    goals = if (selected && goals.size > 1) goals - goal else goals + goal
                                }
                            }
                        ) {
                            Text(goal.label)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "仅向 AI 发送精简题干与元数据，不发送图片编码；绝不改动原题干、选项与答案。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                if (running) {
                    val progress = if (total > 0) processed.toFloat() / total else 0f
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "正在整理：$processed / $total 题",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    ActionPillButton(
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        text = "取消",
                        primary = false,
                        onClick = { job?.cancel() }
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionPillButton(
                            icon = Icons.Rounded.AutoAwesome,
                            text = if (plan == null) "生成整理方案" else "重新生成",
                            primary = true,
                            enabled = aiConfigured && bank.questions.isNotEmpty(),
                            modifier = Modifier.weight(1f).height(46.dp),
                            fillWidthContent = true,
                            onClick = ::startOrganize
                        )
                        if (hasUndo) {
                            ActionPillButton(
                                icon = Icons.AutoMirrored.Rounded.Undo,
                                text = "撤销上次",
                                primary = false,
                                modifier = Modifier.height(46.dp),
                                onClick = {
                                    val snap = BankOrganizerDrafts.loadUndoSnapshot(context, bank.id)
                                    if (snap != null && QuizRepository.restoreBankSnapshotJson(context, bank.id, snap)) {
                                        BankOrganizerDrafts.clearUndoSnapshot(context, bank.id)
                                        hasUndo = false
                                        plan = null
                                        status = "已撤销上次 AI 整理，恢复至原题库顺序与章节。"
                                        isError = false
                                    } else {
                                        status = "撤销失败：未找到有效快照。"
                                        isError = true
                                    }
                                }
                            )
                        }
                    }
                }
                if (status.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    NoticeCard(status, warning = isError)
                }
            }
        }

        val currentPlan = plan
        if (currentPlan != null) {
            item {
                val chapterCounts = currentPlan.items
                    .map { it.suggestedChapter.ifBlank { "未指定章节" } }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                GlassCard {
                    Text("方案预览", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    if (OrganizeGoal.CHAPTERS in goals) {
                        Text("建议章节分布：", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            chapterCounts.take(12).forEach { (title, count) ->
                                StatusChip("$title ($count)", selected = false)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    ActionPillButton(
                        icon = Icons.Rounded.Done,
                        text = if (removeDupIds.isNotEmpty()) "应用方案（移除 ${removeDupIds.size} 题）" else "应用整理方案",
                        primary = true,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        fillWidthContent = true,
                        onClick = { showApplyConfirm = true }
                    )
                }
            }

            if (OrganizeGoal.DEDUP in goals && currentPlan.duplicateGroups.isNotEmpty()) {
                item {
                    Text(
                        "疑似重复题（默认不删除，勾选需移除项）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(currentPlan.duplicateGroups) { group ->
                    GlassCard {
                        Text(group.reason, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                        group.questionIds.forEach { qid ->
                            val q = byId[qid] ?: return@forEach
                            val checked = qid in removeDupIds
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { wantRemove ->
                                        removeDupIds = if (wantRemove) removeDupIds + qid else removeDupIds - qid
                                    }
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        q.question.replace(Regex("\\s+"), " ").take(80),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "题号 ${q.number.ifBlank { "-" }} · ${if (checked) "应用时将移除" else "保留"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "题目顺序与标签预览（前 40 题）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            val previewItems = currentPlan.items
                .let { list -> if (OrganizeGoal.REORDER in goals) list.sortedBy { it.orderIndex } else list }
                .take(40)
            items(previewItems, key = { it.questionId }) { item ->
                val q = byId[item.questionId] ?: return@items
                GlassCard(contentPadding = ShirohaSpacing.Md) {
                    Text(
                        "#${item.orderIndex} · ${q.question.replace(Regex("\\s+"), " ").take(72)}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (item.suggestedChapter.isNotBlank()) StatusChip(item.suggestedChapter, selected = true)
                        if (item.difficulty.isNotBlank()) StatusChip(item.difficulty, selected = false)
                        item.knowledgePoints.forEach { tag -> StatusChip(tag, selected = false) }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(ShirohaDimens.PageBottomPadding))
        }
    }
}
