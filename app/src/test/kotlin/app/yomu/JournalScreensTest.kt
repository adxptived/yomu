package app.yomu

import android.content.Context
import android.content.res.Configuration
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import app.yomu.core.database.BookEntity
import app.yomu.core.database.BookmarkEntity
import app.yomu.core.database.DownloadTaskEntity
import app.yomu.core.database.HighlightEntity
import app.yomu.core.database.NoteEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.domain.repository.BookRepository
import app.yomu.domain.repository.StatsRepository
import app.yomu.profile.ProfileScreen
import app.yomu.profile.ProfileViewModel
import app.yomu.ui.rememberSystemReduceMotion
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The journal (2.20.0): the first book, today's goal, the tools and the way to the history and the statistics.
 * Screenshots cover the first start, past sessions without a history, hidden blocks, Russian, the light theme and a
 * narrow window; the assertions cover the tap counts and the return path from the statistics.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class JournalScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val dark = ThemeConfig(mode = ThemeMode.DARK)
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val settings: AppSettings get() = GlobalContext.get().get()
    private val db: YomuDatabase get() = GlobalContext.get().get()
    private val stats: StatsRepository get() = GlobalContext.get().get()

    @Before
    fun resetJournalSettings() = runBlocking {
        // Settings live outside the database fixtures: a hidden-block test must not decide the next screenshot.
        settings.profileShowStats.set(true)
        settings.profileShowMilestones.set(true)
        settings.profileShowTop.set(true)
        settings.profileShowRecent.set(true)
        settings.profileShowShare.set(true)
        val config = Configuration(context.resources.configuration).apply {
            fontScale = 1f
            setLocale(java.util.Locale.ENGLISH)
        }
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @OptIn(ExperimentalTestApi::class)
    private fun awaitText(text: String) = compose.awaitText(text)

    private fun setJournal(theme: ThemeConfig = dark, reduceMotion: Boolean = false, onOpenNotes: () -> Unit = {}) {
        compose.setContent {
            YomuTheme(theme) {
                CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
                    ProfileScreen(
                        viewModel = koinViewModel(),
                        historyViewModel = koinViewModel(),
                        statsViewModel = koinViewModel(),
                        onOpenBook = {},
                        onBookDetails = {},
                        onReadChapter = {},
                        onOpenTitle = {},
                        onOpenSettings = {},
                        onOpenDownloads = {},
                        onOpenNotes = onOpenNotes,
                        onOpenLibrary = {},
                        onOpenCatalog = {},
                    )
                }
            }
        }
    }

    private fun seedBook(title: String = "Blue Lock", progress: Float = 0.35f, format: String = "EPUB"): Long = runBlocking {
        db.books().insert(
            BookEntity(
                title = title, sortTitle = title, authorsText = "Muneyuki Kaneshiro", seriesName = null,
                seriesId = null, seriesIndex = null, language = "en", description = null, publisher = null,
                format = format, uri = "file:///$title", isLinked = false, fileSize = 10,
                fileHash = title, coverPath = null, status = "READING", isManga = false,
                addedAt = 1, lastReadAt = null, progress = progress, readerSettingsJson = null,
            ),
        )
    }

    private fun seedSession(bookId: Long?, minutes: Int = 25) = runBlocking {
        val now = System.currentTimeMillis()
        val startOfDay = java.time.LocalDate.now()
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val startedAt = maxOf(startOfDay, now - minutes * 60_000L)
        stats.recordSession(bookId, startedAt, minutes * 60_000L, pages = minutes, chars = minutes * 900L)
    }

    @Test
    fun firstStartOffersBothWaysToTheFirstBook() {
        runBlocking { settings.onboardingDone.set(true) }
        setJournal()
        awaitText("Start reading")
        awaitText("Open library")
        awaitText("Find in catalog")
        compose.onNode(hasText("Activity sections")).assertIsDisplayed()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).assertDoesNotExist()
        assertTrue(compose.onAllNodes(hasText("Reader", substring = false)).fetchSemanticsNodes().isEmpty())
        shot("240_journal_first_start")
    }

    @Test
    fun updatesAndHistoryStayInsideActivity() {
        setJournal(reduceMotion = true)
        compose.onNode(hasText("Updates") and hasClickAction()).performClick()
        awaitText("Check for updates")
        compose.onNode(hasText("Updates")).assertIsDisplayed()
        compose.onNode(hasContentDescription("Back")).performClick()
        compose.onNode(hasText("History") and hasClickAction()).performClick()
        compose.onNode(hasText("History") and !hasClickAction()).assertExists()
        compose.onNode(hasText("Check for updates")).assertDoesNotExist()
    }

    @Test
    fun pastSessionsWithoutHistoryKeepTheNumbers() {
        // A session of a book that is gone: the statistics exist, the history entry cannot be shown.
        seedSession(bookId = 424242L, minutes = 37)
        setJournal()
        awaitText("Choose a book")
        // "Start reading" would be wrong for a returning reader.
        assertTrue(compose.onAllNodes(hasText("Start reading")).fetchSemanticsNodes().isEmpty())
        awaitText("Today")
        shot("241_journal_past_sessions")
    }

    @Test
    fun hiddenBlocksKeepHistoryAndStatisticsReachable() {
        seedSession(seedBook())
        val legacy = Json.parseToJsonElement(
            """{
                "profile_show_recent":{"t":"b","v":false},
                "profile_show_stats":{"t":"b","v":false},
                "profile_show_milestones":{"t":"b","v":false},
                "profile_show_top":{"t":"b","v":false},
                "profile_show_share":{"t":"b","v":false}
            }""",
        ).jsonObject
        runBlocking {
            settings.importJson(legacy)
            val exported = settings.exportJson()
            legacy.forEach { (key, entry) -> assertEquals(entry, exported[key]) }
        }
        setJournal()
        awaitText("All annotations")
        // Hidden blocks are gone, but the full Statistics section is still reachable from the overview.
        assertTrue(compose.onAllNodes(hasText("Today")).fetchSemanticsNodes().isEmpty())
        compose.onNode(hasText("Statistics") and hasClickAction()).performClick()
        awaitText("Time read")
        compose.onNode(hasContentDescription("Back") and hasClickAction()).performClick()
        awaitText("All annotations")
        shot("242_journal_hidden_blocks")
    }

    @Test
    fun historyCsvKeepsUnicodeAndQuotes() {
        val title = "Том, \"Луна\""
        val bookId = seedBook(title)
        seedSession(bookId)
        val csv = runBlocking {
            GlobalContext.get().get<ProfileViewModel>().exportHistoryCsv(compose.activity.cacheDir).readText()
        }
        assertTrue(csv.startsWith("\uFEFFdate,time,type,title,details,source,minutes,pages,progress_percent,chapters\n"))
        assertTrue(csv.contains(",book,\"Том, \"\"Луна\"\"\","))
    }

    @Test
    fun systemAnimationScaleIsObservedWhileTheScreenStaysOpen() {
        val resolver = compose.activity.contentResolver
        val key = Settings.Global.ANIMATOR_DURATION_SCALE
        val original = Settings.Global.getString(resolver, key)
        val uri = Settings.Global.getUriFor(key)
        var reduced = false
        try {
            Settings.Global.putFloat(resolver, key, 1f)
            compose.setContent {
                val systemReduced = rememberSystemReduceMotion()
                SideEffect { reduced = systemReduced }
            }
            compose.runOnIdle { assertEquals(false, reduced) }
            val observers = Shadows.shadowOf(resolver).getContentObservers(uri)
            assertTrue(observers.isNotEmpty())
            // Deliver the framework callback explicitly in the host test.
            for (scale in listOf(0f, 1f)) {
                compose.runOnIdle {
                    Settings.Global.putFloat(resolver, key, scale)
                    observers.forEach { it.onChange(false) }
                }
                compose.runOnIdle { assertEquals(scale == 0f, reduced) }
            }
        } finally {
            Settings.Global.putString(resolver, key, original)
        }
    }

    @Test
    fun historyHasItsOwnTitleAndReturnsToTheJournal() {
        val bookId = seedBook()
        seedSession(bookId)
        setJournal()
        awaitText("All annotations")
        compose.onNode(hasText("History") and hasClickAction()).performClick()
        compose.awaitNode(hasText("History") and !hasClickAction())
        assertTrue(compose.onAllNodes(hasText("All annotations")).fetchSemanticsNodes().isEmpty())
        awaitText("Blue Lock")
        shot("243_journal_history")
        val entry = compose.onNode(hasText("Blue Lock"))
        val top = entry.fetchSemanticsNode().boundsInRoot.top
        compose.onNode(hasContentDescription("Search")).performClick()
        compose.onNode(hasSetTextAction()).assertIsFocused()
        assertEquals(top, entry.fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        assertEquals(top, entry.fetchSemanticsNode().boundsInRoot.top, 1f)
        // Statistics opened from the history come back to the history on back navigation, not to the overview.
        compose.onNode(hasContentDescription("Statistics")).performClick()
        awaitText("Time read")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.awaitNode(hasText("History") and !hasClickAction())
        // The statistics returned to the history, not to the overview.
        assertTrue(compose.onAllNodes(hasText("All annotations")).fetchSemanticsNodes().isEmpty())
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        awaitText("All annotations")
    }

    /** The three journal actions are one focus each, tall enough for a finger, and named by their destination. */
    @Test
    fun journalActionsAreSingleAccessibleTargets() {
        val bookId = seedBook("Blue Lock")
        seedSession(bookId)
        setJournal()
        awaitText("Blue Lock")
        val book = compose.onNode(hasText("Blue Lock") and hasClickAction())
        book.assertExists()
        assertEquals(1, compose.onAllNodes(hasText("Blue Lock") and hasClickAction()).fetchSemanticsNodes().size)
        assertTrue(book.fetchSemanticsNode().boundsInRoot.height >= 48 * compose.density.density)
        // The book row merges its cover, title and meta into one spoken label with a "Continue reading" action.
        assertTrue(book.fetchSemanticsNode().config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick))
        compose.onNode(hasText("History") and hasClickAction()).assertExists()
        compose.onNode(hasText("History") and hasClickAction()).performClick()
        compose.awaitNode(hasText("History") and !hasClickAction())
        compose.onNode(hasContentDescription("Back") and hasClickAction()).assertExists()
    }

    @Test
    fun continueCardNamesTheSavedChapter() {
        val bookId = seedBook("Blue Lock")
        seedSession(bookId)
        val books: BookRepository = GlobalContext.get().get()
        runBlocking {
            books.saveProgress(
                bookId,
                app.yomu.domain.model.Locator(chapter = 1, chapterTitle = "Chapter 1", totalProgression = 0.35f),
            )
        }
        setJournal()
        awaitText("Chapter 1")
        shot("247_journal_saved_chapter")
    }

    @Test
    fun aBookWithoutSavedProgressDoesNotInheritThePreviousChapter() {
        val firstBook = seedBook()
        seedSession(firstBook)
        val books: BookRepository = GlobalContext.get().get()
        runBlocking {
            books.saveProgress(firstBook, app.yomu.domain.model.Locator(chapter = 2, chapterTitle = "The previous chapter"))
        }
        setJournal()
        awaitText("The previous chapter")

        seedSession(seedBook("A new book"))

        awaitText("A new book")
        compose.onNode(hasText("Continue reading") and hasText("A new book") and hasClickAction()).assertExists()
        compose.onNode(hasText("The previous chapter", substring = true)).assertDoesNotExist()
    }

    @Test
    fun anAudiobookOffersToContinueListening() {
        seedSession(seedBook("Audiobook", format = "AUDIO"))
        setJournal()

        awaitText("Audiobook")
        compose.onNode(hasText("Continue listening") and hasClickAction()).assertExists()
        shot("250_journal_audiobook")
    }

    @Test
    fun reducedMotionReplacesJournalTitleAndBodyWithoutACrossfade() {
        seedSession(seedBook())
        setJournal(reduceMotion = true)
        awaitText("All annotations")
        compose.mainClock.autoAdvance = false
        try {
            compose.mainClock.advanceTimeBy(1_000)
            compose.onNode(hasText("History") and hasClickAction()).performClick()
            compose.runOnIdle { Snapshot.sendApplyNotifications() }
            repeat(3) { compose.mainClock.advanceTimeByFrame() }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            compose.onNode(hasText("History") and !hasClickAction()).assertExists()
            compose.onNode(hasText("All annotations")).assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun oneTapOpensTheSavedBook() {
        var opened: Long? = null
        val bookId = seedBook()
        seedSession(bookId)
        compose.setContent {
            YomuTheme(dark) {
                ProfileScreen(
                    viewModel = koinViewModel(), historyViewModel = koinViewModel(), statsViewModel = koinViewModel(),
                    onOpenBook = { opened = it }, onBookDetails = {}, onReadChapter = {}, onOpenTitle = {},
                    onOpenSettings = {}, onOpenLibrary = {}, onOpenCatalog = {},
                )
            }
        }
        awaitText("Blue Lock")
        compose.onNode(hasText("Continue reading") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(bookId, opened)
    }

    @Test
    fun journalAtTwoHundredPercentFont() {
        val config = Configuration(context.resources.configuration).apply { fontScale = 2f }
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
        val bookId = seedBook()
        seedSession(bookId)
        val chapter = "The long road that leads back to the mountains"
        val books: BookRepository = GlobalContext.get().get()
        runBlocking { books.saveProgress(bookId, app.yomu.domain.model.Locator(chapter = 2, chapterTitle = chapter)) }
        setJournal()
        awaitText("Blue Lock")
        awaitText(chapter)
        compose.onNode(hasText(chapter) and hasClickAction()).assertExists()
        shot("244_journal_font_200")
        // Every block stays reachable: scroll the vertical list until the tracking card is composed and visible.
        val vertical = hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        compose.onAllNodes(vertical)[0].performScrollToNode(hasText("Accounts and tracked titles"))
        assertTrue(compose.onNode(hasText("Accounts and tracked titles")).fetchSemanticsNode().boundsInRoot.bottom > 0f)
    }

    @Test
    fun journalInRussianAndLightTheme() {
        val bookId = seedBook("Синий замок")
        seedSession(bookId)
        val config = Configuration(context.resources.configuration).apply { setLocale(java.util.Locale("ru")) }
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
        setJournal(ThemeConfig(mode = ThemeMode.LIGHT))
        awaitText("Активность")
        awaitText("Синий замок")
        shot("245_journal_ru_light")
    }

    @Test
    fun activityHubEmbedsDownloadsTabAndShowsNotesCount() {
        val bookId = seedBook("Notes Book")
        seedSession(bookId)
        val now = System.currentTimeMillis()
        runBlocking {
            val hId = db.annotations().insertHighlight(
                HighlightEntity(
                    bookId = bookId, locatorJson = "{}", chapter = 0, text = "Quote", color = "YELLOW", style = "HIGHLIGHT",
                    isQuote = true, isFavorite = false, tags = "", note = null, createdAt = now, updatedAt = now,
                ),
            )
            db.annotations().insertNote(
                NoteEntity(
                    bookId = bookId, highlightId = hId, locatorJson = "{}", text = "My note", tags = "", createdAt = now, updatedAt = now,
                ),
            )
            db.annotations().insertBookmark(
                BookmarkEntity(bookId = bookId, locatorJson = "{}", title = "Chapter 1", progress = 0.2f, createdAt = now),
            )
            db.downloads().insert(
                DownloadTaskEntity(
                    kind = "CHAPTER", title = "Sample Chapter 4", url = "https://example.invalid/c4", headersJson = null,
                    status = "QUEUED", bytesDownloaded = 0L, bytesTotal = 0L, pagesDone = 0, pagesTotal = 0, error = null,
                    chapterId = null, itemId = null, sourceId = null, destPath = null, mimeType = null, createdAt = now, updatedAt = now,
                ),
            )
        }
        var notesClicks = 0
        setJournal(onOpenNotes = { notesClicks++ })
        awaitText("3 saved")
        compose.onNode(hasText("3 saved") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(1, notesClicks)

        awaitText("1 in queue")
        compose.onNode(hasText("1 in queue") and hasClickAction()).performClick()
        compose.awaitNode(hasText("Downloads") and !hasClickAction())
        awaitText("Sample Chapter 4")
    }

    @Test
    fun activityHubDoesNotDuplicateGlobalIncognitoBanner() {
        val bookId = seedBook("Blue Lock")
        seedSession(bookId)
        runBlocking { settings.incognito.set(true) }
        try {
            setJournal()
            awaitText("Blue Lock")
            assertTrue(compose.onAllNodesWithText("Incognito is on").fetchSemanticsNodes().isEmpty())
            val vm: ProfileViewModel = GlobalContext.get().get()
            vm.setIncognito(false)
            compose.waitUntil(5_000) { runBlocking { !settings.incognito.get() } }
            assertTrue(!runBlocking { settings.incognito.get() })
        } finally {
            runBlocking { settings.incognito.set(false) }
        }
    }

    @Test
    fun activityHubShowsRecentStripForMultipleBooks() {
        val now = System.currentTimeMillis()
        val first = seedBook("Book Alpha")
        val second = seedBook("Book Beta")
        runBlocking {
            stats.recordSession(first, now - 120_000L, 60_000L, pages = 4, chars = 2_000L)
            stats.recordSession(second, now - 30_000L, 60_000L, pages = 6, chars = 3_000L)
        }
        setJournal()
        awaitText("Book Beta")
        awaitText("Recently read")
        awaitText("Book Alpha")
        compose.onAllNodesWithText("All history")[0].performClick()
        compose.awaitNode(hasText("History") and !hasClickAction())
        compose.onNode(hasText("All annotations")).assertDoesNotExist()
    }

    @Test
    fun activityHubAndStatisticsRedesignShowcase() {
        val now = System.currentTimeMillis()
        val dayMs = 86_400_000L
        val book1 = seedBook("Dune Messiah", progress = 0.64f)
        val book2 = seedBook("Project Hail Mary", progress = 0.42f)
        val book3 = seedBook("Three-Body Problem", progress = 0.18f)
        runBlocking {
            val minutesByDay = listOf(15, 28, 12, 42, 35, 22, 18)
            minutesByDay.forEachIndexed { idx, mins ->
                val start = now - (6 - idx) * dayMs - mins * 60_000L
                val targetBook = when (idx % 3) {
                    0 -> book1
                    1 -> book2
                    else -> book3
                }
                stats.recordSession(targetBook, start, mins * 60_000L, pages = mins + 4, chars = mins * 950L)
            }
            stats.recordSession(book1, now - 18 * 60_000L, 18 * 60_000L, pages = 22, chars = 18_000L)
        }
        setJournal(reduceMotion = true)
        awaitText("Dune Messiah")
        awaitText("Today")
        shot("activity_overview_redesign")

        compose.onNode(hasText("Statistics") and hasClickAction()).performClick()
        awaitText("Time read")
        shot("activity_statistics_top_redesign")

        val statsList = hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        compose.onNode(statsList).performScrollToNode(hasText("Activity"))
        awaitText("Activity")
        shot("activity_statistics_mid_redesign")

        compose.onNode(statsList).performScrollToNode(hasText("Read the most"))
        awaitText("Read the most")
        shot("activity_statistics_bottom_redesign")
    }
}

/** The same journal on the smallest accepted window: 360 × 640 dp. */
@OptIn(ExperimentalRoborazziApi::class, ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xxhdpi")
class JournalCompactScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings: AppSettings get() = GlobalContext.get().get()
    private val db: YomuDatabase get() = GlobalContext.get().get()
    private val stats: StatsRepository get() = GlobalContext.get().get()

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun journalFitsOnA360Window() {
        val bookId = runBlocking {
            db.books().insert(
                BookEntity(
                    title = "Blue Lock", sortTitle = "Blue Lock", authorsText = "Muneyuki Kaneshiro", seriesName = null,
                    seriesId = null, seriesIndex = null, language = "en", description = null, publisher = null,
                    format = "EPUB", uri = "file:///blue-lock.epub", isLinked = false, fileSize = 10,
                    fileHash = "blue-lock", coverPath = null, status = "READING", isManga = false,
                    addedAt = 1, lastReadAt = null, progress = 0.35f, readerSettingsJson = null,
                ),
            )
        }
        runBlocking {
            val now = System.currentTimeMillis()
            stats.recordSession(bookId, now - 25 * 60_000L, 25 * 60_000L, pages = 25, chars = 22_500)
            settings.onboardingDone.set(true)
        }
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                ProfileScreen(
                    viewModel = koinViewModel(), historyViewModel = koinViewModel(), statsViewModel = koinViewModel(),
                    onOpenBook = {}, onBookDetails = {}, onReadChapter = {}, onOpenTitle = {},
                    onOpenSettings = {}, onOpenDownloads = {}, onOpenNotes = {}, onOpenLibrary = {}, onOpenCatalog = {},
                )
            }
        }
        compose.awaitNode(hasText("Blue Lock"))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/246_journal_360.png")
    }
}
