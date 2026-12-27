package com.kianquiz.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProfileEntity::class,
        ProfileSettingsEntity::class,
        AppStateEntity::class,
        QuestionEntity::class,
        PassEntryEntity::class,
        NoteEntity::class,
        EliminationEntity::class,
        ShuffleOrderEntity::class,
        LastPositionEntity::class,
        UndoSlotEntity::class,
        ExamDraftEntity::class,
        ExamResultEntity::class
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class KianQuizDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun questionDao(): QuestionDao
    abstract fun studyDao(): StudyDao
    abstract fun undoDao(): UndoDao
    abstract fun examDao(): ExamDao

    companion object {
        /** Adds per-profile topic ordering without touching existing rows. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE profile_settings ADD COLUMN topicSortMode TEXT NOT NULL DEFAULT 'AUTO'")
                db.execSQL("ALTER TABLE profile_settings ADD COLUMN topicOrder TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Adds the per-profile reading font scale (percent) without touching existing rows. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE profile_settings ADD COLUMN fontScale INTEGER NOT NULL DEFAULT 100")
            }
        }

        /** Adds study-screen preferences (header reveal, remembered filters, restore position). */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE profile_settings ADD COLUMN revealHeaderOnScrollUp INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE profile_settings ADD COLUMN rememberFilters INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE profile_settings ADD COLUMN restoreLastPlace INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE profile_settings ADD COLUMN studyState TEXT NOT NULL DEFAULT ''")
            }
        }

        fun build(context: Context): KianQuizDatabase =
            Room.databaseBuilder(context, KianQuizDatabase::class.java, "kianquiz.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
