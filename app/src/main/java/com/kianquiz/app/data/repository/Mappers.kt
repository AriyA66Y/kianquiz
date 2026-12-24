package com.kianquiz.app.data.repository

import com.kianquiz.app.data.local.NoteEntity
import com.kianquiz.app.data.local.PassEntryEntity
import com.kianquiz.app.data.local.QuestionEntity
import com.kianquiz.app.domain.PassEntry
import com.kianquiz.app.domain.PassStatus
import com.kianquiz.app.domain.Question
import com.kianquiz.app.domain.TopicInfo
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val mapperJson = Json { ignoreUnknownKeys = true }

fun decodeOptionList(raw: String): List<String> = try {
    mapperJson.decodeFromString(ListSerializer(String.serializer()), raw)
} catch (e: Exception) {
    emptyList()
}

fun QuestionEntity.toDomain(): Question = Question(
    id = id,
    displayId = displayedNumber,
    topic = topic,
    source = source,
    stem = question,
    options = decodeOptionList(options),
    correctIndex = correctIndex,
    explanation = explanation,
    correctionNote = correctionNote
)

fun PassEntryEntity.toDomain(): PassEntry = PassEntry(
    selected = selected,
    status = when (status) {
        "correct" -> PassStatus.CORRECT
        "wrong" -> PassStatus.WRONG
        else -> null
    },
    flagged = flagged
)

fun NoteEntity.toText(): String = text


/** Topic filter metadata: count per topic and the earliest time it entered the bank. */
fun List<QuestionEntity>.toTopicInfos(): List<TopicInfo> =
    filter { it.topic.isNotBlank() }
        .groupBy { it.topic }
        .map { (topic, rows) -> TopicInfo(topic, rows.size, rows.minOf { it.createdAt }) }
