package app.yomu

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.test.core.app.ApplicationProvider
import app.yomu.core.common.SecretCipher
import app.yomu.core.database.BookEntity
import app.yomu.core.database.BookTagCrossRef
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.ReadingSessionEntity
import app.yomu.core.database.TagEntity
import app.yomu.core.database.TrackEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.catalog.MetadataRepository
import app.yomu.data.source.AvailableExtension
import app.yomu.data.source.ContentWarning
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.InstalledExtension
import app.yomu.data.source.StoreState
import app.yomu.data.tracking.Tracker
import app.yomu.data.tracking.TrackerKeys
import app.yomu.data.tracking.TrackerManager
import app.yomu.data.tracking.TrackerStore
import app.yomu.data.tracking.TrackerSynchronizer
import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.catalog.DiscoverOrder
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import app.yomu.feature.catalog.DiscoverSection
import app.yomu.feature.catalog.DiscoverTab
import app.yomu.feature.catalog.DiscoverViewModel
import app.yomu.feature.catalog.GlobalSearchScreen
import app.yomu.feature.catalog.GlobalSearchViewModel
import app.yomu.feature.reader.ReadingStatsPane
import app.yomu.feature.reader.ReadingStatsViewModel
import app.yomu.feature.settings.AppUpdates
import app.yomu.feature.settings.SettingsLinks
import app.yomu.feature.settings.SettingsScreen
import app.yomu.feature.settings.SettingsSection
import app.yomu.feature.settings.SettingsViewModel
import app.yomu.profile.ProfileTrackingViewModel
import app.yomu.profile.TrackingPane
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class DiscoverAndTrackingUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val settings: AppSettings get() = GlobalContext.get().get()
    private val db: YomuDatabase get() = GlobalContext.get().get()

    @Before
    fun reset() = resetScreenState()

    @After
    fun tearDown() {
        stopKoin()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun awaitText(text: String) = compose.awaitText(text)

    @Test
    // Keep the filter chips and both results visible together so absence means filtered out.
    @Config(qualifiers = "w411dp-h1800dp-xhdpi")
    fun discoverTabDisplaysResultsFiltersExtensionsAndHandlesErrorRetry() {
        val koin = GlobalContext.get()
        runBlocking { settings.contentPreference.set(ContentPreference.SAFE) }
        val metadata = mockk<MetadataRepository>(relaxed = true)
        var failTrending = true
        coEvery { metadata.browseDiscover(DiscoverOrder.TRENDING, any()) } answers {
            if (failTrending) throw IOException("offline")
            listOf(
                TrackSearchResult(101L, "Frieren Journey", url = "https://anilist.co/manga/101", tags = listOf("Fantasy", "Drama")),
                TrackSearchResult(102L, "Solo Blade", url = "https://anilist.co/manga/102", tags = listOf("Action")),
            )
        }
        coEvery { metadata.browseDiscover(DiscoverOrder.POPULAR, any()) } returns listOf(
            TrackSearchResult(201L, "Popular Hero", url = "https://anilist.co/manga/201", tags = listOf("Adventure")),
        )
        coEvery { metadata.browseDiscover(DiscoverOrder.NEW, any()) } returns emptyList()

        val extManager = mockk<ExtensionManager>(relaxed = true)
        val ext = AvailableExtension("https://repo", "Repo", "ReadNovel Source", "app.ext.novel", "/n.apk", null, "en", 1L, "1.0", null, ContentWarning.SAFE, emptyList())
        every { extManager.available } returns MutableStateFlow(listOf(ext))
        every { extManager.installed } returns MutableStateFlow(emptyList<InstalledExtension>())
        every { extManager.installing } returns MutableStateFlow(emptyMap())
        every { extManager.stores } returns MutableStateFlow(emptyList<StoreState>())

        val vm = DiscoverViewModel(metadata, settings, koin.get(), extManager, koin.get())
        compose.setContent {
            YomuTheme {
                DiscoverTab(
                    topInset = 0.dp,
                    onUpdates = {},
                    onOpenTitle = {},
                    viewModel = vm,
                )
            }
        }

        // Error + Retry recovers trending items
        awaitText("Retry")
        failTrending = false
        compose.onNode(hasText("Retry") and hasClickAction()).performClick()
        awaitText("Frieren Journey")
        awaitText("Solo Blade")

        // Recommended extensions block renders extension card
        awaitText("Recommended extensions")
        awaitText("ReadNovel Source")

        // Tri-state genre chip filters to Fantasy only, then excludes Fantasy
        compose.onNode(hasText("Fantasy") and hasClickAction()).performClick()
        compose.awaitCondition { compose.onAllNodesWithText("Solo Blade").fetchSemanticsNodes().isEmpty() }
        compose.onAllNodesWithText("Frieren Journey")[0].assertIsDisplayed()

        // Exclude Fantasy restores Solo Blade and hides Frieren Journey
        compose.onNode(hasText("Fantasy") and hasClickAction()).performClick()
        compose.awaitCondition { compose.onAllNodesWithText("Frieren Journey").fetchSemanticsNodes().isEmpty() }
        compose.onAllNodesWithText("Solo Blade")[0].assertIsDisplayed()
    }

    @Test
    fun globalSearchDiscoverModeDisplaysResults() {
        val koin = GlobalContext.get()
        val metadata = mockk<MetadataRepository>(relaxed = true)
        coEvery { metadata.search("dungeon", MetadataProvider.ANILIST, any(), 25) } returns listOf(
            ExternalMetadata("AniList", 301L, "Dungeon Meshi", year = 2014, format = "MANGA", tags = listOf("Fantasy", "Comedy")),
        )
        val vm = GlobalSearchViewModel(null, null, koin.get(), koin.get(), settings, metadata)

        compose.setContent {
            YomuTheme {
                GlobalSearchScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenTitle = {},
                    onOpenSource = { _, _ -> },
                    focusSearchOnOpen = false,
                )
            }
        }

        awaitText("Discover")
        compose.onNode(hasText("Discover") and hasClickAction()).performClick()
        compose.runOnIdle {
            vm.query.value = "dungeon"
            vm.submit()
        }
        awaitText("Dungeon Meshi")
        compose.onNodeWithContentDescription("Find in sources").assertIsDisplayed()
    }

    @Test
    fun profileTrackingShowsOutOfSyncAndMissingBadgesAndTriggersSync() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val store = TrackerStore(context, SecretCipher("ui-track-test", key))
        TrackService.entries.forEach { store.logout(it) }
        store.saveAccount(TrackService.ANILIST, "t-al", null, Long.MAX_VALUE, 10L, "al-user")
        store.saveAccount(TrackService.MYANIMELIST, "t-mal", null, Long.MAX_VALUE, 20L, "mal-user")
        store.saveAccount(TrackService.SHIKIMORI, "t-sh", null, Long.MAX_VALUE, 30L, "sh-user")

        runBlocking {
            val itemId = db.catalog().insert(
                CatalogItemEntity(
                    sourceId = 1L,
                    url = "/berserk",
                    title = "Berserk",
                    author = null,
                    artist = null,
                    description = null,
                    genres = "Dark Fantasy",
                    status = 0,
                    coverUrl = null,
                    type = "MANGA",
                    favorite = true,
                    categoryId = null,
                    addedAt = 1L,
                    lastUpdateAt = 1L,
                    initialized = true,
                ),
            )
            db.tracks().insert(
                TrackEntity(
                    itemId = itemId,
                    service = TrackService.ANILIST.id,
                    remoteId = 1L,
                    libraryId = 11L,
                    title = "Berserk",
                    url = "https://anilist.co/manga/1",
                    status = TrackStatus.READING.code,
                    score = 9f,
                    lastChapterRead = 40f,
                    totalChapters = 375,
                    startedAt = 0L,
                    finishedAt = 0L,
                    updatedAt = 100L,
                    accountId = 10L,
                ),
            )
            db.tracks().insert(
                TrackEntity(
                    itemId = itemId,
                    service = TrackService.MYANIMELIST.id,
                    remoteId = 2L,
                    libraryId = 22L,
                    title = "Berserk",
                    url = "https://myanimelist.net/manga/2",
                    status = TrackStatus.READING.code,
                    score = 9f,
                    lastChapterRead = 10f,
                    totalChapters = 375,
                    startedAt = 0L,
                    finishedAt = 0L,
                    updatedAt = 90L,
                    accountId = 20L,
                ),
            )
        }

        val al = FakeUiTracker(TrackService.ANILIST, store, listOf(TrackEntry(TrackService.ANILIST, 1L, 11L, "Berserk", "", TrackStatus.READING, 9f, 40f, 375)))
        val mal = FakeUiTracker(TrackService.MYANIMELIST, store, listOf(TrackEntry(TrackService.MYANIMELIST, 2L, 22L, "Berserk", "", TrackStatus.READING, 9f, 10f, 375)))
        val sh = FakeUiTracker(TrackService.SHIKIMORI, store, emptyList(), searchResults = listOf(TrackSearchResult(3L, "Berserk", url = "https://shikimori.one/mangas/3")))
        val manager = TrackerManager(context, db, store, TrackerKeys(), { OkHttpClient() }, settings, listOf(al, mal, sh))
        val synchronizer = TrackerSynchronizer(db, manager, rateLimitMs = 0L) {}
        val vm = ProfileTrackingViewModel(db, manager, synchronizer)

        compose.setContent {
            YomuTheme {
                val snackbar = remember { SnackbarHostState() }
                Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { innerPadding ->
                    TrackingPane(
                        viewModel = vm,
                        snackbar = snackbar,
                        onOpenTitle = {},
                        onBookDetails = {},
                        onOpenSettings = {},
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }

        awaitText("Berserk")
        awaitText("Out of sync")
        awaitText("Missing on Shikimori")
        awaitText("Sync libraries")
        compose.onNode(hasText("Sync libraries") and hasClickAction()).performClick()
        compose.awaitCondition { sh.saved.isNotEmpty() && mal.saved.any { it.lastChapterRead == 40f } }
    }

    @Test
    fun readingStatsRendersFavoriteGenresCard() {
        val koin = GlobalContext.get()
        runBlocking {
            val bookId = db.books().insert(
                BookEntity(
                    title = "Neuromancer",
                    sortTitle = "neuromancer",
                    authorsText = "William Gibson",
                    seriesName = null,
                    seriesId = null,
                    seriesIndex = null,
                    language = "en",
                    description = null,
                    publisher = null,
                    format = "EPUB",
                    uri = "file:///neuromancer.epub",
                    isLinked = true,
                    fileSize = 1024L,
                    fileHash = null,
                    coverPath = null,
                    status = "READING",
                    isManga = false,
                    addedAt = 1L,
                    lastReadAt = System.currentTimeMillis(),
                    progress = 0.4f,
                    readerSettingsJson = null,
                ),
            )
            val tagId = db.tags().insert(TagEntity(name = "Cyberpunk"))
            db.tags().link(listOf(BookTagCrossRef(bookId, tagId)))
            db.sessions().insert(
                ReadingSessionEntity(
                    bookId = bookId,
                    startedAt = System.currentTimeMillis() - 600_000L,
                    durationMs = 600_000L,
                    pages = 18,
                    chars = 4200L,
                ),
            )
        }
        val vm = ReadingStatsViewModel(koin.get(), koin.get(), settings)
        compose.setContent {
            YomuTheme {
                Scaffold { innerPadding ->
                    ReadingStatsPane(vm, Modifier.padding(innerPadding))
                }
            }
        }

        awaitText("Time read")
        val horizontalPager = hasScrollToIndexAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange)
        compose.onNode(horizontalPager).performScrollToIndex(2)
        awaitText("Favorite genres")
        awaitText("Cyberpunk")
    }

    @Test
    fun appearanceSettingsRendersDiscoverPreviewAndCarouselsToggles() {
        val koin = GlobalContext.get()
        val vm = SettingsViewModel(
            context,
            settings,
            koin.get(),
            koin.get(),
            koin.get(),
            koin.get(),
            AppUpdates(context, settings, fetch = { null }),
            koin.get(),
            koin.get(),
            koin.get(),
            koin.get(),
            koin.get(),
            koin.get(),
        )
        compose.setContent {
            YomuTheme {
                SettingsScreen(viewModel = vm, links = SettingsLinks(), initialSection = SettingsSection.APPEARANCE)
            }
        }

        awaitText("Appearance")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Featured title"))
        compose.onNodeWithText("Banner preview").assertIsDisplayed()
        compose.onNodeWithText("Featured title").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Visible Discover sections"))
        compose.onNode(hasText("Popular") and hasClickAction()).performScrollTo().performClick()
        compose.awaitCondition { DiscoverSection.POPULAR.id in runBlocking { settings.discoverDisabledCarousels.flow.first() } }
    }

    private class FakeUiTracker(
        service: TrackService,
        store: TrackerStore,
        private val library: List<TrackEntry>,
        private val searchResults: List<TrackSearchResult> = emptyList(),
    ) : Tracker(service, store, TrackerKeys(), { OkHttpClient() }) {
        val saved = mutableListOf<TrackEntry>()
        override val redirectHost = "ui-${service.id}"
        override fun authUrl(state: String) = "https://example.invalid"
        override suspend fun finishLogin(redirect: String) = Unit
        override suspend fun search(query: String) = searchResults
        override suspend fun find(remoteId: Long) = library.firstOrNull { it.remoteId == remoteId }
        override suspend fun save(entry: TrackEntry): TrackEntry = entry.copy(libraryId = entry.libraryId.takeIf { it > 0 } ?: 99L).also { saved += it }
        override suspend fun delete(entry: TrackEntry) = Unit
        override suspend fun fetchUserLibrary(): List<TrackEntry> = library
    }
}
