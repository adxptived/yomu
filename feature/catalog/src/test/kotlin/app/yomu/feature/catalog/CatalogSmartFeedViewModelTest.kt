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
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.SourceManager
import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.catalog.SourceListFilter
import app.yomu.domain.catalog.SourceSortMode
import app.yomu.domain.catalog.SourceViewLayout
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ChapterInfo
import app.yomu.source.CatalogSource
import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.SItem
import app.yomu.source.SourceCapabilities
import app.yomu.source.SourceContent
import io.mockk.coEvery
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
    private val viewLayoutFlow = MutableStateFlow(SourceViewLayout.GRID_3)
    private val historyFlow = MutableStateFlow<List<HistoryEntry>>(emptyList())
    private val updatesFlow = MutableStateFlow<List<HistoryEntry>>(emptyList())
    private val favoritesFlow = MutableStateFlow<List<CatalogEntry>>(emptyList())
    private val newCountFlow = MutableStateFlow(0)
    private val onlineFlow = MutableStateFlow(true)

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
        every { sources.isShown(any(), any()) } returns true
        every { catalog.health } returns MutableStateFlow<Map<Long, SourceHealth>>(emptyMap())
        every { catalog.observeHistory() } returns historyFlow
        every { catalog.observeUpdates() } returns updatesFlow
        every { catalog.observeFavorites() } returns favoritesFlow
        every { catalog.observeNewCount() } returns newCountFlow
        every { extensions.updates } returns MutableStateFlow(emptyList())
        every { network.online } returns onlineFlow

        every { settings.contentPreference } returns mockPref(contentPrefFlow)
        every { settings.hideNsfwInCatalogFeed } returns mockPref(hideNsfwFeedFlow)
        every { settings.incognito } returns mockPref(incognitoFlow)
        every { settings.sourceSearchHistory } returns mockPref(searchHistoryFlow)
        every { settings.catalogGroupLanguages } returns mockPref(groupLangsFlow)
        every { settings.catalogLanguages } returns mockPref(catalogLangsFlow)
        every { settings.catalogSourceFilter } returns mockPref(sourceFilterFlow)
        every { settings.sourceSort } returns mockPref(sourceSortFlow)
        every { settings.catalogSourcesGrid } returns mockPref(sourceGridFlow)
        every { settings.catalogSourceViewLayout } returns mockPref(viewLayoutFlow)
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

    private fun createVm() = CatalogSmartFeedViewModel(
        context = context,
        sources = sources,
        catalog = catalog,
        metadata = metadata,
        settings = settings,
        downloads = downloads,
        extensions = extensions,
        network = network,
    )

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
        assertEquals(listOf("Safe Alpha"), state.railSources.map { it.title })

        hideNsfwFeedFlow.value = false
        val unhidden = vm.uiState.first { !it.hideNsfwInFeed && it.railSources.size == 2 }
        assertEquals(setOf("Safe Alpha", "Adult Beta"), unhidden.railSources.map { it.title }.toSet())
        collector.cancel()
        vm.clearAndAwaitForTest()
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
}
