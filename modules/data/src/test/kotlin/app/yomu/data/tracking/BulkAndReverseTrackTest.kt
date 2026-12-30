package app.yomu.data.tracking

import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BulkAndReverseTrackTest {
    @Test
    fun `TrackSearchResult metadataSummary formats type year chapters and score`() {
        val result = TrackSearchResult(
            remoteId = 101L,
            title = "Berserk",
            altTitle = "ベルセルク",
            url = "https://anilist.co/manga/30002",
            format = "Manga",
            year = 1989,
            totalChapters = 376,
            score = 93f,
            service = TrackService.ANILIST,
        )
        assertEquals("Manga · 1989 · 376 ch · 9.3", result.metadataSummary())
    }

    @Test
    fun `BulkTrackLinker defaultRateLimitMs is positive for every service`() {
        for (service in TrackService.entries) {
            assertTrue(BulkTrackLinker.defaultRateLimitMs(service) > 0L)
        }
    }
}
