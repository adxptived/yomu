package app.yomu.data.backup

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OneDriveSyncBackendTest {
    @Test
    fun `missing app-folder file is treated as empty`() = runBlocking {
        MockWebServer().use { server ->
            val backend = OneDriveSyncBackend(OkHttpClient(), { "token" }, "account", server.url("/v1.0").toString())
            server.enqueue(MockResponse().setResponseCode(404))
            assertNull(backend.read())
            assertEquals("/v1.0/me/drive/special/approot:/yomu-sync.json", server.takeRequest().path)
        }
    }

    @Test
    fun `small update uses etag conditional upload`() = runBlocking {
        MockWebServer().use { server ->
            val backend = OneDriveSyncBackend(OkHttpClient(), { "token" }, "account", server.url("/v1.0").toString())
            server.enqueue(MockResponse().setResponseCode(200))
            backend.write("next".encodeToByteArray(), SyncFile("before".encodeToByteArray(), "etag-1"))
            val request = server.takeRequest()
            assertEquals("/v1.0/me/drive/special/approot:/yomu-sync.json:/content", request.path)
            assertEquals("etag-1", request.getHeader("If-Match"))
            assertEquals("next", request.body.readUtf8())
        }
    }
}
