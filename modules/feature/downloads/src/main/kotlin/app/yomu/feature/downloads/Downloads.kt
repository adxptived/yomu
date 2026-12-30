package app.yomu.feature.downloads

import app.yomu.core.ui.components.PlayPauseMorphIcon
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.RefreshSpinIcon
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.Files
import app.yomu.core.common.ScreenErrors
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.stateIn
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.SwipeAction
import app.yomu.core.ui.components.SwipeActionsBox
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.audio.AudiobookDownloader
import app.yomu.data.download.AudioDownload
import app.yomu.data.download.ChapterCbzExport
import app.yomu.data.download.DownloadOverview
import app.yomu.data.download.DownloadRepository
import app.yomu.data.download.DownloadSummary
import app.yomu.data.download.NetworkWait
import app.yomu.data.download.StorageUsage
import app.yomu.data.download.TaskProgress
import app.yomu.domain.model.DownloadItem
import app.yomu.domain.model.DownloadKind
import app.yomu.domain.model.DownloadStatus
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** One-off notifications of the downloads screen (the undo action of a cancellation, the result of an export). */
sealed interface DownloadsEvent {
    data class Cancelled(val ids: List<Long>) : DownloadsEvent
    data class Exported(val pages: Int) : DownloadsEvent
    data class ExportFailed(val error: Throwable) : DownloadsEvent
}

class DownloadsViewModel(
    private val context: Context,
    private val repo: DownloadRepository,
    private val settings: AppSettings,
    overview: DownloadOverview,
    private val audioDownloader: AudiobookDownloader,
) : ViewModel() {
    private val titles = QueueTitles(repo::entryTitles)
    private var lastUsageRefreshMs = 0L
    private var usageJob: kotlinx.coroutines.Job? = null

    /** Titles of the catalog entries in the queue, by entry id ("" when the entry is gone). */
    val entryTitles: StateFlow<Map<Long, String>> = titles.state
    private val historyLimit = MutableStateFlow(50)
    fun moreHistory() = historyLimit.update { it + 50 }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val sections: StateFlow<DownloadSections?> = historyLimit.flatMapLatest { limit ->
        repo.observeQueue(limit + 1).map { list ->
            titles.load(list)
            val sections = DownloadSections.of(list)
            if (sections.finished.size <= limit) sections
            else sections.copy(finished = sections.finished.take(limit), moreHistory = true)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val summary: StateFlow<DownloadSummary> = overview.summary.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadSummary())
    val usage: StateFlow<StorageUsage?> = repo.storageUsageState
    val maxRetries: StateFlow<Int> = settings.downloadRetries.stateIn(viewModelScope)
    val networkWait: StateFlow<NetworkWait> = overview.networkWait.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NetworkWait.NONE)
    val audio: StateFlow<List<AudioDownload>> = overview.audioQueue.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _events = MutableSharedFlow<DownloadsEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<DownloadsEvent> = _events.asSharedFlow()

    init { refreshUsage(force = true) }

    fun refreshUsage(force: Boolean = false) {
        val previous = usageJob
        previous?.cancel()
        usageJob = viewModelScope.launch(ScreenErrors) {
            previous?.join()
            repo.cachedStorageUsage(force = force)
            lastUsageRefreshMs = android.os.SystemClock.elapsedRealtime()
        }
    }
    fun pause(items: List<DownloadItem>) = viewModelScope.launch(ScreenErrors) { repo.pause(items.map { it.id }) }
    fun resume(items: List<DownloadItem>) = viewModelScope.launch(ScreenErrors) { repo.resume(items.map { it.id }) }
    fun resumeAfterSolve(sourceId: Long?, taskId: Long) = viewModelScope.launch(ScreenErrors) { repo.resumeAfterSolve(sourceId, taskId) }
    fun resumeIds(ids: List<Long>) = viewModelScope.launch(ScreenErrors) { repo.resume(ids) }
    fun cancel(items: List<DownloadItem>) = viewModelScope.launch(ScreenErrors) {
        val ids = items.map { it.id }
        repo.cancel(ids)
        _events.emit(DownloadsEvent.Cancelled(ids))
    }
    fun moveToTop(items: List<DownloadItem>) = viewModelScope.launch(ScreenErrors) { repo.moveToTop(items.map { it.id }) }
    fun remove(item: DownloadItem) = viewModelScope.launch(ScreenErrors) { repo.remove(listOf(item.id)) }
    fun pauseAll() = viewModelScope.launch(ScreenErrors) {
        repo.pauseAll()
        audioDownloader.pauseAll()
    }
    fun resumePaused() = viewModelScope.launch(ScreenErrors) {
        val paused = sections.value?.queued.orEmpty().filter { it.status == DownloadStatus.PAUSED }
        if (paused.isNotEmpty()) repo.resume(paused.map { it.id })
        audioDownloader.resumePaused(settings.downloadWifiOnly.get())
    }
    fun retryFailed() = viewModelScope.launch(ScreenErrors) {
        repo.retryFailed()
        audioDownloader.retryFailed(settings.downloadWifiOnly.get())
    }
    fun clearQueue() = viewModelScope.launch(ScreenErrors) {
        repo.clearQueue()
        audio.value.forEach { audioDownloader.cancel(it.entry.bookId) }
    }
    fun clearFinished() = viewModelScope.launch(ScreenErrors) {
        repo.clearFinished()
        audioDownloader.dismissFinished()
    }
    fun retryAudio(bookId: Long) = viewModelScope.launch(ScreenErrors) { audioDownloader.start(bookId, settings.downloadWifiOnly.get()) }
    fun cancelAudio(bookId: Long) = audioDownloader.cancel(bookId)
    fun clearCache() = viewModelScope.launch(ScreenErrors) {
        withContext(Dispatchers.IO) { repo.clearCache() }
        refreshUsage(force = true)
    }

    private companion object {
        const val USAGE_CACHE_MS = 30_000L
    }

    /** Saves one finished comic chapter to the file the user picked in the system dialog. */
    fun exportCbz(item: DownloadItem, uri: Uri) = viewModelScope.launch(ScreenErrors) {
        runCatching {
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { out -> repo.exportChapter(item, out) }
                    ?: error("Cannot open the chosen file")
            }
        }.onSuccess { pages -> _events.emit(DownloadsEvent.Exported(pages)) }
            .onFailure { _events.emit(DownloadsEvent.ExportFailed(it)) }
    }
}

