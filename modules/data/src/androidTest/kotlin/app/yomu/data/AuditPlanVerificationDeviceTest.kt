package app.yomu.data

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.yomu.core.common.SecretCipher
import app.yomu.core.database.BookEntity
import app.yomu.core.database.BookmarkEntity
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.ChapterEntity
import app.yomu.core.database.DictionaryEntity
import app.yomu.core.database.DictionaryEntryEntity
import app.yomu.core.database.DownloadTaskEntity
import app.yomu.core.database.ExtensionRepoEntity
import app.yomu.core.database.TrackEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.DohProvider
import app.yomu.core.network.HostHeaders
import app.yomu.core.network.NetworkClients
import app.yomu.core.network.ResolvingDns
import app.yomu.data.audio.AudioSubscriptionRepository
import app.yomu.data.audio.AudiobookDownloader
import app.yomu.data.audio.AudiobookStore
import app.yomu.data.audio.PodcastFeed
import app.yomu.data.audio.RefreshResult
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.book.PageSources
import app.yomu.data.catalog.MetadataRepository
import app.yomu.data.library.CoverStore
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.data.repository.WordRepositoryImpl
import app.yomu.data.repository.toJson
import app.yomu.data.repository.toLocator
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.SourceCalls
import app.yomu.data.source.SourceHealthTracker
import app.yomu.data.source.SourceManager
import app.yomu.data.source.audiobookshelf.AbsSyncOutcome
import app.yomu.data.source.audiobookshelf.AudiobookshelfClient
import app.yomu.data.source.audiobookshelf.AudiobookshelfSync
import app.yomu.data.source.lnreader.LnDomBridge
import app.yomu.data.tracking.TrackerManager
import app.yomu.domain.catalog.UpdatePolicy
import app.yomu.domain.catalog.UpdateTitleState
import app.yomu.domain.model.AudioTrack
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.Locator
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.model.ReadingStatus
import app.yomu.domain.model.ScaleType
import app.yomu.domain.reader.ImageSize
import app.yomu.domain.reader.MangaFit
import app.yomu.source.FilterList
import app.yomu.source.HttpStatusException
import app.yomu.source.SourceNetwork
import app.yomu.source.awaitUse
import app.yomu.sources.local.LocalSource
import app.yomu.sources.opds.GoogleBooksSource
import app.yomu.sources.opds.GutenbergSource
import app.yomu.sources.opds.LibriVoxSource
import app.yomu.sources.opds.OpdsSource
import app.yomu.sources.opds.WikisourceSource
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.KeyGenerator

/**
 * Real-device verification suite covering the YOMU_AUDIT_2026-12-24 plan on physical Android hardware.
 */
