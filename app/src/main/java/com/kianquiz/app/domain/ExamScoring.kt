package com.kianquiz.app.domain

import kotlin.math.floor

data class ExamScore(
    val total: Int,
    val correct: Int,
    val wrong: Int,
    val unanswered: Int,
    val rawPercent: Double,
    val negativePercent: Double
)

object ExamScoring {

    /** Scores a blind attempt over the frozen question IDs. Selections map questionId -> option index. */
    fun score(questionsById: Map<String, Question>, orderedQuestionIds: List<String>, selections: Map<String, Int>): ExamScore {
        val total = orderedQuestionIds.size
        var correct = 0
        var wrong = 0
        var unanswered = 0
        for (id in orderedQuestionIds) {
            val q = questionsById[id]
            val sel = selections[id]
            if (q == null || sel == null) {
                unanswered++
            } else if (sel == q.correctIndex) {
                correct++
            } else {
                wrong++
            }
        }
        val raw = if (total > 0) 100.0 * correct / total else 0.0
        val negative = if (total > 0) 100.0 * (3 * correct - wrong) / (3.0 * total) else 0.0
        return ExamScore(total, correct, wrong, unanswered, raw, negative)
    }

    /** One decimal, no zero floor (negative values are preserved). */
    fun formatOneDecimal(value: Double): String {
        val scaled = kotlin.math.round(value * 10.0) / 10.0
        val negative = scaled < 0
        val abs = kotlin.math.abs(scaled)
        val tenths = kotlin.math.round(abs * 10.0).toLong()
        val whole = tenths / 10
        val frac = tenths % 10
        val sign = if (negative) "−" else ""
        return "$sign$whole.$frac"
    }
}
