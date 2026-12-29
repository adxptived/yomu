package app.yomu.feature.reader

import app.yomu.domain.model.Locator

/** Holds the debounced position and invalidates work claimed before a privacy change. */
internal class PendingReaderProgress(private val bookId: Long = 0L) {
    data class Write(val locator: Locator, val generation: Long, val version: Long)

    private var incognito: Boolean? = null
    private var generation = 0L
    private var pending: Write? = null

    @Synchronized
    fun setIncognito(enabled: Boolean): Boolean {
        if (incognito == enabled) return false
        incognito = enabled
        generation++
        pending = null
        return true
    }

    @Synchronized
    fun schedule(locator: Locator): Boolean {
        if (incognito != false) return false
        pending = Write(locator, generation, ReaderWrites.next(bookId))
        return true
    }

    @Synchronized
    fun take(): Write? = pending.also { pending = null }

    /**
     * Restores a failed write so the next flush can retry once storage or DB recovers, without overwriting a newer
     * position or reviving a write invalidated by an incognito toggle (4.1).
     */
    @Synchronized
    fun requeueOnFailure(write: Write): Boolean {
        if (incognito != false || write.generation != generation || pending != null) return false
        pending = write
        return true
    }

    @Synchronized
    fun activeGeneration(): Long? = generation.takeIf { incognito == false }

    @Synchronized
    fun isCurrent(stamp: Long): Boolean = incognito == false && stamp == generation
}
