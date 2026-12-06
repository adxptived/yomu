package app.yomu.data.translation

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.yomu.core.common.SecretCipher
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkMonitor
import app.yomu.domain.translation.CloudConsentRequired
import app.yomu.domain.translation.ShieldTerm
import app.yomu.domain.translation.TextShield
import app.yomu.domain.translation.TranslationException
import app.yomu.domain.translation.TranslationPrivacy
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnlineTranslationEndpointsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var scope: CoroutineScope
    private lateinit var settings: AppSettings
    private lateinit var consent: TranslationConsentStore
    private lateinit var db: YomuDatabase
    private val monitor = mockk<NetworkMonitor> { every { isOnline } returns true }
    private val client = OkHttpClient()

    @Before
    fun setUp() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val storeFile = File(temp.root, "settings.preferences_pb")
        val key = KeyGenerator.getInstance("AES").apply { init(128) }.generateKey()
        settings = AppSettings(PreferenceDataStoreFactory.create(scope = scope) { storeFile }, SecretCipher("test-endpoints", key))
        consent = TranslationConsentStore(context)
        listOf("google", "deepl", "libre", "llm").forEach(consent::revoke)
        db = YomuDatabase.build(context, inMemory = true)
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
    }

    @Test
    fun googleFreeEndpointRequiresConsentAndAppliesShield() = runBlocking {
        MockWebServer().use { server ->
            val service = TranslationService(
                settings, db, monitor, { client }, MlKitEngine(context), consent,
                googleBaseUrl = server.url("/").toString(),
            )
            val shield = TextShield(listOf(ShieldTerm("Ren", "Рен")))
            val req = try {
                service.translate("Ren visits https://secret.test", "en", "ru", "google", shield)
                error("Expected consent request")
            } catch (e: CloudConsentRequired) {
                e.request
            }
            assertEquals(listOf(server.url("/translate_a/single").toString()), req.endpoints)
            assertEquals(0, server.requestCount)
            service.approve(req, TranslationPrivacy())

            server.enqueue(MockResponse().setBody("""[[["QZ0ZQ посещает QZ1ZQ","QZ0ZQ visits QZ1ZQ",null,null,1]],null,"en"]"""))
            val result = service.translate("Ren visits https://secret.test", "en", "ru", "google", shield)
            assertEquals("Рен посещает https://secret.test", result.translated)
            val sent = server.takeRequest()
            assertTrue(sent.path!!.startsWith("/translate_a/single"))
            val body = sent.body.readUtf8()
            assertFalse(body.contains("secret.test"))
            assertFalse(body.contains("Ren"))
        }
    }

    @Test
    fun deeplFreeAndProEndpointsInvalidateConsentWhenKeyChanges() = runBlocking {
        MockWebServer().use { freeServer ->
            MockWebServer().use { proServer ->
                val service = TranslationService(
                    settings, db, monitor, { client }, MlKitEngine(context), consent,
                    deeplFreeBaseUrl = freeServer.url("/").toString(),
                    deeplProBaseUrl = proServer.url("/").toString(),
                )
                settings.deeplKey.set("demo-key:fx")
                val freeConsent = try {
                    service.translate("Hello world", "en", "ru", "deepl")
                    error("Expected DeepL Free consent")
                } catch (e: CloudConsentRequired) {
                    e.request
                }
                assertEquals(listOf(freeServer.url("/v2/translate").toString()), freeConsent.endpoints)
                service.approve(freeConsent, TranslationPrivacy())

                freeServer.enqueue(MockResponse().setBody("""{"translations":[{"text":"Привет мир"}]}"""))
                assertEquals("Привет мир", service.translate("Hello world", "en", "ru", "deepl").translated)
                assertEquals(1, freeServer.requestCount)

                // Switching from :fx key to Pro key changes the destination endpoint and requires fresh consent.
                settings.deeplKey.set("demo-pro-key")
                val proConsent = try {
                    service.translate("Different sentence", "en", "ru", "deepl")
                    error("Expected DeepL Pro consent after endpoint change")
                } catch (e: CloudConsentRequired) {
                    e.request
                }
                assertEquals(listOf(proServer.url("/v2/translate").toString()), proConsent.endpoints)
                assertEquals(0, proServer.requestCount)
                service.approve(proConsent, TranslationPrivacy())

                proServer.enqueue(MockResponse().setBody("""{"translations":[{"text":"Другое предложение"}]}"""))
                assertEquals("Другое предложение", service.translate("Different sentence", "en", "ru", "deepl").translated)
                assertEquals(1, proServer.requestCount)
            }
        }
    }

    @Test
    fun llmEndpointRequiresConsentAndRevokeRequiresFreshApprovalOnUncachedText() = runBlocking {
        MockWebServer().use { server ->
            settings.llmUrl.set(server.url("/v1").toString())
            settings.llmModel.set("test-model")
            val service = TranslationService(settings, db, monitor, { client }, MlKitEngine(context), consent)
            val consentReq = try {
                service.translate("Good morning", "en", "ru", "llm")
                error("Expected LLM consent")
            } catch (e: CloudConsentRequired) {
                e.request
            }
            assertEquals(listOf(server.url("/v1/chat/completions").toString()), consentReq.endpoints)
            service.approve(consentReq, TranslationPrivacy())
            server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"Доброе утро"}}]}"""))
            assertEquals("Доброе утро", service.translate("Good morning", "en", "ru", "llm").translated)

            service.revoke("llm")
            val next = try {
                service.translate("Uncached phrase", "en", "ru", "llm")
                error("Expected consent after revoke")
            } catch (e: CloudConsentRequired) {
                e
            }
            assertEquals("llm", next.request.providerId)
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun redirectsAreBlockedAndNeverFollowedByGuardedClient() = runBlocking {
        MockWebServer().use { primary ->
            MockWebServer().use { redirectTarget ->
                val service = TranslationService(settings, db, monitor, { client }, MlKitEngine(context), consent)
                settings.libreUrl.set(primary.url("/").toString())
                val req = runCatching { service.translate("Text", "en", "ru", "libre") }.exceptionOrNull() as CloudConsentRequired
                service.approve(req.request, TranslationPrivacy())

                for (code in listOf(301, 302, 307, 308)) {
                    repeat(3) {
                        primary.enqueue(MockResponse().setResponseCode(code).addHeader("Location", redirectTarget.url("/leak").toString()).setBody(""))
                    }
                    val failure = runCatching {
                        service.translate("Redirect $code", "en", "ru", "libre")
                    }.exceptionOrNull() as TranslationException
                    assertEquals(TranslationException.Kind.SERVER, failure.kind)
                    assertEquals(0, redirectTarget.requestCount)
                }
            }
        }
    }

    @Test
    fun endpointChangeInvalidatesConsentAndInvalidUrlsAreRejected() = runBlocking {
        MockWebServer().use { serverA ->
            MockWebServer().use { serverB ->
                val service = TranslationService(settings, db, monitor, { client }, MlKitEngine(context), consent)
                settings.libreUrl.set(serverA.url("/").toString())
                val req = runCatching { service.translate("Alpha", "en", "ru", "libre") }.exceptionOrNull() as CloudConsentRequired
                service.approve(req.request, TranslationPrivacy())

                settings.libreUrl.set(serverB.url("/").toString())
                val changed = runCatching { service.translate("Beta", "en", "ru", "libre") }.exceptionOrNull()
                assertTrue(changed is CloudConsentRequired)
                assertEquals(0, serverB.requestCount)

                settings.libreUrl.set("https://user:pass@example.com")
                val credErr = runCatching { service.translate("Gamma", "en", "ru", "libre") }.exceptionOrNull() as TranslationException
                assertEquals(TranslationException.Kind.NOT_CONFIGURED, credErr.kind)

                settings.libreUrl.set("http://example.com")
                val httpErr = runCatching { service.translate("Delta", "en", "ru", "libre") }.exceptionOrNull() as TranslationException
                assertEquals(TranslationException.Kind.NOT_CONFIGURED, httpErr.kind)
            }
        }
    }
}
