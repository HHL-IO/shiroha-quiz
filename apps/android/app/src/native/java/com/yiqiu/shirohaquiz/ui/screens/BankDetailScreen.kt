package com.yiqiu.shirohaquiz.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiqiu.shirohaquiz.R
import com.yiqiu.shirohaquiz.importer.model.MultiBlankSupport
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.BankOverviewProgress
import com.yiqiu.shirohaquiz.state.BankTypeProgressItem
import com.yiqiu.shirohaquiz.state.DEFAULT_BANK_GROUP_NAME
import com.yiqiu.shirohaquiz.state.ChapterPracticeScope
import com.yiqiu.shirohaquiz.state.PracticeTypeBucket
import com.yiqiu.shirohaquiz.state.QuizRepository
import com.yiqiu.shirohaquiz.ui.components.ActionPillButton
import com.yiqiu.shirohaquiz.ui.components.AiAnalysisFillPanel
import com.yiqiu.shirohaquiz.ui.components.EmptyStateIllustration
import com.yiqiu.shirohaquiz.ui.components.GlassCard
import com.yiqiu.shirohaquiz.ui.components.MultiBlankAnswerEditor
import com.yiqiu.shirohaquiz.ui.components.NoticeCard
import com.yiqiu.shirohaquiz.ui.components.ShirohaDangerConfirmDialog
import com.yiqiu.shirohaquiz.ui.components.ShirohaHeader
import com.yiqiu.shirohaquiz.ui.components.StatusChip
import com.yiqiu.shirohaquiz.ui.components.icon
import com.yiqiu.shirohaquiz.ui.components.shirohaNoRippleClickable
import com.yiqiu.shirohaquiz.ui.theme.ShirohaColors
import com.yiqiu.shirohaquiz.ui.theme.ShirohaDimens
import com.yiqiu.shirohaquiz.ui.theme.ShirohaRadius
import com.yiqiu.shirohaquiz.ui.theme.ShirohaSpacing
import com.yiqiu.shirohaquiz.ui.components.MathText
import com.yiqiu.shirohaquiz.ui.util.bankDisplayPath

