package app.yomu.feature.catalog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Person
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.YomuStar
import app.yomu.core.ui.components.DroppedGlyph
import app.yomu.core.ui.components.ReadingGlyph
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.TrackChanges
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.Share
import app.yomu.core.common.TimeFormat
import app.yomu.core.database.TrackEntity
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.ToolbarPill
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.tracking.TrackerManager
import app.yomu.domain.tracking.MatchReason
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackMatch
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import app.yomu.core.ui.R as CoreR

/** The "link a title" search of one service. */
data class TrackSearchState(
    val service: TrackService,
    val query: String,
    val loading: Boolean = false,
    val results: List<TrackSearchResult>? = null,
    val error: Throwable? = null,
    /** The ranking of [results] against this title (C2): shown first, with its reason. */
    val match: TrackMatch? = null,
)

/** Shared editor for online titles and local books; the host owns persistence and errors. */
interface TrackingViewModel {
    val tracks: StateFlow<List<TrackEntity>>
    val trackerVersion: StateFlow<Int>
    val trackSearch: StateFlow<TrackSearchState?>
    val localFile: Boolean get() = false
    fun trackerSignedIn(service: TrackService): Boolean
    fun trackerAccountName(service: TrackService): String? = null
    fun trackerAccountId(service: TrackService): Long
    fun refreshTracks(): Job
    fun openTrackSearch(service: TrackService)
    fun closeTrackSearch()
    fun searchTrack(query: String)
    fun bindTrack(result: TrackSearchResult): Job
    fun updateTrack(track: TrackEntity, transform: (TrackEntry) -> TrackEntry): Job
    fun unbindTrack(track: TrackEntity, removeRemote: Boolean): Job

    /** "The furthest progress wins" (D2): reads the services and moves the lagging ones to the maximum. */
    fun alignTrackProgress(): Job? = null
}

/** "Tracking" button of the title page: the number of linked services when there are any. */
@Composable
fun TrackingButton(count: Int, onClick: () -> Unit) {
    ToolbarPill(
        icon = Icons.Outlined.TrackChanges,
        label = if (count > 0) stringResource(R.string.track_button_n, count) else stringResource(R.string.track_button),
        onClick = onClick,
    )
}

/**
 * The one-time, non-blocking hint after a first read chapter of a title without a link (C2): link now, later (a week)
 * or never for this title. It never covers the reading actions and disappears once a tracker is linked.
 */
