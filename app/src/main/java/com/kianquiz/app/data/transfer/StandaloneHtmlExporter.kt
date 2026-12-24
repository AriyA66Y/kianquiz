package com.kianquiz.app.data.transfer

import com.kianquiz.app.domain.PassEntry
import com.kianquiz.app.domain.Question
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.Instant
import java.util.UUID

data class HtmlExportData(
    val title: String,
    val questions: List<Question>,
    val passCount: Int = 3,
    val activePass: Int = 1,
    val pageSize: Int = 50,
    val sortMode: String = "ORIGINAL",
    val theme: String = "SYSTEM",
    val passes: Map<Int, Map<String, PassEntry>> = emptyMap(),
    val notes: Map<String, String> = emptyMap(),
    val eliminations: Map<String, Set<Int>> = emptyMap(),
    val lastQuestionId: String? = null,
    val storageKey: String = "kianquiz_" + UUID.randomUUID().toString()
)

/**
 * Renders the offline standalone HTML export from the checked-in export-only template.
 * The payload is embedded in a dedicated inert JSON block; characters that could terminate the
 * script element or inject markup are unicode-escaped.
 */
object StandaloneHtmlExporter {

    const val PLACEHOLDER = "__KIANKUZ_PAYLOAD__"

    fun render(template: String, data: HtmlExportData, includeState: Boolean): String {
        require(template.contains(PLACEHOLDER)) { "template is missing the payload placeholder" }
        val idToNumber = data.questions.associate { it.id to it.displayId }

        val payloadJson = buildJsonObject {
            put("storageKey", data.storageKey)
            put("title", data.title)
            put("exportedAt", Instant.now().toString())
            put("passCount", data.passCount)
            put("activePass", data.activePass)
            put("pageSize", data.pageSize)
            put("sortMode", data.sortMode)
            put("theme", data.theme)
            putJsonArray("questions") {
                data.questions.forEach { q ->
                    addJsonObject {
                        put("id", q.displayId)
                        put("topic", q.topic)
                        put("source", q.source)
                        put("question", q.stem)
                        putJsonArray("options") { q.options.forEach { add(it) } }
                        put("correctIndex", q.correctIndex)
                        put("explanation", q.explanation)
                        put("correctionNote", q.correctionNote)
                    }
                }
            }
            if (includeState) {
                putJsonObject("state") {
                    putJsonObject("passes") {
                        data.passes.forEach { (pass, entries) ->
                            putJsonObject(pass.toString()) {
                                entries.forEach { (qid, e) ->
                                    val number = idToNumber[qid] ?: return@forEach
                                    putJsonObject(number.toString()) {
                                        if (e.selected != null) put("selected", e.selected) else put("selected", kotlinx.serialization.json.JsonNull)
                                        put("status", e.status?.name?.lowercase() ?: "")
                                        put("flagged", e.flagged)
                                    }
                                }
                            }
                        }
                    }
                    putJsonObject("notes") {
                        data.notes.forEach { (qid, text) -> idToNumber[qid]?.let { put(it.toString(), text) } }
                    }
                    putJsonObject("eliminated") {
                        data.eliminations.forEach { (qid, set) ->
                            idToNumber[qid]?.let { number -> putJsonArray(number.toString()) { set.sorted().forEach { add(it) } } }
                        }
                    }
                    data.lastQuestionId?.let { id -> idToNumber[id]?.let { put("lastQuestionId", it.toString()) } }
                }
            }
        }

        val raw = payloadJson.toString()
        val safe = raw
            .replace("<", unicodeEscape('<'))
            .replace(">", unicodeEscape('>'))
            .replace("&", unicodeEscape('&'))
            .replace(Char(0x2028).toString(), unicodeEscape(Char(0x2028)))
            .replace(Char(0x2029).toString(), unicodeEscape(Char(0x2029)))
        return template.replace(PLACEHOLDER, safe)
    }

    private val backslash: String = Char(92).toString()

    private fun unicodeEscape(c: Char): String =
        backslash + "u" + c.code.toString(16).padStart(4, '0')
}
