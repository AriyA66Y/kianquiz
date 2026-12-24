package com.kianquiz.app.ui.bank

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kianquiz.app.AppContainer
import com.kianquiz.app.data.local.QuestionEntity
import com.kianquiz.app.data.local.UndoSlotEntity
import com.kianquiz.app.data.repository.BankMutationOutcome
import com.kianquiz.app.data.repository.ImportOutcome
import com.kianquiz.app.data.repository.UndoOutcome
import com.kianquiz.app.data.transfer.ImportParseResult
import com.kianquiz.app.data.transfer.ImportPlan
import com.kianquiz.app.data.transfer.QuestionImportCodec
import com.kianquiz.app.domain.GENERAL_TOPIC
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class ImportPreviewUi(
    val fileNames: List<String>,
    val targetProfileId: String,
    val targetProfileName: String,
    val plan: ImportPlan,
    val topicCounts: Map<String, Int>,
    val stale: Boolean = false
)

data class BankUiState(
    val profileId: String? = null,
    val bankTitle: String = "",
    val questions: List<QuestionEntity> = emptyList(),
    val topicCounts: Map<String, Int> = emptyMap(),
    val undo: UndoSlotEntity? = null,
    val autoNumberIds: Boolean = true,
    val defaultTopic: String = GENERAL_TOPIC,
    val preview: ImportPreviewUi? = null,
    val busy: Boolean = false,
    val message: String? = null
) {
    val total: Int get() = questions.size
}

class BankViewModel(private val container: AppContainer, private val resolver: ContentResolver) : ViewModel() {

    private val profileIdFlow = MutableStateFlow<String?>(null)
    private val local = MutableStateFlow(BankUiState())
    private var pendingPickerTarget: String? = null

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val dataFlow = profileIdFlow.flatMapLatest { profileId ->
        if (profileId == null) flowOf(null)
        else combine(
            container.bankRepository.observeQuestions(profileId),
            container.bankRepository.observeBankTitle(profileId),
            container.bankRepository.observeUndo(profileId),
            container.profileRepository.observeSettings(profileId)
        ) { questions, title, undo, settings ->
            BankData(
                questions = questions,
                title = title ?: "بانک سوال",
                undo = undo,
                autoNumber = settings?.autoNumberIds ?: true,
                defaultTopic = settings?.defaultTopic ?: GENERAL_TOPIC
            )
        }
    }

    private data class BankData(
        val questions: List<QuestionEntity>,
        val title: String,
        val undo: UndoSlotEntity?,
        val autoNumber: Boolean,
        val defaultTopic: String
    )

    val state: StateFlow<BankUiState> = combine(profileIdFlow, local, dataFlow) { profileId, localState, data ->
        if (data == null) localState.copy(profileId = profileId)
        else localState.copy(
            profileId = profileId,
            bankTitle = data.title,
            questions = data.questions,
            topicCounts = data.questions.groupingBy { it.topic }.eachCount(),
            undo = data.undo,
            autoNumberIds = data.autoNumber,
            defaultTopic = data.defaultTopic
        )
    }.let { flow ->
        MutableStateFlow(BankUiState()).also { out ->
            viewModelScope.launch { flow.collect { out.value = it } }
        }
    }.asStateFlow()

    fun setProfile(profileId: String?) {
        if (profileIdFlow.value == profileId) return
        profileIdFlow.value = profileId
        local.update { st ->
            val preview = st.preview
            st.copy(
                preview = if (preview != null && preview.targetProfileId != profileId) preview.copy(stale = true) else preview
            )
        }
    }

    fun consumeMessage() = local.update { it.copy(message = null) }

    /** Called when the user taps Import; pins the destination before the picker opens. */
    fun onImportRequested() {
        pendingPickerTarget = profileIdFlow.value
    }

