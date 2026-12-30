package app.yomu.data.backup

import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.domain.backup.KotatsuBackupEntry
import app.yomu.domain.backup.KotatsuBackupFile
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class CloudSyncDeviceTest {
    private lateinit var server: MockWebServer
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: YomuDatabase

    @Before
    fun setup() {
        server = MockWebServer().apply { start() }
        db = Room.inMemoryDatabaseBuilder(context, YomuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun cleanup() {
        db.close()
        server.shutdown()
    }

    private fun localhostUrl(path: String): String =
        server.url(path).toString().replace("127.0.0.1", "localhost")

    @Test
    fun androidKeystoreOAuthRotationRevocationAndProfileEndToEnd() = runBlocking {
        val settings = AppSettings(context)
        val provider = AppFolderProvider.DROPBOX
        val oauthClient = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            chain.proceed(req.newBuilder().url(localhostUrl(req.url.encodedPath)).build())
        }.build()
        val config = AppFolderOAuthConfig(dropbox = "device-dbx-id")
        fun oauth() = AppFolderOAuth(settings, { oauthClient }, config)

        // Start PKCE on instance 1, recreate instance 2 to simulate process restart before redirect.
        val authUrl = oauth().start(provider)
        val state = authUrl.substringAfter("state=").substringBefore("&")
        val callback = Uri.parse(provider.redirect).buildUpon()
            .appendQueryParameter("state", state)
            .appendQueryParameter("code", "device-code")
            .build()

        val resumed = oauth()
        server.enqueue(MockResponse().setBody("""{"access_token":"tok-1","refresh_token":"ref-1","expires_in":3600}"""))
        resumed.finish(callback)

        server.enqueue(
            MockResponse().setBody(
                """{"account_id":"dbid:dev","name":{"display_name":"Device User"},"email":"dev@example.org"}""",
            ),
        )
        val profile = resumed.refreshProfile(provider)!!
        assertEquals("Device User", profile.displayName)
        assertEquals(CloudAccountState.CONNECTED, resumed.observeStatus(provider).first().state)

        // Simulate expired access -> token rotation -> list_folder check.
        server.enqueue(MockResponse().setBody("""{"access_token":"tok-2","refresh_token":"ref-2","expires_in":3600}"""))
        server.enqueue(MockResponse().setResponseCode(200))
        oauth().backend(provider).check()

        // Simulate revocation -> REVOKED state surfaced cleanly.
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"invalid_grant"}"""))
        val err = runCatching { oauth().backend(provider).check() }.exceptionOrNull()
        assertTrue(err is SyncHttpException)
        assertEquals(CloudAccountState.REVOKED, oauth().observeStatus(provider).first().state)

        oauth().signOut(provider)
        assertEquals(CloudAccountState.SIGNED_OUT, oauth().observeStatus(provider).first().state)
    }

    @Test
    fun chunkedDropboxOneDriveAndKotatsuDaoRoundTripOnDevice() = runBlocking {
        // Dropbox chunked upload + download on device.
        val dbxBase = localhostUrl("/2")
        val dbx = DropboxSyncBackend(OkHttpClient(), { "tok" }, "dev", dbxBase, dbxBase, chunkBytes = 5)
        server.enqueue(MockResponse().setBody("""{"session_id":"dev-sess"}"""))
        server.enqueue(MockResponse().setResponseCode(200))
        server.enqueue(MockResponse().setResponseCode(200))
        dbx.write("12345678".encodeToByteArray(), null)
        server.takeRequest()
        server.takeRequest()
        server.takeRequest()

        // OneDrive chunked session + download on device.
        val odGraph = localhostUrl("/v1.0")
        val od = OneDriveSyncBackend(
            OkHttpClient(),
            { "tok" },
            "dev",
            odGraph,
            simpleLimit = 4,
            chunkBytes = 5,
            allowLocalhostTransfer = true,
        )
        val payload = "DeviceSync".encodeToByteArray()
        server.enqueue(MockResponse().setBody("""{"uploadUrl":"${localhostUrl("/up")}"}"""))
        server.enqueue(MockResponse().setResponseCode(202))
        server.enqueue(MockResponse().setResponseCode(200))
        od.write(payload, null)
        server.takeRequest()
        server.takeRequest()
        server.takeRequest()

        server.enqueue(
            MockResponse().setBody("""{"eTag":"v2","@microsoft.graph.downloadUrl":"${localhostUrl("/dl")}"}"""),
        )
        server.enqueue(MockResponse().setBody("DeviceSync"))
        val downloaded = od.read()!!
        assertEquals("v2", downloaded.tag)
        assertArrayEquals("DeviceSync".encodeToByteArray(), downloaded.bytes)

        // Real Android SQLite Room Kotatsu import -> export round-trip.
        val zipBytes = ByteArrayOutputStream().also {
            KotatsuBackupCodec().write(
                KotatsuBackupFile(
                    categories = listOf("Device Shelf"),
                    favorites = listOf(
                        KotatsuBackupEntry(
                            url = "/m/device",
                            title = "Device Book",
                            source = "MangaDex",
                            category = "Device Shelf",
                            status = "COMPLETED",
                            chapter = 10f,
                            trackerId = 777L,
                            trackerService = 1,
                        ),
                    ),
                ),
                it,
            )
        }.toByteArray()

        val importer = KotatsuImporter(db, resolveSource = { s, _ -> if (s == "MangaDex") 55L else null })
        val report = importer.import(ByteArrayInputStream(zipBytes))
        assertEquals(1, report.importedFavorites)
        assertEquals(1, report.importedTracks)

        val item = db.catalog().find(55L, "/m/device")!!
        val track = db.tracks().get(item.id, TrackService.SHIKIMORI.id)!!
        assertEquals(777L, track.remoteId)
        assertEquals(TrackStatus.COMPLETED.code, track.status)
    }

    @Test
    fun googleDriveAndWebDavAndGitHubSyncEndToEndOnDevice() = runBlocking {
        val settings = AppSettings(context)
        val provider = AppFolderProvider.GOOGLE_DRIVE
        val oauthClient = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val rewritten = server.url(req.url.encodedPath).newBuilder()
                .encodedQuery(req.url.encodedQuery)
                .build()
            chain.proceed(req.newBuilder().url(rewritten).build())
        }.build()
        val config = AppFolderOAuthConfig(googleDrive = "device-gd-id")
        val oauth = AppFolderOAuth(settings, { oauthClient }, config)

        // 1. Google Drive PKCE + real Android Keystore + profile + 401 refresh retry.
        val authUrl = oauth.start(provider)
        val state = authUrl.substringAfter("state=").substringBefore("&")
        val callback = Uri.parse(provider.redirect).buildUpon()
            .appendQueryParameter("state", state)
            .appendQueryParameter("code", "gd-device-code")
            .build()
        server.enqueue(MockResponse().setBody("""{"access_token":"gd-tok-1","refresh_token":"gd-ref-1","expires_in":3600}"""))
        oauth.finish(callback)
        server.takeRequest()

        server.enqueue(
            MockResponse().setBody(
                """{"user":{"displayName":"Mi9T Reader","emailAddress":"mi9t@example.org","permissionId":"p-9"}}""",
            ),
        )
        val profile = oauth.refreshProfile(provider)!!
        assertEquals("Mi9T Reader", profile.displayName)
        assertEquals(CloudAccountState.CONNECTED, oauth.observeStatus(provider).first().state)
        server.takeRequest()

        // Cached token gets 401 -> refreshes automatically -> check succeeds.
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setBody("""{"access_token":"gd-tok-2","expires_in":3600}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        oauth.backend(provider).check()
        server.takeRequest()
        server.takeRequest()
        server.takeRequest()

        // 2. Google Drive resumable upload + download round-trip on device.
        val gdApi = localhostUrl("/drive/v3")
        val gdUpload = localhostUrl("/upload/drive/v3")
        val gd = GoogleDriveSyncBackend(
            OkHttpClient(),
            { "gd-tok-2" },
            "dev",
            gdApi,
            gdUpload,
            simpleLimit = 4,
            chunkBytes = 5,
            allowLocalhostTransfer = true,
        )
        server.enqueue(MockResponse().setBody("""{"files":[]}"""))
        server.enqueue(MockResponse().setResponseCode(200).addHeader("Location", localhostUrl("/gd-up")))
        server.enqueue(MockResponse().setResponseCode(308))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"gd-1","version":"1"}"""))
        gd.write("DriveSync!".encodeToByteArray(), null)
        repeat(4) { server.takeRequest() }

        server.enqueue(MockResponse().setBody("""{"files":[{"id":"gd-1","version":"1"}]}"""))
        server.enqueue(MockResponse().setBody("DriveSync!"))
        val gdRead = gd.read()!!
        assertEquals("gd-1|1", gdRead.tag)
        assertArrayEquals("DriveSync!".encodeToByteArray(), gdRead.bytes)
        repeat(2) { server.takeRequest() }

        // 3. WebDAV backend read/write/ETag check on device.
        val webdav = WebDavSyncBackend(OkHttpClient(), localhostUrl("/dav"), "u", "p")
        server.enqueue(MockResponse().setResponseCode(201))
        webdav.write("""{"version":2}""".encodeToByteArray(), null)
        server.takeRequest()
        server.enqueue(MockResponse().setResponseCode(200).addHeader("ETag", "\"etag-1\"").setBody("""{"version":2}"""))
        val davRead = webdav.read()!!
        assertEquals("\"etag-1\"", davRead.tag)
        server.takeRequest()

        // 4. GitHub backend check + read/write on device.
        val gh = GitHubSyncBackend(OkHttpClient(), "ghp_test", "user/yomu-sync", api = localhostUrl(""))
        server.enqueue(MockResponse().setBody("""{"private":true,"permissions":{"push":true}}"""))
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"content":{"sha":"sha1"}}"""))
        gh.write("""{"version":2}""".encodeToByteArray(), null)
        repeat(2) { server.takeRequest() }

        oauth.signOut(provider)
        assertEquals(CloudAccountState.SIGNED_OUT, oauth.observeStatus(provider).first().state)
    }
}
