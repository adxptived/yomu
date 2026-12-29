package app.yomu.feature.reader

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReaderCompletionTest {
    @Test
    fun simultaneousEdgesAndReopenWriteOnceUntilReset() = runTest {
        var finished = false
        var writes = 0
        suspend fun reachEnd() = ReaderWrites.finish(42L, { !finished }) {
            yield()
            finished = true
            writes++
        }
        List(10) { launch { reachEnd() } }.forEach { it.join() }
        reachEnd()
        assertEquals(1, writes)
        finished = false
        reachEnd()
        assertEquals(2, writes)
    }

    @Test
    fun temporaryAndPrivateReadsDoNotWrite() = runTest {
        ReaderWrites.finish(-1L, { true }) { error("temporary") }
        ReaderWrites.finish(42L, { false }) { error("private") }
    }
}
