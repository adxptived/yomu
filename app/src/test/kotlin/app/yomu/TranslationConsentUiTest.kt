package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.yomu.core.database.BookEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.SettingsJson
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.glossary.GlossaryRepository
import app.yomu.domain.glossary.GlossaryEntry
import app.yomu.domain.glossary.GlossaryKind
import app.yomu.domain.model.BookReaderSettings
import app.yomu.domain.translation.CloudConsentRequest
import app.yomu.domain.translation.TranslationPrivacy
import app.yomu.feature.dictionary.GlossaryContent
import app.yomu.feature.dictionary.GlossaryViewModel
import app.yomu.feature.translator.CloudTranslationConsentDialog
import app.yomu.feature.translator.Languages
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class TranslationConsentUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun cloudConsentDialogDisplaysEndpointsUpdatesSampleAndInvokesCallbacks() {
        var approved: TranslationPrivacy? = null
        var dismissed = false
        val defaultPrivacy = TranslationPrivacy(redactLinks = true, redactNumbers = false)
        val noLinkPrivacy = TranslationPrivacy(redactLinks = false, redactNumbers = false)
        val request = CloudConsentRequest(
            providerId = "libre",
            providerLabel = "LibreTranslate",
            endpoints = listOf("https://translate.example/translate"),
            sourceLang = "en",
            targetLang = "ru",
            segmentCount = 2,
            characterCount = 42,
            redactedSample = "Read QZ0ZQ",
            alternativeSamples = mapOf(
                defaultPrivacy to "Read QZ0ZQ",
                noLinkPrivacy to "Read https://secret.example/x",
            ),
        )
        compose.setContent {
            YomuTheme {
                CloudTranslationConsentDialog(
                    request = request,
                    onApprove = { approved = it },
                    onDismiss = { dismissed = true },
                )
            }
        }
        compose.onNodeWithText("Allow cloud translation?").assertIsDisplayed()
        compose.onNodeWithText("LibreTranslate", substring = true).assertIsDisplayed()
        compose.onNodeWithText("https://translate.example/translate", substring = true).assertIsDisplayed()
        val pairDetails = "${Languages.name("en")} → ${Languages.name("ru")} · 2 segments · 42 characters"
        compose.onNodeWithText(pairDetails, substring = true).assertIsDisplayed()
        compose.onNodeWithText("Read QZ0ZQ", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Hide links and email addresses").performClick()
        compose.onNodeWithText("Read https://secret.example/x", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Allow and translate").performClick()
        assertEquals(noLinkPrivacy, approved)

        compose.onNodeWithText("Do not send").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun glossaryUiShowsTranslationsFiltersHonorificsAndTogglesPerBookSetting() {
        val koin = GlobalContext.get()
        val db = koin.get<YomuDatabase>()
        val glossary = koin.get<GlossaryRepository>()
        var bookId = 0L
        runBlocking {
            bookId = db.books().insert(
                BookEntity(
                    title = "Kaguya Chronicle",
                    sortTitle = "kaguya chronicle",
                    authorsText = "Author",
                    seriesName = null,
                    seriesId = null,
                    seriesIndex = null,
                    language = "ja",
                    description = null,
                    publisher = null,
                    format = "EPUB",
                    uri = "file:///kaguya.epub",
                    isLinked = false,
                    fileSize = 10,
                    fileHash = null,
                    coverPath = null,
                    status = "READING",
                    isManga = false,
                    addedAt = 1L,
                    lastReadAt = null,
                    progress = 0f,
                    readerSettingsJson = null,
                ),
            )
            glossary.save(GlossaryEntry(bookId = bookId, term = "Kaguya", translation = "Кагуя", kind = GlossaryKind.CHARACTER))
            glossary.save(GlossaryEntry(bookId = bookId, term = "-san", translation = "-сан", kind = GlossaryKind.HONORIFIC))
        }

        compose.setContent {
            YomuTheme {
                GlossaryContent(viewModel = koinViewModel<GlossaryViewModel>(), onOpenBook = { _, _, _ -> })
            }
        }
        compose.awaitText("→ Кагуя")
        compose.awaitText("→ -сан")

        compose.onAllNodes(hasText("Honorific suffix") and hasClickAction())[0].performClick()
        compose.awaitCondition {
            compose.onAllNodes(hasText("→ Кагуя")).fetchSemanticsNodes().isEmpty()
        }

        compose.onNode(hasContentDescription("Filter by book") and hasClickAction()).performClick()
        compose.awaitText("Kaguya Chronicle")
        compose.onNodeWithText("Kaguya Chronicle").performClick()
        compose.awaitText("Keep Japanese honorifics")
        compose.onNodeWithText("Keep Japanese honorifics").performClick()

        compose.awaitCondition {
            runBlocking {
                val json = db.books().get(bookId)?.readerSettingsJson ?: return@runBlocking false
                SettingsJson.decodeFromString(BookReaderSettings.serializer(), json).retainHonorifics
            }
        }
    }
}