val downloadsModule = module {
    viewModel { DownloadsViewModel(androidContext(), get(), get(), get(), get()) }
}

/** Collects one-off download events (undo cancellation, CBZ export result) into [snackbar]. */
@Composable
fun DownloadsEventsEffect(viewModel: DownloadsViewModel, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val cancelled = stringResource(R.string.downloads_cancelled)
    val exported = stringResource(R.string.downloads_saved_cbz)
    val undo = stringResource(CoreR.string.undo)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DownloadsEvent.Cancelled -> {
                    val result = snackbar.showSnackbar(cancelled, actionLabel = undo, withDismissAction = true)
                    if (result == SnackbarResult.ActionPerformed) viewModel.resumeIds(event.ids)
                }
                is DownloadsEvent.Exported -> snackbar.showSnackbar(exported)
                is DownloadsEvent.ExportFailed -> snackbar.showSnackbar(errorMessage(context, event.error))
            }
        }
    }
}

private val LocalSolveChallenge = compositionLocalOf<((url: String, sourceId: Long?, taskId: Long) -> Unit)?> { null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    viewModel: DownloadsViewModel,
    onBack: () -> Unit,
    onOpenTitle: ((Long) -> Unit)? = null,
    onSolveChallenge: ((url: String, sourceId: Long?, taskId: Long) -> Unit)? = null,
) {
    val backdrop = rememberHazeState()
    val snackbar = remember { SnackbarHostState() }
    DownloadsEventsEffect(viewModel, snackbar)
    Scaffold(
        contentWindowInsets = topLevelContentInsets(),
        topBar = {
            GlassTopBarBackground(backdrop) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = { TopBarTitle(stringResource(R.string.downloads_title)) },
                    navigationIcon = { GlassIconButton(onClick = onBack) { Icon(ActionIcons.Back, stringResource(CoreR.string.back)) } },
                    actions = { DownloadsActions(viewModel) },
                )
            }
        },
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = backdrop) },
    ) { padding ->
        TopLevelBody(padding, Modifier.fillMaxSize(), drawBehindTopBar = true) {
            DownloadsContent(
                viewModel,
                Modifier.fillMaxSize().hazeSource(backdrop),
                onOpenTitle,
                onSolveChallenge = onSolveChallenge,
                topInset = padding.calculateTopPadding(),
            )
        }
    }
}

