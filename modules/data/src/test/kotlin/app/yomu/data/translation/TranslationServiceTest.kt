package app.yomu.data.translation

import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkMonitor
import app.yomu.domain.translation.CloudConsentRequired
import app.yomu.domain.translation.ShieldTerm
import app.yomu.domain.translation.TextShield
import app.yomu.domain.translation.TranslationPrivacy
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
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
class TranslationServiceTest {
    @Test
    fun consentGuardsTextAndCacheUsesGlossaryFingerprint() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val settings = AppSettings(context)
        val consent = TranslationConsentStore(context)
        val monitor = mockk<NetworkMonitor> { every { isOnline } returns true }
        val client = OkHttpClient()
        val text = "Ann https://example.org/private"
        MockWebServer().use { server ->
            val db = YomuDatabase.build(context, inMemory = true)
            try {
                settings.libreUrl.set(server.url("/").toString())
                val service = TranslationService(settings, db, monitor, { client }, MlKitEngine(context), consent)
                val first = TextShield(listOf(ShieldTerm("Ann", "Анна")))
                val error = try {
                    service.translate(text, "en", "ru", "libre", first)
                    error("Expected consent request")
                } catch (required: CloudConsentRequired) {
                    required
                }
                assertEquals(0, server.requestCount)
                assertEquals(listOf(server.url("/translate").toString()), error.request.endpoints)
                assertFalse(error.request.redactedSample.contains("example.org"))
                service.approve(error.request, TranslationPrivacy())
                server.enqueue(MockResponse().setBody("""{"translatedText":"QZ0ZQ QZ1ZQ"}"""))
                assertEquals("Анна https://example.org/private", service.translate(text, "en", "ru", "libre", first).translated)
                val request = server.takeRequest()
                assertFalse(request.body.readUtf8().contains("example.org"))
                assertTrue(service.translate(text, "en", "ru", "libre", first).fromCache)

                val second = TextShield(listOf(ShieldTerm("Ann", "Энн")))
                server.enqueue(MockResponse().setBody("""{"translatedText":"QZ0ZQ QZ1ZQ"}"""))
                assertEquals("Энн https://example.org/private", service.translate(text, "en", "ru", "libre", second).translated)
                assertEquals(2, server.requestCount)
                service.revoke("libre")
                assertTrue(service.translate(text, "en", "ru", "libre", second).fromCache)
                assertEquals(2, server.requestCount)
            } finally {
                db.close()
            }
        }
    }
}
