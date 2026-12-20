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
        helper.createDatabase(TEST_DB, 21).close()

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 22, true, YomuDatabase.MIGRATION_21_22)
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
            TEST_DB,
        ).addMigrations(*YomuDatabase.MIGRATIONS).build()
        db.openHelper.writableDatabase
        db.close()
    }

    private companion object {
        const val TEST_DB = "yomu-migration-test.db"
    }
}