/** Destructive and housekeeping actions for the downloads screen. */
@Composable
fun DownloadsActions(viewModel: DownloadsViewModel) {
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    var showMenu by remember { mutableStateOf(false) }
    var confirmClearQueue by remember { mutableStateOf(false) }
    val s = sections
    val hasPending = (s?.hasPending == true) || summary.visible
    val hasFinished = s?.finished?.isNotEmpty() == true
    if (hasPending || hasFinished) {
        Box {
            GlassIconButton(onClick = { showMenu = true }) { MoreActionIcon(expanded = showMenu, contentDescription = stringResource(CoreR.string.more)) }
            YomuDropdownMenu(showMenu, onDismissRequest = { showMenu = false }) {
                if (hasFinished) {
                    YomuMenuItem(
                        text = stringResource(R.string.downloads_clear_finished),
                        icon = Icons.Filled.DeleteSweep,
                        onClick = { showMenu = false; viewModel.clearFinished() },
                    )
                }
                if (hasPending) {
                    YomuMenuItem(
                        text = stringResource(R.string.downloads_clear_queue),
                        icon = Icons.Filled.ClearAll,
                        destructive = true,
                        onClick = { showMenu = false; confirmClearQueue = true },
                    )
                }
            }
        }
    }
    if (confirmClearQueue) {
        ConfirmDialog(
            title = stringResource(R.string.downloads_clear_queue),
            text = stringResource(R.string.downloads_clear_queue_text),
            confirmLabel = stringResource(CoreR.string.clear),
            onConfirm = viewModel::clearQueue,
            onDismiss = { confirmClearQueue = false },
            destructive = true,
        )
    }
}

/**
 * The download queue and storage usage. The bottom
 * padding leaves room for the floating navigation bar when it is shown in the profile.
 */
