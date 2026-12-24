package com.kianquiz.app.data.transfer

import com.kianquiz.app.domain.Digits
import com.kianquiz.app.domain.GENERAL_TOPIC
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** One validated question from a question JSON file (no IDs assigned yet). */
data class ParsedQuestion(
    val index: Int,
    val sourceId: Int?,
    val topic: String,
    val source: String,
    val stem: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val correctionNote: String
)

data class ImportItemError(val index: Int, val field: String?, val message: String)

sealed interface ImportParseResult {
    data class Success(val items: List<ParsedQuestion>) : ImportParseResult
    data class Failure(val errors: List<ImportItemError>) : ImportParseResult
}

data class PlannedQuestion(
    val displayId: Int,
    val topic: String,
    val source: String,
    val stem: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val correctionNote: String,
    val reassigned: Boolean
)

data class ImportPlan(
    val items: List<PlannedQuestion>,
    val reassignedCount: Int
) {
    val total: Int get() = items.size
}

/**
 * Strict data-only parser for question JSON files. Accepts UTF-8 with optional BOM and a nonempty
 * top-level JSON array. Rejects Markdown fences, JavaScript declarations/literals and Telegram text.
 */
object QuestionImportCodec {

    const val MAX_BYTES = 20 * 1024 * 1024
    const val MAX_ITEMS = 20_000

    private val json = Json { ignoreUnknownKeys = true; isLenient = false }

    fun decodeUtf8(raw: ByteArray): String {
        val offset = if (raw.size >= 3 && raw[0] == 0xEF.toByte() && raw[1] == 0xBB.toByte() && raw[2] == 0xBF.toByte()) 3 else 0
        return String(raw, offset, raw.size - offset, Charsets.UTF_8)
    }

    fun parse(bytes: ByteArray, defaultTopic: String): ImportParseResult {
        if (bytes.size > MAX_BYTES) {
            return ImportParseResult.Failure(listOf(ImportItemError(-1, null, "حجم فایل بیش از حد مجاز (۲۰ مگابایت) است.")))
        }
        return parseText(decodeUtf8(bytes), defaultTopic)
    }

