package app.yomu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.FloatingNavBarDefaults
import app.yomu.data.library.ImportOutcome
import app.yomu.data.library.ImportService
import app.yomu.domain.repository.BookRepository
import app.yomu.domain.repository.StatsRepository
import app.yomu.feature.annotations.AnnotationsViewModel
import app.yomu.feature.audio.AudioPlayerViewModel
import app.yomu.feature.catalog.BrowseArgs
import app.yomu.feature.catalog.CatalogHomeViewModel
import app.yomu.feature.catalog.CatalogSmartFeedViewModel
import app.yomu.feature.catalog.DiscoverViewModel
import app.yomu.feature.catalog.ExtensionsViewModel
import app.yomu.feature.catalog.GlobalSearchViewModel
import app.yomu.feature.catalog.SearchArgs
import app.yomu.feature.catalog.SourceBrowseViewModel
import app.yomu.feature.catalog.SourceConnectionViewModel
import app.yomu.feature.catalog.TitleViewModel
import app.yomu.feature.catalog.TrackerTitleViewModel
import app.yomu.feature.catalog.UpcomingViewModel
import app.yomu.feature.dictionary.DictionariesViewModel
import app.yomu.feature.dictionary.DictionaryViewModel
import app.yomu.feature.dictionary.GlossaryViewModel
import app.yomu.feature.dictionary.ReviewViewModel
import app.yomu.feature.dictionary.WordLookupViewModel
import app.yomu.feature.dictionary.WordsViewModel
import app.yomu.feature.downloads.DownloadsViewModel
import app.yomu.feature.editor.EditorViewModel
import app.yomu.feature.library.BookDetailsViewModel
import app.yomu.feature.library.HistoryViewModel
import app.yomu.feature.library.LibraryViewModel
import app.yomu.feature.reader.DocxLayoutViewModel
import app.yomu.feature.reader.ReaderArgs
import app.yomu.feature.reader.ReaderViewModel
import app.yomu.feature.reader.ReadingStatsViewModel
import app.yomu.feature.settings.SettingsViewModel
import app.yomu.feature.translator.LanguagePacksViewModel
import app.yomu.feature.translator.TranslationViewModel
import app.yomu.profile.ProfileTrackingViewModel
import app.yomu.profile.ProfileViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.reflect.KClass

