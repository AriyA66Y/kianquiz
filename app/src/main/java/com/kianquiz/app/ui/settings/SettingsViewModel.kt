package com.kianquiz.app.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kianquiz.app.AppContainer
import com.kianquiz.app.data.local.ProfileSettingsEntity
import com.kianquiz.app.data.repository.BackupExportResult
import com.kianquiz.app.data.repository.BackupRestoreResult
import com.kianquiz.app.data.repository.decodeOptionList
import com.kianquiz.app.data.repository.toDomain
import com.kianquiz.app.data.transfer.BackupCodec
import com.kianquiz.app.data.transfer.BackupDecodeResult
import com.kianquiz.app.data.transfer.BackupEnvelope
import com.kianquiz.app.data.transfer.LegacyBackupCodec
import com.kianquiz.app.data.transfer.LegacyDecodeResult
import com.kianquiz.app.data.transfer.LegacyPreview
import com.kianquiz.app.data.transfer.LegacyState
import com.kianquiz.app.data.transfer.HtmlExportData
import com.kianquiz.app.data.transfer.StandaloneHtmlExporter
import com.kianquiz.app.data.transfer.QuestionImportCodec
import com.kianquiz.app.domain.ALLOWED_PAGE_SIZES
import com.kianquiz.app.domain.Digits
import com.kianquiz.app.domain.FontScale
import com.kianquiz.app.domain.StudyHeaderMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put

data class PendingExport(val fileName: String, val content: String, val kind: String)

data class NativePreviewUi(val fileName: String, val envelope: BackupEnvelope)

data class LegacyPreviewUi(
    val fileName: String,
    val targetProfileId: String,
    val targetProfileName: String,
    val preview: LegacyPreview
)