@Composable
fun BankDetailScreen(
    bankId: String?,
    onBack: () -> Unit,
    onGoPractice: (String) -> Unit,
    onStartSegmentedPractice: (String, PracticeTypeBucket?) -> Unit = { id, _ -> onGoPractice(id) },
    onGoExam: () -> Unit,
    onOpenReview: () -> Unit,
    onPracticeChapter: (ChapterPracticeScope) -> Unit,
    onOpenBatchAnalysis: () -> Unit,
    onOpenOrganizer: () -> Unit = {},
    onOpenWrongBook: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val bank = if (bankId == null) {
        QuizRepository.activeBank()
    } else {
        QuizRepository.banks.firstOrNull { it.id == bankId }
    }
    var showSlashedList by remember(bank?.id) { mutableStateOf(false) }
    var showChapters by remember(bank?.id) { mutableStateOf(false) }
    var showDeleteBankConfirm by remember(bank?.id) { mutableStateOf(false) }
    var showResetProgressConfirm by remember(bank?.id) { mutableStateOf(false) }
    var selectedOverviewTab by rememberSaveable(bank?.id) { mutableIntStateOf(0) }

    BackHandler(enabled = showSlashedList) { showSlashedList = false }

    if (showChapters && bank != null) {
        BankChapterScreen(
            bank = bank,
            onBack = { showChapters = false },
            onPractice = onPracticeChapter
        )
        return
    }

    if (showDeleteBankConfirm) {
        bank?.let { targetBank ->
            ShirohaDangerConfirmDialog(
                title = "确认删除题库？",
                message = "将删除“${targetBank.name}”，并清理这份题库关联的错题、斩题和学习记录。操作不可撤销。",
                confirmText = "确认删除",
                onDismiss = { showDeleteBankConfirm = false },
                onConfirm = {
                    QuizRepository.deleteBank(context, targetBank.id)
                    showDeleteBankConfirm = false
                    onBack()
                }
            )
        }
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ShirohaSpacing.Xl, vertical = ShirohaSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(ShirohaSpacing.Lg)
    ) {
        ShirohaHeader(
            kicker = "Bank Detail",
            title = bank?.let { bankDisplayPath(it.groupName, it.name) } ?: "题库详情",
            subtitle = "题库摘要、题型分布和快速操作。"
        )

        if (bank == null) {
            EmptyStateIllustration(
                title = "没有找到对应题库",
                message = "这通常说明题库已经被切换或删除。返回上一页重新选择一份题库即可。",
                imageRes = R.drawable.illus_empty_state_webp,
                action = {
                    Spacer(Modifier.height(12.dp))
                }
            )
            return
        }

        if (showSlashedList) {
            SlashedQuestionListCard(
                bank = bank,
                onBack = { showSlashedList = false },
                onRestore = { question -> QuizRepository.restoreSlashedQuestion(context, bank.id, question) }
            )
            return
        }

        if (showResetProgressConfirm) {
            AlertDialog(
                onDismissRequest = { showResetProgressConfirm = false },
                title = { Text("重置本库答题进度？") },
                text = { Text("将清零“${bank.name}”的累计已练进度与顺序刷题位置，不会删除错题本、收藏、笔记或历史记录。") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            QuizRepository.resetBankPracticedProgress(context, bank.id)
                            showResetProgressConfirm = false
                        }
                    ) { Text("确认重置") }
                },
                dismissButton = {
                    TextButton(onClick = { showResetProgressConfirm = false }) { Text("取消") }
                }
            )
        }

        val overview = QuizRepository.bankOverviewProgress(bank.id)
        if (overview != null) {
            BankOverviewInfoCard(
                groupName = bank.groupName.ifBlank { DEFAULT_BANK_GROUP_NAME },
                overview = overview,
                slashedCount = QuizRepository.slashedQuestionCount(bank.id),
                onOpenSlashed = { showSlashedList = true },
                onResetProgress = { showResetProgressConfirm = true },
                onStartMainPractice = { onStartSegmentedPractice(bank.id, null) },
                onOpenCustomPractice = { onGoPractice(bank.id) },
                onGoExam = onGoExam
            )

            BankTypeProgressCard(
                overview = overview,
                selectedTab = selectedOverviewTab,
                onSelectTab = { selectedOverviewTab = it },
                onSelectBucket = { bucket -> onStartSegmentedPractice(bank.id, bucket) }
            )
        }

        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "题目预览",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                ActionPillButton(
                    icon = Icons.Rounded.Edit,
                    text = "编辑题库",
                    primary = false,
                    modifier = Modifier.height(42.dp),
                    onClick = onOpenReview
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ShirohaSpacing.Xs)
            ) {
                val bankWrongCount = QuizRepository.wrongBook.count { it.bankId == bank.id }
                TextButton(onClick = { onOpenWrongBook(bank.id) }) { Text("错题($bankWrongCount)") }
                TextButton(onClick = { showChapters = true }) { Text("章节管理") }
                TextButton(onClick = onOpenBatchAnalysis) { Text("批量 AI") }
                TextButton(onClick = onOpenOrganizer) { Text("AI 整理") }
            }
            Spacer(Modifier.height(12.dp))
            NoticeCard("这里只显示前 5 题，点击「编辑题库」可查看和修改全部题目。", warning = false)
            Spacer(Modifier.height(12.dp))
            bank.questions.take(5).forEach { question ->
                QuestionPreviewBlock(
                    question = question,
                    editable = false,
                    onEdit = {}
                )
            }
        }

        if (bank.id != "demo-bank") {
            GlassCard {
                Text(
                    text = "危险操作",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(12.dp))
                NoticeCard("删除题库后，会一起清理这份原生题库关联的本地记录。")
                Spacer(Modifier.height(12.dp))
                ActionPillButton(
                    icon = Icons.Rounded.DeleteOutline,
                    text = "删除这份题库",
                    primary = false,
                    onClick = { showDeleteBankConfirm = true }
                )
            }
        }
    }
}

