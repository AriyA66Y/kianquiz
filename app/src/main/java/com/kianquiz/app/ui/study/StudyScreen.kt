package com.kianquiz.app.ui.study

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Note
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kianquiz.app.AppContainer
import com.kianquiz.app.domain.EffectiveStatus
import com.kianquiz.app.domain.PassEntry
import com.kianquiz.app.domain.Question
import com.kianquiz.app.domain.SafeExplanation
import com.kianquiz.app.domain.SortMode
import com.kianquiz.app.domain.StatusFilter
import com.kianquiz.app.domain.StudyHeaderMode
import com.kianquiz.app.domain.TopicSortMode
import com.kianquiz.app.domain.effectiveStatus
import com.kianquiz.app.domain.isAnswered
import com.kianquiz.app.ui.AppViewModel
import com.kianquiz.app.ui.common.EmptyState
import com.kianquiz.app.ui.common.CorrectionNoteCard
import com.kianquiz.app.ui.common.ExplanationSections
import com.kianquiz.app.ui.common.OptionChip
import com.kianquiz.app.ui.common.OptionRow
import com.kianquiz.app.ui.common.OptionStatus
import com.kianquiz.app.ui.common.TopicFilterList
import com.kianquiz.app.ui.common.fa
import com.kianquiz.app.ui.print.PrintQuestion
import com.kianquiz.app.ui.print.PrintSnapshot
import com.kianquiz.app.ui.print.printQuiz
import com.kianquiz.app.ui.theme.KianQuizType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

private val OPTION_LETTERS = listOf("الف", "ب", "ج", "د", "هـ", "و", "ز", "ح", "ط", "ی", "ک", "ل")

