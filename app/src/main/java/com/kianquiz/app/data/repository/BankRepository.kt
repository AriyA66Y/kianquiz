package com.kianquiz.app.data.repository

import androidx.room.withTransaction
import com.kianquiz.app.data.local.EliminationEntity
import com.kianquiz.app.data.local.KianQuizDatabase
import com.kianquiz.app.data.local.NoteEntity
import com.kianquiz.app.data.local.PassEntryEntity
import com.kianquiz.app.data.local.QuestionEntity
import com.kianquiz.app.data.local.ShuffleOrderEntity
import com.kianquiz.app.data.local.UndoSlotEntity
import com.kianquiz.app.data.transfer.ImportPlan
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class UndoQuestion(
    val id: String,
    val displayedNumber: Int,
    val topic: String,
    val source: String,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val correctionNote: String,
    val createdAt: Long
)

@Serializable
data class UndoPass(val passNumber: Int, val questionId: String, val selected: Int? = null, val status: String? = null, val flagged: Boolean = false)

@Serializable
data class UndoNote(val questionId: String, val text: String, val updatedAt: Long)

@Serializable
data class UndoElimination(val questionId: String, val optionIndex: Int)

@Serializable
data class UndoShuffle(val questionId: String, val position: Int)

@Serializable
data class BankUndoPayload(
    val kind: String,
    val questionIds: List<String> = emptyList(),
    val questions: List<UndoQuestion> = emptyList(),
    val passes: List<UndoPass> = emptyList(),
    val notes: List<UndoNote> = emptyList(),
    val eliminations: List<UndoElimination> = emptyList(),
    val shuffle: List<UndoShuffle> = emptyList()
)

sealed interface ImportOutcome {
    data class Success(val inserted: Int) : ImportOutcome
    data object BlockedByActiveExam : ImportOutcome
    data object IdConflict : ImportOutcome
    data class Failure(val message: String) : ImportOutcome
}

sealed interface BankMutationOutcome {
    data class Success(val affected: Int) : BankMutationOutcome
    data object BlockedByActiveExam : BankMutationOutcome
    data object NothingToDo : BankMutationOutcome
    data class Failure(val message: String) : BankMutationOutcome
}

sealed interface UndoOutcome {
    data class Success(val kind: String) : UndoOutcome
    data object NothingToUndo : UndoOutcome
    data object BlockedByActiveExam : UndoOutcome
    data class Failure(val message: String) : UndoOutcome
}

