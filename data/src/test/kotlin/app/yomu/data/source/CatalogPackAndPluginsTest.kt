package app.yomu.data.source

import android.app.Application
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.audio.AudioSubscriptionRepository
import app.yomu.data.audio.AudiobookStore
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.library.ImportService
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.data.source.lnreader.LnCatalogSource
import app.yomu.data.source.lnreader.LnPluginRuntime
import app.yomu.data.source.lnreader.LnRepositoryParser
import app.yomu.source.ConnectionKind
import app.yomu.source.MIME_AUDIO_FEED
import app.yomu.source.MIME_AUDIO_STREAM
import app.yomu.source.ProbeResult
import app.yomu.source.SourceContent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class CatalogPackAndPluginsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val db = YomuDatabase.build(context, inMemory = true)

    @After
    fun tearDown() {
        db.close()
        runBlocking { AppSettings(context).resetAll() }
    }

    @Test
    fun catalogPackParserValidatesSchemaAndStripsBadEntries() {
        val raw = """
            {
              "schema": "yomu-catalog-pack-v1",
              "name": "Legal Open Catalogs",
              "entries": [
                {"id": "gut", "name": "Project Gutenberg", "lang": "all", "content": "BOOK", "protocol": "OPDS", "url": "https://www.gutenberg.org/ebooks/search.opds/"},
                {"id": "bad-creds", "name": "Bad", "protocol": "OPDS", "url": "https://user:pass@example.org/opds"},
                {"id": "pod", "name": "Story Podcast", "lang": "ru", "content": "AUDIO", "protocol": "RSS", "url": "https://example.org/feed.xml"}
              ]
            }
        """.trimIndent()
        val pack = CatalogPackParser.parse(raw, "https://example.org/catalog-pack.json")
        assertEquals("Legal Open Catalogs", pack.name)
        assertEquals(2, pack.entries.size)
        assertEquals(CatalogPackProtocol.OPDS, pack.entries[0].protocol)
        assertEquals(SourceContent.BOOK, pack.entries[0].content)
        assertEquals(CatalogPackProtocol.RSS, pack.entries[1].protocol)
        assertEquals(SourceContent.AUDIO, pack.entries[1].content)

        var threw = false
        try {
            CatalogPackParser.normalizePackUrl("http://remote.example.org/pack.json")
        } catch (_: IOException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun catalogPackManagerAddsPackAndInstallsOpdsSource() = runBlocking {
        val settings = AppSettings(context)
        settings.resetAll()
        val books = BookRepositoryImpl(context, db, app.yomu.data.library.CoverStore(context))
        val yt = YouTubeClient { OkHttpClient() }
        val audiobooks = AudiobookStore(context, books, { OkHttpClient() }, yt)
        val subs = AudioSubscriptionRepository(db, books, audiobooks, { OkHttpClient() })
        val extensions = ExtensionManager(context, db, settings) { OkHttpClient() }
        val sources = SourceManager(context, db, settings, extensions, yt)
        val manager = CatalogPackManager(db, sources, subs) { OkHttpClient() }

        MockWebServer().use { server ->
            val opdsUrl = server.url("/opds").toString()
            val packJson = """
                {
                  "schema": "yomu-catalog-pack-v1",
                  "name": "Local Test Pack",
                  "entries": [
                    {"id": "test-opds", "name": "Test OPDS", "lang": "ru", "content": "BOOK", "protocol": "OPDS", "url": "$opdsUrl"}
                  ]
                }
            """.trimIndent()
            server.enqueue(MockResponse().setBody(packJson).setHeader("Content-Type", "application/json"))
            val packUrl = server.url("/catalog-pack.json").toString()

            val pack = manager.addPack(packUrl)
            assertEquals("Local Test Pack", pack.name)
            assertEquals(1, manager.available.value.size)

            val installed = manager.installEntry(manager.available.value.single())
            assertTrue(installed.isSuccess)
            val opdsRow = db.sources().byOriginRepo(packUrl).single()
            assertEquals("Test OPDS", opdsRow.name)

            manager.removePack(packUrl, removeInstalledSources = true)
            assertTrue(db.sources().byOriginRepo(packUrl).isEmpty())
            assertTrue(manager.repos.first { it.isEmpty() }.isEmpty())
        }
    }

    @Test
    fun connectionProbeAutoDiscoversOpdsSubpathAndSendsApiKey() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("<!doctype html><html><body>Calibre Web</body></html>").setHeader("Content-Type", "text/html"))
            server.enqueue(
                MockResponse().setBody(
                    """<?xml version="1.0"?><feed xmlns="http://www.w3.org/2005/Atom"><title>My Calibre</title><entry><title>Book</title></entry></feed>""",
                ).setHeader("Content-Type", "application/atom+xml"),
            )
            val probe = SourceConnectionProbe { OkHttpClient() }
            val result = probe.probe(
                rawUrl = server.url("/").toString(),
                supported = setOf(ConnectionKind.OPDS),
                apiKey = "komga-key-1",
                discoverOpdsPath = true,
            )
            val recognised = result as ProbeResult.Recognised
            assertEquals(ConnectionKind.OPDS, recognised.kind)
            assertEquals("My Calibre", recognised.title)
            assertTrue(recognised.resolvedUrl?.endsWith("/opds") == true)
            server.takeRequest()
            val secondReq = server.takeRequest()
            assertEquals("/opds", secondReq.path)
            assertEquals("komga-key-1", secondReq.getHeader("X-API-Key"))
        }
    }

    @Test
    fun jsPluginsSupportBookAndAudioContentAndLinks() = runBlocking {
        val index = """
            [
              {"id": "open-books", "name": "Open Books", "lang": "ru", "content": "BOOK", "url": "https://example.org/books.js", "site": "https://example.org"},
              {"id": "open-audio", "name": "Open Audio", "lang": "en", "content": "AUDIO", "url": "https://example.org/audio.js", "site": "https://example.org"}
            ]
        """.trimIndent()
        val parsed = LnRepositoryParser.parse(index, "https://example.org/plugins.min.json")
        assertEquals(2, parsed.size)
        assertEquals(SourceContent.BOOK, parsed[0].sourceContent())
        assertEquals(SourceContent.AUDIO, parsed[1].sourceContent())

        val bookRuntime = LnPluginRuntime("https://example.org", SourceContent.BOOK) { fn, _ ->
            when (fn) {
                "popularNovels" -> """[{"path":"/b/1","name":"Book One"}]"""
                "parseNovel" -> """{"path":"/b/1","name":"Book One","links":[{"url":"/dl/1.epub","mimeType":"application/epub+zip","title":"EPUB"}]}"""
                else -> "[]"
            }
        }
        val bookSource = LnCatalogSource(parsed[0], bookRuntime)
        assertEquals(SourceContent.BOOK, bookSource.content)
        val item = bookSource.getPopular(1).items.single()
        val links = bookSource.getDownloadLinks(item)
        assertEquals("https://example.org/dl/1.epub", links.single().url)

        val audioRuntime = LnPluginRuntime("https://example.org", SourceContent.AUDIO) { fn, _ ->
            when (fn) {
                "parseNovel" -> """{"path":"/a/1","name":"Audio One","audioFeed":"https://example.org/rss.xml","audioStream":"https://example.org/stream.mp3"}"""
                else -> "[]"
            }
        }
        val audioSource = LnCatalogSource(parsed[1], audioRuntime)
        val audioLinks = audioSource.getDownloadLinks(app.yomu.source.SItem(url = "/a/1", title = "Audio One", type = SourceContent.AUDIO))
        assertEquals(listOf(MIME_AUDIO_FEED, MIME_AUDIO_STREAM), audioLinks.map { it.mimeType })
    }

    @Test
    fun extensionStoresParsesYomuBookAndAudioContent() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setBody(
                    """[{"name":"Yomu: Open Books","pkg":"app.yomu.extension.books.open","apk":"open.apk","lang":"ru","code":1,"version":"2.0.0","content":"BOOK"}]""",
                ),
            )
            server.enqueue(MockResponse().setResponseCode(404))
            val stores = ExtensionStores { OkHttpClient() }
            val (_, list) = stores.fetch(server.url("/index.min.json").toString())
            val ext = list.single()
            assertEquals(SourceContent.BOOK, ext.content)
            assertNull(ext.libVersion)
            assertTrue(ext.isSupported)
        }
    }

    @Test
    fun multiAudioTitleDerivationUsesSharedPrefix() {
        assertEquals("Dune", ImportService.deriveMultiAudioTitle(listOf("Dune - 01.mp3", "Dune - 02.mp3", "Dune - 03.mp3")))
        assertEquals("Track01", ImportService.deriveMultiAudioTitle(listOf("Track01.mp3", "Other02.mp3")))
    }
}
