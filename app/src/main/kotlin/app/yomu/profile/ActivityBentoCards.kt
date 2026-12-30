package app.yomu.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.SendToMobile
import androidx.compose.material.icons.automirrored.outlined.ShortText
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.R
import app.yomu.core.common.ErrorLog
import app.yomu.core.common.Files
import app.yomu.core.common.Share
import app.yomu.core.common.TimeFormat
import app.yomu.core.common.UiState
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.AnimatedCountLabel
import app.yomu.core.ui.components.AnimatedCounter
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.CoverTypeBadge
import app.yomu.core.ui.components.workTypeIcon
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.LocalSettingsStyle
import app.yomu.core.ui.components.LocalTabVisible
import app.yomu.core.ui.components.PlayPauseMorphIcon
import app.yomu.core.ui.components.PreferenceHeader
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.StateContent
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassCardPress
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberActionMotion
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.components.yomuAnimateContentSize
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.isDarkScheme
import app.yomu.data.download.DownloadSummary
import app.yomu.data.repository.ReadingHistoryItem
import app.yomu.domain.model.EngineType
import app.yomu.domain.model.Locator
import app.yomu.domain.repository.BookRepository
import app.yomu.feature.catalog.R as CatalogR
import app.yomu.feature.library.HistoryViewModel
import app.yomu.feature.library.R as LibraryR
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/**
 * Activity overview with Liquid Glass Bento hierarchy: Continue & Recent hero card,
 * grouped Activity sections, Today goal & animated 7-day rhythm sparkline,
 * live Downloads & Notes tiles, Tracking sync card, and tactile Liquid Glass quick-actions dock.
 */
