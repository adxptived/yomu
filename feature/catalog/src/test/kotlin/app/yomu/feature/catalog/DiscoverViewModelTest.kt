package app.yomu.feature.catalog

import app.yomu.core.common.UiState
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.Pref
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.catalog.GlobalSearchResult
import app.yomu.data.catalog.MetadataRepository
import app.yomu.data.source.AvailableExtension
import app.yomu.data.source.ContentWarning
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.InstalledExtension
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.SourceManager
import app.yomu.data.source.StoreState
import app.yomu.data.tracking.TrackerManager
import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.catalog.DiscoverOrder
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.model.TrackerPage
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoverViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    private lateinit var metadata: MetadataRepository
    private lateinit var settings: AppSettings
    private lateinit var trackers: TrackerManager
    private lateinit var extensions: ExtensionManager
    private lateinit var catalog: CatalogRepository
    private lateinit var sources: SourceManager

    private val contentPrefFlow = MutableStateFlow(ContentPreference.SAFE)
    private val hideNsfwInFeedFlow = MutableStateFlow(false)
    private val bannerStyleFlow = MutableStateFlow("CARD")
    private val bannerRotateFlow = MutableStateFlow(false)
    private val hiddenCarouselsFlow = MutableStateFlow(false)
    private val disabledCarouselsFlow = MutableStateFlow<Set<String>>(emptySet())
    private val extLangsFlow = MutableStateFlow(setOf("en"))
    private val onlyResultsFlow = MutableStateFlow(false)
    private val searchLangsFlow = MutableStateFlow<Set<String>>(emptySet())

    private val availableExtFlow = MutableStateFlow<List<AvailableExtension>>(emptyList())
    private val installedExtFlow = MutableStateFlow<List<InstalledExtension>>(emptyList())
    private val installingExtFlow = MutableStateFlow<Map<String, Float?>>(emptyMap())
    private val storesFlow = MutableStateFlow<List<StoreState>>(emptyList())
    private val favoritesFlow = MutableStateFlow<List<CatalogEntry>>(emptyList())
    private val recentCatalogFlow = MutableStateFlow<List<CatalogEntry>>(emptyList())

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(dispatcher)
        metadata = mockk(relaxed = true)
        settings = mockk(relaxed = true)
        trackers = mockk(relaxed = true)
        extensions = mockk(relaxed = true)
        catalog = mockk(relaxed = true)
        sources = mockk(relaxed = true)

        every { settings.contentPreference } returns mockPref(contentPrefFlow)
        every { settings.hideNsfwInCatalogFeed } returns mockPref(hideNsfwInFeedFlow)
        every { settings.discoverBannerStyle } returns mockPref(bannerStyleFlow)
        every { settings.discoverBannerAutoRotate } returns mockPref(bannerRotateFlow)
        every { settings.discoverHiddenCarousels } returns mockPref(hiddenCarouselsFlow)
        every { settings.discoverDisabledCarousels } returns mockPref(disabledCarouselsFlow)
        every { settings.extensionLanguages } returns mockPref(extLangsFlow)
        every { settings.globalSearchOnlyResults } returns mockPref(onlyResultsFlow)

        every { extensions.available } returns availableExtFlow
        every { extensions.installed } returns installedExtFlow
        every { extensions.installing } returns installingExtFlow
        every { extensions.stores } returns storesFlow

        every { catalog.observeFavorites() } returns favoritesFlow
        every { catalog.observeRecentItems(any()) } returns recentCatalogFlow
        every { catalog.health } returns MutableStateFlow<Map<Long, SourceHealth>>(emptyMap())
        every { sources.infos } returns MutableStateFlow<List<SourceInfo>>(emptyList())
        every { sources.languages } returns searchLangsFlow
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun <S, T> mockPref(state: MutableStateFlow<T>): Pref<S, T> = mockk(relaxed = true) {
        every { flow } returns state
        coEvery { get() } answers { state.value }
    }

    private fun createViewModel() = DiscoverViewModel(metadata, settings, trackers, extensions, catalog)

    @Test
    fun `loads sections handles error and retries cleanly`() = runTest(dispatcher) {
        coEvery { metadata.browseDiscover(DiscoverOrder.TRENDING, false) } throws IOException("Offline")
        coEvery { metadata.browseDiscover(DiscoverOrder.POPULAR, false) } returns listOf(
            TrackSearchResult(2L, "Popular One", url = "https://anilist.co/manga/2", tags = listOf("Fantasy")),
        )
        coEvery { metadata.browseDiscover(DiscoverOrder.NEW, false) } returns emptyList()

        val vm = createViewModel()
        val collector = backgroundScope.launch { vm.state.collect {} }

        val initial = vm.state.first { it.sections[DiscoverOrder.TRENDING] is UiState.Error }
        assertTrue(initial.sections[DiscoverOrder.TRENDING] is UiState.Error)
        assertTrue(initial.sections[DiscoverOrder.NEW] is UiState.Empty)
        assertTrue(initial.sections[DiscoverOrder.POPULAR] is UiState.Data)

        coEvery { metadata.browseDiscover(DiscoverOrder.TRENDING, false) } returns listOf(
            TrackSearchResult(1L, "Recovered Title", url = "https://anilist.co/manga/1", tags = listOf("Action")),
        )
        vm.retry(DiscoverOrder.TRENDING)

        val trending = vm.state.first { it.sections[DiscoverOrder.TRENDING] is UiState.Data }.sections[DiscoverOrder.TRENDING] as UiState.Data
        assertEquals("Recovered Title", trending.value.single().title)
        collector.cancel()
    }

    @Test
    fun `tri state tag filters expand synonyms and reload adult preference`() = runTest(dispatcher) {
        coEvery { metadata.browseDiscover(any(), false) } returns listOf(
            TrackSearchResult(1L, "BL Story", url = "https://anilist.co/manga/1", tags = listOf("Boys' Love", "Drama")),
            TrackSearchResult(2L, "Fantasy Tale", url = "https://anilist.co/manga/2", tags = listOf("Fantasy")),
        )
        coEvery { metadata.browseDiscover(any(), true) } returns listOf(
            TrackSearchResult(1L, "BL Story", url = "https://anilist.co/manga/1", tags = listOf("Boys' Love", "Drama")),
            TrackSearchResult(3L, "Adult Romance", url = "https://anilist.co/manga/3", tags = listOf("Adult", "Drama")),
        )

        val vm = createViewModel()
        val collector = backgroundScope.launch { vm.state.collect {} }
        vm.state.first { it.filtered(DiscoverOrder.TRENDING).size == 2 }

        // Neutral -> Include (synonym "Yaoi" matches "Boys' Love")
        vm.cycleTag("Yaoi")
        assertEquals(listOf("BL Story"), vm.state.first { it.includeTags.contains("Yaoi") }.filtered(DiscoverOrder.TRENDING).map { it.title })

        // Include -> Exclude
        vm.cycleTag("Yaoi")
        assertEquals(listOf("Fantasy Tale"), vm.state.first { it.excludeTags.contains("Yaoi") }.filtered(DiscoverOrder.TRENDING).map { it.title })

        // Exclude -> Neutral
        vm.cycleTag("Yaoi")
        assertEquals(2, vm.state.first { it.includeTags.isEmpty() && it.excludeTags.isEmpty() }.filtered(DiscoverOrder.TRENDING).size)

        // Switching contentPreference triggers allowAdult=true reload
        contentPrefFlow.value = ContentPreference.MIXED
        coVerify(atLeast = 1) { metadata.browseDiscover(DiscoverOrder.TRENDING, true) }
        val adultState = vm.state.first { !it.hideAdult && it.filtered(DiscoverOrder.TRENDING).any { r -> r.title == "Adult Romance" } }
        assertEquals(listOf("BL Story", "Adult Romance"), adultState.filtered(DiscoverOrder.TRENDING).map { it.title })

        // Conflicting filters yield UiState.Empty
        vm.cycleTag("Fantasy")
        assertTrue(vm.state.first { it.activeSectionState is UiState.Empty }.activeSectionState is UiState.Empty)
        vm.clearTagFilters()
        assertEquals(2, vm.state.first { it.includeTags.isEmpty() && it.excludeTags.isEmpty() }.filtered(DiscoverOrder.TRENDING).size)
        collector.cancel()
    }

    @Test
    fun `carousel visibility and recommended extensions respect settings`() = runTest(dispatcher) {
        coEvery { metadata.browseDiscover(any(), any()) } returns emptyList()
        val enSafe = AvailableExtension("https://repo", "Repo", "English Reader", "pkg.en", "/en.apk", null, "en", 1, "1.0", null, ContentWarning.SAFE, emptyList())
        val adultExt = AvailableExtension("https://repo", "Repo", "Adult Source", "pkg.18", "/18.apk", null, "en", 1, "1.0", null, ContentWarning.NSFW, emptyList())
        availableExtFlow.value = listOf(adultExt, enSafe)
        disabledCarouselsFlow.value = setOf(DiscoverSection.POPULAR.id)

        val vm = createViewModel()
        val collector = backgroundScope.launch { vm.state.collect {} }

        val ui = vm.state.first { it.recommendedExtensions.isNotEmpty() }
        assertTrue(ui.isSectionVisible(DiscoverSection.TRENDING))
        assertFalse(ui.isSectionVisible(DiscoverSection.POPULAR))
        assertEquals(listOf("pkg.en"), ui.recommendedExtensions.map { it.pkg })

        hiddenCarouselsFlow.value = true
        val hiddenUi = vm.state.first { it.hideAllCarousels }
        assertFalse(hiddenUi.isSectionVisible(DiscoverSection.HERO))
        assertFalse(hiddenUi.isSectionVisible(DiscoverSection.RECOMMENDED_EXTENSIONS))
        collector.cancel()
    }

    @Test
    fun `surpriseMe resolves linked catalog title tracker title or offline fallback`() = runTest(dispatcher) {
        coEvery { metadata.browseDiscover(any(), any()) } returns listOf(
            TrackSearchResult(55L, "Online Pick", url = "https://anilist.co/manga/55", tags = listOf("Action")),
        )
        coEvery { trackers.localItemId(TrackService.ANILIST, 55L) } returns 42L

        val vm = createViewModel()
        val collector = backgroundScope.launch { vm.state.collect {} }

        vm.surpriseMe()
        assertEquals(DiscoverEvent.OpenCatalogTitle(42L), vm.events.first())

        coEvery { trackers.localItemId(TrackService.ANILIST, 55L) } returns null
        vm.surpriseMe()
        assertEquals(DiscoverEvent.OpenTrackerTitle(55L), vm.events.first())

        // Offline empty Discover falls back to favorite catalog item
        coEvery { metadata.browseDiscover(any(), any()) } throws IOException("Offline")
        favoritesFlow.value = listOf(mockk(relaxed = true) { every { id } returns 99L })
        vm.retryAll()
        vm.surpriseMe()
        assertEquals(DiscoverEvent.OpenCatalogTitle(99L), vm.events.first())
        collector.cancel()
    }

    @Test
    fun `globalSearchViewModel toggles between Sources and Discover modes`() = runBlocking {
        coEvery { metadata.search("solo", MetadataProvider.ANILIST, any(), 25) } returns listOf(
            ExternalMetadata("AniList", 1L, "Solo Safe", tags = listOf("Action")),
            ExternalMetadata("AniList", 2L, "Solo Mature", tags = listOf("Adult")),
        )
        every { catalog.globalSearch(any(), any(), any()) } returns flowOf(
            listOf(GlobalSearchResult(7L, "Local Source", emptyList(), loading = false)),
        )

        val vm = GlobalSearchViewModel(null, null, catalog, sources, settings, metadata)
        val collector1 = launch { vm.discoverResults.collect {} }
        val collector2 = launch { vm.results.collect {} }

        assertEquals(GlobalSearchMode.SOURCES, vm.mode.value)
        vm.query.value = "solo"
        vm.setMode(GlobalSearchMode.DISCOVER)
        assertEquals(GlobalSearchMode.DISCOVER, vm.mode.value)

        val data = withTimeout(5_000) { vm.discoverResults.first { it is UiState.Data } as UiState.Data }
        assertEquals(listOf("Solo Safe"), data.value.map { it.title })

        vm.searchInSources("Solo Safe")
        assertEquals(GlobalSearchMode.SOURCES, vm.mode.value)
        assertEquals("Solo Safe", vm.query.value)
        assertEquals("Solo Safe", withTimeout(5_000) { vm.activeQuery.first { it == "Solo Safe" } })

        collector1.cancel()
        collector2.cancel()
    }

    @Test
    fun `refresh cannot append a page to stale results`() = runTest(dispatcher) {
        val page = (1L..30L).map { TrackSearchResult(it, "Title $it", url = "/$it") }
        coEvery { metadata.browseDiscover(any(), false) } returns page
        val vm = createViewModel()
        val collector = backgroundScope.launch { vm.state.collect {} }
        vm.state.first { it.activeHasMore }
        val refreshed = kotlinx.coroutines.CompletableDeferred<List<TrackSearchResult>>()
        coEvery { metadata.browseDiscover(DiscoverOrder.TRENDING, false) } coAnswers { refreshed.await() }
        vm.refresh()
        vm.state.first { it.refreshing }
        vm.loadMore()
        coVerify(exactly = 0) { metadata.browseDiscoverPage(any(), any(), any()) }
        refreshed.complete(page.take(1))
        vm.state.first { !it.refreshing && it.filtered(DiscoverOrder.TRENDING).size == 1 }
        collector.cancel()
    }

    @Test
    fun `loadMore appends page two deduplicates and recovers from error`() = runTest(dispatcher) {
        val page1 = (1L..30L).map { id ->
            TrackSearchResult(id, "Title $id", url = "https://anilist.co/manga/$id", tags = listOf("Action"))
        }
        coEvery { metadata.browseDiscover(DiscoverOrder.TRENDING, false) } returns page1
        coEvery { metadata.browseDiscover(DiscoverOrder.POPULAR, false) } returns emptyList()
        coEvery { metadata.browseDiscover(DiscoverOrder.NEW, false) } returns emptyList()
        coEvery { metadata.browseDiscoverPage(DiscoverOrder.TRENDING, false, 2) } throws IOException("Timeout")

        val vm = createViewModel()
        val collector = backgroundScope.launch { vm.state.collect {} }

        val loaded = vm.state.first { it.activeHasMore && it.filtered(DiscoverOrder.TRENDING).size == 30 }
        assertTrue(loaded.activeHasMore)

        vm.loadMore()
        val errored = vm.state.first { it.activeLoadMoreError != null }
        assertEquals(30, errored.filtered(DiscoverOrder.TRENDING).size)
        assertTrue(errored.activeHasMore)

        coEvery { metadata.browseDiscoverPage(DiscoverOrder.TRENDING, false, 2) } returns TrackerPage(
            items = listOf(
                TrackSearchResult(30L, "Title 30", url = "https://anilist.co/manga/30", tags = listOf("Action")),
                TrackSearchResult(31L, "Title 31", url = "https://anilist.co/manga/31", tags = listOf("Action")),
            ),
            hasMore = false,
        )
        vm.loadMore()
        val merged = vm.state.first { it.filtered(DiscoverOrder.TRENDING).size == 31 }
        assertFalse(merged.activeHasMore)
        assertEquals(null, merged.activeLoadMoreError)
        collector.cancel()
    }

    @Test
    fun `hideNsfwInCatalogFeed suppresses adult content and extensions under MIXED preference`() = runTest(dispatcher) {
        coEvery { metadata.browseDiscover(any(), false) } returns listOf(
            TrackSearchResult(1L, "Safe Pick", url = "https://anilist.co/manga/1", tags = listOf("Fantasy")),
        )
        coEvery { metadata.browseDiscover(any(), true) } returns listOf(
            TrackSearchResult(1L, "Safe Pick", url = "https://anilist.co/manga/1", tags = listOf("Fantasy")),
            TrackSearchResult(2L, "Adult Pick", url = "https://anilist.co/manga/2", tags = listOf("Adult")),
        )
        val safeExt = AvailableExtension("https://repo", "Repo", "Safe Source", "pkg.safe", "/s.apk", null, "en", 1, "1.0", null, ContentWarning.SAFE, emptyList())
        val nsfwExt = AvailableExtension("https://repo", "Repo", "Adult Source", "pkg.nsfw", "/n.apk", null, "en", 1, "1.0", null, ContentWarning.NSFW, emptyList())
        availableExtFlow.value = listOf(safeExt, nsfwExt)
        contentPrefFlow.value = ContentPreference.MIXED
        hideNsfwInFeedFlow.value = true

        val vm = createViewModel()
        val collector = backgroundScope.launch { vm.state.collect {} }

        val ui = vm.state.first { it.recommendedExtensions.isNotEmpty() && it.filtered(DiscoverOrder.TRENDING).isNotEmpty() }
        assertTrue(ui.hideAdult)
        assertEquals(listOf("pkg.safe"), ui.recommendedExtensions.map { it.pkg })
        assertEquals(listOf("Safe Pick"), ui.filtered(DiscoverOrder.TRENDING).map { it.title })

        hideNsfwInFeedFlow.value = false
        val adultUi = vm.state.first { !it.hideAdult && it.recommendedExtensions.size == 2 }
        assertFalse(adultUi.hideAdult)
        assertEquals(setOf("pkg.safe", "pkg.nsfw"), adultUi.recommendedExtensions.map { it.pkg }.toSet())
        collector.cancel()
    }

    @Test
    fun `discover surfaces cached catalog fallback on error and reports fallback provider`() = runTest(dispatcher) {
        coEvery { metadata.browseDiscover(DiscoverOrder.TRENDING, false) } throws IOException("Offline")
        coEvery { metadata.browseDiscover(DiscoverOrder.POPULAR, false) } returns listOf(
            TrackSearchResult(
                remoteId = 9L,
                title = "Shikimori Pick",
                url = "https://shikimori.io/mangas/9",
                tags = listOf("Mystery"),
                service = TrackService.SHIKIMORI,
            ),
        )
        coEvery { metadata.browseDiscover(DiscoverOrder.NEW, false) } throws IOException("Offline")
        recentCatalogFlow.value = listOf(
            CatalogEntry(
                id = 77L,
                sourceId = 1L,
                url = "/m/saved",
                title = "Saved Offline Manga",
                author = "Author",
                favorite = true,
            ),
        )

        val vm = createViewModel()
        val collector = backgroundScope.launch { vm.state.collect {} }

        val ui = vm.state.first {
            it.activeSectionState is UiState.Error && it.fallbackCatalogItems.isNotEmpty()
        }
        assertEquals(listOf("Saved Offline Manga"), ui.fallbackCatalogItems.map { it.title })

        vm.setOrder(DiscoverOrder.POPULAR)
        val fallbackUi = vm.state.first { it.order == DiscoverOrder.POPULAR && it.activeFallbackService != null }
        assertEquals(TrackService.SHIKIMORI, fallbackUi.activeFallbackService)
        collector.cancel()
    }
}
