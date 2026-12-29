package app.yomu.data.source.lnreader

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LnPluginManagerTest {
    @Test
    fun `rejected update keeps the previous revision and plugin settings`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val manifest = LnPluginManifest(id = "test.novel", name = "Novel", version = "1")
        val manager = LnPluginManager(context) { it != "broken" }
        manager.install(manifest, "first")
        manager.saveSettings(manifest.id, mapOf("language" to "ru"))
        assertTrue(runCatching { manager.install(manifest.copy(version = "2"), "broken") }.isFailure)

        val restarted = LnPluginManager(context) { true }
        assertEquals(manifest, restarted.initialize().single().manifest)
        assertEquals("first", restarted.code(manifest.id))
        assertEquals(mapOf("language" to "ru"), restarted.settings(manifest.id))
        restarted.install(manifest.copy(version = "3"), "third")
        assertEquals("3", restarted.initialize().single().manifest.version)
        assertEquals("third", restarted.code(manifest.id))
        assertEquals(mapOf("language" to "ru"), restarted.settings(manifest.id))
    }
}
