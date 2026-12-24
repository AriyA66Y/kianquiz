package com.kianquiz.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kianquiz.app.data.local.KianQuizDatabase
import com.kianquiz.app.data.repository.BankRepository
import com.kianquiz.app.data.repository.ProfileRepository
import com.kianquiz.app.data.repository.StudyRepository
import com.kianquiz.app.data.transfer.QuestionImportCodec
import com.kianquiz.app.data.transfer.ImportParseResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileIsolationTest {

    private lateinit var db: KianQuizDatabase
    private lateinit var profileRepo: ProfileRepository
    private lateinit var bankRepo: BankRepository
    private lateinit var studyRepo: StudyRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, KianQuizDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        profileRepo = ProfileRepository(db)
        bankRepo = BankRepository(db)
        studyRepo = StudyRepository(db.studyDao(), db.questionDao(), db.profileDao(), db.examDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun importOne(profileId: String, stem: String, number: Int) {
        val parsed = QuestionImportCodec.parseText(
            """[{"id":$number,"question":"$stem","options":["الف","ب"],"correctIndex":0}]""",
            "عمومی"
        ) as ImportParseResult.Success
        val plan = QuestionImportCodec.plan(parsed.items, bankRepo.existingDisplayIds(profileId), bankRepo.maxAllocatedId(profileId), true)
        bankRepo.importQuestions(profileId, plan, System.currentTimeMillis())
    }

    @Test
    fun profilesAreIsolatedEvenWhenDisplayedNumbersMatch() = runBlocking {
        val a = profileRepo.createProfile("پروفایل الف")
        val b = profileRepo.createProfile("پروفایل ب")
        profileRepo.switchProfile(a)
        importOne(a, "سوال الف", 1)
        importOne(b, "سوال ب", 1)

        val qa = db.questionDao().getByDisplayedNumber(a, 1)!!
        val qb = db.questionDao().getByDisplayedNumber(b, 1)!!
        assertNotEquals(qa.id, qb.id)

        studyRepo.answer(a, 1, qa.id, 0, 0)
        studyRepo.toggleFlag(a, 1, qa.id)
        studyRepo.saveNote(a, qa.id, "یادداشت الف", 0)

        assertEquals(1, db.studyDao().getEntries(a).size)
        assertEquals(0, db.studyDao().getEntries(b).size)
        assertEquals(0, db.studyDao().getNotes(b).size)
        assertEquals(0, db.studyDao().getEliminations(b).size)

        profileRepo.updateSettings(a) { it.copy(pageSize = 30) }
        assertEquals(30, db.profileDao().getSettings(a)!!.pageSize)
        assertEquals(50, db.profileDao().getSettings(b)!!.pageSize)

        profileRepo.deleteProfile(b)
        assertEquals(a, db.profileDao().getAppState()!!.activeProfileId)
        assertNull(db.profileDao().getById(b))
        assertEquals(1, db.questionDao().getByProfile(a).size)
    }

    @Test
    fun deletingTheLastProfileCreatesACleanDefault() = runBlocking {
        val only = profileRepo.createProfile("تنها")
        profileRepo.deleteProfile(only)
        val active = db.profileDao().getAppState()!!.activeProfileId!!
        assertEquals(1, db.profileDao().count())
        assertNotEquals(only, active)
        assertEquals(0, db.questionDao().getByProfile(active).size)
    }

    @Test
    fun failedTransactionLeavesActiveProfileAndRecordsIntact() = runBlocking {
        val a = profileRepo.createProfile("الف")
        val before = db.profileDao().getAll()
        try {
            db.withTransaction {
                db.profileDao().insert(com.kianquiz.app.data.local.ProfileEntity("broken", "خراب", "ب", 0, 0))
                error("simulated failure")
            }
        } catch (e: IllegalStateException) {
            // expected
        }
        assertEquals(before.map { it.id }, db.profileDao().getAll().map { it.id })
        assertEquals(a, db.profileDao().getAppState()!!.activeProfileId)
    }
}
