package app.yomu

import androidx.core.view.descendants

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.activity.ComponentDialog
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import app.yomu.data.source.BrokenReason
import app.yomu.data.source.ContentWarning
import app.yomu.data.source.ExtensionFormat
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.ExtensionStatus
import app.yomu.data.source.InstalledExtension
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import app.yomu.data.book.EpubBuilder
import app.yomu.data.book.EpubMeta
import app.yomu.data.library.ImportOutcome
import app.yomu.data.library.ImportService
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SettingsJson
import app.yomu.core.ui.components.FloatingNavBarDefaults
import app.yomu.domain.model.BookReaderSettings
import app.yomu.domain.model.TextReaderSettings
import app.yomu.domain.repository.BookRepository
import app.yomu.domain.repository.StatsRepository
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.koin.core.context.GlobalContext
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
import app.yomu.profile.ProfileTrackingViewModel
import app.yomu.profile.ProfileViewModel
import app.yomu.feature.translator.LanguagePacksViewModel
import app.yomu.feature.translator.TranslationViewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import java.io.File
import kotlin.reflect.KClass
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import androidx.compose.runtime.snapshots.Snapshot

/**
 * Starts the real application (Koin graph, database, settings) and walks through onboarding and the top level
 * screens. Catches crashes on startup and missing dependency definitions; screenshots go to build/outputs/roborazzi.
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

    private fun awaitWebBridge(name: String): Any {
        fun attachedBridge() = compose.runOnIdle {
            (compose.activity.window.decorView as android.view.ViewGroup).descendants.filterIsInstance<android.webkit.WebView>()
                .mapNotNull { org.robolectric.Shadows.shadowOf(it).getJavascriptInterface(name) }
                .singleOrNull()
        }
        compose.waitUntil(10_000) { attachedBridge() != null }
        return checkNotNull(attachedBridge())
    }

    private fun awaitText(text: String, timeout: Long = 20_000) = compose.awaitText(text, timeout)

    /** Item of the bottom navigation bar (the screens themselves may contain the same words). */
    private fun clickTab(label: String) {
        compose.onAllNodes(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).let { nodes ->
            val count = nodes.fetchSemanticsNodes().size
            nodes[count - 1].performClick()
        }
    }

    /** Runs the platform animations too (the ripples of the navigation bar are RippleDrawables on the main looper). */
    private fun settle() {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    @Test
    fun firstLaunchOpensCatalogFromImportPage() {
        val settings = GlobalContext.get().get<app.yomu.core.datastore.AppSettings>()
        runBlocking { settings.onboardingDone.set(false) }
        awaitText("Welcome to Yomu")
        awaitText("Appearance")
        compose.onAllNodesWithText("Light", substring = false)[0].performClick()
        compose.waitUntil(10_000) { runBlocking { settings.themeMode.get() == "LIGHT" } }
        compose.onAllNodesWithText("Next")[0].performClick()
        awaitText("Find a book in the catalog")
        compose.onAllNodesWithText("Find a book in the catalog")[0].performClick()
        awaitText("Internet Archive")
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun emptyProfileCanOpenLibraryAndCatalog() {
        val settings = GlobalContext.get().get<app.yomu.core.datastore.AppSettings>()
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

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun startsAndShowsMainScreens() {
        val welcome = hasText("Welcome to Yomu")
        val libraryTab = hasText("Library") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        compose.awaitNode(welcome or libraryTab)
        if (compose.onAllNodes(welcome).fetchSemanticsNodes().isNotEmpty()) {
            shot("01_onboarding")
            compose.onAllNodesWithText("Next")[0].performClick()
            awaitText("Where are your books?")
            shot("02_onboarding_folder")
            compose.onAllNodesWithText("Get started")[0].performClick()
        }

        // The empty state proves that the database query of the library finished.
        awaitText("Your library is empty")
        val wordsTab = hasText("Words") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        assertTrue(compose.onAllNodes(wordsTab).fetchSemanticsNodes().isEmpty())
        shot("03_library")
        val hidden = GlobalContext.get().get<AppSettings>().navTabsHidden
        runBlocking { hidden.set(emptySet()) }
        compose.awaitNode(wordsTab)
        for ((tab, file, marker) in listOf(
            Triple("Catalog", "04_catalog", "Internet Archive"),
            Triple("Words", "05_dictionary", "Look up a word"),
            Triple("Settings", "06_settings", "Search settings"),
        )) {
            clickTab(tab)
            awaitText(marker)
            settle()
            shot(file)
        }

        runBlocking { hidden.reset() }
        // Import a generated EPUB and open it in the reader.
        val epub = File(compose.activity.cacheDir, "smoke.epub")
        EpubBuilder(EpubMeta(title = "Smoke Test Book", authors = listOf("Robolectric"), language = "en")).apply {
            addChapter("Chapter 1", "<h2>Chapter 1</h2><p>Hello world. This is a test.</p>")
            addChapter("Chapter 2", "<p>Second chapter.</p>")
        }.writeTo(epub)
        val outcome = runBlocking { GlobalContext.get().get<ImportService>().importLocalFile(epub, "smoke.epub") }
        assertTrue("import failed: $outcome", outcome is ImportOutcome.Added)
        clickTab("Library")
        awaitText("Smoke Test Book")
        settle()
        shot("07_library_book")
        runBlocking {
            val settings = GlobalContext.get().get<AppSettings>()
            settings.commonReader.set(settings.commonReader.get().copy(autoHideMenuSeconds = 0))
            settings.readerHintsShown.set(true)
        }
        compose.onAllNodes(hasContentDescription("Smoke Test Book", substring = true))[0].performClick()
        awaitText("Read")
        awaitText("Add tags or choose a shelf")
        assertTrue(compose.onAllNodesWithText("Tags and tabs").fetchSemanticsNodes().size == 1)
        shot("08_book_details")
        compose.onNode(hasText("Read") and hasClickAction()).performClick()
        awaitText("Laying out the pages…")
        // Robolectric attaches the real WebView but does not execute reader.js.
        val bridge = awaitWebBridge("YomuBridge")
        compose.runOnIdle {
            bridge.javaClass.getDeclaredMethod("onReady", String::class.java).apply {
                isAccessible = true
                invoke(bridge, """{"pages":2,"starts":[0,1]}""")
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Laying out the pages…").fetchSemanticsNodes().isEmpty() }
        compose.runOnIdle {
            bridge.javaClass.getDeclaredMethod("onTap", Float::class.java, Float::class.java).apply {
                isAccessible = true
                invoke(bridge, 0.5f, 0.5f)
            }
        }
        val settingsAction = hasContentDescription("Settings") and hasClickAction()
        compose.awaitNode(settingsAction)
        shot("08_reader_controls")
        compose.onNode(settingsAction).performClick()
        awaitText("All reading settings")
        shotScreen("09_reader_settings")
        dialogBack()
        back()
        back()
        awaitText("Tags and tabs")
        back()
        // The history also needs several reading sessions for the statistics screen.
        val bookId = (outcome as ImportOutcome.Added).bookId
        runBlocking {
            val stats = GlobalContext.get().get<StatsRepository>()
            val now = System.currentTimeMillis()
            val day = 24 * 60 * 60 * 1000L
            listOf(0 to 25, 1 to 40, 2 to 15, 4 to 55, 6 to 30, 9 to 20).forEach { (daysAgo, minutes) ->
                stats.recordSession(bookId, now - daysAgo * day - minutes * 60_000L, minutes * 60_000L, pages = minutes, chars = minutes * 900L)
            }
        }
        // Activity hub: the last book, today's goal and Bento cards.
        clickTab("Activity")
        awaitText("Smoke Test Book")
        awaitText("Today")
        settle()
        shot("10_profile")
        compose.onNode(hasText("History") and hasClickAction()).performClick()
        awaitText("Smoke Test Book")
        settle()
        shot("11_history")
        compose.onNode(hasContentDescription("Back") and hasClickAction()).performClick()
        awaitText("Today")
        compose.onNode(hasText("Today") and hasClickAction()).performClick()
        awaitText("Time read")
        settle()
        shot("12_stats")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun wordPageLayoutCanSwitchToTextWithLayoutAsTheDefault() {
        openWordFromJournal()
        compose.awaitNode(hasContentDescription("Text mode"))
        // Robolectric does not run the layout script. Check the registered bridge
        // and the page chip separately from real-device document rendering.
        val layout = awaitWebBridge("YomuLayout")
        compose.runOnIdle {
            layout.javaClass.getDeclaredMethod("onReady", Int::class.java).apply {
                isAccessible = true
                invoke(layout, 1)
            }
        }
        awaitText("Page 1 of 1")
        shot("248_docx_page_layout")
        compose.onNodeWithContentDescription("Text mode").performClick()
        compose.waitUntilDoesNotExist(hasText("Page layout"), 20_000)

        back()
        awaitText("Today")
        shot("249_docx_back_to_journal")
    }

    @Test
    fun wordWithBookSpecificScrollingOpensInTheTextReader() {
        openWordFromJournal(TextReaderSettings(paged = false))
        // Robolectric does not run reader.js. The text reader must keep covering the
        // unrestored page, even after the retry button appears.
        awaitText("Retry")
        compose.onNode(hasText("Laying out the pages…")).assertExists()
        compose.onNode(hasText("Got it")).assertDoesNotExist()
        compose.onNode(hasText("Page layout")).assertDoesNotExist()
    }

    private fun openWordFromJournal(bookTextSettings: TextReaderSettings? = null) {
        val koin = GlobalContext.get()
        val settings = koin.get<AppSettings>()
        val source = File("../data/src/test/resources/docx/sample.docx")
        val wordFile = source.copyTo(File(compose.activity.cacheDir, "smoke.docx"), overwrite = true)
        val bookTitle = runBlocking {
            settings.onboardingDone.set(true)
            settings.docxPageLayout.set(true)
            settings.textSettings.set(TextReaderSettings(paged = true, longStrip = false))
            val imported = koin.get<ImportService>().importLocalFile(wordFile, "smoke.docx") as ImportOutcome.Added
            val books = koin.get<BookRepository>()
            bookTextSettings?.let {
                books.saveReaderSettings(imported.bookId, SettingsJson.encodeToString(BookReaderSettings.serializer(), BookReaderSettings(text = it)))
            }
            val now = System.currentTimeMillis()
            koin.get<StatsRepository>().recordSession(imported.bookId, now - 60_000L, 60_000L, pages = 1, chars = 0L)
            checkNotNull(books.getBook(imported.bookId)).title
        }
        clickTab("Activity")
        awaitText(bookTitle)
        compose.onNode(hasText(bookTitle) and hasClickAction()).performClick()
    }

    /** Generated comic pages: a coloured page with two panels and a big page number. */
    private fun writeCbz(file: File, pages: Int, fullHeight: Boolean = false) {
        val colors = listOf(0xFFF3E9D2, 0xFFDCE6F2, 0xFFE8DDF0, 0xFFE2F0DC)
        ZipOutputStream(file.outputStream()).use { zip ->
            repeat(pages) { i ->
                val bmp = Bitmap.createBitmap(600, if (fullHeight) 1300 else 900, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.drawColor(colors[i % colors.size].toInt())
                if (fullHeight) {
                    // Distinct coloured edges reveal an opaque bar even when the viewer background is black.
                    val fill = Paint()
                    fill.color = 0xFF495798.toInt()
                    canvas.drawRect(0f, 0f, 600f, 200f, fill)
                    fill.color = 0xFF277D79.toInt()
                    canvas.drawRect(0f, 1100f, 600f, 1300f, fill)
                    canvas.translate(0f, 200f)
                }
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 8f; color = 0xFF222222.toInt() }
                canvas.drawRect(30f, 30f, 570f, 420f, stroke)
                canvas.drawRect(30f, 450f, 570f, 870f, stroke)
                val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF222222.toInt(); textSize = 180f; textAlign = Paint.Align.CENTER }
                canvas.drawText("${i + 1}", 300f, 300f, text)
                zip.putNextEntry(ZipEntry("page%03d.png".format(i + 1)))
                bmp.compress(Bitmap.CompressFormat.PNG, 100, zip)
                zip.closeEntry()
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
            val settings = koin.get<app.yomu.core.datastore.AppSettings>()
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
        val cancelBounds = compose.onNode(hasText("Cancel") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val goBounds = compose.onNode(hasText("Go") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue("Jump actions share a row", cancelBounds.top == goBounds.top && cancelBounds.bottom == goBounds.bottom)
        assertTrue("Jump actions split the available width", kotlin.math.abs(cancelBounds.width - goBounds.width) <= 1f)
        assertTrue("Jump actions span the input", cancelBounds.width + goBounds.width >= compose.onNode(hasSetTextAction())
            .fetchSemanticsNode().boundsInRoot.width * 0.9f)
        shotScreen("reader_jump_percent")
        compose.onNode(hasText("Go") and hasClickAction()).performClick()
        awaitText("Back to page 1")
        compose.mainClock.advanceTimeBy(6_500)
        compose.settlePlatform()
        compose.onAllNodesWithText("Back to page 1").assertCountEquals(0)
        percentage.performClick()
        compose.onNodeWithContentDescription("Recent jumps").performClick()
        awaitText("Recent jumps")
        shotScreen("reader_jump_history")
        compose.onNode(hasText("Page 1") and hasClickAction()).performClick()
        compose.settlePlatform()
        val settings = compose.onNode(hasContentDescription("Settings") and hasClickAction())
        settings.performTouchInput { click(center) }
        awaitText("All reading settings")
        compose.settlePlatform()
        compose.onAllNodes(hasContentDescription("Go to percentage")).assertCountEquals(0)
        compose.onAllNodesWithText("Select comic pages").assertCountEquals(0)
        compose.onNode(hasContentDescription("Close") and hasClickAction()).performClick()
        compose.settlePlatform()
        moreButton.performTouchInput { click(center) }
        awaitText("Reading tools")
        awaitText("Pages")
        compose.onNode(hasText("Pages", substring = false) and hasClickAction()).performClick()
        awaitText("Select pages")
        compose.onNode(hasText("Select pages", substring = false)).performClick()
        compose.onNode(hasText("2", substring = false) and hasClickAction()).performClick()
        compose.onNode(hasText("3", substring = false) and hasClickAction()).performClick()
        awaitText("Save selected (2)")
        compose.onNode(hasText("2", substring = false) and hasClickAction()).performClick()
        awaitText("Save selected (1)")
    }

    /** Whole screen including dialogs and bottom sheets (they live in their own windows). */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun shotScreen(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/$name.png")
    }

    // The extensions sheet stays mounted below its confirmation and details windows.
    private fun shotNestedSheet(name: String, label: String) {
        awaitText(label)
        settle()
        val bitmap = compose.runOnIdle {
            val view = checkNotNull(ShadowDialog.getLatestDialog().window).decorView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }
        try {
            File("build/outputs/roborazzi/$name.png").apply { parentFile?.mkdirs() }.outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Dialogs with text fields never become idle under Robolectric, so the clock is advanced by hand while such a
     * dialog is open, and it is closed with Back.
     */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun shotTextDialog(name: String, open: () -> Unit) {
        compose.mainClock.autoAdvance = false
        open()
        repeat(120) {
            Snapshot.sendApplyNotifications()
            ShadowLooper.idleMainLooper()
            compose.mainClock.advanceTimeByFrame()
        }
        captureScreenRoboImage("build/outputs/roborazzi/$name.png")
        dialogBack(idle = false)
        repeat(20) {
            Snapshot.sendApplyNotifications()
            ShadowLooper.idleMainLooper()
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    /** Extension icon: a coloured rounded square with white letters. */
    private fun iconDrawable(color: Int, letters: String): Drawable {
        val bmp = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawRoundRect(0f, 0f, 192f, 192f, 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = 0xFFFFFFFF.toInt(); textSize = 84f; textAlign = Paint.Align.CENTER; isFakeBoldText = true
        }
        canvas.drawText(letters, 96f, 126f, text)
        return BitmapDrawable(compose.activity.resources, bmp)
    }

    /** Back inside the topmost dialog or bottom sheet (they have their own windows and back dispatchers). */
    private fun dialogBack(idle: Boolean = true) {
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        if (idle) compose.waitForIdle()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** Catalog sources with their logos, the extensions screen, the "Add repository" dialog and the manga reader. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun catalogExtensionsAndManga() {
        // This scenario verifies reader controls, not their timeout or the first-use gesture tutorial.
        runBlocking {
            val settings = GlobalContext.get().get<AppSettings>()
            settings.contentPreference.set(app.yomu.domain.catalog.ContentPreference.SAFE)
            settings.hideNsfwInCatalogFeed.set(true)
            settings.commonReader.set(settings.commonReader.get().copy(autoHideMenuSeconds = 0))
            settings.readerHintsShown.set(true)
        }
        val tab = hasText("Catalog") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        compose.awaitNode(hasText("Welcome to Yomu", substring = true) or tab)
        if (compose.onAllNodes(hasText("Welcome to Yomu", substring = true)).fetchSemanticsNodes().isNotEmpty()) {
            compose.onAllNodesWithText("Next")[0].performClick()
            awaitText("Where are your books?")
            compose.onAllNodesWithText("Get started")[0].performClick()
        }
        compose.awaitNode(tab)

        clickTab("Catalog")
        awaitText("Internet Archive")
        compose.mainClock.advanceTimeBy(1_000)
        shot("20_catalog_sources")

        compose.onNode(hasContentDescription("Sources") and hasClickAction()).performClick()
        awaitText("Source link")
        shot("25_add_source")

        compose.onNode(hasTestTag("sources-more-button") and hasClickAction()).performClick()
        val extensions = hasText("Installed") and hasClickAction()
        compose.awaitNode(extensions)
        compose.onNode(extensions).performClick()
        awaitText("Installed")
        compose.mainClock.advanceTimeBy(2_000)

        // The bundled extensions cannot run under Robolectric (no dex), so the list is replaced with made-up ones:
        // three untrusted (one with an icon, two with monograms), one that failed to start and one working.
        val manager = GlobalContext.get().get<ExtensionManager>()
        runBlocking { manager.reload() } // waits for the scan started by the screen, so it can't overwrite the fakes
        @Suppress("UNCHECKED_CAST")
        val installed = ExtensionManager::class.java.getDeclaredField("_installed").apply { isAccessible = true }
            .get(manager) as MutableStateFlow<List<InstalledExtension>>
        fun fake(name: String, lang: String, status: ExtensionStatus, icon: Drawable? = null, error: String? = null) = InstalledExtension(
            pkg = "eu.kanade.tachiyomi.extension.$lang.${name.lowercase().replace(" ", "")}", name = name,
            versionName = "1.4.${name.length}", versionCode = 1, format = ExtensionFormat.TACHIYOMI, libVersion = 1.4, lang = lang,
            contentWarning = ContentWarning.SAFE, signatures = listOf("9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2"),
            isPrivate = true, isBundled = false, status = status,
            brokenReason = if (status == ExtensionStatus.BROKEN) BrokenReason.FAILED else null, error = error, icon = icon,
        )
        compose.runOnUiThread {
            installed.value = listOf(
                fake("AComics", "ru", ExtensionStatus.UNTRUSTED, icon = iconDrawable(0xFF2E7D32.toInt(), "AC")),
                fake("Weeb Central", "en", ExtensionStatus.UNTRUSTED),
                fake("Comick", "all", ExtensionStatus.UNTRUSTED),
                fake("Old Reader", "en", ExtensionStatus.BROKEN, error = "java.lang.NoSuchFieldException: No field headers\$delegate in class " +
                    "Leu/kanade/tachiyomi/source/online/HttpSource;"),
                fake("Manga Park", "en", ExtensionStatus.LOADED, icon = iconDrawable(0xFFC62828.toInt(), "MP")),
            )
        }
        awaitText("Weeb Central")
        compose.mainClock.advanceTimeBy(1_000)
        shot("21_extensions")
        compose.onAllNodesWithText("Trust all")[0].performClick()
        shotNestedSheet("21b_trust_all", "Trust 3 extensions?")
        compose.onAllNodesWithText("Cancel")[0].performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Old Reader")[0].performClick()
        shotNestedSheet("21c_broken_details", "Uninstall")
        dialogBack()
        compose.mainClock.advanceTimeBy(1_000)

        back()
        compose.awaitNode(hasContentDescription("Sources") and hasClickAction())
        compose.onNode(hasContentDescription("Sources") and hasClickAction()).performClick()
        val moreBtn = hasTestTag("sources-more-button") and hasClickAction()
        compose.awaitNode(moreBtn)
        compose.onNode(moreBtn).performClick()
        awaitText("Repositories")
        compose.onNode(hasText("Repositories") and hasClickAction()).performClick()
        // Adding a repository opens from the top button so connected repositories remain visible first.
        val addRepo = hasText("+ Add repository") and hasClickAction()
        compose.awaitNode(addRepo)
        compose.onNode(addRepo).performClick()
        compose.awaitNode(hasText("Repository address"))
        shot("22_add_repository")
        dialogBack()
        back()

        // Manga: a generated CBZ opens left to right; since 1.8.0 without the tap zones (they are opt-in again).
        val cbz = File(compose.activity.cacheDir, "Smoke Manga.cbz")
        writeCbz(cbz, 4, fullHeight = true)
        val outcome = runBlocking { GlobalContext.get().get<ImportService>().importLocalFile(cbz, "Smoke Manga.cbz") }
        assertTrue("import failed: $outcome", outcome is ImportOutcome.Added)
        clickTab("Library")
        awaitText("Smoke Manga")
        // A tile opens the card; the card's read action starts the reader (LibraryOpenResolver).
        compose.onAllNodesWithText("Smoke Manga")[0].performClick()
        compose.awaitNode(hasText("Read") and hasClickAction())
        compose.onNode(hasText("Read") and hasClickAction()).performClick()
        // The page number shows once the pages are in; the tap zones ("Back / Menu / Forward") are not shown.
        awaitText("1 / 4")
        compose.waitUntilDoesNotExist(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo), 20_000)
        assertTrue("tap zones shown on opening", compose.onAllNodesWithText("Forward").fetchSemanticsNodes().isEmpty())
        compose.settlePlatform()
        shot("23_manga_reader")
        val gestureHint = compose.onAllNodes(hasText("Got it") and hasClickAction())
        if (gestureHint.fetchSemanticsNodes().isNotEmpty()) {
            gestureHint[0].performClick()
            compose.settlePlatform()
        }
        val zoomLock = hasContentDescription("this zoom", substring = true)
        if (compose.onAllNodes(zoomLock).fetchSemanticsNodes().isEmpty()) {
            compose.onRoot().performTouchInput { click(center) }
            compose.settlePlatform()
        }
        if (compose.onAllNodes(hasText("Got it") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) {
            compose.onAllNodes(hasText("Got it") and hasClickAction())[0].performClick()
            compose.settlePlatform()
        }
        if (compose.onAllNodes(zoomLock).fetchSemanticsNodes().isEmpty()) {
            compose.onRoot().performTouchInput { click(center) }
            compose.settlePlatform()
        }
        compose.awaitNode(zoomLock, timeoutMillis = 15_000)
        compose.onAllNodes(zoomLock, useUnmergedTree = true).assertCountEquals(1)
        compose.mainClock.advanceTimeBy(4_000)
        shot("ux_reader_bars")
        runCatching {
            val view = compose.onAllNodes(hasContentDescription("Settings") and hasClickAction())
            if (view.fetchSemanticsNodes().isEmpty()) {
                compose.onAllNodes(isRoot())[0].performTouchInput { click(center) }
                compose.mainClock.advanceTimeBy(1_000)
            }
            view[0].performClick()
            compose.onNode(hasText("All reading settings") and hasClickAction()).performClick()
            compose.mainClock.advanceTimeBy(1_000)
            shotScreen("24_manga_settings")
        }.onFailure { println("manga settings screenshot skipped: $it") }
    }
}
