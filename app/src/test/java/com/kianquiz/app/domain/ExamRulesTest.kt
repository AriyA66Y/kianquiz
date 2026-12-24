package com.kianquiz.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamRulesTest {

    private val q1 = question(id = "1", correct = 0)
    private val q2 = question(id = "2", correct = 1)
    private val q3 = question(id = "3", correct = 2)
    private val byId = mapOf("1" to q1, "2" to q2, "3" to q3)
    private val scope = listOf("1", "2", "3")

    @Test fun threeQuestionAttemptWithOneOfEach() {
        val score = ExamScoring.score(byId, scope, mapOf("1" to 0, "2" to 0, "3" to 1)) // correct, wrong, wrong
        assertEquals(3, score.total)
        assertEquals(1, score.correct)
        assertEquals(2, score.wrong)
        assertEquals(0, score.unanswered)
        assertEquals("33.3", ExamScoring.formatOneDecimal(score.rawPercent))
        assertEquals("11.1", ExamScoring.formatOneDecimal(score.negativePercent).replace("−", "-"))
    }

    @Test fun planExampleShowsRawAndNegative() {
        // 3 questions, one correct, one wrong, one unanswered.
        val score = ExamScoring.score(byId, scope, mapOf("1" to 0, "2" to 0))
        assertEquals(1, score.correct)
        assertEquals(1, score.wrong)
        assertEquals(1, score.unanswered)
        assertEquals("33.3", ExamScoring.formatOneDecimal(score.rawPercent))
        assertEquals("22.2", ExamScoring.formatOneDecimal(score.negativePercent))
    }

    @Test fun unansweredNeverShrinksDenominator() {
        val score = ExamScoring.score(byId, scope, emptyMap())
        assertEquals(3, score.total)
        assertEquals(3, score.unanswered)
        assertEquals("0.0", ExamScoring.formatOneDecimal(score.rawPercent))
    }

    @Test fun wrongOnlyHasNegativeScoreWithoutZeroFloor() {
        val score = ExamScoring.score(byId, scope, mapOf("1" to 1, "2" to 0, "3" to 0))
        assertEquals(3, score.wrong)
        assertEquals("-33.3", ExamScoring.formatOneDecimal(score.negativePercent).replace("−", "-"))
    }

    @Test fun missingQuestionCountsAsUnanswered() {
        val score = ExamScoring.score(byId, listOf("1", "missing"), mapOf("1" to 0))
        assertEquals(2, score.total)
        assertEquals(1, score.correct)
        assertEquals(1, score.unanswered)
    }

    @Test fun timerBudgetIsMinutesPerQuestion() {
        assertEquals(180_000L, ExamTimer.attemptBudgetMs(3))
        assertEquals(0L, ExamTimer.attemptBudgetMs(0))
        assertEquals(60_000L, ExamTimer.warnThresholdMs(180_000))
        assertEquals(600_000L, ExamTimer.warnThresholdMs(6_000_000))
    }

    @Test fun timerUsesMonotonicClockWhileRunning() {
        val remaining = ExamTimer.remainingMs(
            remainingAtAnchorMs = 180_000, anchorElapsedMs = 1_000, anchorWallMs = 50_000,
            nowElapsedMs = 31_000, nowWallMs = 999_999
        )
        assertEquals(150_000, remaining)
    }

    @Test fun timerPausedKeepsRemaining() {
        val remaining = ExamTimer.remainingMs(
            remainingAtAnchorMs = 90_000, anchorElapsedMs = null, anchorWallMs = 0,
            nowElapsedMs = 500_000, nowWallMs = 500_000
        )
        // No monotonic anchor: falls back to wall clock and clamps to the stored remaining time.
        assertEquals(0, remaining)
        assertEquals(90_000, ExamTimer.remainingMs(90_000, null, 1_000_000, 0, 1_000_000))
    }

    @Test fun timerRebootFallsBackToWallClockAndClamps() {
        // Monotonic clock went backwards (reboot): wall clock says 100s elapsed of 180s.
        val remaining = ExamTimer.remainingMs(
            remainingAtAnchorMs = 180_000, anchorElapsedMs = 900_000, anchorWallMs = 1_000_000,
            nowElapsedMs = 5_000, nowWallMs = 1_100_000
        )
        assertEquals(80_000, remaining)
        // Wall clock far in the past should not increase remaining beyond the budget.
        val clamped = ExamTimer.remainingMs(
            remainingAtAnchorMs = 180_000, anchorElapsedMs = 900_000, anchorWallMs = 1_000_000,
            nowElapsedMs = 5_000, nowWallMs = 0
        )
        assertEquals(180_000, clamped)
    }

    @Test fun elapsedReportedIsBudgetMinusRemaining() {
        assertEquals(30_000L, ExamTimer.elapsedReportedMs(180_000, 150_000))
        assertEquals(0L, ExamTimer.elapsedReportedMs(180_000, 180_000))
    }

    @Test fun statusPriorityIsWrongThenFlagThenCorrect() {
        assertEquals(EffectiveStatus.WRONG, PassEntry(status = PassStatus.WRONG, flagged = true).effectiveStatus())
        assertEquals(EffectiveStatus.FLAG, PassEntry(status = PassStatus.CORRECT, flagged = true).effectiveStatus())
        assertEquals(EffectiveStatus.CORRECT, PassEntry(status = PassStatus.CORRECT).effectiveStatus())
        assertEquals(EffectiveStatus.UNSET, PassEntry().effectiveStatus())
    }
}
