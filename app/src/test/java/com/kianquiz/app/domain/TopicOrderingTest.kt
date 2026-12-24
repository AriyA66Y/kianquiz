package com.kianquiz.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TopicOrderingTest {

    private val topics = listOf(
        TopicInfo("قلب", count = 4, firstAddedAt = 300),
        TopicInfo("ریه", count = 2, firstAddedAt = 100),
        TopicInfo("غدد", count = 7, firstAddedAt = 200)
    )

    @Test
    fun autoOrderSortsByFirstAddedTime() {
        assertEquals(listOf("ریه", "غدد", "قلب"), TopicOrdering.autoOrder(topics).map { it.name })
    }

    @Test
    fun autoOrderBreaksTiesByName() {
        val tied = listOf(TopicInfo("ب", 1, 10), TopicInfo("الف", 1, 10))
        assertEquals(listOf("الف", "ب"), TopicOrdering.autoOrder(tied).map { it.name })
    }

    @Test
    fun manualOrderWinsAndUnknownTopicsAreAppended() {
        val resolved = TopicOrdering.resolve(topics, TopicSortMode.MANUAL, listOf("غدد", "ناموجود", "ریه"))
        assertEquals(listOf("غدد", "ریه", "قلب"), resolved.map { it.name })
    }

    @Test
    fun autoModeIgnoresManualOrder() {
        val resolved = TopicOrdering.resolve(topics, TopicSortMode.AUTO, listOf("قلب", "غدد", "ریه"))
        assertEquals(listOf("ریه", "غدد", "قلب"), resolved.map { it.name })
    }

    @Test
    fun moveClampsAtEdges() {
        val order = listOf("الف", "ب", "ج")
        assertEquals(listOf("ب", "الف", "ج"), TopicOrdering.move(order, "الف", 1))
        assertEquals(listOf("الف", "ج", "ب"), TopicOrdering.move(order, "ب", 1))
        assertEquals(order, TopicOrdering.move(order, "الف", -1))
        assertEquals(order, TopicOrdering.move(order, "ج", 5))
        assertEquals(order, TopicOrdering.move(order, "ناموجود", 1))
    }

    @Test
    fun mergeKeepsSavedOrderThenAppendsNewTopics() {
        val saved = listOf("قلب", "حذف‌شده", "قلب")
        assertEquals(listOf("قلب", "ریه", "غدد"), TopicOrdering.merge(saved, topics))
    }
}
