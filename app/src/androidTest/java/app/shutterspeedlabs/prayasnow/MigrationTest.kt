package app.shutterspeedlabs.prayasnow

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.shutterspeedlabs.prayasnow.data.AppDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * Migrates the real database from version 8 to the current version and proves the outbox
 * survives.
 *
 * This is the test that matters most in the project. The outbox is the product: it holds
 * every write the student made offline, waiting to reach Firestore. A migration that drops
 * or recreates the `outbox` table would silently lose those writes, and no other test would
 * notice — the app would look fine and the student's attempt would simply never sync.
 *
 * Room's `fallbackToDestructiveMigration()` would make this pass by wiping everything, which
 * is exactly the failure mode this test exists to catch: it asserts rows are still present
 * after the migration, so a destructive fallback fails the test instead of hiding the loss.
 *
 * Uses the exported schemas in `app/schemas/`, so the "old" database is the real shape Room
 * shipped, not a hand-written approximation.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val dbName = "migration-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @After
    fun tearDown() {
        // MigrationTestHelper has no close(); the databases it hands out are closed via
        // closeWhenFinished, and the helper cleans up its own temp files on GC.
    }

    @Test
    fun migrate8To13KeepsTheOutboxRows() {
        // A row in the shape version 8 wrote. The column set matters: if a later migration
        // recreated the table instead of altering it, this insert would fail or vanish.
        helper.createDatabase(dbName, 8).apply {
            execSQL(
                "INSERT INTO outbox (id, uid, kind, docId, payloadJson, createdAtMs, attempts) " +
                    "VALUES ('attempt|uid1|a1', 'uid1', 'ATTEMPT', 'a1', '{}', 1000, 0)"
            )
        }

        val db = helper.runMigrationsAndValidate(
            dbName,
            13,
            true,
            AppDatabase.MIGRATION_8_9,
            AppDatabase.MIGRATION_9_10,
            AppDatabase.MIGRATION_10_11,
            AppDatabase.MIGRATION_11_12,
            AppDatabase.MIGRATION_12_13
        )

        val rows = db.query("SELECT id, uid, kind FROM outbox")
        rows.use {
            assertTrue("the outbox row must survive the migration", it.moveToFirst())
            assertEquals("attempt|uid1|a1", it.getString(0))
            assertEquals("uid1", it.getString(1))
            assertEquals("ATTEMPT", it.getString(2))
        }
    }

    @Test
    fun migrate8To13KeepsAQueuedNoteWrite() {
        // Notes were added in v13; a row queued before the upgrade must still be there, or a
        // student's offline note is lost on the upgrade that introduced notes.
        helper.createDatabase(dbName, 8).apply {
            execSQL(
                "INSERT INTO outbox (id, uid, kind, docId, payloadJson, createdAtMs, attempts) " +
                    "VALUES ('note|uid1|q1', 'uid1', 'NOTE', 'q1', '{\"body\":\"hi\"}', 2000, 1)"
            )
        }

        val db = helper.runMigrationsAndValidate(
            dbName,
            13,
            true,
            AppDatabase.MIGRATION_8_9,
            AppDatabase.MIGRATION_9_10,
            AppDatabase.MIGRATION_10_11,
            AppDatabase.MIGRATION_11_12,
            AppDatabase.MIGRATION_12_13
        )

        val rows = db.query("SELECT kind, attempts FROM outbox WHERE id = 'note|uid1|q1'")
        rows.use {
            assertTrue(it.moveToFirst())
            assertEquals("NOTE", it.getString(0))
            assertEquals(1, it.getInt(1))
        }
    }

    @Test
    fun migratedDatabaseMatchesTheCurrentSchema() {
        // runMigrationsAndValidate already asserts this against 13.json; kept as an explicit
        // test so a failure names the schema rather than "migration failed".
        helper.createDatabase(dbName, 8)
        val db = helper.runMigrationsAndValidate(
            dbName,
            13,
            true,
            AppDatabase.MIGRATION_8_9,
            AppDatabase.MIGRATION_9_10,
            AppDatabase.MIGRATION_10_11,
            AppDatabase.MIGRATION_11_12,
            AppDatabase.MIGRATION_12_13
        )
        db.use {
            assertTrue("migration should reach the current version", it.isOpen)
        }
    }
}