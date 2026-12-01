package app.yomu.feature.audio

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class AudioHistoryStoreTest {
    @TempDir lateinit var folder: File

    @Test
    fun rejectedPendingWriteLeavesPublicHistoryUntouched() = runBlocking {
        val store = AudioHistoryStore(folder)
        val first = AudioPositionEvent(0, 1000, 0, 2000, AudioHistory.SEEK, 1000)
        val pending = first.copy(fromMs = 2000, toMs = 3000, at = 2000)
        val next = first.copy(fromMs = 4000, toMs = 5000, at = 9000)

        store.write(1, listOf(first)) { true }
        store.write(1, listOf(first, pending)) { false }
        assertEquals(listOf(first), store.read(1))

        store.write(1, listOf(first, next)) { true }
        assertEquals(listOf(first, next), store.read(1))
    }
}
