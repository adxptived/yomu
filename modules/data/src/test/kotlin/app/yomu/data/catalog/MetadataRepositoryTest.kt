package app.yomu.data.catalog

import app.yomu.core.datastore.AppSettings
import app.yomu.data.tracking.Tracker
import app.yomu.data.tracking.TrackerManager
import app.yomu.domain.model.ContentType
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataRepositoryTest {
    @Test
    fun mapsASearchResultToExternalMetadata() {
        val result = TrackSearchResult(
            remoteId = 42,
            title = "One",
            altTitle = "One alt",
            coverUrl = "https://example.org/one.jpg",
            url = "https://anilist.co/manga/42",
            format = "MANGA",
            publishing = "FINISHED",
            totalChapters = 12,
            year = 2020,
            description = "A story",
        )

        val metadata = result.toExternalMetadata()

        assertEquals("AniList", metadata.provider)
        assertEquals(42L, metadata.id)
        assertEquals("One", metadata.title)
        assertEquals("https://example.org/one.jpg", metadata.coverUrl)
        assertEquals("A story", metadata.description)
        assertEquals("https://anilist.co/manga/42", metadata.url)
        assertEquals(2020, metadata.year)
        assertEquals("MANGA", metadata.format)
        assertEquals("AniList · 2020 · MANGA", metadata.subtitle)
    }

    @Test
    fun aTitleWithoutAYearOrFormatStillHasASubtitle() {
        val metadata = TrackSearchResult(remoteId = 1, title = "One", url = "u").toExternalMetadata()

        assertEquals("AniList", metadata.subtitle)
    }

    @Test
    fun myAnimeListResultsKeepTheirOwnIdentity() {
        val result = TrackSearchResult(
            remoteId = 126287,
            title = "Sousou no Frieren",
            altTitle = "Frieren: Beyond Journey's End",
            coverUrl = "https://cdn.myanimelist.net/images/manga/1.jpg",
            url = "https://myanimelist.net/manga/126287",
            format = "manga",
            publishing = "currently_publishing",
            totalChapters = 0,
            year = 2020,
            description = "An elf mage after the journey.",
        )

        val metadata = result.toExternalMetadata(MetadataProvider.MYANIMELIST)

        assertEquals("MyAnimeList", metadata.provider)
        assertEquals(MetadataProvider.MYANIMELIST, metadata.providerKind)
        assertEquals("Frieren: Beyond Journey's End", metadata.altTitle)
        assertEquals("manga", metadata.contentType)
        assertTrue("description" in metadata.provenance)
    }

    @Test
    fun aMatchWithoutACoverDoesNotClaimOne() {
        val metadata = TrackSearchResult(remoteId = 1, title = "One", url = "u").toExternalMetadata()
        assertEquals(listOf("title"), metadata.provenance)
    }

    @Test
    fun searchesShikimoriAndResolvesTrackService() = runBlocking {
        val shikiTracker = mockk<Tracker>()
        val malTracker = mockk<Tracker> { every { configured() } returns false }
        val trackers = mockk<TrackerManager> {
            every { tracker(TrackService.SHIKIMORI) } returns shikiTracker
            every { tracker(TrackService.MYANIMELIST) } returns malTracker
        }
        coEvery { shikiTracker.search("Chainsaw Man") } returns listOf(
            TrackSearchResult(
                remoteId = 116778,
                title = "Человек-бензопила",
                altTitle = "Chainsaw Man",
                url = "https://shikimori.one/mangas/116778",
                year = 2018,
            ),
        )
        val repo = MetadataRepository(trackers, mockk<AppSettings>(relaxed = true))

        val results = repo.search("Chainsaw Man", MetadataProvider.SHIKIMORI)
        assertEquals(1, results.size)
        assertEquals(MetadataProvider.SHIKIMORI, results.single().providerKind)
        assertEquals(TrackService.SHIKIMORI, MetadataRepository.trackServiceOf(MetadataProvider.SHIKIMORI))
        assertNull(MetadataRepository.trackServiceOf(MetadataProvider.MANGABAKA))
    }

    @Test
    fun autoMatchPrefersAniListFallsBackToShikimoriAndRejectsWeakMatches() = runBlocking {
        val aniList = mockk<Tracker>()
        val shiki = mockk<Tracker>()
        val mal = mockk<Tracker> { every { configured() } returns false }
        val trackers = mockk<TrackerManager> {
            every { tracker(TrackService.ANILIST) } returns aniList
            every { tracker(TrackService.SHIKIMORI) } returns shiki
            every { tracker(TrackService.MYANIMELIST) } returns mal
        }
        coEvery { aniList.search("Dandadan") } returns listOf(
            TrackSearchResult(remoteId = 132029, title = "Dandadan", url = "https://anilist.co/manga/132029"),
        )
        coEvery { aniList.search("Chainsaw Man") } throws IllegalStateException("offline")
        coEvery { shiki.search("Chainsaw Man") } returns listOf(
            TrackSearchResult(remoteId = 116778, title = "Chainsaw Man", url = "https://shikimori.one/mangas/116778"),
        )
        coEvery { aniList.search("One") } returns listOf(
            TrackSearchResult(remoteId = 30013, title = "One Piece", url = "https://anilist.co/manga/30013"),
        )
        coEvery { shiki.search("One") } returns emptyList()

        val settings = mockk<AppSettings>(relaxed = true)
        coEvery { settings.metadataProviderManga.get() } returns MetadataProvider.ANILIST
        coEvery { settings.metadataProviderNovel.get() } returns MetadataProvider.SHIKIMORI
        val repo = MetadataRepository(trackers, settings)

        val confident = repo.autoMatch("Dandadan", ContentType.MANGA)
        assertEquals(MetadataProvider.ANILIST, confident?.providerKind)

        val fallback = repo.autoMatch("Chainsaw Man", ContentType.MANGA)
        assertEquals(MetadataProvider.SHIKIMORI, fallback?.providerKind)

        val ambiguous = repo.autoMatch("One", ContentType.MANGA)
        assertNull(ambiguous)

        coEvery { shiki.search("Dandadan") } returns listOf(
            TrackSearchResult(remoteId = 10, title = "Dandadan", url = "https://shikimori.io/mangas/10"),
        )
        assertEquals(MetadataProvider.SHIKIMORI, repo.autoMatch("Dandadan", ContentType.NOVEL)?.providerKind)

        val ignoredBook = repo.autoMatch("Dandadan", ContentType.BOOK)
        assertNull(ignoredBook)
    }
}
