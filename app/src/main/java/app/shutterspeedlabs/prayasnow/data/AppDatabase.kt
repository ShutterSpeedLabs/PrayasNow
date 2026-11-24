package app.shutterspeedlabs.prayasnow.data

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
        CachedNote::class,
        CachedDownload::class,
        ReviewItem::class,
        QuestionFts::class,
        OutboxEntry::class
    ],
    version = 13,
    exportSchema = true
)
@Singleton
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun contentDao(): ContentDao
    abstract fun userDataDao(): UserDataDao
    abstract fun outboxDao(): OutboxDao
    abstract fun downloadDao(): DownloadDao
    abstract fun reviewDao(): ReviewDao
    abstract fun questionFtsDao(): QuestionFtsDao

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
        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE cached_questions ADD COLUMN referenceJson TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        /** The public handle the leaderboard shows instead of a name or an email. */
        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE users ADD COLUMN alias TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        /**
         * Adds a column only when the table does not already have it. Migrations have to
         * stay idempotent here: the same build shipped to a device once with a schema that
         * Room could not validate, so the on-disk table may already contain the column.
         */
        private fun Migration.addColumnIfMissing(
            database: SupportSQLiteDatabase,
            table: String,
            column: String,
            definition: String
        ) {
            val hasColumn = database.query("PRAGMA table_info(" + table + ")").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                if (nameIndex < 0) return@use false
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIndex) == column) return@use true
                }
                false
            }
            if (!hasColumn) {
                database.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition)
            }
        }

        /** Optional image shown above a question's options; empty for text-only questions. */
        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                addColumnIfMissing(database, "cached_questions", "imageUrl", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(database, "cached_questions", "latexFormula", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(database, "cached_questions", "formulaDisplay", "TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * Version 9 adds the indices the hot queries were missing (mirrored by the @Index
         * annotations in OfflineCache.kt). Names follow Room's own default
         * `index_<table>_<cols>` convention so schema validation passes. The migration
         * only covers databases upgrading 8 → 9; devices at ≤ 7 take the destructive
         * reset and get the indices from the entity schema.
         */
        internal val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_attempts_uid_submittedAtMs " +
                        "ON attempts(uid, submittedAtMs)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_attempts_uid_testId_submittedAtMs " +
                        "ON attempts(uid, testId, submittedAtMs)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_sessions_uid_state_updatedAtMs " +
                        "ON sessions(uid, state, updatedAtMs)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_outbox_uid_createdAtMs " +
                        "ON outbox(uid, createdAtMs)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_cached_tests_examId_isActive_isPublished_sortOrder " +
                        "ON cached_tests(examId, isActive, isPublished, sortOrder)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_cached_questions_testId_isActive_orderIndex " +
                        "ON cached_questions(testId, isActive, orderIndex)"
                )
            }
        }

        /**
         * Version 10 adds the offline-download marker table. A real migration, not a
         * destructive reset: the mirror is the product, and wiping it would also wipe
         * the outbox and any attempt queued offline that had not reached Firestore yet.
         */
        internal val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS cached_downloads (" +
                        "`testId` TEXT NOT NULL, " +
                        "`examId` TEXT NOT NULL, " +
                        "`questionCount` INTEGER NOT NULL, " +
                        "`downloadedAtMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`testId`))"
                )
            }
        }

        /**
         * Version 11 adds the spaced-repetition queue. A real migration, for the same
         * reason as 9→10: the mirror holds the student's offline work, and a destructive
         * reset would drop the outbox with it.
         */
        /**
         * Version 12 adds the full-text index over the offline question mirror. Real migration
         * for the same reason as 9→10 and 10→11: the mirror is the product and a destructive
         * reset would drop the outbox with it.
         */
        /**
         * Version 13 adds the student's own notes on questions. A real migration, like every
         * other schema change in this app: the mirror holds offline work, and a destructive
         * reset would drop the outbox with it.
         */
        internal val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `question_notes` (" +
                        "`uid` TEXT NOT NULL, " +
                        "`questionId` TEXT NOT NULL, " +
                        "`updatedAtMs` INTEGER NOT NULL, " +
                        "`payloadJson` TEXT NOT NULL, " +
                        "PRIMARY KEY(`uid`, `questionId`))"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_question_notes_uid` " +
                        "ON `question_notes` (`uid`)"
                )
            }
        }

        internal val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `question_fts` USING fts4(" +
                        "`questionId` TEXT NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`topic` TEXT NOT NULL, " +
                        "`sectionName` TEXT NOT NULL, " +
                        "`examId` TEXT NOT NULL, " +
                        "`examName` TEXT NOT NULL)"
                )
            }
        }

        internal val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS review_items (" +
                        "`uid` TEXT NOT NULL, " +
                        "`questionId` TEXT NOT NULL, " +
                        "`testId` TEXT NOT NULL, " +
                        "`ease` REAL NOT NULL, " +
                        "`intervalDays` INTEGER NOT NULL, " +
                        "`dueAtMs` INTEGER NOT NULL, " +
                        "`lastReviewedAtMs` INTEGER NOT NULL, " +
                        "`lapses` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`uid`, `questionId`))"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_review_items_uid_dueAtMs " +
                        "ON review_items(uid, dueAtMs)"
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
                    // MIGRATION_7_8 was removed: it only duplicated MIGRATION_6_7's
                    // columns. Devices still at version 7 take the destructive reset and
                    // re-pull their data from Firestore.
                    .addMigrations(
                        MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_8_9,
                        MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13
                    )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
