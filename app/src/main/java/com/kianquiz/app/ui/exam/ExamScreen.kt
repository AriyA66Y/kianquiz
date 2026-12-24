package com.kianquiz.app.ui.exam

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kianquiz.app.AppContainer
import com.kianquiz.app.domain.Digits
import com.kianquiz.app.domain.ExamTimer
import com.kianquiz.app.domain.Question
import com.kianquiz.app.domain.SafeExplanation
import com.kianquiz.app.domain.StatusFilter
import com.kianquiz.app.domain.TextBlock
import com.kianquiz.app.ui.AppViewModel
import com.kianquiz.app.ui.common.EmptyState
import com.kianquiz.app.ui.common.TopicFilterList
import com.kianquiz.app.ui.common.fa
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamScreen(
    container: AppContainer,
    appVm: AppViewModel,
    activeId: String?,
    onNeedProfile: () -> Unit
) {
    val vm: ExamViewModel = viewModel(factory = ExamViewModel.factory(container))
    LaunchedEffect(activeId) { vm.setProfile(activeId) }
    val state by vm.state.collectAsStateWithLifecycle()

    if (activeId == null) {
        EmptyState("پروفایلی انتخاب نشده", "برای آزمون ابتدا یک پروفایل انتخاب کنید.", modifier = Modifier.fillMaxSize())
        return
    }

    state.message?.let { message ->
        LaunchedEffect(message) {
            delay(4000)
            vm.consumeMessage()
        }
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                Text(message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                IconButton(onClick = vm::consumeMessage) { Icon(Icons.Filled.Close, contentDescription = "بستن پیام") }
            }
        }
    }

    val review = state.review
    if (review != null) {
        ExamReviewScreen(review, onClose = vm::closeReview)
        return
    }
    val draft = state.draft
    if (draft != null) {
        BlindExamScreen(state, vm)
        return
    }
    ExamSetupScreen(state, vm)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamSetupScreen(state: ExamUiState, vm: ExamViewModel) {
    var discardOpen by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("آزمون کور", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "محدودهٔ آزمون با فیلترهای زیر تعیین می‌شود و پس از شروع ثابت می‌ماند. در حین آزمون پاسخ درست، توضیح، یادداشت و نشانه‌های دور پنهان می‌مانند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("دور موردنظر برای ثبت نتیجه", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (p in 1..state.passCount) {
                            FilterChip(selected = p == state.selectedPass, onClick = { vm.setSelectedPass(p) }, label = { Text("دور ${fa(p)}") })
                        }
                    }
                }
            }
        }
        item {
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("فیلتر محدوده", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = state.filters.search,
                        onValueChange = vm::setSearch,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("جست‌وجو") }
                    )
                    if (state.topicInfos.isNotEmpty()) {
                        TopicFilterList(
                            topics = state.topicInfos,
                            selected = state.filters.topics,
                            sortMode = state.topicSortMode,
                            onToggle = vm::toggleTopic,
                            onSortModeChange = vm::setTopicSortMode,
                            onMove = vm::moveTopic,
                            listHeight = 200.dp
                        )
                    }
                    if (state.sources.isNotEmpty()) {
                        Text("منبع", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(selected = state.filters.source == null, onClick = { vm.setSource(null) }, label = { Text("همه") })
                            state.sources.forEach { src ->
                                FilterChip(selected = state.filters.source == src, onClick = { vm.setSource(src) }, label = { Text(src) })
                            }
                        }
                    }
                    Text("وضعیت", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusFilter.entries.forEach { status ->
                            FilterChip(selected = state.filters.status == status, onClick = { vm.setStatus(status) }, label = { Text(examStatusLabel(status)) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${fa(state.scopeCount)} سوال در محدوده", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        Button(onClick = vm::start, enabled = state.scopeCount > 0) {
                            Icon(Icons.Filled.Quiz, contentDescription = null)
                            Text("  شروع آزمون")
                        }
                    }
                }
            }
        }
        state.latestResult?.let { result ->
            item {
                Card {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("آخرین نتیجه (دور ${fa(result.passNumber)})", style = MaterialTheme.typography.titleSmall)
                        if (result.invalidated) {
                            Text("این نتیجه با حذف سوالات نامعتبر شده است.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text("درست ${fa(result.correct)} • غلط ${fa(result.wrong)} • بی‌پاسخ ${fa(result.unanswered)} • از ${fa(result.total)}", style = MaterialTheme.typography.bodySmall)
                            Text("خام ${fa(result.rawPct)}٪ • نمرهٔ منفی ${fa(result.negPct)}٪ • زمان ${Digits.formatClock(result.elapsedSec * 1000)}", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = vm::openLatestReview) { Text("مرور پاسخ‌ها") }
                        }
                    }
                }
            }
        }
        if (state.bankQuestions.isEmpty()) {
            item { EmptyState("بانک خالی است", "ابتدا از بخش «بانک سوال» سوالات را ایمپورت کنید.") }
        }
    }
    if (discardOpen) {
        AlertDialog(
            onDismissRequest = { discardOpen = false },
            title = { Text("دور ریختن آزمون") },
            text = { Text("پاسخ‌های ذخیره‌شدهٔ این آزمون حذف می‌شوند. ادامه دهید؟") },
            confirmButton = { TextButton(onClick = { vm.discard(); discardOpen = false }) { Text("دور بریز") } },
            dismissButton = { TextButton(onClick = { discardOpen = false }) { Text("انصراف") } }
        )
    }
}

