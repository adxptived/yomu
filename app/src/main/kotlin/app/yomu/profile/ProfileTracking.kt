package app.yomu.profile

import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.YomuStar
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TrackChanges
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuFilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.yomu.R
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.Share
import app.yomu.core.common.UiState
import app.yomu.core.common.runCatchingApp
import app.yomu.core.database.TrackEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.CoverTypeBadge
import app.yomu.core.ui.components.workTypeIcon
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.LocalSheetDismiss
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.StateContent
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.yomuAnimateContentSize
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.tracking.TrackerManager
import app.yomu.data.tracking.TrackerManager.Companion.toEntry
import app.yomu.data.tracking.TrackerSyncSummary
import app.yomu.data.tracking.TrackerSynchronizer
import app.yomu.data.tracking.TrackSyncWorker
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import app.yomu.domain.tracking.TrackerLibraryGroup
import app.yomu.domain.tracking.TrackerLibraryMerger
import app.yomu.feature.catalog.formatTrackScore
import app.yomu.feature.catalog.label
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.yomu.core.ui.R as CoreR
import app.yomu.feature.catalog.R as CatalogR
import app.yomu.feature.settings.R as SettingsR

/** An account of a tracking service as the Tracking tab shows it. */
data class TrackerAccount(val service: TrackService, val signedIn: Boolean, val userName: String?)

/** A title of the online library with its entries on the services it is linked to. */
data class TrackedTitle(
    val itemId: Long,
    val title: String,
    val cover: String?,
    val entries: List<TrackEntity>,
    val updatedAt: Long,
    val isBook: Boolean = false,
) {
    fun has(status: TrackStatus): Boolean = entries.any { it.libraryId != TrackerManager.NEEDS_REMOTE_REFRESH && it.status == status.code }
}

data class TrackingUi(val accounts: List<TrackerAccount>, val titles: List<TrackedTitle>, val pending: Int) {
    val anySignedIn: Boolean get() = accounts.any { it.signedIn }

    /** Statuses with at least one title, in the services' order, with the number of titles. */
    val statuses: List<Pair<TrackStatus, Int>>
        get() = TrackStatus.entries.map { s -> s to titles.count { it.has(s) } }.filter { it.second > 0 }
}

sealed interface TrackingEvent {
    data class Refreshed(val failed: Int, val error: Throwable?) : TrackingEvent
    data class Sent(val left: Int) : TrackingEvent
    data class Synced(val summary: TrackerSyncSummary) : TrackingEvent
    data class Message(val resId: Int) : TrackingEvent
    data class Failure(val error: Throwable) : TrackingEvent
}

data class TrackedMergeInfo(
    val outOfSync: Boolean = false,
    val missingOn: Set<TrackService> = emptySet(),
    val group: TrackerLibraryGroup? = null,
)

/** State of the "Add already-read/rated title directly to a tracker" flow. */
data class DirectTrackSearchState(
    val service: TrackService,
    val query: String = "",
    val loading: Boolean = false,
    val results: List<TrackSearchResult>? = null,
    val error: Throwable? = null,
    val selected: TrackSearchResult? = null,
)

/**
 * The profile's Tracking tab (2.0.1): every title linked to MyAnimeList, AniList or Shikimori with its status and
 * progress there, the accounts, and changes that wait to be sent.
 */
