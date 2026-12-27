package com.kianquiz.app.ui.study

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kianquiz.app.AppContainer
import com.kianquiz.app.data.local.EliminationEntity
import com.kianquiz.app.data.local.LastPositionEntity
import com.kianquiz.app.data.local.NoteEntity
import com.kianquiz.app.data.local.PassEntryEntity
import com.kianquiz.app.data.local.ProfileSettingsEntity
import com.kianquiz.app.data.local.QuestionEntity
import com.kianquiz.app.data.local.ShuffleOrderEntity
import com.kianquiz.app.data.repository.RememberedStudyState
import com.kianquiz.app.data.repository.StudyPreferences
import com.kianquiz.app.data.repository.TopicPreferences
import com.kianquiz.app.data.repository.toDomain
import com.kianquiz.app.data.repository.toTopicInfos
import com.kianquiz.app.domain.FilterContext
import com.kianquiz.app.domain.FilterCriteria
import com.kianquiz.app.domain.PassEntry
import com.kianquiz.app.domain.QuestionFilter
import com.kianquiz.app.domain.isAnswered
import com.kianquiz.app.domain.Question
import com.kianquiz.app.domain.SafeExplanation
import com.kianquiz.app.domain.SortMode
import com.kianquiz.app.domain.StatusFilter
import com.kianquiz.app.domain.StudyHeaderMode
import com.kianquiz.app.domain.parseStudyHeaderMode
import com.kianquiz.app.domain.StudyOrdering
import com.kianquiz.app.domain.TopicInfo
import com.kianquiz.app.domain.TopicOrdering
import com.kianquiz.app.domain.TopicSortMode
import kotlinx.coroutines.Job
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
import kotlin.math.ceil

data class TopicStat(val correct: Int, val answered: Int, val total: Int)

/** One-shot request to scroll the study list back to a remembered anchor after reopening. */
data class StudyScrollRestore(val requestId: Long, val anchorQuestionId: String, val offset: Int)

data class StudyUiState(
    val profileId: String? = null,
    val loading: Boolean = true,
    val questions: List<Question> = emptyList(),
    val entriesByPass: Map<Int, Map<String, PassEntry>> = emptyMap(),
    val notes: Map<String, String> = emptyMap(),
    val noteDrafts: Map<String, String> = emptyMap(),
    val eliminations: Map<String, Set<Int>> = emptyMap(),
    val passCount: Int = 3,
    val activePass: Int = 1,
    val pageSize: Int = 50,
    val sortMode: SortMode = SortMode.ORIGINAL,
    val filters: FilterCriteria = FilterCriteria(),
    val page: Int = 1,
    val visible: List<Question> = emptyList(),
    val pageItems: List<Question> = emptyList(),
    val matchingCount: Int = 0,
    val pageCount: Int = 1,
    val rangeStart: Int = 0,
    val rangeEnd: Int = 0,
    val topicInfos: List<TopicInfo> = emptyList(),
    val topicSortMode: TopicSortMode = TopicSortMode.AUTO,
    val sources: List<String> = emptyList(),
    val topicStats: Map<String, TopicStat> = emptyMap(),
    val answeredInPass: Int = 0,
    val lastQuestionId: String? = null,
    val resumeRemoved: Boolean = false,
    val highlightId: String? = null,
    val message: String? = null,
    val studyHeaderMode: StudyHeaderMode = StudyHeaderMode.SCROLL_UP,
    val rememberFilters: Boolean = true,
    val restoreLastPlace: Boolean = true,
    val scrollRestore: StudyScrollRestore? = null
) {
    val noBank: Boolean get() = !loading && questions.isEmpty()
    val noMatch: Boolean get() = !loading && questions.isNotEmpty() && visible.isEmpty()
    val activeEntries: Map<String, PassEntry> get() = entriesByPass[activePass] ?: emptyMap()
}

class StudyViewModel(private val container: AppContainer) : ViewModel() {