private fun examStatusLabel(status: StatusFilter): String = when (status) {
    StatusFilter.ALL -> "همه"
    StatusFilter.UNANSWERED -> "پاسخ‌نداده"
    StatusFilter.WRONG -> "غلط"
    StatusFilter.FLAGGED -> "نشان‌دار"
    StatusFilter.HAS_NOTE -> "یادداشت‌دار"
    StatusFilter.PREV_WEAK -> "ضعیف در دور قبل"
    StatusFilter.CORRECTION -> "دارای اصلاحیه"
}

@Composable
private fun BlindExamScreen(state: ExamUiState, vm: ExamViewModel) {
    val draft = state.draft ?: return
    var discardOpen by remember { mutableStateOf(false) }
    var restartOpen by remember { mutableStateOf(false) }
    val shown = if (state.unansweredOnly) state.draftQuestions.filter { state.selections[it.id] == null } else state.draftQuestions

    Column(Modifier.fillMaxSize()) {
        Surface(tonalElevation = 2.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        Digits.formatClock(state.remainingMs),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            state.expired -> MaterialTheme.colorScheme.error
                            state.warning -> Color(0xFFB8860B)
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    if (state.expired) Text("زمان پیشنهادی تمام شد", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    IconButton(onClick = vm::pauseOrResume) {
                        Icon(if (state.running) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (state.running) "توقف تایمر" else "ادامهٔ تایمر")
                    }
                    Box(Modifier.weight(1f))
                    Text("${fa(state.answeredCount)}/${fa(draftQuestionCount(state))} پاسخ‌داده‌شده", style = MaterialTheme.typography.labelMedium)
                }
                LinearProgressIndicator(
                    progress = { if (state.draftQuestions.isEmpty()) 0f else state.answeredCount.toFloat() / state.draftQuestions.size },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = state.unansweredOnly, onClick = vm::toggleUnansweredOnly, label = { Text("فقط بی‌پاسخ‌ها") })
                    Text("دور ${fa(draft.passNumber)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = vm::finish) { Text("پایان و تصحیح") }
            OutlinedButton(onClick = { restartOpen = true }) { Text("شروع دوباره") }
            OutlinedButton(onClick = { discardOpen = true }) { Text("دور ریختن") }
        }
        Text(
            "خروج از این صفحه آزمون را حذف نمی‌کند؛ پاسخ‌ها و تایمر ذخیره می‌شوند.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        HorizontalDivider()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(shown, key = { it.id }) { q ->
                BlindQuestionCard(
                    q = q,
                    selected = state.selections[q.id],
                    entry = state.activeEntries[q.id] ?: com.kianquiz.app.domain.PassEntry(),
                    eliminated = state.eliminations[q.id] ?: emptySet(),
                    onSelect = { idx -> vm.select(q.id, idx) },
                    onFlag = { vm.toggleFlag(q.id) },
                    onStrike = { idx -> vm.toggleElimination(q.id, idx) }
                )
            }
            if (shown.isEmpty()) item { EmptyState("همه پاسخ داده شده‌اند", "برای دیدن همهٔ سوالات، «فقط بی‌پاسخ‌ها» را خاموش کنید.") }
        }
    }

    if (discardOpen) {
        AlertDialog(
            onDismissRequest = { discardOpen = false },
            title = { Text("دور ریختن آزمون") },
            text = { Text("پاسخ‌های ذخیره‌شدهٔ این آزمون حذف می‌شوند و نتیجه‌ای ثبت نمی‌شود.") },
            confirmButton = { TextButton(onClick = { vm.discard(); discardOpen = false }) { Text("دور بریز") } },
            dismissButton = { TextButton(onClick = { discardOpen = false }) { Text("انصراف") } }
        )
    }
    if (restartOpen) {
        AlertDialog(
            onDismissRequest = { restartOpen = false },
            title = { Text("شروع دوباره") },
            text = { Text("همان محدوده با تایمر تازه و بدون پاسخ‌های قبلی آغاز می‌شود. پاسخ‌های فعلی پاک می‌شوند.") },
            confirmButton = { TextButton(onClick = { vm.restart(); restartOpen = false }) { Text("شروع دوباره") } },
            dismissButton = { TextButton(onClick = { restartOpen = false }) { Text("انصراف") } }
        )
    }
}

