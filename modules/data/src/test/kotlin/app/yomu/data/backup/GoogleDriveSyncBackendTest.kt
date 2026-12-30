package app.yomu.data.backup

import android.content.Context
import android.net.Uri
import app.yomu.core.common.SecretCipher
import app.yomu.core.datastore.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GoogleDriveSyncBackendTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun testSettings(): AppSettings {
        val key = KeyGenerator.getInstance("AES").apply { init(128) }.generateKey()
        return AppSettings(context, SecretCipher("gdrive-test-${System.nanoTime()}", key))
    }

    @Test
    fun `read returns null when missing and downloads file with id and version tag`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/drive/v3").toString()
            val uploadApi = server.url("/upload/drive/v3").toString()
            val backend = GoogleDriveSyncBackend(OkHttpClient(), { "gd-tok" }, "acc-1", api, uploadApi)

            server.enqueue(MockResponse().setBody("""{"files":[]}"""))
            assertNull(backend.read())
            val listReq = server.takeRequest()
            assertEquals("Bearer gd-tok", listReq.getHeader("Authorization"))
            assertEquals("appDataFolder", listReq.requestUrl?.queryParameter("spaces"))

            val payload = """{"version":2,"books":[]}""".encodeToByteArray()
            server.enqueue(MockResponse().setBody("""{"files":[{"id":"file-99","version":"7"}]}"""))
            server.enqueue(MockResponse().setBody(payload.decodeToString()))
            val file = backend.read()!!
            assertArrayEquals(payload, file.bytes)
            assertEquals("file-99|7", file.tag)
            server.takeRequest() // list
            val dlReq = server.takeRequest()
            assertEquals("/drive/v3/files/file-99", dlReq.requestUrl?.encodedPath)
            assertEquals("media", dlReq.requestUrl?.queryParameter("alt"))
        }
    }

    @Test
    fun `write creates via multipart updates via patch and detects version conflicts`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/drive/v3").toString()
            val uploadApi = server.url("/upload/drive/v3").toString()
            val backend = GoogleDriveSyncBackend(OkHttpClient(), { "gd-tok" }, "acc-1", api, uploadApi)

            // Create when no file exists.
            server.enqueue(MockResponse().setBody("""{"files":[]}"""))
            server.enqueue(MockResponse().setBody("""{"id":"file-1","version":"1"}"""))
            backend.write("""{"v":1}""".encodeToByteArray(), null)
            server.takeRequest() // list
            val createReq = server.takeRequest()
            assertEquals("POST", createReq.method)
            assertEquals("multipart", createReq.requestUrl?.queryParameter("uploadType"))
            val createBody = createReq.body.readUtf8()
            assertTrue(createBody.contains(""""name":"${SyncManager.FILE_NAME}""""))
            assertTrue(createBody.contains(""""appDataFolder""""))
            assertTrue(createBody.contains("""{"v":1}"""))

            // Create fails with SyncConflictException if another device created the file first.
            server.enqueue(MockResponse().setBody("""{"files":[{"id":"file-1","version":"1"}]}"""))
            val createConflict = runCatching { backend.write("""{"v":1}""".encodeToByteArray(), null) }.exceptionOrNull()
            assertTrue(createConflict is SyncConflictException)
            server.takeRequest()

            // Update succeeds when version matches.
            server.enqueue(MockResponse().setBody("""{"files":[{"id":"file-1","version":"1"}]}"""))
            server.enqueue(MockResponse().setBody("""{"id":"file-1","version":"2"}"""))
            backend.write("""{"v":2}""".encodeToByteArray(), SyncFile(ByteArray(0), "file-1|1"))
            server.takeRequest() // list
            val patchReq = server.takeRequest()
            assertEquals("PATCH", patchReq.method)
            assertEquals("/upload/drive/v3/files/file-1", patchReq.requestUrl?.encodedPath)
            assertEquals("media", patchReq.requestUrl?.queryParameter("uploadType"))
            assertEquals("""{"v":2}""", patchReq.body.readUtf8())

            // Update fails with SyncConflictException when remote version advanced.
            server.enqueue(MockResponse().setBody("""{"files":[{"id":"file-1","version":"3"}]}"""))
            val updateConflict = runCatching {
                backend.write("""{"v":4}""".encodeToByteArray(), SyncFile(ByteArray(0), "file-1|2"))
            }.exceptionOrNull()
            assertTrue(updateConflict is SyncConflictException)
        }
    }

    @Test
    fun `resumable multi-chunk upload completes and rejects untrusted upload location`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/drive/v3").toString()
            val uploadApi = server.url("/upload/drive/v3").toString()
            val backend = GoogleDriveSyncBackend(
                OkHttpClient(),
                { "gd-tok" },
                "acc-1",
                api,
                uploadApi,
                simpleLimit = 4,
                chunkBytes = 4,
                allowLocalhostTransfer = true,
            )

            val payload = "0123456789".encodeToByteArray()
            server.enqueue(MockResponse().setBody("""{"files":[]}"""))
            server.enqueue(MockResponse().setResponseCode(200).addHeader("Location", server.url("/resumable/1").toString()))
            server.enqueue(MockResponse().setResponseCode(308))
            server.enqueue(MockResponse().setResponseCode(308))
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"file-2","version":"1"}"""))

            backend.write(payload, null)

            server.takeRequest() // list
            val init = server.takeRequest()
            assertEquals("POST", init.method)
            assertEquals("resumable", init.requestUrl?.queryParameter("uploadType"))
            assertEquals("10", init.getHeader("X-Upload-Content-Length"))

            val chunk1 = server.takeRequest()
            assertEquals("bytes 0-3/10", chunk1.getHeader("Content-Range"))
            assertEquals("0123", chunk1.body.readUtf8())

            val chunk2 = server.takeRequest()
            assertEquals("bytes 4-7/10", chunk2.getHeader("Content-Range"))
            assertEquals("4567", chunk2.body.readUtf8())

            val chunk3 = server.takeRequest()
            assertEquals("bytes 8-9/10", chunk3.getHeader("Content-Range"))
            assertEquals("89", chunk3.body.readUtf8())

            // Untrusted upload Location must be rejected.
            val strictBackend = GoogleDriveSyncBackend(
                OkHttpClient(),
                { "gd-tok" },
                "acc-1",
                api,
                uploadApi,
                simpleLimit = 4,
                chunkBytes = 4,
                allowLocalhostTransfer = false,
            )
            server.enqueue(MockResponse().setBody("""{"files":[]}"""))
            server.enqueue(MockResponse().setResponseCode(200).addHeader("Location", "https://evil.example/upload"))
            val err = runCatching { strictBackend.write(payload, null) }.exceptionOrNull()
            assertTrue(err is IOException)
        }
    }

    @Test
    fun `read fails closed when duplicate sync files exist in appDataFolder`() = runBlocking {
        MockWebServer().use { server ->
            val api = server.url("/drive/v3").toString()
            val backend = GoogleDriveSyncBackend(OkHttpClient(), { "gd-tok" }, "acc-1", api, api)
            server.enqueue(
                MockResponse().setBody(
                    """{"files":[{"id":"a","version":"1"},{"id":"b","version":"2"}]}""",
                ),
            )
            val err = runCatching { backend.read() }.exceptionOrNull()
            assertTrue(err is IOException)
        }
    }

    @Test
    fun `google drive oauth pkce profile 401 refresh retry revocation and backup redaction`() = runBlocking {
        MockWebServer().use { server ->
            val settings = testSettings()
            val provider = AppFolderProvider.GOOGLE_DRIVE
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                val rewritten = server.url(req.url.encodedPath).newBuilder()
                    .encodedQuery(req.url.encodedQuery)
                    .build()
                chain.proceed(req.newBuilder().url(rewritten).build())
            }.build()
            val config = AppFolderOAuthConfig(googleDrive = "gd-client-id")
            val oauth = AppFolderOAuth(settings, { client }, config)

            val authorize = oauth.start(provider).toHttpUrl()
            assertEquals("S256", authorize.queryParameter("code_challenge_method"))
            assertEquals("offline", authorize.queryParameter("access_type"))
            assertEquals("consent", authorize.queryParameter("prompt"))
            assertEquals("https://www.googleapis.com/auth/drive.appdata", authorize.queryParameter("scope"))
            val state = requireNotNull(authorize.queryParameter("state"))

            val callback = Uri.parse(provider.redirect).buildUpon()
                .appendQueryParameter("state", state)
                .appendQueryParameter("code", "gd-auth-code")
                .build()
            server.enqueue(MockResponse().setBody("""{"access_token":"gd-access-1","refresh_token":"gd-refresh-1","expires_in":3600}"""))
            oauth.finish(callback)
            assertEquals(CloudAccountState.CONNECTED, oauth.observeStatus(provider).first().state)
            server.takeRequest() // token exchange

            // Fetch Google Drive profile via about?fields=user(...).
            server.enqueue(
                MockResponse().setBody(
                    """{"user":{"displayName":"Bob Reader","emailAddress":"bob@example.org","permissionId":"perm-123"}}""",
                ),
            )
            val profile = oauth.refreshProfile(provider)!!
            assertEquals("Bob Reader", profile.displayName)
            assertEquals("bob@example.org", profile.email)
            assertEquals("perm-123", profile.accountId)
            server.takeRequest() // about

            settings.syncBackend.set(SyncManager.GOOGLE_DRIVE)
            assertTrue(SyncManager.isConfigured(settings))
            assertTrue(SyncManager.needsNetwork(SyncManager.GOOGLE_DRIVE))

            // Audit fix verification: cached token returns 401 -> invalidates cache, refreshes once, and succeeds.
            server.enqueue(MockResponse().setResponseCode(401))
            server.enqueue(MockResponse().setBody("""{"access_token":"gd-access-2","expires_in":3600}"""))
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
            oauth.backend(provider).check()
            assertEquals("Bearer gd-access-1", server.takeRequest().getHeader("Authorization"))
            assertTrue(server.takeRequest().body.readUtf8().contains("refresh_token=gd-refresh-1"))
            assertEquals("Bearer gd-access-2", server.takeRequest().getHeader("Authorization"))

            // Revoked refresh token marks REVOKED and unconfigures sync.
            server.enqueue(MockResponse().setResponseCode(401))
            server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"invalid_grant"}"""))
            val revokedErr = runCatching { oauth.backend(provider).check() }.exceptionOrNull()
            assertTrue(revokedErr is SyncHttpException)
            assertEquals(CloudAccountState.REVOKED, oauth.observeStatus(provider).first().state)
            assertFalse(SyncManager.isConfigured(settings))

            // Exported backup JSON never leaks Google Drive secrets or device state.
            val exported = settings.exportJson().toString()
            assertFalse(exported.contains("gd-refresh-1"))
            assertFalse(exported.contains("gd-access-2"))
            assertFalse(exported.contains("bob@example.org"))
            assertFalse(exported.contains("gdrive_pending_auth"))
            assertFalse(exported.contains("gdrive_revoked"))

            oauth.signOut(provider)
            val cleared = oauth.observeStatus(provider).first()
            assertEquals(CloudAccountState.SIGNED_OUT, cleared.state)
            assertNull(cleared.profile)
        }
    }
}