    fun onFilesPicked(uris: List<Uri>) {
        val target = pendingPickerTarget
        pendingPickerTarget = null
        if (uris.isEmpty()) return // picker canceled
        val current = profileIdFlow.value
        if (target == null || current == null) {
            local.update { it.copy(message = "پروفایل مقصد مشخص نیست؛ دوباره تلاش کنید.") }
            return
        }
        if (current != target) {
            local.update { it.copy(message = "پروفایل فعال هنگام انتخاب فایل تغییر کرد؛ پیش‌نمایش باطل شد. لطفاً فایل‌ها را دوباره انتخاب کنید.") }
            return
        }
        viewModelScope.launch {
            local.update { it.copy(busy = true) }
            val reads = withContext(Dispatchers.IO) { uris.map { uri -> uri to readFile(uri) } }
            val failures = reads.filter { it.second is FileRead.Error }
            if (failures.isNotEmpty()) {
                val msg = failures.joinToString(" | ") { (_, r) -> (r as FileRead.Error).message }
                local.update { it.copy(busy = false, message = msg) }
                return@launch
            }
            val totalBytes = reads.sumOf { (it.second as FileRead.Ok).bytes.size }
            if (totalBytes > QuestionImportCodec.MAX_BYTES * 2) {
                local.update { it.copy(busy = false, message = "حجم مجموع فایل‌ها بیش از حد مجاز است؛ فایل‌های کمتری انتخاب کنید.") }
                return@launch
            }
            preparePreview(target, reads.map { (_, r) -> (r as FileRead.Ok).name to (r as FileRead.Ok).bytes })
        }
    }

    /** Validates every selected file first; one invalid file rejects the whole batch with zero rows written. */
    private suspend fun preparePreview(targetProfileId: String, files: List<Pair<String, ByteArray>>) {
        val profile = container.database.profileDao().getById(targetProfileId)
        val settings = container.database.profileDao().getSettings(targetProfileId)
        val existingIds = container.bankRepository.existingDisplayIds(targetProfileId)
        val maxAllocated = container.bankRepository.maxAllocatedId(targetProfileId)
        val defaultTopic = settings?.defaultTopic ?: GENERAL_TOPIC

        val multi = QuestionImportCodec.parseFiles(files, defaultTopic)
        if (multi.errors.isNotEmpty()) {
            local.update { it.copy(busy = false, message = "هیچ سوالی اضافه نشد: " + multi.errors.take(8).joinToString(" | ")) }
            return
        }
        val allItems = multi.items
        val plan = QuestionImportCodec.plan(
            items = allItems,
            existingDisplayIds = existingIds,
            maxAllocatedId = maxAllocated,
            autoNumbering = settings?.autoNumberIds ?: true
        )
        local.update {
            it.copy(
                busy = false,
                preview = ImportPreviewUi(
                    fileNames = files.map { it.first },
                    targetProfileId = targetProfileId,
                    targetProfileName = profile?.name ?: "پروفایل",
                    plan = plan,
                    topicCounts = plan.items.groupingBy { q -> q.topic }.eachCount(),
                    stale = profileIdFlow.value != targetProfileId
                )
            )
        }
    }

    private sealed interface FileRead {
        data class Ok(val bytes: ByteArray, val name: String) : FileRead
        data class Error(val message: String) : FileRead
    }

