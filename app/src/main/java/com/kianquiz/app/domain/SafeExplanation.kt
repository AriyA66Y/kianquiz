package com.kianquiz.app.domain

/** One styled run of native text produced from user-authored explanation markup. */
data class TextRun(val text: String, val bold: Boolean = false, val italic: Boolean = false)

sealed class TextBlock {
    data class Paragraph(val runs: List<TextRun>) : TextBlock()
    data class ListItem(val ordered: Boolean, val marker: String, val runs: List<TextRun>) : TextBlock()
}

/** Section kinds recognised in authored explanations (mirrors the HTML prototype markers). */
enum class ExplanationSectionKind { PLAIN, CLINICAL, OTHERS, GOLDEN }

data class ExplanationSection(val kind: ExplanationSectionKind, val blocks: List<TextBlock>)

/**
 * Non-executing projection for user-authored explanation text.
 * Accepts multiline plain text and a small allow-list of formatting (paragraphs, line breaks,
 * lists, bold/italic, table row/cell breaks). Scripts, styles, links, images, iframes and all other
 * markup are never executed, fetched or rendered as interactive content; they are reduced to safe
 * text. Search and print use the same projection. A small text-only treatment is used for tables.
 */
object SafeExplanation {

    private val SCRIPT_STYLE = Regex(
        """<\s*(script|style)\b[^>]*>.*?<\s*/\s*\1\s*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val LINE_BREAK = Regex("""<\s*br\s*/?\s*>|<\s*/\s*(p|div|li|tr|h[1-6])\s*>""", RegexOption.IGNORE_CASE)
    private val CELL_BREAK = Regex("""<\s*(td|th)\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val BOLD_TAG = Regex("""<\s*(b|strong)\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val ITALIC_TAG = Regex("""<\s*(i|em)\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("""<[^>]*>""")
    private val LIST_ITEM_MARKER = Regex("""^\s*(?:\d+[.)]|[•\-*])\s+""")
    private val SECTION_CLINICAL = Regex("""💡\s*تحلیل\s*بالینی\s*:?""")
    private val SECTION_OTHERS = Regex("""🔍\s*بررسی\s*سایر[\s\u200c]*گزینه[\s\u200c]*ها\s*:?""")
    private val SECTION_GOLDEN = Regex("""💎\s*نکته\u0654?\s*طلایی\s*:?""")
    private val SECTION_MARKERS = listOf(
        SECTION_CLINICAL to ExplanationSectionKind.CLINICAL,
        SECTION_OTHERS to ExplanationSectionKind.OTHERS,
        SECTION_GOLDEN to ExplanationSectionKind.GOLDEN
    )

    fun isBlank(raw: String?): Boolean = parseBlocks(raw).isEmpty()

    /** Safe plain text for search and print (markup removed, line structure preserved). */
    fun plainText(raw: String?): String {
        val blocks = parseBlocks(raw)
        if (blocks.isEmpty()) return ""
        return blocks.joinToString("\n") { block ->
            when (block) {
                is TextBlock.Paragraph -> block.runs.joinToString("") { it.text }
                is TextBlock.ListItem -> "${block.marker} ${block.runs.joinToString("") { it.text }}"
            }
        }
    }

    fun parseBlocks(raw: String?): List<TextBlock> {
        if (raw.isNullOrBlank()) return emptyList()
        return blocksFromSanitized(sanitize(raw))
    }

    /**
     * Splits an explanation into styled sections headed by the markers used by the original
     * HTML prototype: 💡 تحلیل بالینی, 🔍 بررسی سایر گزینه‌ها and 💎 نکتهٔ طلایی.
     * Text without any marker is returned as a single PLAIN section. Marker text is removed
     * from the section body.
     */
    fun parseSections(raw: String?): List<ExplanationSection> {
        if (raw.isNullOrBlank()) return emptyList()
        val sanitized = sanitize(raw)
        val found = SECTION_MARKERS.mapNotNull { (regex, kind) ->
            regex.find(sanitized)?.let { Triple(it.range.first, it.range.last + 1, kind) }
        }.sortedBy { it.first }
        if (found.isEmpty()) {
            val blocks = blocksFromSanitized(sanitized)
            return if (blocks.isEmpty()) emptyList() else listOf(ExplanationSection(ExplanationSectionKind.PLAIN, blocks))
        }
        val sections = mutableListOf<ExplanationSection>()
        val prefix = blocksFromSanitized(sanitized.substring(0, found.first().first))
        if (prefix.isNotEmpty()) sections.add(ExplanationSection(ExplanationSectionKind.PLAIN, prefix))
        found.forEachIndexed { i, (start, end, kind) ->
            val stop = if (i + 1 < found.size) found[i + 1].first else sanitized.length
            val blocks = blocksFromSanitized(sanitized.substring(end, stop))
            if (blocks.isNotEmpty()) sections.add(ExplanationSection(kind, blocks))
        }
        return sections
    }

    private fun sanitize(raw: String): String {
        val src = Digits.stripInvisible(raw).replace(SCRIPT_STYLE, " ")
        // Bold/italic: keep markers in-band so nesting is preserved, then closing tag clears.
        return src
            .replace(BOLD_TAG, "\u0001")
            .replace(Regex("""<\s*/\s*(b|strong)\b[^>]*>""", RegexOption.IGNORE_CASE), "\u0002")
            .replace(ITALIC_TAG, "\u0003")
            .replace(Regex("""<\s*/\s*(i|em)\b[^>]*>""", RegexOption.IGNORE_CASE), "\u0004")
            .replace(CELL_BREAK, " | ")
            .replace(LINE_BREAK, "\n")
            .replace(TAG, "")
    }

    private fun blocksFromSanitized(withMarkers: String): List<TextBlock> {
        val blocks = mutableListOf<TextBlock>()
        for (rawLine in withMarkers.split('\n')) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val runs = parseRuns(line)
            val plain = runs.joinToString("") { it.text }.trim()
            val listMatch = LIST_ITEM_MARKER.find(plain)
            if (listMatch != null) {
                val marker = listMatch.value.trim()
                val ordered = marker.first().isDigit()
                val strippedPlain = plain.substring(listMatch.range.last + 1)
                blocks.add(TextBlock.ListItem(ordered, if (ordered) marker else "•", listOf(TextRun(strippedPlain))))
            } else {
                blocks.add(TextBlock.Paragraph(runs))
            }
        }
        return blocks
    }

    private fun parseRuns(text: String): List<TextRun> {
        val out = mutableListOf<TextRun>()
        var bold = false
        var italic = false
        val buf = StringBuilder()
        fun flush() {
            if (buf.isNotEmpty()) {
                out.add(TextRun(buf.toString(), bold, italic))
                buf.clear()
            }
        }
        for (ch in text) {
            when (ch) {
                '\u0001' -> { flush(); bold = true }
                '\u0002' -> { flush(); bold = false }
                '\u0003' -> { flush(); italic = true }
                '\u0004' -> { flush(); italic = false }
                else -> buf.append(ch)
            }
        }
        flush()
        return out
    }
}
