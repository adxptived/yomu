package app.yomu.data.repository

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StatsSettingsWiringTest {
    @Test
    fun recordSessionRespectsShowReadingStatsSetting() = runBlocking {
        val context = RuntimeEnvironment.getApplication() as Context
        val dir = Files.createTempDirectory("stats-settings-test").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(dir, "settings.preferences_pb") }
        val settings = AppSettings(store)
        val db = YomuDatabase.build(context, inMemory = true)
        try {
            val repo = StatsRepositoryImpl(db, settings)
            settings.showReadingStats.set(false)
            repo.recordSession(bookId = null, startedAt = 1_000L, durationMs = 60_000L, pages = 5, chars = 1000L)
            assertEquals(0, repo.observeSessions().first().size)

            settings.showReadingStats.set(true)
            repo.recordSession(bookId = null, startedAt = 2_000L, durationMs = 60_000L, pages = 5, chars = 1000L)
            assertEquals(1, repo.observeSessions().first().size)
        } finally {
            db.close()
            scope.cancel()
            dir.deleteRecursively()
        }
    }
}