@Composable
internal fun ActivityOverviewPane(
    state: ProfileUi?,
    recent: List<ReadingHistoryItem>?,
    listState: LazyListState,
    snackbar: SnackbarHostState,
    viewModel: ProfileViewModel,
    historyViewModel: HistoryViewModel,
    showStats: Boolean,
    showMilestones: Boolean,
    showRecent: Boolean,
    showShare: Boolean,
    onEdit: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenRatings: () -> Unit = {},
    primaryRatingScale: app.yomu.domain.model.RatingScale = app.yomu.domain.model.RatingScale.STARS_5,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenTracking: () -> Unit,
    onOpenNotes: (() -> Unit)?,
    onOpenLibrary: (() -> Unit)?,
    onOpenCatalog: (() -> Unit)?,
    onOpenBook: (Long) -> Unit,
    onBookDetails: (Long) -> Unit,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    onOpenBackup: () -> Unit,
    topInset: Dp = 0.dp,
) {
    val hub by viewModel.hubSummary.collectAsStateWithLifecycle()
    val syncBusy by viewModel.syncBusy.collectAsStateWithLifecycle()
    val incognito = LocalIncognito.current
    val visible = LocalTabVisible.current
    LaunchedEffect(viewModel, visible) {
        snapshotFlow { visible?.value != false }.first { it }
        viewModel.refreshStorage()
    }

    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = rememberHaptic()
    val wheel = rememberRadialWheelController()
    val wheelOpenShort = stringResource(LibraryR.string.history_open_short)
    val wheelListen = stringResource(LibraryR.string.details_continue_listening)
    val wheelRead = stringResource(LibraryR.string.history_continue)
    val wheelBookDetails = stringResource(LibraryR.string.history_book_details)
    val wheelDetailsShort = stringResource(LibraryR.string.library_details)
    val wheelOpenTitle = stringResource(LibraryR.string.history_open_title)
    val wheelRemove = stringResource(LibraryR.string.history_remove)
    val wheelRemoveShort = stringResource(LibraryR.string.history_remove_short)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val palette = ProfileCard.Palette(colors.primary.toArgb(), colors.tertiary.toArgb(), colors.onPrimary.toArgb())
    val books: BookRepository = koinInject()
    val firstBook = recent?.firstOrNull()
    val savedPosition by key(firstBook?.bookId) {
        produceState<Pair<EngineType, Locator>?>(null, firstBook?.readAt) {
            val id = firstBook?.bookId ?: return@produceState
            val book = runCatching { books.getBook(id) }.getOrNull() ?: return@produceState
            val locator = runCatching { books.getProgress(id) }.getOrNull()
            value = locator?.let { book.engine to it }
        }
    }
    val place = savedPosition?.let { (engine, locator) ->
        val number: Int = locator.chapter + 1
        when (engine) {
            EngineType.TEXT, EngineType.AUDIO -> locator.chapterTitle?.takeIf { it.isNotBlank() }
                ?: stringResource(LibraryR.string.library_continue_chapter, number)
            else -> stringResource(LibraryR.string.library_continue_page, number)
        }
    }

    fun shareFile(mime: String, make: suspend (File) -> File) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { make(Share.shareDir(context)) }
                Share.shareFile(context, file, mime)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                ErrorLog.handled(e)
                snackbar.showSnackbar(errorMessage(context, e))
            } finally {
                busy = false
            }
        }
    }

    fun openRecent(item: ReadingHistoryItem) {
        val bookId = item.bookId
        val itemId = item.catalogItemId
        when {
            bookId != null -> onOpenBook(bookId)
            itemId != null -> scope.launch {
                val chapter = runCatching { historyViewModel.resumeChapter(item) }.getOrNull()
                if (chapter != null) onReadChapter(chapter) else onOpenTitle(itemId)
            }
        }
    }

    fun openRecentWheel(item: ReadingHistoryItem) {
        haptic.perform()
        val isLocal = item.bookId != null
        wheel.open(
            actions = listOf(
                RadialAction(
                    icon = Icons.Default.PlayArrow,
                    label = if (item.isAudio) wheelListen else wheelRead,
                    shortLabel = wheelOpenShort,
                    onClick = { openRecent(item) },
                ),
                RadialAction(
                    icon = Icons.Outlined.Info,
                    label = if (isLocal) wheelBookDetails else wheelOpenTitle,
                    shortLabel = if (isLocal) wheelDetailsShort else wheelOpenShort,
                    onClick = { item.bookId?.let(onBookDetails) ?: item.catalogItemId?.let(onOpenTitle) },
                ),
                RadialAction(
                    icon = Icons.Outlined.DeleteOutline,
                    label = wheelRemove,
                    destructive = true,
                    shortLabel = wheelRemoveShort,
                    onClick = {
                        haptic.confirm()
                        historyViewModel.remove(item)
                        scope.launch {
                            snackbar.currentSnackbarData?.dismiss()
                            snackbar.showSnackbar(resources.getString(LibraryR.string.history_removed, item.title))
                        }
                    },
                ),
            ),
            title = item.title,
        )
    }

    val isFreshStart = state != null &&
        recent != null &&
        state.sessions == 0 &&
        recent.isEmpty() &&
        !hub.downloadSummary.visible &&
        hub.annotationsCount == 0 &&
        hub.trackedTitlesCount == 0 &&
        hub.signedInAccounts.isEmpty()

    LazyColumn(
        Modifier.fillMaxSize().radialHost(wheel),
        state = listState,
        contentPadding = PaddingValues(start = Dimens.l, end = Dimens.l, top = topInset + Dimens.m, bottom = navBarBottomPadding(Dimens.xl)),
        verticalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        if (showRecent) {
            item(key = "continue") {
                StateContent(
                    state = if (recent == null || state == null) UiState.Loading else UiState.Data(recent to state.sessions),
                    loading = { ContinuePlaceholder() },
                ) { (books, sessions) ->
                    Box(Modifier.fillMaxWidth().yomuAnimateContentSize()) {
                        when {
                            books.isNotEmpty() -> ContinueAndRecentCard(
                                recent = books,
                                place = place,
                                onOpen = ::openRecent,
                                onLongClick = ::openRecentWheel,
                                onOpenAllHistory = onOpenHistory,
                            )
                            sessions > 0 -> ChooseBookCard(
                                hint = stringResource(R.string.profile_choose_book_hint),
                                onOpenLibrary = onOpenLibrary,
                                onOpenCatalog = onOpenCatalog,
                            )
                            else -> StartReadingCard(onOpenLibrary, onOpenCatalog)
                        }
                    }
                }
            }
        }
        if (state != null && showStats && !isFreshStart) {
            item(key = "rhythm-bento") {
                BentoPairRow(
                    leftWeight = 1.05f,
                    rightWeight = 0.95f,
                    left = { mod -> TodayGoalBentoCard(state, onOpenStats, mod) },
                    right = { mod -> WeekSparklineBentoCard(state, showMilestones, onOpenStats, mod) },
                )
            }
        }
        item(key = "activity-sections") {
            ActivitySectionsCard(
                state = state,
                primaryRatingScale = primaryRatingScale,
                onOpenHistory = onOpenHistory,
                onOpenUpdates = onOpenUpdates,
                onOpenStats = onOpenStats,
                onOpenRatings = onOpenRatings,
            )
        }
        item(key = "downloads-notes-bento") {
            if (onOpenNotes != null) {
                BentoPairRow(
                    left = { mod ->
                        DownloadsBentoCard(
                            summary = hub.downloadSummary,
                            storageBytes = hub.storageBytes,
                            onOpen = onOpenDownloads,
                            onTogglePause = viewModel::toggleDownloadsPause,
                            modifier = mod,
                        )
                    },
                    right = { mod ->
                        NotesBentoCard(
                            count = hub.annotationsCount,
                            onOpen = onOpenNotes,
                            modifier = mod,
                        )
                    },
                )
            } else {
                DownloadsBentoCard(
                    summary = hub.downloadSummary,
                    storageBytes = hub.storageBytes,
                    onOpen = onOpenDownloads,
                    onTogglePause = viewModel::toggleDownloadsPause,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item(key = "tracking-bento") {
            TrackingBentoCard(
                accounts = hub.signedInAccounts,
                trackedCount = hub.trackedTitlesCount,
                pendingCount = hub.pendingTracksCount,
                syncBusy = syncBusy,
                onOpen = onOpenTracking,
                onSyncNow = viewModel::pushPendingTracks,
            )
        }
        if (state != null) {
            item(key = "actions-dock") {
                QuickActionsDockCard(
                    state = state,
                    busy = busy,
                    showShare = showShare && !incognito,
                    onEdit = onEdit,
                    onOpenBackup = onOpenBackup,
                    onShareCard = {
                        val content = cardContent(context, state)
                        shareFile("image/png") { dir ->
                            withContext(Dispatchers.Default) { ProfileCard.render(File(dir, "yomu_profile.png"), content, palette) }
                        }
                    },
                    onShareText = { Share.shareText(context, shareText(context, state)) },
                    onShareHistory = { shareFile("text/csv") { dir -> viewModel.exportHistoryCsv(dir) } },
                    onShareBackup = { shareFile("application/octet-stream") { dir -> viewModel.createBackup(dir) } },
                )
            }
        }
    }
    wheel.state?.let { w ->
        RadialMenu(state = w, dragSelect = wheel.dragSelect, onDismiss = wheel::dismiss)
    }
}

@Composable
internal fun ActivityGlassIcon(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(34.dp)
            .glassFinish(GlassFinishRole.Tool, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
    }
}

/** The overview's navigation card styled identically to Settings groups with glass icons and crisp dividers. */
@Composable
private fun ActivitySectionsCard(
    state: ProfileUi?,
    primaryRatingScale: app.yomu.domain.model.RatingScale,
    onOpenHistory: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenRatings: () -> Unit,
) {
    val context = LocalContext.current
    val statsTrailing = state?.takeIf { it.totalMs > 0L }?.let { duration(context, it.totalMs) }
    val ratingsScaleLabel = scaleLabel(primaryRatingScale)
    YomuCard(Modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalSettingsStyle provides true) {
            Column(Modifier.fillMaxWidth().padding(bottom = Dimens.xs)) {
                PreferenceHeader(stringResource(R.string.activity_sections_title))
                val history = rememberActionMotion()
                val updates = rememberActionMotion()
                val stats = rememberActionMotion()
                val ratings = rememberActionMotion()
                PreferenceItem(
                    title = stringResource(R.string.profile_tab_history),
                    icon = Icons.Outlined.History,
                    iconModifier = Modifier.graphicsLayer { rotationZ = -20f * history.progress },
                    onClick = { history.play(); onOpenHistory() },
                )
                SheetRowDivider()
                PreferenceItem(
                    title = stringResource(CatalogR.string.catalog_tab_updates),
                    icon = Icons.Outlined.NewReleases,
                    iconModifier = Modifier.graphicsLayer {
                        scaleX = 1f - .12f * updates.progress
                        scaleY = scaleX
                        rotationZ = 14f * updates.progress
                    },
                    onClick = { updates.play(); onOpenUpdates() },
                )
                SheetRowDivider()
                PreferenceItem(
                    title = stringResource(R.string.profile_tab_stats),
                    icon = Icons.Outlined.BarChart,
                    iconModifier = Modifier.drawWithContent {
                        if (stats.progress == 0f) drawContent() else repeat(3) { i ->
                            val width = size.width / 3
                            clipRect(left = i * width, right = (i + 1) * width) {
                                scale(1f, 1f + (.18f - i * .035f) * stats.progress, Offset(center.x, size.height * .84f)) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                        }
                    },
                    trailing = statsTrailing?.let { total ->
                        {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                            ) {
                                TonalInfoPill(
                                    text = total,
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    contentColor = MaterialTheme.colorScheme.primary,
                                )
                                Icon(
                                    ActionIcons.ChevronRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    onClick = { stats.play(); onOpenStats() },
                )
                SheetRowDivider()
                PreferenceItem(
                    title = stringResource(R.string.activity_tab_ratings),
                    icon = Icons.Outlined.AutoAwesome,
                    iconModifier = Modifier.graphicsLayer {
                        scaleX = 1f + 0.14f * ratings.progress
                        scaleY = scaleX
                        rotationZ = 18f * ratings.progress
                    },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                        ) {
                            TonalInfoPill(
                                text = ratingsScaleLabel,
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                contentColor = MaterialTheme.colorScheme.primary,
                            )
                            Icon(
                                ActionIcons.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = { ratings.play(); onOpenRatings() },
                )
            }
        }
    }
}

/** Responsive two-tile Bento row that stacks vertically at large font sizes or ultra-narrow screens. */
@Composable
internal fun BentoPairRow(
    leftWeight: Float = 1f,
    rightWeight: Float = 1f,
    left: @Composable (Modifier) -> Unit,
    right: @Composable (Modifier) -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (fontScale >= 1.5f || maxWidth < 340.dp) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                left(Modifier.fillMaxWidth())
                right(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                left(Modifier.weight(leftWeight).fillMaxHeight())
                right(Modifier.weight(rightWeight).fillMaxHeight())
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueAndRecentCard(
    recent: List<ReadingHistoryItem>,
    place: String?,
    onOpen: (ReadingHistoryItem) -> Unit,
    onLongClick: (ReadingHistoryItem) -> Unit,
    onOpenAllHistory: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val primary = recent.first()
    val heading =
        stringResource(if (primary.isAudio) LibraryR.string.details_continue_listening else R.string.profile_continue_reading)
    val actionLabel = stringResource(
        when {
            primary.isAudio -> LibraryR.string.details_continue_listening
            primary.bookId != null -> R.string.profile_continue_reading
            primary.chapterId != null -> R.string.profile_continue_chapter
            else -> R.string.profile_open_title
        },
    )
    val chapterAtLargeFont = place?.takeIf { it.isNotBlank() && LocalDensity.current.fontScale >= 1.5f }
    val progress = (primary.progress ?: 0f).coerceIn(0f, 1f)
    val showProgress = primary.bookId != null && !primary.finished && progress > 0f
    val meta = buildList {
        place?.takeIf { it.isNotBlank() }?.let(::add)
        primary.subtitle?.takeIf { it.isNotBlank() && it != place }?.let(::add)
        if (primary.bookId == null) primary.sourceName?.takeIf { it.isNotBlank() }?.let(::add)
    }.joinToString(" · ")
    val extraRecent = recent.drop(1)
        .distinctBy { it.title.trim().lowercase() }
        .filterNot { it.title.trim().equals(primary.title.trim(), ignoreCase = true) }
        .take(7)

    val heroWash = Brush.horizontalGradient(
        colors = listOf(
            colors.primary.copy(alpha = 0.14f),
            colors.primary.copy(alpha = 0.04f),
            Color.Transparent,
        ),
    )

    YomuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().background(heroWash)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp)
                        .combinedClickable(
                            onClick = { onOpen(primary) },
                            onClickLabel = actionLabel,
                            role = Role.Button,
                            onLongClick = { onLongClick(primary) },
                        )
                        .padding(horizontal = Dimens.l, vertical = Dimens.m),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    Box(Modifier.width(56.dp)) {
                        CoverImage(
                            primary.cover?.let { c -> if (primary.bookId != null) File(c) else c },
                            primary.title,
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                        )
                        CoverTypeBadge(
                            icon = workTypeIcon(primary.isManga, primary.isAudio, primary.format),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp),
                            compact = true,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                        ) {
                            Text(
                                heading,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (showProgress) {
                                Text(
                                    "· ${(progress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                        Text(
                            primary.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val detail = chapterAtLargeFont ?: meta
                        if (detail.isNotEmpty()) {
                            Text(
                                detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = if (chapterAtLargeFont == null) 1 else 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (showProgress) {
                            YomuProgressBar(
                                progress = progress,
                                height = 5.dp,
                                modifier = Modifier.fillMaxWidth().padding(top = Dimens.xxs),
                            )
                        }
                    }
                    Box(
                        Modifier
                            .size(38.dp)
                            .glassFinish(GlassFinishRole.Tool, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (extraRecent.isNotEmpty()) {
                SheetRowDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.xs, top = Dimens.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.profile_recent),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    YomuTextButton(onClick = onOpenAllHistory) {
                        Text(stringResource(R.string.profile_all_history))
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(start = Dimens.l, end = Dimens.l, bottom = Dimens.m),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    items(extraRecent, key = { "${it.day}:${it.key}" }) { item ->
                        Column(
                            modifier = Modifier
                                .width(84.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .combinedClickable(
                                    onClick = { onOpen(item) },
                                    onLongClick = { onLongClick(item) },
                                )
                                .padding(Dimens.xs),
                            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(0.68f).clip(RoundedCornerShape(10.dp))) {
                                CoverImage(
                                    item.cover?.let { c -> if (item.bookId != null) File(c) else c },
                                    item.title,
                                    Modifier.fillMaxSize(),
                                )
                                CoverTypeBadge(
                                    icon = workTypeIcon(item.isManga, item.isAudio, item.format),
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                                    compact = true,
                                )
                            }
                            Text(
                                item.title,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayGoalBentoCard(state: ProfileUi, onOpenStats: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val minutes = (state.todayMs / 60_000).toInt()
    val goal = state.goalMinutes.coerceAtLeast(1)
    val frac = (minutes.toFloat() / goal).coerceIn(0f, 1f)
    val pct = (frac * 100).toInt()
    val label = stringResource(R.string.profile_open_stats)
    YomuCard(
        onClick = onOpenStats,
        color = colors.surfaceContainerHigh,
        modifier = modifier.semantics { onClick(label = label, action = null) },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(Dimens.l),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Text(
                    stringResource(R.string.profile_today_goal),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.streakDays > 0) {
                    Surface(
                        shape = CircleShape,
                        color = colors.tertiary.copy(alpha = 0.14f),
                        contentColor = colors.tertiary,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(Icons.Outlined.LocalFireDepartment, null, Modifier.size(13.dp))
                            AnimatedCountLabel(
                                count = state.streakDays,
                                formatted = stringResource(R.string.profile_header_streak, state.streakDays),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.tertiary,
                            )
                        }
                    }
                }
            }
            Column(Modifier.padding(top = Dimens.m)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    AnimatedCounter(
                        count = minutes,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        stringResource(R.string.profile_today_of_goal, goal),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f).padding(start = Dimens.xs, bottom = 3.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (pct > 0) {
                        Text(
                            "$pct%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = colors.primary,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
                YomuProgressBar(
                    progress = frac,
                    height = 7.dp,
                    modifier = Modifier.fillMaxWidth().padding(top = Dimens.s),
                )
            }
        }
    }
}

@Composable
private fun WeekSparklineBentoCard(
    state: ProfileUi,
    showMilestones: Boolean,
    onOpenStats: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = TimeFormat.localeOf(context)
    val weekTotalMs = remember(state.week) { state.week.sumOf { it.second } }
    val reached = state.milestones.sumOf { it.level }
    val total = state.milestones.sumOf { it.maxLevel }
    val colors = MaterialTheme.colorScheme
    val primary = colors.primary
    val mid = colors.primary.copy(alpha = 0.56f)
    val idle = colors.onSurface.copy(alpha = 0.10f)
    val label = stringResource(R.string.profile_open_stats)
    val dayLetters = remember(state.week, locale) {
        val days = if (state.week.isNotEmpty()) state.week.map { it.first } else {
            val today = LocalDate.now()
            (6 downTo 0).map { today.minusDays(it.toLong()) }
        }
        days.map { it.dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, locale).uppercase(locale) }
    }

    YomuCard(
        onClick = onOpenStats,
        color = colors.surfaceContainer,
        modifier = modifier.semantics { onClick(label = label, action = null) },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(Dimens.l),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.activity_week_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(ActionIcons.ChevronRight, null, Modifier.size(15.dp), tint = colors.onSurfaceVariant)
            }
            Column(Modifier.padding(vertical = Dimens.xs), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SparklineBars(
                    values = state.week.map { it.second },
                    todayColor = primary,
                    activeColor = mid,
                    idleColor = idle,
                    modifier = Modifier.fillMaxWidth().height(34.dp),
                )
                Row(Modifier.fillMaxWidth()) {
                    dayLetters.forEachIndexed { idx, letter ->
                        Text(
                            text = letter,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (idx == dayLetters.lastIndex) primary else colors.onSurfaceVariant.copy(alpha = 0.72f),
                            fontWeight = if (idx == dayLetters.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Column {
                Text(
                    if (weekTotalMs > 0L) duration(context, weekTotalMs) else stringResource(R.string.activity_week_empty),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showMilestones) {
                    Text(
                        stringResource(R.string.activity_week_milestones, reached, total),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SparklineBars(
    values: List<Long>,
    todayColor: Color,
    activeColor: Color,
    idleColor: Color,
    modifier: Modifier = Modifier,
) {
    val reduce = LocalReduceMotion.current
    val max = remember(values) { values.maxOrNull()?.coerceAtLeast(1L) ?: 1L }
    val bars = if (values.isEmpty()) List(7) { 0L } else values
    val grow = remember(reduce) { Animatable(if (reduce) 1f else 0f) }
    val visible = LocalTabVisible.current
    LaunchedEffect(values, reduce, visible) {
        snapshotFlow { visible?.value != false }.first { it }
        if (reduce) grow.snapTo(1f)
        else {
            grow.snapTo(0f)
            grow.animateTo(1f, tween(YomuMotion.PROGRESS_MS, easing = YomuMotion.IconEase))
        }
    }
    Canvas(modifier) {
        val count = bars.size
        val gap = 6.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4.dp.toPx())
        val radius = barWidth / 2f
        val p = grow.value
        bars.forEachIndexed { index, v ->
            val targetRatio = if (v <= 0L) 0.14f else (v.toFloat() / max).coerceIn(0.24f, 1f)
            val ratio = if (v <= 0L) targetRatio else (0.14f + (targetRatio - 0.14f) * p)
            val h = size.height * ratio
            val x = index * (barWidth + gap)
            val color = when {
                v <= 0L -> idleColor
                index == count - 1 -> todayColor
                else -> activeColor
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - h),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
    }
}

@Composable
internal fun DownloadsBentoCard(
    summary: DownloadSummary,
    storageBytes: Long?,
    onOpen: () -> Unit,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val iconTint = when {
        summary.failed > 0 -> colors.error
        summary.active -> colors.primary
        else -> colors.onSurface
    }
    YomuCard(
        onClick = onOpen,
        color = colors.surfaceContainer,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(Dimens.l),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                if (summary.visible) {
                    GlassIconButton(onClick = onTogglePause, modifier = Modifier.size(34.dp)) {
                        PlayPauseMorphIcon(
                            playing = summary.active,
                            contentDescription = stringResource(
                                if (summary.active) R.string.activity_downloads_pause else R.string.activity_downloads_resume,
                            ),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    ActivityGlassIcon(ActionIcons.Download, tint = iconTint)
                }
                BentoCardTitle(
                    text = stringResource(R.string.profile_tab_downloads),
                    modifier = Modifier.weight(1f),
                )
            }
            Column(Modifier.padding(top = Dimens.m)) {
                if (summary.visible) {
                    val statusText = when {
                        summary.remaining > 0 -> pluralStringResource(R.plurals.profile_downloads_queue, summary.remaining, summary.remaining)
                        else -> stringResource(R.string.activity_downloads_failed, summary.failed)
                    }
                    val sub = when {
                        summary.running > 0 -> stringResource(R.string.activity_downloads_running)
                        summary.paused > 0 -> stringResource(R.string.activity_downloads_paused)
                        summary.failed > 0 -> stringResource(R.string.activity_downloads_failed, summary.failed)
                        else -> ""
                    }
                    Text(statusText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (sub.isNotEmpty() && sub != statusText) {
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    val frac = summary.fraction
                    if (frac != null) {
                        YomuProgressBar(
                            progress = frac.coerceIn(0f, 1f),
                            height = 6.dp,
                            modifier = Modifier.fillMaxWidth().padding(top = Dimens.xs),
                        )
                    } else if (summary.running > 0) {
                        YomuProgressBar(
                            height = 6.dp,
                            modifier = Modifier.fillMaxWidth().padding(top = Dimens.xs),
                        )
                    }
                } else {
                    Text(
                        stringResource(R.string.activity_downloads_idle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    if (storageBytes != null) {
                        Text(
                            stringResource(R.string.activity_downloads_storage, Files.humanSize(storageBytes)),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(top = Dimens.xxs),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesBentoCard(count: Int, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    YomuCard(
        onClick = onOpen,
        color = colors.surfaceContainer,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(Dimens.l),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                ActivityGlassIcon(Icons.Outlined.EditNote, tint = colors.primary)
                BentoCardTitle(
                    text = stringResource(R.string.profile_notes),
                    modifier = Modifier.weight(1f),
                )
            }
            Column(Modifier.padding(top = Dimens.m)) {
                AnimatedCounter(
                    count = count,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (count > 0) colors.onSurface else colors.onSurfaceVariant,
                )
                Text(
                    if (count > 0) {
                        pluralStringResource(R.plurals.activity_notes_count, count, count)
                    } else {
                        stringResource(R.string.activity_notes_empty)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackingBentoCard(
    accounts: List<TrackerAccount>,
    trackedCount: Int,
    pendingCount: Int,
    syncBusy: Boolean,
    onOpen: () -> Unit,
    onSyncNow: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    YomuCard(
        onClick = onOpen,
        color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().yomuAnimateContentSize().padding(Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                ActivityGlassIcon(Icons.Outlined.Sync, tint = colors.primary)
                Text(
                    stringResource(R.string.profile_tab_tracking),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (pendingCount > 0) {
                    YomuSecondaryButton(
                        onClick = onSyncNow,
                        enabled = !syncBusy,
                        contentPadding = PaddingValues(horizontal = Dimens.s, vertical = 4.dp),
                    ) {
                        if (syncBusy) {
                            ExpressiveLoadingIndicator(Modifier.size(14.dp))
                        } else {
                            Text(
                                stringResource(R.string.activity_tracking_sync_now),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Icon(ActionIcons.ChevronRight, null, tint = colors.onSurfaceVariant)
            }

            if (accounts.isEmpty() && trackedCount == 0) {
                Text(
                    stringResource(R.string.profile_tracking_entry),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    accounts.forEach { acc ->
                        val text = acc.userName?.takeIf { it.isNotBlank() }?.let { "${acc.service.displayName} · $it" } ?: acc.service.displayName
                        TonalInfoPill(text, colors.surfaceContainerHigh, colors.onSurface)
                    }
                    if (trackedCount > 0) {
                        TonalInfoPill(
                            pluralStringResource(R.plurals.activity_tracked_titles, trackedCount, trackedCount),
                            colors.primary.copy(alpha = 0.14f),
                            colors.primary,
                        )
                    }
                    if (pendingCount > 0) {
                        TonalInfoPill(
                            pluralStringResource(R.plurals.activity_tracking_pending, pendingCount, pendingCount),
                            colors.tertiary.copy(alpha = 0.16f),
                            colors.tertiary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TonalInfoPill(text: String, containerColor: Color, contentColor: Color) {
    Surface(shape = CircleShape, color = containerColor, contentColor = contentColor) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Dimens.m, vertical = 5.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickActionsDockCard(
    state: ProfileUi,
    busy: Boolean,
    showShare: Boolean,
    onEdit: () -> Unit,
    onOpenBackup: () -> Unit,
    onShareCard: () -> Unit,
    onShareText: () -> Unit,
    onShareHistory: () -> Unit,
    onShareBackup: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val allowShare = showShare && !LocalIncognito.current
    YomuCard(color = colors.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                ActivityGlassIcon(if (allowShare) Icons.Outlined.Share else ActionIcons.Edit, tint = colors.primary)
                Text(
                    stringResource(if (allowShare) R.string.profile_share_section else R.string.profile_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (state.name.isNotBlank() || state.avatar.isNotBlank()) {
                    val label = listOfNotNull(
                        state.avatar.takeIf { it.isNotBlank() },
                        state.name.takeIf { it.isNotBlank() },
                    ).joinToString(" ")
                    TonalInfoPill(label, colors.surfaceContainerHigh, colors.onSurface)
                }
                if (busy) {
                    ExpressiveLoadingIndicator(Modifier.size(18.dp))
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                ActionDockPill(Icons.Outlined.Backup, stringResource(R.string.activity_action_backup), enabled = true, onClick = onOpenBackup)
                if (allowShare) {
                    ActionDockPill(Icons.Outlined.Image, stringResource(R.string.activity_action_card), enabled = !busy, onClick = onShareCard)
                    ActionDockPill(Icons.AutoMirrored.Outlined.ShortText, stringResource(R.string.activity_action_text), enabled = true, onClick = onShareText)
                    ActionDockPill(Icons.Outlined.Description, stringResource(R.string.activity_action_csv), enabled = !busy, onClick = onShareHistory)
                    ActionDockPill(
                        icon = Icons.AutoMirrored.Outlined.SendToMobile,
                        label = stringResource(R.string.activity_action_send_backup),
                        enabled = !busy,
                        onClick = onShareBackup,
                    )
                }
                ActionDockPill(ActionIcons.Edit, stringResource(R.string.activity_action_profile), enabled = true, onClick = onEdit)
            }
        }
    }
}

@Composable
private fun ActionDockPill(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = colors.onSurface,
        modifier = Modifier
            .heightIn(min = 42.dp)
            .glassCardPress(interaction)
            .clip(CircleShape)
            .glassFinish(role = GlassFinishRole.Tool, shape = CircleShape)
            .alpha(if (enabled) 1f else 0.5f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.m, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp), tint = colors.primary)
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun BentoCardTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    val baseStyle = MaterialTheme.typography.titleSmall
    val minSize = 10.5.sp
    var fontSize by remember(text, baseStyle) { androidx.compose.runtime.mutableStateOf(baseStyle.fontSize) }
    Text(
        text = text,
        style = baseStyle.copy(fontSize = fontSize),
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            val overflows = result.didOverflowWidth ||
                result.hasVisualOverflow ||
                (result.lineCount > 0 && result.isLineEllipsized(result.lineCount - 1))
            if (overflows && fontSize > minSize) {
                fontSize = (fontSize.value - 0.5f).coerceAtLeast(minSize.value).sp
            }
        },
        modifier = modifier,
    )
}
