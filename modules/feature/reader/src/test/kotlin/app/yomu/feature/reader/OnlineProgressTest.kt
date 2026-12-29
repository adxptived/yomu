package app.yomu.feature.reader

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OnlineProgressTest {
    @Test
    fun quickBackAndNormalPausePersistOnlyTheLatestOffset() = runTest {
        for (wait in listOf(100L, 1200L)) {
            val saved = mutableListOf<ChapterAnchor>()
            val writer = OnlineProgress(this) { _, anchor, _, _ -> saved += anchor }
            writer.schedule(1, ChapterAnchor.Text(300), false, 0)
            writer.schedule(1, ChapterAnchor.Text(8400), false, 0)
            delay(wait)
            writer.flush()?.join()
            assertEquals(listOf(ChapterAnchor.Text(8400)), saved)
        }
    }

    @Test
    fun finishPrecedesNewChapterAndPrivacyClearsPendingWrite() = runTest {
        val saved = mutableListOf<Pair<Long, Boolean>>()
        val writer = OnlineProgress(this) { id, _, finished, _ ->
            delay(50)
            saved += id to finished
        }
        writer.schedule(1, ChapterAnchor.Page(3), false, 0)
        writer.schedule(1, ChapterAnchor.Page(4), true, 0)
        writer.schedule(2, ChapterAnchor.Page(0), false, 0)
        writer.flush()?.join()
        writer.schedule(2, ChapterAnchor.Page(2), false, 0)
        writer.discard()
        delay(1200)
        assertEquals(listOf(1L to true, 2L to false), saved)
    }
}
