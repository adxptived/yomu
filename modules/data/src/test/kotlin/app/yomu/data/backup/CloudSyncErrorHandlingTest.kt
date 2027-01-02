package app.yomu.data.backup

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import mockwebserver3.MockResponse as MockResponse3
import mockwebserver3.MockWebServer as MockWebServer3
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Verifies cloud sync backends fail closed on HTTP failures, timeouts, cancellation, and
 * malformed responses instead of treating server errors as "remote file absent" (which could
 * overwrite user data).
 */
class CloudSyncErrorHandlingTest {

    private fun timedClient(): OkHttpClient =
        OkHttpClient.Builder()
            .readTimeout(150, TimeUnit.MILLISECONDS)
            .build()

    private fun stalledServer(): MockWebServer = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
        }
    }

    private suspend fun assertPromptIOException(
        what: String,
        maxMillis: Long = 2_000,
        block: suspend () -> Unit,
    ) {
        val started = System.nanoTime()
        val error = runCatching { block() }.exceptionOrNull()
        val elapsedMillis = (System.nanoTime() - started) / 1_000_000
        assertTrue("$what must throw IOException, got $error", error is IOException)
        assertTrue("$what must fail promptly, took ${elapsedMillis}ms", elapsedMillis <= maxMillis)
    }

    private fun assertSyncHttp(error: Throwable?, status: Int) {
        assertTrue("Expected SyncHttpException($status), got $error", error is SyncHttpException)
        assertEquals(status, (error as SyncHttpException).status)
    }

    private fun assertSyncConflict(error: Throwable?) {
        assertTrue("Expected SyncConflictException, got $error", error is SyncConflictException)
    }

    // ---- Dropbox ----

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
    fun `DropboxSyncBackend read times out on stalled download`() = runBlocking {
        stalledServer().use { server ->
            val base = server.url("/2").toString()
            val backend = DropboxSyncBackend(timedClient(), { "token" }, "account", base, base)
            assertPromptIOException("Dropbox stalled download") { backend.read() }
        }
    }

    @Test
    fun `DropboxSyncBackend rejects 401 unauthorized`() = runBlocking {
        MockWebServer().use { server ->
            val base = server.url("/2").toString()
            val backend = DropboxSyncBackend(OkHttpClient(), { "token" }, "account", base, base)
            server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error_summary":"expired_access_token/"}"""))
            val error = runCatching { backend.read() }.exceptionOrNull()
            assertSyncHttp(error, 401)
        }
    }

    @Test
    fun `DropboxSyncBackend fails closed when download omits revision header`() = runBlocking {
        MockWebServer().use { server ->
            val base = server.url("/2").toString()
            val backend = DropboxSyncBackend(OkHttpClient(), { "token" }, "account", base, base)
            server.enqueue(MockResponse().setResponseCode(200).setBody("payload"))
            val error = runCatching { backend.read() }.exceptionOrNull()
            assertTrue("Missing Dropbox-API-Result must throw IOException, got $error", error is IOException)
        }
    }

    @Test
    fun `DropboxSyncBackend chunked upload surfaces append failure and finish conflict`() = runBlocking {
        MockWebServer().use { server ->
            val base = server.url("/2").toString()
            val backend = DropboxSyncBackend(OkHttpClient(), { "token" }, "account", base, base, chunkBytes = 4)
            val payload = "0123456789".encodeToByteArray()

            server.enqueue(MockResponse().setBody("""{"session_id":"sess-1"}"""))
            server.enqueue(MockResponse().setResponseCode(503).setBody("service unavailable"))
            val appendError = runCatching { backend.write(payload, null) }.exceptionOrNull()
            assertSyncHttp(appendError, 503)

            server.enqueue(MockResponse().setBody("""{"session_id":"sess-2"}"""))
            server.enqueue(MockResponse().setResponseCode(200))
            server.enqueue(MockResponse().setResponseCode(200))
            server.enqueue(MockResponse().setResponseCode(409).setBody("""{"error_summary":"path/conflict/file"}"""))
            val finishError = runCatching { backend.write(payload, null) }.exceptionOrNull()
            assertSyncConflict(finishError)
        }
    }

    @Test
    fun `DropboxSyncBackend stalled read is cancelled promptly`() = runBlocking {
        stalledServer().use { server ->
            val base = server.url("/2").toString()
            val client = OkHttpClient.Builder().readTimeout(10, TimeUnit.SECONDS).build()
            val backend = DropboxSyncBackend(client, { "token" }, "account", base, base)
            val started = System.nanoTime()
            val result = withTimeoutOrNull(300) { backend.read() }
            val elapsedMillis = (System.nanoTime() - started) / 1_000_000
            assertNull("Cancelled stalled read must not return a value", result)
            assertTrue("Cancellation must abort the stalled call promptly, took ${elapsedMillis}ms", elapsedMillis < 1_500)
        }
    }

    // ---- OneDrive ----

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
    fun `OneDriveSyncBackend read times out on stalled metadata and download`() = runBlocking {
        stalledServer().use { server ->
            val backend = OneDriveSyncBackend(timedClient(), { "token" }, "account", server.url("/v1.0").toString())
            assertPromptIOException("OneDrive stalled metadata") { backend.read() }
        }
        stalledServer().use { stalled ->
            MockWebServer().use { api ->
                val graph = api.url("/v1.0").toString()
                val downloadUrl = stalled.url("/download/file").toString()
                val backend = OneDriveSyncBackend(
                    timedClient(),
                    { "token" },
                    "account",
                    graph,
                    allowLocalhostTransfer = true,
                )
                api.enqueue(
                    MockResponse().setResponseCode(200).setBody(
                        """{"eTag":"tag-1","@microsoft.graph.downloadUrl":"$downloadUrl"}""",
                    ),
                )
                assertPromptIOException("OneDrive stalled download") { backend.read() }
            }
        }
    }

    @Test
    fun `OneDriveSyncBackend rejects untrusted download URL without contacting it`() = runBlocking {
        val contacted = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val host = chain.request().url.host
                synchronized(contacted) { contacted += host }
                if (host == "evil.example") throw IOException("untrusted host was contacted")
                chain.proceed(chain.request())
            }
            .build()
        MockWebServer().use { server ->
            val backend = OneDriveSyncBackend(client, { "token" }, "account", server.url("/v1.0").toString())
            for (downloadUrl in listOf("http://evil.example/file", "https://evil.example/file")) {
                server.enqueue(
                    MockResponse().setResponseCode(200).setBody(
                        """{"eTag":"tag-1","@microsoft.graph.downloadUrl":"$downloadUrl"}""",
                    ),
                )
                val error = runCatching { backend.read() }.exceptionOrNull()
                assertTrue("$downloadUrl must be rejected with IOException, got $error", error is IOException)
                assertTrue("Error should describe the invalid address: ${error?.message}", error?.message.orEmpty().contains("transfer address"))
            }
            assertFalse("evil host must never be contacted: $contacted", contacted.any { it == "evil.example" })
            assertTrue("metadata request should still reach the test server", contacted.isNotEmpty())
        }
    }

    @Test
    fun `OneDriveSyncBackend maps 412 to conflict 429 and 401 to HTTP errors`() = runBlocking {
        MockWebServer().use { server ->
            val backend = OneDriveSyncBackend(OkHttpClient(), { "token" }, "account", server.url("/v1.0").toString())

            server.enqueue(MockResponse().setResponseCode(412).setBody("precondition failed"))
            val conflict = runCatching {
                backend.write("small".encodeToByteArray(), SyncFile(ByteArray(0), "etag-old"))
            }.exceptionOrNull()
            assertSyncConflict(conflict)

            server.enqueue(MockResponse().setResponseCode(429).setBody("slow down"))
            assertSyncHttp(runCatching { backend.read() }.exceptionOrNull(), 429)

            server.enqueue(MockResponse().setResponseCode(401).setBody("unauthorized"))
            assertSyncHttp(runCatching { backend.read() }.exceptionOrNull(), 401)
        }
    }

    @Test
    fun `OneDriveSyncBackend fails closed when final upload chunk returns 202`() = runBlocking {
        MockWebServer().use { server ->
            val backend = OneDriveSyncBackend(
                OkHttpClient(),
                { "token" },
                "account",
                server.url("/v1.0").toString(),
                simpleLimit = 4,
                chunkBytes = 4,
                allowLocalhostTransfer = true,
            )
            val uploadUrl = server.url("/upload/session").toString()
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"uploadUrl":"$uploadUrl"}"""))
            server.enqueue(MockResponse().setResponseCode(202))

            val error = runCatching { backend.write("abcd".encodeToByteArray(), null) }.exceptionOrNull()
            assertTrue("202 on final chunk must throw IOException, got $error", error is IOException)
            assertFalse("must not be a conflict", error is SyncConflictException)
        }
    }

    // ---- Google Drive ----

    @Test
    fun `GoogleDriveSyncBackend fails on mid-upload 503 during resumable upload`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/drive/v3").toString()
            val uploadApi = server.url("/upload/drive/v3").toString()
            val backend = GoogleDriveSyncBackend(
                OkHttpClient(),
                { "token" },
                "account",
                api,
                uploadApi,
                simpleLimit = 4,
                chunkBytes = 4,
                allowLocalhostTransfer = true,
            )
            server.enqueue(MockResponse().setBody("""{"files":[]}"""))
            server.enqueue(MockResponse().setResponseCode(200).addHeader("Location", server.url("/resumable/session-1").toString()))
            server.enqueue(MockResponse().setResponseCode(308))
            server.enqueue(MockResponse().setResponseCode(503).setBody("unavailable"))

            val error = runCatching { backend.write("0123456789".encodeToByteArray(), null) }.exceptionOrNull()
            assertSyncHttp(error, 503)
        }
    }

    @Test
    fun `GoogleDriveSyncBackend rejects unexpected 200 on non-final resumable chunk`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/drive/v3").toString()
            val uploadApi = server.url("/upload/drive/v3").toString()
            val backend = GoogleDriveSyncBackend(
                OkHttpClient(),
                { "token" },
                "account",
                api,
                uploadApi,
                simpleLimit = 4,
                chunkBytes = 4,
                allowLocalhostTransfer = true,
            )
            server.enqueue(MockResponse().setBody("""{"files":[]}"""))
            server.enqueue(MockResponse().setResponseCode(200).addHeader("Location", server.url("/resumable/session-1").toString()))
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"file-1","version":"1"}"""))

            val error = runCatching { backend.write("0123456789".encodeToByteArray(), null) }.exceptionOrNull()
            assertTrue("Unexpected 200 on non-final chunk must throw IOException, got $error", error is IOException)
            assertFalse("must not be a conflict", error is SyncConflictException)
        }
    }

    @Test
    fun `GoogleDriveSyncBackend read times out on stalled download`() = runBlocking {
        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    if (request.path.orEmpty().startsWith("/drive/v3/files?")) {
                        MockResponse().setResponseCode(200)
                            .setBody("""{"files":[{"id":"file-1","version":"7"}]}""")
                    } else {
                        MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
                    }
            }
            val api = server.url("/drive/v3").toString()
            val uploadApi = server.url("/upload/drive/v3").toString()
            val backend = GoogleDriveSyncBackend(timedClient(), { "token" }, "account", api, uploadApi)
            assertPromptIOException("Google Drive stalled download") { backend.read() }
        }
    }

    @Test
    fun `GoogleDriveSyncBackend rejects 401 unauthorized`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/drive/v3").toString()
            val backend = GoogleDriveSyncBackend(OkHttpClient(), { "token" }, "account", api, api)
            server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"code":401}}"""))
            assertSyncHttp(runCatching { backend.read() }.exceptionOrNull(), 401)
        }
    }

    @Test
    fun `GoogleDriveSyncBackend fails closed on malformed listing JSON`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/drive/v3").toString()
            val backend = GoogleDriveSyncBackend(OkHttpClient(), { "token" }, "account", api, api)
            server.enqueue(MockResponse().setResponseCode(200).setBody("{not valid json"))
            val error = runCatching { backend.read() }.exceptionOrNull()
            assertNotNull("Malformed listing must not be treated as an absent remote file", error)
        }
    }

    // ---- GitHub ----

    @Test
    fun `GitHubSyncBackend reports rate limits on 429 and 403 without returning null`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/api").toString().removeSuffix("/")
            val backend = GitHubSyncBackend(OkHttpClient(), "token", "me/yomu-sync", api)

            server.enqueue(MockResponse().setResponseCode(429).setBody("""{"message":"API rate limit exceeded"}"""))
            val tooMany = runCatching { backend.read() }.exceptionOrNull()
            assertTrue("429 must throw IOException, got $tooMany", tooMany is IOException)
            assertTrue("429 must mention rate limit: ${tooMany?.message}", tooMany?.message.orEmpty().contains("rate limit"))

            server.enqueue(
                MockResponse().setResponseCode(403)
                    .setHeader("X-RateLimit-Remaining", "0")
                    .setBody("""{"message":"API rate limit exceeded"}"""),
            )
            val forbidden = runCatching { backend.read() }.exceptionOrNull()
            assertTrue("403 with remaining=0 must throw IOException, got $forbidden", forbidden is IOException)
            assertTrue("403 rate limit must mention rate limit: ${forbidden?.message}", forbidden?.message.orEmpty().contains("rate limit"))
        }
    }

    @Test
    fun `GitHubSyncBackend reports expired token on 401`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/api").toString().removeSuffix("/")
            val backend = GitHubSyncBackend(OkHttpClient(), "token", "me/yomu-sync", api)
            server.enqueue(MockResponse().setResponseCode(401).setBody("""{"message":"Bad credentials"}"""))
            val error = runCatching { backend.check() }.exceptionOrNull()
            assertTrue("401 must throw IOException, got $error", error is IOException)
            assertTrue("401 must mention token: ${error?.message}", error?.message.orEmpty().contains("token"))
        }
    }

    @Test
    fun `GitHubSyncBackend surfaces 409 conflict on write`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/api").toString().removeSuffix("/")
            val backend = GitHubSyncBackend(OkHttpClient(), "token", "me/yomu-sync", api)
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"private":true,"permissions":{"push":true}}"""))
            server.enqueue(MockResponse().setResponseCode(409).setBody("""{"message":"sha does not match"}"""))
            val error = runCatching {
                backend.write("payload".encodeToByteArray(), SyncFile("old".encodeToByteArray(), "sha-old"))
            }.exceptionOrNull()
            assertSyncConflict(error)
        }
    }

    @Test
    fun `GitHubSyncBackend refuses public repository on check and read`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/api").toString().removeSuffix("/")
            val backend = GitHubSyncBackend(OkHttpClient(), "token", "me/yomu-sync", api)

            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"private":false,"permissions":{"push":true}}"""))
            val checkError = runCatching { backend.check() }.exceptionOrNull()
            assertTrue("Public repo check must throw IOException, got $checkError", checkError is IOException)
            assertTrue("Public repo check must explain public: ${checkError?.message}", checkError?.message.orEmpty().contains("public"))

            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"private":false,"permissions":{"push":true}}"""))
            val readError = runCatching { backend.read() }.exceptionOrNull()
            assertTrue("Public repo read must throw IOException, got $readError", readError is IOException)
            assertTrue("Public repo read must explain public: ${readError?.message}", readError?.message.orEmpty().contains("public"))
            assertEquals("No contents request may be made for a public repository", 2, server.requestCount)
        }
    }

    @Test
    fun `GitHubSyncBackend refuses oversized file before blob download`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/api").toString().removeSuffix("/")
            val backend = GitHubSyncBackend(OkHttpClient(), "token", "me/yomu-sync", api)
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"private":true,"permissions":{"push":true}}"""))
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"type":"file","sha":"sha-big","size":${MAX_SYNC_FILE_BYTES.toLong() + 1},"encoding":"none","content":""}""",
                ),
            )
            val error = runCatching { backend.read() }.exceptionOrNull()
            assertTrue("Oversized metadata must throw IOException, got $error", error is IOException)
            assertTrue("Error must mention too large: ${error?.message}", error?.message.orEmpty().contains("too large"))
            assertEquals("Blob must not be downloaded", 2, server.requestCount)
        }
    }

    @Test
    fun `GitHubSyncBackend read times out on stalled blob download`() = runBlocking {
        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    return when {
                        path.endsWith("/git/blobs/sha-1") -> MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
                        path.contains("/contents/") -> MockResponse().setResponseCode(200).setBody(
                            """{"type":"file","sha":"sha-1","size":5,"encoding":"none","content":""}""",
                        )
                        else -> MockResponse().setResponseCode(200).setBody("""{"private":true,"permissions":{"push":true}}""")
                    }
                }
            }
            val api = server.url("/api").toString().removeSuffix("/")
            val backend = GitHubSyncBackend(timedClient(), "token", "me/yomu-sync", api)
            assertPromptIOException("GitHub stalled blob download") { backend.read() }
        }
    }

    @Test
    fun `GitHubSyncBackend stalled blob read is cancelled promptly`() = runBlocking {
        MockWebServer().use { server ->
            // First two requests succeed (repo check and metadata); the blob download stalls forever.
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    return when {
                        path.endsWith("/git/blobs/sha-1") -> MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
                        path.contains("/contents/") -> MockResponse().setResponseCode(200).setBody(
                            """{"type":"file","sha":"sha-1","size":5,"encoding":"none","content":""}""",
                        )
                        else -> MockResponse().setResponseCode(200).setBody("""{"private":true,"permissions":{"push":true}}""")
                    }
                }
            }
            val api = server.url("/api").toString().removeSuffix("/")
            val client = OkHttpClient.Builder().readTimeout(10, TimeUnit.SECONDS).build()
            val backend = GitHubSyncBackend(client, "token", "me/yomu-sync", api)
            val started = System.nanoTime()
            val result = withTimeoutOrNull(300) { backend.read() }
            val elapsedMillis = (System.nanoTime() - started) / 1_000_000
            assertNull("Cancelled stalled blob read must not return a value", result)
            assertTrue("Cancellation must abort the stalled blob call promptly, took ${elapsedMillis}ms", elapsedMillis < 1_500)
        }
    }

    // ---- WebDAV ----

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

    @Test
    fun `WebDavSyncBackend read and write time out on stalled server`() = runBlocking {
        stalledServer().use { server ->
            val dav = WebDavSyncBackend(timedClient(), server.url("/dav/Yomu").toString(), "me", "secret")
            assertPromptIOException("WebDAV stalled GET") { dav.read() }
            assertPromptIOException("WebDAV stalled PUT") { dav.write("payload".encodeToByteArray(), null) }
        }
    }

    @Test
    fun `WebDavSyncBackend reports 401 auth failure as SyncHttpException`() = runBlocking {
        MockWebServer().use { server ->
            val dav = WebDavSyncBackend(OkHttpClient(), server.url("/dav/Yomu").toString(), "me", "wrong")
            server.enqueue(MockResponse().setResponseCode(401).setBody("unauthorized"))
            val error = runCatching { dav.read() }.exceptionOrNull()
            assertSyncHttp(error, 401)
            assertTrue("SyncHttpException must be an IOException", error is IOException)
        }
    }

    @Test
    fun `WebDavSyncBackend surfaces 412 precondition failure as conflict`() = runBlocking {
        MockWebServer().use { server ->
            val dav = WebDavSyncBackend(OkHttpClient(), server.url("/dav/Yomu").toString(), "me", "secret")
            server.enqueue(MockResponse().setResponseCode(412))
            val error = runCatching {
                dav.write("new".encodeToByteArray(), SyncFile("old".encodeToByteArray(), "\"v1\""))
            }.exceptionOrNull()
            assertSyncConflict(error)
        }
    }

    @Test
    fun `WebDavSyncBackend fails closed on 429 and truncated response body`() = runBlocking {
        MockWebServer().use { server ->
            val dav = WebDavSyncBackend(OkHttpClient(), server.url("/dav/Yomu").toString(), "me", "secret")

            server.enqueue(MockResponse().setResponseCode(429).setBody("too many requests"))
            val rateLimited = runCatching { dav.read() }.exceptionOrNull()
            assertTrue("429 must throw IOException, got $rateLimited", rateLimited is IOException)
            assertTrue("429 must be mapped as HTTP 429", rateLimited is SyncHttpException && rateLimited.status == 429)

            server.enqueue(
                MockResponse().setResponseCode(200)
                    .setHeader("ETag", "\"v1\"")
                    .setBody("x".repeat(16 * 1024))
                    .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY),
            )
            val truncated = runCatching { dav.read() }.exceptionOrNull()
            assertTrue("Truncated body must throw IOException, not return partial or null, got $truncated", truncated is IOException)
        }
    }

    @Test
    fun `WebDavSyncBackend stalled read is cancelled promptly`() = runBlocking {
        stalledServer().use { server ->
            val client = OkHttpClient.Builder().readTimeout(10, TimeUnit.SECONDS).build()
            val dav = WebDavSyncBackend(client, server.url("/dav/Yomu").toString(), "me", "secret")
            val started = System.nanoTime()
            val result = withTimeoutOrNull(300) { dav.read() }
            val elapsedMillis = (System.nanoTime() - started) / 1_000_000
            assertNull("Cancelled stalled WebDAV read must not return a value", result)
            assertTrue("Cancellation must abort the stalled WebDAV call promptly, took ${elapsedMillis}ms", elapsedMillis < 1_500)
        }
    }
}
