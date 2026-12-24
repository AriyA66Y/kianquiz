package com.kianquiz.app.data.repository

import com.kianquiz.app.data.local.EliminationEntity
import com.kianquiz.app.data.local.ExamDao
import com.kianquiz.app.data.local.NoteEntity
import com.kianquiz.app.data.local.PassEntryEntity
import com.kianquiz.app.data.local.ProfileDao
import com.kianquiz.app.data.local.QuestionDao
import com.kianquiz.app.data.local.ShuffleOrderEntity
import com.kianquiz.app.data.local.StudyDao
import com.kianquiz.app.domain.StudyOrdering
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

class StudyRepository(
    private val dao: StudyDao,
    private val questionDao: QuestionDao,
    private val profileDao: ProfileDao,
    private val examDao: ExamDao
) {
    /** Serializes note writes so a delayed write can never land on another profile/question. */
    private val noteMutex = Mutex()

    fun observeEntries(profileId: String): Flow<List<PassEntryEntity>> = dao.observeEntries(profileId)
    fun observeNotes(profileId: String): Flow<List<NoteEntity>> = dao.observeNotes(profileId)
    fun observeEliminations(profileId: String): Flow<List<EliminationEntity>> = dao.observeEliminations(profileId)
    fun observeShuffle(profileId: String): Flow<List<ShuffleOrderEntity>> = dao.observeShuffle(profileId)

    suspend fun entries(profileId: String): List<PassEntryEntity> = dao.getEntries(profileId)

    suspend fun answer(profileId: String, pass: Int, questionId: String, chosen: Int, correctIndex: Int) {
        val prev = dao.getEntry(profileId, pass, questionId)
            ?: PassEntryEntity(profileId, pass, questionId, null, null, false)
        dao.upsertEntry(prev.copy(selected = chosen, status = if (chosen == correctIndex) "correct" else "wrong"))
    }

    suspend fun toggleFlag(profileId: String, pass: Int, questionId: String) {
        val prev = dao.getEntry(profileId, pass, questionId)
            ?: PassEntryEntity(profileId, pass, questionId, null, null, false)
        dao.upsertEntry(prev.copy(flagged = !prev.flagged))
    }

    suspend fun toggleElimination(profileId: String, questionId: String, optionIndex: Int) {
        val current = dao.getEliminations(profileId).any { it.questionId == questionId && it.optionIndex == optionIndex }
        if (current) dao.deleteElimination(profileId, questionId, optionIndex)
        else dao.insertElimination(EliminationEntity(profileId, questionId, optionIndex))
    }

    /** Writes are serialized and scoped to the originating profile/question. */
    suspend fun saveNote(profileId: String, questionId: String, text: String, now: Long) = noteMutex.withLock {
        if (text.isBlank()) dao.deleteNote(profileId, questionId)
        else dao.upsertNote(NoteEntity(profileId, questionId, text, now))
    }

    /** Waits for all in-flight note writes to finish (call before switching profiles or exporting). */
    suspend fun drainPendingWrites() {
        noteMutex.withLock { }
    }

    /** Clears one pass's answers/flags. Blocked while a blind attempt exists for this profile. */
    suspend fun resetPass(profileId: String, pass: Int): Boolean {
        if (examDao.getDraft(profileId) != null) return false
        dao.deletePass(profileId, pass)
        return true
    }

    suspend fun addPass(profileId: String) {
        val settings = profileDao.getSettings(profileId) ?: return
        if (settings.passCount >= com.kianquiz.app.domain.MAX_PASSES) return
        profileDao.setSettings(settings.copy(passCount = settings.passCount + 1, activePass = settings.passCount + 1))
    }

    /** Removes the last pass and its answer/flag entries; notes, eliminations and other passes stay. */
    suspend fun removeLastPass(profileId: String): Boolean {
        if (examDao.getDraft(profileId) != null) return false
        val settings = profileDao.getSettings(profileId) ?: return false
        if (settings.passCount <= 1) return false
        val last = settings.passCount
        dao.deletePass(profileId, last)
        profileDao.setSettings(
            settings.copy(
                passCount = last - 1,
                activePass = if (settings.activePass >= last) last - 1 else settings.activePass
            )
        )
        return true
    }

    suspend fun setActivePass(profileId: String, pass: Int) {
        val settings = profileDao.getSettings(profileId) ?: return
        profileDao.setSettings(settings.copy(activePass = pass.coerceIn(1, settings.passCount)))
    }

    suspend fun setSortMode(profileId: String, mode: String) {
        val settings = profileDao.getSettings(profileId) ?: return
        profileDao.setSettings(settings.copy(sortMode = mode))
    }

    suspend fun setPageSize(profileId: String, size: Int) {
        val settings = profileDao.getSettings(profileId) ?: return
        profileDao.setSettings(settings.copy(pageSize = size))
    }

    suspend fun setDefaultTopic(profileId: String, topic: String) {
        val settings = profileDao.getSettings(profileId) ?: return
        profileDao.setSettings(settings.copy(defaultTopic = topic))
    }

    suspend fun setAutoNumberIds(profileId: String, enabled: Boolean) {
        val settings = profileDao.getSettings(profileId) ?: return
        profileDao.setSettings(settings.copy(autoNumberIds = enabled))
    }

    suspend fun setLastPosition(profileId: String, questionId: String, page: Int) =
        dao.setLastPosition(com.kianquiz.app.data.local.LastPositionEntity(profileId, questionId, page))

    suspend fun lastPosition(profileId: String) = dao.getLastPosition(profileId)

    /** Ensures a persisted shuffle order exists, appending new questions without reordering old ones. */
    suspend fun ensureShuffle(profileId: String) {
        val questions = questionDao.getByProfile(profileId)
        if (questions.isEmpty()) return
        val existing = dao.getShuffle(profileId).associateBy { it.questionId }
        if (existing.isEmpty()) {
            val ids = StudyOrdering.freshShuffle(questions.map { it.id }, Random.Default)
            dao.insertShuffle(ids.mapIndexed { index, id -> ShuffleOrderEntity(profileId, id, index) })
        } else {
            var position = (existing.values.maxOfOrNull { it.position } ?: -1) + 1
            val missing = questions.filter { it.id !in existing }.map { it.id }
            if (missing.isNotEmpty()) dao.insertShuffle(missing.map { ShuffleOrderEntity(profileId, it, position++) })
        }
    }

    suspend fun reshuffle(profileId: String) {
        val questions = questionDao.getByProfile(profileId)
        if (questions.isEmpty()) return
        val ids = StudyOrdering.freshShuffle(questions.map { it.id }, Random.Default)
        dao.clearShuffle(profileId)
        dao.insertShuffle(ids.mapIndexed { index, id -> ShuffleOrderEntity(profileId, id, index) })
    }
}