    fun parseText(rawText: String, defaultTopic: String): ImportParseResult {
        val text = Digits.stripInvisible(rawText).trim()
        if (text.isEmpty()) {
            return ImportParseResult.Failure(listOf(ImportItemError(-1, null, "فایل خالی است.")))
        }
        if (text.startsWith("```")) {
            return ImportParseResult.Failure(listOf(ImportItemError(-1, null, "فایل باید JSON خالص باشد؛ بلوک Markdown پذیرفته نمی‌شود.")))
        }
        val element: JsonElement = try {
            json.parseToJsonElement(text)
        } catch (e: Exception) {
            return ImportParseResult.Failure(listOf(ImportItemError(-1, null, "ساختار JSON نامعتبر است. فایل باید یک آرایهٔ JSON خالص از سوالات باشد.")))
        }
        if (element !is JsonArray) {
            return ImportParseResult.Failure(listOf(ImportItemError(-1, null, "داده باید یک آرایهٔ JSON از سوالات ([ ... ]) باشد.")))
        }
        if (element.isEmpty()) {
            return ImportParseResult.Failure(listOf(ImportItemError(-1, null, "آرایهٔ سوالات خالی است.")))
        }
        if (element.size > MAX_ITEMS) {
            return ImportParseResult.Failure(listOf(ImportItemError(-1, null, "تعداد سوالات بیش از حد مجاز (۲۰٬۰۰۰ مورد) است.")))
        }

        val fallbackTopic = defaultTopic.trim().ifEmpty { GENERAL_TOPIC }
        val items = ArrayList<ParsedQuestion>(element.size)
        val errors = ArrayList<ImportItemError>()

        element.forEachIndexed { index, el ->
            if (el !is JsonObject) {
                errors.add(ImportItemError(index, null, "مورد باید یک شیء JSON باشد."))
                return@forEachIndexed
            }
            val itemErrors = ArrayList<ImportItemError>()

            val stem = readText(el, "question", index, itemErrors, required = true) ?: ""

            val optsEl = el["options"]
            val options = mutableListOf<String>()
            if (optsEl !is JsonArray) {
                itemErrors.add(ImportItemError(index, "options", "فیلد options باید آرایه‌ای از رشته‌ها باشد."))
            } else {
                optsEl.forEachIndexed { oi, oEl ->
                    if (oEl !is JsonPrimitive || !oEl.isString) {
                        itemErrors.add(ImportItemError(index, "options[$oi]", "گزینه باید رشتهٔ متنی باشد."))
                    } else {
                        options.add(oEl.content)
                    }
                }
                if (optsEl.size < 2) {
                    itemErrors.add(ImportItemError(index, "options", "حداقل دو گزینه لازم است."))
                }
                options.forEachIndexed { oi, o ->
                    if (o.isBlank()) itemErrors.add(ImportItemError(index, "options[$oi]", "متن گزینه نباید خالی باشد."))
                }
            }

            var correctIndex: Int? = null
            val ciEl = el["correctIndex"]
            when {
                ciEl == null || ciEl is JsonNull -> itemErrors.add(ImportItemError(index, "correctIndex", "فیلد correctIndex الزامی است."))
                ciEl is JsonPrimitive && ciEl.isString -> {
                    val parsed = Digits.parseIntLoose(ciEl.content)
                    if (parsed == null) itemErrors.add(ImportItemError(index, "correctIndex", "correctIndex باید عدد صحیح باشد."))
                    else correctIndex = parsed
                }
                ciEl is JsonPrimitive && ciEl.booleanOrNull != null -> itemErrors.add(ImportItemError(index, "correctIndex", "correctIndex باید عدد صحیح باشد، نه مقدار منطقی."))
                ciEl is JsonPrimitive -> {
                    val i = ciEl.intOrNull
                    if (i != null && ciEl.content.trim().toIntOrNull() != null) correctIndex = i
                    else itemErrors.add(ImportItemError(index, "correctIndex", "correctIndex باید عدد صحیح باشد (نه اعشاری)."))
                }
                else -> itemErrors.add(ImportItemError(index, "correctIndex", "correctIndex باید عدد صحیح باشد."))
            }
            val ci = correctIndex
            if (ci != null && (ci < 0 || ci >= options.size)) {
                itemErrors.add(ImportItemError(index, "correctIndex", "شمارهٔ گزینهٔ صحیح خارج از محدوده است."))
            }

            var sourceId: Int? = null
            val idEl = el["id"]
            if (idEl != null && idEl !is JsonNull) {
                when {
                    idEl is JsonPrimitive && idEl.isString -> {
                        val parsed = Digits.parseIntLoose(idEl.content)
                        if (parsed == null) itemErrors.add(ImportItemError(index, "id", "id باید عدد صحیح باشد.")) else sourceId = parsed
                    }
                    idEl is JsonPrimitive && idEl.booleanOrNull != null ->
                        itemErrors.add(ImportItemError(index, "id", "id باید عدد صحیح باشد."))
                    idEl is JsonPrimitive -> {
                        val i = idEl.intOrNull
                        if (i != null && idEl.content.trim().toIntOrNull() != null) sourceId = i
                        else itemErrors.add(ImportItemError(index, "id", "id باید عدد صحیح باشد."))
                    }
                    else -> itemErrors.add(ImportItemError(index, "id", "id باید عدد صحیح باشد."))
                }
            }

            val topicRaw = readText(el, "topic", index, itemErrors, required = false)
            val source = readText(el, "source", index, itemErrors, required = false) ?: ""
            val explanation = readText(el, "explanation", index, itemErrors, required = false) ?: ""
            val correction = readText(el, "correctionNote", index, itemErrors, required = false) ?: ""

            if (stem.isBlank()) itemErrors.add(ImportItemError(index, "question", "متن سوال نباید خالی باشد."))

            if (itemErrors.isEmpty()) {
                items.add(
                    ParsedQuestion(
                        index = index,
                        sourceId = sourceId,
                        topic = topicRaw?.trim().orEmpty().ifEmpty { fallbackTopic },
                        source = source.trim(),
                        stem = stem.trim(),
                        options = options.map { it.trim() },
                        correctIndex = ci ?: 0,
                        explanation = explanation,
                        correctionNote = correction
                    )
                )
            }
            errors.addAll(itemErrors)
        }

        if (errors.isNotEmpty()) {
            val sorted = errors.distinct().sortedWith(compareBy({ it.index }, { it.field ?: "" }))
            return ImportParseResult.Failure(sorted.take(100))
        }
        return ImportParseResult.Success(items)
    }

