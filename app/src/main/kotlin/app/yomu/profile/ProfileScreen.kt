package app.yomu.profile

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.ButtonDefaults
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.YomuProgressBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.R
import app.yomu.core.common.TimeFormat
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.UpdateTopBarBadge
import app.yomu.core.ui.components.HeaderMotion
import app.yomu.core.ui.components.HierarchicalDeck
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuAlertDialog
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.feature.catalog.ActivityUpdatesPane
import app.yomu.feature.catalog.UpdatesViewModel
import app.yomu.feature.downloads.DownloadsActions
import app.yomu.feature.downloads.DownloadsContent
import app.yomu.feature.downloads.DownloadsEventsEffect
import app.yomu.feature.downloads.DownloadsViewModel
import app.yomu.feature.library.HistoryHeader
import app.yomu.feature.library.HistoryPane
import app.yomu.feature.library.HistoryViewModel
import app.yomu.feature.reader.ReadingStatsActions
import app.yomu.feature.reader.ReadingStatsPane
import app.yomu.feature.reader.ReadingStatsViewModel
import app.yomu.feature.settings.SettingsSection
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Sections opened from the Activity overview.
 */
private enum class ActivitySection(@StringRes val title: Int) {
    OVERVIEW(R.string.profile_title),
    HISTORY(R.string.profile_tab_history),
    UPDATES(app.yomu.feature.catalog.R.string.catalog_tab_updates),
    DOWNLOADS(R.string.profile_tab_downloads),
    STATS(R.string.profile_tab_stats),
    RATINGS(R.string.activity_tab_ratings),
    TRACKING(R.string.profile_tab_tracking),
}

/** Emoji avatars of the profile; "" (the first one in the picker) is the first letter of the name. */
private val AVATARS =
    listOf("📚", "📖", "🦊", "🐱", "🐼", "🦉", "🐉", "🌸", "🌙", "⭐", "🔥", "🍵", "🎧", "🎮", "👾", "🍙")

