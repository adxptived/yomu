package app.yomu.feature.reader

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Serializes writes across reader instances, including a close followed by an immediate reopen. */
internal object ReaderWrites {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val latest = ConcurrentHashMap<Long, Long>()
    private val sequence = AtomicLong()
    private val locks = Array(32) { Mutex() }

    fun next(bookId: Long): Long = latest.compute(bookId) { _, _ -> sequence.incrementAndGet() }!!

    /** Reads book progress under the same per-book lock as [commit] so a fast close -> reopen sees the flushed page. */
    suspend fun <T> read(bookId: Long, block: suspend () -> T): T {
        if (bookId <= 0) return block()
        return locks[bookId.hashCode().and(Int.MAX_VALUE) % locks.size].withLock { block() }
    }

    // Edge, final page and TTS can all arrive for the same book. Recheck persisted
    // status under the same lock as progress writes, including across reopens.
    suspend fun finish(bookId: Long, shouldWrite: suspend () -> Boolean, write: suspend () -> Unit) {
        if (bookId <= 0) return
        locks[bookId.hashCode().and(Int.MAX_VALUE) % locks.size].withLock {
            if (shouldWrite()) write()
        }
    }

    suspend fun commit(
        bookId: Long,
        version: Long,
        allowed: suspend () -> Boolean,
        write: suspend () -> Unit,
    ) {
        val lock = locks[bookId.hashCode().and(Int.MAX_VALUE) % locks.size]
        for (attempt in 0..2) {
            if (attempt > 0) delay(150L * attempt)
            try {
                lock.withLock {
                    if (latest[bookId] != version || !allowed()) return
                    write()
                    latest.remove(bookId, version)
                }
                return
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (attempt == 2) throw failure
            }
        }
    }
}
