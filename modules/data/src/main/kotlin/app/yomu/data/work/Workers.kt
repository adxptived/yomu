package app.yomu.data.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker.Result as WorkResult
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.yomu.core.common.AppError
import app.yomu.core.datastore.AppSettings
import app.yomu.data.R
import app.yomu.data.backup.BackupManager
import app.yomu.data.backup.SyncManager
import app.yomu.data.backup.SyncHttpException
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.download.DownloadRepository
import app.yomu.data.library.ImportService
import app.yomu.data.repository.WordRepositoryImpl
import app.yomu.domain.catalog.UpdatePolicy
import app.yomu.domain.catalog.UpdateRunReport
import app.yomu.domain.catalog.UpdateRunTitle
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber
import java.util.Calendar
import java.util.concurrent.TimeUnit

object Notifications {
    const val DOWNLOADS = "downloads"
    const val UPDATES = "updates"
    const val BACKUP = "backup"
    const val REMINDERS = "reminders"
    const val TASKS = "tasks"
    const val APP_UPDATE = "app_update"

    const val ID_DOWNLOAD = 1001
    const val ID_UPDATES = 1002
    const val ID_UPDATES_RESULT = 1003
    const val ID_BACKUP = 1004
    const val ID_REMINDER = 1005
    const val ID_TRANSLATION = 1006
    const val ID_SCAN = 1007
    const val ID_DOWNLOAD_DONE = 1008
    const val ID_SYNC = 1009
    const val ID_TEST = 1010
    const val ID_APP_UPDATE_PROGRESS = 1011
    const val ID_APP_UPDATE = 1012
    const val ID_AUDIO_DOWNLOAD = 1013
    const val ID_AUDIO_DOWNLOAD_DONE = 1014
    const val ID_AUDIO_SUBSCRIPTIONS = 1015

    /** Intent action of the notifications that open the download queue (handled by the app's main activity). */
    const val ACTION_OPEN_DOWNLOADS = "app.yomu.action.OPEN_DOWNLOADS"

