package app.yomu.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.TimeFormat
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.audio.AudiobookDownloader
import app.yomu.data.backup.BackupManager
import app.yomu.data.download.DownloadOverview
import app.yomu.data.download.DownloadRepository
import app.yomu.data.download.DownloadSummary
import app.yomu.data.repository.AnnotationRepositoryImpl
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.data.repository.ReadingHistoryRepository
import app.yomu.data.repository.WordRepositoryImpl
import app.yomu.data.tracking.TrackerManager
import app.yomu.domain.model.DownloadStatus
import app.yomu.domain.repository.StatsRepository
import app.yomu.domain.stats.StatsCalculator
import app.yomu.domain.stats.StatsPeriod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Kinds of milestones of the profile; [tiers] are the values to reach, in order. */
enum class MilestoneKind(val tiers: LongArray) {
    /** Hours of reading. */
    HOURS(longArrayOf(1, 10, 50, 100, 250, 500, 1000)),

    /** Days in a row (the best streak counts, so a milestone is never lost). */
    STREAK(longArrayOf(3, 7, 14, 30, 100, 365)),
    BOOKS(longArrayOf(1, 5, 10, 25, 50, 100)),
    PAGES(longArrayOf(100, 1_000, 5_000, 10_000, 50_000)),
    WORDS(longArrayOf(10, 50, 100, 500, 1_000, 5_000)),
    ;

    /** How many tiers [value] reached. */
    fun level(value: Long): Int = tiers.count { value >= it }

    /** The next value to reach, or null when every tier is done. */
    fun next(value: Long): Long? = tiers.firstOrNull { value < it }

    /** Progress from the last reached tier to the next one (1 when all are done). */
    fun progress(value: Long): Float {
        val next = next(value) ?: return 1f
        val prev = tiers.lastOrNull { value >= it } ?: 0L
        return ((value - prev).toFloat() / (next - prev).coerceAtLeast(1)).coerceIn(0f, 1f)
    }
}

data class Milestone(val kind: MilestoneKind, val value: Long) {
    val level: Int get() = kind.level(value)
    val next: Long? get() = kind.next(value)
    val progress: Float get() = kind.progress(value)
    val maxLevel: Int get() = kind.tiers.size
}

data class TopTitle(val title: String, val cover: String?, val ms: Long, val isBook: Boolean)

/** Live operational summary rendered by the Activity Bento overview. */
data class ActivityHubSummary(
    val downloadSummary: DownloadSummary = DownloadSummary(),
    val storageBytes: Long? = null,
    val annotationsCount: Int = 0,
    val signedInAccounts: List<TrackerAccount> = emptyList(),
    val trackedTitlesCount: Int = 0,
    val pendingTracksCount: Int = 0,
    val incognito: Boolean = false,
)

/** Lightweight badge counters for Activity section tabs so tick-level download progress never recomposes the root chrome. */
data class ActivityNavBadges(
    val downloads: Int = 0,
    val pendingTracks: Int = 0,
)

sealed interface ActivityHubEvent {
    data class TracksSynced(val left: Int) : ActivityHubEvent
}

/** Everything the profile shows: who reads (name, avatar) and what they have read so far, over all time. */
data class ProfileUi(
    val name: String,
    val avatar: String,
    val totalMs: Long,
    val sessions: Int,
    val pages: Int,
    val activeDays: Int,
    val streakDays: Int,
    val bestStreak: Int,
    val longestSessionMs: Long,
    val todayMs: Long,
    val week: List<Pair<LocalDate, Long>>,
    val goalMinutes: Int,
    val titlesCount: Int,
    val finishedBooks: Int,
    val wordsSaved: Int,
    val libraryBooks: Int,
    /** Day of the first reading session; null before the first one. */
    val since: LocalDate?,
    val topTitles: List<TopTitle>,
) {
    val milestones: List<Milestone>
        get() = listOf(
            Milestone(MilestoneKind.HOURS, totalMs / 3_600_000),
            Milestone(MilestoneKind.STREAK, bestStreak.toLong()),
            Milestone(MilestoneKind.BOOKS, finishedBooks.toLong()),
            Milestone(MilestoneKind.PAGES, pages.toLong()),
            Milestone(MilestoneKind.WORDS, wordsSaved.toLong()),
        )
}

/**
 * The profile tab (1.8.0): a summary of all reading, milestones and what can be shared (a statistics card, the
 * history as a table, a backup to move everything to another phone).
 */
