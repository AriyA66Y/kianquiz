package com.kianquiz.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kianquiz.app.data.local.KianQuizDatabase
import com.kianquiz.app.data.repository.BankMutationOutcome
import com.kianquiz.app.data.repository.BankRepository
import com.kianquiz.app.data.repository.ImportOutcome
import com.kianquiz.app.data.repository.ProfileRepository
import com.kianquiz.app.data.repository.UndoOutcome
import com.kianquiz.app.data.transfer.ImportParseResult
import com.kianquiz.app.data.transfer.QuestionImportCodec
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuestionBankTransactionTest {

    private lateinit var db: KianQuizDatabase
    private lateinit var profileRepo: ProfileRepository
    private lateinit var bankRepo: BankRepository
    private var profileId: String = ""

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, KianQuizDatabase::class.java).allowMainThreadQueries().build()
        profileRepo = ProfileRepository(db)
        bankRepo = BankRepository(db)
        profileId = profileRepo.createProfile("آزمون بانک")
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun planFor(json: String) = QuestionImportCodec.plan(
        (QuestionImportCodec.parseText(json, "عمومی") as ImportParseResult.Success).items,
        bankRepo.existingDisplayIds(profileId), bankRepo.maxAllocatedId(profileId), true
    )

    @Test
    fun importAppendsAndUndoRemovesOnlyAddedRows() = runBlocking {
        val plan = planFor("""[{"id":1,"question":"س۱","options":["a","b"],"correctIndex":0},{"id":2,"question":"س۲","options":["a","b"],"correctIndex":1}]""")
        val outcome = bankRepo.importQuestions(profileId, plan, 0)
        assertTrue(outcome is ImportOutcome.Success)
        assertEquals(2, db.questionDao().getByProfile(profileId).size)
        val undo = bankRepo.undoLast(profileId)
        assertTrue(undo is UndoOutcome.Success)
        assertEquals(0, db.questionDao().getByProfile(profileId).size)
    }

    @Test
    fun idConflictWritesZeroRows() = runBlocking {
        val first = planFor("""[{"id":1,"question":"س۱","options":["a","b"],"correctIndex":0}]""")
        bankRepo.importQuestions(profileId, first, 0)
        val conflicting = first // same planned id again
        val outcome = bankRepo.importQuestions(profileId, conflicting, 1)
        assertTrue(outcome is ImportOutcome.IdConflict)
        assertEquals(1, db.questionDao().getByProfile(profileId).size)
    }

    @Test
    fun deleteTopicUndoRestoresSameIdsAndReviewData() = runBlocking {
        val plan = planFor("""[{"id":1,"question":"س۱","options":["a","b"],"correctIndex":0}]""")
        bankRepo.importQuestions(profileId, plan, 0)
        val q = db.questionDao().getByProfile(profileId).first()
        db.studyDao().upsertEntry(com.kianquiz.app.data.local.PassEntryEntity(profileId, 1, q.id, 0, "correct", true))
        db.studyDao().upsertNote(com.kianquiz.app.data.local.NoteEntity(profileId, q.id, "نکته", 0))

        val del = bankRepo.deleteTopic(profileId, q.topic, 1)
        assertTrue(del is BankMutationOutcome.Success)
        assertEquals(0, db.questionDao().getByProfile(profileId).size)

        val undo = bankRepo.undoLast(profileId)
        assertTrue(undo is UndoOutcome.Success)
        val restored = db.questionDao().getByProfile(profileId).first()
        assertEquals(q.id, restored.id)
        assertEquals(1, db.studyDao().getEntries(profileId).size)
        assertEquals("نکته", db.studyDao().getNotes(profileId).first().text)
    }

    @Test
    fun bankMutationsAreBlockedWhileExamDraftExists() = runBlocking {
        val plan = planFor("""[{"id":1,"question":"س۱","options":["a","b"],"correctIndex":0}]""")
        bankRepo.importQuestions(profileId, plan, 0)
        val q = db.questionDao().getByProfile(profileId).first()
        val examRepo = com.kianquiz.app.data.repository.ExamRepository(db, { 0 }, { 0 })
        examRepo.startDraft(profileId, 1, listOf(q.id))
        val outcome = bankRepo.deleteTopic(profileId, q.topic, 1)
        assertTrue(outcome is BankMutationOutcome.BlockedByActiveExam)
        assertEquals(1, db.questionDao().getByProfile(profileId).size)
    }
}