@RunWith(AndroidJUnit4::class)
class AuditPlanVerificationDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: YomuDatabase
    private lateinit var settings: AppSettings

    @Before
    fun setup() {
        db = YomuDatabase.build(context, inMemory = true)
        settings = AppSettings(context)
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking { settings.resetAll() }
    }

    private fun testBookEntity(title: String, hash: String): BookEntity = BookEntity(
        title = title,
        sortTitle = title.lowercase(),
        authorsText = "Author",
        seriesName = null,
        seriesId = null,
        seriesIndex = null,
        language = "en",
        description = null,
        publisher = null,
        format = "EPUB",
        uri = "file:///$hash.epub",
        isLinked = false,
        fileSize = 1024L,
        fileHash = hash,
        coverPath = null,
        status = "NEW",
        isManga = false,
        addedAt = 1L,
        lastReadAt = null,
        progress = 0f,
        readerSettingsJson = null,
    )

    @Test
    fun item01_08_21_audiobookshelf30AuthRefreshProgressAndPodcasts() = runBlocking {
        val refreshCalls = AtomicInteger(0)
        var lastPatchBody: String? = null
        var currentAccess = "access-v1"
        val currentRefresh = "refresh-v1"

        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    val auth = request.getHeader("Authorization")
                    return when {
                        path == "/login" -> {
                            assertEquals("true", request.getHeader("x-return-tokens"))
                            MockResponse().setBody(
                                """{"user":{"username":"ilya","accessToken":"access-v1","refreshToken":"refresh-v1"},"serverSettings":{"serverName":"ABS 3.0"}}""",
                            )
                        }
                        path == "/api/authorize" -> {
                            // Server returns an old legacy token in body; client MUST preserve entered API key!
                            MockResponse().setBody("""{"user":{"username":"ilya","token":"legacy-old-token"},"serverSettings":{"serverName":"ABS 2.x"}}""")
                        }
                        path == "/auth/refresh" -> {
                            assertEquals(currentRefresh, request.getHeader("x-refresh-token"))
                            refreshCalls.incrementAndGet()
                            currentAccess = "access-v2"
                            MockResponse().setBody("""{"user":{"username":"ilya","accessToken":"access-v2","refreshToken":"refresh-v2"}}""")
                        }
                        path.startsWith("/api/items/pod_1") -> {
                            if (auth != "Bearer access-v2") return MockResponse().setResponseCode(401)
                            MockResponse().setBody(
                                """{"id":"pod_1","libraryId":"lib_p","mediaType":"podcast","media":{"metadata":{"title":"My Podcast"},"episodes":[
                                    {"title":"Ep 1","audioFile":{"ino":"e1","duration":100.0,"mimeType":"audio/mpeg","exclude":false,"metadata":{"filename":"ep1.mp3","size":500}}},
                                    {"title":"Excluded","audioFile":{"ino":"e2","duration":50.0,"mimeType":"audio/mpeg","exclude":true,"metadata":{"filename":"ep2.mp3","size":100}}}
                                ]}}""",
                            )
                        }
                        path == "/api/me/progress/pod_1" && request.method == "PATCH" -> {
                            if (auth != "Bearer access-v2") return MockResponse().setResponseCode(401)
                            lastPatchBody = request.body.readUtf8()
                            MockResponse().setBody("""{"lastUpdate":20000}""")
                        }
                        path == "/api/me/progress/pod_1" && request.method == "GET" -> {
                            MockResponse().setBody("""{"libraryItemId":"pod_1","currentTime":300.0,"duration":600.0,"progress":0.5,"isFinished":false,"lastUpdate":30000}""")
                        }
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }
            val baseUrl = server.url("").toString().trimEnd('/')

            // 1. ABS 3.0 login parses accessToken & refreshToken
            val login = AudiobookshelfClient.login(baseUrl, "ilya", "secret") { OkHttpClient() }
            assertEquals("access-v1", login.token)
            assertEquals("refresh-v1", login.refreshToken)

            // 2. API key authorize preserves entered key instead of overwriting with legacy user.token
            val apiAuth = AudiobookshelfClient.authorize(baseUrl, "my-permanent-api-key") { OkHttpClient() }
            assertEquals("my-permanent-api-key", apiAuth.token)
            assertNull(apiAuth.refreshToken)

            // 3. Auto-refresh on 401 + podcast episodes parsing + exclude filtering
            var persistedAccess: String? = null
            var persistedRefresh: String? = null
            val absClient = AudiobookshelfClient(
                serverUrl = baseUrl,
                token = login.token,
                client = { OkHttpClient() },
                refreshToken = login.refreshToken,
                onTokensRefreshed = { a, r ->
                    persistedAccess = a
                    persistedRefresh = r
                },
            )
            val details = absClient.itemDetails("pod_1")
            assertEquals(1, refreshCalls.get())
            assertEquals("access-v2", persistedAccess)
            assertEquals("refresh-v2", persistedRefresh)
            assertEquals(1, details.audioFiles.size)
            assertEquals("Ep 1", details.audioFiles.single().filename)

            // 4. Normal PATCH omits isFinished=false so finished books are never reset
            val (ok, serverTime) = absClient.updateProgressWithServerTime("pod_1", 120.0, 600.0, isFinished = false)
            assertTrue(ok)
            assertEquals(20000L, serverTime)
            assertFalse("Normal save must not send isFinished: $lastPatchBody", lastPatchBody.orEmpty().contains("isFinished"))

            // 5. AudiobookshelfSync pulls newer server progress even if device clock is ahead
            val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            val extensions = ExtensionManager(context, db, settings) { OkHttpClient() }
            val sources = SourceManager(context, db, settings, extensions, YouTubeClient { OkHttpClient() }, httpClient = { OkHttpClient() }, absCipherOverride = SecretCipher("abs-t", key))
            val sourceId = sources.addAudiobookshelf("ABS 3.0", baseUrl, "access-v2", refreshToken = "refresh-v2")
            val bookId = db.books().insert(testBookEntity("Pod", "abs:pod_1"))
            val sync = AudiobookshelfSync(db, sources)
            sync.bind(bookId, sourceId, "pod_1")
            db.remoteBookBindings().recordSync(bookId, 120_000L, 20_000L)
            // Device localUpdatedAtMs is way ahead (999_999_999L), localPositionMs unchanged -> must PULL remote 300s (lastUpdate 30000 > 20000)
            val outcome = sync.syncBook(bookId, localPositionMs = 120_000L, localDurationMs = 600_000L, localUpdatedAtMs = 999_999_999L)
            assertEquals(AbsSyncOutcome.Pulled(300_000L, false), outcome)
        }
    }

    @Test
    fun item03_podcastDatesStreamingTruncationAndIndexRemap() = runBlocking {
        // Dates with UTC, EST, PDT, double spaces
        assertNotNull(PodcastFeed.date("Fri, 24 Dec 2026 12:00:00 UTC"))
        assertNotNull(PodcastFeed.date("Fri,  5 Dec 2026 08:30:00 EST"))
        assertNotNull(PodcastFeed.date("Thu, 01 Oct 2026 15:00:00 PDT"))

        // Truncated XML feed MUST be rejected (returns null)
        val truncated = """<?xml version="1.0"?><rss><channel><title>Pod</title><item><title>Ep1</title><enclosure url="https://ex.com/1.mp3" type="audio/mpeg"/></item>"""
        assertNull(PodcastFeed.parse(truncated, "https://ex.com/feed.xml"))

        // Stable identity-based file names (index-independent)
        val t1 = AudioTrack("Ep 1", "https://ex.com/1.mp3", guid = "guid-1")
        val t2 = AudioTrack("Ep 2", "https://ex.com/2.mp3", guid = "guid-2")
        assertNotEquals(AudiobookDownloader.episodeFileBase(t1), AudiobookDownloader.episodeFileBase(t2))

        // Live feed refresh remaps saved playback position and bookmarks when old episode drops off
        var feedBody = """<?xml version="1.0"?><rss><channel><title>ShiftPod</title>
            <item><title>Ep 2</title><guid>g2</guid><pubDate>Fri, 24 Dec 2026 12:00:00 UTC</pubDate><enclosure url="https://ex.com/2.mp3" type="audio/mpeg"/></item>
            <item><title>Ep 1</title><guid>g1</guid><pubDate>Thu, 23 Dec 2026 12:00:00 UTC</pubDate><enclosure url="https://ex.com/1.mp3" type="audio/mpeg"/></item>
        </channel></rss>"""

        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = MockResponse().setBody(feedBody)
            }
            val feedUrl = server.url("/feed.xml").toString()
            val books = BookRepositoryImpl(context, db, CoverStore(context))
            val store = AudiobookStore(context, books, { OkHttpClient() }, YouTubeClient { OkHttpClient() })
            val repo = AudioSubscriptionRepository(db, books, store, { OkHttpClient() })

            val sub = repo.subscribe(feedUrl).getOrThrow()
            // Tracks in listening order: [0]=g1, [1]=g2. Save progress & bookmark on [1]=g2.
            books.saveProgress(sub.bookId, Locator(chapter = 1, offset = 42_000))
            val bmId = db.annotations().insertBookmark(
                BookmarkEntity(bookId = sub.bookId, locatorJson = Locator(chapter = 1, offset = 15_000).toJson(), title = "Mark", progress = 0.5f, createdAt = 1L),
            )

            // New episode g3 arrives and g1 drops out -> tracks become [0]=g2, [1]=g3!
            feedBody = """<?xml version="1.0"?><rss><channel><title>ShiftPod</title>
                <item><title>Ep 3</title><guid>g3</guid><pubDate>Sat, 25 Dec 2026 12:00:00 UTC</pubDate><enclosure url="https://ex.com/3.mp3" type="audio/mpeg"/></item>
                <item><title>Ep 2</title><guid>g2</guid><pubDate>Fri, 24 Dec 2026 12:00:00 UTC</pubDate><enclosure url="https://ex.com/2.mp3" type="audio/mpeg"/></item>
            </channel></rss>"""

            val refresh = repo.refresh(sub.id)
            assertTrue(refresh is RefreshResult.Updated)
            // Position and bookmark for g2 MUST have moved from index 1 -> index 0!
            assertEquals(0, books.getProgress(sub.bookId)?.chapter)
            assertEquals(0, db.annotations().bookmark(bmId)?.locatorJson?.toLocator()?.chapter)
        }
    }

    @Test
    fun item05_twoSequentialTagsBothPersist() = runBlocking {
        val books = BookRepositoryImpl(context, db, CoverStore(context))
        val id = db.books().insert(testBookEntity("Tagged Book", "hash-tags"))
        books.setTags(id, listOf("alpha"))
        val afterFirst = books.observeBook(id).first { it?.tags == listOf("alpha") }
        assertEquals(listOf("alpha"), afterFirst?.tags)

        books.setTags(id, afterFirst!!.tags + "beta")
        val afterSecond = books.observeBook(id).first { it?.tags == listOf("alpha", "beta") }
        assertEquals(listOf("alpha", "beta"), afterSecond?.tags)
    }

    @Test
    fun item06_webtoonDecodePreservesSharpWidth() {
        val decoded = MangaFit.decodeSize(800, 12_000, 1080, 0, ScaleType.FIT_WIDTH, maxDimension = 16_384)
        assertEquals(ImageSize(800, 12_000), decoded)
        val tiles = MangaFit.tileRanges(30_000, 8_192)
        assertEquals(4, tiles.size)
        assertTrue(tiles.all { (it.last - it.first + 1) <= 8_192 })
    }

    @Test
    fun item07_hostHeadersIsolateByOriginAndPort() {
        val urlA = "http://127.0.0.1:13378/api/items/1/cover"
        val urlB = "http://127.0.0.1:8080/opds/cover"
        HostHeaders.registerOrigin(urlA, mapOf("Authorization" to "Bearer secret-abs"))
        try {
            assertEquals("Bearer secret-abs", HostHeaders.forUrl(urlA)?.get("Authorization"))
            assertNull("Neighboring port must NOT receive ABS token", HostHeaders.forUrl(urlB)?.get("Authorization"))
        } finally {
            HostHeaders.unregisterOrigin(urlA)
        }
        assertNull("Unregistered origin must no longer return token", HostHeaders.forUrl(urlA)?.get("Authorization"))
    }

    @Test
    fun item09_13_16_17_sourcesUserAgentFallbackAnd404And429() = runBlocking {
        // 09: Wikisource sets app User-Agent
        val wiki = WikisourceSource("ru")
        assertTrue(wiki.imageHeaders()["User-Agent"].orEmpty().startsWith("Yomu/"))

        // 16: OPDS exposes auth headers for covers
        val opds = OpdsSource("Private", "http://127.0.0.1:9999/opds", username = "u", password = "p")
        assertTrue(opds.imageHeaders()["Authorization"].orEmpty().startsWith("Basic "))

        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when {
                    request.path.orEmpty().startsWith("/api/feed/audiobooks") ->
                        MockResponse().setResponseCode(404).setBody("""{"error":"audiobooks could not be found"}""")
                    request.path.orEmpty().startsWith("/volumes") ->
                        MockResponse().setResponseCode(429)
                    else -> MockResponse().setResponseCode(404)
                }
            }
            val base = server.url("").toString().trimEnd('/')
            SourceNetwork.client = OkHttpClient()

            // 17a: LibriVox 404 -> empty list, not error
            val lv = LibriVoxSource(base)
            assertTrue(lv.search("nonexistent_book_xyz", FilterList(), 1).items.isEmpty())

            // 17b: Google Books 429 -> sets isQuotaExhaustedToday
            val gb = GoogleBooksSource("$base/volumes")
            assertFalse(gb.isQuotaExhaustedToday)
            runCatching { gb.getPopular(1) }
            assertTrue(gb.isQuotaExhaustedToday)
        }
    }

    @Test
    fun item10_localSourceOpensCbzArchiveAndHidesEpubPdf() = runBlocking {
        assertTrue(LocalSource.isArchive("ch01.cbz"))
        assertFalse(LocalSource.isArchive("novel.epub"))
        assertFalse(LocalSource.isArchive("book.pdf"))

        val cbz = File(context.cacheDir, "test_local_ch.cbz")
        ZipOutputStream(FileOutputStream(cbz)).use { zos ->
            zos.putNextEntry(ZipEntry("001.jpg"))
            zos.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
            zos.closeEntry()
        }
        try {
            PageSources.openLocalArchive(context, 777L, Uri.fromFile(cbz), "Chapter 1.cbz").use { ps ->
                assertEquals(1, ps.count)
                assertTrue(ps.file(0).length() > 0L)
            }
        } finally {
            cbz.delete()
        }
    }

    @Test
    fun item11_12_14_15_19_networkCancellationRetryAfterDnsAndDomCache() = runBlocking {
        // 11: Call.awaitUse cancels stalled body streaming on withTimeout
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setBody("x".repeat(64 * 1024))
                    .throttleBody(16, 1, TimeUnit.SECONDS),
            )
            val client = OkHttpClient()
            val start = System.currentTimeMillis()
            var timedOut = false
            try {
                withTimeout(600L) {
                    client.newCall(Request.Builder().url(server.url("/slow")).build()).awaitUse { it.body.string() }
                }
            } catch (_: TimeoutCancellationException) {
                timedOut = true
            }
            val elapsed = System.currentTimeMillis() - start
            assertTrue("Expected timeout", timedOut)
            assertTrue("Expected prompt cancel (<3000ms), took ${elapsed}ms", elapsed < 3_000L)
        }

        // 12: 429 with Retry-After: 120 fails after 1 attempt without sleeping 120s
        val attempts = AtomicInteger(0)
        val err = runCatching {
            SourceCalls.retrying(attempts = 3, baseDelayMs = 10L) {
                attempts.incrementAndGet()
                throw HttpStatusException(429, "https://example.com", retryAfterMs = 120_000L)
            }
        }.exceptionOrNull()
        assertTrue(err is HttpStatusException)
        assertEquals(1, attempts.get())

        // 14: 503 counted in SourceHealthTracker
        val health = SourceHealthTracker()
        health.failure(99L, HttpStatusException(503, "https://example.com"))
        assertEquals(1, health[99L].failures)

        // 15: ResolvingDns routes private/local names locally and handles public names
        val resolving = ResolvingDns({ DohProvider.OFF }, { OkHttpClient() })
        assertFalse(resolving.isPublicName("nas.local"))
        assertFalse(resolving.isPublicName("192.168.1.10"))
        assertTrue(resolving.isPublicName("example.com"))

        // 19: LnDomBridge caches parsed HTML and remove doesn't mutate cache
        val bridge = LnDomBridge()
        val html = "<div class='a'><p>Hello</p><span>World</span></div>"
        val t1 = bridge.handle("""{"op":"text","html":"$html","selector":"p"}""")
        val rem = bridge.handle("""{"op":"remove","html":"$html","selector":"p"}""")
        val t2 = bridge.handle("""{"op":"text","html":"$html","selector":"p"}""")
        assertTrue(t1.contains("Hello"))
        assertFalse(rem.contains("Hello"))
        assertTrue("Cache must remain unmutated after remove", t2.contains("Hello"))
    }

    @Test
    fun item22_24_27_40_47_48_53_databaseBulkAndPolicies() = runBlocking {
        // 22: ExtensionManager ignores non-MIHON repos (e.g. CATALOG_PACK)
        db.sources().upsertRepo(ExtensionRepoEntity("https://pack.example/index.json", "Pack", 1L, kind = "CATALOG_PACK"))
        db.sources().upsertRepo(ExtensionRepoEntity("https://store.example/index.json", "Store", 2L, kind = "MIHON"))
        assertEquals(1, db.sources().reposByKind("MIHON").size)
        db.sources().deleteRepoByKind("https://pack.example/index.json", "MIHON")
        assertEquals(2, db.sources().repos().size)

        // 24: UpdatePolicy weekly prediction + failed retry
        val hour = 3_600_000L
        val now = 1_700_000_000_000L
        val weekly = listOf(now - 2 * 24 * hour, now - 9 * 24 * hour, now - 16 * 24 * hour)
        assertFalse(UpdatePolicy.decide(UpdateTitleState("READING", 1, 10, emptySet(), lastSuccessAt = now - 12 * hour), now, 6, uploadDates = weekly).eligible)
        assertTrue(UpdatePolicy.decide(UpdateTitleState("READING", 1, 10, emptySet(), lastAttemptAt = now - 7 * hour, lastSuccessAt = now - 30 * hour), now, 6, uploadDates = weekly).eligible)

        // 27: 1500-item bulk operations succeed on real SQLite (chunked by 900)
        val books = BookRepositoryImpl(context, db, CoverStore(context))
        val ids = (1..1500).map { i -> db.books().insert(testBookEntity("B$i", "h$i")) }
        books.setStatus(ids, ReadingStatus.READING)
        books.setFavorite(ids, true)
        books.delete(ids, deleteFiles = false)
        assertEquals(0, db.books().all().size)

        // 40: MetadataRepository migrates legacy DataStore links into Room catalog_external_metadata
        fun catItem(url: String, title: String, favorite: Boolean) = CatalogItemEntity(
            sourceId = 1L, url = url, title = title, author = null, artist = null, description = null,
            genres = "", status = 0, coverUrl = null, type = "MANGA", favorite = favorite, categoryId = null,
            addedAt = 1L, lastUpdateAt = 1L, initialized = true,
        )
        val entryId = db.catalog().insert(catItem("/m/1", "Title", favorite = true))
        val meta = ExternalMetadata(provider = MetadataProvider.ANILIST.name, id = 42L, title = "Title")
        settings.metadataLinks.set(mapOf(entryId to meta))
        val trackerMgr = TrackerManager(
            context = context,
            db = db,
            store = app.yomu.data.tracking.TrackerStore(context),
            keys = app.yomu.data.tracking.TrackerKeys(),
            client = { OkHttpClient() },
            settings = settings,
        )
        val metaRepo = MetadataRepository(trackerMgr, settings, db = db)
        assertEquals(meta, metaRepo.getLink(entryId))
        assertTrue("Legacy DataStore map should be cleared after migration", settings.metadataLinks.get().isEmpty())

        // 47: DictionaryDao.suggest range query
        val dictId = db.dictionaries().insert(
            DictionaryEntity(name = "Test", format = "STARDICT", sourceLang = "en", targetLang = "en", entryCount = 3, enabled = true, sortOrder = 0, importedAt = 1L),
        )
        db.dictionaries().insertEntries(
            listOf(
                DictionaryEntryEntity(dictId = dictId, headword = "apple", normalized = "apple", reading = null, pos = null, ipa = null, body = "fruit"),
                DictionaryEntryEntity(dictId = dictId, headword = "apricot", normalized = "apricot", reading = null, pos = null, ipa = null, body = "fruit"),
                DictionaryEntryEntity(dictId = dictId, headword = "banana", normalized = "banana", reading = null, pos = null, ipa = null, body = "fruit"),
            ),
        )
        val hits = db.dictionaries().suggest("ap")
        assertEquals(listOf("apple", "apricot"), hits)

        // 48: pruneUnused protects bookmarked & tracked items, deletes truly unused ones
        val unusedId = db.catalog().insert(catItem("/unused", "Unused", favorite = false))
        val bookmarkedId = db.catalog().insert(catItem("/bm", "BM", favorite = false))
        db.catalog().insertChapters(listOf(ChapterEntity(itemId = bookmarkedId, url = "/c1", name = "C1", number = 1f, scanlator = null, uploadDate = 0L, read = false, bookmarked = true, lastPageRead = 0, downloaded = false, localPath = null, isNew = false, sourceOrder = 0, fetchedAt = 1L, lastReadAt = null)))
        val trackedId = db.catalog().insert(catItem("/tr", "TR", favorite = false))
        db.tracks().insert(TrackEntity(itemId = trackedId, service = 1, remoteId = 99L, title = "TR", url = "https://ex.com/tr", status = 1, score = 0f, updatedAt = 1L))
        db.catalog().pruneUnused()
        assertNull(db.catalog().get(unusedId))
        assertNotNull(db.catalog().get(bookmarkedId))
        assertNotNull(db.catalog().get(trackedId))

        // 53: DownloadDao.restart accepts CANCELLED tasks
        val dlId = db.downloads().insert(
            DownloadTaskEntity(kind = "CHAPTER", title = "T", url = "https://ex.com/c", headersJson = null, status = "CANCELLED", bytesDownloaded = 0, bytesTotal = -1, pagesDone = 0, pagesTotal = 0, error = null, chapterId = 1L, itemId = entryId, sourceId = 1L, destPath = null, mimeType = null, createdAt = 1L, updatedAt = 1L),
        )
        db.downloads().restart(listOf(dlId), 2L)
        assertEquals("QUEUED", db.downloads().get(dlId)?.status)
    }
}
