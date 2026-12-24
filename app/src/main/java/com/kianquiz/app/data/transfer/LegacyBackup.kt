package com.kianquiz.app.data.transfer

import com.kianquiz.app.domain.ALLOWED_PAGE_SIZES
import com.kianquiz.app.domain.Digits
import com.kianquiz.app.domain.MAX_PASSES
import com.kianquiz.app.domain.MIN_PASSES
import com.kianquiz.app.domain.Question
import com.kianquiz.app.domain.SortMode
import com.kianquiz.app.domain.ThemeMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

data class LegacyEntry(val selected: Int?, val status: String?, val flagged: Boolean)

data class LegacyState(
    val storageKey: String?,
    val exportedAt: String?,
    val passes: Map<Int, Map<String, LegacyEntry>>,
    val notes: Map<String, String>,
    val eliminated: Map<String, List<Int>>,
    val shuffledIds: List<String>,
    val activePass: Int?,
    val passCount: Int?,
    val pageSize: Int?,
    val sortMode: String?,
    val theme: String?,
    val lastQuestionId: String?,
    val hasExamSession: Boolean,
    val changesSinceBackup: Long?
)

sealed interface LegacyDecodeResult {
    data class Success(val state: LegacyState) : LegacyDecodeResult
    data class Failure(val message: String) : LegacyDecodeResult
}

data class LegacyMappedPass(val passNumber: Int, val questionId: String, val selected: Int?, val status: String?, val flagged: Boolean)
data class LegacyMappedNote(val questionId: String, val text: String)

data class LegacyMapping(
    val passes: List<LegacyMappedPass>,
    val notes: List<LegacyMappedNote>,
    val eliminations: List<Pair<String, Int>>,
    val shuffle: List<Pair<String, Int>>,
    val lastQuestionId: String?,
    val matchedQuestions: Set<Int>,
    val missingRefs: Int,
    val invalidOptionRefs: Int,
    val skippedNotes: Int,
    val skippedEliminations: Int,
    val skippedShuffle: Int,
    val legacyExamNotResumed: Boolean
)

data class LegacyPreview(
    val storageKey: String?,
    val exportedAt: String?,
    val mapping: LegacyMapping,
    val passCount: Int,
    val activePass: Int,
    val pageSize: Int?,
    val sortMode: String?,
    val theme: String?,
    val hasExamSession: Boolean
) {
    val canRestore: Boolean get() = mapping.matchedQuestions.isNotEmpty()
}