    /** Activity opened by notifications; set by the app module. */
    @Volatile var launchIntentFactory: ((Context) -> android.content.Intent)? = null

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        listOf(
            DOWNLOADS to R.string.channel_downloads, UPDATES to R.string.channel_updates, BACKUP to R.string.channel_backup,
            REMINDERS to R.string.channel_reminders, TASKS to R.string.channel_tasks, APP_UPDATE to R.string.channel_app_update,
        ).forEach { (id, name) ->
            val importance = if (id == UPDATES || id == REMINDERS || id == APP_UPDATE) NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_LOW
            nm.createNotificationChannel(NotificationChannel(id, context.getString(name), importance))
        }
    }

    /** [open] is the intent action of the screen a tap opens (for example [ACTION_OPEN_DOWNLOADS]); the app's start screen by default. */
    fun builder(context: Context, channel: String, open: String? = null): NotificationCompat.Builder = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .apply {
            launchIntentFactory?.invoke(context)?.let {
                if (open != null) it.action = open
                setContentIntent(PendingIntent.getActivity(context, open?.hashCode() ?: 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
        }

    /** Settings → Notifications; kept current by the app (see [watch]). */
    @Volatile var prefs: NotificationPrefs = NotificationPrefs()

    @Volatile private var prefsLoaded = false

    @Volatile private var settingsRef: AppSettings? = null

    private suspend fun readPrefs(settings: AppSettings) = NotificationPrefs(
        settings.notifyDisabled.get().mapNotNull { n -> NotifyKind.entries.firstOrNull { it.name == n } }.toSet(),
        settings.quietHours.get(), settings.quietFrom.get(), settings.quietTo.get(),
        settings.notifyPrivacy.get(), settings.incognito.get(),
        optInEnabled = if (settings.notifyAudioEpisodes.get()) setOf(NotifyKind.PODCAST_EPISODES) else emptySet(),
    )

    /**
     * The current settings: a worker started with the process may post before [watch] delivered them; off the main
     * thread they are then read once, so its notification still follows the user's choices.
     */
    private fun currentPrefs(): NotificationPrefs {
        val s = settingsRef
        if (prefsLoaded || s == null || android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) return prefs
        return runCatching { kotlinx.coroutines.runBlocking { readPrefs(s) } }.getOrDefault(prefs)
    }

    /** Keeps [prefs] in step with the settings for as long as [scope] lives. */
    fun watch(scope: kotlinx.coroutines.CoroutineScope, settings: AppSettings) {
        settingsRef = settings
        scope.launch {
            kotlinx.coroutines.flow.combine(
                settings.notifyDisabled.flow, settings.quietHours.flow, settings.quietFrom.flow, settings.quietTo.flow,
                settings.notifyPrivacy.flow, settings.incognito.flow, settings.notifyAudioEpisodes.flow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val v = values as Array<Any?>
                NotificationPrefs(
                    (v[0] as Set<String>).mapNotNull { n -> NotifyKind.entries.firstOrNull { it.name == n } }.toSet(),
                    v[1] as Boolean, v[2] as Int, v[3] as Int, v[4] as Boolean, v[5] as Boolean,
                    optInEnabled = if (v[6] as Boolean) setOf(NotifyKind.PODCAST_EPISODES) else emptySet(),
                )
            }.collect { prefs = it; prefsLoaded = true }
        }
    }

    fun cancel(context: Context, id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }

    /** The kind of a notification posted on [channel] when the caller does not say. */
    private fun kindOf(channel: String?): NotifyKind = when (channel) {
        DOWNLOADS -> NotifyKind.DOWNLOADS
        UPDATES -> NotifyKind.NEW_CHAPTERS
        BACKUP -> NotifyKind.BACKUP
        REMINDERS -> NotifyKind.REMINDERS
        APP_UPDATE -> NotifyKind.APP_UPDATE
        else -> NotifyKind.TASKS
    }

    /**
     * Posts a notification unless its [kind] is switched off; every one is kept in the in-app list of recent
     * notifications. During quiet hours it arrives silently.
     */
    fun notify(context: Context, id: Int, builder: NotificationCompat.Builder, kind: NotifyKind? = null) {
        val p = currentPrefs()
        val quiet = p.isQuiet(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
        if (quiet) builder.setSilent(true)
        applyPrivacy(context, builder, p)
        val n = runCatching { builder.build() }.getOrNull() ?: return
        val k = kind ?: kindOf(n.channelId)
        val shown = p.allows(k)
        runCatching {
            val extras = n.extras
            val title = extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString().orEmpty()
            val text = (extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT) ?: extras.getCharSequence(NotificationCompat.EXTRA_TEXT))?.toString().orEmpty()
            if (title.isNotBlank()) NotificationLog.get(context).add(NotificationRecord(System.currentTimeMillis(), k.name, title, text, shown))
        }
        if (!shown) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        runCatching { NotificationManagerCompat.from(context).notify(id, n) }
    }

    private fun applyPrivacy(context: Context, builder: NotificationCompat.Builder, prefs: NotificationPrefs) {
        val redact = prefs.incognito || !DownloadActionReceiver.canControlDownloads()
        if (prefs.privacy || redact) builder.setVisibility(NotificationCompat.VISIBILITY_SECRET)
        if (redact) {
            val text = context.getString(R.string.notif_private_text)
            builder.setContentTitle(context.getString(R.string.notif_private_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        }
    }

    fun foreground(
        context: Context,
        id: Int,
        channel: String,
        title: String,
        progress: Float?,
        text: String? = null,
        open: String? = null,
        extra: NotificationCompat.Builder.() -> Unit = {},
    ): ForegroundInfo {
        val notice = builder(context, channel, open).setContentTitle(title).setOngoing(true).setOnlyAlertOnce(true)
            .apply { if (text != null) setContentText(text) }
            .apply { if (progress != null) setProgress(100, (progress * 100).toInt(), progress <= 0f) }
            .apply(extra)
        applyPrivacy(context, notice, currentPrefs())
        val n = notice.build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(id, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(id, n)
    }
}

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val downloads: DownloadRepository by inject()
    private val settings: AppSettings by inject()

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        // Follow-up runs appended while the previous run was finishing often find the queue already empty.
        if (!downloads.hasWork()) return Result.success()
        val title = ctx.getString(R.string.notif_downloading)
        // A new run replaces the result of the previous one ("finished", "paused: storage full").
        runCatching { androidx.core.app.NotificationManagerCompat.from(ctx).cancel(Notifications.ID_DOWNLOAD_DONE) }
        // Try to promote to a foreground service for long downloads; on Android 12+ background starts the system
        // may refuse foreground promotion, so fall back to running in the background instead of stalling the queue.
        var foregroundActive = runWorkerStep { setForeground(progressInfo(ctx, title, 0f)) }
            .onFailure { Timber.w(it, "Downloads cannot start foreground service; continuing in background") }
            .isSuccess
        var lastShown = 0L
        val outcome = downloads.runQueue { p ->
            val now = System.currentTimeMillis()
            if (now - lastShown < NOTIFY_MS && p.fraction < 1f) return@runQueue
            lastShown = now
            if (foregroundActive) {
                val head = if (p.remaining > 0) ctx.resources.getQuantityString(R.plurals.notif_downloads_left, p.remaining, p.remaining) else title
                if (runWorkerStep { setForeground(progressInfo(ctx, head, p.fraction, p.title)) }.isFailure) {
                    foregroundActive = false
                }
            }
        }
        if (outcome.outOfSpace) {
            Notifications.notify(
                ctx, Notifications.ID_DOWNLOAD_DONE,
                Notifications.builder(ctx, Notifications.DOWNLOADS, Notifications.ACTION_OPEN_DOWNLOADS)
                    .setContentTitle(ctx.getString(R.string.notif_downloads_no_space))
                    .setContentText(ctx.getString(R.string.notif_downloads_no_space_text)).setAutoCancel(true)
                    .addAction(DownloadActionReceiver.action(ctx, DownloadActionReceiver.ACTION_RESUME, R.string.notif_action_resume)),
            )
        } else if (outcome.retryAfterDelayMs != null && outcome.retryAfterDelayMs > 0L) {
            // Server requested a long Retry-After (> 2 min): stop the worker and schedule a delayed run.
            start(ctx, settings.downloadWifiOnly.get(), delayMs = outcome.retryAfterDelayMs)
        } else if (outcome.waitingForNetwork) {
            // Continue later: the follow-up run waits for the network (and a short delay against fast loops).
            start(ctx, settings.downloadWifiOnly.get(), delayMs = NETWORK_RETRY_MS)
            Notifications.notify(
                ctx, Notifications.ID_DOWNLOAD_DONE,
                Notifications.builder(ctx, Notifications.DOWNLOADS, Notifications.ACTION_OPEN_DOWNLOADS)
                    .setContentTitle(ctx.getString(R.string.notif_downloads_waiting_network)).setAutoCancel(true),
            )
        } else if (outcome.done + outcome.failed > 0) {
            val parts = buildList {
                if (outcome.done > 0) add(ctx.resources.getQuantityString(R.plurals.notif_downloads_done_text, outcome.done, outcome.done))
                if (outcome.failed > 0) add(ctx.resources.getQuantityString(R.plurals.notif_downloads_failed_text, outcome.failed, outcome.failed))
            }
            Notifications.notify(
                ctx, Notifications.ID_DOWNLOAD_DONE,
                Notifications.builder(ctx, Notifications.DOWNLOADS, Notifications.ACTION_OPEN_DOWNLOADS)
                    .setContentTitle(ctx.getString(R.string.notif_downloads_finished))
                    .setContentText(parts.joinToString(" · ")).setAutoCancel(true)
                    .apply {
                        if (outcome.failed > 0) addAction(DownloadActionReceiver.action(ctx, DownloadActionReceiver.ACTION_RETRY, R.string.notif_action_retry))
                    },
            )
        }
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = progressInfo(applicationContext, applicationContext.getString(R.string.notif_downloading), 0f)

    /** Ongoing notification of the queue: a tap opens the queue, "Pause" pauses everything that is waiting or running. */
    private fun progressInfo(ctx: Context, title: String, fraction: Float, text: String? = null): ForegroundInfo = Notifications.foreground(
        ctx, Notifications.ID_DOWNLOAD, Notifications.DOWNLOADS, title, fraction, text, open = Notifications.ACTION_OPEN_DOWNLOADS,
    ) { addAction(DownloadActionReceiver.action(ctx, DownloadActionReceiver.ACTION_PAUSE, R.string.notif_action_pause)) }

    companion object {
        const val NAME = "downloads"
        private const val NOTIFY_MS = 700L
        private const val NETWORK_RETRY_MS = 30_000L

        /**
         * Starts the queue. A run that is already active gets a follow-up run appended (APPEND_OR_REPLACE): tasks added
         * while it is finishing are never left waiting. [delayMs] postpones the run (not expedited then).
         */
        fun start(context: Context, wifiOnly: Boolean, delayMs: Long = 0) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
                .apply {
                    if (delayMs > 0) setInitialDelay(delayMs, TimeUnit.MILLISECONDS) else setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                }
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        /** Replaces any pending/running download work with updated Wi-Fi-only constraints immediately. */
        fun reschedule(context: Context, wifiOnly: Boolean) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}

class LibraryScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val importer: ImportService by inject()
    private val settings: AppSettings by inject()
    private val books: app.yomu.data.repository.BookRepositoryImpl by inject()
    private val covers: app.yomu.data.library.CoverStore by inject()
    private val scans: app.yomu.data.library.ScanReportStore by inject()

    override suspend fun doWork(): Result {
        val results = runWorkerStep {
            settings.scanFolders.get().map { folder ->
                importer.scanFolder(Uri.parse(folder)).result
            }
        }.onFailure { Timber.w(it, "Library scan failed") }.getOrElse { return Result.retry() }
        runWorkerStep { scans.record(app.yomu.domain.library.ScanReport(System.currentTimeMillis(), results)) }
            .onFailure { Timber.w(it, "Scan report failed") }
        // Pictures of removed books (or of an import that never finished) stay in filesDir until someone collects
        // them; use lightweight id/cover projection instead of loading every full BookEntity.
        runWorkerStep { covers.pruneOrphans(books.allIdsAndCovers().mapNotNull { it.second }) }
            .onFailure { Timber.w(it, "Cover cleanup failed") }
        runWorkerStep { books.rawDb().catalog().pruneUnused() }
            .onFailure { Timber.w(it, "Unused catalog prune failed") }
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        Notifications.foreground(applicationContext, Notifications.ID_SCAN, Notifications.TASKS, applicationContext.getString(R.string.notif_scanning), null)

    companion object {
        const val NAME = "library_scan"
        fun runNow(context: Context) = WorkManager.getInstance(context)
            .enqueueUniqueWork("${NAME}_now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<LibraryScanWorker>().build())
    }
}

/**
 * Refreshes every enabled podcast/audio feed (S03). One failing feed does not stop the rest; the position of a
 * downloaded episode is untouched by a refresh, because episodes are matched by their feed identity.
 */
class AudioSubscriptionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val subscriptions: app.yomu.data.audio.AudioSubscriptionRepository by inject()

    override suspend fun doWork(): Result {
        val results = runWorkerStep { subscriptions.refreshAll() }.onFailure { Timber.w(it, "Refreshing subscriptions failed") }
        val map = results.getOrNull().orEmpty()
        map.forEach { (id, result) -> Timber.i("Subscription $id: $result") }
        val updated = map.mapNotNull { (id, result) ->
            val added = (result as? app.yomu.data.audio.RefreshResult.Updated)?.added ?: 0
            if (added > 0) id to added else null
        }
        val totalAdded = updated.sumOf { it.second }
        if (totalAdded > 0) {
            val ctx = applicationContext
            val names = updated.mapNotNull { (id, _) -> subscriptions.get(id)?.title }.distinct()
            val summary = when {
                names.isEmpty() -> ctx.resources.getQuantityString(R.plurals.notif_podcast_episodes_only, totalAdded, totalAdded)
                names.size == 1 -> ctx.resources.getQuantityString(R.plurals.notif_podcast_episodes_text, totalAdded, totalAdded, names.first())
                else -> ctx.resources.getQuantityString(R.plurals.notif_podcast_episodes_text, totalAdded, totalAdded, names.take(3).joinToString(", "))
            }
            Notifications.notify(
                ctx,
                Notifications.ID_AUDIO_SUBSCRIPTIONS,
                Notifications.builder(ctx, Notifications.UPDATES)
                    .setContentTitle(ctx.getString(R.string.notif_podcast_episodes))
                    .setContentText(summary)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
                    .setAutoCancel(true),
                kind = NotifyKind.PODCAST_EPISODES,
            )
        }
        return Result.success()
    }

    companion object {
        const val NAME = "audio_subscriptions"

        fun runNow(context: Context) = WorkManager.getInstance(context)
            .enqueueUniqueWork(
                "${NAME}_now",
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<AudioSubscriptionWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build(),
            )
    }
}

class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val catalog: CatalogRepository by inject()
    private val downloads: DownloadRepository by inject()
    private val runs: UpdateRunStore by inject()

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val startedAt = System.currentTimeMillis()
        val incrementalUpdated = java.util.Collections.synchronizedList(mutableListOf<app.yomu.data.catalog.TitleUpdate>())
        fun postUpdatesNotification(
            updates: List<app.yomu.data.catalog.TitleUpdate>,
            queuedCount: Int,
            failedCount: Int,
        ) {
            if (updates.isEmpty()) return
            val total = updates.sumOf { it.newChapterIds.size }
            val lines = updates.map { u -> ctx.resources.getQuantityString(R.plurals.notif_new_chapters_text, u.newChapterIds.size, u.newChapterIds.size, u.title) } +
                listOfNotNull(
                    queuedCount.takeIf { it > 0 }?.let { ctx.resources.getQuantityString(R.plurals.notif_auto_download, it, it) },
                    failedCount.takeIf { it > 0 }?.let { ctx.resources.getQuantityString(R.plurals.notif_updates_failed, it, it) },
                )
            val text = lines.joinToString("\n")
            Notifications.notify(
                ctx, Notifications.ID_UPDATES_RESULT,
                Notifications.builder(ctx, Notifications.UPDATES).setContentTitle(ctx.getString(R.string.notif_new_chapters) + " ($total)")
                    .setContentText(lines.first()).setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true),
            )
        }
        // The manual "check now" bypasses the interval, the prediction and the restrictions — not a broken source.
        val result = runWorkerStep {
            catalog.checkUpdates(
                force = inputData.getBoolean(KEY_FORCE, false),
                onTitleUpdated = { titleUpdate ->
                    incrementalUpdated += titleUpdate
                    val snapshot = synchronized(incrementalUpdated) { incrementalUpdated.toList() }
                    postUpdatesNotification(snapshot, queuedCount = 0, failedCount = 0)
                },
            )
        }
            .onFailure { Timber.w(it, "Catalog update check failed") }
            .getOrElse { return if (runAttemptCount >= 3) Result.failure() else Result.retry() }
        val queued = if (inputData.getBoolean(KEY_AUTO_DOWNLOAD, true)) {
            runWorkerStep { downloads.autoDownloadNew(result) }.onFailure { Timber.w(it, "Auto download failed") }.getOrDefault(0)
        } else {
            0
        }
        // The result is persisted before the notification: a later screen must not depend on the notification surviving.
        runWorkerStep {
            runs.record(
                UpdateRunReport(
                    startedAt = startedAt,
                    finishedAt = System.currentTimeMillis(),
                    checked = result.checked,
                    skipped = result.skipped,
                    newChapters = result.newChapters,
                    failed = result.failed.size,
                    queuedDownloads = queued,
                    titles = result.updated.map { UpdateRunTitle(it.title, it.newChapterIds.size) } +
                        result.failed.map { (title, _) -> UpdateRunTitle(title, failed = true) } +
                        result.skippedTitles.map { (title, reason) -> UpdateRunTitle(title, skip = reason.name) },
                ),
            )
        }.onFailure { Timber.w(it, "Recording the update run failed") }
        if (result.updated.isNotEmpty()) {
            postUpdatesNotification(result.updated, queuedCount = queued, failedCount = result.failed.size)
        }
        result.failed.forEach { (title, e) -> Timber.i("Update check of $title failed: ${e.message}") }
        return Result.success()
    }

    companion object {
        const val NAME = "catalog_updates"
        const val KEY_FORCE = "force"
        const val KEY_AUTO_DOWNLOAD = "auto_download"

        fun runNow(context: Context, wifiOnly: Boolean = false, autoDownload: Boolean = true) = WorkManager.getInstance(context)
            .enqueueUniqueWork(
                "${NAME}_now", ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<UpdateWorker>()
                    .setInputData(workDataOf(KEY_FORCE to true, KEY_AUTO_DOWNLOAD to autoDownload))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
                    .build(),
            )
    }
}

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val backup: BackupManager by inject()

    override suspend fun doWork(): Result = try {
        backup.autoBackup()
        Result.success()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: SecurityException) {
        handleFailure(e, nonRetryable = true)
    } catch (e: Exception) {
        val nonRetryable = e.message?.contains("ENOSPC", ignoreCase = true) == true ||
            e.message?.contains("No space left", ignoreCase = true) == true
        handleFailure(e, nonRetryable = nonRetryable)
    }

    private fun handleFailure(e: Exception, nonRetryable: Boolean): Result {
        Timber.e(e, "Auto backup failed")
        val safeText = applicationContext.getString(R.string.notif_backup_failed)
        Notifications.notify(
            applicationContext,
            Notifications.ID_BACKUP,
            Notifications.builder(applicationContext, Notifications.BACKUP)
                .setContentTitle(safeText),
        )
        // A full disk or a revoked folder permission does not fix itself by retrying every few hours forever.
        return if (nonRetryable || runAttemptCount >= MAX_ATTEMPTS) Result.failure() else Result.retry()
    }

    companion object {
        const val NAME = "auto_backup"
        private const val MAX_ATTEMPTS = 5
    }
}

/** Why a background sync stopped, in terms a notification can name without the exception's text. */
internal enum class SyncFailure { NETWORK, PERMISSION, AUTH, SPACE, SERVER, UNKNOWN }

/** [code] is the HTTP status when the sync server answered; it carries no address and no credentials. */
internal data class SyncFailureInfo(val reason: SyncFailure, val code: Int? = null)

internal suspend fun runSyncAttempt(
    attempt: Int,
    sync: suspend () -> Unit,
    reportFailure: (SyncFailureInfo) -> Unit,
): WorkResult = try {
    sync()
    WorkResult.success()
} catch (cancelled: kotlinx.coroutines.CancellationException) {
    throw cancelled
} catch (denied: SecurityException) {
    currentCoroutineContext().ensureActive()
    Timber.w(denied, "Sync permission denied")
    reportFailure(SyncFailureInfo(SyncFailure.PERMISSION))
    WorkResult.failure()
} catch (error: SyncHttpException) {
    val requiresUserAction = error.status in 400..499 && error.status !in setOf(408, 425, 429) || error.status == 507
    finishFailedSyncAttempt(error, requiresUserAction || attempt >= 3, reportFailure)
} catch (error: Exception) {
    finishFailedSyncAttempt(error, attempt >= 3, reportFailure)
}

/** The reason a failed attempt is reported with: the notification and the settings screen never repeat a message. */
internal fun syncFailureOf(error: Throwable): SyncFailureInfo = when {
    error is SyncHttpException -> when (error.status) {
        401, 403 -> SyncFailureInfo(SyncFailure.AUTH, error.status)
        507 -> SyncFailureInfo(SyncFailure.SPACE, error.status)
        else -> SyncFailureInfo(SyncFailure.SERVER, error.status)
    }
    error is SecurityException -> SyncFailureInfo(SyncFailure.PERMISSION)
    else -> when (val app = AppError.from(error)) {
        is AppError.NoNetwork, is AppError.DnsFailure, is AppError.ConnectionBlocked, is AppError.SslError, is AppError.Timeout -> SyncFailureInfo(SyncFailure.NETWORK)
        is AppError.NoPermission -> SyncFailureInfo(SyncFailure.PERMISSION)
        is AppError.Http -> when (app.code) {
            401, 403 -> SyncFailureInfo(SyncFailure.AUTH, app.code)
            507 -> SyncFailureInfo(SyncFailure.SPACE, app.code)
            else -> SyncFailureInfo(SyncFailure.SERVER, app.code)
        }
        is AppError.NoSpace -> SyncFailureInfo(SyncFailure.SPACE)
        else -> SyncFailureInfo(SyncFailure.UNKNOWN)
    }
}

/** Localized, secret-free explanation of [info] for the notification and the settings screen. */
internal fun syncFailureText(context: Context, info: SyncFailureInfo): String = when (info.reason) {
    SyncFailure.NETWORK -> context.getString(R.string.notif_sync_failed_network)
    SyncFailure.PERMISSION -> context.getString(R.string.notif_sync_failed_permission)
    SyncFailure.AUTH -> context.getString(R.string.notif_sync_failed_auth)
    SyncFailure.SPACE -> context.getString(R.string.notif_sync_failed_space)
    SyncFailure.SERVER -> info.code?.let { context.getString(R.string.notif_sync_failed_server, it) }
        ?: context.getString(R.string.notif_sync_failed_unknown)
    SyncFailure.UNKNOWN -> context.getString(R.string.notif_sync_failed_unknown)
}

private suspend fun finishFailedSyncAttempt(
    error: Exception,
    finalAttempt: Boolean,
    reportFailure: (SyncFailureInfo) -> Unit,
): WorkResult {
    currentCoroutineContext().ensureActive()
    Timber.w(error, "Sync failed")
    return if (finalAttempt) {
        reportFailure(syncFailureOf(error))
        WorkResult.failure()
    } else {
        WorkResult.retry()
    }
}

internal suspend inline fun <T> runWorkerStep(block: () -> T): kotlin.Result<T> = try {
    kotlin.Result.success(block())
} catch (cancelled: kotlinx.coroutines.CancellationException) {
    throw cancelled
} catch (error: Exception) {
    currentCoroutineContext().ensureActive()
    kotlin.Result.failure(error)
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val sync: SyncManager by inject()

    override suspend fun doWork(): Result {
        if (!sync.isConfigured()) return Result.success()
        return runSyncAttempt(runAttemptCount, { sync.syncNow() }) { failure ->
            val ctx = applicationContext
            Notifications.notify(
                ctx, Notifications.ID_SYNC,
                Notifications.builder(ctx, Notifications.TASKS)
                    .setContentTitle(ctx.getString(R.string.notif_sync_failed))
                    .setContentText(syncFailureText(ctx, failure))
                    .setAutoCancel(true),
                NotifyKind.SYNC,
            )
        }
    }

    companion object {
        const val NAME = "sync"

        /** A sync right now (the button in the settings): replaces a waiting one. */
        fun runNow(context: Context) = WorkManager.getInstance(context).enqueueUniqueWork("${NAME}_now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<SyncWorker>().build())

        /** An automatic sync (app start, app left): one at a time, with a network when the target is a server. */
        fun runSoon(context: Context, needsNetwork: Boolean, wifiOnly: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(syncNetwork(needsNetwork, wifiOnly)).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("${NAME}_auto", ExistingWorkPolicy.KEEP, request)
        }
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val words: WordRepositoryImpl by inject()

    override suspend fun doWork(): Result {
        val due = words.observeDueCount(System.currentTimeMillis()).first()
        if (due > 0) {
            val ctx = applicationContext
            Notifications.notify(
                ctx, Notifications.ID_REMINDER,
                Notifications.builder(ctx, Notifications.REMINDERS).setContentTitle(ctx.getString(R.string.notif_review_title))
                    .setContentText(ctx.resources.getQuantityString(R.plurals.notif_review_text, due, due)).setAutoCancel(true),
            )
        }
        return Result.success()
    }

    companion object {
        const val NAME = "srs_reminder"
    }
}

/**
 * Daily background maintenance: clears stale temporary files (>24h), orphan covers, orphan converted EPUBs
 * (grace period 1h), and trims translation_cache / lookup_history. Independent of `autoScan`.
 */
class StorageMaintenanceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val books: app.yomu.data.repository.BookRepositoryImpl by inject()
    private val covers: app.yomu.data.library.CoverStore by inject()
    private val db: app.yomu.core.database.YomuDatabase by inject()

    override suspend fun doWork(): Result {
        val now = System.currentTimeMillis()
        val staleTempCutoff = now - STALE_TEMP_MS
        val convertedGraceCutoff = now - CONVERTED_GRACE_MS

        runWorkerStep {
            val cacheDir = applicationContext.cacheDir
            listOf("rar", "audiozip", "share", "book-sync").forEach { name ->
                val dir = java.io.File(cacheDir, name)
                if (dir.isDirectory && dir.lastModified() < staleTempCutoff) dir.deleteRecursively()
            }
            cacheDir.listFiles()?.forEach { f ->
                if (f.lastModified() >= staleTempCutoff) return@forEach
                if (f.name.startsWith("dict_import_") ||
                    (f.isFile && f.name.startsWith("bundled-") && f.name.endsWith(".tmp")) ||
                    (f.isFile && f.name.startsWith("ext-") && f.name.endsWith(".tmp"))
                ) {
                    f.deleteRecursively()
                }
            }
        }.onFailure { Timber.w(it, "Temp cache cleanup failed") }

        val bookRows = runWorkerStep { books.allIdsAndCovers() }.getOrNull()
        if (bookRows != null) {
            val liveIds = bookRows.mapTo(HashSet(bookRows.size)) { it.first }
            runWorkerStep { covers.pruneOrphans(bookRows.mapNotNull { it.second }) }
                .onFailure { Timber.w(it, "Cover orphan cleanup failed") }
            runWorkerStep {
                val convertedRoot = java.io.File(applicationContext.filesDir, "converted")
                if (convertedRoot.isDirectory) {
                    // Legacy converted/*.epub
                    convertedRoot.listFiles()?.forEach { f ->
                        if (f.isFile && f.name.endsWith(".epub", ignoreCase = true) && f.lastModified() < convertedGraceCutoff) {
                            f.delete()
                        }
                    }
                    // v2/<bookId>.epub orphans with 1h grace period for in-flight non-atomic writes
                    val v2 = java.io.File(convertedRoot, "v2")
                    if (v2.isDirectory) {
                        v2.listFiles()?.forEach { f ->
                            if (!f.isFile || !f.name.endsWith(".epub", ignoreCase = true)) return@forEach
                            if (f.lastModified() >= convertedGraceCutoff) return@forEach
                            val id = f.nameWithoutExtension.toLongOrNull()
                            if (id == null || id !in liveIds) f.delete()
                        }
                    }
                }
            }.onFailure { Timber.w(it, "Converted orphan cleanup failed") }
        }

        runWorkerStep {
            db.translationCache().trim(now - TRANSLATION_MAX_AGE_MS)
            db.translationCache().trimTo(TRANSLATION_MAX_ENTRIES)
        }.onFailure { Timber.w(it, "Translation cache trim failed") }

        runWorkerStep {
            db.dictionaries().trimHistory(LOOKUP_HISTORY_MAX_ENTRIES)
        }.onFailure { Timber.w(it, "Lookup history trim failed") }

        return Result.success()
    }

    companion object {
        const val NAME = "storage_maintenance"
        private const val STALE_TEMP_MS = 24L * 60 * 60 * 1000
        private const val CONVERTED_GRACE_MS = 60L * 60 * 1000
        private const val TRANSLATION_MAX_AGE_MS = 90L * 24 * 60 * 60 * 1000
        private const val TRANSLATION_MAX_ENTRIES = 5_000
        private const val LOOKUP_HISTORY_MAX_ENTRIES = 1_000
    }
}

/** Schedules all periodic background work according to the current settings. */
class WorkScheduler(private val context: Context, private val settings: AppSettings, private val catalog: CatalogRepository) {
    private val wm get() = WorkManager.getInstance(context)

    suspend fun scheduleAll(updateExisting: Boolean = true) {
        val policy = if (updateExisting) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP
        scheduleScan(policy)
        scheduleUpdates(policy)
        scheduleSubscriptions(policy)
        scheduleBackup(policy)
        scheduleReminder(policy)
        scheduleSync(policy)
        scheduleMaintenance(policy)
    }

    fun scheduleMaintenance(policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE) {
        val request = PeriodicWorkRequestBuilder<StorageMaintenanceWorker>(24, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(StorageMaintenanceWorker.NAME, policy, request)
    }

    /**
     * Feeds are checked once a day while the device has a connection; the worker skips a feed that answers 304.
     * Skips scheduling (and cancels any existing periodic run) when there are no enabled subscriptions.
     * Call again after adding the first subscription, enabling one, or restoring a backup.
     */
    suspend fun scheduleSubscriptions(policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE) {
        val subscriptions = runCatching {
            org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<app.yomu.data.audio.AudioSubscriptionRepository>()
        }.getOrNull()
        val hasEnabled = if (subscriptions != null) {
            runWorkerStep { subscriptions.observe().first().any { it.enabled } }.getOrDefault(false)
        } else {
            false
        }
        if (!hasEnabled) {
            wm.cancelUniqueWork(AudioSubscriptionWorker.NAME)
            return
        }
        val network = if (settings.updateWifiOnly.get()) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = PeriodicWorkRequestBuilder<AudioSubscriptionWorker>(24, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(AudioSubscriptionWorker.NAME, policy, request)
    }

    suspend fun scheduleScan(policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE) {
        if (!settings.autoScan.get() || settings.scanFolders.get().isEmpty()) {
            wm.cancelUniqueWork(LibraryScanWorker.NAME)
            return
        }
        val hours = settings.autoScanHours.get().coerceAtLeast(1).toLong()
        val request = PeriodicWorkRequestBuilder<LibraryScanWorker>(hours, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(LibraryScanWorker.NAME, policy, request)
    }

    suspend fun scheduleUpdates(policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE) {
        val hours = settings.updateIntervalHours.get()
        if (hours <= 0) {
            wm.cancelUniqueWork(UpdateWorker.NAME)
            return
        }
        // One periodic worker serves every title, so its window must fit the shortest title interval as well as the
        // app-wide one; the policy still skips titles whose own interval is longer.
        val shortest = runWorkerStep { catalog.shortestUpdateIntervalHours() }.getOrNull()
        val window = UpdatePolicy.schedulerIntervalHours(hours, listOfNotNull(shortest))
        val network = if (settings.updateWifiOnly.get()) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(window.toLong(), TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(UpdateWorker.NAME, policy, request)
    }

    suspend fun scheduleBackup(policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE) {
        val hours = settings.autoBackupHours.get()
        if (hours <= 0 || settings.backupFolder.get().isBlank()) {
            wm.cancelUniqueWork(BackupWorker.NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<BackupWorker>(hours.toLong(), TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(BackupWorker.NAME, policy, request)
    }

    /**
     * After the user changed the sync target or "Only over Wi-Fi": a waiting automatic sync keeps the network constraint
     * it was queued with, so it is dropped (the next app start or exit queues a new one) and the periodic one updated.
     */
    suspend fun rescheduleSyncAfterChange() {
        wm.cancelUniqueWork("${SyncWorker.NAME}_auto")
        scheduleSync()
    }

    suspend fun scheduleSync(policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE) {
        val network = SyncManager.needsNetwork(settings.syncBackend.get())
        val configured = SyncManager.isConfigured(settings)
        val hours = settings.syncIntervalHours.get()
        if (!settings.syncEnabled.get() || !configured || hours <= 0) {
            wm.cancelUniqueWork(SyncWorker.NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<SyncWorker>(hours.coerceAtLeast(1).toLong(), TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(syncNetwork(network, settings.syncWifiOnly.get()))
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .build()
        wm.enqueueUniquePeriodicWork(SyncWorker.NAME, policy, request)
    }

    suspend fun scheduleReminder(policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE) {
        if (!settings.reminderEnabled.get()) {
            wm.cancelUniqueWork(ReminderWorker.NAME)
            return
        }
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, settings.reminderHour.get())
            set(Calendar.MINUTE, settings.reminderMinute.get())
            set(Calendar.SECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setNextScheduleTimeOverride(next.timeInMillis)
            .build()
        wm.enqueueUniquePeriodicWork(ReminderWorker.NAME, policy, request)
    }
}

/** Network a background sync waits for: none for a shared folder, Wi-Fi (unmetered) when the user asked for it. */
internal fun syncNetwork(needsNetwork: Boolean, wifiOnly: Boolean): NetworkType = when {
    !needsNetwork -> NetworkType.NOT_REQUIRED
    wifiOnly -> NetworkType.UNMETERED
    else -> NetworkType.CONNECTED
}
