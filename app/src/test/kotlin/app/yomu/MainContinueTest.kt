package app.yomu

import app.yomu.core.datastore.NavContinueMode
import app.yomu.data.repository.ReadingHistoryItem
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MainContinueTest {
    private fun item(book: Long? = null, catalog: Long? = null, audio: Boolean = false, manga: Boolean = false) =
        ReadingHistoryItem("key", LocalDate.of(2026, 1, 1), 1L, "Title", null, null, 0, 0, book, null, false, catalog, null, 0, null, manga, audio)

    @Test
    fun `resume modes choose only eligible content and empty history stays empty`() {
        val entries = listOf(item(book = 1), item(catalog = 2, manga = true), item(book = 3, audio = true))
        assertEquals(1L, latestForShortcut(entries, NavContinueMode.RECENT)?.bookId)
        assertEquals(1L, latestForShortcut(entries, NavContinueMode.BOOKS)?.bookId)
        assertEquals(2L, latestForShortcut(entries, NavContinueMode.MANGA_AND_NOVELS)?.catalogItemId)
        assertEquals(3L, latestForShortcut(entries, NavContinueMode.AUDIO)?.bookId)
        assertNull(latestForShortcut(emptyList(), NavContinueMode.RECENT))
    }
}
