package app.yomu.data.tracking

import app.yomu.core.network.HostBackoff
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLException

/**
 * Failure paths of the tracking clients against a real local HTTP server: retry budgets, Retry-After, OAuth state,
 * token refresh races and non-retryable transport errors.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrackerNetworkFailureTest {
    private lateinit var server: MockWebServer
    private lateinit var store: TrackerStore
    private val keys = TrackerKeys(
        anilistClientId = "11",
        malClientId = "mal-id",
        shikimoriClientId = "shiki-id",
        shikimoriClientSecret = "shiki-secret",
    )

    /** Exposes the protected request/redirect entry points without touching production visibility. */
    private class TestTracker(store: TrackerStore, client: () -> OkHttpClient) :
        Tracker(TrackService.ANILIST, store, TrackerKeys(anilistClientId = "test"), client) {
        override val redirectHost = "test-auth"

        override fun authUrl(state: String) = "https://example.test/auth?state=$state"

        override suspend fun finishLogin(redirect: String) {
            requireRedirectState(redirect)
        }

        override suspend fun search(query: String): List<TrackSearchResult> = emptyList()

        override suspend fun find(remoteId: Long): TrackEntry? = null

        override suspend fun save(entry: TrackEntry): TrackEntry = entry

        override suspend fun delete(entry: TrackEntry) = Unit

        fun acceptRedirect(redirect: String) = requireRedirectState(redirect)

        suspend fun runRequest(request: Request, allowNotFound: Boolean = false): String? = execute(request, allowNotFound)
    }

    @Before
    fun setUp() {
        store = TrackerStore(RuntimeEnvironment.getApplication(), trackerTestCipher())
        TrackService.entries.forEach { store.logout(it) }
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    private fun url(path: String = ""): String = server.url(path).toString().removeSuffix("/")
    private fun request(path: String = "/api") = Request.Builder().url(url(path)).build()
    private fun json(text: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(text)
    private fun host() = server.url("/").host

    private suspend fun trackerError(block: suspend () -> Unit): TrackerException {
        try {
            block()
        } catch (e: TrackerException) {
            return e
        }
        throw AssertionError("Expected TrackerException")
    }

    private suspend fun ioError(block: suspend () -> Unit): IOException {
        try {
            block()
        } catch (e: IOException) {
            return e
        }
        throw AssertionError("Expected IOException")
    }

    @Test
    fun `429 with Retry-After zero retries immediately and succeeds`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "0"))
        server.enqueue(json("ok"))
        val tracker = TestTracker(store) { OkHttpClient() }
        val started = System.currentTimeMillis()
        val body = tracker.runRequest(request())
        assertEquals("ok", body)
        assertEquals(2, server.requestCount)
        assertTrue(System.currentTimeMillis() - started < 1_500)
    }

    @Test
    fun `429 with Retry-After above the limit fails in one request without sleeping`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "60"))
        val tracker = TestTracker(store) { OkHttpClient() }
        val started = System.currentTimeMillis()
        val error = trackerError { tracker.runRequest(request()) }
        assertEquals(429, error.code)
        assertEquals(1, server.requestCount)
        assertTrue("waited ${System.currentTimeMillis() - started}ms", System.currentTimeMillis() - started < 750)
        assertTrue("Retry-After must be recorded for sibling requests", HostBackoff.remainingMs(host()) > 10_000)
    }

    @Test
    fun `503 retries up to the budget and succeeds on the third attempt`() = runBlocking {
        repeat(2) { server.enqueue(MockResponse().setResponseCode(503)) }
        server.enqueue(json("recovered"))
        val tracker = TestTracker(store) { OkHttpClient() }
        assertEquals("recovered", tracker.runRequest(request()))
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `persistent 503 fails after three attempts with the status code`() = runBlocking {
        repeat(3) { server.enqueue(MockResponse().setResponseCode(503)) }
        val tracker = TestTracker(store) { OkHttpClient() }
        val error = trackerError { tracker.runRequest(request()) }
        assertEquals(503, error.code)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `concurrent 401 responses refresh the token once and both requests succeed`() = runBlocking {
        store.saveTokens(TrackService.SHIKIMORI, "old", "ref-old", System.currentTimeMillis() + 3_600_000)
        store.saveUser(TrackService.SHIKIMORI, 99, "reader")
        val refreshes = AtomicInteger()
        val refreshBodies = CopyOnWriteArrayList<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                return when {
                    path == "/oauth/token" -> {
                        refreshBodies += request.body.readUtf8()
                        refreshes.incrementAndGet()
                        Thread.sleep(150)
                        json("""{"access_token":"new","refresh_token":"ref-new","expires_in":86400}""")
                    }
                    path == "/api/v2/user_rates" && request.getHeader("Authorization") == "Bearer new" -> {
                        val target = request.requestUrl!!.queryParameter("target_id")
                        json("""[{"id":1000,"user_id":99,"target_id":$target,"target_type":"Manga","score":0,"status":"watching","chapters":1}]""")
                    }
                    path == "/api/v2/user_rates" -> MockResponse().setResponseCode(401)
                    path.startsWith("/api/mangas/") -> {
                        val id = path.substringAfterLast('/')
                        json("""{"id":$id,"name":"X","russian":"Икс","url":"/mangas/$id","chapters":10}""")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val tracker = ShikimoriTracker(store, keys, { OkHttpClient() }, baseUrl = url())
        val found = listOf(1L, 2L).map { id -> async(Dispatchers.IO) { tracker.find(id) } }.awaitAll()
        assertEquals(listOf(1L, 2L), found.map { it!!.remoteId })
        assertEquals(1, refreshes.get())
        assertTrue(refreshBodies.single().contains("refresh_token=ref-old"))
        assertEquals("new", store.token(TrackService.SHIKIMORI))
        assertEquals("ref-new", store.refreshToken(TrackService.SHIKIMORI))
    }

    @Test
    fun `a 400 on refresh refuses the session and asks to sign in again`() = runBlocking {
        store.saveTokens(TrackService.SHIKIMORI, "old", "ref-old", System.currentTimeMillis() + 3_600_000)
        store.saveUser(TrackService.SHIKIMORI, 99, "reader")
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.requestUrl!!.encodedPath) {
                "/oauth/token" -> MockResponse().setResponseCode(400).setBody("""{"error":"invalid_grant"}""")
                "/api/v2/user_rates" -> MockResponse().setResponseCode(401)
                else -> MockResponse().setResponseCode(404)
            }
        }
        val tracker = ShikimoriTracker(store, keys, { OkHttpClient() }, baseUrl = url())
        val error = trackerError { tracker.find(1L) }
        assertTrue(error.unauthorized)
        assertTrue(error.refused)
        assertTrue(tracker.loggedIn())
    }

    @Test
    fun `a 503 on refresh is not refused and keeps the session`() = runBlocking {
        store.saveTokens(TrackService.SHIKIMORI, "old", "ref-old", System.currentTimeMillis() + 3_600_000)
        store.saveUser(TrackService.SHIKIMORI, 99, "reader")
        val tokenCalls = AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.requestUrl!!.encodedPath) {
                "/oauth/token" -> {
                    tokenCalls.incrementAndGet()
                    MockResponse().setResponseCode(503)
                }
                "/api/v2/user_rates" -> MockResponse().setResponseCode(401)
                else -> MockResponse().setResponseCode(404)
            }
        }
        val tracker = ShikimoriTracker(store, keys, { OkHttpClient() }, baseUrl = url())
        val error = trackerError { tracker.find(1L) }
        assertEquals(503, error.code)
        assertFalse(error.unauthorized)
        assertFalse(error.refused)
        assertEquals(3, tokenCalls.get())
        assertTrue(tracker.loggedIn())
        assertEquals("old", store.token(TrackService.SHIKIMORI))
    }

    @Test
    fun `OAuth state mismatch and replayed state are rejected`() {
        val tracker = TestTracker(store) { OkHttpClient() }
        val firstUrl = tracker.startAuth()
        val firstState = firstUrl.toHttpUrl().queryParameter("state")
        assertNotNull(firstState)
        val mismatch = runCatching { tracker.acceptRedirect("yomu://test-auth?code=abc&state=wrong") }.exceptionOrNull()
        assertTrue("wrong state must be rejected", mismatch is TrackerException)

        val secondState = tracker.startAuth().toHttpUrl().queryParameter("state")!!
        tracker.acceptRedirect("yomu://test-auth?code=abc&state=$secondState")
        val replay = runCatching { tracker.acceptRedirect("yomu://test-auth?code=abc&state=$secondState") }.exceptionOrNull()
        assertTrue("a replayed state must be rejected", replay is TrackerException)
    }

    @Test
    fun `a read timeout retries and then throws IOException`() = runBlocking {
        val attempts = AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                attempts.incrementAndGet()
                // Stalls past the client's read timeout, then finishes so the server can shut down promptly.
                return MockResponse().setHeadersDelay(150, TimeUnit.MILLISECONDS)
            }
        }
        val client = OkHttpClient.Builder().readTimeout(80, TimeUnit.MILLISECONDS).build()
        val tracker = TestTracker(store) { client }
        val error = ioError { tracker.runRequest(request()) }
        assertTrue("expected a timeout, got $error", error is java.net.SocketTimeoutException || error.cause is java.net.SocketTimeoutException)
        assertEquals(3, attempts.get())
    }

    @Test
    fun `UnknownHostException is not retried`() = runBlocking {
        val lookups = AtomicInteger()
        val dns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                lookups.incrementAndGet()
                throw UnknownHostException(hostname)
            }
        }
        val client = OkHttpClient.Builder().dns(dns).build()
        val tracker = TestTracker(store) { client }
        val started = System.currentTimeMillis()
        val error = ioError { tracker.runRequest(Request.Builder().url("https://tracker.invalid/api").build()) }
        assertTrue("expected UnknownHostException, got $error", error is UnknownHostException)
        assertEquals(1, lookups.get())
        assertTrue(System.currentTimeMillis() - started < 750)
    }

    @Test
    fun `SSLException is not retried`() = runBlocking {
        val calls = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            calls.incrementAndGet()
            throw SSLException("bad certificate")
        }.build()
        val tracker = TestTracker(store) { client }
        val started = System.currentTimeMillis()
        val error = ioError { tracker.runRequest(Request.Builder().url("https://tracker.invalid/api").build()) }
        assertTrue("expected SSLException, got $error", error is SSLException)
        assertEquals(1, calls.get())
        assertTrue(System.currentTimeMillis() - started < 750)
    }

    @Test
    fun `cancelling during a 429 retry delay aborts promptly`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "5"))
        val tracker = TestTracker(store) { OkHttpClient() }
        val job = launch(Dispatchers.IO) { tracker.runRequest(request()) }
        val received = server.takeRequest(1, TimeUnit.SECONDS)
        assertNotNull(received)
        // Let the 429 body be read and execute() enter the 5-second delay.
        Thread.sleep(200)
        val started = System.currentTimeMillis()
        job.cancelAndJoin()
        val cancelledIn = System.currentTimeMillis() - started
        assertTrue("cancel took ${cancelledIn}ms", cancelledIn < 1_500)
        assertTrue(job.isCancelled)
        assertEquals(1, server.requestCount)
    }
}
