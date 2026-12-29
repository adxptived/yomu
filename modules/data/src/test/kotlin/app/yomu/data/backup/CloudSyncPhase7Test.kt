package app.yomu.data.backup

import android.content.Context
import android.net.Uri
import app.yomu.core.common.SecretCipher
import app.yomu.core.datastore.AppSettings
import app.yomu.domain.backup.SyncReplicaRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CloudSyncPhase7Test {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun testSettings(): AppSettings {
        val key = KeyGenerator.getInstance("AES").apply { init(128) }.generateKey()
        return AppSettings(context, SecretCipher("phase7-test-${System.nanoTime()}", key))
    }

    @Test
    fun `pkce survives new AppFolderOAuth instance handles profile revocation and signout`() = runBlocking {
        MockWebServer().use { server ->
            val settings = testSettings()
            val provider = AppFolderProvider.DROPBOX
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                chain.proceed(req.newBuilder().url(server.url(req.url.encodedPath)).build())
            }.build()
            val config = AppFolderOAuthConfig(dropbox = "dbx-client-id")
            fun oauth() = AppFolderOAuth(settings, { client }, config)

            // Instance 1 starts sign-in; process dies before callback arrives.
            val authorizeUrl = oauth().start(provider)
            val state = authorizeUrl.substringAfter("state=").substringBefore("&")
            val callback = Uri.parse(provider.redirect).buildUpon()
                .appendQueryParameter("state", state)
                .appendQueryParameter("code", "auth-code-1")
                .build()

            // Instance 2 finishes sign-in cleanly using persisted encrypted PKCE attempt.
            val resumed = oauth()
            server.enqueue(MockResponse().setBody("""{"access_token":"tok-1","refresh_token":"ref-1","expires_in":3600}"""))
            resumed.finish(callback)
            assertEquals(1, server.requestCount)
            assertEquals(CloudAccountState.CONNECTED, resumed.observeStatus(provider).first().state)

            // Fetch Dropbox user profile.
            server.enqueue(
                MockResponse().setBody(
                    """{"account_id":"dbid:AAH4f99T","name":{"display_name":"Alice Reader"},"email":"alice@example.org"}""",
                ),
            )
            val profile = resumed.refreshProfile(provider)!!
            assertEquals("Alice Reader", profile.displayName)
            assertEquals("alice@example.org", profile.email)
            assertEquals("Alice Reader", resumed.observeStatus(provider).first().profile?.displayName)

            settings.syncBackend.set(SyncManager.DROPBOX)
            assertTrue(SyncManager.isConfigured(settings))

            // Simulating revoked refresh token on next refresh cycle: 400 invalid_grant marks REVOKED.
            server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"invalid_grant"}"""))
            val failure = runCatching { oauth().backend(provider).check() }.exceptionOrNull()
            assertTrue(failure is SyncHttpException)
            assertEquals(CloudAccountState.REVOKED, oauth().observeStatus(provider).first().state)
            assertFalse(SyncManager.isConfigured(settings))

            // Exported backup JSON never leaks tokens, pending PKCE state, profile emails, or revoked flags.
            val exported = settings.exportJson().toString()
            assertFalse(exported.contains("ref-1"))
            assertFalse(exported.contains("tok-1"))
            assertFalse(exported.contains("alice@example.org"))
            assertFalse(exported.contains("dropbox_pending_auth"))
            assertFalse(exported.contains("dropbox_revoked"))

            // Sign out clears everything cleanly.
            oauth().signOut(provider)
            val cleared = oauth().observeStatus(provider).first()
            assertEquals(CloudAccountState.SIGNED_OUT, cleared.state)
            assertNull(cleared.profile)
        }
    }

    @Test
    fun `dropbox multi-chunk upload session splits chunks finishes and surfaces conflict`() = runBlocking {
        MockWebServer().use { server ->
            val base = server.url("/2").toString()
            val backend = DropboxSyncBackend(OkHttpClient(), { "tok" }, "acc", base, base, chunkBytes = 4)

            server.enqueue(MockResponse().setBody("""{"session_id":"sess-42"}"""))
            server.enqueue(MockResponse().setResponseCode(200))
            server.enqueue(MockResponse().setResponseCode(200))
            server.enqueue(MockResponse().setResponseCode(200))

            backend.write("0123456789".encodeToByteArray(), null)

            val start = server.takeRequest()
            assertEquals("/2/files/upload_session/start", start.path)

            val chunk1 = server.takeRequest()
            assertEquals("/2/files/upload_session/append_v2", chunk1.path)
            assertEquals("0123", chunk1.body.readUtf8())
            assertTrue(chunk1.getHeader("Dropbox-API-Arg").orEmpty().contains(""""offset":0"""))

            val chunk2 = server.takeRequest()
            assertEquals("/2/files/upload_session/append_v2", chunk2.path)
            assertEquals("4567", chunk2.body.readUtf8())
            assertTrue(chunk2.getHeader("Dropbox-API-Arg").orEmpty().contains(""""offset":4"""))

            val finish = server.takeRequest()
            assertEquals("/2/files/upload_session/finish", finish.path)
            assertEquals("89", finish.body.readUtf8())
            assertTrue(finish.getHeader("Dropbox-API-Arg").orEmpty().contains(""""offset":8"""))

            // Finish returning path/conflict/ must raise SyncConflictException.
            server.enqueue(MockResponse().setBody("""{"session_id":"sess-43"}"""))
            server.enqueue(MockResponse().setResponseCode(409).setBody("""{"error_summary":"path/conflict/file"}"""))
            val conflict = runCatching { backend.write("abcdef".encodeToByteArray(), null) }.exceptionOrNull()
            assertTrue(conflict is SyncConflictException)
        }
    }

    @Test
    fun `onedrive multi-chunk upload session and download complete end to end`() = runBlocking {
        MockWebServer().use { server ->
            val graph = server.url("/v1.0").toString()
            val uploadPath = "/upload/session-1"
            val downloadPath = "/download/item-1"
            val backend = OneDriveSyncBackend(
                OkHttpClient(),
                { "od-tok" },
                "acc",
                graph,
                simpleLimit = 4,
                chunkBytes = 4,
                allowLocalhostTransfer = true,
            )

            val payload = "HelloChunkedSync".encodeToByteArray()
            server.enqueue(MockResponse().setBody("""{"uploadUrl":"${server.url(uploadPath)}"}"""))
            server.enqueue(MockResponse().setResponseCode(202))
            server.enqueue(MockResponse().setResponseCode(202))
            server.enqueue(MockResponse().setResponseCode(202))
            server.enqueue(MockResponse().setResponseCode(200))

            backend.write(payload, SyncFile("old".encodeToByteArray(), "etag-old"))

            val createReq = server.takeRequest()
            assertEquals("/v1.0/me/drive/special/approot:/yomu-sync.json:/createUploadSession", createReq.path)
            assertEquals("etag-old", createReq.getHeader("If-Match"))

            val ranges = (0 until 4).map { server.takeRequest() }
            assertEquals("bytes 0-3/16", ranges[0].getHeader("Content-Range"))
            assertEquals("bytes 12-15/16", ranges[3].getHeader("Content-Range"))

            server.enqueue(
                MockResponse().setBody(
                    """{"eTag":"etag-new","@microsoft.graph.downloadUrl":"${server.url(downloadPath)}"}""",
                ),
            )
            server.enqueue(MockResponse().setBody("HelloChunkedSync"))

            val readBack = backend.read()
            assertNotNull(readBack)
            assertEquals("etag-new", readBack?.tag)
            assertArrayEquals(payload, readBack?.bytes)
        }
    }

    @Test
    fun `replica store overwrites cleanly using AtomicPublish`() {
        File(context.filesDir, "replicas").deleteRecursively()
        val store = SyncReplicaStore(context, deviceId = "device-win-test")
        store.write(listOf(SyncReplicaRecord("k1", "v1", 10L, "device-win-test")))
        assertEquals("v1", store.read().records.single().value)

        // Overwrite existing file: must succeed cleanly even on Windows.
        store.write(
            listOf(
                SyncReplicaRecord("k1", "v2", 20L, "device-win-test"),
                SyncReplicaRecord("k2", "v3", 25L, "device-win-test"),
            ),
        )
        val records = store.read().records.associateBy { it.key }
        assertEquals("v2", records["k1"]?.value)
        assertEquals("v3", records["k2"]?.value)
    }
}
