package com.kianquiz.app.ui.exam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kianquiz.app.AppContainer
import com.kianquiz.app.data.local.ExamDraftEntity
import com.kianquiz.app.data.local.ExamResultEntity
import com.kianquiz.app.data.repository.FinishExamOutcome
import com.kianquiz.app.data.repository.StartExamOutcome
import com.kianquiz.app.data.repository.TopicPreferences
import com.kianquiz.app.data.repository.toDomain
import com.kianquiz.app.data.repository.toTopicInfos
import com.kianquiz.app.domain.ExamScoring
import com.kianquiz.app.domain.ExamTimer
import com.kianquiz.app.domain.FilterContext
import com.kianquiz.app.domain.FilterCriteria
import com.kianquiz.app.domain.PassEntry
import com.kianquiz.app.domain.Question
import com.kianquiz.app.domain.SafeExplanation
import com.kianquiz.app.domain.SortMode
import com.kianquiz.app.domain.StatusFilter
import com.kianquiz.app.domain.StudyOrdering
import com.kianquiz.app.domain.TopicInfo
import com.kianquiz.app.domain.TopicOrdering
import com.kianquiz.app.domain.TopicSortMode
import com.kianquiz.app.domain.isAnswered
import com.kianquiz.app.domain.QuestionFilter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

data class ExamReviewItem(val question: Question?, val selected: Int?)

data class ExamReview(
    val total: Int,
    val correct: Int,
    val wrong: Int,
    val unanswered: Int,
    val rawPct: String,
    val negPct: String,
    val elapsedSec: Long,
    val items: List<ExamReviewItem>,
    val invalidated: Boolean = false
)

data class ExamUiState(
    val profileId: String? = null,
    val draft: ExamDraftEntity? = null,
    val draftQuestions: List<Question> = emptyList(),
    val selections: Map<String, Int> = emptyMap(),
    val remainingMs: Long = 0,
    val elapsedMs: Long = 0,
    val running: Boolean = false,
    val bankQuestions: List<Question> = emptyList(),
    val filters: FilterCriteria = FilterCriteria(),
    val topicInfos: List<TopicInfo> = emptyList(),
    val topicSortMode: TopicSortMode = TopicSortMode.AUTO,
    val sources: List<String> = emptyList(),
    val passCount: Int = 3,
    val activePass: Int = 1,
    val selectedPass: Int = 1,
    val activeEntries: Map<String, PassEntry> = emptyMap(),
    val eliminations: Map<String, Set<Int>> = emptyMap(),
    val scopeCount: Int = 0,
    val unansweredOnly: Boolean = false,
    val latestResult: ExamResultEntity? = null,
    val review: ExamReview? = null,
    val message: String? = null
) {
    val blind: Boolean get() = draft != null
    val answeredCount: Int get() = selections.size
    val expired: Boolean get() = blind && remainingMs <= 0
    val warning: Boolean get() = blind && remainingMs in 1..ExamTimer.warnThresholdMs(draft?.durationSec?.times(1000) ?: 0)
}

