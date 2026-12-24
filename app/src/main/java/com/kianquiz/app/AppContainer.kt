package com.kianquiz.app

import android.content.Context
import com.kianquiz.app.data.local.KianQuizDatabase
import com.kianquiz.app.data.repository.BackupRepository
import com.kianquiz.app.data.repository.BankRepository
import com.kianquiz.app.data.repository.ExamRepository
import com.kianquiz.app.data.repository.ProfileRepository
import com.kianquiz.app.data.repository.StudyRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Small manual application container: database, repositories, clocks and dispatchers. */
class AppContainer(context: Context) {
    val database: KianQuizDatabase = KianQuizDatabase.build(context)

    val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    val clock: () -> Long = { System.currentTimeMillis() }
    val elapsedRealtime: () -> Long = { android.os.SystemClock.elapsedRealtime() }

    val profileRepository = ProfileRepository(database)
    val bankRepository = BankRepository(database)
    val studyRepository = StudyRepository(database.studyDao(), database.questionDao(), database.profileDao(), database.examDao())
    val examRepository = ExamRepository(database, clock, elapsedRealtime)
    val backupRepository = BackupRepository(database)
}