    private fun readText(o: JsonObject, key: String, index: Int, errors: MutableList<ImportItemError>, required: Boolean): String? {
        val el = o[key]
        if (el == null || el is JsonNull) {
            if (required) errors.add(ImportItemError(index, key, "فیلد $key الزامی است."))
            return null
        }
        return when {
            el is JsonPrimitive && el.isString -> el.content
            el is JsonPrimitive && el.booleanOrNull != null -> {
                errors.add(ImportItemError(index, key, "فیلد $key باید رشتهٔ متنی باشد.")); null
            }
            el is JsonPrimitive -> {
                errors.add(ImportItemError(index, key, "فیلد $key باید رشتهٔ متنی باشد.")); null
            }
            else -> {
                errors.add(ImportItemError(index, key, "فیلد $key باید رشتهٔ متنی باشد.")); null
            }
        }
    }

    /**
     * Plans final display IDs for a validated batch against the destination bank.
     * @param existingDisplayIds display IDs currently present in the bank
     * @param maxAllocatedId highest display ID ever allocated in this profile
     */
    fun plan(items: List<ParsedQuestion>, existingDisplayIds: Set<Int>, maxAllocatedId: Int, autoNumbering: Boolean): ImportPlan {
        val used = existingDisplayIds.toMutableSet()
        var nextNumber = maxOf(maxAllocatedId, existingDisplayIds.maxOrNull() ?: 0) + 1

        fun allocate(): Int {
            while (used.contains(nextNumber)) nextNumber++
            val id = nextNumber
            used.add(id)
            nextNumber++
            return id
        }

        val planned = ArrayList<PlannedQuestion>(items.size)
        for (item in items) {
            val finalId: Int
            val reassigned: Boolean
            if (autoNumbering) {
                finalId = allocate()
                reassigned = item.sourceId != finalId
            } else {
                val candidate = item.sourceId
                if (candidate != null && candidate > 0 && !used.contains(candidate)) {
                    finalId = candidate
                    used.add(candidate)
                    reassigned = false
                } else {
                    finalId = allocate()
                    reassigned = true
                }
            }
            planned.add(
                PlannedQuestion(
                    displayId = finalId,
                    topic = item.topic,
                    source = item.source,
                    stem = item.stem,
                    options = item.options,
                    correctIndex = item.correctIndex,
                    explanation = item.explanation,
                    correctionNote = item.correctionNote,
                    reassigned = reassigned
                )
            )
        }
        return ImportPlan(planned, planned.count { it.reassigned })
    }

    data class MultiFileParse(val items: List<ParsedQuestion>, val errors: List<String>)

    /**
     * Parses several selected files as one batch. Any invalid file rejects the whole batch
     * (empty items), matching the transactional import: invalid batches write zero rows.
     */
    fun parseFiles(files: List<Pair<String, ByteArray>>, defaultTopic: String): MultiFileParse {
        val items = ArrayList<ParsedQuestion>()
        val errors = ArrayList<String>()
        for ((name, bytes) in files) {
            when (val parsed = parse(bytes, defaultTopic)) {
                is ImportParseResult.Failure -> {
                    parsed.errors.take(4).forEach { e ->
                        val where = if (e.index >= 0) "مورد ${e.index + 1}${e.field?.let { " ($it)" } ?: ""}" else "فایل"
                        errors.add("$name → $where: ${e.message}")
                    }
                }
                is ImportParseResult.Success -> items.addAll(parsed.items)
            }
        }
        if (errors.isNotEmpty()) return MultiFileParse(emptyList(), errors)
        if (items.size > MAX_ITEMS) {
            return MultiFileParse(emptyList(), listOf("تعداد کل سوالات (${items.size}) بیش از حد مجاز (۲۰٬۰۰۰) است."))
        }
        return MultiFileParse(items, emptyList())
    }
}