@Composable
fun DownloadsContent(
    viewModel: DownloadsViewModel,
    modifier: Modifier = Modifier,
    onOpenTitle: ((Long) -> Unit)? = null,
    onSolveChallenge: ((url: String, sourceId: Long?, taskId: Long) -> Unit)? = null,
    topInset: Dp = 0.dp,
) {
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    val titles by viewModel.entryTitles.collectAsStateWithLifecycle()
    val maxRetries by viewModel.maxRetries.collectAsStateWithLifecycle()
    val wait by viewModel.networkWait.collectAsStateWithLifecycle()
    val audio by viewModel.audio.collectAsStateWithLifecycle()
    var confirmClearCache by remember { mutableStateOf(false) }
    var statusFilter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("all") }
    val s = sections
    val effectiveSummary = remember(summary, s) {
        if (summary.visible || s == null) summary
        else DownloadSummary.of((s.running + s.queued + s.failed + s.finished).mapNotNull(TaskProgress::of))
    }
    LaunchedEffect(s?.finished?.size) { viewModel.refreshUsage() }

    CompositionLocalProvider(LocalNetworkWait provides wait, LocalSolveChallenge provides onSolveChallenge) {
        LazyColumn(modifier, contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl))) {
            if (effectiveSummary.visible) item(key = "summary") { QueueSummary(effectiveSummary, wait, viewModel) }
            if (s == null) {
                item(key = "loading") { SkeletonList(Modifier.fillMaxWidth()) }
                return@LazyColumn
            }
            if (!s.isEmpty || audio.isNotEmpty()) {
                item(key = "status-filters") {
                    androidx.compose.foundation.layout.FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        val activeCount = s.running.size + s.queued.size + audio.size
                        app.yomu.core.ui.components.YomuFilterChip(
                            selected = statusFilter == "all",
                            onClick = { statusFilter = "all" },
                            label = { Text(stringResource(app.yomu.core.ui.R.string.pages_filter_all)) },
                        )
                        app.yomu.core.ui.components.YomuFilterChip(
                            selected = statusFilter == "active",
                            onClick = { statusFilter = if (statusFilter == "active") "all" else "active" },
                            label = { Text("${stringResource(app.yomu.core.ui.R.string.downloads_filter_active)} ($activeCount)") },
                        )
                        app.yomu.core.ui.components.YomuFilterChip(
                            selected = statusFilter == "failed",
                            onClick = { statusFilter = if (statusFilter == "failed") "all" else "failed" },
                            label = { Text("${stringResource(app.yomu.core.ui.R.string.downloads_filter_failed)} (${s.failed.size})") },
                        )
                        app.yomu.core.ui.components.YomuFilterChip(
                            selected = statusFilter == "done",
                            onClick = { statusFilter = if (statusFilter == "done") "all" else "done" },
                            label = { Text("${stringResource(app.yomu.core.ui.R.string.downloads_filter_done)} (${s.finished.size})") },
                        )
                    }
                }
            }
            if (s.isEmpty && audio.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = stringResource(R.string.downloads_empty),
                        message = stringResource(R.string.downloads_empty_hint),
                        icon = Icons.Outlined.CloudDownload,
                        modifier = Modifier.fillParentMaxWidth().padding(vertical = Dimens.xl),
                    )
                }
            }
            if (statusFilter == "all" || statusFilter == "active") {
                section(R.string.downloads_running, s.running, viewModel, onOpenTitle, maxRetries)
                audioSection(audio, viewModel)
                if (s.queued.isNotEmpty()) {
                    item(key = "h-queued") { SectionHeader(R.string.downloads_queued, s.queued.size) }
                    s.queueGroups.forEach { group ->
                        val title = group.entryId?.let { titles[it] }?.takeIf { it.isNotEmpty() }
                        if (title != null && group.items.size > 1) {
                            item(key = "g-${group.entryId}") { GroupHeader(title, group.items, viewModel) }
                            items(group.items, key = { it.id }) { DownloadRow(it, viewModel, DownloadSections.shortTitle(it, title), maxRetries, onOpenTitle, motionItem().padding(start = Dimens.l)) }
                        } else {
                            items(group.items, key = { it.id }) { DownloadRow(it, viewModel, it.title, maxRetries, onOpenTitle, motionItem()) }
                        }
                    }
                }
            }
            if (statusFilter == "all" || statusFilter == "failed") {
                if (s.failed.isNotEmpty()) {
                    item(key = "retry-all-failed") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            YomuTextButton(onClick = viewModel::retryFailed) {
                                ButtonLabel(ActionIcons.Refresh, R.string.downloads_retry_all)
                            }
                        }
                    }
                }
                section(R.string.downloads_failed, s.failed, viewModel, onOpenTitle, maxRetries)
            }
            if (statusFilter == "all" || statusFilter == "done") {
                section(R.string.downloads_finished, s.finished, viewModel, onOpenTitle, maxRetries)
                if (s.moreHistory) item(key = "more-history") {
                    YomuTextButton(onClick = viewModel::moreHistory, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.downloads_more_history))
                    }
                }
            }
            item(key = "usage") { UsageCard(usage, onClearCache = { confirmClearCache = true }) }
        }
    }

    if (confirmClearCache) {
        ConfirmDialog(
            title = stringResource(R.string.downloads_clear_cache),
            text = stringResource(R.string.downloads_clear_cache_text),
            confirmLabel = stringResource(CoreR.string.clear),
            onConfirm = viewModel::clearCache,
            onDismiss = { confirmClearCache = false },
            destructive = true,
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    title: Int,
    list: List<DownloadItem>,
    vm: DownloadsViewModel,
    onOpenTitle: ((Long) -> Unit)?,
    maxRetries: Int,
) {
    if (list.isEmpty()) return
    item(key = "h-$title") {
        SectionHeader(title, list.size)
    }
    val duplicateTitles = list.groupingBy { it.title }.eachCount().filterValues { it > 1 }.keys
    items(list, key = { it.id }) { d -> DownloadRow(d, vm, d.title, maxRetries, onOpenTitle, motionItem(), showTimestamp = d.title in duplicateTitles) }
}

@Composable
private fun SectionHeader(titleRes: Int, count: Int) {
    YomuSectionHeader(
        title = stringResource(titleRes),
        count = count,
        modifier = Modifier.padding(top = Dimens.s),
    )
}

/** Header of the waiting chapters of one title: move them to the top of the queue, pause, resume or cancel them. */
@Composable
private fun GroupHeader(title: String, items: List<DownloadItem>, vm: DownloadsViewModel) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.xs, top = Dimens.s), verticalAlignment = Alignment.CenterVertically) {
        // The count stays visible when a long title is cut.
        Row(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Text(" · ${items.size}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        GlassIconButton(onClick = { vm.moveToTop(items) }) { Icon(Icons.Filled.VerticalAlignTop, stringResource(R.string.downloads_move_to_top)) }
        Box {
            GlassIconButton(onClick = { menu = true }) { MoreActionIcon(expanded = menu, contentDescription = stringResource(CoreR.string.more)) }
            YomuDropdownMenu(menu, onDismissRequest = { menu = false }) {
                if (items.any { it.status == DownloadStatus.QUEUED }) {
                    YomuMenuItem(text = stringResource(R.string.downloads_pause), icon = Icons.Filled.Pause, onClick = {
                        menu = false; vm.pause(items.filter { it.status == DownloadStatus.QUEUED })
                    })
                }
                if (items.any { it.status == DownloadStatus.PAUSED }) {
                    YomuMenuItem(text = stringResource(R.string.downloads_resume), icon = Icons.Filled.PlayArrow, onClick = {
                        menu = false; vm.resume(items.filter { it.status == DownloadStatus.PAUSED })
                    })
                }
                YomuMenuItem(text = stringResource(R.string.downloads_cancel), icon = ActionIcons.Close, destructive = true, onClick = {
                    menu = false; vm.cancel(items)
                })
            }
        }
    }
}

/** Storage taken by the app; [u] is null while the sizes are being counted ("…" in place of the numbers). */
@Composable
private fun UsageCard(u: StorageUsage?, onClearCache: () -> Unit) {
    fun size(bytes: Long?) = bytes?.let(Files::humanSize) ?: "…"
    YomuCard(Modifier.fillMaxWidth().padding(Dimens.l)) {
        Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Text(stringResource(R.string.storage_total, size(u?.total)), style = MaterialTheme.typography.titleMedium)
            UsageLine(R.string.storage_books, size(u?.books))
            UsageLine(R.string.storage_chapters, size(u?.chapters))
            UsageLine(R.string.storage_converted, size(u?.converted))
            UsageLine(R.string.storage_covers, size(u?.covers))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.storage_usage_entry, stringResource(R.string.storage_cache), size(u?.cache)),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                YomuTextButton(onClick = onClearCache, enabled = u != null && u.cache > 0) { Text(stringResource(R.string.downloads_clear_cache)) }
            }
        }
    }
}

