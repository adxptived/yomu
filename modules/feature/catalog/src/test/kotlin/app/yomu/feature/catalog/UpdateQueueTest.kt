package app.yomu.feature.catalog

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class UpdateQueueTest {
    @Test
    fun batchHandlesCancellationAndFailureIndependently() = runBlocking {
        val queue = UpdateQueue()
        val batch = (1..17).map { QueueEntry(it.toString(), "Package $it") }
        val attempts = mutableListOf<String>()
        queue.execute(batch + batch.first()) { pkg ->
            attempts += pkg
            if (pkg == "1") {
                queue.cancel("1")
                queue.cancel("5")
                queue.execute(batch) { error("duplicate batch") }
            }
            if (pkg == "9") error("offline")
        }
        assertEquals(batch.map { it.pkg } - "5", attempts)
        assertEquals(15, queue.state.value.count { it.phase == UpdatePhase.DONE })
        val failed = queue.state.value.filter { it.phase == UpdatePhase.FAILED }
        assertEquals(listOf("9"), failed.map { it.pkg })
        queue.execute(batch.filter { item -> failed.any { it.pkg == item.pkg } }) { attempts += it }
        assertEquals(17, attempts.size)
        assertEquals("9", attempts.last())
        assertEquals(UpdatePhase.DONE, queue.state.value.single().phase)
    }
}