@Composable
fun TrackPromptCard(onLink: () -> Unit, onLater: () -> Unit, onNever: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
    ) {
        Column(Modifier.padding(start = Dimens.l, end = Dimens.l, top = Dimens.m, bottom = Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Icon(Icons.Outlined.TrackChanges, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(
                    stringResource(R.string.track_prompt_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Text(
                stringResource(R.string.track_prompt_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.xs, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                YomuSecondaryButton(onClick = onNever) {
                    Text(stringResource(R.string.track_prompt_never))
                }
                YomuSecondaryButton(onClick = onLater) {
                    Text(stringResource(R.string.track_prompt_later))
                }
                GlassButton(accent = true, onClick = onLink) { Text(stringResource(R.string.track_prompt_link)) }
            }
        }
    }
}

/** Name of the status in the user's list (also the profile's Tracking tab). */
@Composable
fun TrackStatus.label(): String = stringResource(
    when (this) {
        TrackStatus.READING -> R.string.track_status_reading
        TrackStatus.PLAN_TO_READ -> R.string.track_status_plan
        TrackStatus.COMPLETED -> R.string.track_status_completed
        TrackStatus.ON_HOLD -> R.string.track_status_on_hold
        TrackStatus.DROPPED -> R.string.track_status_dropped
        TrackStatus.REREADING -> R.string.track_status_rereading
    },
)

/** The title's entries on every tracking service: link, edit status, chapters and score, unlink. */
@Composable
fun TrackingSheet(
    viewModel: TrackingViewModel,
    onDismiss: () -> Unit,
    /** Opens the service's own title page inside Yomu (C3); absent in hosts that cannot navigate. */
    onOpenTrackerPage: ((TrackService, Long) -> Unit)? = null,
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val version by viewModel.trackerVersion.collectAsStateWithLifecycle()
    val search by viewModel.trackSearch.collectAsStateWithLifecycle()
    var unlink by remember { mutableStateOf<TrackEntity?>(null) }
    var aligning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { viewModel.refreshTracks() }

    YomuSheet(onDismiss = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Dimens.l)) {
            SheetTitle(stringResource(R.string.track_title))
            if (tracks.isNotEmpty() && !viewModel.localFile) {
                // D2: the furthest value of Yomu and the linked services moves the laggards; a manual run shows what
                // happened instead of silently changing entries.
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dimens.touch).padding(horizontal = Dimens.l, vertical = Dimens.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    Text(
                        stringResource(R.string.track_align_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    YomuSecondaryButton(
                        onClick = {
                            aligning = true
                            scope.launch {
                                try {
                                    viewModel.alignTrackProgress()?.join()
                                } finally {
                                    aligning = false
                                }
                            }
                        },
                        enabled = !aligning,
                    ) {
                        if (aligning) ExpressiveLoadingIndicator(Modifier.size(16.dp))
                        else Text(stringResource(R.string.track_align_action))
                    }
                }
            }
            if (viewModel.localFile) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                ) {
                    Row(
                        Modifier.padding(horizontal = Dimens.m, vertical = Dimens.m),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                    ) {
                        Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            stringResource(R.string.track_local_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            var anySignedIn = false
            val unlinked = mutableListOf<Triple<TrackService, Boolean, String>>()
            TrackService.entries.forEach { service ->
                val signedIn = remember(version, service) { viewModel.trackerSignedIn(service) }
                val accountId = remember(version, service) { viewModel.trackerAccountId(service) }
                val account = if (signedIn) {
                    remember(version, service) { viewModel.trackerAccountName(service)?.trim()?.takeIf { it.isNotEmpty() } }
                        ?: accountId.takeIf { it > 0 }?.let { stringResource(R.string.track_account_id, it) }
                        ?: stringResource(R.string.track_signed_in)
                } else {
                    stringResource(R.string.track_signed_out)
                }
                if (signedIn) anySignedIn = true
                val track = tracks.firstOrNull { it.service == service.id }
                if (track != null) {
                    TrackCard(
                        service, track, signedIn, accountId, account, viewModel,
                        onUnlink = { unlink = track },
                        onOpenPage = onOpenTrackerPage?.takeIf { service in setOf(TrackService.ANILIST, TrackService.MYANIMELIST, TrackService.SHIKIMORI) }
                            ?.let { open -> { open(service, track.remoteId) } },
                    )
                } else {
                    unlinked += Triple(service, signedIn, account)
                }
            }
            if (unlinked.isNotEmpty()) {
                SettingsGroup {
                    unlinked.sortedByDescending { it.second }.forEachIndexed { idx, (service, signedIn, account) ->
                        if (idx > 0) {
                            HorizontalDivider(
                                Modifier.padding(horizontal = Dimens.l),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f),
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = Dimens.m, vertical = Dimens.s),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                        ) {
                            Icon(
                                if (signedIn) Icons.Outlined.TrackChanges else Icons.Outlined.Person,
                                null,
                                Modifier.size(24.dp),
                                tint = if (signedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(service.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                Text(
                                    account,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (signedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (signedIn) {
                                GlassButton(accent = true, onClick = { viewModel.openTrackSearch(service) }) {
                                    Text(stringResource(R.string.track_link))
                                }
                            }
                        }
                    }
                }
            }
            if (!anySignedIn) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                ) {
                    Text(
                        stringResource(R.string.track_sign_in_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Dimens.m, vertical = Dimens.m),
                    )
                }
            }
        }
    }

    search?.let { TrackSearchDialog(it, viewModel) }
    unlink?.let { track ->
        val service = TrackService.of(track.service)
        var remote by rememberSaveable { mutableStateOf(false) }
        YomuDialog(
            onDismissRequest = { unlink = null },
            title = { Text(stringResource(R.string.track_unlink)) },
            text = {
                Column {
                    Text(stringResource(R.string.track_unlink_text, service?.displayName.orEmpty()))
                    if (service != null && viewModel.trackerSignedIn(service)) {
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { remote = !remote }.padding(top = Dimens.s),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            YomuCheckbox(checked = remote, onCheckedChange = { remote = it })
                            Text(stringResource(R.string.track_unlink_remote, service.displayName))
                        }
                    }
                }
            },
            confirmButton = {
                GlassButton(destructive = true, onClick = { viewModel.unbindTrack(track, remote); unlink = null }) {
                    Text(stringResource(R.string.track_unlink))
                }
            },
            dismissButton = { YomuSecondaryButton(onClick = { unlink = null }) { Text(stringResource(CoreR.string.cancel)) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackCard(
    service: TrackService,
    track: TrackEntity,
    signedIn: Boolean,
    accountId: Long,
    account: String,
    viewModel: TrackingViewModel,
    onUnlink: () -> Unit,
    onOpenPage: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val linkCopiedMessage = stringResource(R.string.track_link_copied)
    var statusMenu by remember { mutableStateOf(false) }
    var scoreMenu by remember { mutableStateOf(false) }
    var chaptersDialog by remember { mutableStateOf(false) }
    val status = TrackStatus.of(track.status)
    YomuCard(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
    ) {
        Column(Modifier.padding(start = Dimens.l, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.m)) {
            // Keep the title and actions in a stable two-column layout. The previous unbounded
            // row let three icon buttons squeeze the title on narrow phones and made the card
            // header look like one continuous action strip.
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(service.displayName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(
                        track.accountId?.takeIf { it > 0 && it != accountId }?.let {
                            stringResource(R.string.track_account_id, it)
                        } ?: account,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(track.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (track.url.isNotBlank()) {
                        GlassIconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText(track.title, track.url))
                                Toast.makeText(context, linkCopiedMessage, Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Icon(Icons.Outlined.ContentCopy, stringResource(R.string.track_copy_link))
                        }
                        GlassIconButton(onClick = { Share.openUrl(context, track.url) }) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.track_open))
                        }
                    }
                    if (onOpenPage != null) {
                        GlassIconButton(onClick = onOpenPage) {
                            Icon(Icons.Outlined.Info, stringResource(R.string.tracker_page_open))
                        }
                    }
                    GlassIconButton(onClick = onUnlink) { Icon(Icons.Outlined.LinkOff, stringResource(R.string.track_unlink)) }
                }
            }
            if (track.libraryId == TrackerManager.NEEDS_REMOTE_REFRESH) {
                Text(stringResource(if (signedIn) R.string.track_refresh_required else R.string.track_sign_in_refresh),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (signedIn) YomuSecondaryButton(onClick = { viewModel.refreshTracks() }) { Text(stringResource(R.string.track_refresh_action)) }
            } else FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                maxItemsInEachRow = 2,
                modifier = Modifier.padding(end = Dimens.m),
            ) {
                Box {
                    YomuAssistChip(
                        onClick = { statusMenu = true },
                        label = { Text(status.label()) },
                        leadingIcon = { Icon(Icons.Outlined.TrackChanges, null, Modifier.size(18.dp)) },
                    )
                    YomuDropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                        TrackStatus.entries.forEach { s ->
                            YomuMenuItem(text = s.label(), selected = status == s, icon = when (s) {
                                TrackStatus.READING -> ReadingGlyph
                                TrackStatus.PLAN_TO_READ -> Icons.Filled.Schedule
                                TrackStatus.COMPLETED -> Icons.Filled.CheckCircle
                                TrackStatus.ON_HOLD -> Icons.Filled.PauseCircle
                                TrackStatus.DROPPED -> DroppedGlyph
                                TrackStatus.REREADING -> Icons.Filled.Replay
                            }, onClick = {
                                statusMenu = false
                                if (s != status) viewModel.updateTrack(track) { e -> e.copy(status = s) }
                            })
                        }
                    }
                }
                val read = track.lastChapterRead.toInt()
                YomuAssistChip(
                    onClick = { chaptersDialog = true },
                    label = {
                        Text(
                            if (track.totalChapters > 0) stringResource(R.string.track_chapters_of, read, track.totalChapters)
                            else stringResource(R.string.track_chapters, read),
                        )
                    },
                    leadingIcon = { Icon(ActionIcons.Book, null, Modifier.size(18.dp)) },
                )
                val canIncrement = track.totalChapters <= 0 || read < track.totalChapters
                if (canIncrement) {
                    YomuAssistChip(
                        onClick = {
                            val next = (read + 1).let { n ->
                                if (track.totalChapters > 0) n.coerceAtMost(track.totalChapters) else n
                            }
                            viewModel.updateTrack(track) { e ->
                                val completed = e.totalChapters > 0 && next >= e.totalChapters
                                e.copy(
                                    lastChapterRead = next.toFloat(),
                                    status = if (completed) TrackStatus.COMPLETED
                                    else if (e.status == TrackStatus.PLAN_TO_READ) TrackStatus.READING
                                    else e.status,
                                )
                            }
                        },
                        label = { Text("+1") },
                    )
                }
                Box {
                    YomuAssistChip(
                        onClick = { scoreMenu = true },
                        label = {
                            Text(
                                if (track.score > 0) formatTrackScore(track.score, TimeFormat.numberLocale(LocalContext.current))
                                else stringResource(R.string.track_no_score),
                            )
                        },
                        leadingIcon = { Icon(YomuStar, null, Modifier.size(18.dp)) },
                    )
                    YomuDropdownMenu(expanded = scoreMenu, onDismissRequest = { scoreMenu = false }) {
                        for (n in 10 downTo 0) {
                            YomuMenuItem(
                                text = if (n == 0) stringResource(R.string.track_no_score) else n.toString(),
                                selected = track.score == n.toFloat(),
                                onClick = {
                                    scoreMenu = false
                                    viewModel.updateTrack(track) { e -> e.copy(score = n.toFloat()) }
                                },
                            )
                        }
                    }
                }
            }
            if (track.pending) {
                Row(Modifier.padding(top = Dimens.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    Icon(Icons.Outlined.CloudOff, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(
                            when {
                                track.accountId == null -> R.string.track_not_sent_unknown_account
                                !signedIn -> R.string.track_not_sent_signed_out
                                track.accountId != accountId -> R.string.track_not_sent_other_account
                                else -> R.string.track_not_sent
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (chaptersDialog) {
        var chapterText by remember(track.id, track.lastChapterRead) { mutableStateOf(track.lastChapterRead.toInt().toString()) }
        YomuDialog(
            onDismissRequest = { chaptersDialog = false },
            title = { Text(stringResource(R.string.track_chapters_read)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    GlassTextField(
                        value = chapterText,
                        onValueChange = { chapterText = it.filter(Char::isDigit) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (track.totalChapters > 0) {
                        YomuAssistChip(
                            onClick = {
                                chapterText = track.totalChapters.toString()
                                viewModel.updateTrack(track) { e ->
                                    e.copy(
                                        lastChapterRead = track.totalChapters.toFloat(),
                                        status = TrackStatus.COMPLETED,
                                    )
                                }
                                chaptersDialog = false
                            },
                            label = { Text(stringResource(R.string.track_all_chapters, track.totalChapters)) },
                        )
                    }
                }
            },
            confirmButton = {
                GlassButton(
                    accent = true,
                    onClick = {
                        chapterText.toIntOrNull()?.takeIf { it >= 0 }?.let { n ->
                            val max = track.totalChapters.takeIf { it > 0 } ?: Int.MAX_VALUE
                            val clamped = n.coerceAtMost(max)
                            viewModel.updateTrack(track) { e ->
                                val completed = e.totalChapters > 0 && clamped >= e.totalChapters
                                e.copy(
                                    lastChapterRead = clamped.toFloat(),
                                    status = if (completed) TrackStatus.COMPLETED else e.status,
                                )
                            }
                        }
                        chaptersDialog = false
                    },
                ) { Text(stringResource(CoreR.string.ok)) }
            },
            dismissButton = {
                YomuSecondaryButton(onClick = { chaptersDialog = false }) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }
}

/** A score of 0–10 without a needless ".0". */
fun formatTrackScore(score: Float, locale: java.util.Locale = java.util.Locale.US): String =
    if (score % 1f == 0f) score.toInt().toString() else "%.1f".format(locale, score)

@Composable
private fun TrackSearchDialog(state: TrackSearchState, viewModel: TrackingViewModel) {
    var query by rememberSaveable(state.service) { mutableStateOf(state.query) }
    YomuDialog(
        onDismissRequest = viewModel::closeTrackSearch,
        title = { Text(stringResource(R.string.track_link_on, state.service.displayName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                SearchField(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(CoreR.string.search),
                    onSearch = { viewModel.searchTrack(query) },
                    modifier = Modifier.fillMaxWidth(),
                )
                val results = state.results
                when {
                    state.loading -> Box(Modifier.fillMaxWidth().padding(Dimens.l), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
                    state.error != null -> Text(errorMessage(state.error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    results == null -> Unit
                    results.isEmpty() -> Text(stringResource(R.string.track_no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> {
                        // The best hit is first and says why; close rivals stay a choice, never an automatic link.
                        val match = state.match
                        val automatic = match?.automatic == true
                        val best = match?.best
                        if (best != null) {
                            Text(
                                stringResource(
                                    if (automatic) R.string.track_best_match else R.string.track_choose_manually,
                                    best.result.title,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (automatic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            best.reasons.firstOrNull()?.let { reason ->
                                Text(stringResource(reason.label()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                            items(results, key = { it.remoteId }) { r ->
                                TrackResultRow(r, best = r.remoteId == match?.best?.result?.remoteId) { viewModel.bindTrack(r) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { YomuSecondaryButton(onClick = viewModel::closeTrackSearch) { Text(stringResource(CoreR.string.cancel)) } },
    )
}

@Composable
private fun TrackResultRow(result: TrackSearchResult, best: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.touch)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Dimens.s),
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(result.coverUrl, result.title, Modifier.size(width = 44.dp, height = 62.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                Text(
                    result.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (best) {
                    Text(
                        stringResource(R.string.track_best_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            result.altTitle?.takeIf { it.isNotBlank() && it != result.title }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val meta = listOfNotNull(
                result.format?.takeIf { it.isNotBlank() },
                result.year?.toString(),
                result.totalChapters.takeIf { it > 0 }?.let { stringResource(R.string.track_result_chapters, it) },
                result.score?.takeIf { it > 0f }?.let { "%.1f".format(java.util.Locale.ROOT, it / 10f) },
                result.publishing?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Why the matcher put a candidate first, in the reader's words. */
@Composable
internal fun MatchReason.label(): Int = when (this) {
    MatchReason.EXTERNAL_ID -> R.string.track_match_id
    MatchReason.EXACT_TITLE -> R.string.track_match_exact
    MatchReason.ALT_TITLE -> R.string.track_match_alt
    MatchReason.TITLE_IN_TITLE -> R.string.track_match_inside
    MatchReason.TITLE_WORDS -> R.string.track_match_words
    MatchReason.SAME_YEAR -> R.string.track_match_year
    MatchReason.SAME_TYPE -> R.string.track_match_type
    MatchReason.SAME_COUNTRY -> R.string.track_match_country
    MatchReason.COUNTRY_CONFLICT -> R.string.track_match_type_conflict
    MatchReason.GENRE_CONFLICT -> R.string.track_match_type_conflict
    MatchReason.SHARED_TAGS -> R.string.track_match_tags
    MatchReason.TYPE_CONFLICT -> R.string.track_match_type_conflict
    MatchReason.YEAR_GAP -> R.string.track_match_year_gap
    MatchReason.DIFFERENT_WORK -> R.string.track_match_different
}
