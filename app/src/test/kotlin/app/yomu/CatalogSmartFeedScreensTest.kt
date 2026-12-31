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
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.swipe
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
import app.yomu.data.source.AvailableExtension
import app.yomu.data.source.ExtensionUpdate
import app.yomu.data.source.ContentWarning
import app.yomu.data.source.ExtensionFormat
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.ExtensionStatus
import app.yomu.data.source.InstalledExtension
import app.yomu.data.source.SourceManager
import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.catalog.SearchTagsLayout
import app.yomu.domain.catalog.SourcesListLayout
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
            settings.catalogSourcesLayout.set(SourcesListLayout.LIST)
            settings.catalogSourcesGrid.set(false)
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

    private fun seedSources(extraBooks: Int = 0): List<CatalogSource> {
        val connectivity = checkNotNull(compose.activity.getSystemService(android.net.ConnectivityManager::class.java))
        val capabilities = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        org.robolectric.Shadows.shadowOf(capabilities).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        org.robolectric.Shadows.shadowOf(connectivity).setNetworkCapabilities(checkNotNull(connectivity.activeNetwork), capabilities)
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
            override fun getFilterList(): FilterList = FilterList(
                listOf(Filter.TriState("Action"), Filter.CheckBox("Completed")) +
                    List(10) { Filter.TriState("Genre $it") },
            )
            override suspend fun getPopular(page: Int): ItemsPage = ItemsPage(
                listOf(
                    SItem(
                        url = "/manga/fixture-1",
                        title = "Fixture Horizon",
                        author = "Kenji",
                        lastChapter = "42.5",
                        description = "Preview description text for Smart Feed test.",
                        genres = listOf("Action", "Adventure"),
                        type = SourceContent.MANGA,
                    ),
                ) + List(extraBooks) { SItem(url = "/extra/$it", title = "Extra book $it") },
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
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun sourceListShowsLatestChapterWithoutSuggestedFilters() {
        runBlocking {
            GlobalContext.get().get<app.yomu.core.datastore.AppSettings>().catalogSourceViewLayout
                .set(app.yomu.domain.catalog.SourceViewLayout.LIST)
        }
        seedSources(extraBooks = 36)
        compose.setContent {
            YomuTheme(forceDark = true) {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = {},
                    onReadChapter = {},
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }
        val rail = hasAnyAncestor(hasTestTag("pinned-sources-rail"))
        val source = hasText("Fixture Books") and hasClickAction() and rail
        compose.awaitNode(source)
        compose.onNode(source).performClick()
        awaitText("Filters")
        awaitText("Fixture Horizon")
        compose.waitForIdle()
        awaitText("Last ch. 42.5")
        compose.onNodeWithText("Action").assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/source_chapter_list.png")
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun sourceToolbarStaysReachableAndOnlyAppliedFiltersAreShown() {
        seedSources(extraBooks = 36)
        compose.setContent {
            YomuTheme(forceDark = true) {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = {},
                    onReadChapter = {},
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }
        val rail = hasAnyAncestor(hasTestTag("pinned-sources-rail"))
        val source = hasText("Fixture Books") and hasClickAction() and rail
        compose.awaitNode(source)
        compose.onNode(source).performClick()
        awaitText("Filters")
        awaitText("Fixture Horizon")
        compose.waitForIdle()
        val books = compose.onNode(hasScrollToIndexAction() and androidx.compose.ui.test.hasAnyDescendant(hasText("Fixture Horizon")))
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/source_scope.png")
        // Scroll down to collapse the SourceScope top bar into compact inline actions.
        books.performScrollToIndex(15)
        compose.onRoot().performTouchInput {
            swipe(Offset(centerX, height * 0.78f), Offset(centerX, height * 0.42f), durationMillis = 400)
        }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        compose.onNodeWithText("Extra book 20").assertIsDisplayed()
        compose.onNodeWithContentDescription("Filters").assertIsDisplayed()
        compose.onNodeWithContentDescription("Search in Fixture Books").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/source_scope_scrolled.png")
        // Small upward scroll mid-list keeps the header compact.
        compose.onRoot().performTouchInput {
            swipe(Offset(centerX, height * 0.48f), Offset(centerX, height * 0.56f), durationMillis = 300)
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Filters").assertIsDisplayed()
        // Returning to the top expands the SourceScope toolbar cleanly.
        compose.onNode(hasScrollToIndexAction() and androidx.compose.ui.test.hasAnyDescendant(hasText("Extra book 20")))
            .performScrollToIndex(0)
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        compose.onNodeWithText("Filters").assertIsDisplayed()
        compose.onNodeWithText("Action").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextInput("Fixture")
        compose.onNodeWithContentDescription("Close").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithText("Filters").assertIsDisplayed()
        compose.onNodeWithText("Action").assertDoesNotExist()
        compose.onNodeWithText("Filters").performClick()
        awaitText("Apply")
        val dialog = androidx.compose.ui.test.isDialog()
        compose.onNode(dialog).captureRoboImage("build/outputs/roborazzi/source_sheet.png")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(dialog)).performTextInput("Genre 8")
        compose.onNode(hasText("Genre 8") and !hasSetTextAction() and hasAnyAncestor(dialog)).performClick()
        compose.onNodeWithText("Apply").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Genre 8").assertIsDisplayed()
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
        compose.onNodeWithText("Action").assertDoesNotExist()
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
        val banner = compose.onNodeWithText("Your online library is empty")
        val before = banner.getUnclippedBoundsInRoot().top
        val drag = 52.dp
        compose.onRoot().performTouchInput {
            down(Offset(centerX, height * 0.74f))
            moveBy(Offset(0f, -drag.toPx()))
        }
        // Keep the finger still until the header settles, excluding fling from the measurement.
        compose.mainClock.advanceTimeBy(600)
        val displacement = before - banner.getUnclippedBoundsInRoot().top
        compose.onRoot().performTouchInput { up() }
        assertTrue("Header moved the feed by $displacement during a $drag drag", displacement <= drag + 1.dp)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Search catalog…").assertIsDisplayed()
        val collapsedBounds = pinned.assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Pinned rail should stay visible and tuck upward when search collapses", collapsedBounds.top < original.top)
        assertTrue("the feed should have scrolled", feedOffset() > 0f)
        compose.runOnIdle { selected.value = false }
        compose.waitForIdle()
        compose.runOnIdle { selected.value = true }
        compose.waitForIdle()
        assertEquals(0f, feedOffset(), 0f)
        assertEquals(original, pinned.assertIsDisplayed().getUnclippedBoundsInRoot())
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun sourcesReviewExtensionUpdatesWithoutInstallingOnOpen() {
        seedSources()
        val manager = GlobalContext.get().get<ExtensionManager>()
        val installed = manager.installed.value.single { it.pkg == "app.yomu.fixture.multi" }
        val candidate = AvailableExtension(
            storeUrl = "https://fixture.invalid/index.json", storeName = "Fixture",
            name = installed.name, pkg = installed.pkg, apkUrl = "https://fixture.invalid/test.apk",
            iconUrl = null, lang = "all", versionCode = 2, versionName = "2.0", libVersion = null,
            contentWarning = ContentWarning.SAFE, sources = emptyList(),
        )
        @Suppress("UNCHECKED_CAST")
        val updates = ExtensionManager::class.java.getDeclaredField("_updates").apply { isAccessible = true }
            .get(manager) as MutableStateFlow<List<ExtensionUpdate>>
        // The Updates pane only offers bulk review when at least one repository is active.
        @Suppress("UNCHECKED_CAST")
        val stores = ExtensionManager::class.java.getDeclaredField("_stores").apply { isAccessible = true }
            .get(manager) as MutableStateFlow<List<app.yomu.data.source.StoreState>>
        stores.value = listOf(app.yomu.data.source.StoreState(
            url = candidate.storeUrl, name = "Fixture", badge = null, signingKey = null, website = null,
            addedAt = 1L, extensionCount = 1, error = null,
        ))
        updates.value = listOf(ExtensionUpdate(installed, candidate))
        compose.setContent {
            YomuTheme(forceDark = false) {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> }, onOpenTitle = {}, onReadChapter = {},
                    onAddSource = {}, onOpenDownloads = {}, onOpenLibrary = {},
                )
            }
        }
        awaitText("Sources")
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Sources", substring = true).performClick()
        awaitText("Fixture Books")
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Update").performClick()
        awaitText("Update all")
        compose.onNodeWithText("Update all").performClick()
        compose.awaitText("Fixture Books Ext · 2.0", timeoutMillis = 8_000)
        compose.onNodeWithText("Update · 1").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(manager.installing.value.isEmpty())
        assertEquals(1, updates.value.size)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun sourcesManagerDeduplicatesGroupsWithSafeContentOnly() {
        seedSources()
        var linkOpened = false
        compose.setContent {
            YomuTheme {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = {},
                    onReadChapter = {},
                    onAddSource = { linkOpened = true },
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }

        awaitText("Sources")
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Sources", substring = true).performClick()
        awaitText("Fixture Books")
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/catalog_sources_tab.png")
        compose.onNodeWithText("Hide 18+ in Pinned Rail & Discover").assertDoesNotExist()

        compose.onNodeWithText("Fixture Books").performTouchInput {
            swipe(Offset(left + 40.dp.toPx(), centerY), Offset(left + 144.dp.toPx(), centerY))
        }
        compose.awaitNode(hasTestTag("catalog-discover"))
        compose.mainClock.advanceTimeBy(500)
        compose.onNode(hasTestTag("catalog-discover")).performScrollToKey("src-900001-POPULAR")
        awaitText("Fixture Horizon")
        val covers = compose.onAllNodesWithText("Fixture Horizon")
        covers[covers.fetchSemanticsNodes().lastIndex].performTouchInput {
            swipe(Offset(width * 0.9f, centerY), Offset(width * 0.9f - 80.dp.toPx(), centerY))
        }
        compose.awaitNode(hasText("Mine"), timeoutMillis = 8_000)
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Discover", substring = true).performTouchInput {
            swipe(center, center + Offset(140.dp.toPx(), 0f))
        }
        compose.mainClock.advanceTimeBy(500)
        compose.awaitNode(hasTestTag("catalog-discover"))
        compose.onRoot().performTouchInput {
            swipe(Offset(width * 0.82f, height * 0.03f), Offset(width * 0.18f, height * 0.03f))
        }
        compose.awaitNode(hasText("Mine"), timeoutMillis = 8_000)
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Add").performClick()
        awaitText("Import")
        compose.onNodeWithText("Import").performClick()
        awaitText("Source link")
        compose.onNodeWithText("Repository").performClick()
        compose.onNodeWithText("Auto").performClick()
        compose.onNodeWithText("OPDS").performClick()
        compose.onNodeWithContentDescription("Continue").assertIsDisplayed()
        assertTrue(!linkOpened)
        dialogBack()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Mine").performClick()
        compose.awaitNode(hasText("Manage") and hasClickAction())
        compose.onNodeWithText("Manage").performClick()
        compose.onNodeWithContentDescription("Installed extensions").performClick()
        compose.awaitNode(hasText("Manga", substring = true))
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Repositories").assertDoesNotExist()
        dialogBack()
        compose.mainClock.advanceTimeBy(600)
        assertEquals(ContentPreference.SAFE, runBlocking { settings.contentPreference.get() })
        assertTrue(runBlocking { settings.hideNsfwInCatalogFeed.get() })
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun updatesSheetAndRecentHistorySheetOpenCleanly() {
        seedSources()
        runBlocking {
            settings.sourceSearchHistory.set(listOf("First query", "Second query"))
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
        compose.onNodeWithText("Search catalog…").performClick()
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
        awaitText("First query")
        compose.onNodeWithContentDescription("Remove “First query” from search history").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("First query").fetchSemanticsNodes().isEmpty() }
        assertEquals(listOf("Second query"), runBlocking { settings.sourceSearchHistory.get() })
        compose.onNodeWithText("Clear all").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Second query").fetchSemanticsNodes().isEmpty() }
        assertTrue(runBlocking { settings.sourceSearchHistory.get() }.isEmpty())
        filter.performClick()
        awaitText("Genres and tags")
        compose.onNode(hasText("Isekai") and hasAnyAncestor(androidx.compose.ui.test.isDialog())).performClick()
        awaitText("Apply · 1")
        compose.onNode(androidx.compose.ui.test.isDialog()).captureRoboImage("build/outputs/roborazzi/catalog_tags_groups.png")
        val resetBounds = compose.onNodeWithContentDescription("Reset").getUnclippedBoundsInRoot()
        fun verifyActionColumn(layout: String) {
            val button = compose.onNodeWithContentDescription(layout)
            val bounds = button.getUnclippedBoundsInRoot()
            assertEquals(resetBounds.left, bounds.left)
            assertEquals(resetBounds.right, bounds.right)
            button.performClick()
        }
        verifyActionColumn("Groups")
        compose.waitUntil(5_000) { runBlocking { settings.catalogSearchTagsLayout.get() } == SearchTagsLayout.GRID }
        awaitText("Isekai")
        compose.onNode(androidx.compose.ui.test.isDialog()).captureRoboImage("build/outputs/roborazzi/catalog_tags_grid.png")
        verifyActionColumn("Grid")
        compose.waitUntil(5_000) { runBlocking { settings.catalogSearchTagsLayout.get() } == SearchTagsLayout.CHIPS }
        awaitText("Isekai")
        compose.onNode(androidx.compose.ui.test.isDialog()).captureRoboImage("build/outputs/roborazzi/catalog_tags_chips.png")
        verifyActionColumn("Chips")
        compose.waitUntil(5_000) { runBlocking { settings.catalogSearchTagsLayout.get() } == SearchTagsLayout.LIST }
        awaitText("Isekai")
        compose.onNode(androidx.compose.ui.test.isDialog()).captureRoboImage("build/outputs/roborazzi/catalog_tags_list.png")
        verifyActionColumn("List")
        compose.waitUntil(5_000) { runBlocking { settings.catalogSearchTagsLayout.get() } == SearchTagsLayout.GROUPS }
        val inFilters = hasAnyAncestor(androidx.compose.ui.test.isDialog()) and hasClickAction()
        for (label in listOf("Filters", "Manga", "Novels", "Strict tag matching")) {
            val option = hasText(label) and inFilters
            compose.awaitNode(option, timeoutMillis = 8_000)
            compose.onNode(option).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            compose.mainClock.advanceTimeBy(500)
        }
        awaitText("Apply · 4")
        compose.onNodeWithText("Saved").performClick()
        compose.onNodeWithText("Save filters").performClick()
        awaitText("Save these filters as")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(androidx.compose.ui.test.isDialog())).performTextInput("Weekend")
        compose.onNodeWithText("OK").performClick()
        awaitText("Weekend")
        assertEquals(setOf("isekai"), runBlocking { settings.catalogSearchPresets.get() }.single().tags)
        assertTrue(runBlocking { settings.catalogSearchPresets.get() }.single().strictTags)
        assertEquals(setOf("MANGA", "NOVEL"), runBlocking { settings.catalogSearchPresets.get() }.single().formats)
        compose.onNodeWithContentDescription("Reset").performClick()
        compose.onNodeWithText("Weekend").performClick()
        awaitText("Apply · 4")
        compose.onNodeWithText("Saved").performClick()
        compose.onNodeWithContentDescription("Delete template “Weekend”").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Weekend").fetchSemanticsNodes().isEmpty() }
        assertTrue(runBlocking { settings.catalogSearchPresets.get() }.isEmpty())
        compose.onNodeWithContentDescription("Reset").performClick()
        compose.onNodeWithText("Apply").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("Reset") and isEnabled()).fetchSemanticsNodes().isEmpty() }
        filter.performClick()
        awaitText("Genres and tags")
        compose.onNodeWithText("Isekai").performClick()
        awaitText("Apply · 1")
        dialogBack()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("Reset") and isEnabled()).fetchSemanticsNodes().isEmpty() }
        filter.performClick()
        awaitText("Genres and tags")
        compose.onNodeWithText("Apply").assertIsDisplayed()
        compose.onNodeWithText("Filters").performClick()
        awaitText("Pinned")
        compose.onNode(androidx.compose.ui.test.isDialog()).captureRoboImage("build/outputs/roborazzi/catalog_filters.png")
        compose.onNode(hasText("Pinned") and hasClickAction()).performClick()
        compose.awaitNode(hasContentDescription("Reset") and isEnabled())
        compose.onNodeWithContentDescription("Reset").performClick()
        compose.onNodeWithText("Apply").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("Reset") and isEnabled()).fetchSemanticsNodes().isEmpty() }
        filter.performClick()
        awaitText("Genres and tags")
        compose.onNode(hasText("Isekai") and hasAnyAncestor(androidx.compose.ui.test.isDialog())).performClick()
        compose.onNodeWithText("Apply · 1").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.isDialog()).fetchSemanticsNodes().isEmpty() }
        awaitText("Isekai")
        val applied = compose.onNodeWithText("Isekai").getUnclippedBoundsInRoot()
        val scopes = compose.onNode(hasText("History") and hasClickAction()).getUnclippedBoundsInRoot()
        assertTrue("Applied tags belong below the scopes", applied.top >= scopes.bottom)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/catalog_applied_tag.png")
        filter.performClick()
        awaitText("Genres and tags")
        compose.onNodeWithContentDescription("Reset").performClick()
        compose.onNodeWithText("Apply").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.isDialog()).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("History").performClick()
        compose.onNodeWithContentDescription("Filters").assertIsDisplayed()
        compose.onNodeWithText("Global").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        awaitText("Fixture Books")
        compose.onNodeWithText("Search catalog…").performClick()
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
    fun radialMenuWorksInSourcesTabAndOnDiscoverHoldDragRelease() {
        seedSources()
        var openedTitleCount = 0
        compose.setContent {
            YomuTheme {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = { openedTitleCount++ },
                    onReadChapter = {},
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

        // The full-page Sources tab keeps the radial shortcuts available.
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Sources", substring = true).performClick()
        awaitText("Mine")
        awaitText("Fixture Books")
        compose.onNodeWithText("Fixture Books").performTouchInput {
            longClick(Offset(left + 80f, centerY))
        }
        awaitText("Open")
        awaitText("Unpin")
        compose.onNode(hasText("Unpin") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun sourcesTabSupportsAllViewLayoutsAndPersistsSelection() {
        seedSources()
        compose.setContent {
            YomuTheme {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = {},
                    onReadChapter = {},
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }

        awaitText("Sources")
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Sources", substring = true).performClick()
        awaitText("Fixture Books")
        fun selectLayout(label: String, layout: SourcesListLayout) {
            compose.onNodeWithContentDescription("Sort and filter sources").performClick()
            awaitText("View")
            compose.onNodeWithText(label).performClick()
            compose.waitUntil(5_000) {
                runBlocking {
                    settings.catalogSourcesLayout.get() == layout &&
                        settings.catalogSourcesGrid.get() == (layout == SourcesListLayout.GRID)
                }
            }
            compose.onNodeWithText("Done").performClick()
            compose.mainClock.advanceTimeBy(600)
            compose.waitForIdle()
            compose.onNodeWithText("Fixture Books", substring = true).assertIsDisplayed()
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/catalog_sources_${layout.name.lowercase()}.png")
        }
        val switch = compose.onNodeWithContentDescription("Change source layout")
        val layoutLabels = mapOf(
            SourcesListLayout.COMPACT to "Compact",
            SourcesListLayout.CARDS to "Cards",
            SourcesListLayout.GRID to "Grid",
            SourcesListLayout.LIST to "List",
        )
        for ((mode, label) in layoutLabels) {
            switch.assertIsDisplayed().performClick()
            // Wait for both DataStore persistence and UI recomposition so the next click never cycles from a stale ordinal.
            compose.waitUntil(5_000) { runBlocking { settings.catalogSourcesLayout.get() == mode } }
            compose.awaitNode(hasContentDescription("Change source layout") and androidx.compose.ui.test.hasStateDescription(label))
            compose.waitForIdle()
        }
        selectLayout("Compact", SourcesListLayout.COMPACT)
        selectLayout("Cards", SourcesListLayout.CARDS)
        selectLayout("Grid", SourcesListLayout.GRID)
        selectLayout("List", SourcesListLayout.LIST)
        compose.onNodeWithText("2 languages", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Extension").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h740dp-xhdpi")
    fun sourceFilterFooterClearsLastRowAtLargeFont() {
        org.robolectric.RuntimeEnvironment.setFontScale(2f)
        seedSources()
        compose.setContent {
            YomuTheme(forceDark = false) {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> }, onOpenTitle = {}, onReadChapter = {},
                    onAddSource = {}, onOpenDownloads = {}, onOpenLibrary = {},
                )
            }
        }
        compose.awaitText("Источники", timeoutMillis = 10_000)
        compose.onNodeWithContentDescription("Источники", substring = true).performClick()
        compose.mainClock.advanceTimeBy(700)
        compose.onNodeWithContentDescription("Сортировка и фильтры источников").performClick()
        compose.awaitText("Готово", timeoutMillis = 10_000)
        val done = compose.onNodeWithText("Готово").assertIsDisplayed()
        val before = done.getUnclippedBoundsInRoot().top
        val lastLabel = "Показать все скрытые источники"
        val list = compose.onNode(hasScrollAction() and androidx.compose.ui.test.hasAnyDescendant(hasText(lastLabel)))
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10000f) }
        compose.waitForIdle()
        val last = compose.onNodeWithText(lastLabel).assertIsDisplayed()
        assertTrue(last.getUnclippedBoundsInRoot().bottom <= done.getUnclippedBoundsInRoot().top)
        assertEquals(before, done.getUnclippedBoundsInRoot().top)
        done.performClick()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w320dp-h740dp-xhdpi")
    fun sourceToolbarWrapsCleanlyAtLargeFont() {
        org.robolectric.RuntimeEnvironment.setFontScale(2f)
        seedSources(extraBooks = 6)
        compose.setContent {
            YomuTheme(forceDark = true) {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = {},
                    onReadChapter = {},
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }
        val rail = hasAnyAncestor(hasTestTag("pinned-sources-rail"))
        val source = hasText("Fixture Books") and hasClickAction() and rail
        compose.awaitNode(source)
        compose.onNode(source).performClick()
        awaitText("Filters")
        awaitText("Fixture Horizon")
        compose.waitForIdle()
        val filters = compose.onNodeWithText("Filters").assertIsDisplayed()
        val sort = compose.onNodeWithText("Popular").assertIsDisplayed()
        val lang = compose.onNode(hasText("EN") and !hasAnyAncestor(hasTestTag("pinned-sources-rail"))).assertIsDisplayed()
        val layout = compose.onNode(androidx.compose.ui.test.hasContentDescription("3-column grid") and hasClickAction()).assertIsDisplayed()
        assertTrue(filters.getUnclippedBoundsInRoot().let { it.bottom - it.top } >= 48.dp)
        assertTrue(sort.getUnclippedBoundsInRoot().let { it.bottom - it.top } >= 48.dp)
        assertTrue(lang.getUnclippedBoundsInRoot().let { it.bottom - it.top } >= 48.dp)
        layout.assertTouchHeightIsEqualTo(48.dp)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/source_scope_large_font.png")
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun sourcesManagerShowsRecentSectionWithoutDuplicates() {
        seedSources(extraBooks = 2)
        val koin = GlobalContext.get()
        val extManager = koin.get<ExtensionManager>()
        val sourceManager = koin.get<SourceManager>()
        val recentSrc = object : CatalogSource by OpdsSource("Recent Fixture", "https://fixture.invalid/recent", "en") {
            override val id: Long = 900_101L
            override val name: String = "Recent Fixture"
            override val lang: String = "en"
        }
        val activeSrc = object : CatalogSource by OpdsSource("Fresh Fixture", "https://fixture.invalid/fresh", "en") {
            override val id: Long = 900_102L
            override val name: String = "Fresh Fixture"
            override val lang: String = "en"
        }
        @Suppress("UNCHECKED_CAST")
        val installed = ExtensionManager::class.java.getDeclaredField("_installed").apply { isAccessible = true }
            .get(extManager) as MutableStateFlow<List<InstalledExtension>>
        installed.value += InstalledExtension(
            pkg = "app.yomu.fixture.recent",
            name = "Recent Fixture Ext",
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
            sources = listOf(recentSrc, activeSrc),
        )
        runBlocking {
            sourceManager.touch(recentSrc.id)
            settings.catalogSourceFilter.set(app.yomu.domain.catalog.SourceListFilter(kinds = setOf("EXTENSION")))
        }
        compose.setContent {
            YomuTheme(forceDark = true) {
                CatalogSmartFeedScreen(
                    viewModel = koinViewModel<CatalogSmartFeedViewModel>(),
                    onOpenNavigation = { _, _, _ -> },
                    onOpenTitle = {},
                    onReadChapter = {},
                    onOpenDownloads = {},
                    onOpenLibrary = {},
                )
            }
        }
        val sourcesTab = androidx.compose.ui.test.hasContentDescription("Sources", substring = true) and hasClickAction()
        compose.awaitNode(sourcesTab)
        compose.onNode(sourcesTab).performClick()
        awaitText("Recently used")
        assertEquals(1, compose.onAllNodesWithText("Recent Fixture").fetchSemanticsNodes().size)
        val verticalList = hasScrollToIndexAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(
            androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange,
        )
        if (compose.onAllNodesWithText("Active").fetchSemanticsNodes().isEmpty()) {
            compose.onNode(verticalList).performScrollToNode(hasText("Active"))
            compose.waitForIdle()
        }
        awaitText("Active")
        if (compose.onAllNodesWithText("Recently used").fetchSemanticsNodes().isNotEmpty()) {
            val recentHeaderTop = compose.onNodeWithText("Recently used").getUnclippedBoundsInRoot().top
            val activeHeaderTop = compose.onNodeWithText("Active").getUnclippedBoundsInRoot().top
            assertTrue("Recently used must appear above Active", recentHeaderTop < activeHeaderTop)
        }
        if (compose.onAllNodesWithText("Fresh Fixture").fetchSemanticsNodes().isEmpty()) {
            compose.onNode(verticalList).performScrollToNode(hasText("Fresh Fixture"))
            compose.waitForIdle()
        }
        compose.onNodeWithText("Fresh Fixture").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/sources_recent_section.png")
    }
}
