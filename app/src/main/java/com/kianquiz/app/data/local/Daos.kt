package com.kianquiz.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY createdAt ASC")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun getById(id: String): ProfileEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(profile: ProfileEntity)

    @Update
    suspend fun update(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int

    @Query("SELECT * FROM app_state WHERE id = 1")
    suspend fun getAppState(): AppStateEntity?

    @Query("SELECT * FROM app_state WHERE id = 1")
    fun observeAppState(): Flow<AppStateEntity?>

    @Query("SELECT bankTitle FROM profiles WHERE id = :profileId")
    fun observeBankTitle(profileId: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setAppState(state: AppStateEntity)

    @Query("SELECT * FROM profile_settings WHERE profileId = :profileId")
    suspend fun getSettings(profileId: String): ProfileSettingsEntity?

    @Query("SELECT * FROM profile_settings WHERE profileId = :profileId")
    fun observeSettings(profileId: String): Flow<ProfileSettingsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setSettings(settings: ProfileSettingsEntity)

    @Query("DELETE FROM profile_settings WHERE profileId = :profileId")
    suspend fun deleteSettings(profileId: String)
}

@Dao
interface QuestionDao {
    @Query("SELECT * FROM questions WHERE profileId = :profileId ORDER BY displayedNumber ASC")
    fun observeByProfile(profileId: String): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE profileId = :profileId ORDER BY displayedNumber ASC")
    suspend fun getByProfile(profileId: String): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE profileId = :profileId AND id = :questionId")
    suspend fun getById(profileId: String, questionId: String): QuestionEntity?

    @Query("SELECT * FROM questions WHERE profileId = :profileId AND displayedNumber = :number")
    suspend fun getByDisplayedNumber(profileId: String, number: Int): QuestionEntity?

    @Query("SELECT COALESCE(MAX(displayedNumber), 0) FROM questions WHERE profileId = :profileId")
    suspend fun maxDisplayedNumber(profileId: String): Int

    @Query("SELECT displayedNumber FROM questions WHERE profileId = :profileId")
    suspend fun displayedNumbers(profileId: String): List<Int>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(questions: List<QuestionEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(question: QuestionEntity)

    @Query("DELETE FROM questions WHERE profileId = :profileId AND id IN (:ids)")
    suspend fun deleteByIds(profileId: String, ids: List<String>)

    @Query("DELETE FROM questions WHERE profileId = :profileId")
    suspend fun deleteAll(profileId: String)

    @Query("SELECT COUNT(*) FROM questions WHERE profileId = :profileId")
    suspend fun count(profileId: String): Int
}

@Dao
interface StudyDao {
    @Query("SELECT * FROM pass_entries WHERE profileId = :profileId")
    fun observeEntries(profileId: String): Flow<List<PassEntryEntity>>

    @Query("SELECT * FROM pass_entries WHERE profileId = :profileId")
    suspend fun getEntries(profileId: String): List<PassEntryEntity>

    @Query("SELECT * FROM pass_entries WHERE profileId = :profileId AND passNumber = :pass AND questionId = :questionId")
    suspend fun getEntry(profileId: String, pass: Int, questionId: String): PassEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntry(entry: PassEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntries(entries: List<PassEntryEntity>)

    @Query("DELETE FROM pass_entries WHERE profileId = :profileId AND passNumber = :pass")
    suspend fun deletePass(profileId: String, pass: Int)

    @Query("DELETE FROM pass_entries WHERE profileId = :profileId")
    suspend fun deleteAllPasses(profileId: String)

    @Query("DELETE FROM notes WHERE profileId = :profileId")
    suspend fun deleteAllNotes(profileId: String)

    @Query("DELETE FROM eliminations WHERE profileId = :profileId")
    suspend fun deleteAllEliminations(profileId: String)

    @Query("SELECT * FROM notes WHERE profileId = :profileId")
    fun observeNotes(profileId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE profileId = :profileId")
    suspend fun getNotes(profileId: String): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE profileId = :profileId AND questionId = :questionId")
    suspend fun getNote(profileId: String, questionId: String): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE profileId = :profileId AND questionId = :questionId")
    suspend fun deleteNote(profileId: String, questionId: String)

    @Query("SELECT * FROM eliminations WHERE profileId = :profileId")
    fun observeEliminations(profileId: String): Flow<List<EliminationEntity>>

    @Query("SELECT * FROM eliminations WHERE profileId = :profileId")
    suspend fun getEliminations(profileId: String): List<EliminationEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertElimination(elimination: EliminationEntity)

    @Query("DELETE FROM eliminations WHERE profileId = :profileId AND questionId = :questionId AND optionIndex = :optionIndex")
    suspend fun deleteElimination(profileId: String, questionId: String, optionIndex: Int)

    @Query("SELECT * FROM shuffle_order WHERE profileId = :profileId ORDER BY position ASC")
    fun observeShuffle(profileId: String): Flow<List<ShuffleOrderEntity>>

    @Query("SELECT * FROM shuffle_order WHERE profileId = :profileId ORDER BY position ASC")
    suspend fun getShuffle(profileId: String): List<ShuffleOrderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShuffle(rows: List<ShuffleOrderEntity>)

    @Query("DELETE FROM shuffle_order WHERE profileId = :profileId")
    suspend fun clearShuffle(profileId: String)

    @Query("SELECT * FROM last_position WHERE profileId = :profileId")
    suspend fun getLastPosition(profileId: String): LastPositionEntity?

    @Query("SELECT * FROM last_position WHERE profileId = :profileId")
    fun observeLastPosition(profileId: String): Flow<LastPositionEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setLastPosition(position: LastPositionEntity)

    @Query("DELETE FROM last_position WHERE profileId = :profileId")
    suspend fun clearLastPosition(profileId: String)
}

@Dao
interface UndoDao {
    @Query("SELECT * FROM undo_slots WHERE profileId = :profileId")
    suspend fun get(profileId: String): UndoSlotEntity?

    @Query("SELECT * FROM undo_slots WHERE profileId = :profileId")
    fun observe(profileId: String): Flow<UndoSlotEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun set(slot: UndoSlotEntity)

    @Query("DELETE FROM undo_slots WHERE profileId = :profileId")
    suspend fun clear(profileId: String)
}

@Dao
interface ExamDao {
    @Query("SELECT * FROM exam_drafts WHERE profileId = :profileId")
    fun observeDraft(profileId: String): Flow<ExamDraftEntity?>

    @Query("SELECT * FROM exam_drafts WHERE profileId = :profileId")
    suspend fun getDraft(profileId: String): ExamDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDraft(draft: ExamDraftEntity)

    @Query("DELETE FROM exam_drafts WHERE profileId = :profileId")
    suspend fun deleteDraft(profileId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResult(result: ExamResultEntity): Long

    @Query("SELECT * FROM exam_results WHERE profileId = :profileId ORDER BY id DESC LIMIT 1")
    fun observeLatestResult(profileId: String): Flow<ExamResultEntity?>

    @Query("SELECT * FROM exam_results WHERE profileId = :profileId ORDER BY id DESC LIMIT 1")
    suspend fun getLatestResult(profileId: String): ExamResultEntity?

    @Query("SELECT * FROM exam_results WHERE profileId = :profileId ORDER BY id DESC")
    suspend fun getResults(profileId: String): List<ExamResultEntity>

    @Query("UPDATE exam_results SET invalidated = 1 WHERE profileId = :profileId AND id = :resultId")
    suspend fun invalidateResult(profileId: String, resultId: Long)

    @Query("SELECT * FROM exam_results WHERE profileId = :profileId")
    suspend fun getAllForProfile(profileId: String): List<ExamResultEntity>
}