private fun optionLetter(index: Int): String = OPTION_LETTERS.getOrNull(index) ?: fa(index + 1)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudyScreen(
    container: AppContainer,
    appVm: AppViewModel,
    activeId: String?,
    onNeedProfile: () -> Unit
) {
    val vm: StudyViewModel = viewModel(factory = StudyViewModel.factory(container))
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(activeId) { vm.setProfile(activeId) }
    val state by vm.state.collectAsStateWithLifecycle()

    if (activeId == null) {
        EmptyState("پروفایلی انتخاب نشده", "برای مطالعه ابتدا یک پروفایل بسازید یا انتخاب کنید.", modifier = Modifier.fillMaxSize())
        return
    }
    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    var filterOpen by remember { mutableStateOf(false) }
    var resetConfirm by remember { mutableStateOf(false) }
    var removePassConfirm by remember { mutableStateOf<Int?>(null) }
    var printOpen by remember { mutableStateOf(false) }
    var statsOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val headerMode = state.studyHeaderMode
    var autoHeaderVisible by remember { mutableStateOf(false) }
    var manualHeaderOpen by remember { mutableStateOf(false) }
    val headerOverlayVisible = when (headerMode) {
        StudyHeaderMode.SCROLL_UP -> autoHeaderVisible
        StudyHeaderMode.MANUAL -> manualHeaderOpen
        StudyHeaderMode.OFF -> false
    }
    LaunchedEffect(headerMode) {
        autoHeaderVisible = false
        manualHeaderOpen = false
    }

    LaunchedEffect(state.highlightId, state.pageItems) {
        val id = state.highlightId ?: return@LaunchedEffect
        val index = state.pageItems.indexOfFirst { it.id == id }
        if (index >= 0) listState.animateScrollToItem(index + 1)
        delay(1800)
        vm.clearHighlight()
    }

    // Restore the remembered scroll anchor once after reopening the app.
    LaunchedEffect(state.scrollRestore?.requestId) {
        val request = state.scrollRestore ?: return@LaunchedEffect
        val index = state.pageItems.indexOfFirst { it.id == request.anchorQuestionId }
        if (index >= 0) listState.scrollToItem(index + 1, request.offset)
        vm.consumeScrollRestore()
    }

    // Remember the first visible question + offset while scrolling (debounced).
    LaunchedEffect(listState, state.profileId) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collectLatest { (index, offset) ->
                delay(350)
                vm.saveScrollPosition(index, offset)
            }
    }

    // Automatic mode: reveal the header only after a meaningful upward scroll (~120dp) and
    // hide it again after scrolling down (~60dp). Tiny scroll movements do not trigger it.
    val density = LocalDensity.current
    LaunchedEffect(listState, headerMode, density) {
        if (headerMode != StudyHeaderMode.SCROLL_UP) return@LaunchedEffect
        val showThreshold = with(density) { 120.dp.toPx() }
        val hideThreshold = with(density) { 60.dp.toPx() }
        val itemStep = with(density) { 480.dp.toPx() }
        var prevVirtual = listState.firstVisibleItemIndex * itemStep + listState.firstVisibleItemScrollOffset
        var accumulated = 0f
        snapshotFlow {
            Triple(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, listState.isScrollInProgress)
        }.collect { (index, offset, scrolling) ->
            val virtual = index * itemStep + offset
            val delta = prevVirtual - virtual
            prevVirtual = virtual
            if (index == 0) {
                autoHeaderVisible = false
                accumulated = 0f
            } else if (scrolling) {
                if (delta > 0f) {
                    accumulated = accumulated.coerceAtLeast(0f) + delta
                    if (accumulated >= showThreshold) autoHeaderVisible = true
                } else if (delta < 0f) {
                    accumulated = accumulated.coerceAtMost(0f) + delta
                    if (accumulated <= -hideThreshold) autoHeaderVisible = false
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            item(key = "study-header") {
                StudyHeaderPanel(
                    state = state,
                    vm = vm,
                    statsOpen = statsOpen,
                    onToggleStats = { statsOpen = !statsOpen },
                    onOpenFilters = { filterOpen = true },
                    onOpenPrint = { printOpen = true },
                    onResetRequest = { resetConfirm = true },
                    onRemovePassRequest = { pass -> removePassConfirm = pass }
                )
            }

        when {
            state.noBank -> item { EmptyState("بانک خالی است", "از بخش «بانک سوال» یک فایل JSON ایمپورت کنید.") }
            state.noMatch -> item { EmptyState("سوالی مطابق فیلترها نیست", "فیلترها یا جست‌وجو را تغییر دهید.") }
            else -> items(state.pageItems, key = { it.id }) { q ->
                Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    QuestionCard(
                        question = q,
                        state = state,
                        highlighted = q.id == state.highlightId,
                        onAnswer = { index -> vm.answer(q, index) },
                        onFlag = { vm.toggleFlag(q) },
                        onStrike = { index -> vm.toggleElimination(q, index) },
                        onNoteChange = { text -> vm.updateNote(q.id, text) }
                    )
                }
            }
        }
        }

        AnimatedVisibility(
            visible = headerOverlayVisible,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    if (headerMode == StudyHeaderMode.MANUAL) {
                        Spacer(Modifier.fillMaxWidth().height(44.dp))
                    }
                    StudyHeaderPanel(
                        state = state,
                        vm = vm,
                        statsOpen = statsOpen,
                        onToggleStats = { statsOpen = !statsOpen },
                        onOpenFilters = { filterOpen = true },
                        onOpenPrint = { printOpen = true },
                        onResetRequest = { resetConfirm = true },
                        onRemovePassRequest = { pass -> removePassConfirm = pass }
                    )
                }
            }
        }

        if (headerMode == StudyHeaderMode.MANUAL) {
            Surface(
                onClick = { manualHeaderOpen = !manualHeaderOpen },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer,
                tonalElevation = 2.dp,
                shadowElevation = 3.dp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        if (manualHeaderOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        if (manualHeaderOpen) "بستن سربرگ" else "باز کردن سربرگ",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        state.message?.let { message ->
            LaunchedEffect(message) {
                delay(4200)
                vm.consumeMessage()
            }
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.consumeMessage() }) { Icon(Icons.Filled.Close, contentDescription = "بستن پیام") }
                }
            }
        }
    }

    if (filterOpen) {
        FilterDialog(
            state = state,
            onDismiss = { filterOpen = false },
            onToggleTopic = vm::toggleTopic,
            onSortMode = vm::setTopicSortMode,
            onMoveTopic = vm::moveTopic,
            onSource = vm::setSource,
            onStatus = vm::setStatus,
            onClear = vm::clearFilters
        )
    }

    if (resetConfirm) {
        AlertDialog(
            onDismissRequest = { resetConfirm = false },
            title = { Text("بازنشانی دور ${fa(state.activePass)}") },
            text = { Text("پاسخ‌ها و نشانه‌های این دور پاک می‌شوند. یادداشت‌ها، گزینه‌های حذف‌شده و دورهای دیگر دست‌نخورده می‌مانند.") },
            confirmButton = { TextButton(onClick = { vm.resetActivePass(); resetConfirm = false }) { Text("بازنشانی") } },
            dismissButton = { TextButton(onClick = { resetConfirm = false }) { Text("انصراف") } }
        )
    }

    if (printOpen) {
        PrintDialog(
            state = state,
            onDismiss = { printOpen = false },
            onPrint = { scope, key, explanations, corrections, notes ->
                val source = if (scope == 0) state.pageItems else state.visible
                val snapshot = PrintSnapshot(
                    title = "کیان‌کوییز",
                    subtitle = buildString {
                        append("دور ${fa(state.activePass)} از ${fa(state.passCount)}")
                        append(" • ")
                        append(if (scope == 0) "صفحهٔ جاری (${fa(state.rangeStart)}–${fa(state.rangeEnd)})" else "همهٔ ${fa(source.size)} سوال فیلترشده")
                    },
                    questions = source.map { q ->
                        val e = state.activeEntries[q.id] ?: PassEntry()
                        PrintQuestion(
                            displayId = q.displayId, topic = q.topic, source = q.source, stem = q.stem,
                            options = q.options, correctIndex = q.correctIndex, explanation = q.explanation,
                            correctionNote = q.correctionNote,
                            note = state.noteDrafts[q.id] ?: state.notes[q.id] ?: "",
                            selected = e.selected
                        )
                    },
                    includeAnswerKey = key,
                    includeExplanations = explanations,
                    includeCorrections = corrections,
                    includeNotes = notes
                )
                printQuiz(context, "KianQuiz-${state.activePass}", snapshot)
                printOpen = false
            }
        )
    }

    removePassConfirm?.let { pass ->
        AlertDialog(
            onDismissRequest = { removePassConfirm = null },
            title = { Text("حذف دور ${fa(pass)}") },
            text = { Text("در این دور پاسخ‌هایی ثبت شده است. با حذف دور ${fa(pass)} همهٔ پاسخ‌ها و نشانه‌های آن پاک می‌شوند.") },
            confirmButton = { TextButton(onClick = { vm.removeLastPassConfirmed(); removePassConfirm = null }) { Text("حذف دور") } },
            dismissButton = { TextButton(onClick = { removePassConfirm = null }) { Text("انصراف") } }
        )
    }
}

