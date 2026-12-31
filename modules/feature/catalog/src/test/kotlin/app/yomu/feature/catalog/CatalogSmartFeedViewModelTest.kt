package app.yomu.feature.catalog

import android.content.Context
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.Pref
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.catalog.HistoryEntry
import app.yomu.data.catalog.MetadataRepository
import app.yomu.data.download.DownloadRepository
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.RemoveSourceResult
import app.yomu.data.source.RemovedBuiltInSource
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.SourceManager
import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.catalog.SourceListFilter
import app.yomu.domain.catalog.SourceSortMode
import app.yomu.domain.catalog.SourceViewLayout
import app.yomu.domain.catalog.SourcesListLayout
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ChapterInfo
import app.yomu.domain.model.ContentType
import app.yomu.source.CatalogSource
import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.SItem
import app.yomu.source.SourceCapabilities
import app.yomu.source.SourceContent
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogSmartFeedViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @TempDir
    lateinit var tempDir: File

    private lateinit var context: Context
    private lateinit var sources: SourceManager
    private lateinit var catalog: CatalogRepository
    private lateinit var metadata: MetadataRepository
    private lateinit var settings: AppSettings
    private lateinit var downloads: DownloadRepository
    private lateinit var extensions: ExtensionManager
    private lateinit var network: NetworkMonitor

    private val infosFlow = MutableStateFlow<List<SourceInfo>>(emptyList())
    private val readyFlow = MutableStateFlow(true)
    private val contentPrefFlow = MutableStateFlow(ContentPreference.SAFE)
    private val hideNsfwFeedFlow = MutableStateFlow(false)
    private val incognitoFlow = MutableStateFlow(false)
    private val searchHistoryFlow = MutableStateFlow<List<String>>(emptyList())
    private val groupLangsFlow = MutableStateFlow<Map<String, String>>(emptyMap())
    private val catalogLangsFlow = MutableStateFlow(setOf(SourceManager.ALL_LANGUAGES))
    private val sourceFilterFlow = MutableStateFlow(SourceListFilter())
    private val sourceSortFlow = MutableStateFlow(SourceSortMode.RECENT)
    private val sourceGridFlow = MutableStateFlow(false)
    private val sourcesLayoutFlow = MutableStateFlow(SourcesListLayout.LIST)
    private val viewLayoutFlow = MutableStateFlow(SourceViewLayout.GRID_3)
    private val historyFlow = MutableStateFlow<List<HistoryEntry>>(emptyList())
    private val updatesFlow = MutableStateFlow<List<HistoryEntry>>(emptyList())
    private val favoritesFlow = MutableStateFlow<List<CatalogEntry>>(emptyList())
    private val newCountFlow = MutableStateFlow(0)
    private val onlineFlow = MutableStateFlow(true)
    private val heroRecentKeysFlow = MutableStateFlow<Set<String>>(emptySet())
    private val preferredContentTypesFlow = MutableStateFlow<Set<String>>(emptySet())
    private val removedBuiltInsFlow = MutableStateFlow<List<RemovedBuiltInSource>>(emptyList())
    private var nowMs = 1_000_000_000L

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(dispatcher)
        context = mockk(relaxed = true) { every { filesDir } returns tempDir }
        sources = mockk(relaxed = true)
        catalog = mockk(relaxed = true)
        metadata = mockk(relaxed = true)
        settings = mockk(relaxed = true)
        downloads = mockk(relaxed = true)
        extensions = mockk(relaxed = true)
        network = mockk(relaxed = true)

        every { sources.infos } returns infosFlow
        every { sources.ready } returns readyFlow
        every { sources.removedBuiltIns } returns removedBuiltInsFlow
        every { sources.isShown(any(), any()) } returns true
        every { catalog.health } returns MutableStateFlow<Map<Long, SourceHealth>>(emptyMap())
        every { catalog.observeHistory() } returns historyFlow
        every { catalog.observeUpdates() } returns updatesFlow
        every { catalog.homeFavorites } returns favoritesFlow
        every { catalog.observeNewCount() } returns newCountFlow
        every { extensions.updates } returns MutableStateFlow(emptyList())
        every { network.online } returns onlineFlow

        every { settings.contentPreference } returns mockPref(contentPrefFlow)
        every { settings.concealAdultSearchTags } returns mockPref(MutableStateFlow(false))
        every { settings.hideNsfwInCatalogFeed } returns mockPref(hideNsfwFeedFlow)
        every { settings.incognito } returns mockPref(incognitoFlow)
        every { settings.sourceSearchHistory } returns mockPref(searchHistoryFlow)
        every { settings.catalogGroupLanguages } returns mockPref(groupLangsFlow)
        every { settings.catalogLanguages } returns mockPref(catalogLangsFlow)
        every { settings.catalogSourceFilter } returns mockPref(sourceFilterFlow)
        every { settings.sourceSort } returns mockPref(sourceSortFlow)
        every { settings.catalogSourcesGrid } returns mockPref(sourceGridFlow)
        every { settings.catalogSourcesLayout } returns mockPref(sourcesLayoutFlow)
        coEvery { settings.setCatalogSourcesLayout(any()) } answers {
            val layout = firstArg<SourcesListLayout>()
            sourcesLayoutFlow.value = layout
            sourceGridFlow.value = layout == SourcesListLayout.GRID
        }
        every { settings.catalogSourceViewLayout } returns mockPref(viewLayoutFlow)
        every { settings.catalogHeroRecentKeys } returns mockPref(heroRecentKeysFlow)
        every { settings.preferredContentTypes } returns mockPref(preferredContentTypesFlow)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private inline fun <S, reified T : Any> mockPref(state: MutableStateFlow<T>): Pref<S, T> = mockk(relaxed = true) {
        every { flow } returns state
        coEvery { get() } answers { state.value }
        coEvery { set(any()) } answers { state.value = firstArg() }
        coEvery { update(any()) } answers {
            val transform = firstArg<(T) -> T>()
            state.value = transform(state.value)
        }
    }

    private fun sourceInfo(
        id: Long,
        name: String,
        lang: String = "en",
        pinned: Boolean = false,
        isNsfw: Boolean = false,
        lastUsedAt: Long = 0L,
        combinedSearchAndFilters: Boolean = true,
    ) = SourceInfo(
        id = id,
        name = name,
        lang = lang,
        content = SourceContent.MANGA,
        kind = SourceInfo.Kind.EXTENSION,
        pinned = pinned,
        enabled = true,
        capabilities = SourceCapabilities(combinedSearchAndFilters = combinedSearchAndFilters),
        configurable = false,
        extensionPkg = "pkg.${name.lowercase()}",
        lastUsedAt = lastUsedAt,
        isNsfw = isNsfw,
    )

    private fun createVm(prepareFromDisk: Boolean = false) = CatalogSmartFeedViewModel(
        context = context,
        sources = sources,
        catalog = catalog,
        metadata = metadata,
        settings = settings,
        downloads = downloads,
        extensions = extensions,
        network = network,
        clockMs = { nowMs },
        prepareFromDisk = prepareFromDisk,
    )

    @Test
    fun localPreparationWaitsForFirstVisitBeforeRequestingSources() = runTest(dispatcher) {
        infosFlow.value = listOf(sourceInfo(63L, "Cached", pinned = true))
        val requests = java.util.concurrent.atomic.AtomicInteger()
        coEvery { catalog.browsePreview(63L, any()) } answers {
            requests.incrementAndGet()
            ItemsPage(listOf(SItem(url = "/1", title = "Title")), false)
        }
        val vm = createVm(prepareFromDisk = true)
        try {
            vm.uiState.first { it.ready }
            vm.sourceHubSections.first { it.isNotEmpty() }
            assertEquals(0, requests.get())
            vm.onHubVisible()
            vm.sourceHubSections.first { sections -> sections.any { it.items.isNotEmpty() } }
            assertTrue(requests.get() > 0)
        } finally {
            vm.clearAndAwaitForTest()
        }
    }

    @Test
    fun `starts in Discover mode, falls back when no pinned sources, and hides nsfw in feed`() = runTest(dispatcher) {
        contentPrefFlow.value = ContentPreference.MIXED
        hideNsfwFeedFlow.value = true
        infosFlow.value = listOf(
            sourceInfo(1L, "Safe Alpha", pinned = false, isNsfw = false),
            sourceInfo(2L, "Adult Beta", pinned = false, isNsfw = true),
        )

        val vm = createVm()
        val collector = backgroundScope.launch { vm.uiState.collect {} }

        val state = vm.uiState.first { it.ready && it.railSources.isNotEmpty() }
        assertEquals(CatalogMode.Discover, state.mode)
        assertTrue(state.hideNsfwInFeed)
        assertTrue(state.allowAdultSearch)
        assertEquals(listOf("Safe Alpha"), state.railSources.map { it.title })

        hideNsfwFeedFlow.value = false
        val unhidden = vm.uiState.first { !it.hideNsfwInFeed && it.railSources.size == 2 }
        assertEquals(setOf("Safe Alpha", "Adult Beta"), unhidden.railSources.map { it.title }.toSet())
        collector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `direct source route opens catalog before first subscription and retains author query`() = runTest(dispatcher) {
        infosFlow.value = listOf(sourceInfo(10L, "TestManga", pinned = false))
        val src = mockk<CatalogSource>(relaxed = true) {
            every { getFilterList() } answers { FilterList() }
        }
        every { sources.get(10L) } returns src
        every { sources.capabilitiesOf(src) } returns SourceCapabilities()
        coEvery { catalog.browse(10L, any(), any(), any(), any(), any()) } returns ItemsPage(emptyList(), false)
        val vm = createVm()
        try {
            assertFalse(vm.openSourceRoute(999L, null, null))
            assertTrue(vm.openSourceRoute(10L, "DC", null))
            val state = vm.uiState.first { it.mode is CatalogMode.SourceScope }
            assertEquals(10L, (state.mode as CatalogMode.SourceScope).sourceId)
            assertEquals("DC", state.searchQuery)
        } finally {
            vm.clearAndAwaitForTest()
        }
    }

    @Test
    fun `source results combine library and cover rules`() {
        val saved = setOf("saved")
        val rules = CatalogResultFilters(SearchRule.INVERSE, SearchRule.ON, SearchRule.OFF, false)
        assertTrue(rules.accepts("saved", "cover", saved))
        assertFalse(rules.accepts("saved", "", saved))
        assertFalse(rules.accepts("other", "cover", saved))
        val reverse = CatalogResultFilters(SearchRule.ON, SearchRule.INVERSE, SearchRule.OFF, false)
        assertTrue(reverse.accepts("other", null, saved))
        assertFalse(reverse.accepts("saved", null, saved))
    }

    @Test
    fun `lru cache preserves source filters when switching to Discover and back`() = runTest(dispatcher) {
        val info = sourceInfo(10L, "TestManga", pinned = true)
        infosFlow.value = listOf(info)
        val mockSrc = mockk<CatalogSource>(relaxed = true) {
            every { getFilterList() } answers { FilterList(Filter.CheckBox("Completed")) }
        }
        every { sources.get(10L) } returns mockSrc
        every { sources.capabilitiesOf(mockSrc) } returns SourceCapabilities()
        coEvery { catalog.browse(10L, any(), any(), any(), any(), any()) } returns ItemsPage(emptyList(), false)

        val vm = createVm()
        val collector = backgroundScope.launch { vm.uiState.collect {} }
        val group = vm.uiState.first { it.railSources.isNotEmpty() }.railSources.single()

        vm.selectSource(group)
        val loaded = vm.uiState.first { it.mode is CatalogMode.SourceScope && it.sourceSchema?.hasFilters == true }

        val checkPath = loaded.sourceSchema!!.quickTags.single().path
        vm.cycleQuickTag(checkPath)
        assertEquals(1, vm.uiState.first { it.sourceSchema?.activeCount == 1 }.sourceSchema?.activeCount)

        vm.returnToDiscover()
        assertEquals(CatalogMode.Discover, vm.uiState.first { it.mode == CatalogMode.Discover }.mode)

        vm.selectSource(group)
        val restored = vm.uiState.first { it.mode is CatalogMode.SourceScope && it.sourceSchema?.activeCount == 1 }
        assertEquals(1, restored.sourceSchema?.activeCount)

        vm.returnToDiscover()
        vm.selectSource(group, initialTab = BrowseTab.LATEST)
        val shelf = vm.uiState.first {
            it.mode is CatalogMode.SourceScope && it.sourceBrowseMode == BrowseTab.LATEST && it.sourceSchema?.activeCount == 0
        }
        assertEquals("", shelf.searchQuery)
        collector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `non-combined source pauses filters during search and restores them when cleared`() = runTest(dispatcher) {
        val info = sourceInfo(20L, "StrictSource", pinned = true, combinedSearchAndFilters = false)
        infosFlow.value = listOf(info)
        val mockSrc = mockk<CatalogSource>(relaxed = true) {
            every { getFilterList() } answers { FilterList(Filter.TriState("Action")) }
        }
        every { sources.get(20L) } returns mockSrc
        every { sources.capabilitiesOf(mockSrc) } returns SourceCapabilities(combinedSearchAndFilters = false)
        coEvery { catalog.browse(20L, any(), any(), any(), any(), any()) } returns ItemsPage(
            listOf(SItem("/1", "Result 1", type = SourceContent.MANGA)),
            hasNextPage = false,
        )

        val vm = createVm()
        val collector = backgroundScope.launch { vm.uiState.collect {} }
        val group = vm.uiState.first { it.railSources.isNotEmpty() }.railSources.single()

        vm.selectSource(group)
        val loaded = vm.uiState.first { it.sourceSchema?.hasFilters == true }
        val tagPath = loaded.sourceSchema!!.quickTags.single().path
        vm.cycleQuickTag(tagPath)
        assertEquals(1, vm.uiState.first { it.sourceSchema?.activeCount == 1 }.sourceSchema?.activeCount)

        vm.setSearchQuery("dragon")
        advanceTimeBy(400)

        val paused = vm.uiState.first { it.filtersPausedForSearch }
        assertTrue(paused.filtersPausedForSearch)
        assertEquals(1, paused.sourceSchema?.activeCount)
        val pausedFilters = vm.effectiveFiltersForQuery("dragon", SourceCapabilities(combinedSearchAndFilters = false))
        assertEquals(Filter.TriState.IGNORE, (pausedFilters.first() as Filter.TriState).state)

        vm.clearSearch()
        val unpaused = vm.uiState.first { !it.filtersPausedForSearch }
        assertFalse(unpaused.filtersPausedForSearch)
        assertEquals(1, unpaused.sourceSchema?.activeCount)
        val restoredFilters = vm.effectiveFiltersForQuery("", SourceCapabilities(combinedSearchAndFilters = false))
        assertEquals(Filter.TriState.INCLUDE, (restoredFilters.first() as Filter.TriState).state)
        collector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `incognito hides continueItem and skips writing search history`() = runTest(dispatcher) {
        val info = sourceInfo(30L, "ReaderSource", pinned = true)
        infosFlow.value = listOf(info)
        val mockSrc = mockk<CatalogSource>(relaxed = true) {
            every { getFilterList() } answers { FilterList() }
        }
        every { sources.get(30L) } returns mockSrc
        every { sources.capabilitiesOf(mockSrc) } returns SourceCapabilities()
        coEvery { catalog.browse(30L, any(), any(), any(), any(), any()) } returns ItemsPage(emptyList(), false)

        val sampleChapter = ChapterInfo(id = 100L, entryId = 50L, url = "/c1", name = "Ch 1")
        historyFlow.value = listOf(HistoryEntry(sampleChapter, "Sample Manga", null, 30L, 1_000L))

        val vm = createVm()
        val collector = backgroundScope.launch { vm.uiState.collect {} }

        assertEquals("Sample Manga", vm.uiState.first { it.continueItem != null }.continueItem?.entryTitle)

        incognitoFlow.value = true
        assertNull(vm.uiState.first { it.isIncognito }.continueItem)

        val group = vm.uiState.value.railSources.single()
        vm.selectSource(group)
        vm.setSearchQuery("secret")
        vm.submitSearch()
        assertTrue(searchHistoryFlow.value.isEmpty())

        incognitoFlow.value = false
        vm.setSearchQuery("public")
        vm.submitSearch()
        assertEquals(listOf("public"), searchHistoryFlow.value)
        collector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `empty catalogLanguages uses effective device and english defaults`() = runTest(dispatcher) {
        catalogLangsFlow.value = emptySet()
        infosFlow.value = listOf(
            sourceInfo(1L, "English Source", lang = "en", pinned = true),
            sourceInfo(2L, "Turkish Source", lang = "tr", pinned = false),
        )
        val vm = createVm()
        val collector = backgroundScope.launch { vm.languages.collect {} }

        val langs = vm.languages.first { SourceManager.ALL_LANGUAGES !in it && it.isNotEmpty() }
        assertTrue("en" in langs)
        assertFalse("tr" in langs && java.util.Locale.getDefault().language != "tr")
        collector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `source hub loads source previews lazily and falls back to cached room items on error`() = runTest(dispatcher) {
        val onlineInfo = sourceInfo(40L, "LiveManga", pinned = true)
        val offlineInfo = sourceInfo(41L, "CachedManga", pinned = false)
        infosFlow.value = listOf(onlineInfo, offlineInfo)
        val cachedEntry = CatalogEntry(
            id = 5L,
            sourceId = 41L,
            url = "/cached/1",
            title = "Offline Stored Series",
            type = ContentType.MANGA,
        )
        every { catalog.observeBySource(41L, any()) } returns MutableStateFlow(listOf(cachedEntry))
        coEvery { catalog.browsePreview(40L, any()) } returns ItemsPage(
            listOf(SItem(url = "/live/1", title = "Live Hero Title", thumbnailUrl = "https://img/1.jpg")),
            hasNextPage = false,
        )
        // The first visible card is anchored. Make the arrival order explicit, then
        // check that late LATEST and offline results cannot replace it.
        val releaseLate = kotlinx.coroutines.CompletableDeferred<Unit>()
        coEvery { catalog.browsePreview(40L, CatalogRepository.BrowseMode.LATEST) } coAnswers {
            releaseLate.await()
            ItemsPage(listOf(SItem(url = "/latest/1", title = "New arrival")), hasNextPage = false)
        }
        coEvery { catalog.browsePreview(41L, any()) } coAnswers {
            releaseLate.await()
            throw RuntimeException("offline")
        }

        val vm = createVm()
        val collector = backgroundScope.launch { vm.sourceHubSections.collect {} }
        val heroCollector = backgroundScope.launch { vm.heroSlides.collect {} }

        val first = vm.heroSlides.first { it.isNotEmpty() }
        releaseLate.complete(Unit)
        assertEquals("Live Hero Title", first.single().item.title)
        val sections = vm.sourceHubSections.first { list -> list.size == 3 && list.none { it.loading } }
        assertEquals(listOf("Live Hero Title"), sections[0].items.map { it.title })
        assertFalse(sections[0].fromCache)
        assertEquals(listOf(BrowseTab.POPULAR, BrowseTab.LATEST), sections.take(2).map { it.browseTab })
        assertEquals(listOf("Offline Stored Series"), sections[2].items.map { it.title })
        assertTrue(sections[2].fromCache)

        val slides = vm.heroSlides.first { it.size == 3 }
        assertEquals("Live Hero Title", slides.first().item.title)

        heroCollector.cancel()
        collector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `hero spotlight prioritizes latest releases, rotates on shuffle, and freshReleases excludes hero items`() = runTest(dispatcher) {
        val src = sourceInfo(42L, "FreshManga", pinned = true)
        infosFlow.value = listOf(src)
        val latestItems = (1..8).map { i ->
            SItem(url = "/latest/$i", title = "Latest $i", thumbnailUrl = "https://img/latest-$i.jpg")
        }
        val popularItems = (1..4).map { i ->
            SItem(url = "/pop/$i", title = "Popular $i", thumbnailUrl = "https://img/pop-$i.jpg")
        }
        coEvery { catalog.browsePreview(42L, CatalogRepository.BrowseMode.LATEST) } returns ItemsPage(latestItems, false)
        // This case starts on Latest. The reverse ordering is covered by the anchor test above.
        val releasePopular = kotlinx.coroutines.CompletableDeferred<Unit>()
        coEvery { catalog.browsePreview(42L, CatalogRepository.BrowseMode.POPULAR) } coAnswers {
            releasePopular.await()
            ItemsPage(popularItems, false)
        }

        val vm = createVm()
        val secCollector = backgroundScope.launch { vm.sourceHubSections.collect {} }
        val heroCollector = backgroundScope.launch { vm.heroSlides.collect {} }
        val freshCollector = backgroundScope.launch { vm.freshReleases.collect {} }

        val initialHero = vm.heroSlides.first { it.size == 6 }
        releasePopular.complete(Unit)
        vm.sourceHubSections.first { sections -> sections.size == 2 && sections.none { it.loading } }
        assertTrue(initialHero.all { it.browseTab == BrowseTab.LATEST })
        val initialFresh = vm.freshReleases.first { it.isNotEmpty() }
        val initialHeroUrls = initialHero.map { it.item.url }.toSet()
        assertTrue(initialFresh.none { it.item.url in initialHeroUrls })
        assertEquals(2, initialFresh.size)

        vm.shuffleHeroSlides()
        val shuffledHero = vm.heroSlides.first { slides -> slides.map { it.item.url }.toSet() != initialHeroUrls }
        assertTrue(initialFresh.all { prevFresh -> shuffledHero.any { it.item.url == prevFresh.item.url } })

        freshCollector.cancel()
        heroCollector.cancel()
        secCollector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `retry uses submitted genres even after editing the search field`() = runTest(dispatcher) {
        val failure = app.yomu.data.catalog.GlobalSearchResult(50L, "Source", emptyList(), error = IllegalStateException())
        coEvery { catalog.globalSearch("", any(), any(), any(), any(), true, 12_000L, any()) } returns MutableStateFlow(listOf(failure))
        coEvery { catalog.retrySourceSearch(50L, "", any(), true, 12_000L) } returns listOf(SItem("/ok", "Found"))
        val vm = createVm()
        val collector = backgroundScope.launch { vm.globalSearchResults.collect {} }
        vm.toggleSearchGenre("action")
        vm.submitGlobalSearch()
        vm.globalSearchResults.first { it.isNotEmpty() }
        vm.setSearchQuery("unsubmitted")
        vm.retryGlobalSearchSource(50L)
        coVerify(exactly = 1) { catalog.retrySourceSearch(50L, "", listOf("action"), true, 12_000L) }
        assertEquals("Found", vm.globalSearchResults.first { it.firstOrNull()?.items?.isNotEmpty() == true }.single().items.single().title)
        collector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `cached source filters stay isolated after switching sources`() {
        val first = SourcePagerFilters()
        first.applied = FilterList(Filter.CheckBox("Completed", true))
        first.defaults = FilterList(Filter.CheckBox("Completed"))
        val other = SourcePagerFilters()
        assertTrue(other.forQuery("", SourceCapabilities()).isEmpty())
        val snapshot = first.forQuery("", SourceCapabilities())
        (snapshot.first() as Filter.CheckBox).state = false
        assertTrue((first.applied.first() as Filter.CheckBox).state)
        assertFalse((first.forQuery("text", SourceCapabilities(combinedSearchAndFilters = false)).first() as Filter.CheckBox).state)
    }

    @Test
    fun `global search does not query network until explicit submit and supports cancel`() = runTest(dispatcher) {
        val info = sourceInfo(50L, "SearchSource", pinned = true)
        infosFlow.value = listOf(info)
        coEvery { catalog.globalSearch("chainsaw", any(), any(), any(), any(), any(), any()) } returns MutableStateFlow(emptyList())

        val vm = createVm()
        val uiCollector = backgroundScope.launch { vm.uiState.collect {} }
        val searchCollector = backgroundScope.launch { vm.globalSearchResults.collect {} }
        val instantCollector = backgroundScope.launch { vm.instantSourceMatches.collect {} }

        vm.uiState.first { it.ready }
        vm.setSearchActive(true)
        vm.setSearchQuery("Search")
        val matches = vm.instantSourceMatches.first { it.isNotEmpty() }
        assertEquals(listOf("SearchSource"), matches.map { it.title })

        vm.setSearchQuery("chainsaw")
        advanceTimeBy(500)
        assertEquals("", vm.submittedGlobalQuery.value)
        coVerify(exactly = 0) { catalog.globalSearch(any(), any(), any(), any(), any(), any(), any()) }

        vm.submitGlobalSearch()
        assertEquals("chainsaw", vm.submittedGlobalQuery.value)
        coVerify(exactly = 1) { catalog.globalSearch("chainsaw", any(), any(), any(), any(), true, 12_000L) }

        vm.cancelGlobalSearch()
        assertEquals("", vm.submittedGlobalQuery.value)

        instantCollector.cancel()
        searchCollector.cancel()
        uiCollector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `hero spotlight diversifies across popular-only and latest sources`() = runTest(dispatcher) {
        val latestSource = sourceInfo(60L, "LatestSource", pinned = true)
        val popularOnlySource = sourceInfo(61L, "PopularOnlySource", pinned = true)
            .copy(capabilities = SourceCapabilities(popular = true, latest = false))
        infosFlow.value = listOf(latestSource, popularOnlySource)

        coEvery { catalog.browsePreview(60L, CatalogRepository.BrowseMode.LATEST) } returns ItemsPage(
            (1..6).map { i -> SItem(url = "/l/$i", title = "Latest $i", thumbnailUrl = "https://img/l-$i.jpg") },
            hasNextPage = false,
        )
        coEvery { catalog.browsePreview(60L, CatalogRepository.BrowseMode.POPULAR) } returns ItemsPage(emptyList(), false)
        coEvery { catalog.browsePreview(61L, CatalogRepository.BrowseMode.POPULAR) } returns ItemsPage(
            (1..6).map { i -> SItem(url = "/p/$i", title = "PopOnly $i", thumbnailUrl = "https://img/p-$i.jpg") },
            hasNextPage = false,
        )

        val vm = createVm()
        val secCollector = backgroundScope.launch { vm.sourceHubSections.collect {} }
        val heroCollector = backgroundScope.launch { vm.heroSlides.collect {} }

        vm.sourceHubSections.first { secs ->
            secs.any { it.source.id == 60L && it.items.isNotEmpty() } &&
                secs.any { it.source.id == 61L && it.items.isNotEmpty() }
        }
        val slides = vm.heroSlides.first { s ->
            s.size == 6 && 60L in s.map { it.source.id } && 61L in s.map { it.source.id }
        }
        val sourceIds = slides.map { it.source.id }.toSet()
        assertTrue(60L in sourceIds)
        assertTrue(61L in sourceIds)

        heroCollector.cancel()
        secCollector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `persisted hero recent keys deprioritize previous picks and incognito skips persistence`() = runTest(dispatcher) {
        val src = sourceInfo(62L, "PersistSource", pinned = true)
        infosFlow.value = listOf(src)
        val latestItems = (1..12).map { i ->
            SItem(url = "/item/$i", title = "Title $i", thumbnailUrl = "https://img/$i.jpg")
        }
        coEvery { catalog.browsePreview(62L, CatalogRepository.BrowseMode.LATEST) } returns ItemsPage(latestItems, false)
        coEvery { catalog.browsePreview(62L, CatalogRepository.BrowseMode.POPULAR) } returns ItemsPage(emptyList(), false)

        // Seed first 6 items as already shown previously.
        val previouslyShown = (1..6).map { "62:/item/$it" }.toSet()
        heroRecentKeysFlow.value = previouslyShown

        val vm = createVm()
        val secCollector = backgroundScope.launch { vm.sourceHubSections.collect {} }
        val heroCollector = backgroundScope.launch { vm.heroSlides.collect {} }

        val freshSlides = vm.heroSlides.first { it.size == 6 }
        runCurrent()
        assertTrue(freshSlides.none { "62:${it.item.url}" in previouslyShown })
        // Non-incognito run persists the newly shown spotlight picks.
        assertTrue(freshSlides.all { "62:${it.item.url}" in heroRecentKeysFlow.value })

        heroCollector.cancel()
        secCollector.cancel()
        vm.clearAndAwaitForTest()

        // Incognito must not write spotlight history.
        heroRecentKeysFlow.value = emptySet()
        incognitoFlow.value = true
        val incogVm = createVm()
        val incogSec = backgroundScope.launch { incogVm.sourceHubSections.collect {} }
        val incogHero = backgroundScope.launch { incogVm.heroSlides.collect {} }
        incogVm.heroSlides.first { it.size == 6 }
        runCurrent()
        assertTrue(heroRecentKeysFlow.value.isEmpty())

        incogHero.cancel()
        incogSec.cancel()
        incogVm.clearAndAwaitForTest()
    }

    private suspend fun CatalogSmartFeedViewModel.awaitShowcase(
        stage: String,
        requests: () -> Int,
        matches: (List<HeroSlide>) -> Boolean,
    ): List<HeroSlide> = kotlinx.coroutines.withContext(Dispatchers.Default) {
        kotlinx.coroutines.withTimeoutOrNull(10_000) { heroSlides.first(matches) }
            ?: error("$stage generation=$showcaseGeneration requests=${requests()} ids=${heroSlides.value.map { it.item.url }}")
    }

    @org.junit.jupiter.api.RepeatedTest(3)
    fun `late shelves join the spotlight in either order and errors keep the healthy source`(
        repetition: org.junit.jupiter.api.RepetitionInfo,
    ) = runTest(dispatcher) {
        val ids = if (repetition.currentRepetition == 2) listOf(81L, 80L) else listOf(80L, 81L)
        val failSecond = repetition.currentRepetition == 3
        val calls = java.util.concurrent.atomic.AtomicInteger()
        val gates = ids.associateWith { kotlinx.coroutines.CompletableDeferred<ItemsPage>() }
        infosFlow.value = ids.sorted().map {
            sourceInfo(it, "Source$it", pinned = true).copy(capabilities = SourceCapabilities(popular = false, latest = true))
        }
        every { catalog.observeBySource(any(), any()) } returns MutableStateFlow(emptyList())
        gates.forEach { (id, gate) ->
            coEvery { catalog.browsePreview(id, CatalogRepository.BrowseMode.LATEST) } coAnswers {
                calls.incrementAndGet()
                gate.await()
            }
        }
        fun answer(id: Long) = gates.getValue(id).complete(ItemsPage((1..6).map {
            SItem(url = "/$id/$it", title = "Title $id $it", thumbnailUrl = "https://img/$id/$it.jpg")
        }, false))
        val vm = createVm()
        val collector = backgroundScope.launch { vm.sourceHubSections.collect {} }
        try {
            answer(ids.first())
            vm.awaitShowcase("first", calls::get) { slides -> slides.size == 6 && slides.all { it.source.id == ids.first() } }
            val initial = vm.heroSlides.value.first().item.url
            if (failSecond) {
                gates.getValue(ids.last()).completeExceptionally(java.io.IOException("offline"))
                vm.sourceHubSections.first { sections -> sections.any { it.source.id == ids.last() && it.error != null } }
                assertTrue(vm.heroSlides.value.all { it.source.id == ids.first() })
            } else {
                answer(ids.last())
                vm.awaitShowcase("both", calls::get) { slides -> slides.map { it.source.id }.toSet() == ids.toSet() }
                assertEquals(initial, vm.heroSlides.value.first().item.url)
                infosFlow.value = infosFlow.value.filter { it.id == ids.last() }
                vm.awaitShowcase("removed", calls::get) { slides -> slides.size == 6 && slides.all { it.source.id == ids.last() } }
            }
            assertEquals(2, calls.get())
        } finally {
            collector.cancel()
            vm.clearAndAwaitForTest()
        }
    }

    @Test
    fun `refresh while a preview is pending requests a new generation`() = runTest(dispatcher) {
        infosFlow.value = listOf(
            sourceInfo(82L, "Pending", pinned = true).copy(capabilities = SourceCapabilities(popular = false, latest = true)),
        )
        val started = kotlinx.coroutines.CompletableDeferred<Unit>()
        val requests = java.util.concurrent.atomic.AtomicInteger()
        coEvery { catalog.browsePreview(82L, CatalogRepository.BrowseMode.LATEST) } coAnswers {
            if (requests.incrementAndGet() == 1) {
                started.complete(Unit)
                kotlinx.coroutines.awaitCancellation()
            }
            ItemsPage(listOf(SItem(url = "/new", title = "New", thumbnailUrl = "https://img/new.jpg")), false)
        }
        val vm = createVm()
        val collector = backgroundScope.launch { vm.sourceHubSections.collect {} }
        try {
            started.await()
            vm.refreshHub()
            vm.awaitShowcase("manual refresh", requests::get) { it.singleOrNull()?.item?.url == "/new" }
            assertEquals(2, requests.get())
        } finally {
            collector.cancel()
            vm.clearAndAwaitForTest()
        }
    }

    @org.junit.jupiter.api.RepeatedTest(20)
    fun `onHubVisible rotates spotlight after two-hour window and reloads stale cache`() = runTest(dispatcher) {
        nowMs = 139L * 7_200_000L
        val src = sourceInfo(63L, "TimedSource", pinned = true)
        infosFlow.value = listOf(src)
        val batch1 = (1..10).map { i ->
            SItem(url = "/b1/$i", title = "Batch1 $i", thumbnailUrl = "https://img/b1-$i.jpg")
        }
        val batch2 = (1..10).map { i ->
            SItem(url = "/b2/$i", title = "Batch2 $i", thumbnailUrl = "https://img/b2-$i.jpg")
        }
        val fetchCall = java.util.concurrent.atomic.AtomicInteger(0)
        coEvery { catalog.browsePreview(63L, CatalogRepository.BrowseMode.LATEST) } answers {
            val n = fetchCall.incrementAndGet()
            ItemsPage(if (n <= 1) batch1 else batch2, false)
        }
        coEvery { catalog.browsePreview(63L, CatalogRepository.BrowseMode.POPULAR) } returns ItemsPage(emptyList(), false)

        val vm = createVm()
        val secCollector = backgroundScope.launch { vm.sourceHubSections.collect {} }
        val heroCollector = backgroundScope.launch { vm.heroSlides.collect {} }

        try {
            val firstSlides = vm.awaitShowcase("initial", fetchCall::get) { it.size == 6 }
            val firstUrls = firstSlides.map { it.item.url }.toSet()

            // Same 2h window and fresh cache -> no rotation or refetch.
            nowMs += 2L * 60_000L
            vm.onHubVisible()
            assertEquals(firstUrls, vm.heroSlides.value.map { it.item.url }.toSet())
            assertEquals(1, fetchCall.get())

            // Advance >= 2h -> reloads stale cache and rotates spotlight.
            nowMs += 2L * 3_600_000L
            vm.onHubVisible()
            val refreshed = vm.awaitShowcase("rotated", fetchCall::get) { slides -> slides.any { it.item.url.startsWith("/b2/") } }
            assertTrue(refreshed.all { it.item.url.startsWith("/b2/") })
        } finally {
            heroCollector.cancel()
            secCollector.cancel()
            vm.clearAndAwaitForTest()
        }
    }

    @Test
    fun `setSourcesLayout updates layout flow and keeps catalogSourcesGrid synced`() = runTest(dispatcher) {
        val vm = createVm()
        val collector = backgroundScope.launch { vm.sourcesLayout.collect {} }

        assertEquals(SourcesListLayout.LIST, vm.sourcesLayout.value)

        vm.setSourcesLayout(SourcesListLayout.COMPACT)
        assertEquals(SourcesListLayout.COMPACT, vm.sourcesLayout.first { it == SourcesListLayout.COMPACT })
        assertFalse(sourceGridFlow.value)

        vm.setSourcesLayout(SourcesListLayout.CARDS)
        assertEquals(SourcesListLayout.CARDS, vm.sourcesLayout.first { it == SourcesListLayout.CARDS })
        assertFalse(sourceGridFlow.value)

        vm.setSourcesLayout(SourcesListLayout.GRID)
        assertEquals(SourcesListLayout.GRID, vm.sourcesLayout.first { it == SourcesListLayout.GRID })
        assertTrue(sourceGridFlow.value)

        vm.setSourcesLayout(SourcesListLayout.LIST)
        assertEquals(SourcesListLayout.LIST, vm.sourcesLayout.first { it == SourcesListLayout.LIST })
        assertFalse(sourceGridFlow.value)

        collector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `hubGroupComparator prioritizes books and audiobooks by default while respecting pinned and recent`() {
        fun group(id: Long, title: String, content: SourceContent, pinned: Boolean = false, lastUsedAt: Long = 0L): GroupedSource {
            val info = sourceInfo(id, title, pinned = pinned, lastUsedAt = lastUsedAt).copy(content = content)
            return GroupedSource(
                groupKey = "g-$id",
                title = title,
                active = info,
                variants = listOf(info),
                pinned = pinned,
                lastUsedAt = lastUsedAt,
                isNsfw = false,
            )
        }
        val manga = group(1, "AComics", SourceContent.MANGA)
        val book = group(2, "Project Gutenberg", SourceContent.BOOK)
        val audio = group(3, "LibriVox", SourceContent.AUDIO)
        val pinnedManga = group(4, "MangaDex", SourceContent.MANGA, pinned = true)

        val defaultOrder = listOf(manga, book, audio, pinnedManga).sortedWith(hubGroupComparator(emptySet())).map { it.title }
        assertEquals(listOf("MangaDex", "LibriVox", "Project Gutenberg", "AComics"), defaultOrder)

        val mangaOrder = listOf(manga, book, audio).sortedWith(hubGroupComparator(setOf("MANGA", "NOVEL"))).map { it.title }
        assertEquals(listOf("AComics", "LibriVox", "Project Gutenberg"), mangaOrder)
    }

    @Test
    fun `removeSource emits blocked count event when source still owns saved library titles`() = runTest(dispatcher) {
        coEvery { sources.removeSource(42L) } returns RemoveSourceResult.BlockedByLibraryTitles(3)
        val vm = createVm()
        val events = mutableListOf<CatalogEvent>()
        val collector = backgroundScope.launch { vm.events.collect { events.add(it) } }

        vm.removeSource(42L)

        assertEquals(listOf(CatalogEvent.Count(R.plurals.source_remove_blocked_titles, 3)), events)
        collector.cancel()
        vm.clearAndAwaitForTest()
    }
}
