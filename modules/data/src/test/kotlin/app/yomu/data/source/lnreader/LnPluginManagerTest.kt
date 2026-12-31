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
    fun storageIsScopedAndOldRevisionsCannotWrite() = runBlocking {
        val manager = LnPluginManager(RuntimeEnvironment.getApplication()) { true }
        val manifest = LnPluginManifest(id = "test.storage", name = "Storage", version = "1")
        val plugin = manager.install(manifest, "first")
        val value = kotlinx.serialization.json.JsonPrimitive(42)
        manager.mutateStorage(plugin, "state", "set", "x", value)
        manager.mutateStorage(plugin, "web", "set", "x", value)
        manager.mutateStorage(plugin, "web", "set", "y", value)
        manager.mutateStorage(plugin, "web", "delete", "x", null)
        assertEquals(mapOf("y" to "42"), manager.webStorage(manifest.id))
        assertEquals(mapOf("x" to "42"), manager.stateStorage(manifest.id))
        assertTrue(manager.webStorage("test.other").isEmpty())
        manager.mutateStorage(plugin, "state", "clear", "", null)
        assertTrue(manager.stateStorage(manifest.id).isEmpty())
        manager.install(manifest.copy(version = "2"), "second")
        assertTrue(runCatching { manager.mutateStorage(plugin, "web", "clear", "", null) }.isFailure)
        assertEquals(mapOf("y" to "42"), manager.webStorage(manifest.id))
    }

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
