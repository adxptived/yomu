package app.yomu.data.backup

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DropboxSyncBackendTest {
    @Test
    fun `reads the revision and uses it when updating`() = runBlocking {
        MockWebServer().use { server ->
            val base = server.url("/2").toString()
            val backend = DropboxSyncBackend(OkHttpClient(), { "test-token" }, "account", base, base)
            server.enqueue(MockResponse().setHeader("Dropbox-API-Result", """{"rev":"revision-1"}""").setBody("before"))
            server.enqueue(MockResponse().setResponseCode(200))
            val previous = backend.read()
            assertEquals("revision-1", previous?.tag)
            backend.write("after".encodeToByteArray(), previous)
            assertEquals("/2/files/download", server.takeRequest().path)
            val upload = server.takeRequest()
            assertEquals("/2/files/upload", upload.path)
            assertTrue(upload.getHeader("Dropbox-API-Arg").orEmpty().contains("revision-1"))
            assertEquals("after", upload.body.readUtf8())
        }
    }

    @Test
    fun `only an explicit not found response is treated as no file`() = runBlocking {
        MockWebServer().use { server ->
            val base = server.url("/2").toString()
            val backend = DropboxSyncBackend(OkHttpClient(), { "test-token" }, "account", base, base)
            server.enqueue(MockResponse().setResponseCode(409).setBody("""{"error_summary":"path/not_found/"}"""))
            assertNull(backend.read())
            server.enqueue(MockResponse().setResponseCode(409).setBody("""{"error_summary":"path/conflict/file/"}"""))
            assertTrue(runCatching { backend.write("new".encodeToByteArray(), null) }.exceptionOrNull() is SyncConflictException)
        }
    }
}
