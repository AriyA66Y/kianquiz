package com.kianquiz.app.data.repository

import com.kianquiz.app.domain.StatusFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StudyPreferencesTest {

    @Test fun roundTripKeepsFiltersPageAndAnchor() {
        val state = RememberedStudyState(
            search = "قلب",
            topics = listOf("قلب", "ریه"),
            source = "دستیاری",
            status = StatusFilter.WRONG.name,
            page = 3,
            anchorQuestionId = "q-42",
            anchorOffset = 120
        )
        val decoded = StudyPreferences.decode(StudyPreferences.encode(state))
        assertEquals(state, decoded)
    }

    @Test fun invalidOrBlankInputDecodesToNull() {
        assertNull(StudyPreferences.decode(null))
        assertNull(StudyPreferences.decode(""))
        assertNull(StudyPreferences.decode("   "))
        assertNull(StudyPreferences.decode("{not json"))
        assertNull(StudyPreferences.decode("[1,2,3]"))
    }

    @Test fun unknownFieldsAndUnknownStatusAreTolerated() {
        val json = "{\"search\":\"x\",\"page\":2,\"futureField\":true,\"status\":\"SOMETHING\"}"
        val decoded = StudyPreferences.decode(json)
        assertNotNull(decoded)
        assertEquals(2, decoded!!.page)
        assertEquals(StatusFilter.ALL, StudyPreferences.toFilters(decoded).status)
    }

    @Test fun toFiltersMapsAllFields() {
        val state = RememberedStudyState(
            search = "abc",
            topics = listOf("a", "b"),
            source = "s",
            status = StatusFilter.FLAGGED.name,
            page = 4
        )
        val filters = StudyPreferences.toFilters(state)
        assertEquals(setOf("a", "b"), filters.topics)
        assertEquals("s", filters.source)
        assertEquals(StatusFilter.FLAGGED, filters.status)
        assertEquals("abc", filters.search)
    }
}
