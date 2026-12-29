package app.yomu.feature.catalog

import app.yomu.domain.tracking.TrackQuery
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TrackSearchStateTest {
    @Test
    fun `tracker duplicates cannot collide in lazy rows or compete with themselves`() = runBlocking {
        val row = TrackSearchResult(1L, "Berserk", url = "url")
        val pending = TrackSearchState(TrackService.ANILIST, "Berserk", loading = true)
        val done = pending.rankedResults(TrackQuery("Berserk"), listOf(row, row.copy(title = "Other")))
        assertEquals(listOf(row), done.results)
        assertEquals(row, done.match?.best?.result)
        assertFalse(done.loading)
        val cleared = done.newQuery("")
        assertNull(cleared.results)
        assertNull(cleared.match)
        assertFalse(cleared.loading)
    }
}