private fun draftQuestionCount(state: ExamUiState): Int = state.draftQuestions.size

@Composable
private fun BlindQuestionCard(
    q: Question,
    selected: Int?,
    entry: com.kianquiz.app.domain.PassEntry,
    eliminated: Set<Int>,
    onSelect: (Int) -> Unit,
    onFlag: () -> Unit,
    onStrike: (Int) -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(fa(q.displayId), modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelLarge)
                }
                if (q.source.isNotBlank()) Text(q.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.weight(1f))
                IconButton(onClick = onFlag) {
                    Icon(
                        Icons.Filled.Flag,
                        contentDescription = if (entry.flagged) "برداشتن نشانه" else "نشانه‌گذاری",
                        tint = if (entry.flagged) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(q.stem, style = MaterialTheme.typography.bodyLarge)
            q.options.forEachIndexed { index, option ->
                val isSelected = selected == index
                val struck = index in eliminated
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (struck) 0.45f else 1f)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelect(index) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(optionLetter(index), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(option, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onStrike(index) }) {
                        Icon(Icons.Filled.Block, contentDescription = if (struck) "بازگرداندن گزینه" else "حذف گزینه", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

private val OPTION_LETTERS = listOf("الف", "ب", "ج", "د", "هـ", "و", "ز", "ح", "ط", "ی", "ک", "ل")
private fun optionLetter(index: Int): String = OPTION_LETTERS.getOrNull(index) ?: fa(index + 1)

@Composable
private fun ExamReviewScreen(review: ExamReview, onClose: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("نتیجهٔ آزمون", style = MaterialTheme.typography.titleMedium)
                    if (review.invalidated) {
                        Text("این نتیجه به دلیل حذف سوالات از بانک نامعتبر شده است.", color = MaterialTheme.colorScheme.error)
                    } else {
                        Text("درست ${fa(review.correct)} • غلط ${fa(review.wrong)} • بی‌پاسخ ${fa(review.unanswered)} • از ${fa(review.total)}")
                        Text("درصد خام: ${fa(review.rawPct)}٪", style = MaterialTheme.typography.bodyMedium)
                        Text("نمرهٔ منفی: ${fa(review.negPct)}٪", style = MaterialTheme.typography.bodyMedium)
                        Text("زمان صرف‌شده: ${Digits.formatClock(review.elapsedSec * 1000)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onClose) { Text("بستن") }
                    }
                }
            }
        }
        items(review.items) { item ->
            val q = item.question
            if (q == null) {
                Card { Text("این سوال دیگر در بانک نیست.", Modifier.padding(12.dp)) }
            } else {
                Card {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(fa(q.displayId), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(q.topic, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(q.stem, style = MaterialTheme.typography.bodyMedium)
                        q.options.forEachIndexed { index, option ->
                            val isCorrect = index == q.correctIndex
                            val isSelected = item.selected == index
                            val bg = when {
                                isCorrect -> MaterialTheme.colorScheme.primaryContainer
                                isSelected -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.surface
                            }
                            Row(
                                Modifier.fillMaxWidth().background(bg, RoundedCornerShape(8.dp)).padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(optionLetter(index), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                Text(option, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                if (isSelected) Text(if (isCorrect) "انتخاب شما ✓" else "انتخاب شما", style = MaterialTheme.typography.labelSmall)
                                if (isCorrect) Text("پاسخ درست", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (SafeExplanation.isBlank(q.explanation)) {
                            Text("پاسخ تشریحی ثبت نشده است.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            SafeExplanation.parseBlocks(q.explanation).forEach { block ->
                                when (block) {
                                    is TextBlock.Paragraph -> Text(block.runs.joinToString("") { it.text }, style = MaterialTheme.typography.bodySmall)
                                    is TextBlock.ListItem -> Text(block.marker + " " + block.runs.joinToString("") { it.text }, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
