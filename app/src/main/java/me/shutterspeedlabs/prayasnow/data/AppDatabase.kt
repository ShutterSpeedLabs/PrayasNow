package me.shutterspeedlabs.prayasnow.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import javax.inject.Singleton

@Database(
    entities = [
        User::class,
        CachedExam::class,
        CachedTest::class,
        CachedQuestion::class,
        CachedSession::class,
        CachedAttempt::class,
        CachedBookmark::class,
        OutboxEntry::class
    ],
    version = 7,
    exportSchema = true
)
@Singleton
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun contentDao(): ContentDao
    abstract fun userDataDao(): UserDataDao
    abstract fun outboxDao(): OutboxDao

    companion object {
        private const val DB_NAME = "prayasnow"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Version 5 adds the reference column to cached questions. This one is a real
         * migration rather than another destructive reset: wiping the database on upgrade
         * also wipes the outbox, and attempts queued offline that had not reached Firestore
         * yet would be gone with nothing left to re-download them.
         */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE cached_questions ADD COLUMN referenceJson TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        /** The public handle the leaderboard shows instead of a name or an email. */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE users ADD COLUMN alias TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        /** Optional image shown above a question's options; empty for text-only questions. */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE cached_questions ADD COLUMN imageUrl TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        /**
         * Version 4 replaces the old single-question quiz tables. There is no released
         * build with user data, so a destructive upgrade is safe; the catalogue is
         * re-seeded and the user's Firestore history is pulled back on next launch.
         */
        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
