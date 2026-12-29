package app.yomu.data.backup

import android.content.Context
import android.net.Uri
import app.yomu.core.common.SecretCipher
import app.yomu.core.datastore.AppSettings
import javax.crypto.KeyGenerator
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppFolderOAuthTest {
    @Test
    fun `callback is single-use and refresh rotation survives a new OAuth instance`() = runBlocking {
        MockWebServer().use { server ->
            val key = KeyGenerator.getInstance("AES").apply { init(128) }.generateKey()
            val context: Context = RuntimeEnvironment.getApplication()
            val settings = AppSettings(context, SecretCipher("app-folder-test", key))
            val provider = AppFolderProvider.ONEDRIVE
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                chain.proceed(request.newBuilder().url(server.url(request.url.encodedPath)).build())
            }.build()
            val config = AppFolderOAuthConfig(oneDrive = "test-client-id")
            fun oauth() = AppFolderOAuth(settings, { client }, config)
            val signIn = oauth()
            val authorize = signIn.start(provider).toHttpUrl()
            val state = requireNotNull(authorize.queryParameter("state"))
            assertEquals("S256", authorize.queryParameter("code_challenge_method"))
            val callback = Uri.parse(provider.redirect).buildUpon()
                .appendQueryParameter("state", state).appendQueryParameter("code", "test-code").build()
            val incorrect = Uri.parse(provider.redirect).buildUpon()
                .appendQueryParameter("state", "wrong").appendQueryParameter("code", "test-code").build()
            assertTrue(runCatching { signIn.finish(incorrect) }.isFailure)
            assertEquals(0, server.requestCount)

            server.enqueue(MockResponse().setBody("""{"access_token":"access-1","refresh_token":"refresh-1"}"""))
            signIn.finish(callback)
            val exchange = server.takeRequest().body.readUtf8()
            assertTrue(exchange.contains("code_verifier="))
            assertTrue(exchange.contains("grant_type=authorization_code"))
            assertTrue(runCatching { signIn.finish(callback) }.isFailure)
            assertEquals(1, server.requestCount)

            server.enqueue(MockResponse().setBody("""{"access_token":"access-2","refresh_token":"refresh-2"}"""))
            server.enqueue(MockResponse().setResponseCode(200))
            oauth().backend(provider).check()
            assertTrue(server.takeRequest().body.readUtf8().contains("refresh_token=refresh-1"))
            assertEquals("Bearer access-2", server.takeRequest().getHeader("Authorization"))

            server.enqueue(MockResponse().setBody("""{"access_token":"access-3"}"""))
            server.enqueue(MockResponse().setResponseCode(200))
            oauth().backend(provider).check()
            assertTrue(server.takeRequest().body.readUtf8().contains("refresh_token=refresh-2"))
            assertEquals("Bearer access-3", server.takeRequest().getHeader("Authorization"))
            assertFalse(settings.exportJson().toString().contains("refresh-2"))
        }
    }
}