@Composable
private fun BankOverviewInfoCard(
    groupName: String,
    overview: BankOverviewProgress,
    slashedCount: Int,
    onOpenSlashed: () -> Unit,
    onResetProgress: () -> Unit,
    onStartMainPractice: () -> Unit,
    onOpenCustomPractice: () -> Unit,
    onGoExam: () -> Unit
) {
    val primaryCta = when {
        overview.totalCount <= 0 -> "暂无题目"
        overview.answeredCount <= 0 -> "开始答题"
        overview.answeredCount >= overview.totalCount -> "重新查看"
        else -> "继续答题"
    }
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "答题信息",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            StatusChip(
                text = overview.statusLabel,
                selected = overview.answeredCount > 0
            )
            SlashedBankChip(count = slashedCount, onClick = onOpenSlashed)
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusChip(groupName, selected = false)
            Text(
                text = "已作答 ${overview.elapsedMinutes} 分钟",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (overview.answeredCount > 0) {
                TextButton(
                    onClick = onResetProgress,
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("重置", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OverviewMetricTile(
                value = "${overview.answeredCount} / ${overview.totalCount}",
                label = "已作答",
                modifier = Modifier.weight(1f)
            )
            OverviewMetricTile(
                value = overview.overallAccuracyPercent?.let { "$it%" } ?: "—",
                label = "正确率",
                modifier = Modifier.weight(1f)
            )
            OverviewMetricTile(
                value = "${overview.progressPercent}%",
                label = "答题进度",
                highlight = overview.answeredCount > 0,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(16.dp))
        ActionPillButton(
            icon = Icons.Rounded.PlayArrow,
            text = primaryCta,
            primary = true,
            enabled = overview.totalCount > 0,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            fillWidthContent = true,
            onClick = onStartMainPractice
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ActionPillButton(
                icon = Icons.Rounded.Tune,
                text = "自定义练习",
                primary = false,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                fillWidthContent = true,
                onClick = onOpenCustomPractice
            )
            ActionPillButton(
                icon = Icons.Rounded.Timer,
                text = "模拟考试",
                primary = false,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                fillWidthContent = true,
                onClick = onGoExam
            )
        }
    }
}

@Composable
private fun OverviewMetricTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (highlight) ShirohaColors.BrandPrimarySoft else ShirohaColors.CardWhite68,
        border = BorderStroke(
            ShirohaDimens.Hairline,
            if (highlight) ShirohaColors.LineSelected else ShirohaColors.LineSoft
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BankTypeProgressCard(
    overview: BankOverviewProgress,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onSelectBucket: (PracticeTypeBucket) -> Unit
) {
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OverviewSectionTab(
                text = "答题进度",
                selected = selectedTab == 0,
                onClick = { onSelectTab(0) }
            )
            OverviewSectionTab(
                text = "正确率详情",
                selected = selectedTab == 1,
                onClick = { onSelectTab(1) }
            )
        }
        Spacer(Modifier.height(2.dp))
        HorizontalDivider(color = ShirohaColors.LineSoft)
        Spacer(Modifier.height(10.dp))

        if (overview.items.isEmpty()) {
            NoticeCard("当前题库暂无可练习题目（可能已全部斩题）。", warning = false)
            return@GlassCard
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWideTable = maxWidth >= 480.dp
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isWideTable) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "题型",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(104.dp)
                        )
                        Text(
                            text = if (selectedTab == 0) "进度" else "正确率",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (selectedTab == 0) "已作答" else "未掌握",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(58.dp)
                        )
                        Text(
                            text = "总题数",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(58.dp)
                        )
                        Text(
                            text = "操作",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(54.dp)
                        )
                    }
                    HorizontalDivider(color = ShirohaColors.LineSoft)
                }

                overview.items.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = ShirohaColors.LineSoft.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                    BankTypeProgressRow(
                        item = item,
                        showAccuracyMode = selectedTab == 1,
                        isWideTable = isWideTable,
                        onClick = { onSelectBucket(item.bucket) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewSectionTab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(ShirohaRadius.Pill))
                .background(
                    if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent
                )
        )
    }
}