    private data class LocalUi(
        val filters: FilterCriteria = FilterCriteria(),
        val page: Int = 1,
        val noteDrafts: Map<String, String> = emptyMap(),
        val highlightId: String? = null,
        val message: String? = null,
        val resumeRemovedDismissed: Boolean = false,
        val seeded: Boolean = false,
        val scrollRestore: StudyScrollRestore? = null,
        val anchorQuestionId: String? = null,
        val anchorOffset: Int = 0
    )

    private data class StudyData(
        val questions: List<QuestionEntity>,
        val settings: ProfileSettingsEntity?,
        val entries: List<PassEntryEntity>,
        val notes: List<NoteEntity>,
        val eliminations: List<EliminationEntity>,
        val shuffle: List<ShuffleOrderEntity>,
        val lastPosition: LastPositionEntity?
    )

    private val profileIdFlow = MutableStateFlow<String?>(null)
    private val local = MutableStateFlow(LocalUi())
    private val output = MutableStateFlow(StudyUiState())
    private val topicOrderMutex = Mutex()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val dataFlow = profileIdFlow.flatMapLatest { profileId ->
        if (profileId == null) flowOf(null)
        else {
            val studyDao = container.database.studyDao()
            combine(
                container.bankRepository.observeQuestions(profileId),
                container.profileRepository.observeSettings(profileId),
                studyDao.observeEntries(profileId),
                studyDao.observeNotes(profileId),
                studyDao.observeEliminations(profileId)
            ) { questions, settings, entries, notes, eliminations ->
                StudyData(questions, settings, entries, notes, eliminations, emptyList(), null)
            }.let { partial ->
                combine(partial, studyDao.observeShuffle(profileId), studyDao.observeLastPosition(profileId)) { p, shuffle, last ->
                    p.copy(shuffle = shuffle, lastPosition = last)
                }
            }
        }
    }

    val state: StateFlow<StudyUiState> = output

    private var persistJob: Job? = null
    private var requestCounter = 0L

    init {
        viewModelScope.launch {
            combine(profileIdFlow, local, dataFlow) { profileId, localUi, data ->
                Triple(profileId, localUi, data)
            }.collect { (profileId, localUi, data) ->
                if (profileId != null && data != null && !localUi.seeded) {
                    // First data for this profile: seed filters/page/scroll from the remembered
                    // study state, respecting the per-profile settings.
                    val settings = data.settings
                    val remembered = if (settings != null && (settings.rememberFilters || settings.restoreLastPlace)) {
                        StudyPreferences.decode(settings.studyState)
                    } else null
                    val applyFilters = settings?.rememberFilters != false && remembered != null
                    val seedFilters = if (applyFilters) StudyPreferences.toFilters(remembered!!) else FilterCriteria()
                    val seedPage = if (applyFilters) remembered!!.page.coerceAtLeast(1) else 1
                    val restore = if (settings?.restoreLastPlace == true && remembered?.anchorQuestionId != null) {
                        StudyScrollRestore(requestCounter++, remembered.anchorQuestionId, remembered.anchorOffset.coerceAtLeast(0))
                    } else null
                    local.update {
                        it.copy(
                            seeded = true,
                            filters = seedFilters,
                            page = seedPage,
                            scrollRestore = restore,
                            anchorQuestionId = remembered?.anchorQuestionId,
                            anchorOffset = remembered?.anchorOffset ?: 0
                        )
                    }
                    return@collect
                }
                output.value = buildState(profileId, localUi, data)
            }
        }
    }

    fun setProfile(profileId: String?) {
        if (profileIdFlow.value == profileId) return
        val previous = profileIdFlow.value
        profileIdFlow.value = profileId
        local.value = LocalUi()
        if (previous != null) {
            // Drain serialized note writes before leaving the editor; they are scoped to the old profile.
            viewModelScope.launch { container.studyRepository.drainPendingWrites() }
        }
    }

    fun consumeMessage() = local.update { it.copy(message = null) }

    fun dismissResumeRemoved() = local.update { it.copy(resumeRemovedDismissed = true) }

    fun setFilters(filters: FilterCriteria) {
        local.update { it.copy(filters = filters, page = 1) }
        persistStudyState()
    }

