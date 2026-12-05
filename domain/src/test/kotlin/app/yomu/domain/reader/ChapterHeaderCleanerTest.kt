package app.yomu.domain.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChapterHeaderCleanerTest {
    @Test fun `removes repeated number and name only from first block`() {
        assertEquals("Body", ChapterHeaderCleaner.clean("12\nThe Return\nBody", "12", "The Return", HeaderRedundancy.BOTH))
    }

    @Test fun `does not remove near matches`() {
        val source = "120\nBody"
        assertEquals(source, ChapterHeaderCleaner.clean(source, "12", null, HeaderRedundancy.NUMBER))
    }
}
