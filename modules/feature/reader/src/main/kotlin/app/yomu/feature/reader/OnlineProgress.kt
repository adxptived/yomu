package app.yomu.feature.reader

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Keep the legacy Room column compatible while distinguishing text offsets from zero-based image pages. */
internal sealed interface ChapterAnchor {
    val value: Int
    data class Text(override val value: Int) : ChapterAnchor
    data class Page(override val value: Int) : ChapterAnchor
}

/** Process-wide per-chapter lock + version table so fast close -> reopen never overwrites newer progress. */
internal object OnlineChapterWrites {
    private val locks = Array(32) { Mutex() }
    private val latest = ConcurrentHashMap<Long, Long>()
    private val sequence = AtomicLong()

    fun next(chapterId: Long): Long = latest.compute(chapterId) { _, _ -> sequence.incrementAndGet() }!!

    fun isLatest(chapterId: Long, version: Long): Boolean = latest[chapterId] == version

    fun complete(chapterId: Long, version: Long) {
        latest.remove(chapterId, version)
    }

    suspend fun <T> withLock(chapterId: Long, block: suspend () -> T): T {
        if (chapterId <= 0) return block()
        return locks[chapterId.hashCode().and(Int.MAX_VALUE) % locks.size].withLock { block() }
    }
}

/** Serialize transitions and coalesce movement within a chapter. The writer scope survives navigation. */
internal class OnlineProgress(
    private val scope: CoroutineScope,
    private val write: suspend (Long, ChapterAnchor, Boolean, Long) -> Unit,
) {
    private data class Pending(val id: Long, val anchor: ChapterAnchor, val finished: Boolean, val generation: Long, val version: Long)

    private var pending: Pending? = null
    private var timer: Job? = null
    private var tail: Job? = null

    @Synchronized
    fun schedule(id: Long, anchor: ChapterAnchor, finished: Boolean, generation: Long) {
        if (id <= 0 || anchor.value < 0) return
        if (pending?.id != id) flush()
        timer?.cancel()
        val next = Pending(id, anchor, finished, generation, OnlineChapterWrites.next(id))
        pending = next
        if (finished) flush() else timer = scope.launch {
            delay(800)
            synchronized(this@OnlineProgress) {
                if (pending === next) flush()
            }
        }
    }

    @Synchronized
    fun discard() {
        timer?.cancel()
        timer = null
        pending = null
    }

    @Synchronized
    fun flush(): Job? {
        val next = pending ?: return tail
        discard()
        val previous = tail
        return scope.launch {
            previous?.join()
            try {
                OnlineChapterWrites.withLock(next.id) {
                    if (!OnlineChapterWrites.isLatest(next.id, next.version)) return@withLock
                    write(next.id, next.anchor, next.finished, next.generation)
                    OnlineChapterWrites.complete(next.id, next.version)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Timber.w(e, "Saving chapter progress")
            }
        }.also { tail = it }
    }
}
