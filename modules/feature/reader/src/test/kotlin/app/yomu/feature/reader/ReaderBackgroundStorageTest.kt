package app.yomu.feature.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class ReaderBackgroundStorageTest {

    @Test
    fun `scopeKey isolates per-book local and online scopes from global`() {
        val global = ReaderBackgroundStorage.scopeKey(bookId = 7L, entryId = null, perBook = false)
        val bookA = ReaderBackgroundStorage.scopeKey(bookId = 7L, entryId = null, perBook = true)
        val bookB = ReaderBackgroundStorage.scopeKey(bookId = 8L, entryId = null, perBook = true)
        val online = ReaderBackgroundStorage.scopeKey(bookId = -1L, entryId = 42L, perBook = true)

        assertEquals("global", global)
        assertEquals("book_7", bookA)
        assertEquals("book_8", bookB)
        assertEquals("entry_42", online)
        assertNotEquals(bookA, bookB)
        assertNotEquals(bookA, global)
    }

    @Test
    fun `calculateInSampleSize downsamples oversized dimensions`() {
        assertEquals(1, ReaderBackgroundStorage.calculateInSampleSize(1920, 1080, ReaderBackgroundStorage.MAX_DIMENSION))
        assertEquals(2, ReaderBackgroundStorage.calculateInSampleSize(6000, 4000, ReaderBackgroundStorage.MAX_DIMENSION))
        assertEquals(4, ReaderBackgroundStorage.calculateInSampleSize(9000, 3000, ReaderBackgroundStorage.MAX_DIMENSION))
    }
}