class ProfileViewModel(
    private val stats: StatsRepository,
    private val history: ReadingHistoryRepository,
    private val settings: AppSettings,
    private val backup: BackupManager,
    words: WordRepositoryImpl,
    books: BookRepositoryImpl,
    annotations: AnnotationRepositoryImpl,
    private val downloads: DownloadRepository,
    downloadOverview: DownloadOverview,
    db: YomuDatabase,
    private val trackers: TrackerManager,
    private val audioDownloader: AudiobookDownloader,
) : ViewModel() {

    private val who = combine(settings.profileName.flow, settings.profileAvatar.flow) { n, a -> n to a }

    /** null while loading. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ProfileUi?> =
        combine(stats.observeSessions(), who, settings.dailyGoalMinutes.flow, words.observeCount(), books.observeCount()) { s, w, g, wc, bc ->
            Inputs(s, w.first, w.second, g, wc, bc)
        }.mapLatest { i ->
            val zone = ZoneId.systemDefault()
            // All-time summary over every session: on a background thread, it is the heaviest part of the tab.
            val now = System.currentTimeMillis()
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val summary = StatsCalculator.compute(i.sessions, StatsPeriod.ALL, now, zone)
            val top = summary.topTitles.take(3)
            val described = if (top.isEmpty()) emptyMap() else history.describe(top.map { it.key })
            ProfileUi(
                name = i.name.trim(),
                avatar = i.avatar.trim(),
                totalMs = summary.totalMs,
                sessions = summary.sessions,
                pages = summary.pages,
                activeDays = summary.activeDays,
                streakDays = summary.streakDays,
                bestStreak = summary.bestStreak,
                longestSessionMs = summary.longestSessionMs,
                todayMs = summary.todayMs,
                week = (6L downTo 0L).map { offset ->
                    val day = today.minusDays(offset)
                    day to (summary.heatmap[day] ?: 0L)
                },
                goalMinutes = i.goal,
                titlesCount = summary.titlesCount,
                finishedBooks = runCatching { history.finishedBooksSince(0) }.getOrDefault(0),
                wordsSaved = i.words,
                libraryBooks = i.books,
                since = i.sessions.minOfOrNull { it.startedAt }?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() },
                topTitles = top.mapNotNull { t ->
                    val d = described[t.key] ?: return@mapNotNull null
                    TopTitle(d.title, d.cover, t.ms, isBook = t.key.startsWith("b:"))
                },
            )
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private data class Inputs(
        val sessions: List<app.yomu.domain.model.ReadingSession>,
        val name: String,
        val avatar: String,
        val goal: Int,
        val words: Int,
        val books: Int,
    )

    private data class TrackSnapshot(
        val signedInAccounts: List<TrackerAccount> = emptyList(),
        val trackedTitlesCount: Int = 0,
        val pendingTracksCount: Int = 0,
    )

    private val storageBytes = MutableStateFlow<Long?>(null)
    private var lastStorageRefreshMs: Long = 0L
    private val _syncBusy = MutableStateFlow(false)
    val syncBusy: StateFlow<Boolean> = _syncBusy.asStateFlow()
    private val _hubEvents = Channel<ActivityHubEvent>(Channel.BUFFERED)
    val hubEvents: Flow<ActivityHubEvent> = _hubEvents.receiveAsFlow()

    private val trackSnapshot: Flow<TrackSnapshot> = combine(
        db.tracks().observeWithItems(),
        trackers.store.version,
    ) { rows, _ ->
        val signedInAccounts = trackers.trackers
            .filter { it.loggedIn() }
            .map { TrackerAccount(it.service, true, it.userName()) }
        val signedInIds = signedInAccounts.mapTo(HashSet()) { it.service.id }
        val trackedTitlesCount = rows
            .map { row -> row.isBook to (row.track.bookId ?: row.track.itemId ?: 0L) }
            .distinct()
            .size
        val pendingTracksCount = rows.count { it.track.pending && it.track.service in signedInIds }
        TrackSnapshot(signedInAccounts, trackedTitlesCount, pendingTracksCount)
    }.flowOn(Dispatchers.IO)

    val navBadges: StateFlow<ActivityNavBadges> = combine(downloadOverview.summary, trackSnapshot) { summary, trackSnap ->
        ActivityNavBadges(
            downloads = summary.remaining + summary.failed,
            pendingTracks = trackSnap.pendingTracksCount,
        )
    }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityNavBadges())

    val hubSummary: StateFlow<ActivityHubSummary> = combine(
        downloadOverview.summary,
        storageBytes,
        annotations.observeTotalCount(),
        trackSnapshot,
        settings.incognito.flow,
    ) { summary, storage, notesCount, trackSnap, incognito ->
        ActivityHubSummary(
            downloadSummary = summary,
            storageBytes = storage,
            annotationsCount = notesCount,
            signedInAccounts = trackSnap.signedInAccounts,
            trackedTitlesCount = trackSnap.trackedTitlesCount,
            pendingTracksCount = trackSnap.pendingTracksCount,
            incognito = incognito,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityHubSummary())

    init {
        refreshStorage()
    }

    fun refreshStorage(force: Boolean = false) = viewModelScope.launch(ScreenErrors) {
        val now = System.currentTimeMillis()
        if (!force && storageBytes.value != null && now - lastStorageRefreshMs < STORAGE_TTL_MS) return@launch
        val total = withContext(Dispatchers.IO) { runCatching { downloads.storageUsage().total }.getOrNull() }
        if (total != null) {
            storageBytes.value = total
            lastStorageRefreshMs = System.currentTimeMillis()
        }
    }

    fun toggleDownloadsPause() = viewModelScope.launch(ScreenErrors) {
        if (hubSummary.value.downloadSummary.active) {
            downloads.pauseAll()
            audioDownloader.pauseAll()
            return@launch
        }
        val wifiOnly = settings.downloadWifiOnly.get()
        val items = downloads.observe().first()
        val pausedIds = items.filter { it.status == DownloadStatus.PAUSED }.map { it.id }
        val pausedAudio = audioDownloader.pausedQueue.first()
        if (pausedIds.isNotEmpty() || pausedAudio.isNotEmpty()) {
            if (pausedIds.isNotEmpty()) downloads.resume(pausedIds)
            if (pausedAudio.isNotEmpty()) audioDownloader.resumePaused(wifiOnly)
        } else {
            if (items.any { it.status == DownloadStatus.FAILED }) downloads.retryFailed()
            audioDownloader.retryFailed(wifiOnly)
        }
    }

    fun pushPendingTracks() {
        if (_syncBusy.value) return
        _syncBusy.value = true
        viewModelScope.launch(ScreenErrors) {
            try {
                val left = withContext(Dispatchers.IO) { trackers.pushPending() }
                _hubEvents.send(ActivityHubEvent.TracksSynced(left))
            } finally {
                _syncBusy.value = false
            }
        }
    }

    fun setIncognito(enabled: Boolean) = viewModelScope.launch(ScreenErrors) {
        settings.incognito.set(enabled)
    }

    fun saveProfile(name: String, avatar: String) = viewModelScope.launch(ScreenErrors) {
        settings.profileName.set(name.trim().take(MAX_NAME))
        settings.profileAvatar.set(avatar.trim())
    }

    /**
     * The reading history as a table (one row per book or title and day) for a spreadsheet: written to [dir] and
     * returned for sharing.
     */
    suspend fun exportHistoryCsv(dir: File): File = withContext(Dispatchers.IO) {
        val items = history.observe().first()
        // The CSV keeps its original 24-hour column when the setting is SYSTEM; an explicit choice overrides it.
        val time = TimeFormat.clock(settings.timeFormat.get(), Locale.getDefault()) ?: DateTimeFormatter.ofPattern("HH:mm")
        val zone = ZoneId.systemDefault()
        val file = File(dir, "yomu_history_" + LocalDate.now() + ".csv")
        file.bufferedWriter().use { w ->
            // A BOM so Excel opens the UTF-8 titles (Cyrillic, Japanese) correctly.
            w.write("\uFEFF")
            w.write("date,time,type,title,details,source,minutes,pages,progress_percent,chapters\n")
            items.forEach { item ->
                val cells = listOf(
                    item.day.toString(),
                    time.format(Instant.ofEpochMilli(item.readAt).atZone(zone)),
                    if (item.bookId != null) "book" else "online",
                    item.title,
                    item.subtitle.orEmpty(),
                    item.sourceName.orEmpty(),
                    (item.durationMs / 60_000).toString(),
                    item.pages.toString(),
                    item.progress?.let { p -> (p * 100).toInt().toString() }.orEmpty(),
                    if (item.catalogItemId != null) item.chaptersRead.toString() else "",
                )
                w.write(cells.joinToString(",") { c -> csv(c) })
                w.write("\n")
            }
        }
        file
    }

    /** A backup without the book files (settings, library, history, statistics, words) to send to another device. */
    suspend fun createBackup(dir: File): File = withContext(Dispatchers.IO) {
        val file = File(dir, backup.suggestedName())
        try {
            file.outputStream().use { backup.create(it, includeFiles = false) }
        } catch (e: Throwable) {
            file.delete()
            throw e
        }
        file
    }

    companion object {
        const val MAX_NAME = 40
        private const val STORAGE_TTL_MS = 30_000L

        /** One CSV cell: quoted when it holds a comma, a quote or a line break; formulas are defused for spreadsheets. */
        internal fun csv(value: String): String {
            val safe = if (value.isNotEmpty() && value[0] in "=+-@" && value.toDoubleOrNull() == null) "'$value" else value
            return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
        }
    }
}