/** Parses the old browser progress JSON and maps it by displayed question number, never by position. */
object LegacyBackupCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(bytes: ByteArray): LegacyDecodeResult {
        if (bytes.size > 32 * 1024 * 1024) return LegacyDecodeResult.Failure("حجم فایل بیش از حد مجاز است.")
        val text = QuestionImportCodec.decodeUtf8(bytes).trim()
        if (text.isEmpty()) return LegacyDecodeResult.Failure("فایل خالی است.")
        val root = try { json.parseToJsonElement(text) } catch (e: Exception) {
            return LegacyDecodeResult.Failure("ساختار JSON این فایل معتبر نیست.")
        }
        if (root !is JsonObject) return LegacyDecodeResult.Failure("فایل پیشرفت باید یک شیء JSON باشد.")
        val dataEl = root["data"]
        val data = if (dataEl is JsonObject) dataEl else root
        val passesEl = data["passes"]
        if (passesEl == null || passesEl !is JsonObject) {
            return LegacyDecodeResult.Failure("این فایل شامل «passes» نیست؛ فایل پیشرفت نسخهٔ قدیمی نیست. (پشتیبان بومی را از بخش بازگردانی بومی استفاده کنید.)")
        }
        val passes = LinkedHashMap<Int, Map<String, LegacyEntry>>()
        for ((passKey, passVal) in passesEl) {
            val passNum = Digits.parseIntLoose(passKey) ?: continue
            if (passNum < 1 || passNum > MAX_PASSES) continue
            if (passVal !is JsonObject) continue
            val map = LinkedHashMap<String, LegacyEntry>()
            for ((qid, entryEl) in passVal) {
                if (entryEl !is JsonObject) continue
                val selected = intOrNull(entryEl["selected"])
                val status = (entryEl["status"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                val flagged = (entryEl["flagged"] as? JsonPrimitive)?.booleanOrNull ?: false
                map[qid] = LegacyEntry(selected, status, flagged)
            }
            passes[passNum] = map
        }
        val notes = LinkedHashMap<String, String>()
        (data["notes"] as? JsonObject)?.forEach { (k, v) -> if (v is JsonPrimitive && v.isString) notes[k] = v.content }
        val eliminated = LinkedHashMap<String, List<Int>>()
        (data["eliminated"] as? JsonObject)?.forEach { (k, v) ->
            if (v is JsonArray) eliminated[k] = v.mapNotNull { intOrNull(it) }
        }
        val shuffled = (data["shuffledIds"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList()
        val state = LegacyState(
            storageKey = (root["storageKey"] as? JsonPrimitive)?.content ?: (data["storageKey"] as? JsonPrimitive)?.content,
            exportedAt = (root["exportedAt"] as? JsonPrimitive)?.content,
            passes = passes,
            notes = notes,
            eliminated = eliminated,
            shuffledIds = shuffled,
            activePass = intOrNull(data["activePass"]),
            passCount = intOrNull(data["passCount"]),
            pageSize = intOrNull(data["pageSize"]),
            sortMode = (data["sortMode"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
            theme = (data["theme"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
            lastQuestionId = (data["lastQuestionId"] as? JsonPrimitive)?.content,
            hasExamSession = data["examSession"] is JsonObject,
            changesSinceBackup = ((data["changesSinceBackup"] as? JsonPrimitive)?.intOrNull)?.toLong()
        )
        return LegacyDecodeResult.Success(state)
    }

    private fun intOrNull(el: JsonElement?): Int? {
        val p = el as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        return p.intOrNull ?: Digits.parseIntLoose(p.content)
    }

    fun preview(state: LegacyState, bank: List<Question>): LegacyPreview {
        val mapping = map(state, bank)
        val maxPassInEntries = state.passes.keys.maxOrNull() ?: 0
        val passCount = (state.passCount ?: maxPassInEntries).coerceIn(MIN_PASSES, MAX_PASSES).coerceAtLeast(maxPassInEntries.coerceAtMost(MAX_PASSES))
        val activePass = (state.activePass ?: 1).coerceIn(1, passCount)
        val pageSize = state.pageSize?.takeIf { it in ALLOWED_PAGE_SIZES }
        val sortMode = state.sortMode?.takeIf { runCatching { SortMode.valueOf(it) }.isSuccess }
        val theme = state.theme?.takeIf { runCatching { ThemeMode.valueOf(it.uppercase()) }.isSuccess }
        return LegacyPreview(
            storageKey = state.storageKey,
            exportedAt = state.exportedAt,
            mapping = mapping,
            passCount = passCount,
            activePass = activePass,
            pageSize = pageSize,
            sortMode = sortMode,
            theme = theme,
            hasExamSession = state.hasExamSession
        )
    }

    fun map(state: LegacyState, bank: List<Question>): LegacyMapping {
        val byNumber = bank.associateBy { it.displayId }
        val matched = LinkedHashSet<Int>()
        var missing = 0
        var invalidOptions = 0
        val passes = ArrayList<LegacyMappedPass>()
        for ((passNum, entries) in state.passes) {
            for ((rawId, entry) in entries) {
                val number = Digits.parseIntLoose(rawId)
                if (number == null) { missing++; continue }
                val q = byNumber[number]
                if (q == null) { missing++; continue }
                matched.add(number)
                val validSelected = entry.selected?.takeIf { it in q.options.indices }
                if (entry.selected != null && validSelected == null) invalidOptions++
                passes.add(LegacyMappedPass(passNum, q.id, validSelected, entry.status, entry.flagged))
            }
        }
        val notes = ArrayList<LegacyMappedNote>()
        var skippedNotes = 0
        for ((rawId, text) in state.notes) {
            val number = Digits.parseIntLoose(rawId)
            val q = number?.let { byNumber[it] }
            if (q == null) { skippedNotes++; continue }
            matched.add(number!!)
            notes.add(LegacyMappedNote(q.id, text))
        }
        val elims = ArrayList<Pair<String, Int>>()
        var skippedElims = 0
        for ((rawId, indices) in state.eliminated) {
            val number = Digits.parseIntLoose(rawId)
            val q = number?.let { byNumber[it] }
            if (q == null) { skippedElims++; continue }
            matched.add(number!!)
            indices.forEach { idx -> if (idx in q.options.indices) elims.add(q.id to idx) else skippedElims++ }
        }
        val shuffle = ArrayList<Pair<String, Int>>()
        var skippedShuffle = 0
        state.shuffledIds.forEachIndexed { index, rawId ->
            val number = Digits.parseIntLoose(rawId)
            val q = number?.let { byNumber[it] }
            if (q == null) skippedShuffle++ else shuffle.add(q.id to index)
        }
        val lastNumber = Digits.parseIntLoose(state.lastQuestionId)
        val lastId = lastNumber?.let { byNumber[it]?.id }
        return LegacyMapping(
            passes = passes,
            notes = notes,
            eliminations = elims,
            shuffle = shuffle,
            lastQuestionId = lastId,
            matchedQuestions = matched,
            missingRefs = missing,
            invalidOptionRefs = invalidOptions,
            skippedNotes = skippedNotes,
            skippedEliminations = skippedElims,
            skippedShuffle = skippedShuffle,
            legacyExamNotResumed = state.hasExamSession
        )
    }
}