/**
 * The Activity hub (formerly the "Journal" / "Profile" tab): a universal Bento dashboard with live metrics,
 * downloads/storage, notes & quotes and tracking sync, with full panes opened from the overview.
 */
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    historyViewModel: HistoryViewModel,
    statsViewModel: ReadingStatsViewModel,
    onOpenBook: (Long) -> Unit,
    onBookDetails: (Long) -> Unit,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    onOpenSettings: (SettingsSection) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenDownloads: (() -> Unit)? = null,
    onOpenNotes: (() -> Unit)? = null,
    onOpenLibrary: (() -> Unit)? = null,
    onOpenCatalog: (() -> Unit)? = null,
    onOpenTrackerPage: ((app.yomu.domain.tracking.TrackService, Long) -> Unit)? = null,
    tierNavRequest: app.yomu.navigation.TierListNavRequest = app.yomu.navigation.TierListNavRequest(),
) {
    var page by rememberSaveable { mutableStateOf(ActivitySection.OVERVIEW) }
    var statsReturn by rememberSaveable { mutableStateOf(ActivitySection.OVERVIEW) }
    var downloadsOpened by rememberSaveable { mutableStateOf(false) }
    val downloadsViewModel: DownloadsViewModel? = if (downloadsOpened || page == ActivitySection.DOWNLOADS) koinViewModel() else null
    var trackingOpened by rememberSaveable { mutableStateOf(false) }
    val trackingViewModel: ProfileTrackingViewModel? = if (trackingOpened || page == ActivitySection.TRACKING) koinViewModel() else null
    var ratingsOpened by rememberSaveable { mutableStateOf(false) }
    val ratingsViewModel: RatingsViewModel? = if (ratingsOpened || page == ActivitySection.RATINGS) koinViewModel() else null
    var addTierTrigger by rememberSaveable { mutableStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recent by historyViewModel.recent.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val overviewList = rememberLazyListState()
    val historyList = rememberLazyListState()
    val stateHolder = rememberSaveableStateHolder()
    downloadsViewModel?.let { DownloadsEventsEffect(it, snackbar) }
    LaunchedEffect(viewModel) {
        viewModel.hubEvents.collect { event ->
            when (event) {
                is ActivityHubEvent.TracksSynced -> {
                    val msg = if (event.left == 0) {
                        resources.getString(R.string.activity_tracking_synced_all)
                    } else {
                        resources.getString(R.string.activity_tracking_synced_left, event.left)
                    }
                    snackbar.showSnackbar(msg)
                }
            }
        }
    }

    fun open(target: ActivitySection) {
        if (target == ActivitySection.STATS && page != ActivitySection.STATS) statsReturn = page
        if (target == ActivitySection.DOWNLOADS) downloadsOpened = true
        if (target == ActivitySection.TRACKING) trackingOpened = true
        if (target == ActivitySection.RATINGS) ratingsOpened = true
        page = target
    }

    LaunchedEffect(tierNavRequest.nonce) {
        if (tierNavRequest.nonce > 0) {
            open(ActivitySection.RATINGS)
        }
    }

    fun back() {
        page = when (page) {
            ActivitySection.STATS -> statsReturn
            else -> ActivitySection.OVERVIEW
        }
    }

    app.yomu.core.ui.components.OnTabReselect { reduced ->
        when (page) {
            ActivitySection.OVERVIEW -> if (reduced) overviewList.scrollToItem(0) else overviewList.animateScrollToItem(0)
            ActivitySection.HISTORY -> if (reduced) historyList.scrollToItem(0) else historyList.animateScrollToItem(0)
            else -> open(ActivitySection.OVERVIEW)
        }
    }
    val settings: AppSettings = koinInject()
    val showStats by settings.profileShowStats.flow.collectAsStateWithLifecycle(initialValue = true)
    val showMilestones by settings.profileShowMilestones.flow.collectAsStateWithLifecycle(initialValue = true)
    val showTop by settings.profileShowTop.flow.collectAsStateWithLifecycle(initialValue = true)
    val showRecent by settings.profileShowRecent.flow.collectAsStateWithLifecycle(initialValue = true)
    val showShare by settings.profileShowShare.flow.collectAsStateWithLifecycle(initialValue = true)
    val primaryRatingScale by settings.primaryRatingScale.flow.collectAsStateWithLifecycle(
        initialValue = app.yomu.domain.model.RatingScale.STARS_5,
    )

    Box(Modifier.fillMaxSize()) {
        val snackbarBackdrop = rememberHazeState()
        val hasSnackbar = snackbar.currentSnackbarData != null
        HierarchicalDeck(
            current = page,
            canGoBack = { p -> p != ActivitySection.OVERVIEW },
            parentOf = { p -> if (p == ActivitySection.STATS) statsReturn else ActivitySection.OVERVIEW },
            depthOf = { p ->
                when (p) {
                    ActivitySection.OVERVIEW -> 0
                    ActivitySection.STATS -> if (statsReturn != ActivitySection.OVERVIEW) 2 else 1
                    else -> 1
                }
            },
            onBackCommit = { page = it },
            modifier = Modifier.fillMaxSize().then(if (hasSnackbar) Modifier.hazeSource(snackbarBackdrop) else Modifier),
            label = "activity-page",
        ) { activePage ->
            val pageBackdrop = rememberHazeState()
            val titleMotion = remember(overviewList, activePage) {
                HeaderMotion {
                    if (overviewList.firstVisibleItemIndex > 0) Int.MAX_VALUE else overviewList.firstVisibleItemScrollOffset
                }
            }.takeIf { activePage == ActivitySection.OVERVIEW && !LocalReduceMotion.current && LocalDensity.current.fontScale <= 1.3f }

            Scaffold(
                contentWindowInsets = topLevelContentInsets(),
                topBar = {
                    GlassTopBarBackground(pageBackdrop) {
                        if (titleMotion != null) {
                            Box(
                                Modifier.fillMaxWidth().statusBarsPadding()
                                    .heightIn(min = 52.dp).padding(horizontal = Dimens.l),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        stringResource(activePage.title),
                                        modifier = Modifier.weight(1f).then(titleMotion.title(translate = false)),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (activePage == ActivitySection.OVERVIEW) UpdateTopBarBadge()
                                }
                            }
                        } else TopAppBar(
                            colors = glassTopBarColors(),
                            navigationIcon = {
                                if (activePage != ActivitySection.OVERVIEW) {
                                    GlassIconButton(onClick = ::back) {
                                        Icon(ActionIcons.Back, stringResource(CoreR.string.back))
                                    }
                                }
                            },
                            title = {
                                if (activePage == ActivitySection.HISTORY) {
                                    HistoryHeader(
                                        historyViewModel, searching, { searching = it },
                                        onOpenStats = { open(ActivitySection.STATS) },
                                        statsLabel = stringResource(R.string.profile_tab_stats),
                                    )
                                } else TopBarTitle(stringResource(activePage.title))
                            },
                            actions = {
                                if (activePage == ActivitySection.OVERVIEW) UpdateTopBarBadge()
                                when (activePage) {
                                    ActivitySection.OVERVIEW, ActivitySection.UPDATES, ActivitySection.HISTORY -> Unit
                                    ActivitySection.DOWNLOADS -> downloadsViewModel?.let { DownloadsActions(it) }
                                    ActivitySection.STATS -> ReadingStatsActions(statsViewModel)
                                    ActivitySection.RATINGS -> ratingsViewModel?.let { vm ->
                                        RatingsActions(vm, snackbar, onAddTier = { addTierTrigger++ })
                                    }
                                    ActivitySection.TRACKING -> trackingViewModel?.let { vm ->
                                        TrackingActions(vm, onOpenSettings = { onOpenSettings(SettingsSection.TRACKING) })
                                    }
                                }
                            },
                        )
                    }
                },
            ) { padding ->
                val topInset = padding.calculateTopPadding()
                TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(pageBackdrop), drawBehindTopBar = true) {
                    stateHolder.SaveableStateProvider(activePage.name) {
                        when (activePage) {
                            ActivitySection.OVERVIEW -> ActivityOverviewPane(
                                state = state,
                                recent = recent,
                                listState = overviewList,
                                snackbar = snackbar,
                                viewModel = viewModel,
                                historyViewModel = historyViewModel,
                                showStats = showStats,
                                showMilestones = showMilestones,
                                showRecent = showRecent,
                                showShare = showShare,
                                onEdit = { editing = true },
                                onOpenStats = { open(ActivitySection.STATS) },
                                onOpenRatings = { open(ActivitySection.RATINGS) },
                                primaryRatingScale = primaryRatingScale,
                                onOpenHistory = { open(ActivitySection.HISTORY) },
                                onOpenDownloads = { open(ActivitySection.DOWNLOADS) },
                                onOpenUpdates = { open(ActivitySection.UPDATES) },
                                onOpenTracking = { open(ActivitySection.TRACKING) },
                                onOpenNotes = onOpenNotes,
                                onOpenLibrary = onOpenLibrary,
                                onOpenCatalog = onOpenCatalog,
                                onOpenBook = onOpenBook,
                                onBookDetails = onBookDetails,
                                onReadChapter = onReadChapter,
                                onOpenTitle = onOpenTitle,
                                onOpenBackup = { onOpenSettings(SettingsSection.BACKUP) },
                                topInset = topInset,
                            )
                            ActivitySection.HISTORY -> HistoryPane(
                                viewModel = historyViewModel,
                                snackbar = snackbar,
                                onOpenBook = onOpenBook,
                                onBookDetails = onBookDetails,
                                onReadChapter = onReadChapter,
                                onOpenTitle = onOpenTitle,
                                onOpenStats = { open(ActivitySection.STATS) },
                                modifier = Modifier.fillMaxSize(),
                                showToday = false,
                                listState = historyList,
                                topInset = topInset,
                            )
                            ActivitySection.UPDATES -> {
                                ActivityUpdatesPane(koinViewModel<UpdatesViewModel>(), snackbar, onReadChapter, onOpenTitle, topInset)
                            }
                            ActivitySection.DOWNLOADS -> downloadsViewModel?.let { vm ->
                                DownloadsContent(vm, Modifier.fillMaxSize(), onOpenTitle = onOpenTitle, topInset = topInset)
                            }
                            ActivitySection.STATS -> {
                                val ui = state
                                ReadingStatsPane(
                                    statsViewModel,
                                    Modifier.fillMaxSize(),
                                    showTopTitles = showTop,
                                    achievements = if (showMilestones && ui != null) {
                                        { MilestonesCard(ui.milestones) }
                                    } else {
                                        null
                                    },
                                    achievementsTitle = stringResource(R.string.profile_milestones),
                                    topInset = topInset,
                                )
                            }
                            ActivitySection.RATINGS -> ratingsViewModel?.let { vm ->
                                RatingsPane(
                                    viewModel = vm,
                                    onBookDetails = onBookDetails,
                                    onOpenTitle = onOpenTitle,
                                    topInset = topInset,
                                    addTierTrigger = addTierTrigger,
                                    tierNavRequest = tierNavRequest,
                                )
                            }
                            ActivitySection.TRACKING -> trackingViewModel?.let { vm ->
                                TrackingPane(
                                    viewModel = vm,
                                    snackbar = snackbar,
                                    onOpenTitle = onOpenTitle,
                                    onBookDetails = onBookDetails,
                                    onOpenTrackerPage = onOpenTrackerPage,
                                    onOpenSettings = { onOpenSettings(SettingsSection.TRACKING) },
                                    modifier = Modifier.fillMaxSize(),
                                    topInset = topInset,
                                )
                            }
                        }
                    }
                }
            }
        }
        BackHandler(enabled = page == ActivitySection.HISTORY && searching) {
            historyViewModel.query.value = ""
            searching = false
        }
        YomuSnackbarHost(
            hostState = snackbar,
            backdrop = snackbarBackdrop,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = navBarBottomPadding(Dimens.s)),
        )
    }

    if (editing) {
        EditProfileDialog(
            name = state?.name.orEmpty(),
            avatar = state?.avatar.orEmpty(),
            onDismiss = { editing = false },
            onSave = { name, avatar ->
                viewModel.saveProfile(name, avatar)
                editing = false
            },
        )
    }
}

