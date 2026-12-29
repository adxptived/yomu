package app.yomu.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YomuDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        YomuDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migrate21To22CreatesHubFeedCacheTable() {
        val path = databasePath("yomu-migration-test.db")
        helper.createDatabase(path, 21).close()

        val migrated = helper.runMigrationsAndValidate(path, 22, true, YomuDatabase.MIGRATION_21_22)
        migrated.execSQL(
            "INSERT INTO hub_feed_cache (sourceId, browseTab, configFingerprint, itemsJson, fetchedAtMs) " +
                "VALUES (1, 'POPULAR', '', '[]', 123456)",
        )
        migrated.query("SELECT sourceId, browseTab, fetchedAtMs FROM hub_feed_cache").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals(1L, cursor.getLong(0))
            assertEquals("POPULAR", cursor.getString(1))
            assertEquals(123456L, cursor.getLong(2))
        }
        migrated.close()

        val db = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            YomuDatabase::class.java,
            path,
        ).addMigrations(*YomuDatabase.MIGRATIONS).build()
        db.openHelper.writableDatabase
        db.close()
    }

    @Test
    fun migrate22To23AddsSourceOriginAndRemoteBookBindings() {
        val path = databasePath("yomu-migration-22-23-test.db")
        val db22 = helper.createDatabase(path, 22)
        db22.execSQL(
            "INSERT INTO sources (id, name, lang, kind, pinned, enabled, configJson, lastUsedAt) " +
                "VALUES (77, 'Calibre', 'all', 'opds', 1, 1, '{\"url\":\"https://example.org/opds\"}', 100)",
        )
        db22.close()

        val migrated = helper.runMigrationsAndValidate(path, 23, true, YomuDatabase.MIGRATION_22_23)
        migrated.query("SELECT originRepoUrl, sortOrder FROM sources WHERE id = 77").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals(null, cursor.getString(0))
            assertEquals(0, cursor.getInt(1))
        }
        migrated.execSQL(
            "INSERT INTO books (id, title, sortTitle, authorsText, format, uri, isLinked, fileSize, status, isManga, addedAt, progress, favorite, rating, uploadDate, metaUpdatedAt) " +
                "VALUES (10, 'Audio Book', 'audio book', 'Author', 'AUDIO', 'file:///a.yaudio', 0, 100, 'NEW', 0, 1, 0.0, 0, 0, 0, 0)",
        )
        migrated.execSQL(
            "INSERT INTO remote_book_bindings (bookId, sourceId, remoteItemId, lastSyncedPosMs, lastSyncedAt) " +
                "VALUES (10, 99, 'li_abc', 45000, 123456)",
        )
        migrated.query("SELECT sourceId, remoteItemId, lastSyncedPosMs FROM remote_book_bindings WHERE bookId = 10").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals(99L, cursor.getLong(0))
            assertEquals("li_abc", cursor.getString(1))
            assertEquals(45000L, cursor.getLong(2))
        }
        migrated.close()
    }

    @Test
    fun migrate23To24CreatesRatingsTablesAndBackfillsBooks() {
        val path = databasePath("yomu-migration-23-24-test.db")
        val db23 = helper.createDatabase(path, 23)
        db23.execSQL(
            "INSERT INTO books (id, title, sortTitle, authorsText, format, uri, isLinked, fileSize, status, isManga, addedAt, progress, favorite, rating, uploadDate, metaUpdatedAt) " +
                "VALUES (42, 'Dune', 'dune', 'Frank Herbert', 'EPUB', 'file:///dune.epub', 0, 1024, 'FINISHED', 0, 1, 1.0, 1, 5, 0, 999)",
        )
        db23.close()

        val migrated = helper.runMigrationsAndValidate(path, 24, true, YomuDatabase.MIGRATION_23_24)
        migrated.query("SELECT COUNT(*) FROM rating_tiers").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals(5, c.getInt(0))
        }
        migrated.query("SELECT score100, bookId FROM work_ratings WHERE workKey = 'book:42'").use { c ->
            assertEquals(true, c.moveToFirst())
            assertEquals(100, c.getInt(0))
            assertEquals(42L, c.getLong(1))
        }
        migrated.close()
    }

    // Room 2.8 checks the configured name against the resolved path. Under Robolectric on
    // Windows, passing only the filename makes the SQLite driver compare two different strings.
    private fun databasePath(name: String) =
        InstrumentationRegistry.getInstrumentation().targetContext.getDatabasePath(name).absolutePath
}
