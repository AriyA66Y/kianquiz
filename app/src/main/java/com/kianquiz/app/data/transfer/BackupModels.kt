package com.kianquiz.app.data.transfer

import kotlinx.serialization.Serializable

@Serializable
data class BackupEnvelope(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: String,
    val activeProfileId: String? = null,
    val profiles: List<BackupProfile>
) {
    companion object {
        const val FORMAT = "kianquiz-backup"
        const val VERSION = 1
        const val MAX_BYTES = 32 * 1024 * 1024
        const val MAX_PROFILES = 50
        const val MAX_QUESTIONS_TOTAL = 200_000
    }
}

@Serializable
data class BackupProfile(
    val name: String,
    val bankTitle: String,
    val settings: BackupSettings,
    val questions: List<BackupQuestion>,
    val passes: List<BackupPass> = emptyList(),
    val notes: List<BackupNote> = emptyList(),
    val eliminations: List<BackupElimination> = emptyList(),
    val shuffle: List<BackupShuffle> = emptyList(),
    val lastQuestionId: String? = null,
    val draft: BackupDraft? = null,
    val latestResult: BackupResult? = null
)

@Serializable
data class BackupSettings(
    val passCount: Int = 3,
    val activePass: Int = 1,
    val pageSize: Int = 50,
    val sortMode: String = "ORIGINAL",
    val theme: String = "SYSTEM",
    val defaultTopic: String = "عمومی",
    val autoNumberIds: Boolean = true,
    val topicSortMode: String = "AUTO",
    val topicOrder: List<String> = emptyList(),
    val fontScale: Int = 100,
    val revealHeaderOnScrollUp: Boolean = true,
    /** Blank in older backups; derived from [revealHeaderOnScrollUp] when clamped. */
    val studyHeaderMode: String = "",
    val rememberFilters: Boolean = true,
    val restoreLastPlace: Boolean = true,
    val studyState: String = ""
)

@Serializable
data class BackupQuestion(
    val id: String,
    val displayedNumber: Int,
    val topic: String = "",
    val source: String = "",
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String = "",
    val correctionNote: String = "",
    val createdAt: Long = 0
)

@Serializable
data class BackupPass(val passNumber: Int, val questionId: String, val selected: Int? = null, val status: String? = null, val flagged: Boolean = false)

@Serializable
data class BackupNote(val questionId: String, val text: String, val updatedAt: Long = 0)

@Serializable
data class BackupElimination(val questionId: String, val optionIndex: Int)

@Serializable
data class BackupShuffle(val questionId: String, val position: Int)

@Serializable
data class BackupDraft(
    val passNumber: Int,
    val scope: List<String>,
    val durationSec: Long,
    val remainingMs: Long,
    val selections: Map<String, Int> = emptyMap(),
    val startedAt: Long = 0
)

@Serializable
data class BackupResult(
    val passNumber: Int,
    val scope: List<String>,
    val selections: Map<String, Int>,
    val total: Int,
    val correct: Int,
    val wrong: Int,
    val unanswered: Int,
    val rawPct: String,
    val negPct: String,
    val elapsedSec: Long,
    val finishedAt: Long
)
