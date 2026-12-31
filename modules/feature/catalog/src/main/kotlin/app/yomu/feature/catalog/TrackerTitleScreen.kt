package app.yomu.feature.catalog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.ui.text.input.KeyboardType
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.domain.tracking.TrackStatus
import app.yomu.core.ui.components.ExpandChevronIcon
import app.yomu.core.ui.components.yomuAnimateContentSize
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.YomuStar
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import kotlinx.coroutines.launch
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.YomuPullToRefresh
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import app.yomu.core.ui.components.YomuSecondaryButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.TimeFormat
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.coverPlaceholderColor
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.model.TrackerPerson
import app.yomu.domain.model.TrackerRecommendation
import app.yomu.domain.model.TrackerSection
import app.yomu.domain.model.TrackerTitleDetails
import app.yomu.domain.tracking.TrackService
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.yomu.core.ui.R as CoreR

/**
 * The public page of a tracker title (C3): what the service shows to everyone, the reader's own entry when signed in,
 * and the provider's characters, staff and recommendations. "Open in Yomu" appears only for a confirmed local link;
 * otherwise the reader can look for a source of the same title.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackerTitleScreen(
    viewModel: TrackerTitleViewModel,
    onBack: () -> Unit,
    onOpenLocal: (Long) -> Unit,
    onOpenTrackerTitle: (TrackService, Long) -> Unit,
    onFindSource: (String) -> Unit,
    onOpenWeb: (String) -> Unit,
    onOpenLocalBook: ((Long) -> Unit)? = null,
) {
    val state by viewModel.details.collectAsStateWithLifecycle()
    val characters by viewModel.characters.collectAsStateWithLifecycle()
    val staff by viewModel.staff.collectAsStateWithLifecycle()
    val recommendations by viewModel.recommendations.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val savingTrack by viewModel.savingTrack.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val backdrop = rememberHazeState()

    Scaffold(
        contentWindowInsets = topLevelContentInsets(),
        topBar = {
            GlassTopBarBackground(backdrop) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = { TopBarTitle(viewModel.service.displayName) },
                    navigationIcon = {
                        GlassIconButton(onClick = onBack) { Icon(ActionIcons.Back, stringResource(CoreR.string.back)) }
                    },
                )
            }
        },
    ) { padding ->
        TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(backdrop), drawBehindTopBar = true) {
            when (val s = state) {
                TrackerDetailsState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
                is TrackerDetailsState.Failed -> Column(
                    Modifier.fillMaxSize().padding(top = padding.calculateTopPadding() + Dimens.l, start = Dimens.l, end = Dimens.l),
                    verticalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    Text(errorMessage(context, s.error), color = MaterialTheme.colorScheme.error)
                    YomuTextButton(onClick = viewModel::load) { Text(stringResource(R.string.tracker_page_retry)) }
                }
                is TrackerDetailsState.Ready -> TrackerTitleContent(
                    state = s,
                    service = viewModel.service,
                    signedIn = viewModel.signedIn,
                    savingTrack = savingTrack,
                    refreshing = refreshing,
                    onRefresh = viewModel::refresh,
                    onSaveEntry = { status, chapters, score ->
                        viewModel.saveEntry(status, chapters, score) { ok ->
                            val msg = if (ok) R.string.track_entry_saved else R.string.track_entry_save_failed
                            Toast.makeText(context, context.getString(msg), Toast.LENGTH_SHORT).show()
                        }
                    },
                    onOpenLocal = onOpenLocal,
                    onOpenLocalBook = onOpenLocalBook,
                    onOpenTrackerTitle = onOpenTrackerTitle,
                    onFindSource = onFindSource,
                    onOpenWeb = onOpenWeb,
                    characters = characters,
                    staff = staff,
                    recommendations = recommendations,
                    onRetrySection = viewModel::loadSection,
                    onMore = viewModel::more,
                    topInset = padding.calculateTopPadding(),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TrackerTitleContent(
    state: TrackerDetailsState.Ready,
    service: TrackService,
    signedIn: Boolean,
    savingTrack: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onSaveEntry: (TrackStatus, Float, Float) -> Unit,
    onOpenLocal: (Long) -> Unit,
    onOpenLocalBook: ((Long) -> Unit)?,
    onOpenTrackerTitle: (TrackService, Long) -> Unit,
    onFindSource: (String) -> Unit,
    onOpenWeb: (String) -> Unit,
    characters: TrackerSectionState<TrackerPerson>,
    staff: TrackerSectionState<TrackerPerson>,
    recommendations: TrackerSectionState<TrackerRecommendation>,
    onRetrySection: (TrackerSection, Int) -> Unit,
    onMore: (TrackerSection) -> Unit,
    topInset: Dp,
) {
    val d = state.details
    val context = LocalContext.current
    val refreshState = rememberPullToRefreshState()
    var openSheet by remember { mutableStateOf<TrackerSection?>(null) }
    var editEntryDialog by remember { mutableStateOf(false) }

    YomuPullToRefresh(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        state = refreshState,
        indicatorTopPadding = topInset,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl)),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            item(key = "header") { TrackerHeader(d) }
            item(key = "actions") {
                val local = state.localItemId != null || (state.localBookId != null && onOpenLocalBook != null)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassButton(
                        modifier = Modifier.weight(1f),
                        accent = true,
                        onClick = {
                            when {
                                state.localItemId != null -> onOpenLocal(state.localItemId)
                                state.localBookId != null && onOpenLocalBook != null -> onOpenLocalBook(state.localBookId)
                                else -> onFindSource(d.title)
                            }
                        },
                    ) {
                        Text(stringResource(if (local) R.string.tracker_page_open_local else R.string.tracker_page_find_source))
                    }
                    if (d.url.isNotBlank()) {
                        GlassIconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText(d.title, d.url))
                                Toast.makeText(context, context.getString(R.string.track_link_copied), Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Icon(Icons.Outlined.ContentCopy, stringResource(R.string.track_copy_link))
                        }
                        GlassIconButton(onClick = { onOpenWeb(d.url) }) {
                            Icon(Icons.Outlined.Public, stringResource(R.string.tracker_page_on_site))
                        }
                    }
                }
            }
            if (state.track != null) {
                val track = state.track
                item(key = "personal") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.l)
                            .clickable(enabled = signedIn && !savingTrack) { editEntryDialog = true },
                    ) {
                        Row(
                            Modifier.padding(Dimens.l),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xxs)) {
                                Text(stringResource(R.string.tracker_page_my_entry), style = MaterialTheme.typography.titleSmall)
                                val statusText = TrackStatus.of(track.status).label()
                                val readLabel = chapterNumberLabel(track.lastChapterRead).ifEmpty { "0" }
                                val chapters = if (track.totalChapters > 0) {
                                    stringResource(R.string.track_chapters_of_text, readLabel, track.totalChapters)
                                } else {
                                    stringResource(R.string.track_chapters_text, readLabel)
                                }
                                val score = if (track.score > 0) formatTrackScore(track.score, TimeFormat.numberLocale(context)) else null
                                Text(listOfNotNull(statusText, chapters, score).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                            }
                            if (signedIn) {
                                if (savingTrack) {
                                    ExpressiveLoadingIndicator(Modifier.size(20.dp))
                                } else {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        stringResource(R.string.track_edit_entry),
                                        Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (signedIn) {
                item(key = "personal-add") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.l)
                            .clickable(enabled = !savingTrack) { editEntryDialog = true },
                    ) {
                        Row(
                            Modifier.padding(horizontal = Dimens.l, vertical = Dimens.m),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            Icon(Icons.Outlined.TrackChanges, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(
                                stringResource(R.string.track_add_to_list, service.displayName),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            if (savingTrack) ExpressiveLoadingIndicator(Modifier.size(18.dp))
                        }
                    }
                }
            }
            d.description?.let { description ->
                item(key = "description") {
                    ExpandableDescription(description)
                }
            }
            if (d.tags.isNotEmpty()) {
                item(key = "tags") {
                    TitleTags(d.tags)
                }
            }
            if (TrackerSection.CHARACTERS in d.sections) {
                item(key = "characters") {
                    val ready = characters as? TrackerSectionState.Ready
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                        SectionHeader(
                            title = stringResource(R.string.tracker_page_characters),
                            count = ready?.items?.size,
                            hasMore = ready?.hasMore == true,
                            showMore = ready != null && (ready.hasMore || ready.items.size > 4),
                            onMore = { openSheet = TrackerSection.CHARACTERS },
                        )
                        PeopleRow(
                            state = characters,
                            onRetry = { onRetrySection(TrackerSection.CHARACTERS, 1) },
                            onLoadMore = { onMore(TrackerSection.CHARACTERS) },
                        )
                    }
                }
            }
            if (TrackerSection.STAFF in d.sections) {
                item(key = "staff") {
                    val ready = staff as? TrackerSectionState.Ready
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                        SectionHeader(
                            title = stringResource(R.string.tracker_page_staff),
                            count = ready?.items?.size,
                            hasMore = ready?.hasMore == true,
                            showMore = ready != null && (ready.hasMore || ready.items.size > 4),
                            onMore = { openSheet = TrackerSection.STAFF },
                        )
                        PeopleRow(
                            state = staff,
                            isStaff = true,
                            onRetry = { onRetrySection(TrackerSection.STAFF, 1) },
                            onLoadMore = { onMore(TrackerSection.STAFF) },
                        )
                    }
                }
            }
            if (TrackerSection.RECOMMENDATIONS in d.sections) {
                item(key = "rec") {
                    val ready = recommendations as? TrackerSectionState.Ready
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                        SectionHeader(
                            title = stringResource(R.string.tracker_page_recommendations),
                            count = ready?.items?.size,
                            hasMore = ready?.hasMore == true,
                            showMore = ready != null && (ready.hasMore || ready.items.size > 4),
                            onMore = { openSheet = TrackerSection.RECOMMENDATIONS },
                        )
                        RecommendationsRow(
                            state = recommendations,
                            onOpen = { id -> onOpenTrackerTitle(service, id) },
                            onRetry = { onRetrySection(TrackerSection.RECOMMENDATIONS, 1) },
                            onLoadMore = { onMore(TrackerSection.RECOMMENDATIONS) },
                        )
                    }
                }
            }
        }
    }

    openSheet?.let { section ->
        val sectionTitle = when (section) {
            TrackerSection.CHARACTERS -> stringResource(R.string.tracker_page_characters)
            TrackerSection.STAFF -> stringResource(R.string.tracker_page_staff)
            TrackerSection.RECOMMENDATIONS -> stringResource(R.string.tracker_page_recommendations)
        }
        TrackerSectionSheet(
            section = section,
            title = sectionTitle,
            characters = characters,
            staff = staff,
            recommendations = recommendations,
            onLoadMore = { onMore(section) },
            onRetry = { onRetrySection(section, 1) },
            onOpenRecommendation = { id ->
                openSheet = null
                onOpenTrackerTitle(service, id)
            },
            onDismiss = { openSheet = null },
        )
    }

    if (editEntryDialog) {
        val existing = state.track
        val total = existing?.totalChapters?.takeIf { it > 0 } ?: (d.chapters ?: 0)
        var status by remember(existing) { mutableStateOf(existing?.let { TrackStatus.of(it.status) } ?: TrackStatus.COMPLETED) }
        var chaptersText by remember(existing, total) {
            val init = existing?.lastChapterRead?.toInt() ?: if (total > 0) total else 0
            mutableStateOf(init.toString())
        }
        var score by remember(existing) { mutableStateOf(existing?.score?.toInt() ?: 0) }
        YomuDialog(
            onDismissRequest = { editEntryDialog = false },
            title = { Text(d.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        TrackStatus.entries.forEach { s ->
                            YomuFilterChip(
                                selected = status == s,
                                onClick = {
                                    status = s
                                    if (s == TrackStatus.COMPLETED && total > 0) {
                                        chaptersText = total.toString()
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
                                    if (total > 0) stringResource(R.string.track_chapters_read) + " / $total"
                                    else stringResource(R.string.track_chapters_read),
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        if (total > 0) {
                            YomuAssistChip(
                                onClick = {
                                    chaptersText = total.toString()
                                    status = TrackStatus.COMPLETED
                                },
                                label = { Text(stringResource(R.string.track_all_chapters, total)) },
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
                    onClick = {
                        val ch = chaptersText.toIntOrNull()?.coerceAtLeast(0)?.let { n ->
                            if (total > 0) n.coerceAtMost(total) else n
                        } ?: 0
                        editEntryDialog = false
                        onSaveEntry(status, ch.toFloat(), score.toFloat())
                    },
                ) { Text(stringResource(CoreR.string.ok)) }
            },
            dismissButton = {
                YomuSecondaryButton(onClick = { editEntryDialog = false }) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }
}

@Composable
internal fun ExpandableDescription(description: String, modifier: Modifier = Modifier.padding(horizontal = Dimens.l)) {
    var expanded by rememberSaveable(description) { mutableStateOf(false) }
    var overflow by remember(description) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Text(
            text = description,
            modifier = Modifier.yomuAnimateContentSize(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 5,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow },
        )
        if (overflow || expanded) {
            YomuTextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(horizontal = Dimens.xs, vertical = 0.dp),
            ) {
                Text(stringResource(if (expanded) R.string.tracker_page_show_less else R.string.tracker_page_show_more))
                ExpandChevronIcon(expanded, modifier = Modifier.padding(start = Dimens.xxs).size(18.dp))
            }
        }
    }
}

@Composable
private fun TrackerHeader(d: TrackerTitleDetails) {
    var showCover by rememberSaveable(d.coverUrl) { mutableStateOf(false) }
    val haptic = app.yomu.core.ui.components.rememberHaptic()
    if (showCover && !d.coverUrl.isNullOrBlank()) {
        app.yomu.core.ui.components.FullscreenImageViewer(
            model = d.coverUrl,
            contentDescription = d.title,
            onDismiss = { showCover = false },
        )
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
        horizontalArrangement = Arrangement.spacedBy(Dimens.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val coverShape = MaterialTheme.shapes.medium
        val viewLabel = stringResource(app.yomu.core.ui.R.string.image_view_full)
        CoverImage(
            d.coverUrl,
            d.title,
            Modifier
                .width(if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 72.dp else 104.dp)
                .clip(coverShape)
                .clickable(
                    enabled = !d.coverUrl.isNullOrBlank(),
                    onClickLabel = viewLabel,
                    onClick = {
                        haptic.perform()
                        showCover = true
                    },
                ),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Text(
                d.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            d.altTitles.firstOrNull { it.isNotBlank() && it != d.title }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val format = when (d.format?.uppercase()) {
                "MANGA" -> stringResource(R.string.content_manga)
                "NOVEL", "LIGHT_NOVEL" -> stringResource(R.string.tracker_format_novel)
                else -> d.format?.lowercase()?.replace('_', ' ')?.replaceFirstChar { it.titlecase() }
            }
            val status = when (d.status?.uppercase()) {
                "RELEASING", "CURRENTLY_PUBLISHING" -> stringResource(R.string.status_ongoing)
                "FINISHED", "FINISHED_PUBLISHING" -> stringResource(R.string.status_completed)
                "HIATUS", "ON_HIATUS" -> stringResource(R.string.status_hiatus)
                "NOT_YET_RELEASED", "NOT_YET_PUBLISHED" -> stringResource(R.string.tracker_status_announced)
                "CANCELLED", "DISCONTINUED" -> stringResource(R.string.tracker_status_discontinued)
                else -> d.status?.lowercase()?.replace('_', ' ')?.replaceFirstChar { it.titlecase() }
            }
            val meta = listOfNotNull(format, d.year?.toString(), status)
            if (meta.isNotEmpty()) {
                Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            d.score?.let { score ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(YomuStar, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("${score.toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    count: Int?,
    hasMore: Boolean,
    showMore: Boolean,
    onMore: () -> Unit,
) {
    YomuSectionHeader(
        title = title,
        countLabel = count?.takeIf { it > 0 }?.let { if (hasMore) "$it+" else it.toString() },
        actionLabel = if (showMore) stringResource(R.string.tracker_page_more) else null,
        onAction = if (showMore) onMore else null,
    )
}

@Composable
internal fun PeopleRow(
    state: TrackerSectionState<TrackerPerson>,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    isStaff: Boolean = false,
    onFindInSources: ((String) -> Unit)? = null,
) {
    var selectedPerson by remember { mutableStateOf<TrackerPerson?>(null) }
    var previewPerson by remember { mutableStateOf<TrackerPerson?>(null) }
    val haptic = app.yomu.core.ui.components.rememberHaptic()
    selectedPerson?.let { person ->
        PersonDetailSheet(
            person = person,
            isStaff = isStaff,
            onViewFullImage = {
                selectedPerson = null
                if (!person.imageUrl.isNullOrBlank()) previewPerson = person
            },
            onFindInSources = onFindInSources?.let { find ->
                {
                    selectedPerson = null
                    find(person.name)
                }
            },
            onDismiss = { selectedPerson = null },
        )
    }
    previewPerson?.let { person ->
        if (!person.imageUrl.isNullOrBlank()) {
            app.yomu.core.ui.components.FullscreenImageViewer(
                model = person.imageUrl,
                contentDescription = person.name,
                onDismiss = { previewPerson = null },
            )
        }
    }
    when (state) {
        TrackerSectionState.Loading -> SectionLoading()
        is TrackerSectionState.Failed -> SectionError(state.error, onRetry)
        is TrackerSectionState.Ready -> {
            if (state.items.isEmpty()) {
                SectionEmpty()
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = Dimens.l),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    items(state.items, key = { it.id }) { person ->
                        Column(
                            Modifier
                                .width(84.dp)
                                .combinedClickable(
                                    onClick = { selectedPerson = person },
                                    onLongClick = {
                                        if (!person.imageUrl.isNullOrBlank()) {
                                            haptic.perform()
                                            previewPerson = person
                                        } else {
                                            selectedPerson = person
                                        }
                                    },
                                    onLongClickLabel = stringResource(app.yomu.core.ui.R.string.image_view_full),
                                ),
                            verticalArrangement = Arrangement.spacedBy(Dimens.xxs),
                        ) {
                            PersonAvatar(person.imageUrl, person.name, Modifier.width(84.dp), isStaff = isStaff)
                            Text(person.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            person.role?.takeIf { it.isNotBlank() }?.let { role ->
                                Text(
                                    formatRole(role),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (state.hasMore || state.loadingMore || state.moreError != null) {
                        item(key = "load-more") {
                            InlineLoadMoreCard(
                                loading = state.loadingMore,
                                error = state.moreError != null,
                                onLoadMore = onLoadMore,
                                modifier = Modifier.width(84.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecommendationsRow(
    state: TrackerSectionState<TrackerRecommendation>,
    onOpen: (Long) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenRecommendationItem: ((TrackerRecommendation) -> Unit)? = null,
) {
    when (state) {
        TrackerSectionState.Loading -> SectionLoading()
        is TrackerSectionState.Failed -> SectionError(state.error, onRetry)
        is TrackerSectionState.Ready -> {
            if (state.items.isEmpty()) {
                SectionEmpty()
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = Dimens.l),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    items(state.items, key = { it.id }) { item ->
                        Column(
                            Modifier
                                .width(112.dp)
                                .clickable {
                                    if (onOpenRecommendationItem != null) {
                                        onOpenRecommendationItem(item)
                                    } else {
                                        onOpen(item.id)
                                    }
                                },
                            verticalArrangement = Arrangement.spacedBy(Dimens.xxs),
                        ) {
                            CoverImage(
                                item.coverUrl,
                                item.title,
                                Modifier.width(112.dp),
                                placeholderStyle = app.yomu.core.ui.components.CoverPlaceholderStyle.MANGA,
                            )
                            Text(item.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (state.hasMore || state.loadingMore || state.moreError != null) {
                        item(key = "load-more") {
                            InlineLoadMoreCard(
                                loading = state.loadingMore,
                                error = state.moreError != null,
                                onLoadMore = onLoadMore,
                                modifier = Modifier.width(112.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineLoadMoreCard(
    loading: Boolean,
    error: Boolean,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .aspectRatio(2f / 3f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = !loading, onClick = onLoadMore),
    ) {
        Box(Modifier.fillMaxSize().padding(Dimens.s), contentAlignment = Alignment.Center) {
            when {
                loading -> ExpressiveLoadingIndicator(Modifier.size(24.dp))
                error -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    Icon(ActionIcons.Refresh, null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        stringResource(R.string.tracker_page_retry),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(R.string.tracker_page_load_more),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
internal fun TrackerSectionSheet(
    section: TrackerSection,
    title: String,
    characters: TrackerSectionState<TrackerPerson>,
    staff: TrackerSectionState<TrackerPerson>,
    recommendations: TrackerSectionState<TrackerRecommendation>,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpenRecommendation: (Long) -> Unit,
    onDismiss: () -> Unit,
    onOpenRecommendationItem: ((TrackerRecommendation) -> Unit)? = null,
    onFindInSources: ((String) -> Unit)? = null,
) {
    val activeReady: TrackerSectionState.Ready<*>? = when (section) {
        TrackerSection.CHARACTERS -> characters as? TrackerSectionState.Ready
        TrackerSection.STAFF -> staff as? TrackerSectionState.Ready
        TrackerSection.RECOMMENDATIONS -> recommendations as? TrackerSectionState.Ready
    }
    val subtitleCount = activeReady?.let { if (it.hasMore) "${it.items.size}+" else it.items.size.toString() }
    var selectedPerson by remember { mutableStateOf<TrackerPerson?>(null) }
    var previewPerson by remember { mutableStateOf<TrackerPerson?>(null) }

    selectedPerson?.let { person ->
        PersonDetailSheet(
            person = person,
            isStaff = section == TrackerSection.STAFF,
            onViewFullImage = {
                selectedPerson = null
                if (!person.imageUrl.isNullOrBlank()) previewPerson = person
            },
            onFindInSources = onFindInSources?.let { find ->
                {
                    selectedPerson = null
                    onDismiss()
                    find(person.name)
                }
            },
            onDismiss = { selectedPerson = null },
        )
    }
    previewPerson?.let { person ->
        if (!person.imageUrl.isNullOrBlank()) {
            app.yomu.core.ui.components.FullscreenImageViewer(
                model = person.imageUrl,
                contentDescription = person.name,
                onDismiss = { previewPerson = null },
            )
        }
    }

    YomuSheet(onDismiss = onDismiss) {
        SheetTitle(
            text = title,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    if (subtitleCount != null) {
                        Text(subtitleCount, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    GlassIconButton(onClick = onDismiss) {
                        Icon(ActionIcons.Close, stringResource(CoreR.string.close))
                    }
                }
            },
        )
        when (section) {
            TrackerSection.CHARACTERS -> PeopleGridSheetBody(
                state = characters,
                onRetry = onRetry,
                onLoadMore = onLoadMore,
                onPersonClick = { selectedPerson = it },
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            )
            TrackerSection.STAFF -> StaffListSheetBody(
                state = staff,
                onRetry = onRetry,
                onLoadMore = onLoadMore,
                onPersonClick = { selectedPerson = it },
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            )
            TrackerSection.RECOMMENDATIONS -> RecommendationsGridSheetBody(
                state = recommendations,
                onOpen = onOpenRecommendation,
                onRetry = onRetry,
                onLoadMore = onLoadMore,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                onOpenRecommendationItem = onOpenRecommendationItem,
            )
        }
    }
}

@Composable
private fun PeopleGridSheetBody(
    state: TrackerSectionState<TrackerPerson>,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onPersonClick: (TrackerPerson) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        TrackerSectionState.Loading -> SectionLoading()
        is TrackerSectionState.Failed -> SectionError(state.error, onRetry)
        is TrackerSectionState.Ready -> if (state.items.isEmpty()) {
            SectionEmpty()
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(100.dp),
                modifier = modifier,
                contentPadding = PaddingValues(horizontal = Dimens.l, vertical = Dimens.s),
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                items(state.items, key = { it.id }) { person ->
                    Column(
                        Modifier.clickable { onPersonClick(person) },
                        verticalArrangement = Arrangement.spacedBy(Dimens.xxs),
                    ) {
                        PersonAvatar(person.imageUrl, person.name, Modifier.fillMaxWidth())
                        Text(person.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        person.role?.takeIf { it.isNotBlank() }?.let { role ->
                            Text(
                                formatRole(role),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (state.hasMore || state.loadingMore || state.moreError != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "sheet-more") {
                        SheetLoadMoreFooter(state.loadingMore, state.moreError, onLoadMore)
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffListSheetBody(
    state: TrackerSectionState<TrackerPerson>,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onPersonClick: (TrackerPerson) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        TrackerSectionState.Loading -> SectionLoading()
        is TrackerSectionState.Failed -> SectionError(state.error, onRetry)
        is TrackerSectionState.Ready -> if (state.items.isEmpty()) {
            SectionEmpty()
        } else {
            LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(horizontal = Dimens.l, vertical = Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                items(state.items, key = { it.id }) { person ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onPersonClick(person) }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PersonAvatar(person.imageUrl, person.name, Modifier.width(52.dp), isStaff = true)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xxs)) {
                            Text(person.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            person.role?.takeIf { it.isNotBlank() }?.let { role ->
                                Text(
                                    formatRole(role),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (state.hasMore || state.loadingMore || state.moreError != null) {
                    item(key = "sheet-more") {
                        SheetLoadMoreFooter(state.loadingMore, state.moreError, onLoadMore)
                    }
                }
            }
        }
    }
}

/**
 * Interactive character / author detail sheet: portrait preview, download to gallery, copy name,
 * search works in sources, and open on tracker.
 */
