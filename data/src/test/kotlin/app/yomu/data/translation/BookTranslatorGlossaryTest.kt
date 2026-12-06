package app.yomu.data.translation

import android.content.Context
import android.content.ContextWrapper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SettingsJson
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.book.Containers
import app.yomu.data.book.EpubBuilder
import app.yomu.data.book.EpubMeta
import app.yomu.data.book.EpubParser
import app.yomu.data.glossary.GlossaryRepository
import app.yomu.data.library.BookFiles
import app.yomu.data.library.CoverStore
import app.yomu.data.library.ImportOutcome
import app.yomu.data.library.ImportService
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.domain.glossary.GlossaryEntry
import app.yomu.domain.glossary.GlossaryKind
import app.yomu.domain.model.BookReaderSettings
import app.yomu.domain.translation.CloudConsentRequired
import app.yomu.domain.translation.TranslationMode
import app.yomu.domain.translation.TranslationPrivacy
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.jsoup.Jsoup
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BookTranslatorGlossaryTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var appContext: Context
    private lateinit var scope: CoroutineScope
    private lateinit var settings: AppSettings
    private lateinit var consent: TranslationConsentStore
    private lateinit var db: YomuDatabase

    @Before
    fun setUp() {
        val base = RuntimeEnvironment.getApplication()
        val filesRoot = File(temp.root, "files").apply { mkdirs() }
        val cacheRoot = File(temp.root, "cache").apply { mkdirs() }
        appContext = object : ContextWrapper(base) {
            override fun getFilesDir(): File = filesRoot
            override fun getCacheDir(): File = cacheRoot
            override fun getApplicationContext(): Context = base
        }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        settings = AppSettings(PreferenceDataStoreFactory.create(scope = scope) { File(temp.root, "settings.preferences_pb") })
        consent = TranslationConsentStore(base)
        consent.revoke("libre")
        db = YomuDatabase.build(appContext, inMemory = true)
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
    }

    @Test
    fun bookTranslationAppliesBookOverGlobalGlossaryHonorificsAndPropagatesConsent() = runBlocking {
        val monitor = mockk<NetworkMonitor> { every { isOnline } returns true }
        val covers = CoverStore(appContext)
        val books = BookRepositoryImpl(appContext, db, covers)
        val importer = ImportService(appContext, books, settings, covers)
        val glossary = GlossaryRepository(db)
        val sentPayloads = mutableListOf<String>()

        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val q = JSONObject(request.body.readUtf8()).getString("q")
                    sentPayloads += q
                    return MockResponse().setBody(JSONObject().put("translatedText", "RU:$q").toString())
                }
            }
            settings.translationMode.set(TranslationMode.ONLINE_ONLY)
            settings.onlineEngine.set("libre")
            settings.libreUrl.set(server.url("/").toString())

            val service = TranslationService(settings, db, monitor, { OkHttpClient() }, MlKitEngine(appContext), consent)
            val translator = BookTranslator(appContext, books, service, importer, glossary)

            val epubFile = File(temp.root, "novel.epub")
            EpubBuilder(EpubMeta(title = "Chronicles", authors = listOf("Author"), language = "en")).apply {
                addChapter("Chapter 1", "<p>Ren enters Sanctum at https://private.invalid/notes</p>")
            }.writeTo(epubFile)
            val imported = importer.importLocalFile(epubFile, "novel.epub") as ImportOutcome.Added
            val bookId = imported.bookId

            glossary.save(GlossaryEntry(term = "Sanctum", translation = "Храм-глоб"))
            glossary.save(GlossaryEntry(bookId = bookId, term = "Sanctum", translation = "Святилище-кн"))
            glossary.save(GlossaryEntry(term = "Ren", translation = "Рен", kind = GlossaryKind.CHARACTER))
            books.saveReaderSettings(bookId, SettingsJson.encodeToString(BookReaderSettings.serializer(), BookReaderSettings(retainHonorifics = true)))

            val consentRequired = try {
                translator.preflightConsent(bookId, "ru", "libre")
                error("Expected preflight consent request")
            } catch (required: CloudConsentRequired) {
                required
            }
            assertEquals(0, server.requestCount)
            assertFalse(consentRequired.request.redactedSample.contains("Sanctum"))
            assertFalse(consentRequired.request.redactedSample.contains("private.invalid"))

            service.approve(consentRequired.request, TranslationPrivacy())
            val outcome = translator.translate(bookId, "ru", bilingual = false, engineId = "libre") {}
            assertTrue(outcome is ImportOutcome.Added)
            val translatedBook = books.getBook((outcome as ImportOutcome.Added).bookId)!!
            assertTrue(sentPayloads.isNotEmpty())
            assertTrue(sentPayloads.none { it.contains("Sanctum") || it.contains("private.invalid") })

            Containers.open(appContext, BookFiles.readingUri(appContext, translatedBook), BookFiles.readingFormat(translatedBook)).use { c ->
                val pkg = EpubParser.parse(c)
                val html = c.read(pkg.spine.first().path)!!.decodeToString()
                val text = Jsoup.parse(html).text()
                assertTrue(text.contains("Святилище-кн"))
                assertTrue(text.contains("Рен"))
                assertTrue(text.contains("https://private.invalid/notes"))
            }

            consent.revoke("libre")
            val doc = Jsoup.parse("<p>Uncached sentence with Ren</p>")
            val propagated = runCatching {
                translator.translateDocument(doc, "ru", bilingual = false, engineId = "libre", shield = translator.shieldForBook(bookId))
            }.exceptionOrNull()
            assertTrue(propagated is CloudConsentRequired)
        }
    }
}
