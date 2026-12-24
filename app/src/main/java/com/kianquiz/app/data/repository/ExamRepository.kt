package com.kianquiz.app.data.repository

import androidx.room.withTransaction
import com.kianquiz.app.data.local.ExamDraftEntity
import com.kianquiz.app.data.local.ExamResultEntity
import com.kianquiz.app.data.local.KianQuizDatabase
import com.kianquiz.app.data.local.PassEntryEntity
import com.kianquiz.app.domain.ExamScore
import com.kianquiz.app.domain.ExamScoring
import com.kianquiz.app.domain.ExamTimer
import com.kianquiz.app.domain.Question
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.UUID

sealed interface StartExamOutcome {
    data class Started(val draft: ExamDraftEntity) : StartExamOutcome
    data object EmptyScope : StartExamOutcome
    data object ExistingDraft : StartExamOutcome
    data class Failure(val message: String) : StartExamOutcome
}

sealed interface FinishExamOutcome {
    data class Finished(val result: ExamResultEntity, val score: ExamScore) : FinishExamOutcome
    data object NoDraft : FinishExamOutcome
    data class Failure(val message: String) : FinishExamOutcome
}

class ExamRepository(
    private val db: KianQuizDatabase,
    private val clock: () -> Long,
    private val elapsedRealtime: () -> Long
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val listSerializer = ListSerializer(String.serializer())
    private val mapSerializer = MapSerializer(String.serializer(), Int.serializer())

    fun observeDraft(profileId: String): Flow<ExamDraftEntity?> = db.examDao().observeDraft(profileId)
    fun observeLatestResult(profileId: String): Flow<ExamResultEntity?> = db.examDao().observeLatestResult(profileId)

    fun scopeOf(draft: ExamDraftEntity): List<String> =
        runCatching { json.decodeFromString(listSerializer, draft.scope) }.getOrDefault(emptyList())

    fun selectionsOf(draft: ExamDraftEntity): Map<String, Int> =
        runCatching { json.decodeFromString(mapSerializer, draft.selections) }.getOrDefault(emptyMap())

    fun remainingMs(draft: ExamDraftEntity): Long = if (draft.running) {
        ExamTimer.remainingMs(
            remainingAtAnchorMs = draft.remainingAtAnchorMs,
            anchorElapsedMs = draft.anchorElapsedMs,
            anchorWallMs = draft.anchorWallMs,
            nowElapsedMs = elapsedRealtime(),
            nowWallMs = clock()
        )
    } else {
        draft.remainingAtAnchorMs.coerceAtLeast(0)
    }

    fun elapsedReportedMs(draft: ExamDraftEntity): Long =
        ExamTimer.elapsedReportedMs(draft.durationSec * 1000, remainingMs(draft))

    suspend fun startDraft(profileId: String, passNumber: Int, scopeIds: List<String>): StartExamOutcome = db.withTransaction {
        val examDao = db.examDao()
        if (examDao.getDraft(profileId) != null) return@withTransaction StartExamOutcome.ExistingDraft
        if (scopeIds.isEmpty()) return@withTransaction StartExamOutcome.EmptyScope
        val known = db.questionDao().getByProfile(profileId).map { it.id }.toSet()
        if (scopeIds.any { it !in known }) return@withTransaction StartExamOutcome.Failure("برخی سوالات محدوده دیگر در بانک نیستند.")
        val nowWall = clock()
        val nowElapsed = elapsedRealtime()
        val durationMs = ExamTimer.attemptBudgetMs(scopeIds.size)
        val draft = ExamDraftEntity(
            profileId = profileId,
            attemptId = UUID.randomUUID().toString(),
            passNumber = passNumber,
            scope = json.encodeToString(listSerializer, scopeIds),
            durationSec = durationMs / 1000,
            remainingAtAnchorMs = durationMs,
            anchorElapsedMs = nowElapsed,
            anchorWallMs = nowWall,
            running = true,
            pendingExpiryNotice = true,
            selections = "{}",
            startedAt = nowWall,
            updatedAt = nowWall
        )
        examDao.upsertDraft(draft)
        StartExamOutcome.Started(draft)
    }

    /** Persists a tap immediately. Tapping the same option clears it; another option replaces it. */
    suspend fun toggleSelection(profileId: String, questionId: String, optionIndex: Int) {
        val examDao = db.examDao()
        val draft = examDao.getDraft(profileId) ?: return
        val selections = selectionsOf(draft).toMutableMap()
        if (selections[questionId] == optionIndex) selections.remove(questionId) else selections[questionId] = optionIndex
        examDao.upsertDraft(draft.copy(selections = json.encodeToString(mapSerializer, selections), updatedAt = clock()))
    }

    suspend fun pause(profileId: String) {
        val examDao = db.examDao()
        val draft = examDao.getDraft(profileId) ?: return
        if (!draft.running) return
        val remaining = remainingMs(draft)
        examDao.upsertDraft(draft.copy(remainingAtAnchorMs = remaining, running = false, updatedAt = clock()))
    }

    suspend fun resume(profileId: String) {
        val examDao = db.examDao()
        val draft = examDao.getDraft(profileId) ?: return
        if (draft.running) return
        examDao.upsertDraft(
            draft.copy(
                anchorElapsedMs = elapsedRealtime(),
                anchorWallMs = clock(),
                running = true,
                updatedAt = clock()
            )
        )
    }

    suspend fun markExpiryNoticeShown(profileId: String) {
        val examDao = db.examDao()
        val draft = examDao.getDraft(profileId) ?: return
        if (!draft.pendingExpiryNotice) return
        examDao.upsertDraft(draft.copy(pendingExpiryNotice = false, updatedAt = clock()))
    }

    suspend fun discard(profileId: String) {
        db.examDao().deleteDraft(profileId)
    }

    /** Restarts the same frozen scope with a fresh timer and no selections. */
    suspend fun restart(profileId: String) = db.withTransaction {
        val examDao = db.examDao()
        val draft = examDao.getDraft(profileId) ?: return@withTransaction
        val nowWall = clock()
        val durationMs = draft.durationSec * 1000
        examDao.upsertDraft(
            draft.copy(
                attemptId = UUID.randomUUID().toString(),
                remainingAtAnchorMs = durationMs,
                anchorElapsedMs = elapsedRealtime(),
                anchorWallMs = nowWall,
                running = true,
                pendingExpiryNotice = true,
                selections = "{}",
                startedAt = nowWall,
                updatedAt = nowWall
            )
        )
    }

    /**
     * Grades exactly once in one transaction: stores the result, updates only answered entries of the
     * bound pass (preserving flags), and removes the draft. A duplicate finish finds no draft.
     */
    suspend fun finish(profileId: String): FinishExamOutcome = db.withTransaction {
        val examDao = db.examDao()
        val draft = examDao.getDraft(profileId) ?: return@withTransaction FinishExamOutcome.NoDraft
        val scope = scopeOf(draft)
        val selections = selectionsOf(draft)
        val questions = db.questionDao().getByProfile(profileId).associate { it.id to it.toDomain() }
        val score = ExamScoring.score(questions, scope, selections)

        for (id in scope) {
            val sel = selections[id] ?: continue
            val q = questions[id] ?: continue
            val prev = db.studyDao().getEntry(profileId, draft.passNumber, id)
                ?: PassEntryEntity(profileId, draft.passNumber, id, null, null, false)
            db.studyDao().upsertEntry(
                prev.copy(selected = sel, status = if (sel == q.correctIndex) "correct" else "wrong")
            )
        }

        val remaining = remainingMs(draft)
        val elapsedSec = ExamTimer.elapsedReportedMs(draft.durationSec * 1000, remaining) / 1000
        val result = ExamResultEntity(
            profileId = profileId,
            attemptId = draft.attemptId,
            passNumber = draft.passNumber,
            scope = draft.scope,
            selections = draft.selections,
            total = score.total,
            correct = score.correct,
            wrong = score.wrong,
            unanswered = score.unanswered,
            rawPct = ExamScoring.formatOneDecimal(score.rawPercent),
            negPct = ExamScoring.formatOneDecimal(score.negativePercent),
            elapsedSec = elapsedSec,
            finishedAt = clock(),
            invalidated = false
        )
        val id = examDao.insertResult(result)
        examDao.deleteDraft(profileId)
        FinishExamOutcome.Finished(result.copy(id = id), score)
    }
}