    fun setSearch(text: String) {
        local.update { it.copy(filters = it.filters.copy(search = text), page = 1) }
        persistStudyState()
    }

    fun toggleTopic(topic: String) {
        local.update {
            val topics = it.filters.topics.toMutableSet()
            if (!topics.add(topic)) topics.remove(topic)
            it.copy(filters = it.filters.copy(topics = topics), page = 1)
        }
        persistStudyState()
    }

    fun setSource(source: String?) {
        local.update { it.copy(filters = it.filters.copy(source = source), page = 1) }
        persistStudyState()
    }

    fun setStatus(status: StatusFilter) {
        local.update { it.copy(filters = it.filters.copy(status = status), page = 1) }
        persistStudyState()
    }

    fun clearFilters() {
        local.update { it.copy(filters = FilterCriteria(), page = 1) }
        persistStudyState()
    }

    fun setPage(page: Int) {
        local.update { it.copy(page = page.coerceAtLeast(1)) }
        persistStudyState()
    }

    /** Called by the list after scroll settles: remembers the first visible page item and offset. */
    fun saveScrollPosition(firstVisibleItemIndex: Int, offset: Int) {
        val profileId = profileIdFlow.value ?: return
        val current = local.value
        // Do not overwrite a pending restore request before the list has jumped to it.
        if (current.scrollRestore != null) return
        if (!output.value.restoreLastPlace) return
        val anchorId = if (firstVisibleItemIndex <= 0) null else output.value.pageItems.getOrNull(firstVisibleItemIndex - 1)?.id
        val anchorOffset = if (firstVisibleItemIndex <= 0) 0 else offset.coerceAtLeast(0)
        if (current.anchorQuestionId == anchorId && current.anchorOffset == anchorOffset) return
        local.update { it.copy(anchorQuestionId = anchorId, anchorOffset = anchorOffset) }
        persistStudyState(profileId)
    }

    fun consumeScrollRestore() {
        if (local.value.scrollRestore != null) local.update { it.copy(scrollRestore = null) }
    }

