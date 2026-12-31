package app.yomu.data.audio

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.yomu.data.R
import app.yomu.data.download.FailureKind
import app.yomu.data.download.RangeResume
import app.yomu.data.download.RetryPolicy
import app.yomu.data.source.SourceCalls
import app.yomu.data.work.Notifications
import app.yomu.domain.audio.AudioOffline
import app.yomu.domain.audio.AudioOfflinePlan
import app.yomu.domain.audio.EpisodeIdentity
import app.yomu.domain.model.AudioTrack
import app.yomu.domain.model.AudiobookManifest
import app.yomu.domain.model.Book
import app.yomu.domain.repository.BookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** How much of an online audiobook is kept on the device. */
data class AudioDownloadState(val downloaded: Int, val total: Int, val bytes: Long) {
    val complete: Boolean get() = total > 0 && downloaded == total
}

/** One track as the offline sheet shows it: remote, downloaded, playable size known. */
data class AudioTrackState(
    val index: Int,
    val title: String,
    val remote: Boolean,
    val downloaded: Boolean,
    val bytes: Long,
    val durationMs: Long,
) {
    val available: Boolean get() = !remote || downloaded
}

/** What a download would cost: bytes of the tracks whose length is known, and how many are unknown. */
data class AudioOfflineEstimate(val bytes: Long = 0, val known: Int = 0, val unknown: Int = 0) {
    val total: Int get() = known + unknown
    val complete: Boolean get() = unknown == 0 && known > 0

    companion object {
        val EMPTY = AudioOfflineEstimate()
    }
}

/** A running download: [fraction] of the book, [track] being fetched (0-based). */
data class AudioDownloadProgress(
    val running: Boolean,
    val fraction: Float,
    val track: Int,
    val total: Int,
    val error: String?,
    /** Queued for the network or for a retry after a transient error (nothing is transferred right now). */
    val waiting: Boolean = false,
)

/** An offline download of one audiobook in the queue (see [AudiobookDownloader.queue]). */
data class AudioQueueEntry(val bookId: Long, val progress: AudioDownloadProgress)

/**
 * Offline copies of online audiobooks (YouTube, podcasts, catalog streams): every track is saved next to the book's
 * manifest and recorded in [AudioTrack.file], so the player uses it instead of the network. Downloads resume where
 * they stopped.
 */
