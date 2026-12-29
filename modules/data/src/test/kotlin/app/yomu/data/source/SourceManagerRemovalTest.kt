package app.yomu.data.source

import android.app.Application
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.catalog.CatalogRepository
import app.yomu.sources.local.LocalSource
import app.yomu.sources.opds.GutenbergSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class SourceManagerRemovalTest {
    private val context = RuntimeEnvironment.getApplication()
    private val db = YomuDatabase.build(context, inMemory = true)

    @After
    fun tearDown() {
        db.close()
        runBlocking { AppSettings(context).resetAll() }
    }

    private fun newManager(settings: AppSettings): SourceManager {
        val extensions = ExtensionManager(context, db, settings) { OkHttpClient() }
        return SourceManager(context, db, settings, extensions, YouTubeClient { OkHttpClient() })
    }

    @Test
    fun builtInSourceCanBeRemovedAndRestored() = runBlocking {
        val settings = AppSettings(context)
        settings.resetAll()
        val manager = newManager(settings)
        manager.ready.first { it }
        val gutenbergId = GutenbergSource().id
        assertNotNull(manager.get(gutenbergId))

        val result = manager.removeSource(gutenbergId)
        assertEquals(RemoveSourceResult.Removed, result)
        manager.sources.first { list -> list.none { it.id == gutenbergId } }
        assertNull(manager.get(gutenbergId))
        val removed = manager.removedBuiltIns.first { list -> list.any { it.id == gutenbergId } }
        assertTrue(removed.any { it.id == gutenbergId })

        manager.restoreBuiltInSource(gutenbergId)
        manager.sources.first { list -> list.any { it.id == gutenbergId } }
        assertNotNull(manager.get(gutenbergId))
        assertTrue(manager.removedBuiltIns.first { list -> list.none { it.id == gutenbergId } }.isEmpty())
    }

    @Test
    fun sourceWithSavedLibraryTitlesCannotBeRemoved() = runBlocking {
        val settings = AppSettings(context)
        settings.resetAll()
        val manager = newManager(settings)
        manager.ready.first { it }
        val gutenbergId = GutenbergSource().id
        db.catalog().insert(
            CatalogItemEntity(
                sourceId = gutenbergId,
                url = "/ebooks/1",
                title = "Saved Book",
                author = null,
                artist = null,
                description = null,
                genres = "",
                status = 0,
                coverUrl = null,
                type = "BOOK",
                favorite = true,
                categoryId = null,
                addedAt = 1L,
                lastUpdateAt = 1L,
                initialized = true,
            ),
        )

        val result = manager.removeSource(gutenbergId)
        assertEquals(RemoveSourceResult.BlockedByLibraryTitles(1), result)
        assertNotNull(manager.get(gutenbergId))
        assertEquals(1, db.catalog().countFavoritesBySource(gutenbergId))
    }

    @Test
    fun cachedNonFavoriteCatalogItemDoesNotBlockRemoval() = runBlocking {
        val settings = AppSettings(context)
        settings.resetAll()
        val manager = newManager(settings)
        manager.ready.first { it }
        val gutenbergId = GutenbergSource().id
        db.catalog().insert(
            CatalogItemEntity(
                sourceId = gutenbergId,
                url = "/ebooks/preview",
                title = "Preview Only",
                author = null,
                artist = null,
                description = null,
                genres = "",
                status = 0,
                coverUrl = null,
                type = "BOOK",
                favorite = false,
                categoryId = null,
                addedAt = 1L,
                lastUpdateAt = 1L,
                initialized = true,
            ),
        )

        assertEquals(RemoveSourceResult.Removed, manager.removeSource(gutenbergId))
        assertFalse(gutenbergId in manager.sources.first { list -> list.none { it.id == gutenbergId } }.map { it.id })
    }

    @Test
    fun localSourceCannotBeRemoved() = runBlocking {
        val settings = AppSettings(context)
        settings.resetAll()
        val manager = newManager(settings)
        manager.ready.first { it }

        assertEquals(RemoveSourceResult.NotRemovable, manager.removeSource(LocalSource.ID))
        assertNotNull(manager.get(LocalSource.ID))
    }

    @Test
    fun localSourceCallBypassesOfflineGuard() = runBlocking {
        val settings = AppSettings(context)
        settings.resetAll()
        val manager = newManager(settings)
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, null)
        val offlineMonitor = app.yomu.core.network.NetworkMonitor(context)
        assertFalse(offlineMonitor.isOnline)
        val repo = CatalogRepository(context, db, manager, settings, client = { OkHttpClient() }, network = offlineMonitor)
        val value = repo.sourceCall(LocalSource.ID) { "local-ok" }
        assertEquals("local-ok", value)
    }
}
