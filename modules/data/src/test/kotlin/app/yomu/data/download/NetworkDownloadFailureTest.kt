package app.yomu.data.download

import app.yomu.source.CatalogSource
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.Page
import app.yomu.source.SourceContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketHandler
import okhttp3.OkHttpClient
import okio.Buffer
import okio.Socket
import okio.buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.Collections
import java.util.concurrent.TimeUnit

/**
 * Failure modes of page downloads against a real HTTP server: stalled bodies, dropped connections that resume from
 * the validated partial, cancellation while streaming, and responses that exceed the page byte ceiling.
 */
class NetworkDownloadFailureTest {
    private lateinit var server: MockWebServer
    private lateinit var dir: File
    private val requests: MutableList<RecordedRequest> = Collections.synchronizedList(mutableListOf())
    @Volatile private var answer: (RecordedRequest) -> MockResponse = { MockResponse.Builder().code(404).build() }

    @Before
    fun setUp() {
        dir = java.nio.file.Files.createTempDirectory("page-network-failure").toFile()
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests += request
                    return answer(request)
                }
            }
            start()
        }
    }

    @After
    fun tearDown() {
        runCatching { server.close() }
        dir.deleteRecursively()
    }

    @Test
    fun `a stalled response body hits the read timeout and leaves no page`() = runBlocking {
        val client = OkHttpClient.Builder().readTimeout(150, TimeUnit.MILLISECONDS).build()
        answer = { _ ->
            MockResponse.Builder()
                .code(200)
                .setHeader("Content-Type", "image/png")
                .setHeader("ETag", "\"v1\"")
                .body(Buffer().write(png()))
                .throttleBody(1, 5, TimeUnit.SECONDS)
                .build()
        }
        val out = File(dir, "stalled.img")

        val started = System.nanoTime()
        val failure = runCatching { withTimeout(5_000) { fetch(out, client = client, attempts = 1) } }.exceptionOrNull()
        val elapsedMs = (System.nanoTime() - started) / 1_000_000

        assertTrue("Expected IOException, got $failure", failure is IOException)
        assertTrue("Stalled body timed out too slowly: ${elapsedMs}ms", elapsedMs < 2_000)
        assertFalse(out.exists())
        assertEquals(1, requests.size)
    }

    @Test
    fun `a mid-body disconnect keeps the validated part and resumes on retry`() = runBlocking {
        val full = png()
        val half = full.size / 2
        val base = "resume.img"
        answer = { req ->
            if (req.headers["Range"] == null) {
                MockResponse.Builder()
                    .code(200)
                    .setHeader("Content-Type", "image/png")
                    .setHeader("ETag", "\"v1\"")
                    .setHeader("Content-Length", full.size)
                    .socketHandler(object : SocketHandler {
                        override fun handle(socket: Socket) {
                            // Flush exactly half the advertised body, then drop the connection mid-body.
                            socket.sink.buffer().use { sink ->
                                sink.write(full, 0, half)
                                sink.flush()
                            }
                        }
                    })
                    .build()
            } else {
                MockResponse.Builder()
                    .code(206)
                    .setHeader("Content-Type", "image/png")
                    .setHeader("ETag", "\"v1\"")
                    .setHeader("Content-Range", "bytes $half-${full.size - 1}/${full.size}")
                    .body(Buffer().write(full.copyOfRange(half, full.size)))
                    .build()
            }
        }
        val out = File(dir, base)

        // The retry after a dropped connection waits ~800ms of retry backoff.
        assertEquals("png", withTimeout(5_000) { fetch(out, attempts = 3) })
        assertArrayEquals(full, out.readBytes())
        assertTrue(out.exists())
        assertFalse(File(dir, "$base.part").exists())
        assertFalse(File(dir, "$base.part.meta").exists())
        assertEquals(2, requests.size)
        assertEquals("bytes=$half-", requests[1].headers["Range"])
        assertEquals("\"v1\"", requests[1].headers["If-Range"])
    }

    @Test
    fun `cancelling mid-body aborts promptly and leaves no partial`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        answer = { _ ->
            started.complete(Unit)
            MockResponse.Builder()
                .code(200)
                .setHeader("Content-Type", "image/png")
                .body(Buffer().write(png()))
                .bodyDelay(5, TimeUnit.SECONDS)
                .build()
        }
        val out = File(dir, "cancel.img")
        val client = OkHttpClient.Builder().readTimeout(5, TimeUnit.SECONDS).build()

        val job = launch(Dispatchers.IO) {
            try {
                fetch(out, client = client, attempts = 1)
            } catch (_: Throwable) {
                // Cancellation or the aborted socket read is expected.
            }
        }
        withTimeout(2_000) { started.await() }
        delay(80)

        val begin = System.nanoTime()
        job.cancelAndJoin()
        val elapsedMs = (System.nanoTime() - begin) / 1_000_000

        assertTrue("Cancellation took ${elapsedMs}ms", elapsedMs < 1_500)
        assertFalse(out.exists())
        assertFalse(File(dir, "cancel.img.part").exists())
        assertFalse(File(dir, "cancel.img.part.meta").exists())
    }

    @Test
    fun `an oversized Content-Length is rejected fail-closed without retrying`() = runBlocking {
        answer = { _ ->
            MockResponse.Builder()
                .code(200)
                .setHeader("Content-Type", "image/png")
                .body(Buffer().write(png()))
                .setHeader("Content-Length", 4096)
                .build()
        }
        val out = File(dir, "too-big.img")

        val failure = runCatching {
            withTimeout(5_000) { fetch(out, attempts = 3, maxBytes = 1024L) }
        }.exceptionOrNull()

        assertTrue("Expected IOException, got $failure", failure is IOException)
        assertEquals(1, requests.size)
        assertFalse(out.exists())
        assertFalse(File(dir, "too-big.img.part").exists())
        assertFalse(File(dir, "too-big.img.part.meta").exists())
    }

    @Test
    fun `a chunked stream exceeding the ceiling is aborted without retrying`() = runBlocking {
        val oversized = png() + ByteArray(4096)
        answer = { _ ->
            MockResponse.Builder()
                .code(200)
                .setHeader("Content-Type", "image/png")
                .chunkedBody(Buffer().write(oversized), 64)
                .build()
        }
        val out = File(dir, "chunked-too-big.img")

        val failure = runCatching {
            withTimeout(5_000) { fetch(out, attempts = 3, maxBytes = 1024L) }
        }.exceptionOrNull()

        assertTrue("Expected IOException, got $failure", failure is IOException)
        assertEquals(1, requests.size)
        assertFalse(out.exists())
        assertFalse(File(dir, "chunked-too-big.img.part").exists())
        assertFalse(File(dir, "chunked-too-big.img.part.meta").exists())
    }

    private suspend fun fetch(
        out: File,
        client: OkHttpClient = OkHttpClient(),
        attempts: Int = 1,
        maxBytes: Long = ResumablePageFetcher.MAX_PAGE_BYTES,
    ) = ResumablePageFetcher.fetch(null, client, source(), page(), out, attempts = attempts, maxBytes = maxBytes)

    private fun source() = object : CatalogSource {
        override val id = 1L
        override val name = "Fake"
        override val lang = "en"
        override val content = SourceContent.MANGA
        override val supportsLatest = false
        override suspend fun getPopular(page: Int) = ItemsPage(emptyList(), false)
        override suspend fun getLatest(page: Int) = ItemsPage(emptyList(), false)
        override suspend fun search(query: String, filters: FilterList, page: Int) = ItemsPage(emptyList(), false)
        override suspend fun fetchImage(page: Page, imageUrl: String): okhttp3.Response? = null
    }

    private fun page() = Page(0, imageUrl = server.url("/img/page.png").toString())

    private companion object {
        /** A 1x1 PNG. */
        fun png(): ByteArray = Base64.getDecoder()
            .decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")
    }
}