class BankRepository(private val db: KianQuizDatabase) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val questionDao get() = db.questionDao()
    private val profileDao get() = db.profileDao()
    private val studyDao get() = db.studyDao()
    private val undoDao get() = db.undoDao()
    private val examDao get() = db.examDao()

    fun observeQuestions(profileId: String): Flow<List<QuestionEntity>> = questionDao.observeByProfile(profileId)
    fun observeBankTitle(profileId: String): Flow<String?> = profileDao.observeBankTitle(profileId)
    fun observeUndo(profileId: String): Flow<UndoSlotEntity?> = undoDao.observe(profileId)

    suspend fun questions(profileId: String): List<QuestionEntity> = questionDao.getByProfile(profileId)

    suspend fun importQuestions(profileId: String, plan: ImportPlan, now: Long): ImportOutcome = db.withTransaction {
        if (examDao.getDraft(profileId) != null) return@withTransaction ImportOutcome.BlockedByActiveExam
        if (plan.items.isEmpty()) return@withTransaction ImportOutcome.Failure("هیچ سوال معتبری برای افزودن وجود ندارد.")
        val existingNumbers = questionDao.displayedNumbers(profileId).toSet()
        if (plan.items.any { it.displayId in existingNumbers }) {
            return@withTransaction ImportOutcome.IdConflict
        }
        val rows = plan.items.map { item ->
            QuestionEntity(
                id = UUID.randomUUID().toString(),
                profileId = profileId,
                displayedNumber = item.displayId,
                topic = item.topic,
                source = item.source,
                question = item.stem,
                options = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(String.serializer()), item.options),
                correctIndex = item.correctIndex,
                explanation = item.explanation,
                correctionNote = item.correctionNote,
                createdAt = now
            )
        }
        questionDao.insertAll(rows)
        appendShufflePositions(profileId, rows.map { it.id })
        undoDao.set(
            UndoSlotEntity(
                profileId = profileId,
                kind = "APPEND",
                payload = json.encodeToString(
                    BankUndoPayload.serializer(),
                    BankUndoPayload(kind = "APPEND", questionIds = rows.map { it.id })
                ),
                createdAt = now
            )
        )
        ImportOutcome.Success(rows.size)
    }

    private suspend fun appendShufflePositions(profileId: String, newIds: List<String>) {
        val existing = studyDao.getShuffle(profileId)
        if (existing.isEmpty() || newIds.isEmpty()) return
        var position = (existing.maxOfOrNull { it.position } ?: -1) + 1
        studyDao.insertShuffle(newIds.map { ShuffleOrderEntity(profileId, it, position++) })
    }

    suspend fun deleteTopic(profileId: String, topic: String, now: Long): BankMutationOutcome = db.withTransaction {
        if (examDao.getDraft(profileId) != null) return@withTransaction BankMutationOutcome.BlockedByActiveExam
        val targets = questionDao.getByProfile(profileId).filter { it.topic == topic }
        if (targets.isEmpty()) return@withTransaction BankMutationOutcome.NothingToDo
        captureUndoAndDelete(profileId, targets, "DELETE_TOPIC", now)
        BankMutationOutcome.Success(targets.size)
    }

    suspend fun clearBank(profileId: String, now: Long): BankMutationOutcome = db.withTransaction {
        if (examDao.getDraft(profileId) != null) return@withTransaction BankMutationOutcome.BlockedByActiveExam
        val targets = questionDao.getByProfile(profileId)
        if (targets.isEmpty()) return@withTransaction BankMutationOutcome.NothingToDo
        captureUndoAndDelete(profileId, targets, "CLEAR_BANK", now)
        BankMutationOutcome.Success(targets.size)
    }

    private suspend fun captureUndoAndDelete(profileId: String, targets: List<QuestionEntity>, kind: String, now: Long) {
        val ids = targets.map { it.id }.toSet()
        val passes = studyDao.getEntries(profileId).filter { it.questionId in ids }
        val notes = studyDao.getNotes(profileId).filter { it.questionId in ids }
        val eliminations = studyDao.getEliminations(profileId).filter { it.questionId in ids }
        val shuffle = studyDao.getShuffle(profileId).filter { it.questionId in ids }

        val payload = BankUndoPayload(
            kind = kind,
            questionIds = ids.toList(),
            questions = targets.map {
                UndoQuestion(
                    id = it.id, displayedNumber = it.displayedNumber, topic = it.topic, source = it.source,
                    question = it.question, options = decodeOptions(it.options), correctIndex = it.correctIndex,
                    explanation = it.explanation, correctionNote = it.correctionNote, createdAt = it.createdAt
                )
            },
            passes = passes.map { UndoPass(it.passNumber, it.questionId, it.selected, it.status, it.flagged) },
            notes = notes.map { UndoNote(it.questionId, it.text, it.updatedAt) },
            eliminations = eliminations.map { UndoElimination(it.questionId, it.optionIndex) },
            shuffle = shuffle.map { UndoShuffle(it.questionId, it.position) }
        )

        questionDao.deleteByIds(profileId, ids.toList())

        val last = studyDao.getLastPosition(profileId)
        if (last != null && last.questionId in ids) studyDao.clearLastPosition(profileId)
        invalidateResultReferencing(profileId, ids)

        undoDao.set(UndoSlotEntity(profileId, kind, json.encodeToString(BankUndoPayload.serializer(), payload), now))
    }

    private suspend fun invalidateResultReferencing(profileId: String, removedIds: Set<String>) {
        val latest = examDao.getLatestResult(profileId) ?: return
        val scope: List<String> = runCatching { json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(String.serializer()), latest.scope) }.getOrDefault(emptyList())
        if (scope.any { it in removedIds }) examDao.invalidateResult(profileId, latest.id)
    }

    suspend fun undoLast(profileId: String): UndoOutcome = db.withTransaction {
        if (examDao.getDraft(profileId) != null) return@withTransaction UndoOutcome.BlockedByActiveExam
        val slot = undoDao.get(profileId) ?: return@withTransaction UndoOutcome.NothingToUndo
        val payload = runCatching {
            json.decodeFromString(BankUndoPayload.serializer(), slot.payload)
        }.getOrElse { return@withTransaction UndoOutcome.Failure("دادهٔ بازگردانی معتبر نیست.") }

        if (payload.kind == "APPEND") {
            questionDao.deleteByIds(profileId, payload.questionIds)
            val last = studyDao.getLastPosition(profileId)
            if (last != null && last.questionId in payload.questionIds) studyDao.clearLastPosition(profileId)
            invalidateResultReferencing(profileId, payload.questionIds.toSet())
        } else {
            val rows = payload.questions.map { q ->
                QuestionEntity(
                    id = q.id, profileId = profileId, displayedNumber = q.displayedNumber, topic = q.topic,
                    source = q.source, question = q.question,
                    options = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(String.serializer()), q.options),
                    correctIndex = q.correctIndex, explanation = q.explanation, correctionNote = q.correctionNote,
                    createdAt = q.createdAt
                )
            }
            return@withTransaction try {
                questionDao.insertAll(rows)
                studyDao.upsertEntries(payload.passes.map { PassEntryEntity(profileId, it.passNumber, it.questionId, it.selected, it.status, it.flagged) })
                payload.notes.forEach { studyDao.upsertNote(NoteEntity(profileId, it.questionId, it.text, it.updatedAt)) }
                payload.eliminations.forEach { studyDao.insertElimination(EliminationEntity(profileId, it.questionId, it.optionIndex)) }
                if (payload.shuffle.isNotEmpty()) studyDao.insertShuffle(payload.shuffle.map { ShuffleOrderEntity(profileId, it.questionId, it.position) })
                undoDao.clear(profileId)
                UndoOutcome.Success(payload.kind)
            } catch (e: Exception) {
                UndoOutcome.Failure("بازگردانی ناموفق بود: شمارهٔ سوال تکراری است.")
            }
        }
        undoDao.clear(profileId)
        UndoOutcome.Success(payload.kind)
    }

    suspend fun topicCounts(profileId: String): Map<String, Int> =
        questionDao.getByProfile(profileId).groupingBy { it.topic }.eachCount()

    suspend fun maxAllocatedId(profileId: String): Int = questionDao.maxDisplayedNumber(profileId)

    suspend fun existingDisplayIds(profileId: String): Set<Int> = questionDao.displayedNumbers(profileId).toSet()

    private fun decodeOptions(raw: String): List<String> = try {
        Json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(String.serializer()), raw)
    } catch (e: Exception) {
        emptyList()
    }
}
