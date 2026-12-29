package app.yomu.data.tracking

import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.TrackEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrackerFetchLibraryAndSyncTest {
    private lateinit var server: MockWebServer
    private lateinit var store: TrackerStore
    private lateinit var db: YomuDatabase
    private val context = RuntimeEnvironment.getApplication()
    private val http = OkHttpClient()

    @Before
    fun setup() {
        server = MockWebServer().apply { start() }
        store = TrackerStore(context, trackerTestCipher())
        TrackService.entries.forEach { store.logout(it) }
        db = YomuDatabase.build(context, inMemory = true)
    }

    @After
    fun cleanup() {
        db.close()
        server.shutdown()
    }

    private fun baseUrl() = server.url("/").toString().removeSuffix("/")

    @Test
    fun anilistFetchUserLibraryParsesEntriesAcrossLists() = runBlocking {
        store.saveAccount(TrackService.ANILIST, "al-token", null, 0L, 10L, "al-user")
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "data": {
                    "MediaListCollection": {
                      "lists": [
                        {
                          "entries": [
                            {
                              "id": 101,
                              "status": "CURRENT",
                              "progress": 12,
                              "score": 85,
                              "startedAt": {"year": 2024, "month": 1, "day": 2},
                              "completedAt": {"year": null, "month": null, "day": null},
                              "media": {
                                "id": 555,
                                "title": {"userPreferred": "Solo Leveling"},
                                "chapters": 200,
                                "siteUrl": "https://anilist.co/manga/555"
                              }
                            }
                          ]
                        },
                        {
                          "entries": [
                            {
                              "id": 102,
                              "status": "COMPLETED",
                              "progress": 60,
                              "score": 90,
                              "startedAt": {"year": null, "month": null, "day": null},
                              "completedAt": {"year": 2024, "month": 5, "day": 1},
                              "media": {
                                "id": 556,
                                "title": {"userPreferred": "Bloom"},
                                "chapters": 60,
                                "siteUrl": "https://anilist.co/manga/556"
                              }
                            }
                          ]
                        }
                      ]
                    }
                  }
                }
                """.trimIndent(),
            ),
        )

        val entries = AniListTracker(store, TrackerKeys(), { http }, baseUrl()).fetchUserLibrary()
        assertEquals(2, entries.size)
        assertEquals(555L, entries[0].remoteId)
        assertEquals(101L, entries[0].libraryId)
        assertEquals("Solo Leveling", entries[0].title)
        assertEquals(TrackStatus.READING, entries[0].status)
        assertEquals(12f, entries[0].lastChapterRead)
        assertEquals(8.5f, entries[0].score)
        assertEquals(200, entries[0].totalChapters)
        assertEquals(TrackStatus.COMPLETED, entries[1].status)
        assertEquals("Bearer al-token", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun malFetchUserLibraryFollowsPagination() = runBlocking {
        store.saveAccount(TrackService.MYANIMELIST, "mal-token", null, Long.MAX_VALUE, 20L, "mal-user")
        val nextUrl = "${baseUrl()}/users/@me/mangalist?offset=100"
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "data": [
                    {
                      "node": {"id": 10, "title": "Blue Box", "num_chapters": 170},
                      "list_status": {"status": "reading", "is_rereading": false, "score": 9, "num_chapters_read": 40}
                    }
                  ],
                  "paging": {"next": "$nextUrl"}
                }
                """.trimIndent(),
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "data": [
                    {
                      "node": {"id": 11, "title": "Pluto", "num_chapters": 65},
                      "list_status": {"status": "completed", "is_rereading": false, "score": 10, "num_chapters_read": 65}
                    }
                  ],
                  "paging": {}
                }
                """.trimIndent(),
            ),
        )

        val entries = MyAnimeListTracker(store, TrackerKeys(), { http }, apiUrl = baseUrl()).fetchUserLibrary()
        assertEquals(2, entries.size)
        assertEquals("Blue Box", entries[0].title)
        assertEquals(40f, entries[0].lastChapterRead)
        assertEquals(TrackStatus.COMPLETED, entries[1].status)
        assertEquals("Bearer mal-token", server.takeRequest().getHeader("Authorization"))
        assertEquals("Bearer mal-token", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun shikimoriFetchUserLibraryReadsRates() = runBlocking {
        store.saveAccount(TrackService.SHIKIMORI, "shiki-token", null, Long.MAX_VALUE, 77L, "shiki-user")
        server.enqueue(
            MockResponse().setBody(
                """
                [
                  {
                    "id": 9001,
                    "target_id": 888,
                    "status": "watching",
                    "chapters": 14,
                    "score": 8,
                    "manga": {"russian": "Берсерк", "name": "Berserk", "chapters": 375, "url": "/mangas/888"}
                  }
                ]
                """.trimIndent(),
            ),
        )

        val entries = ShikimoriTracker(store, TrackerKeys(), { http }, baseUrl()).fetchUserLibrary()
        assertEquals(1, entries.size)
        val e = entries.single()
        assertEquals(888L, e.remoteId)
        assertEquals(9001L, e.libraryId)
        assertEquals("Берсерк", e.title)
        assertEquals(14f, e.lastChapterRead)
        assertEquals(375, e.totalChapters)
        val req = server.takeRequest()
        assertEquals("Bearer shiki-token", req.getHeader("Authorization"))
        assertTrue(req.path!!.contains("user_id=77"))
    }

    @Test
    fun kitsuFetchUserLibraryEnrichesFromIncludedManga() = runBlocking {
        store.saveAccount(TrackService.KITSU, "kitsu-token", null, Long.MAX_VALUE, 42L, "kitsu-user")
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "data": [
                    {
                      "id": "301",
                      "type": "libraryEntries",
                      "attributes": {
                        "private": false,
                        "progress": 9,
                        "ratingTwenty": 16,
                        "reconsuming": false,
                        "status": "current"
                      },
                      "relationships": {
                        "manga": {"data": {"type": "manga", "id": "44"}}
                      }
                    }
                  ],
                  "included": [
                    {
                      "id": "44",
                      "type": "manga",
                      "attributes": {
                        "canonicalTitle": "Vinland Saga",
                        "slug": "vinland-saga",
                        "chapterCount": 210
                      }
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )

        val entries = KitsuTracker(store, TrackerKeys(), { http }, baseUrl()).fetchUserLibrary()
        assertEquals(1, entries.size)
        val e = entries.single()
        assertEquals(44L, e.remoteId)
        assertEquals(301L, e.libraryId)
        assertEquals("Vinland Saga", e.title)
        assertEquals("https://kitsu.io/manga/vinland-saga", e.url)
        assertEquals(210, e.totalChapters)
        assertEquals(8f, e.score)
        assertEquals(9f, e.lastChapterRead)
        assertEquals("Bearer kitsu-token", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun mangaUpdatesSendsBearerAuthOnFindDeleteAndFetchUserLibrary() = runBlocking {
        store.saveAccount(TrackService.MANGAUPDATES, "mu-session", null, 0L, 99L, "mu-user")
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.getHeader("Authorization") != "Bearer mu-session") {
                    return MockResponse().setResponseCode(401).setBody("""{"status":"unauthorized"}""")
                }
                return when (request.path) {
                    "/v1/lists/series/12" -> MockResponse().setBody("""{"list_id":0,"status":{"chapter":7}}""")
                    "/v1/lists/series/delete" -> MockResponse().setBody("{}")
                    "/v1/series/12/rating" -> if (request.method == "DELETE") {
                        MockResponse().setBody("{}")
                    } else {
                        MockResponse().setBody("""{"rating":8.5}""")
                    }
                    "/v1/lists/2/search" -> MockResponse().setBody(
                        """{"results":[{"record":{"series":{"id":500,"title":"Dandadan","url":"https://www.mangaupdates.com/series/500"},"list_id":2,"status":{"chapter":160}}}]}""",
                    )
                    "/v1/lists/0/search", "/v1/lists/1/search", "/v1/lists/3/search", "/v1/lists/4/search" ->
                        MockResponse().setBody("""{"results":[]}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val mu = MangaUpdatesTracker(store, TrackerKeys(), { http }, baseUrl())
        val found = mu.find(12L)!!
        assertEquals(7f, found.lastChapterRead)
        assertEquals(8.5f, found.score)

        mu.delete(found)
        val library = mu.fetchUserLibrary()
        assertEquals(1, library.size)
        assertEquals(500L, library.single().remoteId)
        assertEquals("Dandadan", library.single().title)
        assertEquals(TrackStatus.COMPLETED, library.single().status)
        assertEquals(160f, library.single().lastChapterRead)
    }

    @Test
    fun synchronizerMergesUpdatesLaggingPauses250msAndCreatesConfidentMatches() = runBlocking {
        store.saveAccount(TrackService.ANILIST, "t-al", null, Long.MAX_VALUE, 1L, "u1")
        store.saveAccount(TrackService.MYANIMELIST, "t-mal", null, Long.MAX_VALUE, 2L, "u2")

        val itemId = db.catalog().insert(
            CatalogItemEntity(
                sourceId = 1L,
                url = "/solo",
                title = "Solo Leveling",
                author = null,
                artist = null,
                description = null,
                genres = "Action",
                status = 0,
                coverUrl = null,
                type = "MANGA",
                favorite = true,
                categoryId = null,
                addedAt = 1L,
                lastUpdateAt = 1L,
                initialized = true,
            ),
        )
        db.tracks().insert(
            TrackEntity(
                itemId = itemId,
                service = TrackService.ANILIST.id,
                remoteId = 1L,
                libraryId = 11L,
                title = "Solo Leveling",
                url = "https://anilist.co/manga/1",
                status = TrackStatus.READING.code,
                score = 8f,
                lastChapterRead = 20f,
                totalChapters = 200,
                startedAt = 0L,
                finishedAt = 0L,
                updatedAt = 100L,
                accountId = 1L,
            ),
        )
        db.tracks().insert(
            TrackEntity(
                itemId = itemId,
                service = TrackService.MYANIMELIST.id,
                remoteId = 10L,
                libraryId = 22L,
                title = "Solo Leveling",
                url = "https://myanimelist.net/manga/10",
                status = TrackStatus.READING.code,
                score = 0f,
                lastChapterRead = 5f,
                totalChapters = 200,
                startedAt = 0L,
                finishedAt = 0L,
                updatedAt = 100L,
                accountId = 2L,
            ),
        )

        val alTracker = ScriptedTracker(
            service = TrackService.ANILIST,
            store = store,
            library = listOf(
                TrackEntry(TrackService.ANILIST, 1L, 11L, "Solo Leveling", "", TrackStatus.READING, 8f, 20f, 200),
                TrackEntry(TrackService.ANILIST, 2L, 12L, "Blue Box", "", TrackStatus.READING, 9f, 12f, 170),
                TrackEntry(TrackService.ANILIST, 3L, 13L, "Same Name", "", TrackStatus.READING, 7f, 4f, 50),
            ),
        )
        val malTracker = ScriptedTracker(
            service = TrackService.MYANIMELIST,
            store = store,
            library = listOf(
                TrackEntry(TrackService.MYANIMELIST, 10L, 22L, "Solo Leveling", "", TrackStatus.READING, 0f, 5f, 200),
            ),
            searchResults = mapOf(
                "Blue Box" to listOf(TrackSearchResult(20L, "Blue Box", url = "https://mal/20", totalChapters = 170)),
                "Same Name" to listOf(
                    TrackSearchResult(30L, "Same Name", url = "https://mal/30"),
                    TrackSearchResult(31L, "Same Name", url = "https://mal/31"),
                ),
            ),
        )

        val manager = TrackerManager(null, db, store, TrackerKeys(), { http }, null, trackers = listOf(alTracker, malTracker))
        val delays = mutableListOf<Long>()
        val synchronizer = TrackerSynchronizer(db, manager, rateLimitMs = TrackerSynchronizer.DEFAULT_RATE_LIMIT_MS) { ms ->
            delays += ms
        }

        val summary = synchronizer.syncAll()

        assertEquals(3, summary.fetchedByService[TrackService.ANILIST])
        assertEquals(1, summary.fetchedByService[TrackService.MYANIMELIST])
        assertEquals(1, summary.updated)
        assertEquals(1, summary.created)
        assertEquals(1, summary.skippedAmbiguous)
        assertTrue(summary.failures.isEmpty())
        assertTrue(delays.isNotEmpty())
        assertTrue(delays.all { it == 250L })

        val updatedSolo = malTracker.saved.first { it.remoteId == 10L }
        assertEquals(20f, updatedSolo.lastChapterRead)
        assertEquals(8f, updatedSolo.score)

        val createdBlueBox = malTracker.saved.first { it.remoteId == 20L }
        assertEquals(12f, createdBlueBox.lastChapterRead)

        // Local DB track for MAL Solo Leveling is also updated.
        val localMal = db.tracks().get(itemId, TrackService.MYANIMELIST.id)!!
        assertEquals(20f, localMal.lastChapterRead)
    }

    @Test
    fun synchronizerIsolatesPerItemFailureAndContinuesRemainingGroups() = runBlocking {
        store.saveAccount(TrackService.ANILIST, "t-al", null, Long.MAX_VALUE, 1L, "u1")
        store.saveAccount(TrackService.MYANIMELIST, "t-mal", null, Long.MAX_VALUE, 2L, "u2")

        val alTracker = ScriptedTracker(
            service = TrackService.ANILIST,
            store = store,
            library = listOf(
                TrackEntry(TrackService.ANILIST, 1L, 1L, "First Failing Title", "", TrackStatus.READING, 8f, 15f),
                TrackEntry(TrackService.ANILIST, 2L, 2L, "Second Healthy Title", "", TrackStatus.COMPLETED, 9f, 30f),
            ),
        )
        val malTracker = ScriptedTracker(
            service = TrackService.MYANIMELIST,
            store = store,
            library = listOf(
                TrackEntry(TrackService.MYANIMELIST, 101L, 101L, "First Failing Title", "", TrackStatus.READING, 8f, 1f),
                TrackEntry(TrackService.MYANIMELIST, 102L, 102L, "Second Healthy Title", "", TrackStatus.READING, 9f, 2f),
            ),
            failRemoteIds = setOf(101L),
        )

        val manager = TrackerManager(null, db, store, TrackerKeys(), { http }, null, trackers = listOf(alTracker, malTracker))
        val synchronizer = TrackerSynchronizer(db, manager, rateLimitMs = 0L) {}
        val summary = synchronizer.syncAll()

        assertEquals(1, summary.failures.size)
        assertEquals("First Failing Title", summary.failures.single().title)
        assertEquals(1, summary.updated)
        assertEquals(listOf(102L), malTracker.saved.map { it.remoteId })
        assertEquals(30f, malTracker.saved.single().lastChapterRead)
        assertEquals(TrackStatus.COMPLETED, malTracker.saved.single().status)
    }

    @Test
    fun refreshAllUsesBulkFetchUserLibraryWhenMultipleTracksShareService() = runBlocking {
        store.saveAccount(TrackService.ANILIST, "t-al", null, Long.MAX_VALUE, 1L, "u1")
        var bulkCalls = 0
        var singleFindCalls = 0
        val alTracker = object : Tracker(TrackService.ANILIST, store, TrackerKeys(), { OkHttpClient() }) {
            override val redirectHost = "script-al"
            override fun authUrl(state: String) = "https://example.invalid"
            override suspend fun finishLogin(redirect: String) = Unit
            override suspend fun search(query: String) = emptyList<TrackSearchResult>()
            override suspend fun find(remoteId: Long): TrackEntry? {
                singleFindCalls++
                return null
            }
            override suspend fun save(entry: TrackEntry) = entry
            override suspend fun delete(entry: TrackEntry) = Unit
            override suspend fun fetchUserLibrary(): List<TrackEntry> {
                bulkCalls++
                return listOf(
                    TrackEntry(TrackService.ANILIST, 501L, 1001L, "Alpha", "", TrackStatus.READING, 8f, 15f, totalChapters = 100),
                    TrackEntry(TrackService.ANILIST, 502L, 1002L, "Beta", "", TrackStatus.COMPLETED, 9f, 50f, totalChapters = 50),
                )
            }
        }
        val item1 = db.catalog().insert(
            CatalogItemEntity(
                sourceId = 1L, url = "/a", title = "Alpha", author = null, artist = null, description = null,
                genres = "", status = 1, coverUrl = null, type = "MANGA", favorite = true, categoryId = null,
                addedAt = 1L, lastUpdateAt = 1L, initialized = true,
            ),
        )
        val item2 = db.catalog().insert(
            CatalogItemEntity(
                sourceId = 1L, url = "/b", title = "Beta", author = null, artist = null, description = null,
                genres = "", status = 1, coverUrl = null, type = "MANGA", favorite = true, categoryId = null,
                addedAt = 1L, lastUpdateAt = 1L, initialized = true,
            ),
        )
        db.tracks().insert(
            TrackEntity(
                itemId = item1, service = TrackService.ANILIST.id, remoteId = 501L, libraryId = 1001L,
                title = "Alpha", url = "", status = TrackStatus.READING.code, score = 0f,
                lastChapterRead = 1f, totalChapters = 0, startedAt = 0L, finishedAt = 0L, updatedAt = 1L, accountId = 1L,
            ),
        )
        db.tracks().insert(
            TrackEntity(
                itemId = item2, service = TrackService.ANILIST.id, remoteId = 502L, libraryId = 1002L,
                title = "Beta", url = "", status = TrackStatus.READING.code, score = 0f,
                lastChapterRead = 2f, totalChapters = 0, startedAt = 0L, finishedAt = 0L, updatedAt = 1L, accountId = 1L,
            ),
        )

        val manager = TrackerManager(null, db, store, TrackerKeys(), { http }, null, trackers = listOf(alTracker))
        val (failed, firstError) = manager.refreshAll()
        assertEquals(0, failed)
        org.junit.Assert.assertNull(firstError)
        assertEquals(1, bulkCalls)
        assertEquals(0, singleFindCalls)
        assertEquals(15f, db.tracks().get(item1, TrackService.ANILIST.id)!!.lastChapterRead)
        assertEquals(50f, db.tracks().get(item2, TrackService.ANILIST.id)!!.lastChapterRead)
    }

    private class ScriptedTracker(
        service: TrackService,
        store: TrackerStore,
        private val library: List<TrackEntry> = emptyList(),
        private val searchResults: Map<String, List<TrackSearchResult>> = emptyMap(),
        private val failRemoteIds: Set<Long> = emptySet(),
    ) : Tracker(service, store, TrackerKeys(), { OkHttpClient() }) {
        val saved = mutableListOf<TrackEntry>()
        override val redirectHost = "script-${service.id}"
        override fun authUrl(state: String) = "https://example.invalid"
        override suspend fun finishLogin(redirect: String) = Unit
        override suspend fun search(query: String): List<TrackSearchResult> = searchResults[query].orEmpty()
        override suspend fun find(remoteId: Long): TrackEntry? = library.firstOrNull { it.remoteId == remoteId }
        override suspend fun save(entry: TrackEntry): TrackEntry {
            if (entry.remoteId in failRemoteIds) throw IOException("Simulated HTTP 500")
            saved += entry
            return entry.copy(libraryId = if (entry.libraryId > 0) entry.libraryId else entry.remoteId * 10)
        }
        override suspend fun delete(entry: TrackEntry) = Unit
        override suspend fun fetchUserLibrary(): List<TrackEntry> = library
    }
}