private fun sortLabel(mode: SortMode): String = when (mode) {
    SortMode.ORIGINAL -> "ترتیب اصلی"
    SortMode.SHUFFLE -> "تصادفی"
    SortMode.SMART -> "هوشمند"
}

@Composable
private fun PassSelector(
    passCount: Int,
    activePass: Int,
    onSelect: (Int) -> Unit,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
    onReset: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("دور:", style = MaterialTheme.typography.labelMedium)
        for (p in 1..passCount) {
            FilterChip(selected = p == activePass, onClick = { onSelect(p) }, label = { Text(fa(p)) })
        }
        IconButton(onClick = onAdd, enabled = passCount < 15) { Text("+", style = MaterialTheme.typography.titleLarge) }
        IconButton(onClick = onRemove, enabled = passCount > 1) { Text("−", style = MaterialTheme.typography.titleLarge) }
        TextButton(onClick = onReset) { Text("بازنشانی دور") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterDialog(
    state: StudyUiState,
    onDismiss: () -> Unit,
    onToggleTopic: (String) -> Unit,
    onSortMode: (TopicSortMode) -> Unit,
    onMoveTopic: (String, Int) -> Unit,
    onSource: (String?) -> Unit,
    onStatus: (StatusFilter) -> Unit,
    onClear: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("فیلترها") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TopicFilterList(
                    topics = state.topicInfos,
                    selected = state.filters.topics,
                    sortMode = state.topicSortMode,
                    onToggle = onToggleTopic,
                    onSortModeChange = onSortMode,
                    onMove = onMoveTopic,
                    listHeight = 200.dp
                )
                Text("منبع", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = state.filters.source == null, onClick = { onSource(null) }, label = { Text("همه") })
                    state.sources.forEach { src ->
                        FilterChip(selected = state.filters.source == src, onClick = { onSource(src) }, label = { Text(src) })
                    }
                }
                Text("وضعیت", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusFilter.entries.forEach { status ->
                        FilterChip(selected = state.filters.status == status, onClick = { onStatus(status) }, label = { Text(statusLabel(status)) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("اعمال") } },
        dismissButton = { TextButton(onClick = { onClear(); onDismiss() }) { Text("پاک کردن فیلترها") } }
    )
}

private fun statusLabel(status: StatusFilter): String = when (status) {
    StatusFilter.ALL -> "همه"
    StatusFilter.UNANSWERED -> "پاسخ‌نداده"
    StatusFilter.WRONG -> "غلط"
    StatusFilter.FLAGGED -> "نشان‌دار"
    StatusFilter.HAS_NOTE -> "یادداشت‌دار"
    StatusFilter.PREV_WEAK -> "ضعیف در دور قبل"
    StatusFilter.CORRECTION -> "دارای اصلاحیه"
}

@Composable
private fun QuestionCard(
    question: Question,
    state: StudyUiState,
    highlighted: Boolean,
    onAnswer: (Int) -> Unit,
    onFlag: () -> Unit,
    onStrike: (Int) -> Unit,
    onNoteChange: (String) -> Unit
) {
    val entry = state.activeEntries[question.id] ?: PassEntry()
    val answered = entry.isAnswered()
    val eliminated = state.eliminations[question.id] ?: emptySet()
    val note = state.noteDrafts[question.id] ?: state.notes[question.id] ?: ""
    var noteOpen by remember(question.id) { mutableStateOf(note.isNotEmpty()) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (highlighted) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(fa(question.displayId), modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelLarge)
                }
                if (question.topic.isNotBlank()) Text(question.topic, style = MaterialTheme.typography.labelMedium)
                if (question.source.isNotBlank()) Text("• ${question.source}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.weight(1f))
                PassBadges(state = state, questionId = question.id)
                IconButton(onClick = onFlag) {
                    Icon(
                        Icons.Filled.Flag,
                        contentDescription = if (entry.flagged) "برداشتن نشانه" else "نشانه‌گذاری",
                        tint = if (entry.flagged) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { noteOpen = !noteOpen }) {
                    Icon(Icons.AutoMirrored.Filled.Note, contentDescription = if (noteOpen) "بستن یادداشت" else "یادداشت شخصی")
                }
            }

            Text(question.stem, style = KianQuizType.question)

            question.options.forEachIndexed { index, option ->
                val isSelected = entry.selected == index
                val isCorrect = index == question.correctIndex
                val struck = index in eliminated
                val status = when {
                    answered && isCorrect -> OptionStatus.CORRECT
                    answered && isSelected && !isCorrect -> OptionStatus.WRONG
                    isSelected -> OptionStatus.SELECTED
                    else -> OptionStatus.IDLE
                }
                OptionRow(
                    letter = optionLetter(index),
                    text = option,
                    status = status,
                    struck = struck,
                    onClick = { onAnswer(index) },
                    onStrike = { onStrike(index) },
                    strikeDescription = if (struck) "بازگرداندن گزینه ${optionLetter(index)}" else "حذف گزینه ${optionLetter(index)}",
                    chip = when {
                        !answered -> null
                        isCorrect -> { { OptionChip("پاسخ درست", positive = true) } }
                        isSelected -> { { OptionChip("انتخاب شما", positive = false) } }
                        else -> null
                    }
                )
            }

            if (answered) {
                if (SafeExplanation.isBlank(question.explanation)) {
                    Text("پاسخ تشریحی ثبت نشده است.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    ExplanationSections(question.explanation)
                }
                if (question.correctionNote.isNotBlank()) {
                    CorrectionNoteCard(SafeExplanation.plainText(question.correctionNote))
                }
            }

            if (noteOpen) {
                OutlinedTextField(
                    value = note,
                    onValueChange = onNoteChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("یادداشت شخصی") },
                    minLines = 1,
                    maxLines = 5
                )
            }
        }
    }
}

@Composable
private fun PassBadges(state: StudyUiState, questionId: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (p in 1..state.passCount) {
            val e = state.entriesByPass[p]?.get(questionId) ?: PassEntry()
            val eff = e.effectiveStatus()
            val color = when (eff) {
                EffectiveStatus.WRONG -> MaterialTheme.colorScheme.error
                EffectiveStatus.FLAG -> Color(0xFFB8860B)
                EffectiveStatus.CORRECT -> Color(0xFF2E7D32)
                EffectiveStatus.UNSET -> MaterialTheme.colorScheme.outlineVariant
            }
            val label = buildString {
                append("دور ${fa(p)}: ")
                append(
                    when {
                        e.status == com.kianquiz.app.domain.PassStatus.WRONG && e.flagged -> "غلط و نشان‌دار"
                        e.status == com.kianquiz.app.domain.PassStatus.CORRECT && e.flagged -> "صحیح و نشان‌دار"
                        e.status == com.kianquiz.app.domain.PassStatus.WRONG -> "غلط"
                        e.status == com.kianquiz.app.domain.PassStatus.CORRECT -> "صحیح"
                        e.flagged -> "نشان‌دار"
                        else -> "بی‌پاسخ"
                    }
                )
            }
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(color, CircleShape)
                    .semantics { contentDescription = label }
            )
        }
    }
}


