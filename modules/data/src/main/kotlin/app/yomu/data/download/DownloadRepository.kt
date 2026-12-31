package app.yomu.data.download

import android.content.Context
import androidx.room.withTransaction
import app.yomu.core.common.AppError
import app.yomu.core.common.Files
import app.yomu.core.common.ImageCache
import app.yomu.core.database.DownloadTaskEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkClients
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.R
import app.yomu.data.book.Xhtml
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.catalog.ImageSniffer
import app.yomu.data.catalog.NotAnImageException
import app.yomu.data.catalog.UpdateCheckResult
import app.yomu.data.library.ImportOutcome
import app.yomu.data.library.ImportService
import app.yomu.data.repository.toDomain
import app.yomu.data.work.DownloadWorker
import app.yomu.domain.catalog.ChapterOrder
import app.yomu.domain.download.DownloadRetention
import app.yomu.domain.download.RetentionItem
import app.yomu.domain.download.RetentionSettings
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ContentType
import app.yomu.domain.model.ChapterInfo
import app.yomu.domain.model.DownloadItem
import app.yomu.domain.model.DownloadKind
import app.yomu.domain.model.DownloadStatus
import app.yomu.source.HttpStatusException
import app.yomu.source.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.IOException
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

data class StorageUsage(
    val books: Long,
    val chapters: Long,
    val covers: Long,
    val cache: Long,
    val converted: Long,
    val imageCache: Long = 0L,
    val audioCache: Long = 0L,
    val networkCache: Long = 0L,
    val tempCache: Long = 0L,
) {
    val total: Long get() = books + chapters + covers + cache + converted
}

/** Progress of the queue shown in the notification. */
data class QueueProgress(val title: String, val fraction: Float, val remaining: Int)

/** How a run of the queue ended. [outOfSpace]: the storage is full, the rest of the queue was paused. */
data class QueueOutcome(
    val done: Int,
    val failed: Int,
    val waitingForNetwork: Boolean,
    val outOfSpace: Boolean = false,
    val retryAfterDelayMs: Long? = null,
)

/**
 * Download queue persisted in Room; processed by [DownloadWorker] with pause, resume, HTTP Range resume, automatic
 * retries of transient errors, a per-source limit of parallel downloads and validation of page images.
 */