// ------------------------------------------------------------------------------------------------ placeholders & empty state

/** The height of the continue card: the brief block keeps its place while the data loads. */
@Composable
internal fun ContinuePlaceholder() {
    YomuCard(modifier = Modifier.fillMaxWidth().height(88.dp)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ExpressiveLoadingIndicator(Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun StartReadingCard(onOpenLibrary: (() -> Unit)?, onOpenCatalog: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val wash = androidx.compose.ui.graphics.Brush.verticalGradient(
        colors = listOf(
            colors.primary.copy(alpha = 0.16f),
            colors.primary.copy(alpha = 0.04f),
            androidx.compose.ui.graphics.Color.Transparent,
        ),
    )
    YomuCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(wash)
                .padding(Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                ActivityGlassIcon(Icons.Outlined.AutoStories, tint = colors.primary)
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.profile_start_reading),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.profile_no_reading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (onOpenLibrary != null || onOpenCatalog != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(androidx.compose.foundation.layout.IntrinsicSize.Max)
                        .padding(top = Dimens.xs),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onOpenLibrary != null) {
                        GlassButton(
                            accent = true,
                            onClick = onOpenLibrary,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            Text(
                                stringResource(R.string.profile_open_library),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (onOpenCatalog != null) {
                        YomuSecondaryButton(
                            onClick = onOpenCatalog,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            Text(
                                stringResource(R.string.profile_open_catalog),
                                textAlign = TextAlign.Center,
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

/** Past sessions but no history entry: offer the library and the catalog without pretending it is the first launch. */
@Composable
internal fun ChooseBookCard(hint: String, onOpenLibrary: (() -> Unit)?, onOpenCatalog: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    YomuCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                ActivityGlassIcon(Icons.Outlined.History, tint = colors.primary)
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.profile_choose_book),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (onOpenLibrary != null || onOpenCatalog != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(androidx.compose.foundation.layout.IntrinsicSize.Max)
                        .padding(top = Dimens.xxs),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onOpenLibrary != null) {
                        GlassButton(
                            accent = true,
                            onClick = onOpenLibrary,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            Text(
                                stringResource(R.string.profile_open_library),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (onOpenCatalog != null) {
                        YomuSecondaryButton(
                            onClick = onOpenCatalog,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            Text(
                                stringResource(R.string.profile_open_catalog),
                                textAlign = TextAlign.Center,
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

private fun initial(name: String): String =
    name.trim().takeIf { it.isNotEmpty() }?.let { n -> String(Character.toChars(n.codePointAt(0))).uppercase() } ?: "📚"

// ------------------------------------------------------------------------------------------------ milestones

@Composable
private fun MilestonesCard(milestones: List<Milestone>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val reached = milestones.sumOf { it.level }
    val total = milestones.sumOf { it.maxLevel }
    YomuCard(modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                ActivityGlassIcon(Icons.Outlined.WorkspacePremium, tint = colors.primary)
                Text(
                    stringResource(R.string.profile_milestones),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TonalInfoPill(
                    text = "$reached / $total",
                    containerColor = colors.primary.copy(alpha = 0.14f),
                    contentColor = colors.primary,
                )
            }
            milestones.forEach { MilestoneRow(it) }
        }
    }
}

@Composable
private fun MilestoneRow(m: Milestone) {
    val (title, unit) = when (m.kind) {
        MilestoneKind.HOURS -> R.string.profile_ms_hours to R.string.profile_unit_hours
        MilestoneKind.STREAK -> R.string.profile_ms_streak to R.string.profile_unit_days
        MilestoneKind.BOOKS -> R.string.profile_ms_books to R.string.profile_unit_books
        MilestoneKind.PAGES -> R.string.profile_ms_pages to R.string.profile_unit_pages
        MilestoneKind.WORDS -> R.string.profile_ms_words to R.string.profile_unit_words
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        LevelBadge(m.level, done = m.next == null)
        Spacer(Modifier.width(Dimens.m))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                val next = m.next
                Text(
                    if (next == null) stringResource(R.string.profile_ms_done)
                    else stringResource(R.string.profile_ms_progress, number(m.value), number(next), stringResource(unit)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            YomuProgressBar(
                progress = m.progress,
                height = 5.dp,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun LevelBadge(level: Int, done: Boolean) {
    val bg = if (level > 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
    val fg = if (level > 0) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier.size(40.dp).background(bg, CircleShape).then(
            if (done) Modifier.border(2.dp, MaterialTheme.colorScheme.tertiary, CircleShape) else Modifier,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Text(level.toString(), style = MaterialTheme.typography.titleMedium, color = fg, fontWeight = FontWeight.Bold)
    }
}

// ------------------------------------------------------------------------------------------------ sharing helpers

private fun number(value: Int): String = NumberFormat.getIntegerInstance().format(value)
private fun number(value: Long): String = NumberFormat.getIntegerInstance().format(value)

private fun formatDate(context: Context, day: LocalDate): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(TimeFormat.localeOf(context)).format(day)

internal fun duration(context: Context, ms: Long): String {
    val minutes = (ms / 60_000).toInt()
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> context.getString(R.string.profile_duration_m, m)
        m == 0 -> context.getString(R.string.profile_duration_h, h)
        else -> context.getString(R.string.profile_duration_hm, h, m)
    }
}

private fun displayName(context: Context, state: ProfileUi): String = state.name.ifBlank { context.getString(R.string.profile_default_name) }

/** The shared statistics as a few lines of text. */
internal fun shareText(context: Context, s: ProfileUi): String {
    val r = context.resources
    return buildString {
        appendLine(context.getString(R.string.profile_text_header, displayName(context, s)))
        appendLine(context.getString(R.string.profile_text_time, duration(context, s.totalMs)))
        appendLine(context.getString(R.string.profile_text_books, s.finishedBooks))
        appendLine(
            context.getString(
                R.string.profile_text_streak,
                r.getQuantityString(R.plurals.profile_days, s.streakDays, s.streakDays),
                r.getQuantityString(R.plurals.profile_days, s.bestStreak, s.bestStreak),
            ),
        )
        appendLine(context.getString(R.string.profile_text_pages, number(s.pages)))
        if (s.wordsSaved > 0) appendLine(context.getString(R.string.profile_text_words, number(s.wordsSaved)))
        s.topTitles.firstOrNull()?.let { appendLine(context.getString(R.string.profile_text_top, it.title)) }
        append(context.getString(R.string.profile_text_footer))
    }
}

internal fun cardContent(context: Context, s: ProfileUi): ProfileCard.Content = ProfileCard.Content(
    brand = context.getString(R.string.app_name),
    avatar = s.avatar.ifBlank { initial(s.name) },
    name = displayName(context, s),
    subtitle = s.since?.let { context.getString(R.string.profile_since, formatDate(context, it)) } ?: context.getString(R.string.profile_card_title),
    total = duration(context, s.totalMs),
    totalLabel = context.getString(R.string.profile_card_total),
    tiles = listOf(
        number(s.finishedBooks) to context.getString(R.string.profile_stat_books),
        number(s.streakDays) to context.getString(R.string.profile_stat_streak),
        number(s.pages) to context.getString(R.string.profile_stat_pages),
        if (s.wordsSaved > 0) number(s.wordsSaved) to context.getString(R.string.profile_stat_words)
        else number(s.activeDays) to context.getString(R.string.profile_stat_days),
    ),
    topLabel = context.getString(R.string.profile_top),
    top = s.topTitles.map { it.title },
    footer = context.getString(R.string.profile_card_footer, formatDate(context, LocalDate.now())),
)

@Composable
private fun EditProfileDialog(name: String, avatar: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var n by rememberSaveable { mutableStateOf(name) }
    var a by rememberSaveable { mutableStateOf(avatar) }
    var pendingPhotoUri by rememberSaveable { mutableStateOf<String?>(null) }
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pendingPhotoUri = uri.toString()
            a = uri.toString()
        }
    }
    YomuAlertDialog(
        title = stringResource(R.string.profile_edit),
        onDismiss = onDismiss,
        confirmButton = { requestClose ->
            GlassButton(
                accent = true,
                onClick = {
                    val pending = pendingPhotoUri
                    if (pending != null && a == pending) {
                        scope.launch {
                            val persisted = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching {
                                    // Unique filename so Coil cache never serves the stale previous avatar
                                    val outFile = java.io.File(context.filesDir, "profile_avatar_${System.currentTimeMillis()}.img")
                                    context.contentResolver.openInputStream(android.net.Uri.parse(pending))?.use { input ->
                                        outFile.outputStream().use { output -> input.copyTo(output) }
                                    }
                                    context.filesDir.listFiles { f ->
                                        f.name.startsWith("profile_avatar") && f.name != outFile.name
                                    }?.forEach { it.delete() }
                                    "file://${outFile.absolutePath}"
                                }.getOrDefault(a)
                            }
                            requestClose { onSave(n, persisted) }
                        }
                    } else {
                        requestClose { onSave(n, a) }
                    }
                },
            ) { Text(stringResource(CoreR.string.save)) }
        },
        dismissButton = { requestClose ->
            YomuSecondaryButton(onClick = { requestClose() }) { Text(stringResource(CoreR.string.cancel)) }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                GlassTextField(
                    value = n,
                    onValueChange = { n = it.take(ProfileViewModel.MAX_NAME) },
                    label = { Text(stringResource(R.string.profile_name)) },
                    placeholder = { Text(stringResource(R.string.profile_default_name)) },
                    onClear = { n = "" },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.profile_avatar), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    val isPhoto = a.startsWith("file://") || a.startsWith("content://")
                    Box(
                        Modifier
                            .size(Dimens.touch)
                            .clip(CircleShape)
                            .background(if (isPhoto) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                            .border(
                                if (isPhoto) 2.dp else 1.dp,
                                if (isPhoto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                CircleShape,
                            )
                            .clickable {
                                pickPhoto.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                                    ),
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isPhoto) {
                            coil3.compose.AsyncImage(
                                model = a,
                                contentDescription = stringResource(CoreR.string.profile_pick_photo),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                Icons.Outlined.Image,
                                contentDescription = stringResource(CoreR.string.profile_pick_photo),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    val defaultAvatar = initial(n)
                    AvatarChoice(defaultAvatar, selected = a.isEmpty() || a == defaultAvatar, onClick = { a = "" })
                    AVATARS.filter { it != defaultAvatar }.forEach { e -> AvatarChoice(e, selected = a == e, onClick = { a = e }) }
                }
            }
        },
    )
}

@Composable
private fun AvatarChoice(text: String, selected: Boolean, onClick: () -> Unit) {
    val border = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier
            .size(Dimens.touch)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .border(if (selected) 2.dp else 1.dp, border, CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 22.sp)
    }
}
