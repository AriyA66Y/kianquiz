package com.kianquiz.app.domain

data class SmartStats(
    val wrongCount: Int,
    val correctCount: Int,
    val flagCount: Int
) {
    /** 0: has any wrong, 1: never answered in any pass, 2: only correct */
    val group: Int get() = when {
        wrongCount > 0 -> 0
        correctCount == 0 -> 1
        else -> 2
    }
}

object StudyOrdering {

    fun smartStats(questionId: String, entriesByPass: Map<Int, Map<String, PassEntry>>, passCount: Int): SmartStats {
        var wrong = 0
        var correct = 0
        var flags = 0
        for (p in 1..passCount) {
            val e = entriesByPass[p]?.get(questionId) ?: continue
            when (e.status) {
                PassStatus.WRONG -> wrong++
                PassStatus.CORRECT -> correct++
                null -> {}
            }
            if (e.flagged) flags++
        }
        return SmartStats(wrong, correct, flags)
    }

    val smartComparator: Comparator<Pair<Question, SmartStats>> = Comparator { a, b ->
        val sa = a.second
        val sb = b.second
        var c = sa.group.compareTo(sb.group)
        if (c != 0) return@Comparator c
        c = sb.wrongCount.compareTo(sa.wrongCount)
        if (c != 0) return@Comparator c
        c = sa.correctCount.compareTo(sb.correctCount)
        if (c != 0) return@Comparator c
        c = sb.flagCount.compareTo(sa.flagCount)
        if (c != 0) return@Comparator c
        a.first.displayId.compareTo(b.first.displayId)
    }

    /**
     * Orders questions for the given sort mode. [shufflePositions] holds the persisted shuffle order
     * (questionId -> position); questions without a position come after ordered by numeric id.
     */
    fun order(
        questions: List<Question>,
        mode: SortMode,
        entriesByPass: Map<Int, Map<String, PassEntry>>,
        passCount: Int,
        shufflePositions: Map<String, Int>
    ): List<Question> = when (mode) {
        SortMode.ORIGINAL -> questions.sortedBy { it.displayId }
        SortMode.SMART -> questions
            .map { it to smartStats(it.id, entriesByPass, passCount) }
            .sortedWith(smartComparator)
            .map { it.first }
        SortMode.SHUFFLE -> questions.sortedWith(
            compareBy<Question> { shufflePositions[it.id] ?: Int.MAX_VALUE }.thenBy { it.displayId }
        )
    }

    /** Generates a fresh shuffle of all question ids using [random]; prepends a Fisher-Yates pass. */
    fun freshShuffle(ids: List<String>, random: kotlin.random.Random): List<String> {
        val out = ids.toMutableList()
        for (i in out.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = out[i]; out[i] = out[j]; out[j] = tmp
        }
        return out
    }
}