    private fun readFile(uri: Uri): FileRead {
        val name = displayName(uri)
        return try {
            resolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > QuestionImportCodec.MAX_BYTES) {
                        return FileRead.Error("حجم فایل بیش از حد مجاز (۲۰ مگابایت) است.")
                    }
                    out.write(buffer, 0, read)
                }
                FileRead.Ok(out.toByteArray(), name)
            } ?: FileRead.Error("فایل قابل خواندن نیست.")
        } catch (e: Exception) {
            FileRead.Error("خطا در خواندن فایل: ${e.message ?: "نامشخص"}")
        }
    }

    private fun displayName(uri: Uri): String {
        return try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) ?: uri.lastPathSegment ?: "questions.json"
                else uri.lastPathSegment ?: "questions.json"
            } ?: (uri.lastPathSegment ?: "questions.json")
        } catch (e: Exception) {
            uri.lastPathSegment ?: "questions.json"
        }
    }

    fun cancelPreview() = local.update { it.copy(preview = null) }

    fun confirmImport() {
        val preview = local.value.preview ?: return
        val profileId = profileIdFlow.value
        if (profileId == null || preview.targetProfileId != profileId || preview.stale) {
            local.update { it.copy(preview = null, message = "پروفایل مقصد تغییر کرده است؛ فایل را دوباره انتخاب کنید.") }
            return
        }
        viewModelScope.launch {
            local.update { it.copy(busy = true) }
            when (val outcome = container.bankRepository.importQuestions(profileId, preview.plan, System.currentTimeMillis())) {
                is ImportOutcome.Success -> local.update {
                    it.copy(busy = false, preview = null, message = "${outcome.inserted} سوال با موفقیت به بانک افزوده شد.")
                }
                ImportOutcome.BlockedByActiveExam -> local.update {
                    it.copy(busy = false, preview = null, message = "تا زمانی که آزمون در جریان است نمی‌توان بانک را تغییر داد. ابتدا آزمون را تمام یا دور بریزید.")
                }
                ImportOutcome.IdConflict -> local.update {
                    it.copy(busy = false, preview = null, message = "شمارهٔ سوالات با بانک فعلی تداخل پیدا کرد؛ فایل را دوباره انتخاب کنید.")
                }
                is ImportOutcome.Failure -> local.update { it.copy(busy = false, message = outcome.message) }
            }
        }
    }

    fun renameBank(title: String) {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch { container.profileRepository.renameBank(profileId, title) }
    }

    fun deleteTopic(topic: String) {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch {
            when (val outcome = container.bankRepository.deleteTopic(profileId, topic, System.currentTimeMillis())) {
                is BankMutationOutcome.Success -> local.update { it.copy(message = "مبحث «$topic» با ${outcome.affected} سوال حذف شد. از دکمهٔ بازگردانی می‌توانید برگردانید.") }
                BankMutationOutcome.BlockedByActiveExam -> local.update { it.copy(message = "در زمان آزمون فعال، بانک قابل تغییر نیست.") }
                BankMutationOutcome.NothingToDo -> local.update { it.copy(message = "سوالی در این مبحث نیست.") }
                is BankMutationOutcome.Failure -> local.update { it.copy(message = outcome.message) }
            }
        }
    }

    fun clearBank() {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch {
            when (val outcome = container.bankRepository.clearBank(profileId, System.currentTimeMillis())) {
                is BankMutationOutcome.Success -> local.update { it.copy(message = "کل بانک (${outcome.affected} سوال) پاک شد. از دکمهٔ بازگردانی می‌توانید برگردانید.") }
                BankMutationOutcome.BlockedByActiveExam -> local.update { it.copy(message = "در زمان آزمون فعال، بانک قابل تغییر نیست.") }
                BankMutationOutcome.NothingToDo -> local.update { it.copy(message = "بانک خالی است.") }
                is BankMutationOutcome.Failure -> local.update { it.copy(message = outcome.message) }
            }
        }
    }

    fun undo() {
        val profileId = profileIdFlow.value ?: return
        viewModelScope.launch {
            when (val outcome = container.bankRepository.undoLast(profileId)) {
                is UndoOutcome.Success -> local.update { it.copy(message = "آخرین تغییر بانک بازگردانی شد.") }
                UndoOutcome.NothingToUndo -> local.update { it.copy(message = "چیزی برای بازگردانی نیست.") }
                UndoOutcome.BlockedByActiveExam -> local.update { it.copy(message = "در زمان آزمون فعال، بازگردانی بانک ممکن نیست.") }
                is UndoOutcome.Failure -> local.update { it.copy(message = outcome.message) }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, resolver: ContentResolver): ViewModelProvider.Factory = viewModelFactory {
            initializer { BankViewModel(container, resolver) }
        }
    }
}