class DownloadRepository(
    private val context: Context,
    private val db: YomuDatabase,
    private val settings: AppSettings,
    private val net: NetworkClients,
    private val catalog: CatalogRepository,
    private val importer: ImportService,
    private val network: NetworkMonitor? = null,
) {
    private val dao = db.downloads()
    private val claim = Mutex()
    private val controls = Mutex()
    private val queueRun = Mutex()
    private val attempts = HashMap<Long, Job>()
    /** Retention and "download ahead" after a read event, away from the caller that saved the reading progress. */
    private val readScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Running downloads per source id (guarded by [claim]). */
    private val runningBySource = HashMap<Long, Int>()
    private val headersSerializer = MapSerializer(String.serializer(), String.serializer())

    val booksDir: File get() = File(context.filesDir, "downloads/books").also { it.mkdirs(); Files.ensureNomedia(it) }
    val chaptersDir: File get() = File(context.filesDir, "downloads/chapters").also { it.mkdirs(); Files.ensureNomedia(it) }

    fun observeQueue(historyLimit: Int): Flow<List<DownloadItem>> =
        dao.observeQueue(historyLimit.coerceAtLeast(0)).map { rows -> rows.map { it.toDomain() } }

    internal fun observeProgress() = dao.observeProgress()

    fun observe(): Flow<List<DownloadItem>> = dao.observeAll().map { l -> l.map { it.toDomain() } }

    /** Active (queued/running/paused/failed) tasks for one title, avoiding full-table rescans on every progress tick. */
    fun observeActiveForItem(entryId: Long): Flow<List<DownloadItem>> =
        dao.observeActiveForItem(entryId).map { l -> l.map { it.toDomain() } }

    suspend fun activeCount(): Int = dao.activeCount()

    /** Titles of catalog entries, for grouping the queue by title. */
    suspend fun entryTitles(ids: Collection<Long>): Map<Long, String> =
        if (ids.isEmpty()) emptyMap() else ids.distinct().chunked(SQL_IN_CHUNK)
            .flatMap { db.catalog().items(it) }
            .associate { it.id to it.title }

    suspend fun enqueueBook(
        title: String,
        url: String,
        mimeType: String?,
        sourceId: Long? = null,
        headers: Map<String, String> = emptyMap(),
        entryId: Long? = null,
    ): Long = controls.withLock {
        // The check and the insert share one transaction: a second tap (or the UI and UpdateWorker at once) must not
        // pass the check between the two and create a duplicate task that imports the same file twice.
        val id = db.withTransaction {
            dao.activeForUrl(url)?.let { active ->
                if (active.kind == DownloadKind.BOOK.name && active.itemId == null && active.sourceId == sourceId && entryId != null) {
                    dao.update(active.copy(itemId = entryId))
                }
                return@withTransaction active.id
            }
            dao.failedForUrl(url)?.let { failed ->
                if (failed.kind == DownloadKind.BOOK.name && failed.itemId == null && failed.sourceId == sourceId && entryId != null) {
                    dao.update(failed.copy(itemId = entryId))
                }
                dao.restart(listOf(failed.id), System.currentTimeMillis())
                return@withTransaction failed.id
            }
            val now = System.currentTimeMillis()
            dao.insert(
                DownloadTaskEntity(
                    kind = DownloadKind.BOOK.name, title = title, url = url,
                    headersJson = if (headers.isEmpty()) null else Json.encodeToString(headersSerializer, headers),
                    status = DownloadStatus.QUEUED.name, bytesDownloaded = 0, bytesTotal = -1, pagesDone = 0, pagesTotal = 0, error = null,
                    chapterId = null, itemId = entryId, sourceId = sourceId, destPath = null, mimeType = mimeType, createdAt = now, updatedAt = now,
                ),
            )
        }
        DownloadWorker.start(context, settings.downloadWifiOnly.get())
        id
    }

    /**
     * Queues chapters of [entryId] in the given order (pass them in reading order). Failed or paused downloads of these
     * chapters are restarted, chapters whose files disappeared are downloaded again. [top] puts them before the rest of
     * the queue. Returns the number of chapters queued.
     */
    suspend fun enqueueChapters(entryId: Long, chapterIds: List<Long>, top: Boolean = false): Int = controls.withLock {
        if (chapterIds.isEmpty()) return@withLock 0
        val queued = db.withTransaction {
            val entry = catalog.entry(entryId) ?: return@withTransaction 0
            val chapters = catalog.chapters(entryId).associateBy { it.id }
            val pending = chapterIds.distinct().chunked(SQL_IN_CHUNK).flatMap { dao.pendingForChapters(it) }.associateBy { it.chapterId }
            val now = System.currentTimeMillis()
            val priority = if (top) dao.maxPriority() + 1 else 0
            val restart = mutableListOf<Long>()
            var count = 0
            chapterIds.distinct().forEach { cid ->
                val ch = chapters[cid] ?: return@forEach
                if (ch.downloaded) {
                    if (ch.localPath?.let { ChapterDownloadFiles.valid(entry.type, File(it)) } == true) return@forEach
                    db.catalog().setDownloaded(cid, false, null) // files deleted outside the app
                }
                val task = pending[cid]
                when (task?.status) {
                    DownloadStatus.QUEUED.name, DownloadStatus.RUNNING.name -> Unit
                    DownloadStatus.PAUSED.name, DownloadStatus.FAILED.name -> {
                        restart += task.id
                        count++
                    }
                    else -> {
                        dao.insert(
                            DownloadTaskEntity(
                                kind = DownloadKind.CHAPTER.name, title = "${entry.title} — ${ch.name}", url = ch.url, headersJson = null,
                                status = DownloadStatus.QUEUED.name, bytesDownloaded = 0, bytesTotal = -1, pagesDone = 0, pagesTotal = 0, error = null,
                                chapterId = cid, itemId = entryId, sourceId = entry.sourceId, destPath = null, mimeType = null,
                                createdAt = now, updatedAt = now, priority = priority,
                            ),
                        )
                        count++
                    }
                }
            }
            if (restart.isNotEmpty()) {
                restart.chunked(SQL_IN_CHUNK).forEach { batch ->
                    dao.restart(batch, now)
                    if (top) dao.setPriority(batch, priority, now)
                }
            }
            count
        }
        if (queued > 0) DownloadWorker.start(context, settings.downloadWifiOnly.get())
        queued
    }

    /**
     * Queues the new chapters found by an update check when "Download new chapters" is on: one release per chapter
     * (the group the user reads), without excluded groups and without chapters already read or downloaded in another
     * release. Returns the number of chapters queued.
     */
    suspend fun autoDownloadNew(result: UpdateCheckResult): Int {
        if (!settings.autoDownloadNew.get()) return 0
        if (savingData()) {
            Timber.i("Data saver: new chapters are not downloaded over mobile data")
            return 0
        }
        var total = 0
        result.updated.forEach { update ->
            runCatching {
                if (!autoDownloadShelfAllows(update.entryId)) return@forEach
                val excluded = catalog.chapterDisplay(update.entryId).excludedScanlators
                val all = catalog.chapters(update.entryId).filter { it.scanlator.isNullOrBlank() || it.scanlator !in excluded }
                val reading = ChapterOrder.reading(all)
                val preferred = ChapterOrder.preferredScanlator(reading)
                val fresh = update.newChapterIds.toHashSet()
                val picks = ChapterOrder.slots(reading)
                    .filter { slot -> slot.any { it.id in fresh } && slot.none { it.read || it.downloaded } }
                    .map { slot -> ChapterOrder.pick(slot.filter { it.id in fresh }, preferred) }
                total += enqueueChapters(update.entryId, picks.map { it.id })
            }.onFailure { Timber.w(it, "Auto download of ${update.title} failed") }
        }
        return total
    }

    /**
     * The shelf scope of automatic downloads: an empty set means every shelf, otherwise the title must be in one of
     * the chosen shelves. A title outside the scope is not touched even when the global rule is on.
     */
    private suspend fun autoDownloadShelfAllows(entryId: Long): Boolean {
        val chosen = runCatching { settings.autoDownloadShelves.get() }.getOrDefault(emptySet())
            .mapNotNull { it.toLongOrNull() }.toSet()
        if (chosen.isEmpty()) return true
        return runCatching { db.collections().collectionsOfItem(entryId).any { it in chosen } }.getOrDefault(false)
    }

    /**
     * Queues every unread chapter of [entryId] that is not downloaded: one release per chapter (the group the user
     * reads), groups hidden by the chapter filter skipped. Returns the number of chapters queued.
     */
    suspend fun enqueueUnread(entryId: Long): Int {
        val excluded = catalog.chapterDisplay(entryId).excludedScanlators
        val reading = ChapterOrder.reading(catalog.chapters(entryId).filter { it.scanlator.isNullOrBlank() || it.scanlator !in excluded })
        val preferred = ChapterOrder.preferredScanlator(reading)
        val picks = ChapterOrder.slots(reading).filter { slot -> slot.none { it.read || it.downloaded } }.map { ChapterOrder.pick(it, preferred).id }
        return enqueueChapters(entryId, picks)
    }

    /**
     * "Download ahead" while reading [chapterId] of a library title: keeps the next [count] chapters (setting by default)
     * downloaded or queued. Returns the number of chapters queued.
     */
    suspend fun ensureAhead(entryId: Long, chapterId: Long, count: Int? = null): Int {
        val n = count ?: settings.downloadAhead.get()
        if (n <= 0) return 0
        // The data saver keeps automatic downloads for Wi-Fi; they catch up when a chapter is opened there.
        if (count == null && savingData()) return 0
        val entry = catalog.entry(entryId) ?: return 0
        if (!entry.favorite) return 0
        val excluded = catalog.chapterDisplay(entryId).excludedScanlators
        val reading = ChapterOrder.reading(catalog.chapters(entryId).filter { it.id == chapterId || it.scanlator.isNullOrBlank() || it.scanlator !in excluded })
        val next = ChapterOrder.upcoming(reading, chapterId, n, skipDownloaded = false).map { it.id }
        if (next.isEmpty()) return 0
        val pending = dao.pendingForChapters(next).filter { it.status != DownloadStatus.FAILED.name }.mapNotNullTo(HashSet()) { it.chapterId }
        return enqueueChapters(entryId, next.filter { it !in pending })
    }

    /** True while Data Saver pauses background work (or mobile data saver is on): automatic downloads wait. */
    private suspend fun savingData(): Boolean =
        app.yomu.core.network.DataSaver.pauseBackgroundWork || (settings.dataSaver.get() && network?.isMetered == true)

    suspend fun pause(ids: Collection<Long>) {
        controls.withLock { stopAttempts(ids, DownloadStatus.PAUSED) }
    }

    /** Resumes paused downloads and retries failed ones (with a fresh retry budget). */
    suspend fun resume(ids: Collection<Long>) = controls.withLock {
        if (ids.isEmpty()) return@withLock
        val now = System.currentTimeMillis()
        db.withTransaction {
            ids.distinct().chunked(SQL_IN_CHUNK).forEach { dao.restart(it, now) }
        }
        DownloadWorker.start(context, settings.downloadWifiOnly.get())
    }

    suspend fun cancel(ids: Collection<Long>) = controls.withLock {
        cancelAttempts(ids)
    }

    /** Removes every waiting, paused and failed download (running ones are cancelled) and their drafts. */
    suspend fun clearQueue() = controls.withLock {
        val ids = dao.withStatus(CANCELLABLE).map { it.id }
        cancelAttempts(ids)
        val cancelled = ids.filter { dao.get(it)?.status == DownloadStatus.CANCELLED.name }
        if (cancelled.isNotEmpty()) {
            db.withTransaction {
                cancelled.chunked(SQL_IN_CHUNK).forEach { dao.delete(it) }
            }
        }
    }

    private suspend fun cancelAttempts(ids: Collection<Long>) = withContext(NonCancellable + Dispatchers.IO) {
        stopAttempts(ids, DownloadStatus.CANCELLED).forEach { task ->
            discardUnindexedPublication(task)
            cleanUp(task)
        }
    }

    private suspend fun stopAttempts(ids: Collection<Long>, status: DownloadStatus): List<DownloadTaskEntity> = withContext(NonCancellable) {
        val (tasks, jobs) = claim.withLock {
            val allowed = if (status == DownloadStatus.PAUSED) listOf(DownloadStatus.RUNNING.name, DownloadStatus.QUEUED.name) else CANCELLABLE
            val tasks = ids.distinct().mapNotNull { dao.get(it)?.takeIf { task -> task.status in allowed } }
            if (tasks.isNotEmpty()) {
                val now = System.currentTimeMillis()
                db.withTransaction {
                    tasks.map { it.id }.chunked(SQL_IN_CHUNK).forEach { batch ->
                        dao.setStatus(batch, status.name, null, now)
                    }
                }
            }
            val jobs = tasks.mapNotNull { attempts[it.id] }.distinct()
            jobs.forEach { it.cancel() }
            tasks to jobs
        }
        jobs.joinAll()
        tasks
    }

    /** Moves downloads before the rest of the queue. */
    suspend fun moveToTop(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val prio = dao.maxPriority() + 1
        val now = System.currentTimeMillis()
        db.withTransaction {
            ids.distinct().chunked(SQL_IN_CHUNK).forEach { dao.setPriority(it, prio, now) }
        }
    }

    suspend fun retryFailed() {
        val failed = dao.idsWithStatus(DownloadStatus.FAILED.name)
        if (failed.isNotEmpty()) resume(failed)
    }

    /** Paused by the user: messages of earlier attempts are dropped (an automatic pause keeps its reason, see [runQueue]). */
    /** Resumes tasks paused for a CAPTCHA / Cloudflare challenge after the user solved it in WebView. */
    suspend fun resumeAfterSolve(sourceId: Long?, taskId: Long) = controls.withLock {
        val now = System.currentTimeMillis()
        val resumed = if (sourceId != null) {
            dao.resumeSolvedForSource(sourceId, now)
        } else {
            dao.resumeSolvedTask(taskId, now)
        }
        if (resumed > 0) DownloadWorker.start(context, settings.downloadWifiOnly.get())
    }

    suspend fun pauseAll() = pause(dao.idsWithStatus(DownloadStatus.QUEUED.name) + dao.idsWithStatus(DownloadStatus.RUNNING.name))

    suspend fun resumeAll() = resume(
        dao.idsWithStatus(DownloadStatus.PAUSED.name) +
            dao.idsWithStatus(DownloadStatus.NEEDS_SOLVE.name) +
            dao.idsWithStatus(DownloadStatus.FAILED.name),
    )

    suspend fun clearFinished() = controls.withLock { dao.clearFinished() }

    /** True when something is queued or running — the worker skips its notification otherwise. */
    suspend fun hasWork(): Boolean = dao.activeCount() > 0

    suspend fun resumePending() {
        // If a worker already started, it owns recovery and its RUNNING rows are live.
        if (queueRun.tryLock()) {
            try {
                recoverQueue()
            } finally {
                queueRun.unlock()
            }
        }
        if (dao.activeCount() > 0) DownloadWorker.start(context, settings.downloadWifiOnly.get())
    }

    suspend fun remove(ids: Collection<Long>) = controls.withLock {
        cancelAttempts(ids)
        if (ids.isNotEmpty()) {
            db.withTransaction {
                ids.distinct().chunked(SQL_IN_CHUNK).forEach { dao.delete(it) }
            }
        }
    }

    /**
     * Called by the worker: processes the queue until it is empty with up to "parallel downloads" jobs, at most
     * [PER_SOURCE_LIMIT] of them for one source. Stops early when the device goes offline (tasks stay queued) or the
     * storage is full (the queue is paused).
     */
    suspend fun runQueue(onProgress: suspend (QueueProgress) -> Unit): QueueOutcome = queueRun.withLock {
        catalog.awaitSourcesReady()
        recoverQueue()
        runOwnedQueue(onProgress)
    }

    private suspend fun runOwnedQueue(onProgress: suspend (QueueProgress) -> Unit): QueueOutcome = coroutineScope {
        dao.deleteFinishedBefore(System.currentTimeMillis() - FINISHED_KEEP_MS)
        val done = AtomicInteger()
        val failed = AtomicInteger()
        val offline = AtomicBoolean(false)
        val noSpace = AtomicBoolean(false)
        val longRetryDelayMs = java.util.concurrent.atomic.AtomicLong(0L)
        val stop = { offline.get() || noSpace.get() || longRetryDelayMs.get() > 0L }
        try {
            do {
                val parallel = settings.maxParallelDownloads.get().coerceIn(1, 5)
                List(parallel) { launch(Dispatchers.IO) { work(onProgress, done, failed, offline, noSpace, longRetryDelayMs, stop) } }.joinAll()
                // Tasks queued while the last jobs were finishing are picked up here instead of waiting for the next start.
            } while (isActive && !stop() && (dao.nextQueued(1, System.currentTimeMillis()).isNotEmpty() ||
                    dao.nextRetryAt(System.currentTimeMillis()) != null)
            )
        } finally {
            withContext(NonCancellable) {
                // A full storage would fail every next task the same way: the queue is paused with the reason and kept for "Resume all".
                if (noSpace.get()) {
                    val reason = context.getString(R.string.download_error_space)
                    dao.moveAllWithError(listOf(DownloadStatus.RUNNING.name, DownloadStatus.QUEUED.name), DownloadStatus.PAUSED.name, reason, System.currentTimeMillis())
                } else {
                    dao.moveAll(listOf(DownloadStatus.RUNNING.name), DownloadStatus.QUEUED.name, System.currentTimeMillis())
                }
            }
        }
        val deferred = longRetryDelayMs.get().takeIf { it > 0L && !offline.get() && !noSpace.get() }
        QueueOutcome(done.get(), failed.get(), offline.get() && !noSpace.get(), noSpace.get(), deferred)
    }

    private suspend fun CoroutineScope.work(
        onProgress: suspend (QueueProgress) -> Unit,
        done: AtomicInteger,
        failed: AtomicInteger,
        offline: AtomicBoolean,
        noSpace: AtomicBoolean,
        longRetryDelayMs: java.util.concurrent.atomic.AtomicLong,
        stop: () -> Boolean,
    ) {
        while (isActive && !stop()) {
            // Stop immediately if the user moved onto metered cellular while "Download on Wi-Fi only" is enabled.
            if (settings.downloadWifiOnly.get() && network?.isMetered == true) {
                offline.set(true)
                return
            }
            val task = claimNext(coroutineContext.job)
            if (task == null) {
                // Nothing to start: finished when the queue has neither a ready task nor a delayed retry, otherwise
                // every waiting task belongs to a busy source or to a server's Retry-After.
                val now = System.currentTimeMillis()
                if (dao.nextQueued(1, now).isEmpty()) {
                    val next = dao.nextRetryAt(now)
                    if (next == null) return
                    val waitMs = (next - now).coerceAtLeast(0L)
                    // If the server asked to wait more than 2 minutes, release the worker and schedule a delayed run.
                    if (waitMs > LONG_RETRY_THRESHOLD_MS) {
                        longRetryDelayMs.compareAndSet(0L, waitMs)
                        return
                    }
                    // Room emits the current minimum on subscription, including inserts between the two queries.
                    withTimeoutOrNull(waitMs.coerceIn(50L, RETRY_WAIT_MAX_MS)) {
                        dao.observeEarliestQueued().first { it != next }
                    }
                    continue
                }
                delay(SLOT_WAIT_MS)
                continue
            }
            try {
                if (!hasSpaceFor(task)) throw AppError.NoSpace()
                process(task) { title, fraction -> onProgress(QueueProgress(title, fraction, dao.activeCount())) }
                if (dao.get(task.id)?.status == DownloadStatus.DONE.name) done.incrementAndGet()
            } catch (e: CancellationException) {
                ensureActive() // pause/cancel invalidated this worker; a source timeout is still a failure
                onFailure(task, e, failed, offline, noSpace)
            } catch (e: Exception) {
                onFailure(task, e, failed, offline, noSpace)
            } finally {
                withContext(NonCancellable) { release(task) }
            }
        }
    }

    /** A download needs its own size plus a reserve; a full disk must be detected before the first byte is written. */
    private fun hasSpaceFor(task: DownloadTaskEntity): Boolean {
        val available = runCatching { android.os.StatFs(context.filesDir.path).availableBytes }.getOrDefault(Long.MAX_VALUE)
        // Some environments (tests, unusual volumes) report 0 or a negative size; only trust a positive number.
        if (available <= 0) return true
        val needed = task.bytesTotal.takeIf { it > 0 } ?: 0L
        return available - needed >= MIN_FREE_BYTES
    }

    private suspend fun claimNext(job: Job): DownloadTaskEntity? = claim.withLock {
        val now = System.currentTimeMillis()
        val active = runningBySource.filterValues { it > 0 }.keys
        val busy = runningBySource.filterValues { it >= PER_SOURCE_LIMIT }.keys
        // A source with spare capacity never waits behind a source that already has a worker running.
        val task = dao.nextQueuedFromOtherSources(active, attempts.keys, now)
            ?: dao.nextQueuedExcluding(busy, attempts.keys, now)
            ?: return@withLock null
        dao.setStatus(listOf(task.id), DownloadStatus.RUNNING.name, null, now)
        attempts[task.id] = job
        task.sourceId?.let { runningBySource[it] = (runningBySource[it] ?: 0) + 1 }
        task
    }

    private suspend fun release(task: DownloadTaskEntity) = claim.withLock {
        attempts.remove(task.id)
        task.sourceId?.let { id -> runningBySource[id] = ((runningBySource[id] ?: 1) - 1).coerceAtLeast(0) }
    }

    private suspend fun onFailure(task: DownloadTaskEntity, e: Throwable, failed: AtomicInteger, offline: AtomicBoolean, noSpace: AtomicBoolean) = claim.withLock {
        Timber.w(e, "Download failed: ${task.title}")
        val current = dao.get(task.id) ?: return@withLock
        if (current.status != DownloadStatus.RUNNING.name) return@withLock // paused or cancelled meanwhile
        val message = describe(e)
        val kind = RetryPolicy.classify(e)
        val now = System.currentTimeMillis()
        when {
            kind == FailureKind.NO_SPACE -> {
                // Not the task's fault either: it is paused with the reason, and so is the rest of the queue.
                cleanUp(task)
                dao.setStatus(listOf(task.id), DownloadStatus.PAUSED.name, message, now)
                noSpace.set(true)
            }
            AppError.from(e) is AppError.NeedsWebView -> {
                // Cloudflare / CAPTCHA challenge: pause only this task (and queued tasks of the same source)
                // with a Solve action so downloads from other sources keep running uninterrupted.
                dao.setStatus(listOf(task.id), DownloadStatus.NEEDS_SOLVE.name, message, now)
                task.sourceId?.let { dao.pauseSourceForSolve(it, message, now) }
            }
            network?.isOnline == false -> {
                // Not the task's fault: it waits in the queue and the worker retries when the network is back.
                dao.requeue(task.id, current.attempts, message, now)
                offline.set(true)
            }
            RetryPolicy.shouldRetry(kind, current.attempts, settings.downloadRetries.get().coerceIn(0, 10)) -> {
                // The wait is persisted: a server's Retry-After survives the worker (and the process) being stopped.
                val wait = RetryPolicy.waitBeforeRetryMs(RETRY_BASE_MS, current.attempts, Random.nextDouble(), e)
                dao.requeueAt(task.id, current.attempts + 1, message, now, now + wait)
            }
            else -> {
                dao.setStatus(listOf(task.id), DownloadStatus.FAILED.name, message, now)
                failed.incrementAndGet()
            }
        }
    }

    /** Short, translated reason shown in the queue. */
    private fun describe(e: Throwable): String = when {
        e is NotAnImageException -> context.getString(R.string.download_error_not_image)
        e is UnexpectedContentException -> context.getString(R.string.download_error_not_file)
        e is NoPagesException -> context.getString(R.string.download_error_no_pages)
        e is kotlinx.coroutines.TimeoutCancellationException -> context.getString(R.string.download_error_timeout)
        e is app.yomu.source.HttpStatusException && e.code in setOf(401, 403) -> context.getString(R.string.download_error_sign_in)
        else -> when (val a = AppError.from(e)) {
            is AppError.NoNetwork -> context.getString(R.string.download_error_network)
            is AppError.DnsFailure -> "DNS: ${a.host ?: a.diagnostic?.effectiveHost ?: context.getString(R.string.download_error_network)}"
            is AppError.ConnectionBlocked -> "Blocked/Refused: ${a.host ?: a.diagnostic?.effectiveHost ?: context.getString(R.string.download_error_network)}"
            is AppError.SslError -> "SSL: ${a.host ?: a.diagnostic?.effectiveHost ?: "TLS error"}"
            is AppError.Timeout -> context.getString(R.string.download_error_timeout)
            is AppError.Http -> if (a.code in setOf(401, 403)) context.getString(R.string.download_error_sign_in) else context.getString(R.string.download_error_http, a.code)
            is AppError.NeedsWebView -> context.getString(R.string.download_error_webview)
            is AppError.NoSpace -> context.getString(R.string.download_error_space)
            else -> e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
        }
    }

    private suspend fun stillRunning(id: Long) = dao.get(id)?.status == DownloadStatus.RUNNING.name

    private fun partFile(t: DownloadTaskEntity) = File(booksDir, "task_${t.id}.part")

    /** ETag or Last-Modified of the file being downloaded, sent as If-Range when the download is continued. */
    private fun validatorFile(t: DownloadTaskEntity) = File(booksDir, "task_${t.id}.validator")

    /** Deletes partial files of a task that will not continue. */
    private suspend fun cleanUp(t: DownloadTaskEntity) {
        partFile(t).delete()
        validatorFile(t).delete()
        if (t.kind == DownloadKind.CHAPTER.name) {
            chapterDraft(t).deleteRecursively()
            val chapter = t.chapterId?.let { catalog.chapter(it) } ?: return
            val entry = catalog.entry(chapter.entryId) ?: return
            clearLegacyDraft(entry, chapter)
        }
    }

    private fun clearLegacyDraft(entry: CatalogEntry, chapter: ChapterInfo) {
        val folder = chapterFolder(entry)
        File(folder, "${chapterBaseName(chapter)}.tmp").deleteRecursively()
        File(folder, "${chapterBaseName(chapter)}.cbz.part").delete()
    }

    private fun chapterFolder(entry: CatalogEntry): File {
        val title = Files.sanitize(entry.title).takeUnless { it == "." || it == ".." } ?: "title"
        return File(chaptersDir, "${entry.sourceId}/$title").also { Files.ensureNomedia(it.parentFile ?: chaptersDir) }
    }

    /** Stable file name of a chapter (the chapter id keeps releases with the same name apart, also after list changes). */
    private fun chapterBaseName(chapter: ChapterInfo) = Files.sanitize("${chapter.name.take(80)} [${chapter.id}]")

    /** A saved page, not the `.part` bytes or the resume sidecar of a page still being downloaded. */
    private fun isPageFile(f: File): Boolean =
        !f.name.endsWith(".part") && !f.name.endsWith(".part.meta")

    private suspend fun process(t: DownloadTaskEntity, onProgress: suspend (String, Float) -> Unit) {
        when (t.kind) {
            DownloadKind.BOOK.name -> downloadBook(t, onProgress)
            DownloadKind.CHAPTER.name -> downloadChapter(t, onProgress)
        }
    }

    private suspend fun downloadBook(t: DownloadTaskEntity, onProgress: suspend (String, Float) -> Unit) = withContext(Dispatchers.IO) {
        try {
            transferBook(t, onProgress, resume = true)
        } catch (e: InvalidBookRange) {
            if (!stillRunning(t.id)) return@withContext
            transferBook(t, onProgress, resume = false)
        }
    }

    private class InvalidBookRange : IOException("Invalid partial book response")

    private suspend fun transferBook(t: DownloadTaskEntity, onProgress: suspend (String, Float) -> Unit, resume: Boolean) {
        val part = partFile(t)
        val validatorFile = validatorFile(t)
        val validator = if (resume && part.length() > 0 && validatorFile.isFile) validatorFile.readText().takeIf { it.isNotBlank() } else null
        val start = if (validator != null) part.length() else 0L
        val headers = t.headersJson?.let { runCatching { Json.decodeFromString(headersSerializer, it) }.getOrNull() }.orEmpty()
        val request = Request.Builder().url(t.url).apply {
            headers.forEach { (k, v) -> header(k, v) }
            removeHeader("Range")
            removeHeader("If-Range")
            header("Accept-Encoding", "identity")
            if (validator != null) {
                header("Range", "bytes=$start-")
                header("If-Range", validator)
            }
        }.build()
        val call = net.downloadClient.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.await().use { r ->
                fun invalidRange(): Nothing {
                    validatorFile.delete()
                    part.delete()
                    throw InvalidBookRange()
                }
                if (r.code == 416 && start > 0) invalidRange()
                if (!r.isSuccessful) throw HttpStatusException(r.code, t.url, app.yomu.source.RetryAfter.parse(r.header("Retry-After"), System.currentTimeMillis()))
                val current = RangeResume.ifRange(r.header("ETag"), r.header("Last-Modified"))
                val range = r.header("Content-Range")
                val length = r.body.contentLength()
                val append = r.code == 206
                val base = if (append) start else 0L
                val total = if (append) {
                    if (current != validator || !RangeResume.canAppend(start, r.code, range)) invalidRange()
                    val expected = RangeResume.totalFromContentRange(range) ?: invalidRange()
                    if (length >= 0 && length != expected - start) invalidRange()
                    expected
                } else {
                    if (r.code != 200 || range != null) invalidRange()
                    if (part.exists() && !part.delete()) throw IOException("Cannot reset partial book")
                    length
                }
                if (total > 0 && !hasSpaceFor(t.copy(bytesTotal = (total - base).coerceAtLeast(0L)))) {
                    throw AppError.NoSpace()
                }
                if (current != null) validatorFile.writeText(current) else validatorFile.delete()
                val disposition = r.header("Content-Disposition")?.let { Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)").find(it)?.groupValues?.get(1) }
                val contentType = r.body.contentType()?.toString()
                val ext = extensionFor(t.mimeType ?: contentType, disposition ?: t.url)
                FileOutputStream(part, append).use { out ->
                    val input = r.body.byteStream()
                    val buf = ByteArray(Files.BUFFER)
                    var done = base
                    var lastReport = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastReport > REPORT_MS) {
                            lastReport = now
                            if (settings.downloadWifiOnly.get() && network?.isMetered == true) {
                                call.cancel()
                                throw IOException("Metered network while Wi-Fi only is enabled")
                            }
                            dao.progress(t.id, done, total, 0, 0, now)
                            onProgress(t.title, if (total > 0) done.toFloat() / total else 0f)
                            if (!stillRunning(t.id)) return
                        }
                    }
                    dao.progress(t.id, done, total, 0, 0, System.currentTimeMillis())
                }
                if (total >= 0 && part.length() != total) {
                    if (append) invalidRange()
                    throw java.io.IOException("Incomplete download: ${part.length()} of $total bytes")
                }
                // Derive expectsText strictly from requested metadata/URL (never from a captive-portal response Content-Type).
                val requestedExt = extensionFor(t.mimeType, t.url)
                val expectsText = requestedExt == ".html" || requestedExt == ".txt" || requestedExt == ".fb2" || requestedExt == ".md" || "html" in t.mimeType.orEmpty()
                if (!expectsText && contentType?.startsWith("text/html") == true && ImageSniffer.looksLikeText(ImageSniffer.head(part))) {
                    val sample = runCatching { part.inputStream().use { app.yomu.data.book.EpubParser.readPrefix(it, 16_384).decodeToString() } }.getOrDefault("")
                    part.delete()
                    if (BookFormatSniffer.looksLikeChallengeHtml(sample)) {
                        throw AppError.NeedsWebView(t.url)
                    }
                    throw UnexpectedContentException("HTML instead of ${t.mimeType ?: ext}")
                }
                val resolvedExt = resolveBookExtension(part, ext)
                val name = Files.sanitize(disposition?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() } ?: t.title)
                if (!stillRunning(t.id)) return
                // Perform file move and library import outside the queue mutex so other downloads and Pause/Cancel
                // are never blocked behind a large library import.
                val (dest, outcome, finalPath) = withContext(NonCancellable) {
                    val target = uniqueFile(booksDir, when {
                        resolvedExt.isEmpty() -> name
                        name.endsWith(resolvedExt, ignoreCase = true) -> name
                        ext in setOf(".bin", ".dat", ".zip") && name.endsWith(ext, ignoreCase = true) -> name.dropLast(ext.length) + resolvedExt
                        else -> name + resolvedExt
                    })
                    validatorFile.delete()
                    if (!part.renameTo(target)) {
                        part.copyTo(target, overwrite = false)
                        part.delete()
                    }
                    val imported = importer.importLocalFile(target, target.name)
                    val resolved = when (imported) {
                        is ImportOutcome.Failed -> {
                            target.delete()
                            throw imported.error
                        }
                        // Same book already in the library: keep its file, or hand it this one if its file was lost.
                        is ImportOutcome.Duplicate -> importer.adoptFileForDuplicate(imported.bookId, target) ?: target.path
                        is ImportOutcome.Added -> target.path
                    }
                    Triple(target, imported, resolved)
                }
                claim.withLock {
                    withContext(NonCancellable) {
                        val done = if (stillRunning(t.id)) dao.complete(t.id, finalPath, 0, 0, System.currentTimeMillis()) else 0
                        if (done == 0 && finalPath == dest.path) {
                            dest.delete()
                            if (outcome is ImportOutcome.Added) db.books().delete(listOf(outcome.bookId))
                        } else if (done > 0) {
                            val bookId = when (outcome) {
                                is ImportOutcome.Added -> outcome.bookId
                                is ImportOutcome.Duplicate -> outcome.bookId
                                is ImportOutcome.Failed -> null
                            }
                            val entryId = t.itemId
                            val sourceId = t.sourceId
                            if (bookId != null && entryId != null && sourceId != null) {
                                // Never delay book availability on a cover network request; fetch catalog thumbnail
                                // asynchronously only if the imported file had no valid embedded cover.
                                readScope.launch {
                                    fetchCatalogCoverFallback(bookId, entryId, sourceId)
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            cancelHandle?.dispose()
        }
    }

    /**
     * Downloads the catalog entry's cover thumbnail through the source client/headers and saves it locally
     * if [bookId] has no valid cover yet (preserving user-set and valid embedded covers).
     */
    internal suspend fun fetchCatalogCoverFallback(bookId: Long, entryId: Long, sourceId: Long): Boolean {
        val current = db.books().get(bookId) ?: return false
        val existing = current.coverPath?.let { File(it) }
        if (existing != null && existing.isFile && existing.length() > 0L) return false
        val entry = runCatching { catalog.entry(entryId) }.getOrNull() ?: return false
        val coverUrl = entry.coverUrl?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: return false
        val bytes = withTimeoutOrNull(COVER_FETCH_TIMEOUT_MS) {
            runCatching {
                val headers = runCatching { catalog.bookDownloadHeaders(sourceId, coverUrl) }.getOrDefault(emptyMap())
                val req = Request.Builder().url(coverUrl).apply {
                    headers.forEach { (k, v) -> header(k, v) }
                }.build()
                net.downloadClient.newCall(req).await().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val body = resp.body ?: return@runCatching null
                    val ct = resp.header("Content-Type")?.lowercase().orEmpty()
                    if (ct.startsWith("text/") || "svg" in ct) return@runCatching null
                    val len = body.contentLength()
                    if (len > MAX_COVER_BYTES) return@runCatching null
                    val raw = body.byteStream().use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_COVER_BYTES) return@runCatching null
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    }
                    if (raw.isEmpty() || ImageSniffer.looksLikeText(raw.copyOf(minOf(raw.size, 64)))) null else raw
                }
            }.onFailure { if (it !is CancellationException) Timber.d(it, "Catalog cover fallback failed for book=%d", bookId) }.getOrNull()
        } ?: return false
        return runCatching { importer.setFallbackCoverIfMissing(bookId, bytes) }.getOrDefault(false)
    }

    private fun chapterDraft(task: DownloadTaskEntity) = File(chaptersDir, "$STAGING_DIRECTORY/${task.id}")

    private fun chapterStage(task: DownloadTaskEntity, path: File): File =
        File(chapterDraft(task), when {
            path.name.endsWith(".cbz") -> "ready.cbz"
            path.name.endsWith(".html") -> "ready.html"
            else -> "ready.folder"
        })

    /** One atomic move separates private staged bytes from a readable chapter. The persisted intent survives a crash. */
    private suspend fun publishChapter(task: DownloadTaskEntity, entry: CatalogEntry, chapter: ChapterInfo, extension: String, count: Int) {
        claim.withLock {
            if (!stillRunning(task.id)) return@withLock
            withContext(NonCancellable) {
                val folder = chapterFolder(entry).also { it.mkdirs() }
                val base = chapterBaseName(chapter)
                val ordinary = File(folder, base + extension)
                // A retry must never overwrite a working copy already on disk.
                val alternate = File(folder, alternateBase(chapter, task.id) + extension)
                val destination = if (ordinary.exists()) alternate else ordinary
                val staged = chapterStage(task, destination)
                check(!destination.exists()) { "Chapter destination already exists" }
                if (dao.recordChapterPublication(task.id, destination.path, count) == 0) return@withContext
                java.nio.file.Files.move(staged.toPath(), destination.toPath(), ATOMIC_MOVE)
                if (destination.isDirectory && entry.type != ContentType.NOVEL) {
                    ChapterDownloadFiles.writeFolderManifest(destination, destination.listFiles().orEmpty().toList())
                }
                commitChapter(task, chapter.id, destination, count)
                chapterDraft(task).deleteRecursively()
            }
        }
    }

    private suspend fun commitChapter(task: DownloadTaskEntity, chapterId: Long, file: File, count: Int): Boolean =
        db.withTransaction {
            if (dao.completeChapter(task.id, file.path, count, System.currentTimeMillis()) == 0) return@withTransaction false
            if (db.catalog().setDownloaded(chapterId, true, file.path) == 0) throw IOException("Chapter removed during publication")
            true
        }

    private fun alternateBase(chapter: ChapterInfo, taskId: Long): String =
        Files.sanitize("${chapter.name.take(64)} (task $taskId) [${chapter.id}]")

    private suspend fun recoverQueue() = withContext(Dispatchers.IO) {
        claim.withLock {
            // Also repair the split database commit written by older versions of the app.
            for (task in dao.pendingChapterPublications() + dao.completedChaptersWithoutIndex()) {
                try {
                    recoverPublished(task)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Recovering chapter publication for task ${task.id}")
                }
            }
            File(chaptersDir, STAGING_DIRECTORY).listFiles().orEmpty().forEach { draft ->
                val taskId = draft.name.toLongOrNull() ?: return@forEach
                val task = dao.get(taskId)
                if (task == null || task.status == DownloadStatus.DONE.name) {
                    draft.deleteRecursively()
                } else if (task.status == DownloadStatus.CANCELLED.name) {
                    try {
                        discardUnindexedPublication(task)
                        draft.deleteRecursively()
                    } catch (e: IOException) {
                        Timber.w(e, "Discarding a cancelled chapter publication for task $taskId")
                    }
                }
            }
            dao.moveAll(listOf(DownloadStatus.RUNNING.name), DownloadStatus.QUEUED.name, System.currentTimeMillis())
        }
    }

    private suspend fun recoverPublished(task: DownloadTaskEntity): Boolean {
        val file = publicationFile(task) ?: return false
        val chapter = task.chapterId?.let { catalog.chapter(it) } ?: return false
        val entry = catalog.entry(chapter.entryId) ?: return false
        val count = task.pagesTotal.takeIf { it > 0 }
        if (!ChapterDownloadFiles.valid(entry.type, file, count)) return false
        val restored = if (task.status == DownloadStatus.DONE.name) {
            db.catalog().setDownloaded(chapter.id, true, file.path)
            true
        } else {
            commitChapter(task, chapter.id, file, count ?: 0)
        }
        if (restored) chapterDraft(task).deleteRecursively()
        return restored
    }

    private suspend fun publicationFile(task: DownloadTaskEntity): File? {
        val file = task.destPath?.let(::File) ?: return null
        if (!file.exists() || chapterStage(task, file).exists()) return null // the atomic move has not happened
        val chapter = task.chapterId?.let { catalog.chapter(it) } ?: return null
        val entry = catalog.entry(chapter.entryId) ?: return null
        return file.takeIf { inChapterFolder(entry, it) && hasChapterName(chapter, it, task.id) }
    }

    private suspend fun discardUnindexedPublication(task: DownloadTaskEntity) {
        val file = publicationFile(task) ?: return
        val chapter = task.chapterId?.let { catalog.chapter(it) } ?: return
        if (chapter.localPath != file.path && !file.deleteRecursively()) throw IOException("Cannot remove cancelled chapter publication")
    }

    private suspend fun downloadChapter(t: DownloadTaskEntity, onProgress: suspend (String, Float) -> Unit) = withContext(Dispatchers.IO) {
        val chapterId = t.chapterId ?: error("No chapter")
        val chapter = catalog.chapter(chapterId) ?: error("Chapter removed")
        val entry = catalog.entry(chapter.entryId) ?: error("Entry removed")
        if (t.destPath != null) {
            val recovered = claim.withLock {
                if (recoverPublished(t.copy(status = DownloadStatus.RUNNING.name))) true
                else {
                    discardUnindexedPublication(t)
                    false
                }
            }
            if (recovered) return@withContext
        }
        clearLegacyDraft(entry, chapter)
        val draft = chapterDraft(t).also { it.mkdirs() }
        if (entry.type == ContentType.NOVEL) {
            val rawHtml = catalog.novelContent(chapterId)
            NovelDownloadProcessor.validate(rawHtml, chapter.url)
            val cleaned = NovelDownloadProcessor.cleanHtml(rawHtml)
            val stagedFolder = File(draft, "ready.folder")
            val imagesDir = File(stagedFolder, "images")
            val (finalBody, imageCount) = NovelDownloadProcessor.downloadImages(
                cleanBodyHtml = cleaned,
                imagesDir = imagesDir,
                baseUrl = chapter.url,
                client = net.downloadClient,
            )
            val page = Xhtml.page(chapter.name, finalBody, null, css = "")
            if (imageCount > 0) {
                stagedFolder.mkdirs()
                File(stagedFolder, "index.html").writeText(page)
                publishChapter(t, entry, chapter, "", 1 + imageCount)
            } else {
                stagedFolder.deleteRecursively()
                File(draft, "ready.html").writeText(page)
                publishChapter(t, entry, chapter, ".html", 1)
            }
            return@withContext
        }
        val (source, pages) = try {
            catalog.pages(chapterId, useCache = false)
        } catch (e: app.yomu.source.SourceException) {
            if (e.cause == null && e.message?.startsWith("The source returned no pages") == true) throw NoPagesException(e.message.orEmpty()) else throw e
        }
        val tmp = pageDraft(draft, source.id, chapter.url, pages)
        val width = maxOf(3, pages.size.toString().length)
        val gate = Semaphore(settings.pageDownloadThreads.get().coerceIn(1, MAX_PAGE_THREADS))
        val reportLock = Mutex()
        var saved = 0
        var lastReportAt = 0L
        val files = arrayOfNulls<File>(pages.size)
        val existing = tmp.listFiles().orEmpty().groupBy { it.name.substringBefore('.') }
        val onlineCacheDir = File(context.cacheDir, "pages/ch_$chapterId").takeIf { it.isDirectory }
        coroutineScope {
            pages.forEachIndexed { index, page ->
                launch(start = CoroutineStart.UNDISPATCHED) {
                    gate.withPermit {
                        val key = index.toString().padStart(width, '0')
                        val previous = existing[key].orEmpty().filter(::isPageFile)
                        val reusable = previous.singleOrNull()?.takeIf(ChapterDownloadFiles::isImage)
                        val onlineCopy = if (reusable == null && onlineCacheDir != null) {
                            val cached = File(onlineCacheDir, "%05d.img".format(java.util.Locale.ROOT, index))
                            if (cached.isFile && cached.length() > 0L && ChapterDownloadFiles.isImage(cached)) {
                                val ext = ImageSniffer.extension(ImageSniffer.head(cached)) ?: "jpg"
                                val dest = File(tmp, "$key.$ext")
                                if (runCatching { cached.copyTo(dest, overwrite = true) }.isSuccess && ChapterDownloadFiles.isImage(dest)) dest else null
                            } else null
                        } else null
                        files[index] = reusable ?: onlineCopy ?: run {
                            previous.forEach { it.delete() }
                            val raw = File(tmp, "$key.img")
                            val ext = ResumablePageFetcher.fetch(context, net.downloadClient, source, page, raw)
                            val named = File(tmp, "$key.$ext")
                            java.nio.file.Files.move(raw.toPath(), named.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
                            if (!ChapterDownloadFiles.isImage(named)) throw NotAnImageException("Invalid chapter page")
                            named
                        }
                        reportLock.withLock {
                            ensureActive()
                            saved++
                            val now = System.currentTimeMillis()
                            if (saved == pages.size || now - lastReportAt >= REPORT_MS) {
                                lastReportAt = now
                                dao.progress(t.id, 0, -1, saved, pages.size, now)
                                onProgress(t.title, saved.toFloat() / pages.size)
                            }
                        }
                    }
                }
            }
        }
        val ordered = files.map { it ?: throw IOException("Missing chapter page") }
        val pack = settings.packCbz.get()
        if (pack) {
            val buf = ByteArray(64 * 1024)
            ZipOutputStream(File(draft, "ready.cbz").outputStream().buffered()).use { zip ->
                ordered.forEach { file ->
                    ensureActive()
                    val size = file.length()
                    val crc = java.util.zip.CRC32()
                    file.inputStream().use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            crc.update(buf, 0, n)
                        }
                    }
                    val entry = ZipEntry(file.name).apply {
                        method = ZipEntry.STORED
                        this.size = size
                        compressedSize = size
                        this.crc = crc.value
                    }
                    zip.putNextEntry(entry)
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                zip.putNextEntry(ZipEntry("ComicInfo.xml").apply { method = ZipEntry.DEFLATED })
                zip.write(comicInfo(entry.title, chapter.name, chapter.number, entry.author, entry.description, ordered.size, chapter.uploadDate).toByteArray())
                zip.closeEntry()
            }
        } else {
            val ready = File(draft, "ready.folder")
            ready.deleteRecursively()
            if (!ready.mkdir()) throw IOException("Cannot stage chapter folder")
            ordered.forEach { file ->
                ensureActive()
                val target = File(ready, file.name)
                try {
                    java.nio.file.Files.createLink(target.toPath(), file.toPath())
                } catch (_: UnsupportedOperationException) {
                    file.copyTo(target)
                } catch (_: java.nio.file.FileSystemException) {
                    file.copyTo(target)
                }
            }
        }
        publishChapter(t, entry, chapter, if (pack) ".cbz" else "", ordered.size)
    }

    private fun pageDraft(draft: File, sourceId: Long, chapterUrl: String, pages: List<app.yomu.source.Page>): File {
        val manifest = File(draft, "pages.sha256")
        val dir = File(draft, "pages")
        // Hash stable page identity: index, page.url, and normalized image URL (stripping ephemeral MD@H host so a
        // node switch on retry does not wipe already downloaded pages). Lazy imageUrl == null keeps the draft alive.
        val identities = JsonArray(listOf(JsonPrimitive(sourceId), JsonPrimitive(chapterUrl)) + pages.map { page ->
            val stableImage = page.imageUrl?.let { raw ->
                val mdAtHome = MD_AT_HOME_PATH.find(raw)
                if (mdAtHome != null) mdAtHome.value else raw
            }
            JsonArray(listOf(JsonPrimitive(page.index), JsonPrimitive(page.url), JsonPrimitive(stableImage ?: "")))
        })
        val signature = MessageDigest.getInstance("SHA-256").digest(identities.toString().toByteArray()).joinToString("") { "%02x".format(it) }
        if (runCatching { manifest.readText() }.getOrNull() != signature) {
            if (dir.exists() && !dir.deleteRecursively()) throw IOException("Cannot remove stale chapter pages")
            val temp = File(draft, "pages.sha256.part")
            temp.writeText(signature)
            java.nio.file.Files.move(temp.toPath(), manifest.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        }
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create chapter draft")
        return dir
    }

    /** One writer shared with the importer, so a downloaded chapter and its later import mean the same fields. */
    private fun comicInfo(
        series: String,
        title: String,
        number: Float,
        writer: String?,
        summary: String?,
        pages: Int,
        uploadDate: Long,
    ): String = app.yomu.data.library.ComicInfoXml.write(
        app.yomu.data.library.ComicInfo(
            title = title,
            series = series,
            number = if (number >= 0) (if (number % 1f == 0f) number.toInt().toString() else number.toString()) else "",
            writer = writer.orEmpty(),
            summary = summary.orEmpty(),
            manga = true,
            uploadDate = uploadDate,
        ),
        pageCount = pages,
    )

    /** Deletes the downloaded files of read chapters of [entryId] (all titles when null). Returns how many were deleted. */
    suspend fun deleteReadDownloads(entryId: Long? = null): Int =
        applyRetention(readOnlyPreview(entryId).plan.delete, entryId, readOnly = true)

    suspend fun readOnlyPreview(entryId: Long? = null) = retentionPreview(entryId, readOnly = true)

    suspend fun retentionPreview(entryId: Long? = null, readOnly: Boolean = false): RetentionPreview = withContext(Dispatchers.IO) {
        val chapters = if (entryId == null) {
            db.catalog().downloadedChapters().map { it.toDomain() }
        } else {
            catalog.chapters(entryId).filter { it.downloaded }
        }
        val paired = chapters.mapNotNull { chapter -> retentionItem(chapter)?.let { chapter to it } }
        val rules = retentionSettings()
        val plan = DownloadRetention.plan(
            paired.map { it.second },
            if (readOnly) rules.copy(deleteRead = true, maxBytes = 0) else rules,
        )
        val byId = paired.associateBy({ it.second.chapterId }, { it })
        val delete = plan.delete.mapNotNull { id ->
            byId[id]?.let { (chapter, item) ->
                RetentionPreviewItem(
                    chapterId = id,
                    title = runCatching { catalog.entry(chapter.entryId)?.title }.getOrNull().orEmpty(),
                    chapter = chapter.name,
                    bytes = item.bytes,
                    read = item.read,
                )
            }
        }
        RetentionPreview(
            plan = plan,
            delete = delete,
            keptReasons = plan.kept.values.groupingBy { it }.eachCount(),
        )
    }

    /**
     * Applies a previously previewed retention plan, re-checking every protection against the current database:
     * a chapter bookmarked, moved to a protected shelf or no longer owned after the preview is skipped.
     */
    suspend fun applyRetention(preview: RetentionPreview): Int = applyRetention(
        preview.plan.delete,
        previouslyRead = preview.delete.filter { it.read }.mapTo(hashSetOf()) { it.chapterId },
    )

    suspend fun applyRetention(
        chapterIds: Collection<Long>,
        entryId: Long? = null,
        readOnly: Boolean = false,
        previouslyRead: Set<Long> = emptySet(),
    ): Int = withContext(Dispatchers.IO) {
        if (chapterIds.isEmpty()) return@withContext 0
        controls.withLock {
            claim.withLock {
                val eligible = retentionPreview(entryId, readOnly).plan.delete.toSet()
                var deleted = 0
                for (id in chapterIds.distinct()) {
                    if (id !in eligible) continue
                    val chapter = catalog.chapter(id) ?: continue
                    if (!chapter.downloaded || (entryId != null && chapter.entryId != entryId)) continue
                    val item = retentionItem(chapter) ?: continue
                    if ((readOnly || id in previouslyRead) && !item.read) continue
                    val protections = retentionSettings().protectedShelves
                    if (!item.owned || item.bookmarked || item.shelfIds.any { it in protections }) continue
                    removeChapterFile(chapter)
                    deleted++
                }
                deleted
            }
        }
    }

    private suspend fun retentionSettings(): RetentionSettings {
        val protected = settings.downloadProtectedShelves.get()
            .mapNotNull { it.toLongOrNull() }
            .toSet()
        return RetentionSettings(
            deleteRead = runCatching { settings.autoDeleteRead.get() }.getOrDefault(false),
            keepLastPerTitle = settings.downloadKeepLast.get(),
            maxBytes = runCatching { settings.downloadMaxMb.get() }.getOrDefault(0).coerceAtLeast(0).toLong() * 1024 * 1024,
            protectedShelves = protected,
        )
    }

    /** One downloaded chapter in the retention policy's terms: its file size, bookmark, read flag and shelves. */
    private suspend fun retentionItem(chapter: ChapterInfo): RetentionItem? {
        val path = chapter.localPath ?: return null
        val file = File(path)
        val bytes = if (file.isDirectory) Files.dirSize(file) else file.length()
        return RetentionItem(
            chapterId = chapter.id,
            titleKey = chapter.entryId,
            number = chapter.number,
            uploadedAt = chapter.uploadDate,
            read = chapter.read,
            bookmarked = chapter.bookmarked,
            bytes = bytes,
            shelfIds = db.collections().collectionsOfItem(chapter.entryId).toSet(),
            owned = ownsFile(chapter, file),
        )
    }

    /** Deletes all downloaded chapters of [entryId] and drops its waiting downloads. Returns how many were deleted. */
    suspend fun deleteAllDownloads(entryId: Long): Int = controls.withLock {
        val pending = dao.withStatus(CANCELLABLE).filter { it.itemId == entryId }.map { it.id }
        cancelAttempts(pending)
        dao.delete(pending.filter { dao.get(it)?.status == DownloadStatus.CANCELLED.name })
        val ids = catalog.chapters(entryId).filter { it.downloaded }.map { it.id }
        deleteChapterFilesLocked(ids)
        ids.size
    }

    /**
     * Writes one finished download into [out] as a single CBZ. An already packed archive is copied as is; a folder of
     * pages is zipped in page order with a ComicInfo.xml when the title and chapter are still known. Only local files
     * are read: the export works offline and never asks the source again.
     */
    suspend fun exportChapter(item: DownloadItem, out: OutputStream): Int = withContext(Dispatchers.IO) {
        val path = item.destPath?.takeIf { it.isNotBlank() } ?: error("This download has no file")
        val file = File(path)
        require(file.exists()) { "The downloaded file is missing" }
        if (file.isFile) {
            require(file.extension.lowercase() == "cbz") { "Only comic chapters can be saved as CBZ" }
            file.inputStream().use { it.copyTo(out) }
            return@withContext item.pagesTotal
        }
        val pages = file.listFiles(::isPageFile)?.sortedBy { it.name }.orEmpty()
        require(pages.isNotEmpty()) { "No pages in this download" }
        val entry = item.entryId?.let { catalog.entry(it) }
        val chapter = entry?.let { e -> item.chapterId?.let { id -> catalog.chapters(e.id).firstOrNull { it.id == id } } }
        val info = if (entry != null && chapter != null) {
            comicInfo(entry.title, chapter.name, chapter.number, entry.author, entry.description, pages.size, chapter.uploadDate)
        } else {
            null
        }
        ChapterCbzExport.write(pages, out, info)
    }

    /** Compiles all downloaded chapters of a novel entry into a self-contained EPUB 3 archive. */
    suspend fun exportNovelToEpub(entryId: Long, out: OutputStream): Int = withContext(Dispatchers.IO) {
        val entry = catalog.entry(entryId) ?: throw IOException("Title not found")
        val chapters = ChapterOrder.reading(catalog.chapters(entryId).filter { it.downloaded && !it.localPath.isNullOrBlank() })
        if (chapters.isEmpty()) throw IOException("No downloaded chapters to export")
        NovelDownloadProcessor.exportToEpub(entry, chapters, out)
    }

    /** Deletes downloaded files of chapters (used manually and by auto delete after reading). */
    suspend fun deleteChapterFiles(chapterIds: Collection<Long>) = controls.withLock {
        if (chapterIds.isEmpty()) return@withLock
        cancelAttempts(dao.pendingForChapters(chapterIds).map { it.id })
        deleteChapterFilesLocked(chapterIds)
    }

    private suspend fun deleteChapterFilesLocked(chapterIds: Collection<Long>) = withContext(Dispatchers.IO) {
        claim.withLock {
            chapterIds.forEach { id ->
                val chapter = catalog.chapter(id) ?: return@forEach
                removeChapterFile(chapter)
            }
        }
    }

    private suspend fun ownsFile(chapter: ChapterInfo, file: File): Boolean {
        val entry = catalog.entry(chapter.entryId) ?: return false
        return inChapterFolder(entry, file) && hasChapterName(chapter, file)
    }

    private suspend fun removeChapterFile(chapter: ChapterInfo) {
        chapter.localPath?.let { path ->
            val file = File(path)
            if (!ownsFile(chapter, file) || (file.exists() && !file.deleteRecursively())) {
                throw IOException("Cannot remove chapter ${chapter.id}")
            }
        }
        db.catalog().setDownloaded(chapter.id, false, null)
    }

    fun onChaptersReadAsync(event: CatalogRepository.ChaptersRead) {
        readScope.launch {
            runCatching { onChaptersRead(event) }.onFailure { Timber.w(it, "Chapter retention failed") }
        }
    }

    suspend fun onChapterRead(chapterId: Long) {
        val chapter = catalog.chapter(chapterId) ?: return
        onChaptersRead(CatalogRepository.ChaptersRead(chapter.entryId, setOf(chapterId), chapterId))
    }

    private suspend fun onChaptersRead(event: CatalogRepository.ChaptersRead) {
        if (settings.autoDeleteRead.get()) applyRetention(event.chapterIds, event.itemId, readOnly = true)
        val chapterId = event.finishedChapterId ?: event.chapterIds.singleOrNull() ?: return
        val chapter = catalog.chapter(chapterId) ?: return
        if (!chapter.read || chapter.entryId != event.itemId) return
        // After a chapter is finished, "download ahead" keeps the next ones ready. Incognito and the data saver are
        // respected, and the same shelf scope as automatic downloads applies.
        val ahead = runCatching { settings.downloadAhead.get() }.getOrDefault(0)
        if (ahead <= 0 || savingData() || runCatching { settings.incognito.get() }.getOrDefault(false)) return
        if (!autoDownloadShelfAllows(chapter.entryId)) return
        runCatching { ensureAhead(chapter.entryId, chapterId, ahead) }
            .onFailure { Timber.w(it, "Download ahead after reading $chapterId failed") }
    }

    /** Estimates available storage on the download volume with headroom for temp files and CBZ packing (§4.2). */
    fun checkStorageSpace(estimatedBytes: Long, headroomFactor: Double = 1.25): DownloadSpaceCheck {
        chaptersDir.mkdirs()
        val available = runCatching { android.os.StatFs(chaptersDir.path).availableBytes }
            .getOrDefault(0L)
            .takeIf { it > 0L }
            ?: chaptersDir.usableSpace.takeIf { it > 0L }
            ?: -1L
        val required = (estimatedBytes.coerceAtLeast(0L) * headroomFactor).toLong()
        return DownloadSpaceCheck(
            availableBytes = available,
            requiredBytes = required,
            hasEnoughSpace = available < 0L || available >= required,
        )
    }

    /** Latest book download task for [entryId] (active or completed) so TitleScreen can show progress / Read. */
    fun observeBookDownloadForEntry(entryId: Long): Flow<DownloadItem?> =
        dao.observeBookTasksForEntry(entryId).map { entities ->
            val list = entities.map { it.toDomain() }
            list.firstOrNull {
                it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.PAUSED
            }
                ?: list.firstOrNull { it.status == DownloadStatus.DONE }
                ?: list.firstOrNull()
        }.distinctUntilChanged()

    /** Per-URL book download tasks for [entryId] so each file row on TitleScreen shows live progress / downloaded state. */
    fun observeBookDownloadsByUrl(entryId: Long): Flow<Map<String, DownloadItem>> =
        dao.observeBookTasksForEntry(entryId).map { entities ->
            entities.map { it.toDomain() }
                .groupBy { it.url }
                .mapValues { (_, tasks) ->
                    tasks.firstOrNull {
                        it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.PAUSED
                    }
                        ?: tasks.firstOrNull { it.status == DownloadStatus.DONE }
                        ?: tasks.first()
                }
        }.distinctUntilChanged()

    /** Resolves an already-downloaded library book id for catalog [entryId] (by completed task path or title match). */
    suspend fun findDownloadedBookId(entryId: Long, title: String?): Long? = withContext(Dispatchers.IO) {
        val doneTasks = dao.doneBookTasksForEntry(entryId)
        for (task in doneTasks) {
            val path = task.destPath ?: continue
            val uri = android.net.Uri.fromFile(File(path)).toString()
            db.books().byUri(uri)?.id?.let { return@withContext it }
        }
        val clean = title?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: return@withContext null
        db.books().findIdByTitle(clean)
    }

    /**
     * Deep offline readiness check for a single catalog title: validates every downloaded chapter's files and page
     * integrity via [ChapterDownloadFiles.validDeep] and measures total on-disk bytes.
     */
    data class TitleOfflineReport(
        val totalChapters: Int,
        val downloadedChapters: Int,
        val healthyChapters: Int,
        val brokenChapterIds: List<Long>,
        val totalBytes: Long,
    ) {
        val ready: Boolean get() = downloadedChapters > 0 && brokenChapterIds.isEmpty()
    }

    suspend fun checkTitleOfflineReadiness(entryId: Long): TitleOfflineReport = withContext(Dispatchers.IO) {
        val entry = db.catalog().get(entryId)?.toDomain()
            ?: return@withContext TitleOfflineReport(0, 0, 0, emptyList(), 0L)
        val chapters = db.catalog().chapters(entryId).map { it.toDomain() }
        val downloaded = chapters.filter { it.downloaded }
        var healthy = 0
        var totalBytes = 0L
        val broken = ArrayList<Long>()
        for (ch in downloaded) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val file = ch.localPath?.let(::File)
            if (file != null && ChapterDownloadFiles.validDeep(entry.type, file)) {
                healthy++
                totalBytes += fileSizeOnDisk(file)
            } else {
                broken += ch.id
            }
        }
        TitleOfflineReport(
            totalChapters = chapters.size,
            downloadedChapters = downloaded.size,
            healthyChapters = healthy,
            brokenChapterIds = broken,
            totalBytes = totalBytes,
        )
    }

    /** Clears broken download flags/files for [brokenIds] and immediately queues them for re-download. */
    suspend fun repairBrokenChapters(entryId: Long, brokenIds: List<Long>) = withContext(Dispatchers.IO) {
        if (brokenIds.isEmpty()) return@withContext
        for (id in brokenIds) {
            val ch = db.catalog().chapter(id)
            ch?.localPath?.let(::File)?.let { if (it.isDirectory) it.deleteRecursively() else it.delete() }
            db.catalog().setDownloaded(id, false, null)
        }
        enqueueChapters(entryId, brokenIds, top = true)
    }

    private fun fileSizeOnDisk(file: File): Long = when {
        !file.exists() -> 0L
        file.isFile -> file.length()
        else -> file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    /** Reconciles completed downloads by the final chapter id, expected name, owning folder and file contents. */
    suspend fun repairIndex(): DownloadRepairReport = withContext(Dispatchers.IO) {
        claim.withLock {
            val chapters = db.catalog().allChapters().map { it.toDomain() }
            val known = chapters.associateBy { it.id }
            val entries = chapters.map { it.entryId }.distinct().mapNotNull { db.catalog().get(it)?.toDomain() }.associateBy { it.id }
            val deferred = dao.withStatus(CANCELLABLE + DownloadStatus.CANCELLED.name).mapNotNullTo(HashSet()) { it.destPath }
            val found = HashMap<Long, File>()
            val rejectedIds = HashSet<Long>()
            var rejected = 0
            chaptersDir.walkTopDown().maxDepth(3).onEnter { it.name != STAGING_DIRECTORY }.forEach { file ->
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (file.parentFile?.parentFile?.parentFile != chaptersDir || file.path in deferred) return@forEach
                val id = chapterIdSuffix.find(downloadStem(file))?.groupValues?.get(1)?.toLongOrNull() ?: return@forEach
                val chapter = known[id]
                val entry = entries[chapter?.entryId]
                if (chapter == null || entry == null) {
                    rejectedIds += id
                    return@forEach
                }
                if (!inChapterFolder(entry, file) || !hasChapterName(chapter, file) || !ChapterDownloadFiles.validDeep(entry.type, file)) {
                    rejected++
                    return@forEach
                }
                val previous = found[id]
                if (previous == null || (previous.isDirectory && file.isFile)) found[id] = file
            }
            var restored = 0
            var missing = 0
            var healthy = 0
            var checkedPages = 0
            for (chapter in chapters) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val entry = entries[chapter.entryId] ?: continue
                val existing = chapter.localPath?.let(::File)?.takeIf { ChapterDownloadFiles.validDeep(entry.type, it) }
                val disk = found[chapter.id]
                if (chapter.downloaded && existing != null) {
                    healthy++
                    checkedPages += countPages(existing)
                    continue
                }
                if (disk != null) {
                    db.catalog().setDownloaded(chapter.id, true, disk.path)
                    restored++
                    healthy++
                    checkedPages += countPages(disk)
                } else if (chapter.downloaded) {
                    db.catalog().setDownloaded(chapter.id, false, null)
                    missing++
                }
            }
            DownloadRepairReport(
                restored = restored,
                missing = missing,
                orphans = rejectedIds.size + rejected,
                checkedChapters = chapters.size,
                healthyChapters = healthy,
                checkedPages = checkedPages,
                checkedAtMs = System.currentTimeMillis(),
            )
        }
    }

    private fun countPages(file: File): Int = when {
        file.isDirectory -> file.listFiles()?.count { it.isFile && !it.name.startsWith(".") } ?: 0
        file.extension.equals("cbz", ignoreCase = true) -> runCatching {
            java.util.zip.ZipFile(file).use { z -> z.entries().asSequence().count { !it.isDirectory } }
        }.getOrDefault(1)
        else -> 1
    }

    private fun downloadStem(file: File): String = if (file.isDirectory) file.name else file.nameWithoutExtension

    private fun hasChapterName(chapter: ChapterInfo, file: File, taskId: Long? = null): Boolean {
        val name = downloadStem(file)
        if (name == chapterBaseName(chapter)) return true
        val publicationId = taskId ?: alternateSuffix.find(name)?.groupValues?.get(1)?.toLongOrNull() ?: return false
        return name == alternateBase(chapter, publicationId)
    }

    /** A chapter belongs to its title's immediate folder and cannot resolve through a symbolic link. */
    private fun inChapterFolder(entry: CatalogEntry, file: File): Boolean = runCatching {
        val root = chaptersDir
        val expected = File(root.canonicalFile, chapterFolder(entry).relativeTo(root).path)
        file.parentFile?.canonicalFile == expected && file.canonicalFile == File(expected, file.name)
    }.getOrDefault(false)

    private val _storageUsage = kotlinx.coroutines.flow.MutableStateFlow<StorageUsage?>(null)
    val storageUsageState: kotlinx.coroutines.flow.StateFlow<StorageUsage?> = _storageUsage
    private val storageMutex = Mutex()
    @Volatile
    private var storageMeasuredAtMs = 0L

    /** Shared single-flight TTL-cached storage measurement for Profile, Downloads, and Settings. */
    suspend fun cachedStorageUsage(force: Boolean = false, ttlMs: Long = 30_000L): StorageUsage =
        withContext(Dispatchers.IO) {
            val cached = _storageUsage.value
            val now = System.currentTimeMillis()
            if (!force && cached != null && now - storageMeasuredAtMs < ttlMs) return@withContext cached
            storageMutex.withLock {
                val latest = _storageUsage.value
                val lockedNow = System.currentTimeMillis()
                if (!force && latest != null && lockedNow - storageMeasuredAtMs < ttlMs) return@withLock latest
                val fresh = storageUsage()
                _storageUsage.value = fresh
                storageMeasuredAtMs = lockedNow
                fresh
            }
        }

    fun storageUsage(): StorageUsage {
        val img = ImageCache.sizeOnDisk(context)
        val audio = Files.dirSize(File(context.cacheDir, "audio-streams"))
        val net = Files.dirSize(File(context.cacheDir, "http")) +
            Files.dirSize(File(context.cacheDir, "ext_network_cache"))
        val allCacheDir = Files.dirSize(context.cacheDir)
        val temp = (allCacheDir - audio - net).coerceAtLeast(0L)
        return StorageUsage(
            books = Files.dirSize(File(context.filesDir, "books")) +
                Files.dirSize(booksDir) +
                Files.dirSize(File(context.filesDir, "audiobooks")),
            chapters = Files.dirSize(chaptersDir),
            covers = Files.dirSize(File(context.filesDir, "covers")),
            cache = allCacheDir + img,
            converted = Files.dirSize(File(context.filesDir, "converted")),
            imageCache = img,
            audioCache = audio,
            networkCache = net,
            tempCache = temp,
        )
    }

    /** Removes converted files (editor output and converted formats); the original books stay. */
    fun clearConverted(): Int = StorageCleanup.clearDirectory(File(context.filesDir, "converted"))

    /**
     * Deletes every downloaded chapter file. Titles, progress, bookmarks and local books stay; the chapters can be
     * downloaded again. Returns how many chapters were cleared.
     */
    suspend fun clearDownloadedChapters(): Int = withContext(Dispatchers.IO) {
        val ids = StorageCleanup.downloadedChapterIds(db.catalog().allChapters().map { it.toDomain() })
        deleteChapterFiles(ids)
        ids.size
    }

    /** Clears only the image/cover disk and memory cache through its owner hook. */
    fun clearImageCache() {
        // The picture cache is closed properly by its owner (deleting its folder under a running loader breaks it).
        ImageCache.clear?.invoke()
    }

    /** Clears only the audio stream cache through its owner hook (protects active and preloaded track keys). */
    fun clearAudioCache() {
        app.yomu.core.common.CacheHooks.clearAudioStreamCache?.invoke()
    }

    /** Evicts only HTTP/network and extension caches through their owner hooks. */
    fun clearNetworkCache() {
        // Evict HTTP caches through their owners instead of deleting DiskLruCache directories under live clients.
        app.yomu.core.common.CacheHooks.evictHttpCaches()
    }

    /** Removes stale temporary directories and files older than 24 hours safely. */
    fun clearTempCache() {
        val staleCutoff = System.currentTimeMillis() - STALE_TEMP_AGE_MS
        val staleTempDirs = listOf("pages", "rar", "docx-layout", "book-html", "share", "anki", "audiozip", "images", "book-sync")
        staleTempDirs.forEach { name ->
            val dir = File(context.cacheDir, name)
            if (dir.isDirectory && dir.lastModified() < staleCutoff) {
                runCatching { dir.deleteRecursively() }
            }
        }
        context.cacheDir.listFiles()?.forEach { f ->
            if (f.lastModified() >= staleCutoff) return@forEach
            if (f.name.startsWith("dict_import_") ||
                (f.isFile && f.name.startsWith("ext-") && f.name.endsWith(".tmp")) ||
                (f.isFile && f.name.startsWith("bundled-") && f.name.endsWith(".tmp"))
            ) {
                runCatching { f.deleteRecursively() }
            }
        }
    }

    /**
     * Frees derived data safely through owner hooks. Active SimpleCache, OkHttp DiskLruCache,
     * Coil image cache, active sync `.part`, and ongoing imports are never deleted out from under their owners.
     */
    fun clearCache() {
        clearNetworkCache()
        clearAudioCache()
        clearImageCache()
        clearTempCache()
    }

    /**
     * Cold-start sweep for leftover crash temp files/dirs from previous app processes.
     * E1: Only deletes entries strictly older than [cutoffMs] minus filesystem timestamp granularity,
     * so files created by concurrent imports or syncs during startup are never deleted.
     */
    fun sweepStaleTempOnColdStart(cutoffMs: Long = PROCESS_START_MS) {
        val safeCutoff = cutoffMs - FS_MTIME_GRANULARITY_MS
        val tempDirs = listOf("rar", "audiozip", "book-sync")
        tempDirs.forEach { name ->
            val dir = File(context.cacheDir, name)
            if (dir.isDirectory) deleteStaleTree(dir, safeCutoff, deleteRootIfEmpty = true)
        }
        context.cacheDir.listFiles()?.forEach { f ->
            if (f.name.startsWith("dict_import_")) {
                if (f.isDirectory) deleteStaleTree(f, safeCutoff, deleteRootIfEmpty = true)
                else if (f.lastModified() < safeCutoff) runCatching { f.delete() }
            } else if (f.isFile && f.name.startsWith("bundled-") && f.name.endsWith(".tmp") && f.lastModified() < safeCutoff) {
                runCatching { f.delete() }
            }
        }
    }

    private fun deleteStaleTree(dir: File, cutoffMs: Long, deleteRootIfEmpty: Boolean) {
        val children = dir.listFiles().orEmpty()
        var hasFresh = false
        for (child in children) {
            if (child.isDirectory) {
                deleteStaleTree(child, cutoffMs, deleteRootIfEmpty = true)
                if (child.exists()) hasFresh = true
            } else if (child.lastModified() < cutoffMs) {
                runCatching { child.delete() }
            } else {
                hasFresh = true
            }
        }
        if (deleteRootIfEmpty && !hasFresh && dir.lastModified() < cutoffMs && dir.listFiles().isNullOrEmpty()) {
            runCatching { dir.delete() }
        }
    }

    companion object {
        const val REPORT_MS = 400L
        private val CANCELLABLE = listOf("QUEUED", "RUNNING", "PAUSED", "FAILED")
        private const val STAGING_DIRECTORY = ".staging"
        private val chapterIdSuffix = Regex(""" \[(\d+)]$""")
        private val alternateSuffix = Regex(""" \(task (\d+)\) \[\d+]$""")
        private val MD_AT_HOME_PATH = Regex("""/data(?:-saver)?/[0-9a-fA-F]{16,}/[^?#]+""")

        /** Finished tasks are history; a month is enough to retry or look one up. */
        private const val FINISHED_KEEP_MS = 30L * 24 * 60 * 60 * 1000
        private const val STALE_TEMP_AGE_MS = 24L * 60 * 60 * 1000
        private const val FS_MTIME_GRANULARITY_MS = 2_000L
        private val PROCESS_START_MS = System.currentTimeMillis()

        /** Free space always kept for the app itself (database, covers, a reading session's temporary files). */
        private const val MIN_FREE_BYTES = 64L * 1024 * 1024

        /** Parallel downloads from one source: more would mostly trigger rate limits and bans. */
        const val PER_SOURCE_LIMIT = 2

        /** Upper bound of the "pages of a chapter at once" setting. */
        const val MAX_PAGE_THREADS = 6
        private const val SQL_IN_CHUNK = 900

        /** Check interval of a job waiting for a busy source. */
        const val SLOT_WAIT_MS = 1_500L

        /** Bounds for asynchronous catalog cover fallback after downloading a book. */
        private const val COVER_FETCH_TIMEOUT_MS = 15_000L
        private const val MAX_COVER_BYTES = 5L * 1024 * 1024

        /** First pause before an automatic retry (doubled for every further attempt). */
        const val RETRY_BASE_MS = 5_000L

        /** A single wait for a Retry-After is re-checked at least this often, so the worker stays responsive. */
        const val RETRY_WAIT_MAX_MS = 10 * 60_000L

        /** Waits longer than this release the download worker and schedule a delayed WorkManager run instead. */
        const val LONG_RETRY_THRESHOLD_MS = 2 * 60_000L

        /** Extensions a downloaded page image may carry, for the cheap first filter of an archive. */

        /** [name] in [dir], or "name (1).ext", "name (2).ext"… when taken. Long names are shortened (255-byte limit). */
        fun uniqueFile(dir: File, name: String): File {
            val clean = Files.sanitize(name).ifBlank { "book" }
            val dot = clean.indexOf('.', startIndex = (clean.length - 9).coerceAtLeast(1)).takeIf { it > 0 } ?: clean.lastIndexOf('.')
            var base = if (dot > 0) clean.substring(0, dot) else clean
            val ext = if (dot > 0) clean.substring(dot) else ""
            while (base.toByteArray().size + ext.length > 200 && base.length > 8) base = base.dropLast(4)
            var f = File(dir, base + ext)
            var i = 1
            while (f.exists()) f = File(dir, "$base (${i++})$ext")
            return f
        }

        internal fun resolveBookExtension(file: File, ext: String): String =
            if (ext.isBlank() || ext in setOf(".bin", ".dat", ".zip")) {
                BookFormatSniffer.detectExtension(file) ?: ext
            } else ext

        fun extensionFor(mime: String?, name: String): String {
            val m = mime.orEmpty().lowercase()
            val fromName = name.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase()
            return when {
                "epub" in m -> ".epub"
                "pdf" in m -> ".pdf"
                "fb2" in m || "fictionbook" in m -> if ("zip" in m) ".fb2.zip" else ".fb2"
                "mobipocket" in m || "x-mobi" in m -> ".mobi"
                "cbz" in m || "comicbook+zip" in m -> ".cbz"
                "cbr" in m -> ".cbr"
                "cbt" in m || "comicbook+tar" in m || "x-tar" in m -> ".cbt"
                "markdown" in m -> ".md"
                "rtf" in m -> ".rtf"
                "opendocument.text" in m -> ".odt"
                "text/plain" in m -> if (fromName in setOf("md", "markdown", "mdown", "mkd")) ".md" else ".txt"
                "audio/mpeg" in m -> ".mp3"
                "audio/mp4" in m || "audio/x-m4b" in m -> if (fromName == "m4b") ".m4b" else ".m4a"
                "audio/ogg" in m -> ".ogg"
                "audio/flac" in m -> ".flac"
                "application/zip" in m -> ".zip"
                "html" in m && fromName !in setOf("epub", "pdf", "fb2", "mobi") -> ".html"
                fromName.isNotEmpty() && fromName.length <= 5 -> ".$fromName"
                else -> ""
            }
        }
    }
}

/** A web page (often a sign-in page) was served instead of the requested book file. */
class UnexpectedContentException(message: String) : Exception(message)

/** The source listed no pages for a chapter. */
class NoPagesException(message: String) : Exception(message)
