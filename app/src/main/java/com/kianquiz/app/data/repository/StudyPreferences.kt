package com.kianquiz.app.data.repository

import com.kianquiz.app.domain.FilterCriteria
import com.kianquiz.app.domain.StatusFilter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Remembered study view state (filters, page and scroll anchor) stored per profile in
 * profile_settings. Used to restore the study screen after the app is fully closed and reopened.
 */
@Serializable
data class RememberedStudyState(
    val search: String = "",
    val topics: List<String> = emptyList(),
    val source: String? = null,
    val status: String = StatusFilter.ALL.name,
    val page: Int = 1,
    val anchorQuestionId: String? = null,
    val anchorOffset: Int = 0
)

object StudyPreferences {
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(raw: String?): RememberedStudyState? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<RememberedStudyState>(raw) }.getOrNull()
    }

    fun encode(state: RememberedStudyState): String = json.encodeToString(state)

    fun toFilters(state: RememberedStudyState): FilterCriteria = FilterCriteria(
        topics = state.topics.toSet(),
        source = state.source,
        status = runCatching { StatusFilter.valueOf(state.status) }.getOrDefault(StatusFilter.ALL),
        search = state.search
    )
}