/**
 * Starts the real application (Koin graph, database, settings) and verifies DI wiring, onboarding,
 * top-level navigation, and comic reader resume/selection flows.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class AppSmokeTest {
    @get:Rule
    val compose = createAndroidComposeRule<YomuActivity>()

    @After
    fun tearDown() {
        stopKoin()
    }

    private fun awaitText(text: String, timeout: Long = 20_000) = compose.awaitText(text, timeout)

    private fun clickTab(label: String) {
        compose.onAllNodes(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).let { nodes ->
            val count = nodes.fetchSemanticsNodes().size
            nodes[count - 1].performClick()
        }
    }

    @Test
    fun firstLaunchOpensCatalogFromImportPage() {
        val settings = GlobalContext.get().get<AppSettings>()
        runBlocking { settings.onboardingDone.set(false) }
        awaitText("Welcome to Yomu")
        compose.onAllNodesWithText("Next")[0].performClick()
        awaitText("Appearance")
        compose.onAllNodesWithText("Next")[0].performClick()
        awaitText("What genres do you like?")
        compose.onAllNodesWithText("Fantasy")[0].performClick()
        compose.onAllNodesWithText("Next")[0].performClick()
        awaitText("Find a book in the catalog")
        compose.onAllNodesWithText("Find a book in the catalog")[0].performClick()
        awaitText("Internet Archive")
    }

    @Test
    fun emptyProfileCanOpenLibraryAndCatalog() {
        val settings = GlobalContext.get().get<AppSettings>()
        runBlocking { settings.onboardingDone.set(true) }
        clickTab("Activity")
        awaitText("Start reading")
        compose.onAllNodesWithText("Open library")[0].performClick()
        awaitText("Your library is empty")

        clickTab("Activity")
        compose.onAllNodesWithText("Find in catalog")[0].performClick()
        awaitText("Internet Archive")
    }

    /** Every ViewModel of every screen can be created from the real Koin graph (catches missing definitions). */
    @Test
    fun everyViewModelResolves() {
        val missing = -424242L
        val all: List<Pair<KClass<*>, ParametersDefinition?>> = listOf(
            MainViewModel::class to null,
            LibraryViewModel::class to null,
            HistoryViewModel::class to null,
            BookDetailsViewModel::class to { parametersOf(missing) },
            ReaderViewModel::class to { parametersOf(ReaderArgs(bookId = missing)) },
            ReadingStatsViewModel::class to null,
            DocxLayoutViewModel::class to { parametersOf(missing) },
            AnnotationsViewModel::class to { parametersOf(-1L) },
            DictionaryViewModel::class to null,
            WordsViewModel::class to null,
            WordLookupViewModel::class to null,
            ReviewViewModel::class to null,
            DictionariesViewModel::class to null,
            GlossaryViewModel::class to null,
            TranslationViewModel::class to null,
            LanguagePacksViewModel::class to null,
            EditorViewModel::class to { parametersOf(missing) },
            CatalogHomeViewModel::class to null,
            CatalogSmartFeedViewModel::class to null,
            DiscoverViewModel::class to null,
            SourceBrowseViewModel::class to { parametersOf(BrowseArgs(sourceId = missing)) },
            GlobalSearchViewModel::class to { parametersOf(SearchArgs()) },
            TitleViewModel::class to { parametersOf(missing) },
            TrackerTitleViewModel::class to { parametersOf(1, missing) },
            ExtensionsViewModel::class to null,
            SourceConnectionViewModel::class to null,
            UpcomingViewModel::class to null,
            DownloadsViewModel::class to null,
            SettingsViewModel::class to null,
            AudioPlayerViewModel::class to { parametersOf(missing) },
            ProfileViewModel::class to null,
            ProfileTrackingViewModel::class to null,
        )
        val koin = GlobalContext.get()
        val failures = mutableListOf<String>()
        compose.runOnUiThread {
            all.forEach { (type, params) ->
                runCatching { koin.get<Any>(type, null, params) }.onFailure { failures += "${type.simpleName}: $it" }
            }
        }
        compose.waitForIdle()
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun writeCbz(file: File, pages: Int) {
        val colors = listOf(0xFFF3E9D2, 0xFFDCE6F2, 0xFFE8DDF0, 0xFFE2F0DC)
        ZipOutputStream(file.outputStream()).use { zip ->
            repeat(pages) { i ->
                val bmp = Bitmap.createBitmap(120, 180, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.drawColor(colors[i % colors.size].toInt())
                val paint = Paint().apply { color = 0xFF222222.toInt() }
                canvas.drawRect(10f, 10f, 110f, 170f, paint)
                zip.putNextEntry(ZipEntry("page%03d.png".format(i + 1)))
                bmp.compress(Bitmap.CompressFormat.PNG, 100, zip)
                zip.closeEntry()
                bmp.recycle()
            }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun journalResumesComicAtSavedPage() {
        val koin = GlobalContext.get()
        val file = File(compose.activity.cacheDir, "Journal Resume.cbz")
        writeCbz(file, 4)
        runBlocking {
            val settings = koin.get<AppSettings>()
            settings.onboardingDone.set(true)
            settings.whatsNewSeen.set(BuildConfig.VERSION_CODE.toLong())
            val book = koin.get<ImportService>().importLocalFile(file, file.name) as ImportOutcome.Added
            koin.get<BookRepository>().saveProgress(book.bookId, app.yomu.domain.model.Locator(chapter = 2, totalProgression = 0.5f))
            val now = System.currentTimeMillis()
            koin.get<StatsRepository>().recordSession(book.bookId, now - 60_000L, 60_000L, pages = 1, chars = 0L)
        }
        compose.awaitNode(hasText("Activity") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        clickTab("Activity")
        awaitText("Journal Resume")
        compose.onNode(hasText("Journal Resume") and hasClickAction()).performClick()
        awaitText("3 / 4")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun pageGridSelectsMultipleComicPages() {
        val koin = GlobalContext.get()
        runBlocking {
            val settings = koin.get<AppSettings>()
            settings.onboardingDone.set(true)
            settings.navLabels.set(false)
            settings.commonReader.update { it.copy(autoHideMenuSeconds = 0) }
        }
        val cbz = File(compose.activity.cacheDir, "Select comic pages.cbz")
        writeCbz(cbz, 4)
        val outcome = runBlocking { koin.get<ImportService>().importLocalFile(cbz, cbz.name) }
        assertTrue("import failed: $outcome", outcome is ImportOutcome.Added)
        clickTab("Library")
        awaitText("Select comic pages")
        compose.onAllNodesWithText("Select comic pages")[0].performClick()
        awaitText("Read")
        compose.onNode(hasText("Read", substring = false) and hasClickAction()).performClick()
        awaitText("1 / 4")
        val actions = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { it.config[SemanticsActions.CustomActions] }
        actions.firstOrNull { it.label == "Show the reading controls" }?.let { action ->
            compose.runOnIdle { action.action() }
        }
        val more = hasContentDescription("More")
        compose.waitUntil(10_000) { compose.onAllNodes(more, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        val moreButton = compose.onNode(more and hasClickAction())
        val search = compose.onNode(hasContentDescription("Search in book") and hasClickAction())
        val searchBounds = search.fetchSemanticsNode().boundsInRoot
        val moreBounds = moreButton.fetchSemanticsNode().boundsInRoot
        val diameter = with(compose.density) { FloatingNavBarDefaults.pillHeight(false).roundToPx() }
        assertTrue("More should match the navigation dock", moreBounds.width == diameter.toFloat() && moreBounds.height == diameter.toFloat())
        val moreCenter = moreBounds.center.y
        assertTrue("More should share the action row", moreCenter in searchBounds.top..searchBounds.bottom)
        val percentage = compose.onNodeWithContentDescription("Go to percentage")
        percentage.performClick()
        awaitText("Go to percentage")
        compose.onNode(hasSetTextAction()).performTextInput("100")
        awaitText("Page 4 of 4")
        compose.onNode(hasText("Go") and hasClickAction()).performClick()
        awaitText("Back to page 1")
        compose.mainClock.advanceTimeBy(6_500)
        compose.settlePlatform()
        compose.onAllNodesWithText("Back to page 1").assertCountEquals(0)
        percentage.performClick()
        compose.onNodeWithContentDescription("Recent jumps").performClick()
        awaitText("Recent jumps")
        compose.onNode(hasText("Page 1") and hasClickAction()).performClick()
        compose.settlePlatform()
        moreButton.performTouchInput { click(center) }
        awaitText("Reading tools")
        awaitText("Pages")
        compose.onNode(hasText("Pages", substring = false) and hasClickAction()).performScrollTo().performClick()
        awaitText("Select pages")
        compose.onNode(hasText("Select pages", substring = false)).performClick()
        compose.onNode(hasText("2", substring = false) and hasClickAction()).performClick()
        compose.onNode(hasText("3", substring = false) and hasClickAction()).performClick()
        awaitText("Save selected (2)")
        compose.onNode(hasText("2", substring = false) and hasClickAction()).performClick()
        awaitText("Save selected (1)")
    }
}