@Composable
internal fun PersonDetailSheet(
    person: TrackerPerson,
    isStaff: Boolean,
    onViewFullImage: () -> Unit,
    onFindInSources: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptic = app.yomu.core.ui.components.rememberHaptic()
    var saving by remember { mutableStateOf(false) }
    val hasImage = !person.imageUrl.isNullOrBlank() && !LocalHideCovers.current
    val savedMsg = stringResource(CoreR.string.image_saved_to_gallery)
    val saveFailedMsg = stringResource(CoreR.string.image_save_failed)
    val shareTitle = stringResource(CoreR.string.share)
    val shareFailedMsg = stringResource(CoreR.string.image_share_failed)
    val trackerUrl = person.siteUrl?.takeIf { it.startsWith("https://") }
        ?: "https://anilist.co/${if (isStaff) "staff" else "character"}/${person.id}"

    YomuSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.l, vertical = Dimens.s),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PersonAvatar(
                    imageUrl = person.imageUrl,
                    name = person.name,
                    isStaff = isStaff,
                    modifier = Modifier
                        .width(88.dp)
                        .clickable(enabled = hasImage) {
                            haptic.tick()
                            onViewFullImage()
                        },
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = person.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    person.nativeName?.takeIf { it.isNotBlank() && it != person.name }?.let { native ->
                        Text(
                            text = native,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    person.role?.takeIf { it.isNotBlank() }?.let { role ->
                        Text(
                            text = formatRole(role),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    person.favourites?.takeIf { it > 0 }?.let { fav ->
                        Text(
                            text = stringResource(CoreR.string.tracker_favourites_count, fav),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (hasImage) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    app.yomu.core.ui.components.GlassButton(
                        onClick = {
                            if (saving) return@GlassButton
                            saving = true
                            scope.launch {
                                val ok = try {
                                    app.yomu.core.ui.components.saveImageToGallery(context, person.imageUrl!!, person.name)
                                } finally {
                                    saving = false
                                }
                                android.widget.Toast.makeText(context, if (ok) savedMsg else saveFailedMsg, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        accent = true,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            if (saving) Icons.Outlined.HourglassEmpty else Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp).padding(end = 4.dp),
                        )
                        Text(stringResource(CoreR.string.image_save_to_gallery), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    app.yomu.core.ui.components.GlassIconButton(onClick = onViewFullImage) {
                        Icon(Icons.Outlined.Fullscreen, stringResource(CoreR.string.image_view_full))
                    }
                    app.yomu.core.ui.components.GlassIconButton(
                        onClick = {
                            if (saving) return@GlassIconButton
                            saving = true
                            scope.launch {
                                val ok = try {
                                    app.yomu.core.ui.components.shareImage(context, person.imageUrl!!, person.name, shareTitle)
                                } finally {
                                    saving = false
                                }
                                if (!ok) android.widget.Toast.makeText(context, shareFailedMsg, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                    ) {
                        Icon(Icons.Outlined.Share, stringResource(CoreR.string.share))
                    }
                }
            }

            androidx.compose.foundation.layout.FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                app.yomu.core.ui.components.YomuTextButton(
                    onClick = {
                        haptic.perform()
                        app.yomu.core.ui.components.copyText(context, person.name, person.name)
                    },
                ) {
                    Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp).padding(end = 4.dp))
                    Text(stringResource(CoreR.string.copy))
                }
                if (onFindInSources != null) {
                    app.yomu.core.ui.components.YomuTextButton(onClick = onFindInSources) {
                        Icon(ActionIcons.Search, null, Modifier.size(16.dp).padding(end = 4.dp))
                        Text(stringResource(CoreR.string.search))
                    }
                }
                app.yomu.core.ui.components.YomuTextButton(
                    onClick = {
                        onDismiss()
                        app.yomu.core.common.Share.openUrl(context, trackerUrl)
                    },
                ) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp).padding(end = 4.dp))
                    Text(stringResource(R.string.tracker_page_open))
                }
            }
        }
    }
}

@Composable
private fun RecommendationsGridSheetBody(
    state: TrackerSectionState<TrackerRecommendation>,
    onOpen: (Long) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenRecommendationItem: ((TrackerRecommendation) -> Unit)? = null,
) {
    when (state) {
        TrackerSectionState.Loading -> SectionLoading()
        is TrackerSectionState.Failed -> SectionError(state.error, onRetry)
        is TrackerSectionState.Ready -> if (state.items.isEmpty()) {
            SectionEmpty()
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(108.dp),
                modifier = modifier,
                contentPadding = PaddingValues(horizontal = Dimens.l, vertical = Dimens.s),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                items(state.items, key = { it.id }) { item ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (onOpenRecommendationItem != null) {
                                    onOpenRecommendationItem(item)
                                } else {
                                    onOpen(item.id)
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(Dimens.xxs),
                    ) {
                        CoverImage(item.coverUrl, item.title, Modifier.fillMaxWidth())
                        Text(item.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (state.hasMore || state.loadingMore || state.moreError != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "sheet-more") {
                        SheetLoadMoreFooter(state.loadingMore, state.moreError, onLoadMore)
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetLoadMoreFooter(loading: Boolean, error: Throwable?, onLoadMore: () -> Unit) {
    when {
        loading -> SectionLoading()
        error != null -> SectionError(error, onLoadMore)
        else -> Box(Modifier.fillMaxWidth().padding(vertical = Dimens.s), contentAlignment = Alignment.Center) {
            YomuSecondaryButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.tracker_page_load_more))
            }
        }
    }
}

@Composable
internal fun PersonAvatar(
    imageUrl: String?,
    name: String,
    modifier: Modifier = Modifier,
    isStaff: Boolean = false,
) {
    val style = if (isStaff) {
        app.yomu.core.ui.components.CoverPlaceholderStyle.AUTHOR
    } else {
        app.yomu.core.ui.components.CoverPlaceholderStyle.CHARACTER
    }
    CoverImage(
        model = if (!LocalHideCovers.current) imageUrl else null,
        title = name,
        modifier = modifier.clip(MaterialTheme.shapes.medium),
        placeholderStyle = style,
    )
}

private fun personInitials(name: String): String {
    val spaceWords = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    val parts = if (spaceWords.size >= 2) spaceWords else name.trim().split(Regex("[\\s-]+")).filter { it.isNotBlank() }
    val letters = parts.take(2).mapNotNull { w ->
        w.firstOrNull()?.let { String(Character.toChars(w.codePointAt(0))).uppercase() }
    }
    return letters.joinToString("").ifEmpty { "?" }
}

@Composable
internal fun formatRole(role: String): String = when (role.trim().uppercase()) {
    "MAIN" -> stringResource(R.string.tracker_role_main)
    "SUPPORTING" -> stringResource(R.string.tracker_role_supporting)
    "BACKGROUND" -> stringResource(R.string.tracker_role_background)
    else -> role
}

@Composable
private fun SectionLoading() {
    Box(Modifier.fillMaxWidth().heightIn(min = 72.dp), contentAlignment = Alignment.Center) {
        ExpressiveLoadingIndicator(Modifier.size(24.dp))
    }
}

@Composable
private fun SectionEmpty() {
    Text(
        stringResource(R.string.tracker_page_section_empty),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Dimens.l),
    )
}

@Composable
private fun SectionError(error: Throwable, onRetry: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        Text(
            errorMessage(context, error),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        YomuTextButton(onClick = onRetry) { Text(stringResource(R.string.tracker_page_retry)) }
    }
}