data class SettingsUiState(
    val profileId: String? = null,
    val settings: ProfileSettingsEntity? = null,
    val bankTitle: String = "",
    val questionCount: Int = 0,
    val message: String? = null,
    val busy: Boolean = false,
    val nativePreview: NativePreviewUi? = null,
    val legacyPreview: LegacyPreviewUi? = null,
    val pendingExport: PendingExport? = null,
    val hasActiveDraft: Boolean = false
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val profileIdFlow = MutableStateFlow<String?>(null)
    private val local = MutableStateFlow(SettingsUiState())
    private val output = MutableStateFlow(SettingsUiState())
    private val json = Json { prettyPrint = true }

    init {
        viewModelScope.launch {
            profileIdFlow.flatMapLatest { id ->
                if (id == null) flowOf(null) else combine(
                    container.profileRepository.observeSettings(id),
                    container.bankRepository.observeQuestions(id),
                    container.bankRepository.observeBankTitle(id),
                    container.database.examDao().observeDraft(id)
                ) { settings, questions, title, draft ->
                    Quad(settings, questions.size, title ?: "", draft != null)
                }
            }.collect { quad ->
                output.value = buildState(quad)
            }
        }
        viewModelScope.launch {
            local.collect { l ->
                output.value = buildState(lastQuad).copy(
                    message = l.message, busy = l.busy, nativePreview = l.nativePreview,
                    legacyPreview = l.legacyPreview, pendingExport = l.pendingExport
                )
            }
        }
    }

    private data class Quad(val settings: ProfileSettingsEntity?, val count: Int, val title: String, val hasDraft: Boolean)
    private var lastQuad: Quad? = null

    private fun buildState(quad: Quad?): SettingsUiState {
        val base = output.value
        return SettingsUiState(
            profileId = profileIdFlow.value,
            settings = quad?.settings ?: base.settings,
            bankTitle = quad?.title ?: base.bankTitle,
            questionCount = quad?.count ?: base.questionCount,
            hasActiveDraft = quad?.hasDraft ?: base.hasActiveDraft,
            message = local.value.message,
            busy = local.value.busy,
            nativePreview = local.value.nativePreview,
            legacyPreview = local.value.legacyPreview,
            pendingExport = local.value.pendingExport
        ).also { lastQuad = quad }
    }

    val state: StateFlow<SettingsUiState> = output

    fun setProfile(id: String?) {
        if (profileIdFlow.value == id) return
        profileIdFlow.value = id
        local.value = SettingsUiState()
    }

    fun consumeMessage() = local.update { it.copy(message = null) }
    fun clearNativePreview() = local.update { it.copy(nativePreview = null) }
    fun clearLegacyPreview() = local.update { it.copy(legacyPreview = null) }
    fun clearPendingExport() = local.update { it.copy(pendingExport = null) }

    fun setTheme(theme: String) = updateSettings { it.copy(theme = theme) }
    fun setPageSize(size: Int) = updateSettings { it.copy(pageSize = size) }
    fun setPassCount(count: Int) = updateSettings { it.copy(passCount = count.coerceIn(1, 15), activePass = it.activePass.coerceIn(1, count.coerceIn(1, 15))) }
    fun setDefaultTopic(topic: String) = updateSettings { it.copy(defaultTopic = topic.ifBlank { "عمومی" }) }
    fun setAutoNumber(enabled: Boolean) = updateSettings { it.copy(autoNumberIds = enabled) }
    fun setFontScale(percent: Int) = updateSettings { it.copy(fontScale = FontScale.clamp(percent)) }
    fun setStudyHeaderMode(mode: StudyHeaderMode) = updateSettings { it.copy(studyHeaderMode = mode.name) }
    fun setRememberFilters(enabled: Boolean) = updateSettings { it.copy(rememberFilters = enabled) }
    fun setRestoreLastPlace(enabled: Boolean) = updateSettings { it.copy(restoreLastPlace = enabled) }

    private fun updateSettings(transform: (ProfileSettingsEntity) -> ProfileSettingsEntity) {
        val id = profileIdFlow.value ?: return
        viewModelScope.launch { container.profileRepository.updateSettings(id, transform) }
    }

    // ---- questions-only export ----
    fun prepareQuestionsExport() {
        val id = profileIdFlow.value ?: return
        viewModelScope.launch {
            local.update { it.copy(busy = true) }
            container.studyRepository.drainPendingWrites()
            val questions = withContext(Dispatchers.IO) { container.bankRepository.questions(id) }
            val content = json.encodeToString(
                kotlinx.serialization.json.JsonArray.serializer(),
                buildJsonArray {
                    questions.forEach { q ->
                        addJsonObject {
                            put("id", q.displayedNumber)
                            put("question", q.question)
                            put("options", kotlinx.serialization.json.JsonArray(decodeOptionList(q.options).map { kotlinx.serialization.json.JsonPrimitive(it) }))
                            put("correctIndex", q.correctIndex)
                            if (q.topic.isNotBlank()) put("topic", q.topic)
                            if (q.source.isNotBlank()) put("source", q.source)
                            if (q.explanation.isNotBlank()) put("explanation", q.explanation)
                            if (q.correctionNote.isNotBlank()) put("correctionNote", q.correctionNote)
                        }
                    }
                }
            )
            local.update { it.copy(busy = false, pendingExport = PendingExport("kianquiz-questions.json", content, "questions")) }
        }
    }

    // ---- full native backup ----
    fun prepareFullBackup() {
        val id = profileIdFlow.value ?: return
        viewModelScope.launch {
            local.update { it.copy(busy = true) }
            container.studyRepository.drainPendingWrites()
            when (val result = withContext(Dispatchers.IO) { container.backupRepository.exportFullBackup() }) {
                is BackupExportResult.Success -> local.update {
                    it.copy(busy = false, pendingExport = PendingExport(result.fileName, result.json, "backup"))
                }
                is BackupExportResult.Failure -> local.update { it.copy(busy = false, message = result.message) }
            }
        }
    }

    fun writePendingExport(uri: Uri, resolver: ContentResolver) {
        val pending = local.value.pendingExport ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    resolver.openOutputStream(uri, "wt")?.use { out ->
                        out.write(pending.content.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } != null
                } catch (e: Exception) {
                    false
                }
            }
            local.update {
                it.copy(
                    pendingExport = null,
                    message = if (ok) "فایل «${pending.fileName}» ذخیره شد." else "نوشتن فایل ناموفق بود؛ دوباره تلاش کنید."
                )
            }
        }
    }

    // ---- standalone HTML export (Phase 6) ----
    fun prepareHtmlExport(includeState: Boolean, assets: android.content.res.AssetManager) {
        val id = profileIdFlow.value ?: return
        viewModelScope.launch {
            local.update { it.copy(busy = true) }
            container.studyRepository.drainPendingWrites()
            val template = withContext(Dispatchers.IO) {
                try { assets.open("quiz-export-template.html").bufferedReader().use { it.readText() } } catch (e: Exception) { null }
            }
            if (template == null) {
                local.update { it.copy(busy = false, message = "قالب خروجی HTML در دسترس نیست.") }
                return@launch
            }
            val profile = container.database.profileDao().getById(id)
            val settings = container.database.profileDao().getSettings(id)
            val questions = container.bankRepository.questions(id).map { it.toDomain() }
            val entries = container.database.studyDao().getEntries(id)
            val notes = container.database.studyDao().getNotes(id)
            val elims = container.database.studyDao().getEliminations(id)
            val last = container.database.studyDao().getLastPosition(id)
            val data = HtmlExportData(
                title = profile?.bankTitle ?: "کیان‌کوییز",
                questions = questions,
                passCount = settings?.passCount ?: 3,
                activePass = settings?.activePass ?: 1,
                pageSize = settings?.pageSize ?: 50,
                sortMode = settings?.sortMode ?: "ORIGINAL",
                theme = settings?.theme ?: "SYSTEM",
                passes = entries.groupBy { it.passNumber }.mapValues { (_, list) -> list.associate { it.questionId to it.toDomain() } },
                notes = notes.associate { it.questionId to it.text },
                eliminations = elims.groupBy { it.questionId }.mapValues { (_, list) -> list.map { it.optionIndex }.toSet() },
                lastQuestionId = last?.questionId
            )
            val html = StandaloneHtmlExporter.render(template, data, includeState)
            val suffix = if (includeState) "review" else "questions"
            local.update {
                it.copy(busy = false, pendingExport = PendingExport("kianquiz-$suffix-${System.currentTimeMillis()}.html", html, "html"))
            }
        }
    }

    // ---- native restore ----
    fun onNativeBackupPicked(uri: Uri, resolver: ContentResolver) {
        viewModelScope.launch {
            local.update { it.copy(busy = true) }
            val bytes = withContext(Dispatchers.IO) { readBytes(resolver, uri) }
            if (bytes == null) {
                local.update { it.copy(busy = false, message = "فایل قابل خواندن نیست.") }
                return@launch
            }
            when (val result = BackupCodec.decode(bytes)) {
                is BackupDecodeResult.Success -> local.update {
                    it.copy(busy = false, nativePreview = NativePreviewUi(fileName(resolver, uri), result.envelope))
                }
                is BackupDecodeResult.Failure -> local.update { it.copy(busy = false, message = result.message) }
            }
        }
    }

    fun confirmNativeRestore() {
        val preview = local.value.nativePreview ?: return
        viewModelScope.launch {
            local.update { it.copy(busy = true) }
            when (val result = container.backupRepository.restoreNative(preview.envelope)) {
                is BackupRestoreResult.Success -> local.update {
                    it.copy(busy = false, nativePreview = null, message = "بازیابی انجام شد: ${result.profileNames.joinToString("، ")}")
                }
                is BackupRestoreResult.Failure -> local.update { it.copy(busy = false, nativePreview = null, message = result.message) }
            }
        }
    }

    // ---- legacy progress restore ----
    fun onLegacyBackupPicked(uri: Uri, resolver: ContentResolver) {
        val targetId = profileIdFlow.value ?: return
        viewModelScope.launch {
            local.update { it.copy(busy = true) }
            val bytes = withContext(Dispatchers.IO) { readBytes(resolver, uri) }
            if (bytes == null) {
                local.update { it.copy(busy = false, message = "فایل قابل خواندن نیست.") }
                return@launch
            }
            when (val decoded = LegacyBackupCodec.decode(bytes)) {
                is LegacyDecodeResult.Failure -> local.update { it.copy(busy = false, message = decoded.message) }
                is LegacyDecodeResult.Success -> {
                    val bank = withContext(Dispatchers.IO) {
                        container.bankRepository.questions(targetId).map { it.toDomain() }
                    }
                    val preview = LegacyBackupCodec.preview(decoded.state, bank)
                    val name = withContext(Dispatchers.IO) { container.database.profileDao().getById(targetId)?.name ?: "پروفایل" }
                    legacyPendingState = decoded.state
                    local.update {
                        it.copy(
                            busy = false,
                            legacyPreview = LegacyPreviewUi(fileName(resolver, uri), targetId, name, preview)
                        )
                    }
                }
            }
        }
    }

    private var legacyPendingState: LegacyState? = null

    fun stashLegacyState(state: LegacyState) { legacyPendingState = state }

    fun confirmLegacyRestore() {
        val preview = local.value.legacyPreview ?: return
        val state = legacyPendingState ?: return
        viewModelScope.launch {
            local.update { it.copy(busy = true) }
            when (val result = container.backupRepository.restoreLegacy(preview.targetProfileId, state)) {
                is com.kianquiz.app.data.repository.BackupRepository.LegacyRestoreResult.Success -> local.update {
                    it.copy(busy = false, legacyPreview = null, message = "پیشرفت بازیابی شد: ${Digits.toFa(result.matched)} سوال تطبیق یافت، ${Digits.toFa(result.skipped)} ارجاع نامعتبر رد شد.")
                }
                is com.kianquiz.app.data.repository.BackupRepository.LegacyRestoreResult.Failure -> local.update {
                    it.copy(busy = false, legacyPreview = null, message = result.message)
                }
            }
            legacyPendingState = null
        }
    }

    private fun readBytes(resolver: ContentResolver, uri: Uri): ByteArray? = try {
        resolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > com.kianquiz.app.data.transfer.BackupEnvelope.MAX_BYTES) return null
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    } catch (e: Exception) {
        null
    }

    private fun fileName(resolver: ContentResolver, uri: Uri): String = try {
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) ?: uri.lastPathSegment ?: "file.json" else uri.lastPathSegment ?: "file.json"
        } ?: (uri.lastPathSegment ?: "file.json")
    } catch (e: Exception) {
        uri.lastPathSegment ?: "file.json"
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(container) }
        }
    }
}
