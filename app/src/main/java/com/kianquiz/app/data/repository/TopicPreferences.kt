package com.kianquiz.app.data.repository

import com.kianquiz.app.domain.TopicSortMode
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Encodes the per-profile topic filter preference stored in profile_settings. */
object TopicPreferences {
    private val json = Json
    private val listSerializer = ListSerializer(String.serializer())

    fun decodeMode(raw: String?): TopicSortMode =
        runCatching { TopicSortMode.valueOf(raw ?: "") }.getOrDefault(TopicSortMode.AUTO)

    fun decodeOrder(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(listSerializer, raw) }.getOrDefault(emptyList())
    }

    fun encodeOrder(order: List<String>): String = json.encodeToString(listSerializer, order)
}