class AudiobookDownloader(
    private val context: Context,
    private val store: AudiobookStore,
    private val client: () -> OkHttpClient,
    private val authHeadersForUrl: (String) -> Map<String, String> = { emptyMap() },
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }
    private val pausedBooks = MutableStateFlow<Set<Long>>(emptySet())
    private val activePlans = java.util.concurrent.ConcurrentHashMap<Long, Pair<AudioOfflinePlan, Int>>()
    private val bookDownloadDirs = java.util.concurrent.ConcurrentHashMap<Long, File>()
    val pausedQueue: Flow<Set<Long>> = pausedBooks.asStateFlow()

    private fun manifestLock(bookId: Long) = store.manifestLock(bookId)

    /** Null when [book] is not an online audiobook (its files are already on the device). */
    fun state(book: Book): AudioDownloadState? {
        val m = runCatching { store.manifest(book) }.getOrNull() ?: return null
        if (store.downloadDir(book) == null || m.tracks.none { isRemote(it.uri) }) return null
        val remote = m.tracks.filter { isRemote(it.uri) }
        val files = remote.mapNotNull { t -> AudiobookStore.playableUri(t).takeIf { it != t.uri }?.let { File(it.removePrefix("file://")) } }
        return AudioDownloadState(files.size, remote.size, files.sumOf { it.length() })
    }

    /** Every track of an online audiobook with its offline state: what the sheet lists and what "remove selected" uses. */
    fun trackStates(book: Book): List<AudioTrackState> {
        val m = runCatching { store.manifest(book) }.getOrNull() ?: return emptyList()
        return m.tracks.mapIndexed { index, track ->
            val remote = isRemote(track.uri)
            val file = AudiobookStore.playableUri(track).takeIf { it != track.uri }?.let { File(it.removePrefix("file://")) }
            AudioTrackState(
                index = index,
                title = track.title,
                remote = remote,
                downloaded = file?.isFile == true,
                bytes = file?.takeIf { it.isFile }?.length() ?: 0,
                durationMs = track.durationMs,
            )
        }
    }

    /** Free bytes where the copies of [book] are kept (0 when the volume cannot report it). */
    fun freeBytes(book: Book): Long {
        val dir = store.downloadDir(book) ?: return 0
        return dir.usableSpace.takeIf { it > 0 } ?: dir.parentFile?.usableSpace ?: 0
    }

    /**
     * Downloads the tracks of [plan] that are not on the device yet.
     *
     * The plan is resolved once, before any request: "next N" follows [fromTrack], a selection is clamped to the real
     * track list, and local tracks are never fetched. Every track is written atomically and recorded in the manifest
     * as soon as it is complete, so a stopped download keeps what it has and a later one continues the same set.
     */
    suspend fun download(
        book: Book,
        plan: AudioOfflinePlan = AudioOfflinePlan.All,
        fromTrack: Int = 0,
        onProgress: suspend (Float, Int, Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val dir = store.downloadDir(book) ?: error("Not an online audiobook")
        dir.mkdirs()
        bookDownloadDirs[book.id] = dir
        val manifest = store.manifest(book) ?: error("Not an online audiobook")
        val remote = manifest.tracks.indices.filter { isRemote(manifest.tracks[it].uri) }.toSet()
        val selected = AudioOffline.indices(manifest.tracks.size, remote, plan, fromTrack)
        requireSpace(dir.usableSpace)
        if (selected.isEmpty()) {
            onProgress(1f, 0, manifest.tracks.size)
            return@withContext
        }
        var completed = 0
        selected.forEach { i ->
            val track = manifest.tracks[i]
            // Already here: it counts as part of the selection but is not fetched again.
            if (AudiobookStore.playableUri(track) != track.uri) {
                completed++
                onProgress(completed.toFloat() / selected.size, i, manifest.tracks.size)
                return@forEach
            }
            requireSpace(dir.usableSpace)
            onProgress(completed.toFloat() / selected.size, i, manifest.tracks.size)
            val trackIdentity = EpisodeIdentity.of(track)
            val file = fetch(track, dir, i) { f -> onProgress((completed + f) / selected.size, i, manifest.tracks.size) }
            // Re-read manifest under per-book lock so concurrent remove() or feed refreshes are not clobbered.
            // Match by episode identity first so a feed refresh that shifted indices still attaches the file to the right episode.
            manifestLock(book.id).withLock {
                val latest = store.manifest(book) ?: throw IOException("Audiobook no longer available")
                val updated = attachDownload(latest, trackIdentity, file)
                if (updated == null) {
                    // A feed refresh removed this episode. Never redirect it to the old numeric position.
                    if (latest.tracks.none { it.file?.removePrefix("file://") == file.absolutePath }) file.delete()
                } else {
                    store.writeManifest(book, updated)
                }
            }
            completed++
            onProgress(completed.toFloat() / selected.size, i, manifest.tracks.size)
        }
        onProgress(1f, manifest.tracks.lastIndex, manifest.tracks.size)
    }

    /**
     * What fetching [plan] would cost. A track whose server does not report a length is counted as unknown instead of
     * guessed; tracks already on the device are not part of the estimate.
     */
    suspend fun estimate(book: Book, plan: AudioOfflinePlan, fromTrack: Int = 0): AudioOfflineEstimate = withContext(Dispatchers.IO) {
        val manifest = store.manifest(book) ?: return@withContext AudioOfflineEstimate.EMPTY
        val remote = manifest.tracks.indices.filter { isRemote(manifest.tracks[it].uri) }.toSet()
        val selected = AudioOffline.indices(manifest.tracks.size, remote, plan, fromTrack)
            .filter { AudiobookStore.playableUri(manifest.tracks[it]) == manifest.tracks[it].uri }
        val toMeasure = selected.take(MAX_ESTIMATE_TRACKS)
        val skippedUnknown = (selected.size - toMeasure.size).coerceAtLeast(0)
        val gate = kotlinx.coroutines.sync.Semaphore(4)
        val lengths = kotlinx.coroutines.coroutineScope {
            toMeasure.map { index ->
                async {
                    gate.withPermit {
                        coroutineContext.ensureActive()
                        lengthOf(manifest.tracks[index])
                    }
                }
            }.map { it.await() }
        }
        var bytes = 0L
        var known = 0
        var unknown = skippedUnknown
        for (length in lengths) {
            if (length != null && length > 0) {
                bytes += length
                known++
            } else {
                unknown++
            }
        }
        AudioOfflineEstimate(bytes, known, unknown)
    }

    private suspend fun lengthOf(track: AudioTrack): Long? = runCatching {
        val youtubeId = AudiobookManifest.youtubeId(track.uri)
        if (youtubeId != null) {
            return@runCatching store.youtube.stream(youtubeId, progressive = true).contentLength
        }
        val headers = authHeadersForUrl(track.uri)
        val headReq = Request.Builder().url(track.uri).head().apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.build()
        client().newCall(headReq).execute().use { r ->
            if (r.isSuccessful) {
                r.header("Content-Length")?.toLongOrNull()
            } else {
                // A server without HEAD: one byte is enough to read the total from Content-Range.
                val rangeReq = Request.Builder().url(track.uri).header("Range", "bytes=0-0").apply {
                    headers.forEach { (k, v) -> header(k, v) }
                }.build()
                client().newCall(rangeReq).execute().use { ranged ->
                    if (ranged.isSuccessful) totalOf(ranged) else null
                }
            }
        }
    }.getOrNull()

    /**
     * Deletes offline copies: the tracks of [tracks] (all of them when null). The manifest, the stream address and
     * the listening position stay, so the book keeps playing from the network at the same place.
     */
    suspend fun remove(book: Book, tracks: Set<Int>? = null) = withContext(Dispatchers.IO) {
        manifestLock(book.id).withLock {
            val m = store.manifest(book) ?: return@withLock
            val dir = store.downloadDir(book) ?: return@withLock
            val targets = tracks ?: m.tracks.indices.toSet()
            val remaining = m.tracks.mapIndexed { index, track ->
                if (index in targets) track.copy(file = null) else track
            }
            fun localFile(path: String) = File(path.removePrefix("file://")).absoluteFile.normalize()
            val retained = remaining.mapNotNull { it.file?.let(::localFile) }.toSet()
            val removed = m.tracks.mapNotNull { it.file?.let(::localFile) }.toSet() - retained
            store.writeManifest(book, m.copy(tracks = remaining))
            removed.filter { it.parentFile == dir.absoluteFile.normalize() }.forEach { it.delete() }
            // The folder itself stays when some tracks are still offline; only a fully online book loses its directory.
            if (remaining.none { it.file != null }) dir.deleteRecursively()
        }
    }

    /** Refuses to start when the volume is nearly full; 0 or negative means unknown and is not guessed about. */
    internal fun requireSpace(usable: Long, need: Long = MIN_FREE_BYTES) {
        if (usable in 1 until need) {
            throw IOException("Not enough free space: ${app.yomu.core.common.Files.humanSize(usable)} available")
        }
    }

    private suspend fun fetch(track: AudioTrack, dir: File, index: Int, progress: suspend (Float) -> Unit): File {
        val youtubeId = AudiobookManifest.youtubeId(track.uri)
        var source = if (youtubeId != null) {
            val s = store.youtube.stream(youtubeId, progressive = true)
            Source(s.url, s.headers, s.mimeType, s.contentLength)
        } else {
            Source(track.uri, authHeadersForUrl(track.uri), null, null)
        }
        // Strip cookies for YouTube media hosts (googlevideo.com) to avoid bot-check failures and cookie leakage.
        val requestClient = if (youtubeId != null) {
            client().newBuilder().cookieJar(okhttp3.CookieJar.NO_COOKIES).build()
        } else {
            client()
        }
        val base = episodeFileBase(track)
        val part = File(dir, "$base.part")
        val meta = File(dir, "$base.part.meta")
        var itag = itagOf(source.url)
        var state = readPartial(meta)
        // Another representation of the same video (a different itag or container) is a different file: the bytes
        // already on disk cannot be continued with it.
        if (part.exists() && (state.itag != itag || (source.mimeType != null && state.mime != null && state.mime != source.mimeType))) {
            part.delete()
            meta.delete()
            state = Partial()
        }
        var length = state.length ?: source.length
        var mime = source.mimeType ?: state.mime
        // YouTube slows down long single requests: it is fetched in 10 MB ranges, like its own players do.
        val chunk = if (youtubeId != null) YOUTUBE_CHUNK else Long.MAX_VALUE
        var youtubeRefreshes = 0
        try {
            RandomAccessFile(part, "rw").use { out ->
                var pos = out.length()
                var restarts = 0
                // Continuing without a validator cannot prove that the remote file is still the one on disk.
                if (pos == 0L || state.validator == null || length?.let { pos > it } == true) {
                    state = Partial()
                    length = source.length
                    meta.delete()
                    out.setLength(0)
                    pos = 0
                }
                while (length.let { it == null || pos < it }) {
                    coroutineContext.ensureActive()
                    // A failed request (network switch, VPN, 5xx) is retried from the bytes already on disk. A response
                    // that cannot be continued (another range, another file, 416) restarts the file instead.
                    val restart = SourceCalls.retrying(REQUEST_ATTEMPTS, baseDelayMs = RETRY_BASE_MS) {
                        pos = out.length()
                        val end = if (chunk == Long.MAX_VALUE) "" else ((length?.let { minOf(it, pos + chunk) } ?: (pos + chunk)) - 1).toString()
                        val sentRange = pos > 0 || end.isNotEmpty()
                        val request = Request.Builder().url(source.url).apply {
                            source.headers.forEach { (k, v) -> header(k, v) }
                            if (sentRange) header("Range", "bytes=$pos-$end")
                            if (pos > 0) state.validator?.let { header("If-Range", it) }
                        }.build()
                        val call = requestClient.newCall(request)
                        val handle = coroutineContext[kotlinx.coroutines.Job]?.invokeOnCompletion { call.cancel() }
                        try {
                            call.execute().use { r ->
                                if ((r.code == 403 || r.code == 410) && youtubeId != null && youtubeRefreshes < MAX_YOUTUBE_REFRESHES) {
                                    // Refresh expired/IP-bound signed YouTube URL during long downloads.
                                    youtubeRefreshes++
                                    val freshStream = store.youtube.stream(youtubeId, progressive = true, fresh = true)
                                    val newItag = itagOf(freshStream.url)
                                    val formatChanged = (itag != null && newItag != null && newItag != itag) ||
                                        (mime != null && freshStream.mimeType != null && freshStream.mimeType != mime)
                                    source = Source(freshStream.url, freshStream.headers, freshStream.mimeType, freshStream.contentLength)
                                    itag = newItag
                                    if (formatChanged) {
                                        // Format changed on refresh: restart the partial file cleanly instead of mixing containers.
                                        out.setLength(0)
                                        pos = 0
                                        state = Partial()
                                        meta.delete()
                                        mime = freshStream.mimeType
                                        length = freshStream.contentLength
                                        return@use true
                                    }
                                    throw IOException("YouTube stream URL refreshed after HTTP ${r.code}")
                                }
                                if (r.code == 416) {
                                    // Everything is already here, or the partial file belongs to another version of the file.
                                    if (length != null && pos == length) return@use false
                                    out.setLength(0)
                                    state = Partial()
                                    meta.delete()
                                    length = source.length
                                    return@use true
                                }
                                if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                                val contentType = r.body.contentType()?.let { "${it.type}/${it.subtype}" }?.lowercase()
                                if (contentType != null && (contentType.startsWith("text/html") || contentType == "application/xhtml+xml")) {
                                    throw IOException("Unexpected HTML response (possible captive portal)")
                                }
                                if (r.code != 200 && r.code != 206) throw IOException("Unexpected audio response: ${r.code}")
                                val validator = RangeResume.ifRange(r.header("ETag"), r.header("Last-Modified"))
                                if (r.code == 206) {
                                    val start = contentRangeStart(r.header("Content-Range"))
                                    val total = totalOf(r)
                                    val changed = pos > 0 && state.validator != null && validator != null && validator != state.validator
                                    if (!sentRange || start != pos || changed || (total != null && length != null && total != length)) {
                                        // The server did not continue at our position, or the file changed since the first bytes.
                                        out.setLength(0)
                                        state = Partial()
                                        meta.delete()
                                        length = source.length
                                        return@use true
                                    }
                                } else if (pos > 0) {
                                    // The range was ignored (or If-Range matched another file): the body is the whole file.
                                    out.setLength(0)
                                    pos = 0
                                }
                                if (r.code == 200) {
                                    length = r.body.contentLength().takeIf { it >= 0 }
                                    mime = contentType ?: source.mimeType
                                }
                                mime = mime ?: contentType
                                if (r.code == 206) length = length ?: totalOf(r)
                                // Re-check free space once Content-Length is known.
                                length?.let { totalBytes -> requireSpace(dir.usableSpace, (totalBytes - pos).coerceAtLeast(0L) + MIN_FREE_BYTES) }
                                // Saved before the body is written: a crash leaves a file that can still be checked.
                                state = Partial(
                                    validator = validator ?: state.validator.takeIf { pos > 0 },
                                    length = length,
                                    itag = itag,
                                    mime = mime,
                                )
                                app.yomu.data.importing.publishFile(meta) { it.writeText(json.encodeToString(Partial.serializer(), state)) }
                                val startPosition = pos
                                out.seek(pos)
                                val buffer = ByteArray(64 * 1024)
                                var checkedMagic = pos > 0
                                r.body.byteStream().use { input ->
                                    var lastReport = 0L
                                    while (true) {
                                        coroutineContext.ensureActive()
                                        val n = input.read(buffer)
                                        if (n < 0) break
                                        if (!checkedMagic && n > 0) {
                                            checkedMagic = true
                                            val head = String(buffer, 0, minOf(n, 256), Charsets.ISO_8859_1).trimStart().lowercase()
                                            if (head.startsWith("<!doctype html") || head.startsWith("<html")) {
                                                throw IOException("Unexpected HTML body (possible captive portal)")
                                            }
                                        }
                                        if (length?.let { n > it - pos } == true) {
                                            out.setLength(startPosition)
                                            throw IOException("Audio response exceeds the expected size")
                                        }
                                        out.write(buffer, 0, n)
                                        pos += n
                                        val now = System.currentTimeMillis()
                                        if (now - lastReport > REPORT_MS) {
                                            lastReport = now
                                            length?.let { progress((pos.toFloat() / it).coerceIn(0f, 1f)) }
                                        }
                                    }
                                }
                                if (pos == startPosition || (r.code == 200 && length != null && pos != length)) {
                                    throw IOException("Empty or incomplete audio response")
                                }
                                // Without a known length, one whole response is the file.
                                if (length == null) length = pos
                                val responseLength = length
                                if (responseLength != null && pos > responseLength) {
                                    throw IOException("Response exceeded its advertised length: $pos of $responseLength bytes")
                                }
                                false
                            }
                        } finally {
                            handle?.dispose()
                        }
                    }
                    if (restart) {
                        if (++restarts > MAX_RESTARTS) throw IOException("The server keeps answering from another position")
                        pos = 0
                        continue
                    }
                }
                // A server that sent more bytes than the file has (an overlapping range) must not leave a longer file.
                length?.let { if (out.length() > it) out.setLength(it) }
            }
        } catch (e: IOException) {
            if (e.message?.contains("ENOSPC", ignoreCase = true) == true || e.message?.contains("No space", ignoreCase = true) == true) {
                part.delete()
                meta.delete()
            }
            throw e
        }
        val file = File(dir, "$base.${extension(mime, track.uri)}")
        if (part.length() <= 0) throw IOException("Empty audio file")
        java.nio.file.Files.move(
            part.toPath(), file.toPath(),
            java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
        )
        meta.delete()
        return file
    }

    /** Resume state of a partial track: enough to prove that the remote bytes still match the local ones. */
    @kotlinx.serialization.Serializable
    private data class Partial(
        val validator: String? = null,
        val length: Long? = null,
        val itag: String? = null,
        val mime: String? = null,
    )

    private fun readPartial(file: File): Partial = runCatching {
        if (file.isFile) json.decodeFromString(Partial.serializer(), file.readText()) else Partial()
    }.getOrDefault(Partial())

    private data class Source(val url: String, val headers: Map<String, String>, val mimeType: String?, val length: Long?)

    // ---------------------------------------------------------------- work

    fun start(bookId: Long, wifiOnly: Boolean, plan: AudioOfflinePlan = AudioOfflinePlan.All, fromTrack: Int = 0) {
        pausedBooks.update { it - bookId }
        activePlans[bookId] = plan to fromTrack
        savedPlans[bookId] = plan to fromTrack
        val request = OneTimeWorkRequestBuilder<AudiobookDownloadWorker>()
            .setInputData(
                workDataOf(
                    AudiobookDownloadWorker.KEY_BOOK to bookId,
                    AudiobookDownloadWorker.KEY_PLAN to Json.encodeToString(AudioOfflinePlan.serializer(), plan),
                    AudiobookDownloadWorker.KEY_FROM to fromTrack,
                ),
            )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WORK_BACKOFF_MS, TimeUnit.MILLISECONDS)
            .addTag(TAG)
            .addTag(BOOK_TAG + bookId)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(bookId), ExistingWorkPolicy.REPLACE, request)
    }

    /** Forgets finished (failed) downloads so they leave the queue list. */
    fun dismissFinished() {
        WorkManager.getInstance(context).pruneWork()
    }

    fun cancel(bookId: Long) {
        pausedBooks.update { it - bookId }
        activePlans.remove(bookId)
        savedPlans.remove(bookId)
        WorkManager.getInstance(context).cancelUniqueWork(workName(bookId))
        // Clean up partial files ONLY inside this book's download directory so other active downloads are untouched.
        val bookDir = bookDownloadDirs.remove(bookId) ?: return
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                if (bookDir.isDirectory) {
                    bookDir.listFiles()?.forEach { f ->
                        if (f.name.endsWith(".part") || f.name.endsWith(".part.meta")) {
                            runCatching { f.delete() }
                        }
                    }
                }
            }
        }
    }

    /** Pauses every active/queued audiobook download by cancelling WorkManager work while keeping its book id to resume. */
    suspend fun pauseAll() {
        val active = runCatching { queue().first() }.getOrDefault(emptyList())
            .filter { it.progress.error == null }
            .mapTo(mutableSetOf()) { it.bookId }
        if (active.isEmpty()) return
        pausedBooks.update { it + active }
        active.forEach { WorkManager.getInstance(context).cancelUniqueWork(workName(it)) }
    }

    fun resumePaused(wifiOnly: Boolean) {
        val toResume = pausedBooks.value
        if (toResume.isEmpty()) return
        pausedBooks.value = emptySet()
        toResume.forEach { id ->
            val (plan, from) = activePlans[id] ?: savedPlans[id] ?: (AudioOfflinePlan.All to 0)
            start(id, wifiOnly, plan, from)
        }
    }

    suspend fun retryFailed(wifiOnly: Boolean) {
        val failed = runCatching { queue().first() }.getOrDefault(emptyList())
            .filter { it.progress.error != null }
            .map { it.bookId }
        failed.forEach { id ->
            val (plan, from) = activePlans[id] ?: savedPlans[id] ?: (AudioOfflinePlan.All to 0)
            start(id, wifiOnly, plan, from)
        }
    }

    /** The download of [bookId] while it is queued or running, then its last result (null when there is none). */
    fun progress(bookId: Long): Flow<AudioDownloadProgress?> = flow {
        // WorkManager is touched when collected, so building the flow works before it is initialised.
        emitAll(WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(workName(bookId)))
    }.map { infos ->
        infos.lastOrNull()?.let(::toProgress)
    }.catch { e -> if (e is IllegalStateException) emit(null) else throw e }

    /** Every audiobook download that is queued, running or failed, in the order WorkManager lists them. */
    fun queue(): Flow<List<AudioQueueEntry>> = flow {
        // WorkManager is touched when collected, so building the flow works before it is initialised.
        emitAll(WorkManager.getInstance(context).getWorkInfosByTagFlow(TAG))
    }.map { infos ->
        infos.filter { it.state != WorkInfo.State.CANCELLED && it.state != WorkInfo.State.SUCCEEDED }.mapNotNull { info ->
            val id = info.tags.firstNotNullOfOrNull { it.removePrefix(BOOK_TAG).takeIf { s -> s != it }?.toLongOrNull() }
            id?.let { AudioQueueEntry(it, toProgress(info)) }
        }
    }.catch { e -> if (e is IllegalStateException) emit(emptyList()) else throw e }

    private fun toProgress(info: WorkInfo) = AudioDownloadProgress(
        running = !info.state.isFinished,
        fraction = info.progress.getFloat(AudiobookDownloadWorker.KEY_PROGRESS, 0f),
        track = info.progress.getInt(AudiobookDownloadWorker.KEY_TRACK, 0),
        total = info.progress.getInt(AudiobookDownloadWorker.KEY_TOTAL, 0),
        error = if (info.state == WorkInfo.State.FAILED) info.outputData.getString(AudiobookDownloadWorker.KEY_ERROR) ?: "" else null,
        waiting = info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED,
    )

    companion object {
        private const val YOUTUBE_CHUNK = 10L * 1024 * 1024
        private const val REPORT_MS = 500L

        /** Free space below which a download is not started: a book must not fill the last megabytes of the device. */
        private const val MIN_FREE_BYTES = 20L * 1024 * 1024

        /** How many times a restart from byte 0 is accepted before the download is reported as broken. */
        private const val MAX_RESTARTS = 4

        private const val TAG = "audiobook_download"
        private const val BOOK_TAG = "audiobook_book:"
        private const val MAX_ESTIMATE_TRACKS = 10
        private val savedPlans = java.util.concurrent.ConcurrentHashMap<Long, Pair<AudioOfflinePlan, Int>>()

        /** Re-enqueues active/enqueued audiobook downloads with updated Wi-Fi-only constraints. */
        suspend fun rescheduleActive(context: Context, wifiOnly: Boolean) {
            val wm = WorkManager.getInstance(context)
            val infos = runCatching { wm.getWorkInfosByTagFlow(TAG).first() }.getOrDefault(emptyList())
            infos.filter { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.BLOCKED }
                .forEach { info ->
                    val bookId = info.tags.firstNotNullOfOrNull { it.removePrefix(BOOK_TAG).takeIf { s -> s != it }?.toLongOrNull() }
                        ?: return@forEach
                    val (plan, from) = savedPlans[bookId] ?: (AudioOfflinePlan.All to 0)
                    val request = OneTimeWorkRequestBuilder<AudiobookDownloadWorker>()
                        .setInputData(
                            workDataOf(
                                AudiobookDownloadWorker.KEY_BOOK to bookId,
                                AudiobookDownloadWorker.KEY_PLAN to Json.encodeToString(AudioOfflinePlan.serializer(), plan),
                                AudiobookDownloadWorker.KEY_FROM to from,
                            ),
                        )
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
                        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WORK_BACKOFF_MS, TimeUnit.MILLISECONDS)
                        .addTag(TAG)
                        .addTag(BOOK_TAG + bookId)
                        .build()
                    wm.enqueueUniqueWork(workName(bookId), ExistingWorkPolicy.REPLACE, request)
                }
        }
        private const val REQUEST_ATTEMPTS = 4
        private const val MAX_YOUTUBE_REFRESHES = 3
        private const val RETRY_BASE_MS = 2_000L
        private const val WORK_BACKOFF_MS = 30_000L

        /** Runs of the worker that retry transient errors before the download is reported as failed. */
        const val MAX_RUNS = 6

        fun workName(bookId: Long) = "audiobook_download_$bookId"

        internal fun attachDownload(latest: AudiobookManifest, identity: String, file: File): AudiobookManifest? {
            val index = latest.tracks.indexOfFirst { EpisodeIdentity.of(it) == identity }
            if (index < 0) return null
            return latest.copy(tracks = latest.tracks.toMutableList().also {
                it[index] = it[index].copy(file = "file://" + file.absolutePath)
            })
        }

        /** Stable filename stem derived from the episode's identity hash so index shifts never overwrite another episode. */
        internal fun episodeFileBase(track: AudioTrack): String {
            val digest = java.security.MessageDigest.getInstance("SHA-1")
                .digest(EpisodeIdentity.of(track).toByteArray(Charsets.UTF_8))
            return "ep_" + digest.take(8).joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
        }

        fun isRemote(uri: String) = uri.startsWith("http://") || uri.startsWith("https://") || AudiobookManifest.youtubeId(uri) != null

        /** The total size from `Content-Range: bytes 0-99/1234`. */
        internal fun totalOf(r: okhttp3.Response): Long? =
            r.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()?.takeIf { it >= 0 }

        /** The first byte position from `Content-Range: bytes 100-199/1234`. */
        internal fun contentRangeStart(value: String?): Long? =
            value?.trim()?.removePrefix("bytes")?.trim()?.substringBefore('-')?.trim()?.toLongOrNull()

        /** YouTube's representation id (`itag`) from a stream address. */
        internal fun itagOf(url: String): String? =
            url.substringAfter('?', "").substringBefore('#').split('&').firstOrNull { it.startsWith("itag=") }?.substringAfter('=')

        internal fun extension(mime: String?, uri: String): String {
            val fromUri = uri.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase()
            return when (mime?.substringBefore(';')?.trim()?.lowercase()) {
                "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
                "audio/webm" -> "webm"
                "video/mp4" -> "mp4"
                "audio/mpeg", "audio/mp3" -> "mp3"
                "audio/ogg" -> "ogg"
                "audio/opus" -> "opus"
                "audio/aac" -> "aac"
                "audio/flac" -> "flac"
                else -> fromUri.takeIf { it.length in 2..4 && it.all(Char::isLetterOrDigit) } ?: "audio"
            }
        }
    }
}

class AudiobookDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val books: BookRepository by inject()
    private val downloader: AudiobookDownloader by inject()

    override suspend fun doWork(): Result {
        val bookId = inputData.getLong(KEY_BOOK, -1)
        val book = books.getBook(bookId) ?: return Result.failure()
        val plan = inputData.getString(KEY_PLAN)?.let { text ->
            runCatching { Json.decodeFromString(AudioOfflinePlan.serializer(), text) }.getOrNull()
        } ?: AudioOfflinePlan.All
        val fromTrack = inputData.getInt(KEY_FROM, 0)
        val title = applicationContext.getString(R.string.notif_audio_downloading, book.title)
        try {
            setForeground(info(title, 0f))
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Timber.w(e, "Failed to set foreground notification for audiobook download")
        }
        var lastShown = 0L
        return runCatching {
            downloader.download(book, plan, fromTrack) { fraction, track, total ->
                setProgress(workDataOf(KEY_PROGRESS to fraction, KEY_TRACK to track, KEY_TOTAL to total))
                val now = System.currentTimeMillis()
                if (now - lastShown >= NOTIFY_MS) {
                    lastShown = now
                    try {
                        setForeground(info(title, fraction, applicationContext.getString(R.string.notif_audio_track, track + 1, total)))
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (e: Exception) {
                        Timber.w(e, "Failed to update foreground notification for audiobook download")
                    }
                }
            }
        }.fold(
            onSuccess = {
                Notifications.notify(
                    applicationContext, Notifications.ID_AUDIO_DOWNLOAD_DONE,
                    Notifications.builder(applicationContext, Notifications.DOWNLOADS)
                        .setContentTitle(applicationContext.getString(R.string.notif_audio_downloaded, book.title)).setAutoCancel(true),
                )
                Result.success()
            },
            onFailure = { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                // Network trouble (also a VPN switch) is retried later with WorkManager's backoff instead of failing the book.
                if (RetryPolicy.classify(e) == FailureKind.TRANSIENT && runAttemptCount + 1 < AudiobookDownloader.MAX_RUNS) return Result.retry()
                timber.log.Timber.w(e, "Audiobook download failed")
                Notifications.notify(
                    applicationContext, Notifications.ID_AUDIO_DOWNLOAD_DONE,
                    Notifications.builder(applicationContext, Notifications.DOWNLOADS)
                        .setContentTitle(applicationContext.getString(R.string.notif_audio_download_failed, book.title))
                        .setContentText(e.message).setAutoCancel(true),
                )
                Result.failure(workDataOf(KEY_ERROR to (e.message ?: e.javaClass.simpleName)))
            },
        )
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(applicationContext.getString(R.string.notif_downloading), 0f)

    private fun info(title: String, fraction: Float, text: String? = null) =
        Notifications.foreground(applicationContext, Notifications.ID_AUDIO_DOWNLOAD, Notifications.DOWNLOADS, title, fraction, text)

    companion object {
        const val KEY_BOOK = "book"
        const val KEY_PLAN = "plan"
        const val KEY_FROM = "from"
        const val KEY_PROGRESS = "progress"
        const val KEY_TRACK = "track"
        const val KEY_TOTAL = "total"
        const val KEY_ERROR = "error"
        private const val NOTIFY_MS = 1_000L
    }
}