class ExamViewModel(private val container: AppContainer) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }
    private val profileIdFlow = MutableStateFlow<String?>(null)
    private val filters = MutableStateFlow(FilterCriteria())
    private val selectedPass = MutableStateFlow<Int?>(null)
    private val unansweredOnly = MutableStateFlow(false)
    private val review = MutableStateFlow<ExamReview?>(null)
    private val message = MutableStateFlow<String?>(null)
    private val tick = MutableStateFlow(0L)
    private val output = MutableStateFlow(ExamUiState())
    private val topicOrderMutex = Mutex()

    init {
        viewModelScope.launch {
            while (true) {
                delay(1000)
                tick.value = tick.value + 1
            }
        }
        viewModelScope.launch {
            combine(profileIdFlow, filters, selectedPass, unansweredOnly, review) { pid, f, pass, unans, rev ->
                Quint(pid, f, pass, unans, rev)
            }.let { base ->
                combine(base, tick, message) { b, _, msg -> Sext(b, msg) }
            }.collect { sext ->
                // Expiry notice once per attempt.
                val built = buildState(sext.b.profileId, sext.b.filters, sext.b.pass, sext.b.unansweredOnly, sext.b.review, sext.message)
                output.value = built
                val draft = built.draft
                if (draft != null && draft.running && built.remainingMs <= 0 && draft.pendingExpiryNotice) {
                    message.value = "زمان پیشنهادی آزمون تمام شد؛ همچنان می‌توانید با آرامش ادامه دهید."
                    viewModelScope.launch { container.examRepository.markExpiryNoticeShown(draft.profileId) }
                }
            }
        }
    }

    private data class Quint(val profileId: String?, val filters: FilterCriteria, val pass: Int?, val unansweredOnly: Boolean, val review: ExamReview?)
    private data class Sext(val b: Quint, val message: String?)

    val state: StateFlow<ExamUiState> = output

    fun setProfile(profileId: String?) {
        if (profileIdFlow.value == profileId) return
        profileIdFlow.value = profileId
        selectedPass.value = null
        filters.value = FilterCriteria()
        unansweredOnly.value = false
        review.value = null
        message.value = null
        output.value = ExamUiState(profileId = profileId)
    }

    fun consumeMessage() { message.value = null }

    fun setFilters(f: FilterCriteria) { filters.value = f }
    fun toggleTopic(topic: String) {
        val topics = filters.value.topics.toMutableSet()
        if (!topics.add(topic)) topics.remove(topic)
        filters.value = filters.value.copy(topics = topics)
    }
    fun setSource(source: String?) { filters.value = filters.value.copy(source = source) }
    fun setStatus(status: StatusFilter) { filters.value = filters.value.copy(status = status) }
    fun setSearch(text: String) { filters.value = filters.value.copy(search = text) }
    fun clearFilters() { filters.value = FilterCriteria() }
    fun setSelectedPass(pass: Int) { selectedPass.value = pass }
    fun setTopicSortMode(mode: TopicSortMode) {
        val profileId = profileIdFlow.value ?: return
        val currentOrder = output.value.topicInfos.map { it.name }
        viewModelScope.launch {
            topicOrderMutex.withLock {
                container.profileRepository.updateSettings(profileId) { settings ->
                    settings.copy(
                        topicSortMode = mode.name,
                        topicOrder = TopicPreferences.encodeOrder(
                            if (mode == TopicSortMode.MANUAL) currentOrder else TopicPreferences.decodeOrder(settings.topicOrder)
                        )
                    )
                }
            }
        }
    }

    fun moveTopic(topic: String, delta: Int) {
        val profileId = profileIdFlow.value ?: return
        val displayed = output.value.topicInfos.map { it.name }
        viewModelScope.launch {
            topicOrderMutex.withLock {
                container.profileRepository.updateSettings(profileId) { settings ->
                    val available = TopicOrdering.merge(displayed, output.value.topicInfos)
                    val base = if (settings.topicSortMode == TopicSortMode.MANUAL.name) {
                        TopicOrdering.merge(TopicPreferences.decodeOrder(settings.topicOrder), output.value.topicInfos)
                    } else available
                    val moved = TopicOrdering.move(base, topic, delta)
                    settings.copy(topicSortMode = TopicSortMode.MANUAL.name, topicOrder = TopicPreferences.encodeOrder(moved))
                }
            }
        }
    }

    fun toggleUnansweredOnly() { unansweredOnly.value = !unansweredOnly.value }

    /** Flags stay per pass, even for unanswered questions, exactly as in study mode. */
    fun toggleFlag(questionId: String) {
        val profileId = profileIdFlow.value ?: return
        val pass = output.value.draft?.passNumber ?: return
        viewModelScope.launch { container.studyRepository.toggleFlag(profileId, pass, questionId) }
    }

    /** Eliminating an option is reversible and does not answer the question. */
    fun toggleElimination(questionId: String, optionIndex: Int) {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch { container.studyRepository.toggleElimination(profileId, questionId, optionIndex) }
    }

    fun start() {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch {
            val questions = container.bankRepository.questions(profileId).map { it.toDomain() }
            val settings = container.database.profileDao().getSettings(profileId)
            val pass = selectedPass.value ?: settings?.activePass ?: 1
            val entries = container.studyRepository.entries(profileId)
                .groupBy { it.passNumber }.mapValues { (_, l) -> l.associate { it.questionId to it.toDomain() } }
            val ctx = FilterContext(pass, settings?.passCount ?: 3, entries[pass] ?: emptyMap(), entries[(pass - 1).coerceAtLeast(1)] ?: emptyMap()) { SafeExplanation.plainText(it.explanation) }
            val filtered = questions.filter { QuestionFilter.matches(it, filters.value, ctx, ignoreUnanswered = true) }
            val sortMode = runCatching { SortMode.valueOf(settings?.sortMode ?: "ORIGINAL") }.getOrDefault(SortMode.ORIGINAL)
            val shuffle = container.database.studyDao().getShuffle(profileId).associate { it.questionId to it.position }
            val ordered = StudyOrdering.order(filtered, sortMode, entries, settings?.passCount ?: 3, shuffle).map { it.id }
            when (val outcome = container.examRepository.startDraft(profileId, pass, ordered)) {
                is StartExamOutcome.Started -> message.value = "آزمون با ${ordered.size} سوال آغاز شد."
                StartExamOutcome.EmptyScope -> message.value = "محدودهٔ انتخاب‌شده خالی است؛ فیلترها را تغییر دهید."
                StartExamOutcome.ExistingDraft -> message.value = "یک آزمون نیمه‌کاره برای این پروفایل وجود دارد."
                is StartExamOutcome.Failure -> message.value = outcome.message
            }
        }
    }

    fun select(questionId: String, optionIndex: Int) {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch { container.examRepository.toggleSelection(profileId, questionId, optionIndex) }
    }

    fun pauseOrResume() {
        val profileId = profileIdFlow.value ?: return
        val draft = output.value.draft ?: return
        viewModelScope.launch {
            if (draft.running) container.examRepository.pause(profileId) else container.examRepository.resume(profileId)
        }
    }

    fun finish() {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch {
            when (val outcome = container.examRepository.finish(profileId)) {
                is FinishExamOutcome.Finished -> {
                    review.value = reviewFromResult(outcome.result)
                    message.value = "آزمون با ${outcome.result.total} سوال تصحیح شد."
                }
                FinishExamOutcome.NoDraft -> message.value = "آزمونی در جریان نیست."
                is FinishExamOutcome.Failure -> message.value = outcome.message
            }
        }
    }

    fun discard() {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch {
            container.examRepository.discard(profileId)
            message.value = "آزمون دور انداخته شد."
        }
    }

    fun restart() {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch {
            container.examRepository.restart(profileId)
            message.value = "آزمون با همان محدوده و تایمر تازه آغاز شد."
        }
    }

    fun openLatestReview() {
        val latest = output.value.latestResult ?: return
        review.value = reviewFromResult(latest)
    }

    fun closeReview() { review.value = null }

    private fun reviewFromResult(result: ExamResultEntity): ExamReview {
        val scope: List<String> = runCatching { json.decodeFromString(ListSerializer(String.serializer()), result.scope) }.getOrDefault(emptyList())
        val selections: Map<String, Int> = runCatching { json.decodeFromString(MapSerializer(String.serializer(), Int.serializer()), result.selections) }.getOrDefault(emptyMap())
        val byId = output.value.bankQuestions.associateBy { it.id }
        return ExamReview(
            total = result.total, correct = result.correct, wrong = result.wrong, unanswered = result.unanswered,
            rawPct = result.rawPct, negPct = result.negPct, elapsedSec = result.elapsedSec,
            items = scope.map { ExamReviewItem(byId[it], selections[it]) },
            invalidated = result.invalidated
        )
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { ExamViewModel(container) }
        }
    }

    private suspend fun buildState(
        profileId: String?,
        f: FilterCriteria,
        passOverride: Int?,
        unansweredOnlyValue: Boolean,
        reviewValue: ExamReview?,
        messageValue: String?
    ): ExamUiState {
        if (profileId == null) return ExamUiState(profileId = null, filters = f, message = messageValue)

        val questionRows = container.bankRepository.questions(profileId)
        val questions = questionRows.map { it.toDomain() }
        val settings = container.database.profileDao().getSettings(profileId)
        val draft = container.database.examDao().getDraft(profileId)
        val latest = container.database.examDao().getLatestResult(profileId)

        val passCount = settings?.passCount ?: 3
        val activePass = (settings?.activePass ?: 1).coerceIn(1, passCount)
        val selected = (passOverride ?: activePass).coerceIn(1, passCount)
        val entries = container.studyRepository.entries(profileId)
            .groupBy { it.passNumber }.mapValues { (_, l) -> l.associate { it.questionId to it.toDomain() } }
        val ctx = FilterContext(selected, passCount, entries[selected] ?: emptyMap(), entries[(selected - 1).coerceAtLeast(1)] ?: emptyMap()) { SafeExplanation.plainText(it.explanation) }
        val scopeCount = questions.count { QuestionFilter.matches(it, f, ctx, ignoreUnanswered = true) }

        val draftQuestions = if (draft != null) {
            val ids = container.examRepository.scopeOf(draft)
            val byId = questions.associateBy { it.id }
            ids.mapNotNull { byId[it] }
        } else emptyList()

        val remaining = draft?.let { container.examRepository.remainingMs(it) } ?: 0
        val elapsed = draft?.let { ExamTimer.elapsedReportedMs(it.durationSec * 1000, remaining) } ?: 0
        val selections = draft?.let { container.examRepository.selectionsOf(it) } ?: emptyMap()
        val examPass = draft?.passNumber ?: selected
        val activeEntries = entries[examPass] ?: emptyMap()
        val eliminations = container.database.studyDao().getEliminations(profileId)
            .groupBy { it.questionId }.mapValues { (_, list) -> list.map { it.optionIndex }.toSet() }
        val topicSortMode = TopicPreferences.decodeMode(settings?.topicSortMode)

        return ExamUiState(
            profileId = profileId,
            draft = draft,
            draftQuestions = draftQuestions,
            selections = selections,
            remainingMs = remaining,
            elapsedMs = elapsed,
            running = draft?.running == true,
            bankQuestions = questions,
            filters = f,
            topicInfos = TopicOrdering.resolve(
                questionRows.toTopicInfos(),
                topicSortMode,
                TopicPreferences.decodeOrder(settings?.topicOrder)
            ),
            topicSortMode = topicSortMode,
            sources = questions.map { it.source }.filter { it.isNotBlank() }.distinct().sorted(),
            passCount = passCount,
            activePass = activePass,
            selectedPass = selected,
            activeEntries = activeEntries,
            eliminations = eliminations,
            scopeCount = scopeCount,
            unansweredOnly = unansweredOnlyValue,
            latestResult = latest,
            review = reviewValue,
            message = messageValue
        )
    }
}
