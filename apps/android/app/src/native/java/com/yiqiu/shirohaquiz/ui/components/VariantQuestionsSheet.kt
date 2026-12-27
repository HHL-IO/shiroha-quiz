package com.yiqiu.shirohaquiz.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.ai.AiEndpointPolicy
import com.yiqiu.shirohaquiz.ai.PromptTemplates
import com.yiqiu.shirohaquiz.ai.variant.VariantQuestionGenerator
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.DEFAULT_BANK_GROUP_NAME
import com.yiqiu.shirohaquiz.state.PracticeQuestionSource
import com.yiqiu.shirohaquiz.state.QuizRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VariantQuestionsSheet(
    sourceQuestions: List<Question>,
    targetBankId: String?,
    topicLabel: String,
    onStartPractice: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var variants by remember { mutableStateOf<List<Question>>(emptyList()) }
    var savedCount by remember { mutableStateOf<Int?>(null) }
    var revealedIds by remember { mutableStateOf(emptySet<String>()) }
    val aiConfigured = AiEndpointPolicy.isConfigured(
        QuizRepository.aiApiBaseUrl,
        QuizRepository.aiApiKey,
        QuizRepository.aiModelName
    )

    fun generate() {
        if (!aiConfigured) {
            error = "请先在「我的 → AI 设置」中配置可用的 API 地址与模型。"
            return
        }
        loading = true
        error = null
        savedCount = null
        revealedIds = emptySet()
        val endpoint = QuizRepository.aiApiBaseUrl
        val key = QuizRepository.aiApiKey
        val model = QuizRepository.aiModelName
        val timeout = QuizRepository.aiTimeoutSeconds
        val overrides = PromptTemplates.overrides
        scope.launch {
            try {
                variants = withContext(Dispatchers.IO) {
                    VariantQuestionGenerator.generateVariants(
                        sourceQuestions = sourceQuestions,
                        topicHint = topicLabel,
                        count = 3,
                        apiBaseUrl = endpoint,
                        apiKey = key,
                        modelName = model,
                        timeoutSeconds = timeout,
                        promptOverrides = overrides
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                error = e.message ?: "生成变式题失败，请重试。"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(sourceQuestions, topicLabel) {
        if (variants.isEmpty() && !loading) generate()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AI 举一反三", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                TextButton(enabled = !loading, onClick = ::generate) { Text("换一批") }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
            Text(
                text = "围绕「$topicLabel」核心考点生成 3 道换角度变式题",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("AI 正在出题中，请稍候…", style = MaterialTheme.typography.bodySmall)
            }
            error?.let { NoticeCard(it, warning = true) }
            savedCount?.let { count ->
                NoticeCard("已将 $count 道变式题收入题库（标记为 AI变式题）。", warning = false)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                variants.forEachIndexed { idx, q ->
                    val revealed = q.id in revealedIds
                    GlassCard(animated = false, contentPadding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusChip("变式 ${idx + 1}", selected = true)
                            StatusChip(
                                when (q.type) {
                                    QuestionType.MULTIPLE -> "多选"
                                    QuestionType.JUDGE -> "判断"
                                    else -> "单选"
                                },
                                selected = false
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                revealedIds = if (revealed) revealedIds - q.id else revealedIds + q.id
                            }) {
                                Text(if (revealed) "隐藏答案" else "看答案")
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(q.question, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(6.dp))
                        q.options.forEach { opt ->
                            Text(
                                "${opt.key}. ${opt.text}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (revealed) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "答案：${q.answer.joinToString(" / ")}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (q.analysis.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    q.analysis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (variants.isNotEmpty()) {
                Text(
                    "「立刻刷」为独立加练：当前练习进度会自动暂存，练完可一键返回原练习。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (targetBankId != null) {
                        ActionPillButton(
                            icon = Icons.Rounded.Add,
                            text = if (savedCount != null) "已收入题库" else "收入题库",
                            primary = false,
                            enabled = savedCount == null,
                            modifier = Modifier.weight(1f).height(46.dp),
                            fillWidthContent = true,
                            onClick = {
                                val added = QuizRepository.appendQuestionsToBank(context, targetBankId, variants)
                                savedCount = added
                            }
                        )
                    }
                    ActionPillButton(
                        icon = Icons.Rounded.PlayArrow,
                        text = "立刻刷这 ${variants.size} 题",
                        primary = true,
                        modifier = Modifier.weight(1.2f).height(46.dp),
                        fillWidthContent = true,
                        onClick = {
                            val bank = targetBankId?.let { id -> QuizRepository.banks.firstOrNull { it.id == id } }
                            val sources = variants.map { q ->
                                PracticeQuestionSource(
                                    bankId = bank?.id.orEmpty(),
                                    bankName = bank?.name ?: "AI 变式题",
                                    groupName = bank?.groupName ?: DEFAULT_BANK_GROUP_NAME,
                                    question = q
                                )
                            }
                            val started = QuizRepository.startVariantSubPractice(
                                sources = sources,
                                sourceLabel = "举一反三：$topicLabel"
                            )
                            onDismiss()
                            if (started) onStartPractice()
                        }
                    )
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