class ProfileTrackingViewModel(
    private val db: YomuDatabase,
    private val trackers: TrackerManager,
    private val synchronizer: TrackerSynchronizer? = null,
) : ViewModel() {
    private val effectiveSynchronizer: TrackerSynchronizer by lazy { synchronizer ?: TrackerSynchronizer(db, trackers) }
    private val fetchedRemoteGroups = MutableStateFlow<List<TrackerLibraryGroup>>(emptyList())
    private val sharedTracks = db.tracks().observeWithItems()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), replay = 1)

    val state: StateFlow<TrackingUi?> = combine(sharedTracks, trackers.store.version) { rows, _ ->
        val accounts = trackers.trackers.map { t -> TrackerAccount(t.service, t.loggedIn(), t.userName()) }
        val titles = rows.mapNotNull { row ->
            val id = row.track.bookId ?: row.track.itemId ?: return@mapNotNull null
            (row.isBook to id) to row
        }.groupBy({ it.first }, { it.second }).map { (key, list) ->
            val first = list.first()
            TrackedTitle(key.second, first.itemTitle, first.itemCover, list.map { it.track }.sortedBy { it.service }, list.maxOf { it.track.updatedAt }, key.first)
        }.sortedByDescending { it.updatedAt }
        // Changes for a signed-out service are sent at sign-in; the entry shows it, the Send button cannot help.
        val signedIn = accounts.filter { it.signedIn }.map { it.service.id }.toSet()
        TrackingUi(accounts, titles, rows.count { it.track.pending && it.track.service in signedIn })
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val mergedByTitleKey: StateFlow<Map<String, TrackedMergeInfo>> = combine(
        sharedTracks,
        trackers.store.version,
        fetchedRemoteGroups,
    ) { rows, _, remoteGroups ->
        val signedIn = trackers.trackers.filter { it.loggedIn() }.map { it.service }.toSet()
        if (signedIn.isEmpty()) return@combine emptyMap()
        val keyOfRemote = HashMap<Pair<Int, Long>, String>()
        rows.forEach { row ->
            val localKey = if (row.isBook) "b:${row.track.bookId}" else "c:${row.track.itemId}"
            keyOfRemote[row.track.service to row.track.remoteId] = localKey
        }
        val remoteByPair = remoteGroups.flatMap { it.entries }.associateBy { it.service.id to it.remoteId }
        val works = rows.mapNotNull { row ->
            val service = TrackService.of(row.track.service) ?: return@mapNotNull null
            if (service !in signedIn || row.track.libraryId == TrackerManager.NEEDS_REMOTE_REFRESH) return@mapNotNull null
            val localKey = if (row.isBook) "b:${row.track.bookId}" else "c:${row.track.itemId}"
            val entry = remoteByPair[row.track.service to row.track.remoteId] ?: row.track.toEntry()
            TrackerLibraryMerger.Work(entry = entry, localKey = localKey)
        }
        if (works.isEmpty()) return@combine emptyMap()
        val groups = TrackerLibraryMerger.mergeWorks(works, signedIn)
        val out = HashMap<String, TrackedMergeInfo>()
        groups.forEach { g ->
            val info = TrackedMergeInfo(g.outOfSync, g.missingOn, g)
            g.entries.mapNotNull { keyOfRemote[it.service.id to it.remoteId] }.distinct().forEach { lk ->
                out[lk] = info
            }
        }
        out
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    val remoteGroups: StateFlow<List<TrackerLibraryGroup>> = combine(
        sharedTracks,
        fetchedRemoteGroups,
    ) { rows, groups ->
        val localRemotePairs = rows.map { it.track.service to it.track.remoteId }.toSet()
        groups.filter { g -> g.entries.none { (it.service.id to it.remoteId) in localRemotePairs } }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _directSearch = MutableStateFlow<DirectTrackSearchState?>(null)
    val directSearch: StateFlow<DirectTrackSearchState?> = _directSearch.asStateFlow()

    private val _events = Channel<TrackingEvent>(Channel.BUFFERED)
    val events: Flow<TrackingEvent> = _events.receiveAsFlow()

    fun openDirectAdd(service: TrackService? = null) {
        val target = service ?: trackers.trackers.firstOrNull { it.loggedIn() }?.service ?: return
        _directSearch.value = DirectTrackSearchState(service = target)
    }

    fun selectDirectService(service: TrackService) {
        val current = _directSearch.value ?: return
        if (current.service == service) return
        _directSearch.value = DirectTrackSearchState(service = service, query = current.query)
        if (current.query.isNotBlank()) searchDirect(current.query)
    }

    fun searchDirect(query: String) {
        val current = _directSearch.value ?: return
        val q = query.trim()
        if (q.isEmpty()) return
        _directSearch.value = current.copy(query = q, loading = true, error = null, selected = null)
        viewModelScope.launch(ScreenErrors) {
            runCatchingApp { withContext(Dispatchers.IO) { trackers.tracker(current.service).search(q) } }
                .onSuccess { list ->
                    _directSearch.value = _directSearch.value?.takeIf { it.service == current.service }
                        ?.copy(loading = false, results = list, error = null)
                }
                .onFailure { err ->
                    _directSearch.value = _directSearch.value?.takeIf { it.service == current.service }
                        ?.copy(loading = false, error = err)
                }
        }
    }

    fun selectDirectResult(result: TrackSearchResult?) {
        _directSearch.value = _directSearch.value?.copy(selected = result)
    }

    fun closeDirectAdd() {
        _directSearch.value = null
    }

    fun saveDirectEntry(service: TrackService, entry: TrackEntry) = work {
        runCatchingApp { trackers.saveDirectEntry(service, entry) }
            .onSuccess {
                _directSearch.value = null
                val (refetched, _) = runCatching { effectiveSynchronizer.fetchMergedLibraries() }
                    .getOrDefault(emptyList<TrackerLibraryGroup>() to emptyList())
                if (refetched.isNotEmpty()) fetchedRemoteGroups.value = refetched
                _events.send(TrackingEvent.Message(CatalogR.string.track_entry_saved))
            }
            .onFailure { _events.send(TrackingEvent.Failure(it)) }
    }

    /** Reads every entry from the services again (and sends the changes that wait). */
    fun refreshAll() = work {
        val (failed, error) = trackers.refreshAll()
        val (merged, _) = runCatching { effectiveSynchronizer.fetchMergedLibraries() }.getOrDefault(emptyList<TrackerLibraryGroup>() to emptyList())
        if (merged.isNotEmpty()) fetchedRemoteGroups.value = merged
        _events.send(TrackingEvent.Refreshed(failed, error))
    }

    fun sendPending() = work { _events.send(TrackingEvent.Sent(trackers.pushPending())) }

    fun syncLibrary() = work {
        val summary = effectiveSynchronizer.syncAll()
        val (refetched, _) = runCatching { effectiveSynchronizer.fetchMergedLibraries() }
            .getOrDefault(summary.groups to emptyList())
        fetchedRemoteGroups.value = refetched.ifEmpty { summary.groups }
        _events.send(TrackingEvent.Synced(summary))
    }

    fun syncGroup(group: TrackerLibraryGroup) = work {
        val summary = effectiveSynchronizer.syncGroup(group)
        val (refetched, _) = runCatching { effectiveSynchronizer.fetchMergedLibraries() }.getOrDefault(emptyList<TrackerLibraryGroup>() to emptyList())
        if (refetched.isNotEmpty()) fetchedRemoteGroups.value = refetched
        _events.send(TrackingEvent.Synced(summary))
    }

    fun tracker(service: TrackService) = trackers.tracker(service)

    fun startAuth(service: TrackService, open: (String) -> Unit) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { withContext(Dispatchers.IO) { trackers.tracker(service).startAuth() } }
            .onSuccess(open)
            .onFailure { _events.send(TrackingEvent.Failure(it)) }
    }

    fun loginWithPassword(context: Context, service: TrackService, username: String, password: String) = work {
        runCatchingApp { trackers.loginWithPassword(service, username, password) }
            .onSuccess {
                TrackSyncWorker.schedule(context, restart = true)
                _events.send(TrackingEvent.Message(SettingsR.string.set_track_login_done))
            }
            .onFailure { _events.send(TrackingEvent.Failure(it)) }
    }

    fun logout(service: TrackService) = viewModelScope.launch(ScreenErrors) { trackers.logout(service) }

    private fun work(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch(ScreenErrors) {
            try {
                block()
            } finally {
                _busy.value = false
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/** Top-bar actions of the Tracking tab: refresh from the services, tracking settings. */
@Composable
fun RowScope.TrackingActions(viewModel: ProfileTrackingViewModel, onOpenSettings: () -> Unit) {
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var wasBusy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (wasBusy && !busy) {
            done = true
            kotlinx.coroutines.delay(1500L)
            done = false
        }
        wasBusy = busy
    }
    val actionState = when {
        busy -> 1
        done -> 2
        else -> 0
    }
    GlassIconButton(onClick = viewModel::refreshAll, enabled = !busy) {
        AnimatedContent(
            targetState = actionState,
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.8f)) },
            label = "tracking-refresh-state",
        ) { target ->
            when (target) {
                1 -> ExpressiveLoadingIndicator(Modifier.size(18.dp))
                2 -> Icon(Icons.Outlined.Check, stringResource(R.string.profile_track_refresh), tint = MaterialTheme.colorScheme.primary)
                else -> Icon(ActionIcons.Refresh, stringResource(R.string.profile_track_refresh))
            }
        }
    }
    GlassIconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, stringResource(R.string.profile_track_settings)) }
}

