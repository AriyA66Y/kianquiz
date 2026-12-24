package com.kianquiz.app.domain

import java.util.Locale

data class FilterCriteria(
    val topics: Set<String> = emptySet(),
    val source: String? = null, // null = all
    val status: StatusFilter = StatusFilter.ALL,
    val search: String = ""
)

data class FilterContext(
    val passNum: Int,
    val passCount: Int,
    val entries: Map<String, PassEntry> = emptyMap(),       // active pass
    val prevEntries: Map<String, PassEntry> = emptyMap(),   // previous pass (passNum - 1)
    val notes: Map<String, String> = emptyMap(),
    val explanationPlainText: (Question) -> String = { it.explanation }
)

object QuestionFilter {

    fun matches(q: Question, criteria: FilterCriteria, ctx: FilterContext, ignoreUnanswered: Boolean = false): Boolean {
        if (criteria.topics.isNotEmpty() && q.topic !in criteria.topics) return false
        if (criteria.source != null && q.source != criteria.source) return false

        val entry = ctx.entries[q.id] ?: PassEntry()
        when (criteria.status) {
            StatusFilter.ALL -> {}
            StatusFilter.UNANSWERED -> if (!ignoreUnanswered && entry.isAnswered()) return false
            StatusFilter.WRONG -> if (entry.status != PassStatus.WRONG) return false
            StatusFilter.FLAGGED -> if (!entry.flagged) return false
            StatusFilter.HAS_NOTE -> if ((ctx.notes[q.id] ?: "").isBlank()) return false
            StatusFilter.PREV_WEAK -> {
                if (ctx.passNum <= 1) return false
                val prev = ctx.prevEntries[q.id] ?: PassEntry()
                if (prev.status != PassStatus.WRONG && !prev.flagged) return false
            }
            StatusFilter.CORRECTION -> if (q.correctionNote.isBlank()) return false
        }

        val query = normalizeForSearch(criteria.search).trim()
        if (query.isNotEmpty()) {
            val note = normalizeForSearch(ctx.notes[q.id] ?: "")
            val hay = buildString {
                append(Digits.toFa(q.displayId)); append(' ')
                append(q.displayId); append(' ')
                append(normalizeForSearch(q.topic)); append(' ')
                append(normalizeForSearch(q.source)); append(' ')
                append(normalizeForSearch(q.stem)); append(' ')
                q.options.forEach { append(normalizeForSearch(it)); append(' ') }
                append(normalizeForSearch(ctx.explanationPlainText(q))); append(' ')
                append(normalizeForSearch(q.correctionNote)); append(' ')
                append(note)
            }
            if (!hay.contains(query)) return false
        }
        return true
    }

    fun normalizeForSearch(s: String?): String =
        Digits.stripInvisible(Digits.normalize(s ?: ""))
            .replace('\u00A0', ' ')
            .replace('ي', 'ی').replace('ى', 'ی')
            .replace('ك', 'ک').replace('ة', 'ه')
            .lowercase(Locale.ROOT)
}
