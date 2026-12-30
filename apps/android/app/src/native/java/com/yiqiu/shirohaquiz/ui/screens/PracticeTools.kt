package com.yiqiu.shirohaquiz.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.state.*
import com.yiqiu.shirohaquiz.state.QuizRepository as Quiz
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.*
import com.yiqiu.shirohaquiz.ai.ShirohaAiClient
import com.yiqiu.shirohaquiz.importer.model.Question
import kotlinx.coroutines.*

@Composable
internal fun TrackTime(timer: QuestionTime, key: String?) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(timer, key, owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> timer.focus(key)
                Lifecycle.Event.ON_PAUSE -> timer.focus(null)
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            timer.focus(null)
        }
    }
}

@Composable
internal fun StudyChoice(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) {
    StudyChoiceItem(selected = selected, onClick = onClick, leadingIcon = null, label = label)
}

@Composable
private fun StudyChoiceItem(
    selected: Boolean,
    onClick: () -> Unit,
    leadingIcon: ImageVector?,
    label: @Composable () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        leadingIcon = leadingIcon?.let { icon ->
            {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = ShirohaColors.BrandPrimarySoft,
            selectedLabelColor = MaterialTheme.colorScheme.primary,
            selectedLeadingIconColor = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
internal fun ProgressChoices(seen: Int, total: Int, analysis: () -> Unit) {
    val ratio = if (total == 0) 0f else seen.toFloat() / total
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("已练 $seen / $total · 未做 ${total - seen}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = analysis) {
            Icon(
                imageVector = Icons.Rounded.Insights,
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text("学习分析 ›")
        }
    }
    LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth(), trackColor = MaterialTheme.colorScheme.primary.copy(alpha = .12f))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val options = listOf(
            "全部" to Icons.Rounded.GridView,
            "只练未做" to Icons.Rounded.RadioButtonUnchecked,
            "只练已做" to Icons.Rounded.CheckCircle
        )
        options.forEachIndexed { index, (label, icon) ->
            StudyChoiceItem(
                selected = Quiz.progressFilter == index,
                onClick = { Quiz.progressFilter = index },
                leadingIcon = icon,
                label = { Text(label) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AskDialog(
    question: Question,
    submitted: Boolean,
    bank: String?,
    externalSessionId: String? = null,
    externalTurns: List<Pair<String, String>>? = null,
    onExternalTurnsChange: ((List<Pair<String, String>>) -> Unit)? = null,
    close: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var input by rememberSaveable(bank, question.id) { mutableStateOf("") }
    var quickPromptsHidden by rememberSaveable(bank, question.id) { mutableStateOf(false) }
    val localSessionId = remember(bank, question.id) { java.util.UUID.randomUUID().toString() }
    val sessionId = externalSessionId ?: localSessionId
    var localTurns by remember(bank, question.id) { mutableStateOf(emptyList<Pair<String, String>>()) }
    val isPersistent = externalTurns != null && onExternalTurnsChange != null
    val turns = if (isPersistent) externalTurns!! else localTurns
    val setTurns: (List<Pair<String, String>>) -> Unit = { updated ->
        if (isPersistent) onExternalTurnsChange!!.invoke(updated) else localTurns = updated
    }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    val note = Quiz.noteFor(bank, question.id) ?: StudyNote()
    val canSave = remember(bank, question.id) {
        bank != null && Quiz.banks.any { it.id == bank && it.questions.any { q -> q.id == question.id } }
    }
    val quickPrompts = remember(submitted) {
        if (submitted) listOf("解释这题", "为什么选这个答案", "拆解干扰项", "总结记忆口诀")
        else listOf("解释这题", "梳理核心考点", "对比各选项差异", "给一点解题思路")
    }
    fun submitPrompt(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isBlank() || loading) return
        quickPromptsHidden = true
        val history = turns.joinToString("\n\n") { (q, a) -> "我 · $q\nAI · $a" }
        error = null
        loading = true
        scope.launch {
            try {
                val reply = withContext(Dispatchers.IO) {
                    ShirohaAiClient.askConcept(Quiz.aiApiBaseUrl, Quiz.aiApiKey, Quiz.aiModelName,
                        Quiz.aiTimeoutSeconds, question, submitted, history, query, Quiz.askStyle, Quiz.askInstruction, Quiz.aiInstructions, sessionId)
                }
                setTurns(turns + (query to reply))
                input = ""
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                error = failure.message ?: "提问失败，请检查 AI 设置。"
            } finally { loading = false }
        }
    }
    LaunchedEffect(turns.size) {
        if (turns.isNotEmpty()) {
            withFrameNanos { }
            scroll.scrollTo(scroll.maxValue)
        }
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.82f).imePadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("问 AI", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = close) { Text("关闭") }
            }
            Text(if (submitted) "附带本题、答案和解析" else "仅附带题干和选项，优先讲解概念",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (turns.isEmpty()) {
                    Text("想了解哪个概念？", style = MaterialTheme.typography.titleMedium)
                    Text(question.question, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (isPersistent) "当前题目内关闭后保留对话，切题或退出练习后自动清除。"
                        else "关闭后对话会清除，需要的回答可先复制或保存。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                turns.forEach { (query, reply) ->
                    Surface(Modifier.align(Alignment.End), shape = MaterialTheme.shapes.large,
                        color = ShirohaColors.BrandPrimarySoft, contentColor = MaterialTheme.colorScheme.onSurface) {
                        SelectionContainer { Text(query, Modifier.padding(12.dp)) }
                    }
                    GlassCard(animated = false, contentPadding = 14.dp) {
                        Text("AI 回答", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        AnswerMarkdown(reply)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { clipboard.setText(AnnotatedString(reply)) }) { Text("复制") }
                            if (canSave && bank != null) {
                                val excerpt = "$query\n\n$reply"
                                val saved = excerpt in note.excerpts
                                TextButton(enabled = !saved, onClick = {
                                    error = if (Quiz.saveNote(bank, question.id, note.copy(excerpts = note.excerpts + excerpt)))
                                        null else "保存失败，请检查题目或存储空间。"
                                }) { Text(if (saved) "已保存到笔记" else "保存到笔记") }
                            }
                        }
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, maxLines = 3) }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (!quickPromptsHidden && turns.isEmpty() && !loading) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    quickPrompts.forEach { prompt ->
                        SuggestionChip(
                            onClick = {
                                quickPromptsHidden = true
                                submitPrompt(prompt)
                            },
                            label = { Text(prompt, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(input, { input = it }, Modifier.weight(1f),
                    placeholder = { Text(if (turns.isEmpty()) "输入问题" else "继续追问") }, enabled = !loading, maxLines = 3)
                Button(enabled = !loading && input.isNotBlank(), onClick = { submitPrompt(input) }) { Text("发送") }
            }
        }
    }
}

/**
 * Extra top spacing (dp) for the question card on tablet portrait when ink tools are hidden.
 * Restores and slightly improves the downward offset that the hidden ink toolbar used to provide,
 * keeping options in the lower-middle thumb reach zone instead of hugging the top of a tall screen.
 * Returns 0 on phones, landscape two-pane, ink-enabled mode, or unmeasured budgets.
 */
internal fun portraitOptionBreathingGapDp(
    screenWidthDp: Int,
    isLandscapeTwoPane: Boolean,
    inkVisible: Boolean,
    budgetPx: Int,
    density: Float
): Float {
    if (isLandscapeTwoPane || inkVisible || screenWidthDp < 600 || budgetPx <= 0 || density <= 0f) return 0f
    val budgetDp = budgetPx / density
    return (budgetDp * 0.12f).coerceIn(0f, 120f)
}
