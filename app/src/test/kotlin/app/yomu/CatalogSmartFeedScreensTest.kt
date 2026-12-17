package app.yomu

import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.ChapterEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.RADIAL_BUTTON_DP
import app.yomu.core.ui.components.RADIAL_DISC_MARGIN_DP
import app.yomu.core.ui.components.radialRadiusDp
import app.yomu.core.ui.components.wheelCenter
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
            settings.contentPreference.set(ContentPreference.SAFE)
            settings.hideNsfwInCatalogFeed.set(true)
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

        val multiEn = object : CatalogSource by OpdsSource("Fixture Books", "https://fixture.invalid/asm-en", "en") {
            override val id: Long = 900_001L
            override val name: String = "Fixture Books"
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
            override suspend fun getLatest(page: Int): ItemsPage = getPopular(page)
            override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage = getPopular(page)
        }

        val multiJp = object : CatalogSource by OpdsSource("Fixture Books", "https://fixture.invalid/asm-jp", "ja") {
            override val id: Long = 900_002L
            override val name: String = "Fixture Books"
            override val lang: String = "ja"
        }

        @Suppress("UNCHECKED_CAST")
        val installed = ExtensionManager::class.java.getDeclaredField("_installed").apply { isAccessible = true }
            .get(extManager) as MutableStateFlow<List<InstalledExtension>>
        installed.value += listOf(
            InstalledExtension(
                pkg = "app.yomu.fixture.multi",
                name = "Fixture Books Ext",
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
        )
        runBlocking {
            sourceManager.setPinned(900_001L, true)
        }
        return listOf(multiEn, multiJp)
    }

    @Test
    fun opensDiscoverSwitchesToSourceScopeAndRadialMenu() {
        val selected = androidx.compose.runtime.mutableStateOf(true)
        val openedTitles = mutableListOf<Long>()
        seedSources()
        compose.setContent {
            YomuTheme {
                CatalogSmartFeedScreen(
                    tabSelected = selected.value,
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = { openedTitles += it },
                    onReadChapter = {},
                    onOpenExtensions = {},
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }

        fun feedOffset() = compose.onNode(hasTestTag("catalog-discover")).fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value()
        fun checkDiscoverStart() {
            compose.awaitNode(hasTestTag("catalog-discover"))
            assertEquals(0f, feedOffset(), 0f)
            compose.onNode(hasTestTag("catalog-discover")).performScrollToNode(hasText("Your online library is empty"))
            compose.onNodeWithText("Your online library is empty").assertIsDisplayed()
        }

        // Starts in Discover (All) mode with Pinned Sources Rail, Source Hub & Hero Carousel, and empty library banner
        awaitText("All")
        compose.onNode(hasText("Updates") and hasAnyAncestor(hasTestTag("pinned-sources-rail"))).assertDoesNotExist()
        awaitText("Fresh picks")
        compose.onNode(hasText("Shuffle") and hasClickAction()).assertIsDisplayed().performClick()
        awaitText("Fixture Books")
        awaitText("Your online library is empty")

        val rail = hasClickAction() and hasAnyAncestor(hasTestTag("pinned-sources-rail"))
        for (label in listOf("All", "Fixture Books")) {
            compose.onNode(hasText(label) and rail).assertHeightIsEqualTo(36.dp).assertTouchHeightIsEqualTo(48.dp)
        }

        // Long press pinned source chip -> opens RadialMenu
        compose.onNode(hasText("Fixture Books") and rail).performTouchInput { longClick() }
        awaitText("Source")
        compose.onNodeWithContentDescription("Close").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        // Tap pinned source in Pinned Sources Rail -> enters Source Scope seamlessly
        compose.onNode(hasText("Fixture Books") and hasClickAction() and hasAnyAncestor(hasTestTag("pinned-sources-rail"))).performClick()
        awaitText("Filters")
        awaitText("Action")
        awaitText("Fixture Horizon")

        // Long press item -> opens RadialMenu with "Open" directly instead of redundant "Info" / QuickPreviewSheet
        compose.onNodeWithText("Fixture Horizon").performTouchInput { longClick() }
        awaitText("Open")
        awaitText("Save")
        compose.onNode(hasText("Info") and hasClickAction()).assertDoesNotExist()
        compose.onNode(hasText("Add to library") and hasClickAction()).assertDoesNotExist()

        // Choose "Open" in RadialMenu -> opens TitleScreen directly (no duplicate bottom sheet)
        compose.onNode(hasText("Open") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.awaitCondition { openedTitles.isNotEmpty() }
        assertTrue(openedTitles.isNotEmpty())
        compose.onNodeWithText("Preview description text for Smart Feed test.").assertDoesNotExist()

        // Tap All to return to Discover
        compose.onNode(hasText("All") and hasClickAction() and hasAnyAncestor(hasTestTag("pinned-sources-rail"))).performClick()
        checkDiscoverStart()

        compose.onNode(hasTestTag("catalog-discover")).performScrollToKey("src-900001-POPULAR")
        awaitText("Fixture Horizon")

        // Long press item on Discover -> also opens RadialMenu directly without "Info"
        val discoverHorizon = compose.onAllNodesWithText("Fixture Horizon")
        discoverHorizon[discoverHorizon.fetchSemanticsNodes().lastIndex].performTouchInput { longClick() }
        awaitText("Open")
        compose.onNode(hasText("Info") and hasClickAction()).assertDoesNotExist()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        // Tap section "All" button in Source Hub -> also enters Source Scope
        compose.onNode(
            hasText("All") and hasClickAction() and hasAnyAncestor(hasTestTag("hub-section-header-900001-POPULAR")),
        ).performClick()
        awaitText("Filters")
        compose.onNode(hasText("All") and hasClickAction() and hasAnyAncestor(hasTestTag("pinned-sources-rail"))).performClick()
        checkDiscoverStart()

        val pinned = compose.onNode(hasText("Fixture Books") and rail)
        val original = pinned.getUnclippedBoundsInRoot()
        compose.onRoot().performTouchInput {
            swipeUp(startY = height * 0.74f, endY = height * 0.42f, durationMillis = 500)
        }
        assertEquals(original, pinned.assertIsDisplayed().getUnclippedBoundsInRoot())
        assertTrue("the feed should have scrolled", feedOffset() > 0f)
        compose.runOnIdle { selected.value = false }
        compose.waitForIdle()
        compose.runOnIdle { selected.value = true }
        compose.waitForIdle()
        assertEquals(0f, feedOffset(), 0f)
        assertEquals(original, pinned.assertIsDisplayed().getUnclippedBoundsInRoot())
    }

    @Test
    fun sourcesManagerDeduplicatesGroupsWithSafeContentOnly() {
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
        awaitText("2 languages")
        compose.onNodeWithText("Hide 18+ in Pinned Rail & Discover").assertDoesNotExist()

        assertEquals(ContentPreference.SAFE, runBlocking { settings.contentPreference.get() })
        assertTrue(runBlocking { settings.hideNsfwInCatalogFeed.get() })
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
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

        // Dismiss UpdatesSheet and re-open it from the overflow menu
        dialogBack()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Check for updates").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNode(hasText("Updates") and hasClickAction()).performClick()
        awaitText("Check for updates")
        awaitText("Recent Test Manga")
        dialogBack()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Check for updates").fetchSemanticsNodes().isEmpty()
        }

        // Instant local matches + explicit-submit global search CTA
        compose.onNode(hasSetTextAction()).performClick()
        awaitText("Global")
        for (label in listOf("Global", "Sources", "History")) {
            compose.onNode(hasText(label) and hasClickAction()).assertIsDisplayed().assertTouchHeightIsEqualTo(48.dp)
        }
        val close = compose.onNodeWithContentDescription("Close").getUnclippedBoundsInRoot()
        val filter = compose.onNodeWithContentDescription("Filters")
        val filterBounds = filter.getUnclippedBoundsInRoot()
        assertEquals(close.left, filterBounds.left)
        assertEquals(close.right, filterBounds.right)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/catalog_search_controls.png")
        filter.performClick()
        awaitText("Pinned")
        compose.onNode(hasText("Pinned") and hasClickAction()).performClick()
        awaitText("Reset")
        compose.onNodeWithText("Reset").performClick()
        compose.onNodeWithText("Reset").assertDoesNotExist()
        compose.onNodeWithText("History").performClick()
        compose.onNodeWithContentDescription("Filters").assertDoesNotExist()
        compose.onNodeWithText("Global").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        awaitText("Fixture Books")
        compose.onNode(hasSetTextAction()).performClick()
        awaitText("Global")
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

    @Test
    fun radialMenuWorksInSourcesManagerSheetAndOnDiscoverHoldDragRelease() {
        seedSources()
        var openedTitleCount = 0
        compose.setContent {
            YomuTheme {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = { openedTitleCount++ },
                    onReadChapter = {},
                    onOpenExtensions = {},
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }

        compose.awaitNode(hasTestTag("catalog-discover"))
        awaitText("Fresh picks")
        compose.onNode(hasTestTag("catalog-discover")).performScrollToKey("src-900001-POPULAR")
        awaitText("Fixture Horizon")

        // Hold, drag to the top "Open" sector of the clamped wheel, and release -> executes Open in one gesture.
        val horizonNodes = compose.onAllNodesWithText("Fixture Horizon")
        val targetBounds = horizonNodes[horizonNodes.fetchSemanticsNodes().lastIndex].fetchSemanticsNode().boundsInRoot
        val rootBounds = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val radiusPx = with(compose.density) { radialRadiusDp(6).toPx() }
        val wheelCenterPos = wheelCenter(
            anchor = targetBounds.center,
            radiusPx = radiusPx,
            buttonPx = with(compose.density) { RADIAL_BUTTON_DP.toPx() },
            marginPx = with(compose.density) { RADIAL_DISC_MARGIN_DP.toPx() },
            widthPx = rootBounds.width,
            heightPx = rootBounds.height,
        )
        val openTarget = Offset(wheelCenterPos.x, (wheelCenterPos.y - radiusPx).coerceAtLeast(16f))
        compose.onRoot().performTouchInput {
            down(targetBounds.center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 200L)
            moveTo(openTarget)
            up()
        }
        compose.awaitCondition { openedTitleCount == 1 }
        assertEquals(1, openedTitleCount)

        // Open Sources Manager sheet and long-press a source row -> opens RadialMenu instead of bottom sheet directly.
        compose.onNode(
            hasText("Sources") and hasClickAction() and hasAnyAncestor(hasTestTag("pinned-sources-rail")),
        ).performClick()
        awaitText("2 languages")
        compose.onNode(hasText("Fixture Books") and hasAnyAncestor(isDialog())).performTouchInput {
            longClick(Offset(left + 80f, centerY))
        }
        awaitText("Open")
        awaitText("Unpin")
        compose.onNode(hasText("Unpin") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
    }
}