    /** Debounced write of the current filters/page/scroll anchor into profile_settings.studyState. */
    private fun persistStudyState(profileId: String? = profileIdFlow.value) {
        val id = profileId ?: return
        val localUi = local.value
        if (!localUi.seeded) return
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            delay(250)
            val dto = RememberedStudyState(
                search = localUi.filters.search,
                topics = localUi.filters.topics.toList(),
                source = localUi.filters.source,
                status = localUi.filters.status.name,
                page = localUi.page.coerceAtLeast(1),
                anchorQuestionId = localUi.anchorQuestionId,
                anchorOffset = localUi.anchorOffset
            )
            container.profileRepository.updateSettings(id) { settings ->
                if (!settings.rememberFilters && !settings.restoreLastPlace) settings
                else settings.copy(studyState = StudyPreferences.encode(dto))
            }
        }
    }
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


    fun switchPass(pass: Int) {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch { container.studyRepository.setActivePass(profileId, pass) }
    }

    fun addPass() {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch { container.studyRepository.addPass(profileId) }
    }

    fun removeLastPass(confirmNeeded: (Int) -> Unit) {
        val profileId = profileIdFlow.value ?: return
        val data = output.value
        val last = data.passCount
        val hasData = data.entriesByPass[last]?.isNotEmpty() == true
        if (hasData) confirmNeeded(last)
        else viewModelScope.launch {
            if (!container.studyRepository.removeLastPass(profileId)) {
                local.update { it.copy(message = "در زمان آزمون فعال، حذف دور ممکن نیست.") }
            }
        }
    }

    fun removeLastPassConfirmed() {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch {
            if (!container.studyRepository.removeLastPass(profileId)) {
                local.update { it.copy(message = "در زمان آزمون فعال، حذف دور ممکن نیست.") }
            }
        }
    }

    fun resetActivePass() {
        val profileId = profileIdFlow.value ?: return
        val pass = output.value.activePass
        viewModelScope.launch {
            if (container.studyRepository.resetPass(profileId, pass)) {
                local.update { it.copy(message = "پاسخ‌ها و نشانه‌های دور ${pass} پاک شدند؛ یادداشت‌ها و حذف گزینه‌ها و دورهای دیگر دست‌نخورده ماندند.") }
            } else {
                local.update { it.copy(message = "در زمان آزمون فعال، بازنشانی دور ممکن نیست.") }
            }
        }
    }

    fun answer(question: Question, optionIndex: Int) {
        val profileId = profileIdFlow.value ?: return
        val pass = output.value.activePass
        viewModelScope.launch {
            container.studyRepository.answer(profileId, pass, question.id, optionIndex, question.correctIndex)
            container.studyRepository.setLastPosition(profileId, question.id, output.value.page)
        }
    }

    fun toggleFlag(question: Question) {
        val profileId = profileIdFlow.value ?: return
        val pass = output.value.activePass
        viewModelScope.launch {
            container.studyRepository.toggleFlag(profileId, pass, question.id)
            container.studyRepository.setLastPosition(profileId, question.id, output.value.page)
        }
    }

    fun toggleElimination(question: Question, optionIndex: Int) {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch { container.studyRepository.toggleElimination(profileId, question.id, optionIndex) }
    }

    fun updateNote(questionId: String, text: String) {
        val profileId = profileIdFlow.value ?: return
        local.update { it.copy(noteDrafts = it.noteDrafts + (questionId to text)) }
        // Serialized writes are scoped to the originating profile/question captured here.
        viewModelScope.launch { container.studyRepository.saveNote(profileId, questionId, text, System.currentTimeMillis()) }
    }

    fun setSortMode(mode: SortMode) {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch {
            if (mode == SortMode.SHUFFLE) {
                if (output.value.sortMode == SortMode.SHUFFLE) container.studyRepository.reshuffle(profileId)
                else container.studyRepository.ensureShuffle(profileId)
            }
            container.studyRepository.setSortMode(profileId, mode.name)
        }
    }

    fun resumeLast() {
        val s = output.value
        val target = s.lastQuestionId ?: run {
            local.update { it.copy(message = "هنوز به سوالی پاسخ نداده یا یادداشتی ثبت نکرده‌اید.") }
            return
        }
        val inBank = s.questions.any { it.id == target }
        if (!inBank) {
            local.update { it.copy(message = "سوال قبلی در بانک فعلی پیدا نشد.", resumeRemovedDismissed = true) }
            return
        }
        var adjustedFilters = s.filters
        var visible = s.visible
        if (visible.none { it.id == target }) {
            adjustedFilters = FilterCriteria()
            val ctx = FilterContext(s.activePass, s.passCount, s.activeEntries, s.entriesByPass[(s.activePass - 1).coerceAtLeast(1)] ?: emptyMap(), s.notes) { SafeExplanation.plainText(it.explanation) }
            visible = StudyOrdering.order(
                s.questions.filter { QuestionFilter.matches(it, adjustedFilters, ctx) },
                s.sortMode, s.entriesByPass, s.passCount, emptyMap()
            )
        }
        val index = visible.indexOfFirst { it.id == target }
        if (index < 0) {
            local.update { it.copy(message = "سوال قبلی در بانک فعلی پیدا نشد.") }
            return
        }
        val size = s.pageSize
        val page = if (size > 0) index / size + 1 else 1
        local.update { it.copy(filters = adjustedFilters, page = page, highlightId = target) }
        persistStudyState()
    }

    fun clearHighlight() = local.update { it.copy(highlightId = null) }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { StudyViewModel(container) }
        }
    }

    private fun parseSort(raw: String?): SortMode = runCatching { SortMode.valueOf(raw ?: "ORIGINAL") }.getOrDefault(SortMode.ORIGINAL)

    private fun buildState(profileId: String?, localUi: LocalUi, data: StudyData?): StudyUiState {
        if (profileId == null) return StudyUiState(profileId = null, loading = false)
        if (data == null) return StudyUiState(profileId = profileId, loading = true)

        val entriesByPass = data.entries.groupBy { it.passNumber }
            .mapValues { (_, list) -> list.associate { it.questionId to it.toDomain() } }
        val notes = data.notes.associate { it.questionId to it.text }
        val eliminations = data.eliminations.groupBy { it.questionId }
            .mapValues { (_, list) -> list.map { it.optionIndex }.toSet() }
        val passCount = data.settings?.passCount ?: 3
        val activePass = (data.settings?.activePass ?: 1).coerceIn(1, passCount)
        val sortMode = parseSort(data.settings?.sortMode)
        val pageSize = data.settings?.pageSize ?: 50
        val shufflePositions = data.shuffle.associate { it.questionId to it.position }

        val activeEntries = entriesByPass[activePass] ?: emptyMap()
        val prevEntries = if (activePass > 1) entriesByPass[activePass - 1] ?: emptyMap() else emptyMap()
        val ctx = FilterContext(activePass, passCount, activeEntries, prevEntries, notes) { SafeExplanation.plainText(it.explanation) }

        val visible = StudyOrdering.order(
            data.questions.map { it.toDomain() }.filter { QuestionFilter.matches(it, localUi.filters, ctx) },
            sortMode, entriesByPass, passCount, shufflePositions
        )
        val pageCount = if (pageSize == 0) 1 else maxOf(1, ceil(visible.size / pageSize.toDouble()).toInt())
        val page = localUi.page.coerceIn(1, pageCount)
        val start = if (pageSize == 0) 0 else (page - 1) * pageSize
        val end = if (pageSize == 0) visible.size else minOf(visible.size, start + pageSize)
        val pageItems = if (start >= visible.size) emptyList() else visible.subList(start, end)

        val topicSortMode = TopicPreferences.decodeMode(data.settings?.topicSortMode)
        val topicInfos = TopicOrdering.resolve(
            data.questions.toTopicInfos(),
            topicSortMode,
            TopicPreferences.decodeOrder(data.settings?.topicOrder)
        )
        val allSources = data.questions.map { it.source }.filter { it.isNotBlank() }.distinct().sorted()
        val topicStats = data.questions.groupBy { it.topic }.mapValues { (_, list) ->
            val ids = list.map { it.id }.toSet()
            var answered = 0
            var correct = 0
            for (id in ids) {
                val e = activeEntries[id] ?: continue
                if (e.isAnswered()) {
                    answered++
                    if (e.status == com.kianquiz.app.domain.PassStatus.CORRECT) correct++
                }
            }
            TopicStat(correct, answered, ids.size)
        }
        val answeredInPass = data.questions.count { activeEntries[it.id]?.isAnswered() == true }
        val lastId = data.lastPosition?.questionId
        val resumeRemoved = lastId != null && data.questions.none { it.id == lastId } && !localUi.resumeRemovedDismissed

        return StudyUiState(
            profileId = profileId,
            loading = false,
            questions = data.questions.map { it.toDomain() },
            entriesByPass = entriesByPass,
            notes = notes,
            noteDrafts = localUi.noteDrafts,
            eliminations = eliminations,
            passCount = passCount,
            activePass = activePass,
            pageSize = pageSize,
            sortMode = sortMode,
            filters = localUi.filters,
            page = page,
            visible = visible,
            pageItems = pageItems,
            matchingCount = visible.size,
            pageCount = pageCount,
            rangeStart = if (visible.isEmpty()) 0 else start + 1,
            rangeEnd = end,
            topicInfos = topicInfos,
            topicSortMode = topicSortMode,
            sources = allSources,
            topicStats = topicStats,
            answeredInPass = answeredInPass,
            lastQuestionId = lastId,
            resumeRemoved = resumeRemoved,
            highlightId = localUi.highlightId,
            message = localUi.message,
            studyHeaderMode = parseStudyHeaderMode(data.settings?.studyHeaderMode),
            rememberFilters = data.settings?.rememberFilters ?: true,
            restoreLastPlace = data.settings?.restoreLastPlace ?: true,
            scrollRestore = localUi.scrollRestore
        )
    }
}
