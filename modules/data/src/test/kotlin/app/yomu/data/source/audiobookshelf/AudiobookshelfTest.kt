package app.yomu.data.source.audiobookshelf

import android.app.Application
import app.yomu.core.common.SecretCipher
import app.yomu.core.database.BookEntity
import javax.crypto.KeyGenerator
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.RemoveSourceResult
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.SourceManager
import app.yomu.source.MIME_AUDIO_STREAM
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class AudiobookshelfTest {
    private val context = RuntimeEnvironment.getApplication()
    private val db = YomuDatabase.build(context, inMemory = true)

    @After
    fun tearDown() {
        db.close()
        runBlocking { AppSettings(context).resetAll() }
    }

    @Test
    fun clientLoginLibrariesBrowseDetailsAndTwoWayProgressSync() = runBlocking {
        var patchedProgressBody: String? = null
        var remoteProgressJson = """{"libraryItemId":"li_1","currentTime":120.5,"duration":600.0,"progress":0.2,"isFinished":false,"lastUpdate":5000}"""

        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    return when {
                        path == "/ping" -> MockResponse().setBody("""{"success":true}""")
                        path == "/login" -> MockResponse().setBody("""{"user":{"username":"ilya","token":"jwt-secret"},"serverSettings":{"serverName":"Home ABS"}}""")
                        path == "/api/libraries" -> {
                            assertEquals("Bearer jwt-secret", request.getHeader("Authorization"))
                            MockResponse().setBody("""{"libraries":[{"id":"lib_1","name":"Audiobooks","mediaType":"book"}]}""")
                        }
                        path.startsWith("/api/libraries/lib_1/items") -> MockResponse().setBody(
                            """{"total":1,"results":[{"id":"li_1","libraryId":"lib_1","mediaType":"book","media":{"duration":600.0,"metadata":{"title":"The Hobbit","authorName":"J.R.R. Tolkien","narratorName":"Andy Serkis"}}}]}""",
                        )
                        path.startsWith("/api/items/li_1") -> MockResponse().setBody(
                            """{"id":"li_1","libraryId":"lib_1","mediaType":"book","media":{"duration":600.0,"metadata":{"title":"The Hobbit","authorName":"J.R.R. Tolkien"},"audioFiles":[{"ino":"f_1","duration":600.0,"mimeType":"audio/mp4","metadata":{"filename":"hobbit.m4b","size":1024}}],"chapters":[{"title":"Ch 1","start":0.0,"end":300.0}]}}""",
                        )
                        path == "/api/me/progress/li_1" && request.method == "GET" -> MockResponse().setBody(remoteProgressJson)
                        path == "/api/me/progress/li_1" && request.method == "PATCH" -> {
                            patchedProgressBody = request.body.readUtf8()
                            MockResponse().setResponseCode(200)
                        }
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }
            val baseUrl = server.url("").toString().trimEnd('/')
            assertTrue(AudiobookshelfClient.ping(baseUrl) { OkHttpClient() })
            val auth = AudiobookshelfClient.login(baseUrl, "ilya", "pass") { OkHttpClient() }
            assertEquals("jwt-secret", auth.token)
            assertEquals("Home ABS", auth.serverName)

            val settings = AppSettings(context)
            settings.resetAll()
            val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            val extensions = ExtensionManager(context, db, settings) { OkHttpClient() }
            val sources = SourceManager(
                context,
                db,
                settings,
                extensions,
                YouTubeClient { OkHttpClient() },
                httpClient = { OkHttpClient() },
                absCipherOverride = SecretCipher("abs-test", key),
            )
            val sourceId = sources.addAudiobookshelf("Home ABS", baseUrl, auth.token)
            val storedCfg = db.sources().get(sourceId)?.configJson.orEmpty()
            assertTrue(storedCfg.contains(SecretCipher.PREFIX) && !storedCfg.contains("jwt-secret"))

            val info = sources.infos.first { list -> list.any { it.id == sourceId } }.first { it.id == sourceId }
            assertEquals(SourceInfo.Kind.SERVER, info.kind)
            assertTrue(info.removable)

            val absSource = sources.get(sourceId) as AudiobookshelfSource
            val page = absSource.getPopular(1)
            assertEquals("The Hobbit", page.items.single().title)
            val details = absSource.getDetails(page.items.single())
            assertTrue(details.links.any { it.mimeType == MIME_AUDIO_STREAM })
            // Every link URL must be unique so Compose LazyColumn keys never collide.
            assertEquals(details.links.size, details.links.map { it.url }.toSet().size)

            // Same-origin auth headers resolve for ABS file URLs and never leak to other hosts.
            assertEquals("Bearer jwt-secret", sources.authHeadersForUrl("$baseUrl/api/items/li_1/file/10")["Authorization"])
            assertTrue(sources.authHeadersForUrl("https://evil.example/api/items/li_1/file/10").isEmpty())

            val manifest = absSource.buildStreamManifest("li_1", "The Hobbit")
            assertEquals(1, manifest.tracks.size)
            assertEquals(600_000L, manifest.tracks.single().durationMs)
            assertEquals("Ch 1", manifest.tracks.single().chapters.single().title)

            // Bind a local audiobook and test pull -> push -> up-to-date sync.
            val bookId = db.books().insert(
                BookEntity(
                    title = "The Hobbit",
                    sortTitle = "hobbit",
                    authorsText = "J.R.R. Tolkien",
                    seriesName = null,
                    seriesId = null,
                    seriesIndex = null,
                    language = "en",
                    description = null,
                    publisher = null,
                    format = "AUDIO",
                    uri = "file:///hobbit.yaudio",
                    isLinked = false,
                    fileSize = 1024L,
                    fileHash = "abs:li_1",
                    coverPath = null,
                    status = "READING",
                    isManga = false,
                    addedAt = 1L,
                    lastReadAt = 1000L,
                    progress = 0.05f,
                    readerSettingsJson = null,
                ),
            )
            val sync = AudiobookshelfSync(db, sources)
            sync.bind(bookId, sourceId, "li_1")

            // Remote lastUpdate (5000) > local (1000) -> Pulls 120500ms
            val pulled = sync.syncBook(bookId, localPositionMs = 30_000L, localDurationMs = 600_000L, localUpdatedAtMs = 1000L)
            assertEquals(AbsSyncOutcome.Pulled(120_500L, false), pulled)

            // Now local advances to 240s at timestamp 9000 (> remote 5000) -> Pushes 240000ms
            val pushed = sync.syncBook(bookId, localPositionMs = 240_000L, localDurationMs = 600_000L, localUpdatedAtMs = 9000L)
            assertEquals(AbsSyncOutcome.Pushed(240_000L), pushed)
            assertTrue(patchedProgressBody.orEmpty().contains("240"))

            // Same position again -> UpToDate
            val upToDate = sync.syncBook(bookId, localPositionMs = 240_000L, localDurationMs = 600_000L, localUpdatedAtMs = 9000L)
            assertEquals(AbsSyncOutcome.UpToDate, upToDate)

            // Removing the ABS server deletes bindings cleanly
            assertEquals(RemoveSourceResult.Removed, sources.removeSource(sourceId))
            assertEquals(null, db.remoteBookBindings().get(bookId))
        }
    }
}
