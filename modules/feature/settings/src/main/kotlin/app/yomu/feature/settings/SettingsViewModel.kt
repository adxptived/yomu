package app.yomu.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.AppScope
import app.yomu.core.common.AppError
import app.yomu.core.common.Files
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.runCatchingApp
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.Pref
import app.yomu.data.backup.BackupManager
import app.yomu.data.backup.BackupOptions
import app.yomu.data.backup.BackupPreview
import app.yomu.data.backup.KotatsuExportResult
import app.yomu.data.backup.MihonImporter
import app.yomu.data.backup.RestoreControl
import app.yomu.data.backup.RestorePhase
import app.yomu.data.backup.RestoreResult
import app.yomu.data.backup.SyncManager
import app.yomu.data.backup.SyncProblemInfo
import app.yomu.data.download.DownloadRepository
import app.yomu.data.download.StorageUsage
import app.yomu.data.source.ExtensionManager
import app.yomu.data.tracking.TrackSyncWorker
import app.yomu.data.tracking.TrackerManager
import app.yomu.data.work.LibraryScanWorker
import app.yomu.data.work.Notifications
import app.yomu.data.work.NotifyKind
import app.yomu.data.work.WorkScheduler
import app.yomu.domain.backup.KotatsuBackupReport
import app.yomu.domain.sync.SyncCategory
import app.yomu.domain.sync.SyncFailure
import app.yomu.domain.sync.SyncStatusSummary
import app.yomu.domain.sync.SyncStep
import app.yomu.domain.sync.SyncWizard
import app.yomu.domain.sync.SyncWizardState
import app.yomu.domain.sync.classifySyncFailure
import app.yomu.domain.tracking.TrackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SelectedBackup(val uri: Uri, val displayName: String?, val manifest: BackupPreview, val availableBytes: Long?)

sealed interface SettingsEvent {
    data class Message(val res: Int, val args: List<Any> = emptyList()) : SettingsEvent
    data class Failure(val error: Throwable) : SettingsEvent

    /** A restore finished; the app should restart to reload everything. */
    data class Restored(val result: RestoreResult) : SettingsEvent
}

enum class SettingsAction { SYNC_NOW, CHECK_SYNC, PUSH_TRACKING, PUSH_RATINGS, CREATE_BACKUP }

