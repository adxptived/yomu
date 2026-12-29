package app.yomu.feature.catalog

import app.yomu.core.database.TrackEntity
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.Pref
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.audio.AudiobookStore
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.catalog.MetadataRepository
import app.yomu.data.download.DownloadRepository
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceManager
import app.yomu.data.tracking.TrackerManager
import app.yomu.data.work.WorkScheduler
import app.yomu.domain.catalog.ChapterDisplay
import app.yomu.domain.model.PersonalMark
import app.yomu.domain.model.ReadingStatus
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ContentType
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.model.TrackerPage
import app.yomu.domain.model.TrackerPerson
import app.yomu.domain.model.TrackerRecommendation
import app.yomu.domain.model.TrackerSection
import app.yomu.domain.model.TrackerTitleDetails
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.model.ChapterInfo
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TitleViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val entryId = 42L

    private lateinit var catalog: CatalogRepository
    private lateinit var downloads: DownloadRepository
    private lateinit var sources: SourceManager
    private lateinit var settings: AppSettings
    private lateinit var trackers: TrackerManager
    private lateinit var audiobooks: AudiobookStore
    private lateinit var scheduler: WorkScheduler
    private lateinit var metadata: MetadataRepository
    private lateinit var network: NetworkMonitor

    private val entryFlow = MutableStateFlow<CatalogEntry?>(null)
    private val linkFlow = MutableStateFlow<ExternalMetadata?>(null)
    private val tracksFlow = MutableStateFlow<List<TrackEntity>>(emptyList())
    private val incognitoFlow = MutableStateFlow(false)
    private val dismissedFlow = MutableStateFlow<Set<String>>(emptySet())
    private val metadataLinksFlow = MutableStateFlow<Map<Long, ExternalMetadata>>(emptyMap())
    private val onlineFlow = MutableStateFlow(true)

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(dispatcher)
        catalog = mockk(relaxed = true)
        downloads = mockk(relaxed = true)
        sources = mockk(relaxed = true)
        settings = mockk(relaxed = true)
        trackers = mockk(relaxed = true)
        audiobooks = mockk(relaxed = true)
        scheduler = mockk(relaxed = true)
        metadata = mockk(relaxed = true)
        network = mockk(relaxed = true)

        every { catalog.observeEntry(entryId) } returns entryFlow
        every { catalog.health } returns MutableStateFlow<Map<Long, SourceHealth>>(emptyMap())
        every { catalog.observeChapters(entryId) } returns flowOf(emptyList())
        every { catalog.observeChapterDisplay(entryId) } returns flowOf(ChapterDisplay())
        every { catalog.tabs } returns mockk(relaxed = true) {
            every { observe() } returns flowOf(emptyList())
            every { observeOnline() } returns flowOf(emptyMap())
        }
        coEvery { catalog.entry(entryId) } returns null

        every { downloads.observe() } returns flowOf(emptyList())
        every { sources.sources } returns MutableStateFlow(emptyList())
        every { sources.ready } returns MutableStateFlow(true)
        every { trackers.observe(entryId) } returns tracksFlow
        every { trackers.store } returns mockk(relaxed = true) {
            every { version } returns MutableStateFlow(0)
        }

        every { settings.warnMobileReading } returns mockPref(MutableStateFlow(false))
        every { settings.incognito } returns mockPref(incognitoFlow)
        every { settings.metadataAutoMatchDismissed } returns mockPref(dismissedFlow)
        every { settings.metadataLinks } returns mockPref(metadataLinksFlow)
        every { settings.trackPromptState } returns mockPref(MutableStateFlow(emptySet()))
        every { settings.trackPromptCompletedTitles } returns mockk(relaxed = true) {
            every { flow } returns flowOf(emptySet())
        }
        every { network.online } returns onlineFlow

        every { metadata.observeLink(entryId) } returns linkFlow
        every { metadata.peekTrackerTitle(any(), any()) } returns null
        coEvery { metadata.getLink(entryId) } answers { linkFlow.value }
        coEvery { metadata.setAutomaticLink(entryId, any()) } answers {
            val found = arg<ExternalMetadata?>(1)
            linkFlow.value = found
            metadataLinksFlow.value = if (found == null) emptyMap() else mapOf(entryId to found)
        }
        coEvery { metadata.setManualLink(entryId, any()) } answers {
            val found = arg<ExternalMetadata?>(1)
            val key = entryId.toString()
            dismissedFlow.value = if (found == null) dismissedFlow.value + key else dismissedFlow.value - key
            linkFlow.value = found
            metadataLinksFlow.value = if (found == null) emptyMap() else mapOf(entryId to found)
        }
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
            state.value
        }
    }

    @Test
    fun firstRefreshCanReturnZeroBeforeTheChapterFlowCatchesUp() = runTest(dispatcher) {
        val vm = createVm()
        coEvery { catalog.refresh(entryId) } returns 0
        coEvery { catalog.chapters(entryId) } returns listOf(ChapterInfo(id = 1L, entryId = entryId, url = "/1", name = "1"))
        coEvery { catalog.hasChapters(entryId) } returns true
        vm.refresh().join()
        assertEquals(false, vm.emptyChaptersConfirmed.value)

        coEvery { catalog.chapters(entryId) } returns emptyList()
        coEvery { catalog.hasChapters(entryId) } returns false
        vm.refresh().join()
        assertTrue(vm.emptyChaptersConfirmed.value)
    }

    @Test
    fun personalMarksSurviveReopeningWithoutAddingToLibrary() = runTest(dispatcher) {
        val marks = MutableStateFlow(emptyMap<String, PersonalMark>())
        every { settings.personalMarks } returns mockPref(marks)
        entryFlow.value = sampleEntry()
        val vm = createVm()
        // Match the screen: keep entry and mark subscribed for the full edit.
        val firstScreen = backgroundScope.launch { vm.mark.collect {} }
        vm.entry.first { it != null }
        vm.updateMark { it.copy(rating = 5) }
        vm.updateMark { it.copy(status = ReadingStatus.DROPPED) }
        val expected = PersonalMark(5, ReadingStatus.DROPPED)
        // The state adapter collects on Default, outside the virtual test clock.
        suspend fun awaitMark(model: TitleViewModel, target: PersonalMark) = kotlinx.coroutines.withContext(Dispatchers.Default) {
            withTimeoutOrNull(5000) { model.mark.first { it == target } }
        }
        assertEquals(expected, awaitMark(vm, expected))
        assertEquals(expected, marks.value[sampleEntry().personalKey])
        firstScreen.cancel()
        vm.clearAndAwaitForTest()
        val reopened = createVm()
        val secondScreen = backgroundScope.launch { reopened.mark.collect {} }
        assertEquals(expected, awaitMark(reopened, expected))
        assertEquals(false, reopened.entry.value?.favorite)
        reopened.updateMark { PersonalMark() }
        assertEquals(PersonalMark(), awaitMark(reopened, PersonalMark()))
        assertTrue(marks.value.isEmpty(), marks.value.toString())
        secondScreen.cancel()
        reopened.clearAndAwaitForTest()
    }

    // Metadata flows run on Default. Virtual time can expire before a real emission reaches the test.
    private suspend fun <T> awaitTracker(block: suspend () -> T): T? =
        kotlinx.coroutines.withContext(Dispatchers.Default) { withTimeoutOrNull(3_000) { block() } }

    private fun sampleEntry() = CatalogEntry(
        id = entryId,
        sourceId = 10L,
        url = "/manga/chainsaw",
        title = "Chainsaw Man",
        type = ContentType.MANGA,
    )

    private fun sampleMetadata() = ExternalMetadata(
        provider = "AniList",
        id = 105778L,
        title = "Chainsaw Man",
        url = "https://anilist.co/manga/105778",
        year = 2018,
        format = "MANGA",
    )

    private fun sampleDetails() = TrackerTitleDetails(
        service = TrackService.ANILIST,
        id = 105778L,
        title = "Chainsaw Man",
        url = "https://anilist.co/manga/105778",
        score = 86f,
        description = "Denji makes a contract with Pochita.",
        sections = setOf(TrackerSection.CHARACTERS, TrackerSection.RECOMMENDATIONS),
    )

    private fun createVm() = TitleViewModel(
        entryId = entryId,
        catalog = catalog,
        downloads = downloads,
        sources = sources,
        settings = settings,
        trackers = trackers,
        audiobooks = audiobooks,
        scheduler = scheduler,
        metadata = metadata,
        network = network,
    )

    @Test
    fun `online manga auto matches metadata and loads tracker sections and pagination`() = runTest(dispatcher) {
        val matched = sampleMetadata()
        val details = sampleDetails()
        coEvery { metadata.autoMatch("Chainsaw Man", ContentType.MANGA) } returns matched
        coEvery { metadata.related(matched) } returns emptyList()
        coEvery { metadata.trackerTitle(TrackService.ANILIST, 105778L) } returns details
        coEvery { metadata.trackerPeople(TrackService.ANILIST, 105778L, TrackerSection.CHARACTERS, 1) } returns TrackerPage(
            items = listOf(TrackerPerson(1L, "Denji", role = "MAIN")),
            hasMore = true,
        )
        coEvery { metadata.trackerPeople(TrackService.ANILIST, 105778L, TrackerSection.CHARACTERS, 2) } returns TrackerPage(
            items = listOf(TrackerPerson(2L, "Power", role = "MAIN")),
            hasMore = false,
        )
        coEvery { metadata.trackerRecommendations(TrackService.ANILIST, 105778L, 1) } returns TrackerPage(
            items = listOf(TrackerRecommendation(99L, "Dandadan", url = "https://anilist.co/manga/132029")),
            hasMore = false,
        )

        val vm = createVm()
        val entryCollector = backgroundScope.launch { vm.entry.collect {} }
        val metaCollector = backgroundScope.launch { vm.externalMetadata.collect {} }
        val tracksCollector = backgroundScope.launch { vm.tracks.collect {} }

        entryFlow.value = sampleEntry()
        testScheduler.advanceTimeBy(1_000L)
        testScheduler.runCurrent()

        val loadedDetails = checkNotNull(
            awaitTracker { vm.trackerDetails.first { it != null } },
        ) {
            "Timed out waiting for trackerDetails (externalMetadata=${vm.externalMetadata.value}, entry=${vm.entry.value})"
        }
        assertEquals(86f, loadedDetails.score)
        val charsPage1 = checkNotNull(
            awaitTracker { vm.trackerCharacters.first { it is TrackerSectionState.Ready } },
        ) {
            "Timed out waiting for charsPage1 (state=${vm.trackerCharacters.value})"
        } as TrackerSectionState.Ready
        assertEquals(listOf("Denji"), charsPage1.items.map { it.name })
        assertTrue(charsPage1.hasMore)

        vm.loadMoreTrackerSection(TrackerSection.CHARACTERS)
        val charsPage2 = checkNotNull(
            awaitTracker {
                vm.trackerCharacters.first { it is TrackerSectionState.Ready && it.items.size == 2 }
            },
        ) {
            "Timed out waiting for charsPage2 (state=${vm.trackerCharacters.value})"
        } as TrackerSectionState.Ready
        assertEquals(listOf("Denji", "Power"), charsPage2.items.map { it.name })

        val recs = checkNotNull(
            awaitTracker { vm.trackerRecommendations.first { it is TrackerSectionState.Ready } },
        ) {
            "Timed out waiting for recs (state=${vm.trackerRecommendations.value})"
        } as TrackerSectionState.Ready
        assertEquals(listOf("Dandadan"), recs.items.map { it.title })

        entryCollector.cancel()
        metaCollector.cancel()
        tracksCollector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `linked details resume online and changing a description does not reload sections`() = runTest(dispatcher) {
        onlineFlow.value = false
        val match = sampleMetadata()
        linkFlow.value = match
        val details = sampleDetails().copy(sections = emptySet())
        coEvery { metadata.trackerTitle(TrackService.ANILIST, match.id) } returns details
        coEvery { metadata.related(match) } throws java.io.IOException()
        val vm = createVm()
        val collector = backgroundScope.launch { vm.externalMetadata.collect {} }
        vm.externalMetadata.first { it == match }
        coVerify(exactly = 0) { metadata.trackerTitle(any(), any()) }
        onlineFlow.value = true
        testScheduler.advanceTimeBy(1_000L)
        testScheduler.runCurrent()
        assertEquals(details, awaitTracker { vm.trackerDetails.first { it != null } })
        linkFlow.value = match.copy(description = "Updated description")
        vm.externalMetadata.first { it?.description == "Updated description" }
        coVerify(exactly = 1) { metadata.trackerTitle(TrackService.ANILIST, match.id) }
        collector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `incognito skips auto match`() = runTest(dispatcher) {
        incognitoFlow.value = true
        coEvery { metadata.autoMatch(any(), any()) } returns sampleMetadata()

        val vm = createVm()
        val entryCollector = backgroundScope.launch { vm.entry.collect {} }
        val metaCollector = backgroundScope.launch { vm.externalMetadata.collect {} }
        val tracksCollector = backgroundScope.launch { vm.tracks.collect {} }

        entryFlow.value = sampleEntry()

        assertNull(vm.externalMetadata.value)
        coVerify(exactly = 0) { metadata.autoMatch(any(), any()) }

        entryCollector.cancel()
        metaCollector.cancel()
        tracksCollector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `clearing metadata marks entry dismissed and stops re matching`() = runTest(dispatcher) {
        linkFlow.value = sampleMetadata()
        metadataLinksFlow.value = mapOf(entryId to sampleMetadata())
        entryFlow.value = sampleEntry()

        val vm = createVm()
        val entryCollector = backgroundScope.launch { vm.entry.collect {} }
        val metaCollector = backgroundScope.launch { vm.externalMetadata.collect {} }
        val tracksCollector = backgroundScope.launch { vm.tracks.collect {} }

        vm.linkMetadata(null)
        vm.externalMetadata.first { it == null }

        assertTrue(entryId.toString() in dismissedFlow.value)
        coVerify(exactly = 0) { metadata.autoMatch(any(), any()) }

        entryCollector.cancel()
        metaCollector.cancel()
        tracksCollector.cancel()
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `reopening a manual match searches the linked service even if AniList is preferred`() = runTest(dispatcher) {
        onlineFlow.value = false
        val shiki = MetadataProvider.SHIKIMORI
        val match = sampleMetadata().copy(provider = shiki.displayName)
        linkFlow.value = match
        coEvery { metadata.preferred(ContentType.MANGA) } returns MetadataProvider.ANILIST
        coEvery { metadata.search("Map", shiki, ContentType.MANGA) } returns listOf(match)
        val vm = createVm()
        vm.openMetadataSearch("Map")
        assertEquals(TitleViewModel.MetadataSearchState.Ready(shiki, listOf(match)), vm.metadataSearch.value)
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `manual search opens once and discards cancelled and stale matches`() = runTest(dispatcher) {
        onlineFlow.value = false
        val ai = MetadataProvider.ANILIST
        val mal = MetadataProvider.MYANIMELIST
        val previous = sampleMetadata()
        val next = previous.copy(provider = mal.displayName, id = 22L)
        val cancelled = CompletableDeferred<Unit>()
        coEvery { metadata.preferred(ContentType.MANGA) } returns ai
        coEvery { metadata.search("Original title", ai, ContentType.MANGA) } returns listOf(previous)
        coEvery { metadata.search("Slow title", ai, ContentType.MANGA) } coAnswers {
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }
        coEvery { metadata.search("New title", mal, ContentType.MANGA) } returns listOf(next)
        val vm = createVm()
        vm.openMetadataSearch("Original title")
        vm.openMetadataSearch("Original title")
        assertEquals(TitleViewModel.MetadataSearchState.Ready(ai, listOf(previous)), vm.metadataSearch.value)
        coVerify(exactly = 1) { metadata.search("Original title", ai, ContentType.MANGA) }
        vm.searchMetadata("Slow title", ai)
        vm.searchMetadata("Slow title", ai)
        coVerify(exactly = 1) { metadata.search("Slow title", ai, ContentType.MANGA) }
        vm.searchMetadata("New title", mal)
        cancelled.await()
        assertEquals(TitleViewModel.MetadataSearchState.Ready(mal, listOf(next)), vm.metadataSearch.value)
        vm.applyMetadataMatch(previous)
        vm.editMetadataQuery()
        vm.applyMetadataMatch(next)
        vm.closeMetadataSearch()
        coVerify(exactly = 0) { metadata.setManualLink(any(), any()) }
        assertEquals(TitleViewModel.MetadataSearchState.Idle, vm.metadataSearch.value)
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `switching back reuses unique matches until refresh or close`() = runTest(dispatcher) {
        onlineFlow.value = false
        val ai = MetadataProvider.ANILIST
        val other = MetadataProvider.SHIKIMORI
        val match = sampleMetadata()
        every { metadata.providers() } returns listOf(
            app.yomu.domain.model.MetadataProviderState(ai, app.yomu.domain.model.MetadataAvailability.READY),
        )
        coEvery { metadata.search("Map", ai, ContentType.MANGA) } returns listOf(match, match)
        coEvery { metadata.search("Map", other, ContentType.MANGA) } returns emptyList()
        val vm = createVm()
        vm.searchMetadata(" Map ", ai)
        vm.switchMetadataProvider(other, "Map")
        vm.switchMetadataProvider(ai, "Map")
        assertEquals(TitleViewModel.MetadataSearchState.Ready(ai, listOf(match)), vm.metadataSearch.value)
        coVerify(exactly = 1) { metadata.search("Map", ai, ContentType.MANGA) }
        vm.searchMetadata("Map")
        vm.closeMetadataSearch()
        vm.switchMetadataProvider(ai, "Map")
        coVerify(exactly = 3) { metadata.search("Map", ai, ContentType.MANGA) }
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `a stalled provider times out and can be retried`() = runTest(dispatcher) {
        onlineFlow.value = false
        val provider = MetadataProvider.ANILIST
        coEvery { metadata.search("Map", provider, ContentType.MANGA) } coAnswers { awaitCancellation() }
        val vm = createVm()
        vm.searchMetadata("Map", provider)
        testScheduler.advanceTimeBy(15_001)
        assertInstanceOf(TitleViewModel.MetadataSearchState.Failed::class.java, vm.metadataSearch.value)
        coEvery { metadata.search("Map", provider, ContentType.MANGA) } returns emptyList()
        vm.searchMetadata("Map", provider)
        assertEquals(TitleViewModel.MetadataSearchState.Ready(provider, emptyList()), vm.metadataSearch.value)
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `refresh keeps matches visible even when the provider fails`() = runTest(dispatcher) {
        onlineFlow.value = false
        val ai = MetadataProvider.ANILIST
        val match = sampleMetadata()
        val refresh = CompletableDeferred<List<ExternalMetadata>>()
        coEvery { metadata.search("Map", ai, ContentType.MANGA) } returns listOf(match)
        val vm = createVm()
        vm.searchMetadata("Map", ai)
        coEvery { metadata.search("Map", ai, ContentType.MANGA) } coAnswers { refresh.await() }
        vm.searchMetadata("Map", ai)
        val pending = vm.metadataSearch.value as TitleViewModel.MetadataSearchState.Ready
        assertTrue(pending.refreshing)
        assertEquals(listOf(match), pending.results)
        refresh.completeExceptionally(java.io.IOException())
        val failed = vm.metadataSearch.value as TitleViewModel.MetadataSearchState.Ready
        assertTrue(!failed.refreshing && failed.refreshError != null)
        assertEquals(listOf(match), failed.results)
        vm.clearAndAwaitForTest()
    }

    @Test
    fun `failed write keeps results and a successful retry signals completion`() = runTest(dispatcher) {
        onlineFlow.value = false
        val match = sampleMetadata()
        val provider = MetadataProvider.ANILIST
        val result = CompletableDeferred<Unit>()
        coEvery { metadata.search("Map", provider, ContentType.MANGA) } returns listOf(match)
        coEvery { metadata.setManualLink(entryId, match) } coAnswers { result.await() }
        val vm = createVm()
        vm.searchMetadata("Map", provider)
        vm.applyMetadataMatch(match)
        vm.applyMetadataMatch(match)
        assertEquals(TitleViewModel.MetadataWrite.Saving, vm.metadataWrite.value)
        result.completeExceptionally(java.io.IOException())
        assertInstanceOf(TitleViewModel.MetadataWrite.Failed::class.java, vm.metadataWrite.value)
        assertEquals(TitleViewModel.MetadataSearchState.Ready(provider, listOf(match)), vm.metadataSearch.value)
        coVerify(exactly = 1) { metadata.setManualLink(entryId, match) }
        coEvery { metadata.setManualLink(entryId, match) } answers { linkFlow.value = match }
        vm.applyMetadataMatch(match)
        vm.metadataApplied.first()
        assertEquals(match, linkFlow.value)
        assertEquals(TitleViewModel.MetadataSearchState.Idle, vm.metadataSearch.value)
        vm.clearAndAwaitForTest()
    }

}