@Composable
private fun UsageLine(label: Int, size: String) {
    Text(
        stringResource(R.string.storage_usage_entry, stringResource(label), size),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun cleanMojibake(text: String): String = text
    .replace("вЂ“", "–")
    .replace("вЂ”", "—")
    .replace("вЂ™", "’")
    .replace("вЂ˜", "‘")
    .replace("вЂњ", "“")
    .replace("вЂќ", "”")
    .replace("вЂ¦", "…")

@Composable
private fun DownloadRow(item: DownloadItem, vm: DownloadsViewModel, label: String, maxRetries: Int, onOpenTitle: ((Long) -> Unit)?, modifier: Modifier = Modifier, showTimestamp: Boolean = false) {
    val cleanLabel = remember(label) { cleanMojibake(label) }
    var menu by remember { mutableStateOf(false) }
    val exportCbz = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CBZ_MIME)) { uri ->
        if (uri != null) vm.exportCbz(item, uri)
    }
    val wait = LocalNetworkWait.current
    val onSolveChallenge = LocalSolveChallenge.current
    val hasError = !item.error.isNullOrBlank()
    // A task sleeping before its next attempt is still RUNNING in the database, a requeued one is QUEUED.
    val retrying = hasError && item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.QUEUED && item.attempts > 0 && hasError
    val attempt = if (item.status == DownloadStatus.RUNNING) item.attempts + 1 else item.attempts
    val percent = if (item.progress > 0f) (item.progress * 100).toInt().coerceIn(0, 100) else null
    val state: RowState = when {
        item.status == DownloadStatus.FAILED -> RowState(Icons.Outlined.ErrorOutline, stringResource(R.string.downloads_failed), true)
        item.status == DownloadStatus.NEEDS_SOLVE -> RowState(Icons.Outlined.Security, stringResource(R.string.downloads_needs_solve), true)
        item.status == DownloadStatus.PAUSED -> RowState(Icons.Filled.Pause, stringResource(R.string.downloads_paused), hasError)
        retrying -> RowState(Icons.Filled.Sync, stringResource(R.string.downloads_retrying, attempt, maxRetries.coerceAtLeast(attempt), item.error.orEmpty()), true)
        item.status == DownloadStatus.QUEUED && wait == NetworkWait.OFFLINE -> RowState(Icons.Outlined.CloudOff, stringResource(R.string.downloads_state_waiting_network))
        item.status == DownloadStatus.QUEUED && wait == NetworkWait.WIFI_ONLY -> RowState(Icons.Outlined.Wifi, stringResource(R.string.downloads_state_waiting_wifi))
        item.status == DownloadStatus.QUEUED -> RowState(Icons.Outlined.Schedule, stringResource(R.string.downloads_state_queued))
        item.status == DownloadStatus.RUNNING ->
            RowState(ActionIcons.Download, listOfNotNull(stringResource(R.string.downloads_state_downloading), percent?.let { stringResource(R.string.downloads_percent, it) }).joinToString(" · "), accent = true)
        item.status == DownloadStatus.DONE -> RowState(Icons.Outlined.CheckCircle, stringResource(R.string.downloads_done))
        else -> RowState(Icons.Outlined.Cancel, stringResource(R.string.downloads_cancelled))
    }
    val baseDetail = when {
        item.status == DownloadStatus.FAILED || item.status == DownloadStatus.NEEDS_SOLVE || (item.status == DownloadStatus.PAUSED && hasError) -> item.error
        item.pagesTotal > 0 -> stringResource(R.string.downloads_pages_of, item.pagesDone, item.pagesTotal)
        item.bytesTotal > 0 -> "${Files.humanSize(item.bytesDownloaded)} / ${Files.humanSize(item.bytesTotal)}"
        item.bytesDownloaded > 0 -> Files.humanSize(item.bytesDownloaded)
        else -> null
    }
    val timestamp = if (showTimestamp) {
        remember(item.updatedAt) {
            java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(item.updatedAt))
        }
    } else null
    val detail = listOfNotNull(baseDetail, timestamp).joinToString(" · ").takeIf { it.isNotEmpty() }
    val failed = item.status == DownloadStatus.FAILED
    val removable = failed || item.status == DownloadStatus.DONE || item.status == DownloadStatus.CANCELLED
    SwipeActionsBox(
        modifier = modifier,
        start = if (failed) SwipeAction.neutral(ActionIcons.Refresh, stringResource(CoreR.string.retry)) { vm.resume(listOf(item)) } else null,
        end = if (removable) {
            SwipeAction.destructive(stringResource(R.string.downloads_remove)) { vm.remove(item) }
        } else {
            SwipeAction.destructive(stringResource(R.string.downloads_cancel)) { vm.cancel(listOf(item)) }
        },
    ) {
        YomuCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xxs),
        ) {
            DownloadLayout(
                modifier = item.entryId?.takeIf { onOpenTitle != null }?.let { id ->
                    Modifier.clickable(onClickLabel = stringResource(R.string.downloads_open_title)) { onOpenTitle?.invoke(id) }
                } ?: Modifier,
                headlineContent = { Text(cleanLabel, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    Column {
                        StateLine(state)
                        if (item.status == DownloadStatus.RUNNING && !retrying) {
                            if (item.progress > 0f) {
                                YomuProgressBar(progress = item.progress, modifier = Modifier.fillMaxWidth().padding(top = Dimens.xs))
                            } else {
                                YomuProgressBar(Modifier.fillMaxWidth().padding(top = Dimens.xs))
                            }
                        }
                        if (detail != null) {
                            val isErr = item.status == DownloadStatus.FAILED || item.status == DownloadStatus.NEEDS_SOLVE || (item.status == DownloadStatus.PAUSED && hasError)
                            Text(
                                detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isErr) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = Dimens.xs),
                            )
                        }
                    }
                },
                leadingContent = {
                    Icon(
                        when (item.kind) {
                            DownloadKind.BOOK -> Icons.AutoMirrored.Filled.MenuBook
                            DownloadKind.CHAPTER -> Icons.Outlined.Collections
                            DownloadKind.EXTENSION -> Icons.Filled.Extension
                        },
                        null,
                    )
                },
                primaryAction = {
                    when (item.status) {
                        DownloadStatus.NEEDS_SOLVE -> {
                            if (onSolveChallenge != null) {
                                YomuAssistChip(
                                    onClick = { onSolveChallenge(item.url, item.sourceId, item.id) },
                                    label = { Text(stringResource(R.string.downloads_solve)) },
                                    leadingIcon = { Icon(Icons.Outlined.Security, null, Modifier.size(18.dp)) },
                                )
                            } else {
                                GlassIconButton(onClick = { vm.resume(listOf(item)) }) {
                                    PlayPauseMorphIcon(
                                        playing = false,
                                        contentDescription = stringResource(R.string.downloads_resume),
                                    )
                                }
                            }
                        }
                        DownloadStatus.RUNNING, DownloadStatus.QUEUED, DownloadStatus.PAUSED -> {
                            val paused = item.status == DownloadStatus.PAUSED
                            GlassIconButton(onClick = {
                                if (paused) vm.resume(listOf(item)) else vm.pause(listOf(item))
                            }) {
                                PlayPauseMorphIcon(
                                    playing = !paused,
                                    contentDescription = stringResource(if (paused) R.string.downloads_resume else R.string.downloads_pause),
                                )
                            }
                        }
                        DownloadStatus.FAILED -> {
                            var retryTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                            GlassIconButton(onClick = { retryTrigger += 1; vm.resume(listOf(item)) }) {
                                RefreshSpinIcon(spinning = false, trigger = retryTrigger, contentDescription = stringResource(CoreR.string.retry))
                            }
                        }
                        else -> Unit
                    }
                },
                secondaryAction = { compact ->
                    if (compact || item.status == DownloadStatus.QUEUED || item.status == DownloadStatus.PAUSED) {
                        Box {
                            GlassIconButton(onClick = { menu = true }) { MoreActionIcon(expanded = menu, contentDescription = stringResource(CoreR.string.more)) }
                            YomuDropdownMenu(menu, onDismissRequest = { menu = false }) {
                                if (item.status == DownloadStatus.QUEUED || item.status == DownloadStatus.PAUSED) {
                                    YomuMenuItem(
                                        text = stringResource(R.string.downloads_move_to_top),
                                        icon = Icons.Filled.VerticalAlignTop,
                                        onClick = { menu = false; vm.moveToTop(listOf(item)) },
                                    )
                                }
                                if (item.status == DownloadStatus.DONE && item.kind == DownloadKind.CHAPTER) {
                                    YomuMenuItem(
                                        text = stringResource(R.string.downloads_save_cbz),
                                        icon = Icons.Outlined.Save,
                                        onClick = { menu = false; exportCbz.launch(ChapterCbzExport.suggestedName(item.title)) },
                                    )
                                }
                                YomuMenuItem(
                                    text = stringResource(if (removable) R.string.downloads_remove else R.string.downloads_cancel),
                                    icon = if (removable) ActionIcons.Delete else ActionIcons.Close,
                                    destructive = true,
                                    onClick = { menu = false; if (removable) vm.remove(item) else vm.cancel(listOf(item)) },
                                )
                            }
                        }
                    } else {
                        when (item.status) {
                            DownloadStatus.DONE -> {
                                if (item.kind == DownloadKind.CHAPTER) {
                                    GlassIconButton(onClick = { exportCbz.launch(ChapterCbzExport.suggestedName(item.title)) }) {
                                        Icon(Icons.Outlined.Save, stringResource(R.string.downloads_save_cbz))
                                    }
                                }
                                GlassIconButton(onClick = { vm.remove(item) }) { Icon(ActionIcons.Delete, stringResource(R.string.downloads_remove)) }
                            }
                            DownloadStatus.CANCELLED ->
                                GlassIconButton(onClick = { vm.remove(item) }) { Icon(ActionIcons.Delete, stringResource(R.string.downloads_remove)) }
                            else -> GlassIconButton(onClick = { vm.cancel(listOf(item)) }) {
                                Icon(ActionIcons.Close, stringResource(R.string.downloads_cancel))
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun DownloadLayout(
    modifier: Modifier,
    headlineContent: @Composable () -> Unit,
    supportingContent: @Composable () -> Unit,
    leadingContent: @Composable () -> Unit,
    primaryAction: @Composable () -> Unit,
    secondaryAction: @Composable (Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 344.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
            Column(modifier.fillMaxWidth().padding(horizontal = Dimens.m, vertical = Dimens.s)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { headlineContent() }
                    secondaryAction(true)
                }
                supportingContent()
                Box(Modifier.align(Alignment.End)) { primaryAction() }
            }
        } else {
            YomuListItem(
                                modifier = modifier,
                headlineContent = headlineContent,
                supportingContent = supportingContent,
                leadingContent = leadingContent,
                trailingContent = { Row { primaryAction(); secondaryAction(false) } },
            )
        }
    }
}

/** MIME type the system file dialog uses for a comic archive. */
private const val CBZ_MIME = "application/vnd.comicbook+zip"

private val LocalNetworkWait = compositionLocalOf { NetworkWait.NONE }

/** Icon and text of a download's state; [warn] paints it as a problem, [accent] as work in progress. */
private data class RowState(val icon: ImageVector, val text: String, val warn: Boolean = false, val accent: Boolean = false)

@Composable
private fun StateLine(state: RowState) {
    val color = when {
        state.warn -> MaterialTheme.colorScheme.error
        state.accent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(state.icon, null, Modifier.size(16.dp), tint = color)
        Text(
            state.text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            modifier = Modifier.padding(start = Dimens.xs),
        )
    }
}

/** Overall state of everything that downloads, with the controls that apply to the whole queue. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QueueSummary(s: DownloadSummary, wait: NetworkWait, vm: DownloadsViewModel) {
    val problem = !s.active && s.failed > 0
    YomuCard(
        modifier = Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.l, top = Dimens.l, bottom = Dimens.s),
        color = if (problem) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (problem) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            val headline = listOfNotNull(
                s.running.takeIf { it > 0 }?.let { stringResource(R.string.downloads_summary_running, it) },
                s.queued.takeIf { it > 0 }?.let { stringResource(R.string.downloads_summary_queued, it) },
                s.paused.takeIf { it > 0 }?.let { stringResource(R.string.downloads_summary_paused, it) },
                s.failed.takeIf { it > 0 }?.let { stringResource(R.string.downloads_summary_failed, it) },
            ).joinToString(" · ")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(headline, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                s.fraction?.let { Text(stringResource(R.string.downloads_percent, (it * 100).toInt()), style = MaterialTheme.typography.titleMedium) }
            }
            if (s.active) {
                val fraction = s.fraction
                when {
                    fraction != null -> YomuProgressBar(progress = fraction, modifier = Modifier.fillMaxWidth())
                    wait == NetworkWait.NONE -> YomuProgressBar(Modifier.fillMaxWidth())
                    else -> YomuProgressBar(progress = 0f, modifier = Modifier.fillMaxWidth())
                }
            }
            if (wait != NetworkWait.NONE && s.remaining > 0) {
                val (icon, text) = if (wait == NetworkWait.OFFLINE) Icons.Outlined.CloudOff to R.string.downloads_wait_offline else Icons.Outlined.Wifi to R.string.downloads_wait_wifi
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, Modifier.size(18.dp))
                    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = Dimens.s))
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                ExpandVisibility(s.active) {
                    YomuTextButton(enabled = s.active, onClick = vm::pauseAll) { ButtonLabel(Icons.Filled.Pause, R.string.downloads_pause_all) }
                }
                ExpandVisibility(s.paused > 0) {
                    YomuTextButton(enabled = s.paused > 0, onClick = vm::resumePaused) { ButtonLabel(Icons.Filled.PlayArrow, R.string.downloads_resume_paused) }
                }
                if (s.failed > 0) YomuTextButton(onClick = vm::retryFailed) { ButtonLabel(ActionIcons.Refresh, R.string.downloads_retry_all) }
            }
        }
    }
}

@Composable
private fun ButtonLabel(icon: ImageVector, text: Int) {
    Icon(icon, null, Modifier.size(18.dp))
    Text(stringResource(text), modifier = Modifier.padding(start = Dimens.xs))
}

private fun androidx.compose.foundation.lazy.LazyListScope.audioSection(list: List<AudioDownload>, vm: DownloadsViewModel) {
    if (list.isEmpty()) return
    item(key = "h-audio") { SectionHeader(R.string.downloads_audiobooks, list.size) }
    items(list, key = { "audio-${it.entry.bookId}" }) { AudioRow(it, vm, motionItem()) }
}

@Composable
private fun AudioRow(d: AudioDownload, vm: DownloadsViewModel, modifier: Modifier = Modifier) {
    val p = d.entry.progress
    val wait = LocalNetworkWait.current
    val failed = p.error != null
    val percent = (p.fraction * 100).toInt().coerceIn(0, 100)
    val state = when {
        failed -> RowState(Icons.Outlined.ErrorOutline, stringResource(R.string.downloads_failed), true)
        p.waiting && wait == NetworkWait.OFFLINE -> RowState(Icons.Outlined.CloudOff, stringResource(R.string.downloads_state_waiting_network))
        p.waiting && wait == NetworkWait.WIFI_ONLY -> RowState(Icons.Outlined.Wifi, stringResource(R.string.downloads_state_waiting_wifi))
        p.waiting -> RowState(Icons.Outlined.Schedule, stringResource(R.string.downloads_state_queued))
        else -> RowState(
            ActionIcons.Download,
            listOfNotNull(stringResource(R.string.downloads_state_downloading), percent.takeIf { it > 0 }?.let { stringResource(R.string.downloads_percent, it) }).joinToString(" · "),
            accent = true,
        )
    }
    YomuCard(
        modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xxs),
    ) {
        YomuListItem(
                        headlineContent = {
                Text(d.title.ifBlank { stringResource(R.string.downloads_audiobook_untitled) }, maxLines = 2, overflow = TextOverflow.Ellipsis)
            },
            supportingContent = {
                Column {
                    StateLine(state)
                    if (!failed && !p.waiting) {
                        if (p.fraction > 0f) {
                            YomuProgressBar(progress = p.fraction, modifier = Modifier.fillMaxWidth().padding(top = Dimens.xs))
                        } else {
                            YomuProgressBar(Modifier.fillMaxWidth().padding(top = Dimens.xs))
                        }
                    }
                    val detail = when {
                        failed -> p.error?.takeIf { it.isNotBlank() }
                        p.total > 0 -> stringResource(R.string.downloads_tracks_of, p.track + 1, p.total)
                        else -> null
                    }
                    if (detail != null) {
                        Text(
                            detail,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Dimens.xs),
                        )
                    }
                }
            },
            leadingContent = { Icon(Icons.Outlined.Headphones, null) },
            trailingContent = {
                if (failed) {
                    var retryTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                    GlassIconButton(onClick = { retryTrigger += 1; vm.retryAudio(d.entry.bookId) }) {
                        RefreshSpinIcon(spinning = false, trigger = retryTrigger, contentDescription = stringResource(CoreR.string.retry))
                    }
                } else {
                    GlassIconButton(onClick = { vm.cancelAudio(d.entry.bookId) }) { Icon(ActionIcons.Close, stringResource(R.string.downloads_cancel)) }
                }
            },
        )
    }
}
