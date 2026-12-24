package com.kianquiz.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionFilterTest {

    private val q1 = question(id = "q1", number = 1, topic = "قلب", source = "پره‌انترنی", stem = "تنگی نفس حاد", options = listOf("آسم", "قلبی", "ریوی"), correct = 1)
    private val q2 = question(id = "q2", number = 2, topic = "ریه", source = "دستیاری", stem = "سرفه مزمن", correction = "گزینهٔ ب اصلاح شد")
    private val q3 = question(id = "q3", number = 3, topic = "قلب", source = "دستیاری", stem = "ادم اندام‌ها")

    private val entries = mapOf(
        "q1" to PassEntry(selected = 0, status = PassStatus.WRONG, flagged = true),
        "q2" to PassEntry(selected = 1, status = PassStatus.CORRECT),
        "q3" to PassEntry(flagged = true)
    )
    private val notes = mapOf("q2" to "مرور هفتهٔ بعد")
    private val ctx = FilterContext(passNum = 2, passCount = 3, entries = entries, prevEntries = entries, notes = notes)
    private val all = listOf(q1, q2, q3)

    private fun ids(criteria: FilterCriteria, context: FilterContext = ctx): List<String> =
        all.filter { QuestionFilter.matches(it, criteria, context) }.map { it.id }

    @Test fun everyStatusFilter() {
        assertEquals(listOf("q1", "q2", "q3"), ids(FilterCriteria()))
        assertEquals(listOf("q3"), ids(FilterCriteria(status = StatusFilter.UNANSWERED)))
        assertEquals(listOf("q1"), ids(FilterCriteria(status = StatusFilter.WRONG)))
        assertEquals(listOf("q1", "q3"), ids(FilterCriteria(status = StatusFilter.FLAGGED)))
        assertEquals(listOf("q2"), ids(FilterCriteria(status = StatusFilter.HAS_NOTE)))
        assertEquals(listOf("q1", "q3"), ids(FilterCriteria(status = StatusFilter.PREV_WEAK)))
        assertEquals(listOf("q2"), ids(FilterCriteria(status = StatusFilter.CORRECTION)))
        assertEquals(emptyList<String>(), ids(FilterCriteria(status = StatusFilter.PREV_WEAK), ctx.copy(passNum = 1)))
    }

    @Test fun unansweredIncludesUnansweredEntries() {
        val context = ctx.copy(entries = mapOf("q1" to PassEntry(selected = 0, status = PassStatus.WRONG)))
        assertEquals(listOf("q2", "q3"), ids(FilterCriteria(status = StatusFilter.UNANSWERED), context))
    }

    @Test fun combinedGroupsAreAndEdTogether() {
        val criteria = FilterCriteria(topics = setOf("قلب"), source = "دستیاری")
        assertEquals(listOf("q3"), ids(criteria))
        val withStatus = criteria.copy(status = StatusFilter.FLAGGED)
        assertEquals(listOf("q3"), ids(withStatus))
    }

    @Test fun multipleTopicsAreOrWithinGroup() {
        assertEquals(listOf("q1", "q2", "q3"), ids(FilterCriteria(topics = setOf("قلب", "ریه"))))
        assertEquals(listOf("q2"), ids(FilterCriteria(topics = setOf("ریه"))))
    }

    @Test fun searchMatchesDigitsInBothFormsAndIsCaseInsensitive() {
        assertEquals(listOf("q1"), ids(FilterCriteria(search = "۱")))
        assertEquals(listOf("q1"), ids(FilterCriteria(search = "1")))
        assertEquals(listOf("q2"), ids(FilterCriteria(search = "مرور هفته")))
        assertEquals(listOf("q2"), ids(FilterCriteria(search = "سرفه")))
        assertEquals(listOf("q1"), ids(FilterCriteria(search = "قلبی")))
        assertEquals(listOf("q2"), ids(FilterCriteria(search = "اصلاح")))
    }

    @Test fun searchNormalizesArabicLetterVariants() {
        val q = question(id = "q", stem = "كتاب مردمی")
        val context = FilterContext(1, 3)
        assertTrue(QuestionFilter.matches(q, FilterCriteria(search = "کتاب"), context))
        assertTrue(QuestionFilter.matches(q, FilterCriteria(search = "مردمى"), context))
    }

    @Test fun noBankIsNotTheSameAsNoMatch() {
        assertFalse(QuestionFilter.matches(q1, FilterCriteria(topics = setOf("هیچ")), ctx))
    }
}
