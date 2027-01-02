package app.yomu.data.backup

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse as MockResponse3
import mockwebserver3.MockWebServer as MockWebServer3
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Verifies cloud sync backends fail closed on HTTP 5xx, rate-limiting, and malformed responses
 * instead of treating server errors as "remote file absent" (which could overwrite user data).
 */
class CloudSyncErrorHandlingTest {

    @Test
    fun `DropboxSyncBackend fails closed on 503 and malformed error responses`() = runBlocking {
        MockWebServer().use { server ->
            val base = server.url("/2").toString()
            val backend = DropboxSyncBackend(OkHttpClient(), { "token" }, "account", base, base)

            server.enqueue(MockResponse().setResponseCode(503).setBody("service unavailable"))
            val err503 = runCatching { backend.read() }.exceptionOrNull()
            assertNotNull("503 must fail loudly, not look like empty remote", err503)

            server.enqueue(MockResponse().setResponseCode(409).setBody("{not valid json"))
            val err409 = runCatching { backend.read() }.exceptionOrNull()
            assertNotNull("Malformed 409 must not be treated as not_found", err409)
        }
    }

    @Test
    fun `OneDriveSyncBackend fails closed on 503 and 500 during read and write`() = runBlocking {
        MockWebServer().use { server ->
            val backend = OneDriveSyncBackend(OkHttpClient(), { "token" }, "account", server.url("/v1.0").toString())

            server.enqueue(MockResponse().setResponseCode(503).setBody("temporarily unavailable"))
            assertNotNull("503 read must throw", runCatching { backend.read() }.exceptionOrNull())

            server.enqueue(MockResponse().setResponseCode(500).setBody("internal error"))
            assertNotNull(
                "500 write must throw",
                runCatching { backend.write("payload".encodeToByteArray(), null) }.exceptionOrNull(),
            )
        }
    }

    @Test
    fun `WebDavSyncBackend fails closed on 503 and does not report file absent`() = runBlocking {
        val server = MockWebServer3().apply {
            enqueue(MockResponse3.Builder().code(503).body("busy").build())
            start()
        }
        try {
            val dav = WebDavSyncBackend(OkHttpClient(), server.url("/dav/Yomu").toString(), "me", "secret")
            val err = runCatching { dav.read() }.exceptionOrNull()
            assertTrue("503 must throw IOException, got $err", err is IOException)
        } finally {
            server.close()
        }
    }
}
