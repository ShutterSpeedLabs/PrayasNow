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
    version = 8,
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
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                addColumnIfMissing(database, "cached_questions", "imageUrl", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(database, "cached_questions", "latexFormula", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(database, "cached_questions", "formulaDisplay", "TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Unicode formula display text, kept beside the LaTeX source of a question. */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                addColumnIfMissing(database, "cached_questions", "latexFormula", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(database, "cached_questions", "formulaDisplay", "TEXT NOT NULL DEFAULT ''")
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
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
