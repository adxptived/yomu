package app.yomu.data.source.audiobookshelf

import app.yomu.core.database.RemoteBookBindingEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.data.source.SourceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

sealed interface AbsSyncOutcome {
    data class Pulled(val positionMs: Long, val isFinished: Boolean) : AbsSyncOutcome
    data class Pushed(val positionMs: Long) : AbsSyncOutcome
    data object UpToDate : AbsSyncOutcome
    data object Unbound : AbsSyncOutcome
    data class Failed(val error: Throwable) : AbsSyncOutcome
}

/**
 * Two-way playback progress synchronizer between local Yomu audiobooks and a connected Audiobookshelf server.
 * Uses `remote_book_bindings` (Room v23) and last-write-wins timestamp comparison.
 */
class AudiobookshelfSync(
    private val db: YomuDatabase,
    private val sources: SourceManager,
) {
    suspend fun bind(bookId: Long, sourceId: Long, remoteItemId: String) = withContext(Dispatchers.IO) {
        db.remoteBookBindings().upsert(
            RemoteBookBindingEntity(
                bookId = bookId,
                sourceId = sourceId,
                remoteItemId = remoteItemId,
                lastSyncedPosMs = 0L,
                lastSyncedAt = 0L,
            ),
        )
    }

    suspend fun bindingFor(bookId: Long): RemoteBookBindingEntity? = withContext(Dispatchers.IO) {
        db.remoteBookBindings().get(bookId)
    }

    /**
     * Reconciles local playback [localPositionMs] / [localDurationMs] / [localUpdatedAtMs] with the Audiobookshelf
     * server. Compares the server's `lastUpdateMs` against the last server timestamp recorded in `binding.lastSyncedAt`
     * so device clock skew never clobbers newer progress from another device.
     */
    suspend fun syncBook(
        bookId: Long,
        localPositionMs: Long,
        localDurationMs: Long,
        localUpdatedAtMs: Long,
        isFinished: Boolean = false,
    ): AbsSyncOutcome = withContext(Dispatchers.IO) {
        val binding = db.remoteBookBindings().get(bookId) ?: return@withContext AbsSyncOutcome.Unbound
        val source = sources.get(binding.sourceId) as? AudiobookshelfSource ?: return@withContext AbsSyncOutcome.Unbound
        try {
            val remote = source.api.getProgress(binding.remoteItemId)
            if (remote != null && remote.lastUpdateMs > binding.lastSyncedAt) {
                val noLocalChangeSinceSync = binding.lastSyncedAt > 0L && localPositionMs == binding.lastSyncedPosMs
                val remoteNewerThanLocal = noLocalChangeSinceSync || remote.lastUpdateMs > localUpdatedAtMs
                if (remoteNewerThanLocal) {
                    val remoteMs = (remote.currentTimeSec * 1000.0).toLong().coerceAtLeast(0L)
                    db.remoteBookBindings().recordSync(bookId, remoteMs, remote.lastUpdateMs)
                    return@withContext AbsSyncOutcome.Pulled(remoteMs, remote.isFinished)
                }
            }
            if (localPositionMs != binding.lastSyncedPosMs || (isFinished && remote?.isFinished != true)) {
                val (ok, serverTimeMs) = source.api.updateProgressWithServerTime(
                    itemId = binding.remoteItemId,
                    currentTimeSec = localPositionMs / 1000.0,
                    durationSec = localDurationMs / 1000.0,
                    isFinished = isFinished,
                )
                if (ok) {
                    val syncedAt = maxOf(binding.lastSyncedAt, serverTimeMs ?: remote?.lastUpdateMs ?: binding.lastSyncedAt)
                    db.remoteBookBindings().recordSync(bookId, localPositionMs, syncedAt)
                    return@withContext AbsSyncOutcome.Pushed(localPositionMs)
                }
            }
            AbsSyncOutcome.UpToDate
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Audiobookshelf progress sync failed for book $bookId")
            AbsSyncOutcome.Failed(e)
        }
    }

    /**
     * Pushes local playback progress to Audiobookshelf without issuing a redundant `GET /api/me/progress`.
     * Used during periodic in-session saves and pause/stop flushes; full reconciliation runs on book open/resume.
     */
    suspend fun pushProgress(
        bookId: Long,
        localPositionMs: Long,
        localDurationMs: Long,
        isFinished: Boolean = false,
    ): AbsSyncOutcome = withContext(Dispatchers.IO) {
        val binding = db.remoteBookBindings().get(bookId) ?: return@withContext AbsSyncOutcome.Unbound
        val source = sources.get(binding.sourceId) as? AudiobookshelfSource ?: return@withContext AbsSyncOutcome.Unbound
        if (!isFinished && localPositionMs == binding.lastSyncedPosMs) return@withContext AbsSyncOutcome.UpToDate
        try {
            val (ok, serverTimeMs) = source.api.updateProgressWithServerTime(
                itemId = binding.remoteItemId,
                currentTimeSec = localPositionMs / 1000.0,
                durationSec = localDurationMs / 1000.0,
                isFinished = isFinished,
            )
            if (ok) {
                val syncedAt = maxOf(binding.lastSyncedAt, serverTimeMs ?: binding.lastSyncedAt)
                db.remoteBookBindings().recordSync(bookId, localPositionMs, syncedAt)
                AbsSyncOutcome.Pushed(localPositionMs)
            } else {
                AbsSyncOutcome.UpToDate
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Audiobookshelf progress push failed for book $bookId")
            AbsSyncOutcome.Failed(e)
        }
    }
}
