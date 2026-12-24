package com.kianquiz.app.domain

/**
 * Blind exam timing rules. The persisted state is a running deadline anchor, not a decrement per
 * render: a running timer continues in background and after reopen; a paused timer keeps its
 * remaining time. Monotonic elapsed time is used while the same boot is in effect; wall clock is
 * the cross-boot fallback. Remaining time is clamped to the attempt budget.
 */
object ExamTimer {

    const val SECONDS_PER_QUESTION = 60L
    const val WARNING_FLOOR_MS = 60_000L

    fun attemptBudgetMs(questionCount: Int): Long = questionCount.coerceAtLeast(0) * SECONDS_PER_QUESTION * 1000L

    fun warnThresholdMs(attemptBudgetMs: Long): Long =
        if (attemptBudgetMs <= 0) 0 else maxOf(WARNING_FLOOR_MS, attemptBudgetMs / 10)

    /**
     * Remaining milliseconds for a running attempt.
     *
     * @param remainingAtAnchorMs remaining time when the anchor was stored
     * @param anchorElapsedMs monotonic clock at the anchor (null when unknown)
     * @param anchorWallMs wall clock at the anchor
     * @param nowElapsedMs current monotonic clock
     * @param nowWallMs current wall clock
     */
    fun remainingMs(
        remainingAtAnchorMs: Long,
        anchorElapsedMs: Long?,
        anchorWallMs: Long,
        nowElapsedMs: Long,
        nowWallMs: Long
    ): Long {
        val anchor = remainingAtAnchorMs.coerceAtLeast(0)
        val elapsed = if (anchorElapsedMs != null && nowElapsedMs >= anchorElapsedMs) {
            nowElapsedMs - anchorElapsedMs
        } else {
            (nowWallMs - anchorWallMs).coerceAtLeast(0)
        }
        return (anchor - elapsed).coerceIn(0L, anchor)
    }

    /** Elapsed time reported equals allotted budget minus remaining, matching the HTML reference. */
    fun elapsedReportedMs(attemptBudgetMs: Long, remainingMs: Long): Long =
        (attemptBudgetMs - remainingMs).coerceIn(0L, attemptBudgetMs.coerceAtLeast(0))
}
