package app.yomu.domain.tracking

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TrackerLibraryMergerTest {
    private fun entry(service: TrackService, title: String, progress: Float) = TrackEntry(service, 1, title = title, url = "u/$title", lastChapterRead = progress)

    @Test fun `same title merges once and reports missing services`() {
        val result = TrackerLibraryMerger.merge(
            mapOf(
                TrackService.ANILIST to listOf(entry(TrackService.ANILIST, "The Work", 3f)),
                TrackService.MYANIMELIST to listOf(entry(TrackService.MYANIMELIST, "The Work", 4f)),
                TrackService.KITSU to emptyList(),
            ),
        ).single()
        assertTrue(result.outOfSync)
        assertEquals(setOf(TrackService.KITSU), result.missingOn)
        assertEquals(2, result.entries.size)
    }
}
