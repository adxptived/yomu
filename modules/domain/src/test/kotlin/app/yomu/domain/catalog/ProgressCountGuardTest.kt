package app.yomu.domain.catalog

import app.yomu.domain.model.ChapterInfo
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProgressCountGuardTest {
    @Test
    fun `an appended chapter cannot inherit a mark written for a shorter list`() {
        val chapters = (1L..7L).map { id ->
            ChapterInfo(id = id, entryId = 1, url = "/new/$id", name = "Chapter $id", number = id.toFloat())
        }
        val order = ChapterOrder.positions(chapters.reversed())
        assertTrue(ChapterOrder.canCarryProgress(6, order.getValue(6)))
        assertFalse(ChapterOrder.canCarryProgress(6, order.getValue(7)))
        assertTrue(ChapterOrder.canCarryProgress(0, order.getValue(7)))
    }
}
