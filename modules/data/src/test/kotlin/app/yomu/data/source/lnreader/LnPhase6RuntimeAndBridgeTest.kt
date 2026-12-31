package app.yomu.data.source.lnreader

import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.SourceManager
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LnPhase6RuntimeAndBridgeTest {
    private lateinit var server: MockWebServer
    private val context = RuntimeEnvironment.getApplication()
    private val http = OkHttpClient()

    @Before
    fun setup() {
        File(context.filesDir, "lnplugins").deleteRecursively()
        server = MockWebServer().apply { start() }
    }

    @After
    fun cleanup() {
        server.shutdown()
        File(context.filesDir, "lnplugins").deleteRecursively()
    }

    private fun localhostUrl(path: String): String =
        server.url(path).toString().replace("127.0.0.1", "localhost")

    @Test
    fun repositoryParserResolvesRelativeUrlsAndStripsUnsafeSchemes() {
        val raw = """
            [
              {
                "id": "valid.novel",
                "name": "Valid Novel",
                "version": "1.0.2",
                "lang": "en",
                "url": "plugins/valid.js",
                "iconUrl": "/icons/valid.png",
                "site": "https://novels.example.org",
                "sha256": "AABBCCDD"
              },
              {
                "id": "unsafe.urls",
                "name": "Unsafe",
                "url": "javascript:alert(1)",
                "iconUrl": "file:///etc/passwd",
                "site": "http://insecure.example.org"
              }
            ]
        """.trimIndent()
        val parsed = LnRepositoryParser.parse(raw, "https://repo.example.org/dist/plugins.min.json")
        assertEquals(2, parsed.size)

        val valid = parsed[0]
        assertEquals("https://repo.example.org/dist/plugins/valid.js", valid.url)
        assertEquals("https://repo.example.org/icons/valid.png", valid.iconUrl)
        assertEquals("https://novels.example.org", valid.site)
        assertEquals("aabbccdd", valid.sha256)
        assertEquals("https://repo.example.org/dist/plugins.min.json", valid.repoUrl)

        val unsafe = parsed[1]
        assertEquals("", unsafe.url)
        assertEquals("", unsafe.iconUrl)
        assertEquals("", unsafe.site)
    }

    @Test
    fun httpBridgeEnforcesHttpsSafeRedirectsIsolatedCookiesSizeCapAndConcurrency() = runBlocking {
        assertTrue(LnHttpBridge.isSafeUrl("https://example.org/a"))
        assertTrue(LnHttpBridge.isSafeUrl("http://localhost:8080/p"))
        assertTrue(LnHttpBridge.isSafeUrl("http://127.0.0.1:9000/p"))
        assertTrue(LnHttpBridge.isSafeUrl("http://reader.local/p"))
        assertFalse(LnHttpBridge.isSafeUrl("http://example.org/insecure"))
        assertFalse(LnHttpBridge.isSafeUrl("file:///sdcard/secret"))

        val concurrentNow = AtomicInteger(0)
        var maxObserved = 0
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/login" -> MockResponse()
                    .addHeader("Set-Cookie", "ln_session=abc; Path=/")
                    .setBody("logged")
                "/check-cookie" -> MockResponse().setBody(request.getHeader("Cookie").orEmpty())
                "/redirect-unsafe" -> MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", "http://evil.example.org/steal")
                "/post-api" -> MockResponse().setBody("""{"method":"${request.method}","custom":"${request.getHeader("X-Custom")}","body":${request.body.readUtf8()}}""")
                "/big" -> MockResponse().setBody("x".repeat(4096))
                "/slow" -> {
                    val cur = concurrentNow.incrementAndGet()
                    synchronized(this@LnPhase6RuntimeAndBridgeTest) {
                        if (cur > maxObserved) maxObserved = cur
                    }
                    Thread.sleep(60)
                    concurrentNow.decrementAndGet()
                    MockResponse().setBody("ok")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val bridge = LnHttpBridge(
            baseClient = { http },
            delayMsProvider = { 0L },
            concurrencyProvider = { 2 },
            maxResponseBytes = 1024L,
        )

        // Cookie persists in isolated jar, without touching Android WebView CookieManager.
        bridge.fetchText(localhostUrl("/login"))
        assertTrue(bridge.fetchText(localhostUrl("/check-cookie")).contains("ln_session=abc"))

        // Redirect to cleartext non-local host is blocked before any connection.
        try {
            bridge.fetchText(localhostUrl("/redirect-unsafe"))
            fail("Expected redirect rejection")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        // fetchApi handles options (POST + headers + body).
        val apiJson = Json.parseToJsonElement(
            bridge.fetchApi(
                localhostUrl("/post-api"),
                """{"method":"POST","headers":{"X-Custom":"hello"},"body":"{\"k\":1}"}""",
            ),
        ).jsonObject
        assertEquals("true", apiJson["ok"]!!.jsonPrimitive.content)
        assertTrue(apiJson["body"]!!.jsonPrimitive.content.contains("\"custom\":\"hello\""))

        // Response size cap rejects oversized payload.
        try {
            bridge.fetchText(localhostUrl("/big"))
            fail("Expected oversized response failure")
        } catch (_: Exception) {
            // Expected.
        }

        // Concurrency limit <= 2 across parallel calls.
        (1..5).map { async { bridge.fetchText(localhostUrl("/slow")) } }.awaitAll()
        assertTrue("Observed $maxObserved concurrent calls", maxObserved in 1..2)
    }

    @Test
    fun domBridgeSelectsRemovesExtractsTextAndAttrsSafely() {
        val dom = LnDomBridge(maxHtmlBytes = 64 * 1024)
        val html = """<div class="box"><script>bad()</script><a href="/n/1" data-id="7">Title One</a><p>Summary</p></div>"""

        val selected = Json.parseToJsonElement(
            dom.handle("""{"op":"select","html":${JsonPrimitive(html)},"selector":"a[data-id]"}"""),
        ).jsonArray
        assertEquals(1, selected.size)
        val a = selected[0].jsonObject
        assertEquals("Title One", a["text"]!!.jsonPrimitive.content)
        assertEquals("/n/1", a["attrs"]!!.jsonObject["href"]!!.jsonPrimitive.content)

        val cleaned = Json.parseToJsonElement(
            dom.handle("""{"op":"remove","html":${JsonPrimitive(html)},"selector":"script"}"""),
        ).jsonObject["html"]!!.jsonPrimitive.content
        assertFalse(cleaned.contains("bad()"))
        assertTrue(cleaned.contains("Title One"))

        val text = Json.parseToJsonElement(
            dom.handle("""{"op":"text","html":${JsonPrimitive(cleaned)},"selector":"p"}"""),
        ).jsonObject["text"]!!.jsonPrimitive.content
        assertEquals("Summary", text)

        val attr = Json.parseToJsonElement(
            dom.handle("""{"op":"attr","html":${JsonPrimitive(cleaned)},"selector":"a","attr":"data-id"}"""),
        ).jsonObject["value"]!!.jsonPrimitive.content
        assertEquals("7", attr)
    }

    @Test
    fun installFromUrlVerifiesSha256AndUpdatesReactivePluginsFlowAndSourceManagerLifecycle() = runBlocking {
        val validCode = "// valid plugin v1"
        val validHash = MessageDigest.getInstance("SHA-256").digest(validCode.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
        val indexUrl = localhostUrl("/plugins.min.json")
        server.enqueue(
            MockResponse().setBody(
                """[{"id":"demo.ln","name":"Demo Novels","version":"1.0","lang":"en","url":"/demo.js","site":"https://demo.example","sha256":"$validHash"}]""",
            ),
        )
        server.enqueue(MockResponse().setBody(validCode))
        server.enqueue(MockResponse().setBody("// tampered code"))

        val bridge = LnHttpBridge({ http }, delayMsProvider = { 0L })
        val host = LnJsHost { _, fn, args, _, _ ->
            when (fn) {
                "searchNovels" -> """[{"path":"/book/1","name":"Search ${args.first()}"}]"""
                "parseNovel" -> """{"path":"/book/1","name":"Book One","chapters":[{"path":"/ch/1","name":"Ch 1"}]}"""
                "parseChapter" -> "\"<p>Chapter body</p>\""
                else -> "[]"
            }
        }
        val manager = LnPluginManager(context, validator = { true }, httpBridge = bridge)
        val db = YomuDatabase.build(context, inMemory = true)
        val settings = AppSettings(context)
        val extManager = ExtensionManager(context, db, settings) { http }
        val sources = SourceManager(context, db, settings, extManager, YouTubeClient { http }, lnPlugins = manager, lnHost = host)

        try {
            val manifests = manager.fetchRepositoryIndex(indexUrl)
            assertEquals(1, manifests.size)
            val progressSteps = mutableListOf<Float?>()
            manager.installFromUrl(manifests.single()) { progressSteps += it }
            assertEquals(1.0f, progressSteps.last())

            // Reactive SourceManager picks up Demo Novels immediately as an EXTENSION source.
            val registered = sources.sources.first { list -> list.any { it.name == "Demo Novels" } }
            val lnSource = registered.first { it.name == "Demo Novels" }
            val searchPage = lnSource.search("dragon", app.yomu.source.FilterList(), 1)
            assertEquals("Search dragon", searchPage.items.single().title)
            val (details, chapters) = lnSource.getDetailsAndChapters(searchPage.items.single())
            assertEquals("Book One", details.title)
            assertEquals("Ch 1", chapters.single().name)
            assertEquals("<p>Chapter body</p>", lnSource.getContent(chapters.single()))

            val info = sources.infos.first { list -> list.any { it.name == "Demo Novels" } }
                .first { it.name == "Demo Novels" }
            assertEquals(SourceInfo.Kind.EXTENSION, info.kind)
            assertEquals("https://demo.example", info.webUrl)

            // Checksum mismatch rejects update and preserves original revision.
            try {
                manager.installFromUrl(manifests.single())
                fail("Expected checksum mismatch failure")
            } catch (_: SecurityException) {
                // Expected.
            }
            assertEquals(validCode, manager.code("demo.ln"))

            // Removal unregisters from SourceManager.
            assertTrue(manager.remove("demo.ln"))
            val afterRemoval = sources.sources.first { list -> list.none { it.name == "Demo Novels" } }
            assertNull(afterRemoval.firstOrNull { it.name == "Demo Novels" })
        } finally {
            db.close()
        }
    }
}
