package com.kianquiz.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val bankTitle: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "profile_settings",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)]
)
data class ProfileSettingsEntity(
    @PrimaryKey val profileId: String,
    val passCount: Int,
    val activePass: Int,
    val pageSize: Int,
    val sortMode: String,
    val theme: String,
    val defaultTopic: String,
    val autoNumberIds: Boolean,
    @ColumnInfo(defaultValue = "'AUTO'")
    val topicSortMode: String = "AUTO",
    @ColumnInfo(defaultValue = "''")
    val topicOrder: String = "",
    @ColumnInfo(defaultValue = "100")
    val fontScale: Int = 100,
    /** Legacy switch from schema v4, superseded by [studyHeaderMode]. Kept for migration compatibility. */
    @ColumnInfo(defaultValue = "1")
    val revealHeaderOnScrollUp: Boolean = true,
    @ColumnInfo(defaultValue = "'SCROLL_UP'")
    val studyHeaderMode: String = "SCROLL_UP",
    @ColumnInfo(defaultValue = "1")
    val rememberFilters: Boolean = true,
    @ColumnInfo(defaultValue = "1")
    val restoreLastPlace: Boolean = true,
    @ColumnInfo(defaultValue = "''")
    val studyState: String = ""
)

@Entity(tableName = "app_state")
data class AppStateEntity(
    @PrimaryKey val id: Int = 1,
    val activeProfileId: String?
)

@Entity(
    tableName = "questions",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index(value = ["profileId", "displayedNumber"], unique = true)]
)
data class QuestionEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val displayedNumber: Int,
    val topic: String,
    val source: String,
    val question: String,
    val options: String,
    val correctIndex: Int,
    val explanation: String,
    val correctionNote: String,
    val createdAt: Long
)

@Entity(
    tableName = "pass_entries",
    primaryKeys = ["profileId", "passNumber", "questionId"],
    foreignKeys = [ForeignKey(entity = QuestionEntity::class, parentColumns = ["id"], childColumns = ["questionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("questionId")]
)
data class PassEntryEntity(
    val profileId: String,
    val passNumber: Int,
    val questionId: String,
    val selected: Int?,
    val status: String?, // "correct" | "wrong" | null
    val flagged: Boolean
)

@Entity(
    tableName = "notes",
    primaryKeys = ["profileId", "questionId"],
    foreignKeys = [ForeignKey(entity = QuestionEntity::class, parentColumns = ["id"], childColumns = ["questionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("questionId")]
)
data class NoteEntity(
    val profileId: String,
    val questionId: String,
    val text: String,
    val updatedAt: Long
)

@Entity(
    tableName = "eliminations",
    primaryKeys = ["profileId", "questionId", "optionIndex"],
    foreignKeys = [ForeignKey(entity = QuestionEntity::class, parentColumns = ["id"], childColumns = ["questionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("questionId")]
)
data class EliminationEntity(
    val profileId: String,
    val questionId: String,
    val optionIndex: Int
)

@Entity(
    tableName = "shuffle_order",
    primaryKeys = ["profileId", "questionId"],
    foreignKeys = [ForeignKey(entity = QuestionEntity::class, parentColumns = ["id"], childColumns = ["questionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("questionId")]
)
data class ShuffleOrderEntity(
    val profileId: String,
    val questionId: String,
    val position: Int
)

@Entity(
    tableName = "last_position",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)]
)
data class LastPositionEntity(
    @PrimaryKey val profileId: String,
    val questionId: String,
    val page: Int
)

@Entity(
    tableName = "undo_slots",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)]
)
data class UndoSlotEntity(
    @PrimaryKey val profileId: String,
    val kind: String,
    val payload: String,
    val createdAt: Long
)

@Entity(
    tableName = "exam_drafts",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)]
)
data class ExamDraftEntity(
    @PrimaryKey val profileId: String,
    val attemptId: String,
    val passNumber: Int,
    val scope: String, // JSON array of ordered question ids (frozen at start)
    val durationSec: Long,
    val remainingAtAnchorMs: Long,
    val anchorElapsedMs: Long?, // monotonic clock at last resume/start
    val anchorWallMs: Long,     // wall clock anchor for cross-boot fallback
    val running: Boolean,
    val pendingExpiryNotice: Boolean,
    val selections: String, // JSON object questionId -> option index
    val startedAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "exam_results",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")]
)
data class ExamResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: String,
    val attemptId: String,
    val passNumber: Int,
    val scope: String,
    val selections: String,
    val total: Int,
    val correct: Int,
    val wrong: Int,
    val unanswered: Int,
    val rawPct: String,
    val negPct: String,
    val elapsedSec: Long,
    val finishedAt: Long,
    val invalidated: Boolean = false
)
