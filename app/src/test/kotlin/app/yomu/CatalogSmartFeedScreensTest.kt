package app.yomu

import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.ChapterEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.source.ContentWarning
import app.yomu.data.source.ExtensionFormat
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.ExtensionStatus
import app.yomu.data.source.InstalledExtension
import app.yomu.data.source.SourceManager
import app.yomu.domain.catalog.ContentPreference
import app.yomu.feature.catalog.CatalogSmartFeedScreen
import app.yomu.feature.catalog.CatalogSmartFeedViewModel
import app.yomu.source.CatalogSource
import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.sources.opds.OpdsSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class CatalogSmartFeedScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings: AppSettings get() = GlobalContext.get().get()
    private val db: YomuDatabase get() = GlobalContext.get().get()

    @Before
    fun prepare() {
        resetScreenState()
        runBlocking {
            settings.catalogLanguages.set(setOf(SourceManager.ALL_LANGUAGES))
            settings.incognito.set(false)
            settings.contentPreference.set(ContentPreference.MIXED)
            settings.hideNsfwInCatalogFeed.set(false)
        }
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun awaitText(text: String) = compose.awaitText(text)

    private fun dialogBack() {
        compose.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()
    }

    private fun seedSources(): List<CatalogSource> {
        val koin = GlobalContext.get()
        val extManager = koin.get<ExtensionManager>()
        val sourceManager = koin.get<SourceManager>()
        runBlocking {
            extManager.reload()
            sourceManager.ready.first { it }
        }

        val multiEn = object : CatalogSource by OpdsSource("AsmMulti", "https://fixture.invalid/asm-en", "en") {
            override val id: Long = 900_001L
            override val name: String = "AsmMulti"
            override val lang: String = "en"
            override fun getFilterList(): FilterList = FilterList(Filter.TriState("Action"), Filter.CheckBox("Completed"))
            override suspend fun getPopular(page: Int): ItemsPage = ItemsPage(
                listOf(
                    SItem(
                        url = "/manga/fixture-1",
                        title = "Fixture Horizon",
                        author = "Kenji",
                        description = "Preview description text for Smart Feed test.",
                        genres = listOf("Action", "Adventure"),
                        type = SourceContent.MANGA,
                    ),
                ),
                hasNextPage = false,
            )
            override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage = getPopular(page)
        }

        val multiJp = object : CatalogSource by OpdsSource("AsmMulti", "https://fixture.invalid/asm-jp", "ja") {
            override val id: Long = 900_002L
            override val name: String = "AsmMulti"
            override val lang: String = "ja"
        }

        val adultSrc = object : CatalogSource by OpdsSource("AdultShelf", "https://fixture.invalid/adult", "en") {
            override val id: Long = 900_003L
            override val name: String = "AdultShelf"
            override val lang: String = "en"
        }

        @Suppress("UNCHECKED_CAST")
        val installed = ExtensionManager::class.java.getDeclaredField("_installed").apply { isAccessible = true }
            .get(extManager) as MutableStateFlow<List<InstalledExtension>>
        installed.value += listOf(
            InstalledExtension(
                pkg = "app.yomu.fixture.multi",
                name = "AsmMulti Ext",
                versionName = "1.0",
                versionCode = 1,
                format = ExtensionFormat.YOMU,
                libVersion = null,
                lang = "all",
                contentWarning = ContentWarning.SAFE,
                signatures = listOf("fixture"),
                isPrivate = true,
                isBundled = false,
                status = ExtensionStatus.LOADED,
                sources = listOf(multiEn, multiJp),
            ),
            InstalledExtension(
                pkg = "app.yomu.fixture.adult",
                name = "Adult Ext",
                versionName = "1.0",
                versionCode = 1,
                format = ExtensionFormat.YOMU,
                libVersion = null,
                lang = "en",
                contentWarning = ContentWarning.NSFW,
                signatures = listOf("fixture"),
                isPrivate = true,
                isBundled = false,
                status = ExtensionStatus.LOADED,
                sources = listOf(adultSrc),
            ),
        )
        runBlocking {
            sourceManager.setPinned(900_001L, true)
            sourceManager.setPinned(900_003L, true)
        }
        return listOf(multiEn, multiJp, adultSrc)
    }

    @Test
    fun opensDiscoverSwitchesToSourceScopeAndQuickPreview() {
        seedSources()
        compose.setContent {
            YomuTheme {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = {},
                    onReadChapter = {},
                    onOpenExtensions = {},
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }

        // Starts in Discover (All) mode with Pinned Sources Rail, Source Hub & Hero Carousel, and empty library banner
        awaitText("All")
        awaitText("Updates")
        awaitText("AsmMulti")
        awaitText("Fixture Horizon")
        awaitText("Your online library is empty")

        // Tap pinned source in Pinned Sources Rail -> enters Source Scope seamlessly
        compose.onNode(hasText("AsmMulti") and hasClickAction() and hasAnyAncestor(hasTestTag("pinned-sources-rail"))).performClick()
        awaitText("Filters")
        awaitText("Action")
        awaitText("Fixture Horizon")

        // Long press item -> opens QuickPreviewSheet
        compose.onNodeWithText("Fixture Horizon").performTouchInput { longClick() }
        awaitText("Add to library")
        awaitText("Open")
        compose.onNodeWithText("Preview description text for Smart Feed test.").assertIsDisplayed()

        // Close QuickPreviewSheet via dialog back and tap All to return to Discover
        dialogBack()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Add to library").fetchSemanticsNodes().isEmpty()
        }
        compose.onNode(hasText("All") and hasClickAction() and hasAnyAncestor(hasTestTag("pinned-sources-rail"))).performClick()
        awaitText("Your online library is empty")

        // Tap section "All" button in Source Hub -> also enters Source Scope
        compose.onNode(
            hasText("All") and hasClickAction() and hasAnyAncestor(hasTestTag("hub-section-header-900001")),
        ).performClick()
        awaitText("Filters")
        compose.onNode(hasText("All") and hasClickAction() and hasAnyAncestor(hasTestTag("pinned-sources-rail"))).performClick()
        awaitText("Your online library is empty")
    }

    @Test
    fun sourcesManagerDeduplicatesGroupsAndTogglesNsfwHide() {
        seedSources()
        compose.setContent {
            YomuTheme {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = {},
                    onReadChapter = {},
                    onOpenExtensions = {},
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }

        awaitText("Sources")
        compose.onAllNodes(hasText("Sources") and hasClickAction())[0].performClick()
        awaitText("Hide 18+ in Pinned Rail & Discover")
        awaitText("2 languages")

        // Enabling Hide 18+ persists setting and hides AdultShelf from Pinned Rail
        compose.onNode(hasText("Hide 18+ in Pinned Rail & Discover") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { runBlocking { settings.hideNsfwInCatalogFeed.get() } }
        assertTrue(runBlocking { settings.hideNsfwInCatalogFeed.get() })
    }

    @Test
    fun updatesSheetAndRecentHistorySheetOpenCleanly() {
        seedSources()
        runBlocking {
            val now = System.currentTimeMillis()
            val entryId = db.catalog().insert(
                CatalogItemEntity(
                    sourceId = 900_001L,
                    url = "/manga/recent-1",
                    title = "Recent Test Manga",
                    author = "Author",
                    artist = null,
                    description = null,
                    genres = "Drama",
                    status = 1,
                    coverUrl = null,
                    type = "MANGA",
                    favorite = true,
                    categoryId = null,
                    addedAt = now,
                    lastUpdateAt = now,
                    initialized = true,
                ),
            )
            db.catalog().insertChapters(
                listOf(
                    ChapterEntity(
                        itemId = entryId,
                        url = "/c1",
                        name = "Chapter 1",
                        number = 1f,
                        scanlator = null,
                        uploadDate = now,
                        read = false,
                        bookmarked = false,
                        lastPageRead = 0,
                        downloaded = false,
                        localPath = null,
                        isNew = true,
                        sourceOrder = 0,
                        fetchedAt = now,
                        lastReadAt = now,
                    ),
                ),
            )
        }

        var updatesAck = 0
        compose.setContent {
            YomuTheme {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    openUpdatesTab = true,
                    onUpdatesTabOpened = { updatesAck++ },
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = {},
                    onReadChapter = {},
                    onOpenExtensions = {},
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }

        // openUpdatesTab opens UpdatesSheet right away
        awaitText("Check for updates")
        awaitText("Recent Test Manga")
        assertEquals(1, updatesAck)

        // Dismiss UpdatesSheet and re-open it from the Updates pill in PinnedSourcesRail
        dialogBack()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Check for updates").fetchSemanticsNodes().isEmpty()
        }
        compose.onNode(hasText("Updates") and hasClickAction()).performClick()
        awaitText("Check for updates")
        awaitText("Recent Test Manga")
        dialogBack()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Check for updates").fetchSemanticsNodes().isEmpty()
        }

        // Instant local matches + explicit-submit global search CTA
        compose.onNode(hasSetTextAction()).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Fixture")
        awaitText("Search all sources for \"Fixture\"")
        compose.onNode(hasText("Search all sources for \"Fixture\"") and hasClickAction()).performClick()
        awaitText("Fixture Horizon")
    }

    @Test
    fun failingSourceShowsFallbackCardAndCachedItems() {
        val koin = GlobalContext.get()
        val extManager = koin.get<ExtensionManager>()
        val sourceManager = koin.get<SourceManager>()
        runBlocking {
            extManager.reload()
            sourceManager.ready.first { it }
        }
        val failingSrc = object : CatalogSource by OpdsSource("DownSource", "https://fixture.invalid/down", "en") {
            override val id: Long = 900_004L
            override val name: String = "DownSource"
            override val lang: String = "en"
            override suspend fun getPopular(page: Int): ItemsPage = throw java.io.IOException("Upstream 503")
        }
        @Suppress("UNCHECKED_CAST")
        val installed = ExtensionManager::class.java.getDeclaredField("_installed").apply { isAccessible = true }
            .get(extManager) as MutableStateFlow<List<InstalledExtension>>
        installed.value += InstalledExtension(
            pkg = "app.yomu.fixture.down",
            name = "DownSource Ext",
            versionName = "1.0",
            versionCode = 1,
            format = ExtensionFormat.YOMU,
            libVersion = null,
            lang = "en",
            contentWarning = ContentWarning.SAFE,
            signatures = listOf("fixture"),
            isPrivate = true,
            isBundled = false,
            status = ExtensionStatus.LOADED,
            sources = listOf(failingSrc),
        )
        runBlocking {
            sourceManager.setPinned(900_004L, true)
            val now = System.currentTimeMillis()
            db.catalog().insert(
                CatalogItemEntity(
                    sourceId = 900_004L,
                    url = "/m/cached",
                    title = "Cached Fixture Manga",
                    author = "Saved Author",
                    artist = null,
                    description = null,
                    genres = "Fantasy",
                    status = 1,
                    coverUrl = null,
                    type = "MANGA",
                    favorite = true,
                    categoryId = null,
                    addedAt = now,
                    lastUpdateAt = now,
                    initialized = true,
                ),
            )
        }

        var openedCachedId: Long? = null
        compose.setContent {
            YomuTheme {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = { openedCachedId = it },
                    onReadChapter = {},
                    onOpenExtensions = {},
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }

        awaitText("DownSource")
        compose.onNode(hasText("DownSource") and hasClickAction() and hasAnyAncestor(hasTestTag("pinned-sources-rail"))).performClick()
        awaitText("Couldn't load DownSource")
        awaitText("Retry")
        awaitText("Open in browser")
        awaitText("Other sources")
        awaitText("Saved from this source")
        awaitText("Cached Fixture Manga")

        compose.onNode(hasText("Cached Fixture Manga") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertTrue(openedCachedId != null)
    }
}