@Composable
private fun PrintDialog(
    state: StudyUiState,
    onDismiss: () -> Unit,
    onPrint: (scope: Int, answerKey: Boolean, explanations: Boolean, corrections: Boolean, notes: Boolean) -> Unit
) {
    var scope by remember { mutableStateOf(0) }
    var answerKey by remember { mutableStateOf(true) }
    var explanations by remember { mutableStateOf(true) }
    var corrections by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf(false) }
    var notesConfirm by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("چاپ / ذخیرهٔ PDF (A4)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("محدوده", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = scope == 0, onClick = { scope = 0 }, label = { Text("صفحهٔ جاری") })
                    FilterChip(selected = scope == 1, onClick = { scope = 1 }, label = { Text("همهٔ فیلترشده") })
                }
                Text("محتوا", style = MaterialTheme.typography.labelMedium)
                CheckRow("پاسخ صحیح", answerKey) { answerKey = it }
                CheckRow("توضیحات", explanations) { explanations = it }
                CheckRow("اصلاحیه", corrections) { corrections = it }
                CheckRow("یادداشت‌های شخصی", notes) { notes = it }
                if (notes) {
                    Text("یادداشت‌های شخصی در فایل چاپ‌شده درج می‌شوند.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (notes) notesConfirm = true
                else onPrint(scope, answerKey, explanations, corrections, false)
            }) { Text("چاپ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )

    if (notesConfirm) {
        AlertDialog(
            onDismissRequest = { notesConfirm = false },
            title = { Text("درج یادداشت‌های شخصی") },
            text = { Text("یادداشت‌های شخصی شما در خروجی چاپ دیده می‌شوند. مطمئن هستید؟") },
            confirmButton = { TextButton(onClick = { notesConfirm = false; onPrint(scope, answerKey, explanations, corrections, true) }) { Text("بله، چاپ کن") } },
            dismissButton = { TextButton(onClick = { notesConfirm = false }) { Text("انصراف") } }
        )
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudyHeaderPanel(
    state: StudyUiState,
    vm: StudyViewModel,
    statsOpen: Boolean,
    onToggleStats: () -> Unit,
    onOpenFilters: () -> Unit,
    onOpenPrint: () -> Unit,
    onResetRequest: () -> Unit,
    onRemovePassRequest: (Int) -> Unit
) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PassSelector(
                passCount = state.passCount,
                activePass = state.activePass,
                onSelect = vm::switchPass,
                onAdd = vm::addPass,
                onRemove = { vm.removeLastPass { pass -> onRemovePassRequest(pass) } },
                onReset = onResetRequest
            )
            LinearProgressIndicator(
                progress = { if (state.questions.isEmpty()) 0f else state.answeredInPass.toFloat() / state.questions.size },
                modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "پاسخ‌داده‌شده در دور ${fa(state.activePass)}: ${fa(state.answeredInPass)} از ${fa(state.questions.size)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onToggleStats) { Text(if (statsOpen) "بستن آمار" else "آمار مباحث") }
            }
            if (statsOpen) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.topicStats.forEach { (topic, stat) ->
                        AssistChip(
                            onClick = { vm.toggleTopic(topic) },
                            label = { Text("$topic: ${fa(stat.correct)}/${fa(stat.total)}", maxLines = 1) }
                        )
                    }
                    if (state.topicStats.isEmpty()) Text("مبحثی ثبت نشده است.", style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.filters.search,
                    onValueChange = vm::setSearch,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("جست‌وجو…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    keyboardOptions = KeyboardOptions.Default
                )
                IconButton(onClick = onOpenFilters) {
                    Icon(Icons.Filled.FilterList, contentDescription = "فیلترها")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SortMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.sortMode == mode,
                        onClick = { vm.setSortMode(mode) },
                        label = { Text(sortLabel(mode)) }
                    )
                }
                TextButton(onClick = vm::resumeLast, enabled = state.lastQuestionId != null) {
                    Icon(Icons.Filled.Restore, contentDescription = null)
                    Text(" ادامه")
                }
            }
            if (state.resumeRemoved) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "سوال قبلی دیگر در بانک نیست.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = vm::dismissResumeRemoved) { Text("باشه") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "نمایش ${fa(state.rangeStart)}–${fa(state.rangeEnd)} از ${fa(state.matchingCount)} مورد",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { vm.setPage(state.page - 1) }, enabled = state.page > 1) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "صفحهٔ قبل")
                }
                Text("${fa(state.page)}/${fa(state.pageCount)}", style = MaterialTheme.typography.labelSmall)
                IconButton(onClick = { vm.setPage(state.page + 1) }, enabled = state.page < state.pageCount) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "صفحهٔ بعد")
                }
                IconButton(onClick = onOpenPrint, enabled = state.questions.isNotEmpty()) {
                    Icon(Icons.Filled.Print, contentDescription = "چاپ")
                }
            }
            HorizontalDivider()
        }
}