@Composable
fun TrackingPane(
    viewModel: ProfileTrackingViewModel,
    snackbar: SnackbarHostState,
    onOpenTitle: (Long) -> Unit,
    onBookDetails: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenTrackerPage: ((TrackService, Long) -> Unit)? = null,
    topInset: Dp = 0.dp,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.events.collect { e -> snackbar.showSnackbar(eventMessage(context, e)) }
    }
    StateContent(
        state = state?.let { UiState.Data(it) } ?: UiState.Loading,
        loading = { SkeletonList(modifier.padding(top = topInset)) },
    ) { loaded ->
        TrackingContent(loaded, viewModel, onOpenTitle, onBookDetails, onOpenSettings, modifier, onOpenTrackerPage, topInset)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackingContent(
    s: TrackingUi,
    viewModel: ProfileTrackingViewModel,
    onOpenTitle: (Long) -> Unit,
    onBookDetails: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier,
    onOpenTrackerPage: ((TrackService, Long) -> Unit)?,
    topInset: Dp,
) {
    val context = LocalContext.current
    val redirectCopiedMessage = stringResource(SettingsR.string.set_track_copied, "Redirect URI")
    val mergedByTitleKey by viewModel.mergedByTitleKey.collectAsStateWithLifecycle()
    val remoteGroups by viewModel.remoteGroups.collectAsStateWithLifecycle()
    val directSearch by viewModel.directSearch.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf<TrackStatus?>(null) }
    val shown = remember(s, filter) { filter?.let { f -> s.titles.filter { it.has(f) } } ?: s.titles }
    var signOut by remember { mutableStateOf<TrackService?>(null) }
    var passwordService by remember { mutableStateOf<TrackService?>(null) }
    var noKey by remember { mutableStateOf<TrackService?>(null) }
    var editRemoteEntry by remember { mutableStateOf<TrackEntry?>(null) }
    val signedInServices = remember(s.accounts) { s.accounts.filter { it.signedIn }.map { it.service } }
    val onAccountClick: (TrackerAccount) -> Unit = { account ->
        val tracker = viewModel.tracker(account.service)
        when {
            account.signedIn -> signOut = account.service
            tracker.passwordLogin -> passwordService = account.service
            !tracker.configured() -> noKey = account.service
            else -> viewModel.startAuth(account.service) { Share.openUrl(context, it) }
        }
    }

    if (s.titles.isEmpty() && remoteGroups.isEmpty()) {
        BoxWithConstraints(modifier.fillMaxSize()) {
            val minViewport = (maxHeight - topInset - Dimens.s - navBarBottomPadding(Dimens.xl)).coerceAtLeast(0.dp)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = Dimens.l,
                        end = Dimens.l,
                        top = topInset + Dimens.s,
                        bottom = navBarBottomPadding(Dimens.xl),
                    )
                    .heightIn(min = minViewport),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                AccountsCard(
                    s = s,
                    busy = busy,
                    onSend = viewModel::sendPending,
                    onSyncAll = viewModel::syncLibrary,
                    onQuickAdd = { viewModel.openDirectAdd() },
                    onAccountClick = onAccountClick,
                )
                Box(
                    Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = stringResource(R.string.profile_track_empty),
                        message = stringResource(if (s.anySignedIn) R.string.profile_track_empty_hint else R.string.profile_track_empty_signed_out),
                        icon = Icons.Outlined.TrackChanges,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    } else {
        LazyColumn(
            modifier,
            contentPadding = PaddingValues(start = Dimens.l, end = Dimens.l, top = topInset + Dimens.s, bottom = navBarBottomPadding(Dimens.xl)),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            item(key = "accounts") {
                AccountsCard(
                    s = s,
                    busy = busy,
                    onSend = viewModel::sendPending,
                    onSyncAll = viewModel::syncLibrary,
                    onQuickAdd = { viewModel.openDirectAdd() },
                    onAccountClick = onAccountClick,
                )
            }
            val statuses = s.statuses
            if (statuses.size > 1 || filter != null) {
                item(key = "filters") {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        YomuFilterChip(
                            selected = filter == null,
                            onClick = { filter = null },
                            shape = CircleShape,
                            label = { Text(stringResource(R.string.profile_track_all, s.titles.size)) },
                        )
                        statuses.forEach { (status, n) ->
                            YomuFilterChip(
                                selected = filter == status,
                                onClick = { filter = if (filter == status) null else status },
                                shape = CircleShape,
                                label = { Text("${status.label()} · $n") },
                            )
                        }
                    }
                }
            }
            items(shown, key = { "${it.isBook}:${it.itemId}" }) { t ->
                val key = if (t.isBook) "b:${t.itemId}" else "c:${t.itemId}"
                val mergeInfo = mergedByTitleKey[key]
                TrackedTitleCard(
                    t = t,
                    accounts = s.accounts,
                    mergeInfo = mergeInfo,
                    busy = busy,
                    onOpenTrackerPage = onOpenTrackerPage,
                    onSync = mergeInfo?.group?.let { group -> { viewModel.syncGroup(group) } },
                ) { if (t.isBook) onBookDetails(t.itemId) else onOpenTitle(t.itemId) }
            }
            if (remoteGroups.isNotEmpty()) {
                item(key = "remote-header") {
                    Text(
                        stringResource(R.string.profile_track_remote_section),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = Dimens.s),
                    )
                }
                items(remoteGroups, key = { g -> "remote:${g.title}:${g.entries.joinToString { "${it.service.id}:${it.remoteId}" }}" }) { g ->
                    RemoteMergedGroupCard(
                        group = g,
                        busy = busy,
                        onSync = { viewModel.syncGroup(g) },
                        onEditEntry = { entry -> editRemoteEntry = entry },
                        onCopyUrl = { title, url ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText(title, url))
                            Toast.makeText(context, CatalogR.string.track_link_copied, Toast.LENGTH_SHORT).show()
                        },
                        onOpenTrackerPage = onOpenTrackerPage,
                    )
                }
            }
        }
    }

    directSearch?.let { searchState ->
        DirectTrackAddSheet(
            state = searchState,
            signedInServices = signedInServices,
            busy = busy,
            onSelectService = viewModel::selectDirectService,
            onSearch = viewModel::searchDirect,
            onSelectResult = viewModel::selectDirectResult,
            onSave = { service, entry -> viewModel.saveDirectEntry(service, entry) },
            onDismiss = viewModel::closeDirectAdd,
        )
    }
    editRemoteEntry?.let { entry ->
        DirectTrackEntryDialog(
            title = entry.title,
            service = entry.service,
            initialStatus = entry.status,
            initialChapters = entry.lastChapterRead.toInt(),
            totalChapters = entry.totalChapters,
            initialScore = entry.score.toInt(),
            busy = busy,
            onConfirm = { status, chapters, score ->
                editRemoteEntry = null
                viewModel.saveDirectEntry(
                    entry.service,
                    entry.copy(status = status, lastChapterRead = chapters.toFloat(), score = score.toFloat()),
                )
            },
            onDismiss = { editRemoteEntry = null },
        )
    }
    passwordService?.let { service ->
        var username by remember(service) { mutableStateOf("") }
        var password by remember(service) { mutableStateOf("") }
        fun dismiss() { username = ""; password = ""; passwordService = null }
        YomuDialog(
            onDismissRequest = { dismiss() },
            title = { Text(service.displayName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(stringResource(SettingsR.string.set_track_password_notice_service, service.displayName))
                    GlassTextField(
                        username,
                        { username = it },
                        label = { Text(stringResource(SettingsR.string.set_track_email)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    GlassTextField(
                        password,
                        { password = it },
                        label = { Text(stringResource(SettingsR.string.set_track_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                GlassButton(
                    accent = true,
                    enabled = username.isNotBlank() && password.isNotEmpty(),
                    onClick = { viewModel.loginWithPassword(context, service, username, password); dismiss() },
                ) { Text(stringResource(SettingsR.string.set_track_sign_in)) }
            },
            dismissButton = {
                val hide = LocalSheetDismiss.current ?: { dismiss() }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }
    signOut?.let { service ->
        ConfirmDialog(
            stringResource(SettingsR.string.set_track_sign_out),
            stringResource(SettingsR.string.set_track_sign_out_confirm, service.displayName),
            stringResource(SettingsR.string.set_track_sign_out),
            onConfirm = { viewModel.logout(service) },
            onDismiss = { signOut = null },
            destructive = true,
        )
    }
    noKey?.let { service ->
        val redirectUri = viewModel.tracker(service).redirectUri
        YomuDialog(
            onDismissRequest = { noKey = null },
            title = { Text(service.displayName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(stringResource(SettingsR.string.set_track_no_key, service.displayName, redirectUri))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        YomuAssistChip(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Redirect URI", redirectUri))
                                Toast.makeText(context, redirectCopiedMessage, Toast.LENGTH_SHORT).show()
                            },
                            label = { Text(stringResource(SettingsR.string.set_track_copy_redirect)) },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp)) },
                        )
                        YomuAssistChip(
                            onClick = { Share.openUrl(context, service.developerUrl) },
                            label = { Text(stringResource(SettingsR.string.set_track_open_site)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp)) },
                        )
                    }
                }
            },
            confirmButton = {
                GlassButton(accent = true, onClick = { noKey = null; onOpenSettings() }) {
                    Text(stringResource(SettingsR.string.set_track_enter_key))
                }
            },
            dismissButton = {
                val hide = LocalSheetDismiss.current ?: { noKey = null }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountsCard(
    s: TrackingUi,
    busy: Boolean,
    onSend: () -> Unit,
    onSyncAll: () -> Unit,
    onQuickAdd: () -> Unit,
    onAccountClick: (TrackerAccount) -> Unit,
) {
    YomuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.yomuAnimateContentSize().padding(vertical = Dimens.m)) {
            Text(
                stringResource(R.string.profile_track_accounts),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
            )
            s.accounts.forEachIndexed { idx, a ->
                if (idx > 0) SheetRowDivider()
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { onAccountClick(a) }
                        .heightIn(min = 56.dp)
                        .padding(horizontal = Dimens.l, vertical = Dimens.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    Box(
                        Modifier.size(36.dp)
                            .glassFinish(GlassFinishRole.Tool, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.TrackChanges,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (a.signedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(a.service.displayName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Surface(
                        shape = CircleShape,
                        color = if (a.signedIn) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (a.signedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Text(
                            when {
                                a.signedIn && !a.userName.isNullOrBlank() -> a.userName
                                a.signedIn -> stringResource(R.string.profile_track_signed_in)
                                else -> stringResource(R.string.profile_track_signed_out)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Icon(
                        ActionIcons.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (s.anySignedIn) {
                var wasBusy by remember { mutableStateOf(false) }
                var synced by remember { mutableStateOf(false) }
                LaunchedEffect(busy) {
                    if (wasBusy && !busy) {
                        synced = true
                        kotlinx.coroutines.delay(1500L)
                        synced = false
                    }
                    wasBusy = busy
                }
                val syncIconState = when {
                    busy -> 1
                    synced -> 2
                    else -> 0
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.l, top = Dimens.s),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    YomuSecondaryButton(onClick = onQuickAdd, enabled = !busy) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(Dimens.xs))
                        Text(stringResource(R.string.profile_track_quick_add))
                    }
                    YomuSecondaryButton(onClick = onSyncAll, enabled = !busy) {
                        AnimatedContent(
                            targetState = syncIconState,
                            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.8f)) },
                            label = "tracking-sync-all-icon",
                        ) { target ->
                            when (target) {
                                1 -> ExpressiveLoadingIndicator(Modifier.size(18.dp))
                                2 -> Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                else -> Icon(Icons.Outlined.Sync, null, Modifier.size(18.dp))
                            }
                        }
                        Spacer(Modifier.width(Dimens.xs))
                        Text(stringResource(R.string.profile_track_sync_all))
                    }
                }
            }
            if (s.pending > 0) {
                Row(Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.l, top = Dimens.s), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CloudOff, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(Dimens.s))
                    Text(
                        pluralStringResource(R.plurals.profile_track_pending, s.pending, s.pending),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    YomuSecondaryButton(onClick = onSend, enabled = !busy && s.anySignedIn) { Text(stringResource(R.string.profile_track_send)) }
                }
            }
        }
    }
}

@Composable
private fun TrackedTitleCard(
    t: TrackedTitle,
    accounts: List<TrackerAccount>,
    mergeInfo: TrackedMergeInfo?,
    busy: Boolean,
    onOpenTrackerPage: ((TrackService, Long) -> Unit)?,
    onSync: (() -> Unit)?,
    onClick: () -> Unit,
) {
    YomuCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(Dimens.m), verticalAlignment = Alignment.Top) {
            Box(Modifier.width(48.dp)) {
                CoverImage(t.cover, t.title, Modifier.fillMaxWidth())
                CoverTypeBadge(
                    icon = workTypeIcon(isManga = !t.isBook),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp),
                    compact = true,
                )
            }
            Spacer(Modifier.width(Dimens.m))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                t.entries.forEach { e ->
                    val service = TrackService.of(e.service)
                    val signedIn = accounts.firstOrNull { it.service == service }?.signedIn == true
                    val openPage: (() -> Unit)? = if (onOpenTrackerPage != null && (service == TrackService.ANILIST || service == TrackService.MYANIMELIST)) {
                        { onOpenTrackerPage(service, e.remoteId) }
                    } else null
                    EntryLine(service?.displayName ?: "#${e.service}", e, signedIn, openPage)
                }
                if (mergeInfo != null && (mergeInfo.outOfSync || mergeInfo.missingOn.isNotEmpty())) {
                    MergeStatusRow(
                        outOfSync = mergeInfo.outOfSync,
                        missingOn = mergeInfo.missingOn,
                        busy = busy,
                        onSync = onSync,
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteMergedGroupCard(
    group: TrackerLibraryGroup,
    busy: Boolean,
    onSync: () -> Unit,
    onEditEntry: (TrackEntry) -> Unit,
    onCopyUrl: (String, String) -> Unit,
    onOpenTrackerPage: ((TrackService, Long) -> Unit)?,
) {
    YomuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Text(group.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            group.entries.forEach { entry ->
                val open: (() -> Unit)? = if (onOpenTrackerPage != null && (entry.service == TrackService.ANILIST || entry.service == TrackService.MYANIMELIST || entry.service == TrackService.SHIKIMORI)) {
                    { onOpenTrackerPage(entry.service, entry.remoteId) }
                } else null
                Row(
                    modifier = if (open == null) Modifier.fillMaxWidth().padding(vertical = Dimens.xs)
                    else Modifier.fillMaxWidth().heightIn(min = Dimens.touch).clickable(onClick = open).padding(vertical = Dimens.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(entry.service.displayName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    val chapters = if (entry.totalChapters > 0) {
                        stringResource(CatalogR.string.track_chapters_of, entry.lastChapterRead.toInt(), entry.totalChapters)
                    } else {
                        stringResource(CatalogR.string.track_chapters, entry.lastChapterRead.toInt())
                    }
                    Text(
                        " · ${entry.status.label()} · $chapters",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (entry.score > 0f) {
                        Spacer(Modifier.width(Dimens.xs))
                        Icon(YomuStar, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatTrackScore(entry.score), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (entry.url.isNotBlank()) {
                        GlassIconButton(onClick = { onCopyUrl(entry.title.ifBlank { group.title }, entry.url) }) {
                            Icon(Icons.Outlined.ContentCopy, stringResource(CatalogR.string.track_copy_link), Modifier.size(18.dp))
                        }
                    }
                    GlassIconButton(onClick = { onEditEntry(entry) }, enabled = !busy) {
                        Icon(Icons.Outlined.Edit, stringResource(CatalogR.string.track_edit_entry), Modifier.size(18.dp))
                    }
                }
            }
            if (group.outOfSync || group.missingOn.isNotEmpty()) {
                MergeStatusRow(
                    outOfSync = group.outOfSync,
                    missingOn = group.missingOn,
                    busy = busy,
                    onSync = onSync,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DirectTrackAddSheet(
    state: DirectTrackSearchState,
    signedInServices: List<TrackService>,
    busy: Boolean,
    onSelectService: (TrackService) -> Unit,
    onSearch: (String) -> Unit,
    onSelectResult: (TrackSearchResult?) -> Unit,
    onSave: (TrackService, TrackEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable(state.service) { mutableStateOf(state.query) }
    YomuSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            SheetTitle(stringResource(R.string.profile_track_quick_add))
            if (signedInServices.size > 1) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = Dimens.l),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    signedInServices.forEach { svc ->
                        YomuFilterChip(
                            selected = state.service == svc,
                            onClick = { onSelectService(svc) },
                            shape = CircleShape,
                            label = { Text(svc.displayName) },
                        )
                    }
                }
            }
            SearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(CoreR.string.search),
                onSearch = { onSearch(query) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
            )
            when {
                state.loading -> Box(Modifier.fillMaxWidth().padding(Dimens.xl), contentAlignment = Alignment.Center) {
                    ExpressiveLoadingIndicator()
                }
                state.error != null -> Text(
                    errorMessage(state.error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = Dimens.l),
                )
                state.results == null -> Text(
                    stringResource(R.string.profile_track_quick_add_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                )
                state.results.isEmpty() -> Text(
                    stringResource(CatalogR.string.track_no_results),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                )
                else -> LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    contentPadding = PaddingValues(horizontal = Dimens.l),
                ) {
                    items(state.results, key = { it.remoteId }) { r ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = Dimens.touch)
                                .clickable { onSelectResult(r) }
                                .padding(vertical = Dimens.s),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverImage(r.coverUrl, r.title, Modifier.size(width = 44.dp, height = 62.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                r.altTitle?.takeIf { it.isNotBlank() && it != r.title }?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                val meta = r.metadataSummary()
                                if (meta.isNotEmpty()) {
                                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    state.selected?.let { result ->
        DirectTrackEntryDialog(
            title = result.title,
            service = state.service,
            initialStatus = TrackStatus.COMPLETED,
            initialChapters = result.totalChapters.coerceAtLeast(0),
            totalChapters = result.totalChapters,
            initialScore = 0,
            busy = busy,
            onConfirm = { status, chapters, score ->
                onSave(
                    state.service,
                    TrackEntry(
                        service = state.service,
                        remoteId = result.remoteId,
                        title = result.title,
                        url = result.url,
                        status = status,
                        score = score.toFloat(),
                        lastChapterRead = chapters.toFloat(),
                        totalChapters = result.totalChapters,
                    ),
                )
            },
            onDismiss = { onSelectResult(null) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DirectTrackEntryDialog(
    title: String,
    service: TrackService,
    initialStatus: TrackStatus,
    initialChapters: Int,
    totalChapters: Int,
    initialScore: Int,
    busy: Boolean,
    onConfirm: (TrackStatus, Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var status by remember(title, service) { mutableStateOf(initialStatus) }
    var chaptersText by remember(title, service) { mutableStateOf(initialChapters.toString()) }
    var score by remember(title, service) { mutableStateOf(initialScore) }

    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Text(service.displayName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    TrackStatus.entries.forEach { s ->
                        YomuFilterChip(
                            selected = status == s,
                            onClick = {
                                status = s
                                if (s == TrackStatus.COMPLETED && totalChapters > 0) {
                                    chaptersText = totalChapters.toString()
                                }
                            },
                            label = { Text(s.label()) },
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    GlassTextField(
                        value = chaptersText,
                        onValueChange = { chaptersText = it.filter(Char::isDigit) },
                        label = {
                            Text(
                                if (totalChapters > 0) stringResource(CatalogR.string.track_chapters_read) + " / $totalChapters"
                                else stringResource(CatalogR.string.track_chapters_read),
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    if (totalChapters > 0) {
                        YomuAssistChip(
                            onClick = {
                                chaptersText = totalChapters.toString()
                                status = TrackStatus.COMPLETED
                            },
                            label = { Text(stringResource(CatalogR.string.track_all_chapters, totalChapters)) },
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    for (n in 0..10) {
                        YomuFilterChip(
                            selected = score == n,
                            onClick = { score = n },
                            label = { Text(if (n == 0) "—" else n.toString()) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            GlassButton(
                accent = true,
                enabled = !busy,
                onClick = {
                    val ch = chaptersText.toIntOrNull()?.coerceAtLeast(0)?.let { n ->
                        if (totalChapters > 0) n.coerceAtMost(totalChapters) else n
                    } ?: 0
                    onConfirm(status, ch, score)
                },
            ) { Text(stringResource(CoreR.string.ok)) }
        },
        dismissButton = {
            YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MergeStatusRow(
    outOfSync: Boolean,
    missingOn: Set<TrackService>,
    busy: Boolean,
    onSync: (() -> Unit)?,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        modifier = Modifier.padding(top = Dimens.xs),
    ) {
        if (outOfSync) {
            StatusBadge(
                label = stringResource(R.string.profile_track_out_of_sync),
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
        missingOn.forEach { service ->
            StatusBadge(
                label = stringResource(R.string.profile_track_missing_on, service.displayName),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        if (onSync != null) {
            YomuTextButton(
                onClick = onSync,
                enabled = !busy,
                contentPadding = PaddingValues(horizontal = Dimens.s, vertical = 0.dp),
            ) {
                Icon(Icons.Outlined.Sync, null, Modifier.size(16.dp))
                Spacer(Modifier.width(Dimens.xs))
                Text(stringResource(R.string.profile_track_sync_one))
            }
        }
    }
}

@Composable
private fun StatusBadge(
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = Dimens.s, vertical = 4.dp),
        )
    }
}

@Composable
private fun EntryLine(service: String, e: TrackEntity, signedIn: Boolean, onOpenPage: (() -> Unit)?) {
    val read = e.lastChapterRead.toInt()
    val chapters = if (e.totalChapters > 0) stringResource(CatalogR.string.track_chapters_of, read, e.totalChapters) else stringResource(CatalogR.string.track_chapters, read)
    Row(
        modifier = if (onOpenPage == null) Modifier.padding(vertical = Dimens.xs)
        else Modifier.fillMaxWidth().heightIn(min = Dimens.touch).clickable(onClick = onOpenPage).padding(vertical = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(service, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            if (e.libraryId == TrackerManager.NEEDS_REMOTE_REFRESH)
                " · " + stringResource(if (signedIn) CatalogR.string.track_refresh_required else CatalogR.string.track_sign_in_refresh)
            else " · ${TrackStatus.of(e.status).label()} · $chapters",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (e.score > 0) {
            Spacer(Modifier.width(Dimens.s))
            Icon(YomuStar, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatTrackScore(e.score), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (e.pending) {
            Spacer(Modifier.width(Dimens.s))
            Icon(
                Icons.Outlined.CloudOff,
                stringResource(if (signedIn) CatalogR.string.track_not_sent else CatalogR.string.track_not_sent_signed_out),
                Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun eventMessage(context: Context, e: TrackingEvent): String = when (e) {
    is TrackingEvent.Refreshed -> when {
        e.failed == 0 -> context.getString(R.string.profile_track_refreshed)
        else -> context.resources.getQuantityString(R.plurals.profile_track_refresh_failed, e.failed, e.failed, e.error?.let { errorMessage(context, it) }.orEmpty())
    }
    is TrackingEvent.Sent -> if (e.left == 0) {
        context.getString(R.string.profile_track_sent)
    } else {
        context.resources.getQuantityString(R.plurals.profile_track_left, e.left, e.left)
    }
    is TrackingEvent.Synced -> syncSummaryMessage(context, e.summary)
    is TrackingEvent.Message -> context.getString(e.resId)
    is TrackingEvent.Failure -> errorMessage(context, e.error)
}

private fun syncSummaryMessage(context: Context, summary: TrackerSyncSummary): String {
    val res = context.resources
    val parts = buildList {
        if (summary.updated > 0) add(res.getQuantityString(R.plurals.profile_track_sync_updated, summary.updated, summary.updated))
        if (summary.created > 0) add(res.getQuantityString(R.plurals.profile_track_sync_created, summary.created, summary.created))
        if (summary.skippedAmbiguous > 0) {
            add(res.getQuantityString(R.plurals.profile_track_sync_skipped, summary.skippedAmbiguous, summary.skippedAmbiguous))
        }
        if (summary.failures.isNotEmpty()) {
            add(res.getQuantityString(R.plurals.profile_track_sync_errors, summary.failures.size, summary.failures.size))
        }
    }
    return if (parts.isEmpty()) context.getString(R.string.profile_track_sync_up_to_date) else parts.joinToString(" · ")
}
