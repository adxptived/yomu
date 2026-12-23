package app.yomu.feature.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DocxLayoutProgressTest {
    @Test
    fun `progress fraction handles single and multi page documents`() {
        assertEquals(1f, docxProgressFraction(page = 1, pages = 1))
        assertEquals(0f, docxProgressFraction(page = 1, pages = 5))
        assertEquals(0.5f, docxProgressFraction(page = 3, pages = 5))
        assertEquals(1f, docxProgressFraction(page = 5, pages = 5))
        assertEquals(0f, docxProgressFraction(page = 0, pages = 5))
        assertEquals(1f, docxProgressFraction(page = 9, pages = 5))
    }

    @Test
    fun `page for fraction round trips and clamps`() {
        assertEquals(1, docxPageForFraction(0f, 1))
        assertEquals(1, docxPageForFraction(1f, 1))
        assertEquals(1, docxPageForFraction(-0.5f, 5))
        assertEquals(3, docxPageForFraction(0.5f, 5))
        assertEquals(5, docxPageForFraction(1f, 5))
        assertEquals(5, docxPageForFraction(2f, 5))
    }

    @Test
    fun `restores from shared book progress when local cache is missing or stale`() {
        assertFalse(shouldRestoreDocxFromBookProgress(savedProgress = null, prefPage = 3, prefProgress = 0.5f))
        assertFalse(shouldRestoreDocxFromBookProgress(savedProgress = 0f, prefPage = 0, prefProgress = -1f))
        assertTrue(shouldRestoreDocxFromBookProgress(savedProgress = 0.4f, prefPage = 0, prefProgress = -1f))
        assertTrue(shouldRestoreDocxFromBookProgress(savedProgress = 0.4f, prefPage = 5, prefProgress = -1f))
        assertFalse(shouldRestoreDocxFromBookProgress(savedProgress = 0.50f, prefPage = 3, prefProgress = 0.51f))
        assertTrue(shouldRestoreDocxFromBookProgress(savedProgress = 0.75f, prefPage = 3, prefProgress = 0.50f))
    }
}
