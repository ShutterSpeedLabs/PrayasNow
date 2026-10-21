package com.example.prayasnow.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import javax.inject.Singleton

/**
 * Local mirror of the Firestore content the user needs offline, plus their in-flight
 * quiz progress and a queue of writes waiting to reach Firestore. Firestore stays the
 * source of truth; nothing here is authoritative.
 */
@Database(
    entities = [
        User::class,
        Quiz::class,
        CachedSubject::class,
        CachedQuiz::class,
        CachedResume::class,
        CachedAttempt::class,
        OutboxEntry::class
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 2, to = 3)]
)
@TypeConverters(Converters::class)
@Singleton
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun quizDao(): QuizDao
    abstract fun contentCacheDao(): ContentCacheDao
    abstract fun userCacheDao(): UserCacheDao
    abstract fun outboxDao(): OutboxDao

    companion object {
        private const val DB_NAME = "prayasnow_mirror"

        /** v2 adds per-question points for points-based scoring. */
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE quizzes ADD COLUMN points INTEGER NOT NULL DEFAULT 1")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
        }
    }
}
