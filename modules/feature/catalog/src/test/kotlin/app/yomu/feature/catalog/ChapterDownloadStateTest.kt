package app.yomu.feature.catalog

import app.yomu.domain.model.DownloadStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChapterDownloadStateTest {
    @Test
    fun eachChapterUsesItsOwnQueueEntryForTheButtonAndSwipe() {
        val queue = mapOf(1L to DownloadStatus.RUNNING, 2L to DownloadStatus.FAILED)
        assertEquals(RowDownload.NONE, chapterDownloadState(false, queue[3L]))
        assertEquals(RowDownload.DONE, chapterDownloadState(true, queue[3L]))
        assertEquals(RowDownload.RUNNING, chapterDownloadState(true, queue[1L]))
        assertEquals(RowDownload.FAILED, chapterDownloadState(false, queue[2L]))
        assertEquals(RowDownload.QUEUED, chapterDownloadState(false, DownloadStatus.QUEUED))
        assertEquals(RowDownload.QUEUED, chapterDownloadState(false, DownloadStatus.PAUSED))
    }
}
