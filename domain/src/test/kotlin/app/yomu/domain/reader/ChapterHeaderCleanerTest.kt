package app.yomu.domain.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ChapterHeaderCleanerTest {
    @Test fun `off mode keeps block unchanged`() {
        val source = "12\nThe Return\nBody"
        assertEquals(source, ChapterHeaderCleaner.clean(source, "12", "The Return", HeaderRedundancy.OFF))
    }

    @Test fun `number mode removes standalone and prefixed chapter numbers`() {
        assertEquals("The Return\nBody", ChapterHeaderCleaner.clean("Chapter 12\nThe Return\nBody", "12", "The Return", HeaderRedundancy.NUMBER))
        assertEquals("Body", ChapterHeaderCleaner.clean("Глава 12\nBody", "12", null, HeaderRedundancy.NUMBER))
        assertEquals("The Return", ChapterHeaderCleaner.clean("Chapter 12: The Return", "12", "The Return", HeaderRedundancy.NUMBER))
    }

    @Test fun `name mode removes repeated title while preserving whitespace normalization`() {
        assertEquals("Body paragraph.", ChapterHeaderCleaner.clean("  The   Return \nBody paragraph.", "12", "The Return", HeaderRedundancy.NAME))
    }

    @Test fun `removes repeated number and name only from first block`() {
        assertEquals("Body", ChapterHeaderCleaner.clean("12\nThe Return\nBody", "12", "The Return", HeaderRedundancy.BOTH))
        assertEquals("Body", ChapterHeaderCleaner.clean("Chapter 12 — The Return\nBody", "12", "The Return", HeaderRedundancy.BOTH))
    }

    @Test fun `does not remove near matches`() {
        val source = "120\nBody"
        assertEquals(source, ChapterHeaderCleaner.clean(source, "12", null, HeaderRedundancy.NUMBER))
        val prose = "12 apples fell from the tree."
        assertEquals(prose, ChapterHeaderCleaner.clean(prose, "12", "The Return", HeaderRedundancy.NUMBER))
    }

    @Test fun `formatChapterNumber formats integer and fractional numbers`() {
        assertEquals("12", ChapterHeaderCleaner.formatChapterNumber(12.0f))
        assertEquals("12.5", ChapterHeaderCleaner.formatChapterNumber(12.5f))
        assertNull(ChapterHeaderCleaner.formatChapterNumber(-1f))
        assertNull(ChapterHeaderCleaner.formatChapterNumber(null))
    }
}
