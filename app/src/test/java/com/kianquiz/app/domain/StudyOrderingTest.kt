package com.kianquiz.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class StudyOrderingTest {

    private val q1 = question(id = "a", number = 1)
    private val q2 = question(id = "b", number = 2)
    private val q3 = question(id = "c", number = 3)
    private val list = listOf(q3, q1, q2)

    @Test fun originalOrderIsNumeric() {
        assertEquals(listOf("a", "b", "c"), StudyOrdering.order(list, SortMode.ORIGINAL, emptyMap(), 3, emptyMap()).map { it.id })
    }

    @Test fun shuffleUsesPersistedPositionsAndAppendsUnknown() {
        val positions = mapOf("c" to 0, "a" to 1)
        assertEquals(listOf("c", "a", "b"), StudyOrdering.order(list, SortMode.SHUFFLE, emptyMap(), 3, positions).map { it.id })
    }

    @Test fun smartOrderGroupsWrongThenUnansweredThenCorrectAndBreaksTies() {
        val entries = mapOf(
            1 to mapOf(
                "a" to PassEntry(status = PassStatus.WRONG),
                "b" to PassEntry(status = PassStatus.CORRECT),
                "c" to PassEntry(status = PassStatus.WRONG, flagged = true)
            ),
            2 to mapOf(
                "a" to PassEntry(status = PassStatus.WRONG),
                "b" to PassEntry(status = PassStatus.WRONG),
                "c" to PassEntry(status = PassStatus.CORRECT)
            )
        )
        val ordered = StudyOrdering.order(list, SortMode.SMART, entries, 2, emptyMap()).map { it.id }
        // Wrong first: a and c have 2 wrongs, b has 1. Tie between a and c: fewer corrects first.
        assertEquals(listOf("a", "c", "b"), ordered)
    }

    @Test fun smartStatsCountsAcrossAllPasses() {
        val entries = mapOf(
            1 to mapOf("a" to PassEntry(status = PassStatus.WRONG, flagged = true)),
            2 to mapOf("a" to PassEntry(status = PassStatus.CORRECT, flagged = true)),
            3 to mapOf("a" to PassEntry(status = PassStatus.WRONG))
        )
        val stats = StudyOrdering.smartStats("a", entries, 3)
        assertEquals(2, stats.wrongCount)
        assertEquals(1, stats.correctCount)
        assertEquals(2, stats.flagCount)
        assertEquals(0, stats.group)
    }

    @Test fun freshShuffleIsDeterministicForSeedAndKeepsAllIds() {
        val ids = (1..20).map { it.toString() }
        val a = StudyOrdering.freshShuffle(ids, Random(42))
        val b = StudyOrdering.freshShuffle(ids, Random(42))
        assertEquals(a, b)
        assertEquals(ids.toSet(), a.toSet())
    }
}