@Composable
private fun BankTypeProgressRow(
    item: BankTypeProgressItem,
    showAccuracyMode: Boolean,
    isWideTable: Boolean,
    onClick: () -> Unit
) {
    val barRatio = if (showAccuracyMode) {
        (item.accuracyPercent ?: 0) / 100f
    } else {
        item.progressRatio
    }
    val percentText = if (showAccuracyMode) {
        item.accuracyPercent?.let { "$it%" } ?: "—"
    } else {
        "${item.progressPercent}%"
    }
    val barFillColor = when {
        showAccuracyMode && item.accuracyPercent != null && item.accuracyPercent!! < 60 -> ShirohaColors.StateDanger
        showAccuracyMode && item.accuracyPercent != null && item.accuracyPercent!! >= 85 -> ShirohaColors.StateSuccess
        !showAccuracyMode && item.isCompleted -> ShirohaColors.StateSuccess
        else -> MaterialTheme.colorScheme.primary
    }
    val actionLabel = when {
        item.isCompleted -> "查看"
        item.answeredCount > 0 -> "继续"
        else -> "去练"
    }

    if (isWideTable) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.width(104.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = item.bucket.icon(),
                    contentDescription = null,
                    tint = if (item.answeredCount > 0) MaterialTheme.colorScheme.primary else ShirohaColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = item.bucket.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(ShirohaRadius.Pill))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                ) {
                    if (barRatio > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(barRatio.coerceIn(0.03f, 1f))
                                .clip(RoundedCornerShape(ShirohaRadius.Pill))
                                .background(barFillColor)
                        )
                    }
                }
                Text(
                    text = percentText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(40.dp)
                )
            }
            Text(
                text = if (showAccuracyMode) item.wrongBookCount.toString() else item.answeredCount.toString(),
                style = MaterialTheme.typography.bodyLarge,
                color = if (showAccuracyMode && item.wrongBookCount > 0) ShirohaColors.StateDanger else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.width(58.dp)
            )
            Text(
                text = item.totalCount.toString(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(58.dp)
            )
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End,
                modifier = Modifier.width(54.dp)
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = item.bucket.icon(),
                    contentDescription = null,
                    tint = if (item.answeredCount > 0) MaterialTheme.colorScheme.primary else ShirohaColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = item.bucket.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (showAccuracyMode) {
                        "错题 ${item.wrongBookCount} · $percentText"
                    } else {
                        "${item.answeredCount} / ${item.totalCount} · $percentText"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(ShirohaRadius.Pill))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
            ) {
                if (barRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(barRatio.coerceIn(0.03f, 1f))
                            .clip(RoundedCornerShape(ShirohaRadius.Pill))
                            .background(barFillColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun SlashedBankChip(
    count: Int,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .height(32.dp)
            .shirohaNoRippleClickable(onClick = onClick),
        shape = RoundedCornerShape(ShirohaRadius.Pill),
        color = ShirohaColors.BrandPrimarySoft,
        border = BorderStroke(ShirohaDimens.Hairline, ShirohaColors.LineSelected)
    ) {
        Text(
            text = "斩 $count",
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SlashedQuestionListCard(
    bank: com.yiqiu.shirohaquiz.state.QuizBank,
    onBack: () -> Unit,
    onRestore: (Question) -> Unit
) {
    val slashed = QuizRepository.slashedQuestionsForBank(bank.id)
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "本库斩题本",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${bank.name} · 共 ${slashed.size} 题",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (slashed.isEmpty()) {
            NoticeCard("暂无已斩题。开启斩题功能后，练习时点击题目右上角“斩”按钮，可将一眼会的题移出后续练习。", warning = false)
        } else {
            NoticeCard("恢复后，这道题会重新进入后续练习。", warning = false)
            Spacer(Modifier.height(12.dp))
            slashed.forEach { question ->
                QuestionPreviewBlock(
                    question = question,
                    editable = false,
                    onEdit = {}
                )
                ActionPillButton(
                    icon = Icons.Rounded.Done,
                    text = "恢复本题",
                    primary = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp),
                    fillWidthContent = true,
                    onClick = { onRestore(question) }
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun QuestionPreviewBlock(
    question: Question,
    editable: Boolean,
    onEdit: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusChip(typeLabel(question.type))
        if (editable) {
            Spacer(Modifier.weight(1f))
            ActionPillButton(
                icon = Icons.Rounded.Edit,
                text = "编辑题目",
                primary = false,
                modifier = Modifier.height(38.dp),
                onClick = onEdit
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    MathText(
        text = "${question.number}. ${question.question}",
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold
    )
    if (question.options.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        com.yiqiu.shirohaquiz.ui.components.OptionPreviewList(question.options)
    }
    if (editable) {
        Spacer(Modifier.height(6.dp))
        MathText(
            text = if (MultiBlankSupport.hasStructuredAnswers(question)) {
                "答案：\n${MultiBlankSupport.expectedAnswerText(question.blankAnswers)}"
            } else {
                if (question.type == QuestionType.SHORT) {
                    "答案：\n${question.answer.joinToString("\n\n").ifBlank { "未识别" }}"
                } else {
                    "答案：${question.answer.joinToString(" / ").ifBlank { "未识别" }}"
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun QuestionEditDialog(
    question: Question,
    onDismiss: () -> Unit,
    onSave: (Question) -> Unit
) {
    var stem by remember(question.id) { mutableStateOf(question.question) }
    var editedOptions by remember(question.id) { mutableStateOf(question.options) }
    var answerText by remember(question.id) {
        mutableStateOf(question.answer.joinToString(if (question.type == QuestionType.SHORT) "\n\n" else " "))
    }
    var blankAnswerDrafts by remember(question.id) { mutableStateOf(question.blankAnswers) }
    var analysisText by remember(question.id) { mutableStateOf(question.analysis) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑题目") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "题型：${typeLabel(question.type)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = stem,
                    onValueChange = { stem = it },
                    label = { Text("题干") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
                if (question.type in listOf(QuestionType.SINGLE, QuestionType.MULTIPLE, QuestionType.JUDGE)) {
                    editedOptions.forEachIndexed { i, opt ->
                        com.yiqiu.shirohaquiz.ui.components.OptionEditor(value = opt.text, label = { Text("选项 " + opt.key) },
                            modifier = Modifier.fillMaxWidth(),
                            onValueChange = { text -> editedOptions = editedOptions.mapIndexed { j, old -> if (j == i) old.copy(text = text) else old } })
                    }
                    Row {
                        androidx.compose.material3.TextButton(enabled = editedOptions.size < 8, onClick = {
                            val key = ('A'..'H').first { ch -> editedOptions.none { it.key == ch.toString() } }
                            editedOptions = editedOptions + Option(key.toString(), "")
                        }) { Text("添加选项") }
                        androidx.compose.material3.TextButton(enabled = editedOptions.isNotEmpty(), onClick = {
                            editedOptions = editedOptions.dropLast(1)
                        }) { Text("移除末项") }
                    }
                }
                val isStructuredBlank = question.type == QuestionType.BLANK && blankAnswerDrafts.isNotEmpty()
                val detectedBlankCount = MultiBlankSupport.countExplicitBlanks(stem)
                if (isStructuredBlank) {
                    MultiBlankAnswerEditor(
                        blankAnswers = blankAnswerDrafts,
                        detectedBlankCount = detectedBlankCount,
                        onChange = { groups ->
                            blankAnswerDrafts = groups
                            answerText = MultiBlankSupport.compatibilityAnswer(groups).firstOrNull().orEmpty()
                        },
                        onDisable = {
                            answerText = MultiBlankSupport.compatibilityAnswer(blankAnswerDrafts).firstOrNull().orEmpty()
                            blankAnswerDrafts = emptyList()
                        }
                    )
                } else {
                    OutlinedTextField(
                        value = answerText,
                        onValueChange = { answerText = it },
                        label = { Text(if (question.type == QuestionType.SHORT) "参考答案" else "答案，例如 A 或 A B") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = question.type != QuestionType.SHORT,
                        minLines = if (question.type == QuestionType.SHORT) 6 else 1,
                        maxLines = if (question.type == QuestionType.SHORT) 16 else 1
                    )
                    if (question.type == QuestionType.BLANK && detectedBlankCount > 1) {
                        TextButton(
                            onClick = {
                                blankAnswerDrafts = MultiBlankSupport.initialGroups(stem, parseAnswer(answerText, QuestionType.BLANK))
                            }
                        ) { Text("启用多空答案") }
                    }
                }
                OutlinedTextField(
                    value = analysisText,
                    onValueChange = { analysisText = it },
                    label = { Text("解析") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                AiAnalysisFillPanel(
                    question = question.copy(
                        question = normalizeBankEditorMultilineText(stem),
                        options = editedOptions.filter { it.text.isNotBlank() },
                        answer = if (question.type == QuestionType.BLANK && blankAnswerDrafts.isNotEmpty()) {
                            MultiBlankSupport.compatibilityAnswer(blankAnswerDrafts)
                        } else {
                            parseAnswer(answerText, question.type)
                        },
                        blankAnswers = if (question.type == QuestionType.BLANK) blankAnswerDrafts else emptyList(),
                        analysis = normalizeBankEditorMultilineText(analysisText)
                    ),
                    currentAnalysis = analysisText,
                    onApplyAnalysis = { analysisText = it }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        question.copy(
                            question = normalizeBankEditorMultilineText(stem),
                            options = editedOptions.filter { it.text.isNotBlank() },
                            answer = if (question.type == QuestionType.BLANK && blankAnswerDrafts.isNotEmpty()) {
                                MultiBlankSupport.compatibilityAnswer(blankAnswerDrafts)
                            } else {
                                parseAnswer(answerText, question.type)
                            },
                            blankAnswers = if (question.type == QuestionType.BLANK) blankAnswerDrafts else emptyList(),
                            analysis = normalizeBankEditorMultilineText(analysisText)
                        )
                    )
                }
            ) { Text("保存修改") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

private fun parseAnswer(raw: String, type: QuestionType): List<String> {
    val clean = if (type == QuestionType.SHORT) normalizeBankEditorMultilineText(raw) else raw.trim()
    if (clean.isBlank()) return emptyList()
    if (type == QuestionType.BLANK || type == QuestionType.SHORT) return listOf(clean)
    return clean.split(Regex("[\\s,，、/]+"))
        .map { it.trim().uppercase() }
        .filter { it.isNotBlank() }
        .distinct()
}

private fun normalizeBankEditorMultilineText(value: String): String {
    val normalized = value.replace("\r\n", "\n").replace('\r', '\n')
    if ('\n' !in normalized && '\t' !in normalized && "```" !in normalized) return normalized.trim()
    val rows = normalized.split('\n').toMutableList()
    while (rows.isNotEmpty() && rows.first().isBlank()) rows.removeAt(0)
    while (rows.isNotEmpty() && rows.last().isBlank()) rows.removeAt(rows.lastIndex)
    return rows.joinToString("\n")
}

private fun typeLabel(type: QuestionType): String = when (type) {
    QuestionType.SINGLE -> "单选题"
    QuestionType.MULTIPLE -> "多选题"
    QuestionType.JUDGE -> "判断题"
    QuestionType.CLOZE -> "完形填空"
    QuestionType.BLANK -> "填空题"
    QuestionType.SHORT -> "简答题"
}