class SettingsViewModel(
    private val context: Context,
    val settings: AppSettings,
    private val backup: BackupManager,
    private val sync: SyncManager,
    private val scheduler: WorkScheduler,
    private val downloads: DownloadRepository,
    /** App updates (About, the card on the settings root); one instance for the app. */
    val updates: AppUpdates,
    private val mihon: MihonImporter,
    /** Accounts of MyAnimeList, AniList and Shikimori (Settings → Tracking). */
    val trackers: TrackerManager,
    private val extensions: ExtensionManager,
    /** Library shelves, for the pickers that exclude one from updates. */
    private val tabs: app.yomu.data.library.LibraryTabs,
    /** Last library scan: a folder that is temporarily unavailable is reported instead of looking like "nothing new". */
    private val scans: app.yomu.data.library.ScanReportStore,
    /** The shared cookie jar: "clear site data" acts on it and the preview reads it. */
    private val clients: app.yomu.core.network.NetworkClients,
    private val appScope: AppScope = AppScope(),
    private val integrityChecker: app.yomu.data.library.LibraryIntegrityChecker? = null,
    private val trashStore: app.yomu.data.backup.TrashStore? = null,
    private val database: app.yomu.core.database.YomuDatabase? = null,
) : ViewModel() {
    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()
    val busy = MutableStateFlow(false)
    val activeAction = MutableStateFlow<SettingsAction?>(null)
    val completedAction = MutableStateFlow<SettingsAction?>(null)

    private fun markCompleted(action: SettingsAction) {
        completedAction.value = action
        viewModelScope.launch {
            kotlinx.coroutines.delay(1800L)
            if (completedAction.value == action) completedAction.value = null
        }
    }
    val usage: StateFlow<StorageUsage?> = downloads.storageUsageState
    val fonts = app.yomu.core.common.BookFonts.list
    val logs = MutableStateFlow<List<File>>(emptyList())
    val shelves = MutableStateFlow<List<app.yomu.domain.model.BookCollection>>(emptyList())

    /** The last library scan, shown in the library section. */
    val lastScan = MutableStateFlow<app.yomu.domain.library.ScanReport?>(null)

    val integrityReport = MutableStateFlow<app.yomu.data.library.LibraryIntegrityChecker.Report?>(null)
    val trashItems: StateFlow<List<app.yomu.data.backup.TrashItem>> =
        trashStore?.items ?: MutableStateFlow(emptyList())

    fun checkLibraryIntegrity() = viewModelScope.launch(ScreenErrors) {
        val checker = integrityChecker ?: return@launch
        busy.value = true
        try {
            integrityReport.value = withContext(Dispatchers.IO) { checker.audit() }
        } catch (e: Throwable) {
            _events.send(SettingsEvent.Failure(e))
        } finally {
            busy.value = false
        }
    }

    fun dismissIntegrityReport() {
        integrityReport.value = null
    }

    fun restoreTrashItem(id: String) = viewModelScope.launch(ScreenErrors) {
        val store = trashStore ?: return@launch
        val db = database ?: return@launch
        val ok = store.restore(id, db)
        _events.send(SettingsEvent.Message(if (ok) app.yomu.core.ui.R.string.trash_restored else app.yomu.core.ui.R.string.trash_restore_failed))
    }

    fun removeTrashItem(id: String) {
        trashStore?.remove(id)
    }

    fun clearTrash() {
        trashStore?.clear()
    }

    fun loadLastScan() = viewModelScope.launch(ScreenErrors) {
        lastScan.value = runCatching { scans.last.first() }.getOrNull()
    }

    private val retentionDialog = RetentionDialog({ downloads.retentionPreview() }) { downloads.applyRetention(it) }
    val retentionPreview = retentionDialog.preview

    fun loadRetentionPreview() = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { retentionDialog.load() }.onFailure { _events.send(SettingsEvent.Failure(it)) }
    }

    fun applyRetention() = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { retentionDialog.applyPlan() }
            .onSuccess { deleted ->
                if (deleted != null) _events.send(SettingsEvent.Message(R.string.set_retention_deleted, listOf(deleted)))
            }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
    }

    fun dismissRetentionPreview() = retentionDialog.dismiss()

    /** Reconciles downloaded-chapter paths with the files on disk; shared files are re-attached, missing ones marked. */
    fun repairDownloads() = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { downloads.repairIndex() }
            .onSuccess { report ->
                _events.send(
                    SettingsEvent.Message(
                        R.string.set_repair_done,
                        listOf(report.restored, report.missing, report.orphans),
                    ),
                )
            }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
    }

    /**
     * Clears cookies for [scope]. The scope is shown before the action and the same one is applied here: one site
     * keeps every other sign-in, "everything" also clears WebView form data and the stored sessions. A failure is
     * reported as a failure — the screen no longer claims success after an exception.
     */
    fun clearSiteData(scope: app.yomu.core.network.ClearScope, host: String?) = viewModelScope.launch(ScreenErrors) {
        val jar = clients.cookieJar
        when (scope) {
            app.yomu.core.network.ClearScope.HOST -> {
                val target = host?.trim()?.takeIf { it.isNotBlank() } ?: return@launch
                val result = runCatching { jar.clearHost(target) }
                result.onSuccess { r ->
                    _events.send(
                        if (r.found) SettingsEvent.Message(R.string.set_clear_site_one_done, listOf(r.host))
                        else SettingsEvent.Message(R.string.set_clear_site_one_empty, listOf(r.host)),
                    )
                }.onFailure { _events.send(SettingsEvent.Failure(it)) }
            }
            app.yomu.core.network.ClearScope.ALL -> {
                val failures = mutableListOf<Throwable>()
                runCatching { jar.clearAll() }.onFailure(failures::add)
                runCatching { android.webkit.WebStorage.getInstance().deleteAllData() }.onFailure(failures::add)
                runCatching { android.webkit.WebViewDatabase.getInstance(context).clearFormData() }.onFailure(failures::add)
                if (failures.isNotEmpty()) _events.send(SettingsEvent.Failure(failures.first()))
                else _events.send(SettingsEvent.Message(R.string.set_clear_site_done))
            }
        }
    }

    /** Loads the shelves for the excluded-shelf picker; a missing list means the dialog shows an empty state. */
    fun loadShelves() = viewModelScope.launch(ScreenErrors) {
        shelves.value = runCatching { tabs.observe().first() }.getOrDefault(emptyList())
    }

    /**
     * Saves a setting. A secret whose encryption failed reports the reason and leaves the previous value: the
     * `after` step (for example turning the app lock on) must not run when its PIN hash was not stored.
     */
    fun <T> set(pref: Pref<*, T>, value: T, after: (suspend () -> Unit)? = null) = viewModelScope.launch(ScreenErrors) {
        try {
            pref.set(value)
            after?.invoke()
        } catch (e: AppError.SecretStorage) {
            _events.send(SettingsEvent.Failure(e))
        }
    }

    fun <T> update(pref: Pref<*, T>, transform: (T) -> T) = viewModelScope.launch(ScreenErrors) { pref.update(transform) }

    fun setDataSaverMode(mode: String) = viewModelScope.launch(ScreenErrors) { settings.setDataSaverMode(mode) }
    fun applyDataSaverPreset(preset: String) = viewModelScope.launch(ScreenErrors) { settings.applyDataSaverPreset(preset) }
    fun setDataSaverCovers(policy: String) = viewModelScope.launch(ScreenErrors) { settings.setDataSaverCovers(policy) }
    fun setDataSaverPreload(policy: String) = viewModelScope.launch(ScreenErrors) { settings.setDataSaverPreload(policy) }
    fun setDataSaverLowQuality(enabled: Boolean) = viewModelScope.launch(ScreenErrors) { settings.setDataSaverLowQuality(enabled) }
    fun setDataSaverPauseBackground(enabled: Boolean) = viewModelScope.launch(ScreenErrors) { settings.setDataSaverPauseBackground(enabled) }

    fun rescheduleScan() = viewModelScope.launch(ScreenErrors) { scheduler.scheduleScan() }
    fun rescheduleUpdates() = viewModelScope.launch(ScreenErrors) {
        scheduler.scheduleUpdates()
        scheduler.scheduleSubscriptions()
    }
    fun rescheduleDownloads() = viewModelScope.launch(ScreenErrors) {
        val wifiOnly = settings.downloadWifiOnly.get()
        if (downloads.activeCount() > 0) app.yomu.data.work.DownloadWorker.reschedule(context, wifiOnly)
        app.yomu.data.audio.AudiobookDownloader.rescheduleActive(context, wifiOnly)
    }
    fun rescheduleBackup() = viewModelScope.launch(ScreenErrors) { scheduler.scheduleBackup() }
    fun rescheduleSync() = viewModelScope.launch(ScreenErrors) { scheduler.rescheduleSyncAfterChange() }
    fun rescheduleReminder() = viewModelScope.launch(ScreenErrors) { scheduler.scheduleReminder() }

    private fun persist(uri: Uri, write: Boolean) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or (if (write) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
    }

    // Library folders

    fun addScanFolder(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        persist(uri, write = false)
        settings.scanFolders.update { it + uri.toString() }
        scheduler.scheduleScan()
        LibraryScanWorker.runNow(context)
        _events.send(SettingsEvent.Message(R.string.set_scan_started))
    }

    fun removeScanFolder(uri: String) = viewModelScope.launch(ScreenErrors) {
        settings.scanFolders.update { it - uri }
        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    fun scanNow() {
        LibraryScanWorker.runNow(context)
        _events.trySend(SettingsEvent.Message(R.string.set_scan_started))
    }

    // Backup & sync

    fun suggestedBackupName(): String = backup.suggestedName()

    fun createBackup(uri: Uri, includeFiles: Boolean) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        activeAction.value = SettingsAction.CREATE_BACKUP
        try {
            appScope.detached {
                backup.createTo(uri, includeFiles)
                settings.lastBackupAt.set(System.currentTimeMillis())
            }
            markCompleted(SettingsAction.CREATE_BACKUP)
            _events.send(SettingsEvent.Message(R.string.set_backup_done))
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: app.yomu.data.backup.BackupManager.FilesLimitExceeded) {
            _events.send(SettingsEvent.Message(if (includeFiles) R.string.set_backup_omit_files else R.string.set_backup_over_limit))
        } catch (e: Exception) {
            _events.send(SettingsEvent.Failure(app.yomu.core.common.AppError.from(e)))
        } finally {
            activeAction.value = null
            busy.value = false
        }
    }

    /** The manifest of the archive the user picked, shown before anything is written. */
    val backupPreview = MutableStateFlow<SelectedBackup?>(null)
    private val activeRestore = MutableStateFlow<RestoreControl?>(null)
    val restoreControl = activeRestore.asStateFlow()

    fun previewBackup(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp {
            appScope.detached {
                withContext(Dispatchers.IO) {
                    val manifest = backup.preview(uri)
                    val availableBytes = runCatching { android.os.StatFs(context.filesDir.path).availableBytes }.getOrNull()
                    SelectedBackup(uri, Files.displayName(context, uri), manifest, availableBytes)
                }
            }
        }.onSuccess { p ->
            backupPreview.value = p
        }.onFailure { _events.send(SettingsEvent.Failure(it)) }
        busy.value = false
    }

    /** Restores the archive whose manifest was just shown. */
    fun confirmRestore(options: BackupOptions = BackupOptions()) {
        if (options.categories.isEmpty()) return
        val selected = backupPreview.value ?: return
        if (backupPreview.compareAndSet(selected, null)) restoreBackup(selected.uri, options, selected.manifest.fingerprint)
    }

    fun dismissBackupPreview() {
        backupPreview.value = null
    }

    fun restoreBackup(uri: Uri, options: BackupOptions = BackupOptions(), fingerprint: String? = null) = viewModelScope.launch(ScreenErrors) {
        val control = RestoreControl()
        if (!activeRestore.compareAndSet(null, control)) return@launch
        try {
            runCatchingApp {
                appScope.detached {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { backup.restore(it, options, fingerprint, control) }
                            ?: error("Cannot read the file")
                    }
                }
            }.onSuccess { r ->
                runCatching { scheduler.scheduleSubscriptions() }
                _events.send(SettingsEvent.Restored(r))
            }.onFailure {
                if (control.phase.value != RestorePhase.CANCELLING) _events.send(SettingsEvent.Failure(it))
            }
        } finally {
            activeRestore.value = null
        }
    }

    fun setBackupFolder(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        persist(uri, write = true)
        val previous = settings.backupFolder.get()
        val next = uri.toString()
        settings.backupFolder.set(next)
        if (previous != next) {
            settings.lastAutoBackupAt.set(0L)
            settings.lastAutoBackupError.set("")
        }
        scheduler.scheduleBackup()
    }

    fun retryRestoreFollowUp(result: RestoreResult) = viewModelScope.launch(ScreenErrors) {
        if (!result.canRetry || !busy.compareAndSet(false, true)) return@launch
        try {
            val updated = backup.retryRestoreFollowUp(result)
            _events.send(SettingsEvent.Restored(updated))
        } finally {
            busy.value = false
        }
    }

    fun backupNowToFolder() = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp { appScope.detached { backup.autoBackup() } }
            .onSuccess { _events.send(SettingsEvent.Message(R.string.set_backup_done)) }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        busy.value = false
    }

    fun setSyncFolder(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        persist(uri, write = true)
        settings.syncFolder.set(uri.toString())
        scheduler.scheduleSync()
    }

    fun syncNow() = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        activeAction.value = SettingsAction.SYNC_NOW
        runCatchingApp { appScope.detached { sync.syncNow() } }
            .onSuccess { n ->
                markCompleted(SettingsAction.SYNC_NOW)
                _events.send(SettingsEvent.Message(R.string.set_sync_done, listOf(n)))
            }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        activeAction.value = null
        busy.value = false
    }

    // B03: sync setup wizard. The transitions are pure (SyncWizard); this ViewModel only wires them to settings,
    // a connection probe and the scheduler. Nothing is enabled until PREVIEW is confirmed and Finish is tapped.

    /** Null while the wizard is closed. Kept in the ViewModel so rotation does not restart the setup. */
    val syncWizard = MutableStateFlow<SyncWizardState?>(null)

    /** Opens at BACKEND even for a configured device: every step stays reachable and reviewable. */
    fun openSyncWizard() = viewModelScope.launch(ScreenErrors) {
        val backend = settings.syncBackend.get()
        val categories = buildSet {
            if (settings.syncProgress.get()) add(SyncCategory.PROGRESS)
            if (settings.syncCatalog.get()) add(SyncCategory.CATALOG)
            if (settings.syncAnnotations.get()) add(SyncCategory.ANNOTATIONS)
            if (settings.syncBookmarks.get()) add(SyncCategory.BOOKMARKS)
            if (settings.syncWords.get()) add(SyncCategory.WORDS)
            if (settings.syncBookFiles.get()) add(SyncCategory.FILES)
            if (settings.syncGlossary.get()) add(SyncCategory.GLOSSARY)
        }
        syncWizard.value = SyncWizard.start(configured = false).copy(
            backend = backend,
            categories = categories.ifEmpty { SyncCategory.entries.toSet() },
            scheduleHours = settings.syncIntervalHours.get(),
        )
    }

    fun closeSyncWizard() {
        syncWizard.value = null
    }

    fun wizardSetBackend(backend: String) {
        viewModelScope.launch(ScreenErrors) {
            settings.syncBackend.set(backend)
            syncWizard.value?.let { syncWizard.value = SyncWizard.withBackend(it, backend) }
            scheduler.rescheduleSyncAfterChange()
        }
    }

    fun wizardInputReady(ready: Boolean) {
        syncWizard.value?.let { syncWizard.value = SyncWizard.withInput(it, ready) }
    }

    fun wizardToggleCategory(category: SyncCategory) {
        syncWizard.value?.let { syncWizard.value = SyncWizard.toggleCategory(it, category) }
    }

    fun wizardSchedule(hours: Int) {
        syncWizard.value?.let { syncWizard.value = SyncWizard.withSchedule(it, hours) }
    }

    fun wizardConfirmPreview(confirmed: Boolean) {
        syncWizard.value?.let { syncWizard.value = it.copy(previewConfirmed = confirmed) }
    }

    fun wizardFail(failure: SyncFailure?) {
        syncWizard.value?.let { syncWizard.value = SyncWizard.failure(it, failure) }
    }

    fun wizardAdvance() {
        syncWizard.value?.let { syncWizard.value = SyncWizard.advance(it) }
    }

    fun wizardBack() {
        syncWizard.value?.let { syncWizard.value = SyncWizard.back(it) }
    }

    /** Runs the real connection check at the PROBE step and records a classified failure on the wizard. */
    fun probeSyncWizard() = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp { appScope.detached { sync.check() } }
            .onSuccess { syncWizard.value?.let { syncWizard.value = SyncWizard.withProbe(it, true) } }
            .onFailure { e ->
                syncWizard.value?.let { state ->
                    val kind = classifySyncFailure(e.message)
                    syncWizard.value = SyncWizard.failure(SyncWizard.withProbe(state, false), kind)
                }
            }
        busy.value = false
    }

    /** Publishes the reviewed settings only after the preview was confirmed, then verifies the connection once. */
    fun wizardFinish() = viewModelScope.launch(ScreenErrors) {
        val state = syncWizard.value ?: return@launch
        if (state.step != SyncStep.READY || !state.previewConfirmed) return@launch
        settings.syncIntervalHours.set(state.scheduleHours)
        settings.syncProgress.set(SyncCategory.PROGRESS in state.categories)
        settings.syncCatalog.set(SyncCategory.CATALOG in state.categories)
        settings.syncAnnotations.set(SyncCategory.ANNOTATIONS in state.categories)
        settings.syncBookmarks.set(SyncCategory.BOOKMARKS in state.categories)
        settings.syncWords.set(SyncCategory.WORDS in state.categories)
        settings.syncBookFiles.set(SyncCategory.FILES in state.categories)
        settings.syncGlossary.set(SyncCategory.GLOSSARY in state.categories)
        settings.syncEnabled.set(true)
        syncWizard.value = null
        scheduler.rescheduleSyncAfterChange()
        _events.send(SettingsEvent.Message(R.string.set_sync_check_ok))
    }

    fun createGitHubRepository(name: String) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp { appScope.detached { sync.createGitHubRepository(name).also { scheduler.scheduleSync() } } }
            .onSuccess { full -> _events.send(SettingsEvent.Message(R.string.set_github_created, listOf(full))) }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        busy.value = false
    }

    /** Posts a sample notification through the same rules as the real ones (kinds, quiet hours, the recent list). */
    fun testNotification() {
        Notifications.notify(
            context, Notifications.ID_TEST,
            Notifications.builder(context, Notifications.TASKS).setContentTitle(context.getString(R.string.set_notify_test_title))
                .setContentText(context.getString(R.string.set_notify_test_text)).setAutoCancel(true),
            NotifyKind.TASKS,
        )
    }

    fun checkSync() = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        activeAction.value = SettingsAction.CHECK_SYNC
        runCatchingApp { appScope.detached { sync.check() } }
            .onSuccess {
                markCompleted(SettingsAction.CHECK_SYNC)
                _events.send(SettingsEvent.Message(R.string.set_sync_check_ok))
            }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        activeAction.value = null
        busy.value = false
    }

    // Sync conflicts (the problems of the last failed sync)

    val syncProblems = MutableStateFlow<List<SyncProblemInfo>>(emptyList())

    /** B03: one status line for the sync screen: last success, conflicts, or the error that stopped it. */
    val syncSummary: StateFlow<SyncStatusSummary> =
        combine(settings.lastSyncAt.flow, settings.lastSyncError.flow, syncProblems) { at, error, problems ->
            SyncStatusSummary(lastSuccessAt = at, error = error.takeIf { it.isNotBlank() }, conflicts = problems.size)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, SyncStatusSummary())

    fun loadSyncProblems() = viewModelScope.launch(ScreenErrors) { syncProblems.value = sync.problems() }

    fun dismissSyncProblem(id: String) = viewModelScope.launch(ScreenErrors) {
        sync.dismissProblem(id)
        loadSyncProblems()
    }

    fun clearSyncProblems() = viewModelScope.launch(ScreenErrors) {
        sync.clearProblems()
        loadSyncProblems()
    }

    /** "Keep my version": the changed local file becomes the book's new version and syncs. */
    fun adoptChangedBook(bookId: Long) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp { appScope.detached { sync.adoptChangedBook(bookId) } }
            .onSuccess { _events.send(SettingsEvent.Message(R.string.set_sync_done, listOf(it))) }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        loadSyncProblems()
        busy.value = false
    }

    /** "Take the other device's version": the local file is replaced by the adopted remote version. */
    fun takeRemoteBookVersion(bookId: Long) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp { appScope.detached { sync.takeRemoteBookVersion(bookId) } }
            .onSuccess { result ->
                _events.send(
                    SettingsEvent.Message(
                        if (result.privateCopy) R.string.set_sync_version_private else R.string.set_sync_done,
                        listOf(result.merged),
                    ),
                )
            }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        loadSyncProblems()
        busy.value = false
    }

    /** Migrates a legacy image folder onto a stable identity so file sync can include it. */
    fun migrateLegacyFolder(folderId: Long) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp { appScope.detached { sync.migrateLegacyFolder(folderId) } }
            .onSuccess { _events.send(SettingsEvent.Message(R.string.set_sync_done, listOf(it))) }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        loadSyncProblems()
        busy.value = false
    }

    /** "Publish my version" of a folder whose page changes stopped the sync. */
    fun publishFolderVersion(folderId: Long) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp { appScope.detached { sync.publishFolderVersion(folderId) } }
            .onSuccess { _events.send(SettingsEvent.Message(R.string.set_sync_done, listOf(it))) }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        loadSyncProblems()
        busy.value = false
    }

    /** "Accept the other version" of a folder whose page changes stopped the sync. */
    fun acceptFolderVersion(folderId: Long) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp { appScope.detached { sync.acceptFolderVersion(folderId) } }
            .onSuccess { _events.send(SettingsEvent.Message(R.string.set_sync_done, listOf(it))) }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        loadSyncProblems()
        busy.value = false
    }

    // Mihon / Tachiyomi

    /** Result of the last import, shown in a dialog until closed. */
    val mihonResult = MutableStateFlow<MihonImporter.Result?>(null)

    fun importMihon(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp {
            appScope.detached { withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { mihon.import(it) } ?: error("Cannot read the file") } }
        }.onSuccess { mihonResult.value = it }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        busy.value = false
    }

    fun addStores(urls: List<String>) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        var added = 0
        var failure: Throwable? = null
        urls.forEach { u -> runCatchingApp { extensions.addStore(u) }.onSuccess { added++ }.onFailure { failure = it } }
        val error = failure
        if (added == 0 && error != null) _events.send(SettingsEvent.Failure(error))
        else _events.send(SettingsEvent.Message(R.string.set_mihon_stores_added, listOf(added)))
        busy.value = false
    }

    fun checkLibraryUpdates() {
        viewModelScope.launch(ScreenErrors) {
            val wifiOnly = settings.updateWifiOnly.get()
            app.yomu.data.work.UpdateWorker.runNow(context, wifiOnly = wifiOnly, autoDownload = false)
            _events.trySend(SettingsEvent.Message(R.string.set_mihon_updating))
        }
    }

    // Kotatsu import / export

    val kotatsuResult = MutableStateFlow<KotatsuBackupReport?>(null)
    val kotatsuExportResult = MutableStateFlow<KotatsuExportResult?>(null)

    fun importKotatsu(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp {
            appScope.detached {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { backup.importKotatsuAndApply(it) }
                        ?: error("Cannot read the file")
                }
            }
        }.onSuccess { kotatsuResult.value = it }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        busy.value = false
    }

    fun exportKotatsu(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp {
            appScope.detached {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { backup.exportKotatsuLibrary(it) }
                        ?: error("Cannot write the file")
                }
            }
        }.onSuccess { kotatsuExportResult.value = it }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        busy.value = false
    }

    // Tracking

    fun trackerPasswordLogin(service: TrackService, username: String, password: String) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        try {
            runCatchingApp { trackers.loginWithPassword(service, username, password) }
                .onSuccess { TrackSyncWorker.schedule(context, restart = true); _events.send(SettingsEvent.Message(R.string.set_track_login_done)) }
                .onFailure { _events.send(SettingsEvent.Failure(it)) }
        } finally { busy.value = false }
    }

    fun trackerLogout(service: TrackService) = viewModelScope.launch(ScreenErrors) { trackers.logout(service) }

    fun startTrackerAuth(service: TrackService, open: (String) -> Unit) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { withContext(Dispatchers.IO) { trackers.tracker(service).startAuth() } }
            .onSuccess(open)
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
    }

    fun setTrackerClient(service: TrackService, id: String, secret: String?, onSaved: () -> Unit = {}) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { withContext(Dispatchers.IO) { trackers.store.setClient(service, id, secret) } }
            .onSuccess { onSaved() }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
    }

    fun pushTracking() = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        activeAction.value = SettingsAction.PUSH_TRACKING
        runCatchingApp { trackers.pushPending() }
            .onSuccess { left ->
                markCompleted(SettingsAction.PUSH_TRACKING)
                _events.send(SettingsEvent.Message(if (left == 0) R.string.set_track_pushed else R.string.set_track_push_left, listOf(left)))
            }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        activeAction.value = null
        busy.value = false
    }

    fun rescheduleExtensionUpdates() = viewModelScope.launch(ScreenErrors) {
        app.yomu.data.work.ExtensionAutoUpdateWorker.schedule(
            context,
            enabled = settings.autoUpdateExtensions.get(),
            wifiOnly = settings.autoUpdateExtensionsWifiOnly.get(),
        )
    }

    val bulkLinkProgress = MutableStateFlow<app.yomu.data.tracking.BulkLinkProgress?>(null)
    val bulkLinkReport = MutableStateFlow<app.yomu.data.tracking.BulkLinkReport?>(null)

    fun dismissBulkLinkReport() {
        bulkLinkReport.value = null
    }

    fun showMessage(resId: Int, args: List<Any> = emptyList()) {
        viewModelScope.launch(ScreenErrors) {
            _events.send(SettingsEvent.Message(resId, args))
        }
    }

    fun bulkLinkTracker(
        service: TrackService,
        scope: app.yomu.data.tracking.BulkLinkScope = app.yomu.data.tracking.BulkLinkScope.FAVORITES,
    ) = viewModelScope.launch(ScreenErrors) {
        if (busy.value) return@launch
        busy.value = true
        bulkLinkReport.value = null
        bulkLinkProgress.value = app.yomu.data.tracking.BulkLinkProgress(0, 0, "", 0, 0)
        try {
            runCatchingApp {
                trackers.bulkLink(service, scope) { progress ->
                    bulkLinkProgress.value = progress
                }
            }
                .onSuccess { report ->
                    bulkLinkReport.value = report
                    _events.send(SettingsEvent.Message(R.string.set_track_bulk_link_done, listOf(report.linked, report.skipped)))
                }
                .onFailure { _events.send(SettingsEvent.Failure(it)) }
        } finally {
            bulkLinkProgress.value = null
            busy.value = false
        }
    }

    fun pushLocalRatings(overwriteExisting: Boolean = false) = viewModelScope.launch(ScreenErrors) {
        if (busy.value) return@launch
        busy.value = true
        activeAction.value = SettingsAction.PUSH_RATINGS
        try {
            runCatchingApp { trackers.pushLocalRatings(overwriteExisting) }
                .onSuccess { count ->
                    markCompleted(SettingsAction.PUSH_RATINGS)
                    _events.send(
                        if (count > 0) SettingsEvent.Message(R.string.set_track_push_ratings_done, listOf(count))
                        else SettingsEvent.Message(R.string.set_track_push_ratings_none),
                    )
                }
                .onFailure { _events.send(SettingsEvent.Failure(it)) }
        } finally {
            activeAction.value = null
            busy.value = false
        }
    }

    fun bulkUnlinkTracker(service: TrackService, removeRemote: Boolean) = viewModelScope.launch(ScreenErrors) {
        busy.value = true
        runCatchingApp { trackers.bulkUnlink(service, removeRemote) }
            .onSuccess { count ->
                _events.send(SettingsEvent.Message(R.string.set_track_bulk_unlink_done, listOf(count)))
            }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
        busy.value = false
    }

    fun resetAll() = viewModelScope.launch(ScreenErrors) {
        settings.resetAll()
        _events.send(SettingsEvent.Message(R.string.set_reset_done))
    }

    // Storage

    fun refreshUsage(force: Boolean = false) = viewModelScope.launch(ScreenErrors) {
        downloads.cachedStorageUsage(force = force)
    }

    fun clearCache() = clearCacheCategory(
        readBytes = { it.cache },
        clear = downloads::clearCache,
    )

    fun clearImageCache() = clearCacheCategory(
        readBytes = { it.imageCache },
        clear = downloads::clearImageCache,
    )

    fun clearAudioCache() = clearCacheCategory(
        readBytes = { it.audioCache },
        clear = downloads::clearAudioCache,
    )

    fun clearNetworkCache() = clearCacheCategory(
        readBytes = { it.networkCache },
        clear = downloads::clearNetworkCache,
    )

    fun clearTempCache() = clearCacheCategory(
        readBytes = { it.tempCache },
        clear = downloads::clearTempCache,
    )

    private fun clearCacheCategory(
        readBytes: (StorageUsage) -> Long,
        clear: () -> Unit,
    ) = viewModelScope.launch(ScreenErrors) {
        val before = usage.value?.let(readBytes) ?: 0L
        withContext(Dispatchers.IO) { clear() }
        val after = downloads.cachedStorageUsage(force = true)
        val freed = (before - readBytes(after)).coerceAtLeast(0L)
        _events.send(
            if (freed > 0L) {
                SettingsEvent.Message(R.string.set_cache_cleared_freed, listOf(app.yomu.core.common.Files.humanSize(freed)))
            } else {
                SettingsEvent.Message(R.string.set_cache_cleared)
            },
        )
    }

    fun clearConverted() = viewModelScope.launch(ScreenErrors) {
        val files = withContext(Dispatchers.IO) { downloads.clearConverted() }
        downloads.cachedStorageUsage(force = true)
        _events.send(SettingsEvent.Message(R.string.set_converted_cleared, listOf(files)))
    }

    fun clearDownloadedChapters() = viewModelScope.launch(ScreenErrors) {
        val chapters = withContext(Dispatchers.IO) { downloads.clearDownloadedChapters() }
        downloads.cachedStorageUsage(force = true)
        _events.send(SettingsEvent.Message(R.string.set_chapters_cleared, listOf(chapters)))
    }

    // Fonts

    fun loadFonts() = viewModelScope.launch(ScreenErrors) { app.yomu.core.common.BookFonts.refresh(context) }

    fun importFont(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp {
            app.yomu.core.common.BookFonts.import(context, uri)
        }.onSuccess { _events.send(SettingsEvent.Message(R.string.set_font_added)) }
            .onFailure { _events.send(SettingsEvent.Failure(it)) }
    }

    fun deleteFont(file: File) = viewModelScope.launch(ScreenErrors) {
        app.yomu.core.common.BookFonts.remove(context, file.name)
        if (settings.textSettings.get().fontFamily == file.name) settings.textSettings.update { it.copy(fontFamily = "serif") }
    }

    // Error log

    fun loadLogs() { logs.value = app.yomu.core.common.ErrorLog.entries() }

    fun clearLogs() {
        app.yomu.core.common.ErrorLog.clear()
        loadLogs()
    }

    suspend fun readLog(file: File): String = withContext(Dispatchers.IO) {
        runCatching {
            val maxChars = 200_000
            file.bufferedReader().use { reader ->
                val out = StringBuilder(minOf(file.length().toInt().coerceAtLeast(0), maxChars))
                val buf = CharArray(8192)
                while (out.length < maxChars) {
                    val toRead = minOf(buf.size, maxChars - out.length)
                    val n = reader.read(buf, 0, toRead)
                    if (n < 0) break
                    out.append(buf, 0, n)
                }
                out.toString()
            }
        }.getOrDefault("")
    }
}
