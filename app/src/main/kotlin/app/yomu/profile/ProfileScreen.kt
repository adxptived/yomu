package app.yomu.profile

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.R
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.feature.downloads.DownloadsActions
import app.yomu.feature.downloads.DownloadsContent
import app.yomu.feature.downloads.DownloadsEventsEffect
import app.yomu.feature.downloads.DownloadsViewModel
import app.yomu.feature.library.HistoryActions
import app.yomu.feature.library.HistoryPane
import app.yomu.feature.library.HistoryViewModel
import app.yomu.feature.reader.ReadingStatsActions
import app.yomu.feature.reader.ReadingStatsPane
import app.yomu.feature.reader.ReadingStatsViewModel
import app.yomu.feature.settings.SettingsSection
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import app.yomu.core.ui.R as CoreR

/**
 * Sections of the Activity hub: the live Bento overview first, followed by full History,
 * embedded Downloads, Statistics and Tracking panes.
 */
private enum class ActivitySection(@StringRes val title: Int) {
    OVERVIEW(R.string.profile_tab_overview),
    HISTORY(R.string.profile_tab_history),
    DOWNLOADS(R.string.profile_tab_downloads),
    STATS(R.string.profile_tab_stats),
    TRACKING(R.string.profile_tab_tracking),
}

/** Emoji avatars of the profile; "" (the first one in the picker) is the first letter of the name. */
private val AVATARS =
    listOf("📚", "📖", "🦊", "🐱", "🐼", "🦉", "🐉", "🌸", "🌙", "⭐", "🔥", "🍵", "🎧", "🎮", "👾", "🍙")

/**
 * The Activity hub (formerly the "Journal" / "Profile" tab): a universal Bento dashboard with live metrics,
 * downloads/storage, notes & quotes and tracking sync, paired with compact section-bar switching to full panes.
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
) {
    var page by rememberSaveable { mutableStateOf(ActivitySection.OVERVIEW) }
    var statsReturn by rememberSaveable { mutableStateOf(ActivitySection.OVERVIEW) }
    var downloadsOpened by remember { mutableStateOf(false) }
    val downloadsViewModel: DownloadsViewModel? = if (downloadsOpened || page == ActivitySection.DOWNLOADS) koinViewModel() else null
    var trackingOpened by remember { mutableStateOf(false) }
    val trackingViewModel: ProfileTrackingViewModel? = if (trackingOpened || page == ActivitySection.TRACKING) koinViewModel() else null
    var searching by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hub by viewModel.hubSummary.collectAsStateWithLifecycle()
    val syncBusy by viewModel.syncBusy.collectAsStateWithLifecycle()
    val recent by historyViewModel.recent.collectAsStateWithLifecycle()
    val reduce = LocalReduceMotion.current
    val resources = LocalResources.current
    val overviewList = rememberLazyListState()
    val historyList = rememberLazyListState()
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
    LaunchedEffect(page) {
        if (page == ActivitySection.OVERVIEW) viewModel.refreshStorage()
    }

    fun open(target: ActivitySection) {
        if (target == ActivitySection.STATS && page != ActivitySection.STATS) statsReturn = page
        if (target == ActivitySection.DOWNLOADS) downloadsOpened = true
        if (target == ActivitySection.TRACKING) trackingOpened = true
        page = target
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

    BackHandler(enabled = page != ActivitySection.OVERVIEW, onBack = ::back)
    val topBarBackdrop = rememberHazeState()

    Scaffold(
        contentWindowInsets = topLevelContentInsets(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            GlassTopBarBackground(topBarBackdrop) {
                Column(Modifier.fillMaxWidth()) {
                    TopAppBar(
                        colors = glassTopBarColors(),
                        title = { Text(stringResource(R.string.profile_title)) },
                        navigationIcon = {
                            if (page != ActivitySection.OVERVIEW) {
                                IconButton(onClick = ::back) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreR.string.back))
                                }
                            }
                        },
                        actions = {
                            when (page) {
                                ActivitySection.OVERVIEW -> IconButton(onClick = { open(ActivitySection.HISTORY) }) {
                                    Icon(Icons.Outlined.History, stringResource(R.string.profile_tab_history))
                                }
                                ActivitySection.HISTORY -> {
                                    IconButton(onClick = { open(ActivitySection.STATS) }) {
                                        Icon(Icons.Outlined.Insights, stringResource(R.string.profile_open_stats))
                                    }
                                    HistoryActions(historyViewModel, searching, onSearching = { searching = it })
                                }
                                ActivitySection.DOWNLOADS -> downloadsViewModel?.let { DownloadsActions(it) }
                                ActivitySection.STATS -> ReadingStatsActions(statsViewModel)
                                ActivitySection.TRACKING -> trackingViewModel?.let { vm ->
                                    TrackingActions(vm, onOpenSettings = { onOpenSettings(SettingsSection.TRACKING) })
                                }
                            }
                        },
                    )
                    if (!(page == ActivitySection.HISTORY && searching)) {
                        val tabs = listOf(
                            ActivityTabItem(
                                section = ActivitySection.OVERVIEW,
                                label = stringResource(R.string.profile_tab_overview),
                            ),
                            ActivityTabItem(
                                section = ActivitySection.HISTORY,
                                label = stringResource(R.string.profile_tab_history),
                            ),
                            ActivityTabItem(
                                section = ActivitySection.DOWNLOADS,
                                label = stringResource(R.string.profile_tab_downloads),
                                count = hub.downloadSummary.remaining.takeIf { it > 0 },
                            ),
                            ActivityTabItem(
                                section = ActivitySection.STATS,
                                label = stringResource(R.string.profile_tab_stats),
                            ),
                            ActivityTabItem(
                                section = ActivitySection.TRACKING,
                                label = stringResource(R.string.profile_tab_tracking),
                                count = hub.pendingTracksCount.takeIf { it > 0 },
                            ),
                        )
                        ActivitySectionBar(
                            tabs = tabs,
                            selected = page,
                            onSelect = { target ->
                                if (target != ActivitySection.HISTORY) searching = false
                                open(target)
                            },
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                }
            }
        },
    ) { padding ->
        TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(topBarBackdrop)) {
            val content: @Composable (ActivitySection) -> Unit = { p ->
                when (p) {
                    ActivitySection.OVERVIEW -> ActivityOverviewPane(
                        state = state,
                        hub = hub,
                        syncBusy = syncBusy,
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
                        onOpenHistory = { open(ActivitySection.HISTORY) },
                        onOpenDownloadsTab = { open(ActivitySection.DOWNLOADS) },
                        onOpenTracking = { open(ActivitySection.TRACKING) },
                        onOpenNotes = onOpenNotes,
                        onOpenLibrary = onOpenLibrary,
                        onOpenCatalog = onOpenCatalog,
                        onOpenBook = onOpenBook,
                        onReadChapter = onReadChapter,
                        onOpenTitle = onOpenTitle,
                        onOpenBackup = { onOpenSettings(SettingsSection.BACKUP) },
                    )
                    ActivitySection.HISTORY -> HistoryPane(
                        viewModel = historyViewModel,
                        searching = searching,
                        onSearching = { searching = it },
                        snackbar = snackbar,
                        onOpenBook = onOpenBook,
                        onBookDetails = onBookDetails,
                        onReadChapter = onReadChapter,
                        onOpenTitle = onOpenTitle,
                        onOpenStats = { open(ActivitySection.STATS) },
                        modifier = Modifier.fillMaxSize(),
                        showToday = false,
                        listState = historyList,
                    )
                    ActivitySection.DOWNLOADS -> downloadsViewModel?.let { vm ->
                        DownloadsContent(vm, Modifier.fillMaxSize(), onOpenTitle = onOpenTitle, topInset = 0.dp)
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
                        )
                    }
                }
            }
            if (reduce) {
                content(page)
            } else {
                AnimatedContent(
                    targetState = page,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                    label = "activity-page",
                ) { p -> content(p) }
            }
        }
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
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().height(88.dp),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
internal fun StartReadingCard(onOpenLibrary: (() -> Unit)?, onOpenCatalog: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Column(Modifier.fillMaxWidth().padding(Dimens.l)) {
            Text(stringResource(R.string.profile_start_reading), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.profile_no_reading),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = Dimens.xs),
            )
            FlowRow(Modifier.padding(top = Dimens.s)) {
                val text = ButtonDefaults.textButtonColors(contentColor = colors.onPrimaryContainer)
                if (onOpenLibrary != null) TextButton(onClick = onOpenLibrary, colors = text) { Text(stringResource(R.string.profile_open_library)) }
                if (onOpenCatalog != null) TextButton(onClick = onOpenCatalog, colors = text) { Text(stringResource(R.string.profile_open_catalog)) }
            }
        }
    }
}

/** Past sessions but no history entry: offer the library and the catalog without pretending it is the first launch. */
@Composable
internal fun ChooseBookCard(hint: String, onOpenLibrary: (() -> Unit)?, onOpenCatalog: (() -> Unit)?) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(Dimens.l)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(Dimens.s))
                Text(stringResource(R.string.profile_choose_book), style = MaterialTheme.typography.titleMedium)
            }
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Dimens.xs),
            )
            FlowRow(Modifier.padding(top = Dimens.xs)) {
                if (onOpenLibrary != null) TextButton(onClick = onOpenLibrary) { Text(stringResource(R.string.profile_open_library)) }
                if (onOpenCatalog != null) TextButton(onClick = onOpenCatalog) { Text(stringResource(R.string.profile_open_catalog)) }
            }
        }
    }
}

private fun initial(name: String): String =
    name.trim().takeIf { it.isNotEmpty() }?.let { n -> String(Character.toChars(n.codePointAt(0))).uppercase() } ?: "📚"

// ------------------------------------------------------------------------------------------------ milestones

@Composable
private fun MilestonesCard(milestones: List<Milestone>) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WorkspacePremium, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(Dimens.s))
                Text(stringResource(R.string.profile_milestones), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                val reached = milestones.sumOf { it.level }
                val total = milestones.sumOf { it.maxLevel }
                Text("$reached / $total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            LinearProgressIndicator(
                progress = { m.progress },
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(5.dp),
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

private fun formatDate(day: LocalDate): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Locale.getDefault()).format(day)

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
    subtitle = s.since?.let { context.getString(R.string.profile_since, formatDate(it)) } ?: context.getString(R.string.profile_card_title),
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
    footer = context.getString(R.string.profile_card_footer, formatDate(LocalDate.now())),
)

@Composable
private fun EditProfileDialog(name: String, avatar: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var n by rememberSaveable { mutableStateOf(name) }
    var a by rememberSaveable { mutableStateOf(avatar) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profile_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                OutlinedTextField(
                    value = n,
                    onValueChange = { n = it.take(ProfileViewModel.MAX_NAME) },
                    label = { Text(stringResource(R.string.profile_name)) },
                    placeholder = { Text(stringResource(R.string.profile_default_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.profile_avatar), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    AvatarChoice(initial(n), selected = a.isEmpty(), onClick = { a = "" })
                    AVATARS.forEach { e -> AvatarChoice(e, selected = a == e, onClick = { a = e }) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(n, a) }) { Text(stringResource(CoreR.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) } },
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

private data class ActivityTabItem(
    val section: ActivitySection,
    val label: String,
    val count: Int? = null,
)

/**
 * Compact segmented bar for switching Activity sections: slim 38dp tonal track with 48dp accessible touch targets,
 * label-only tabs and optional compact counters so all sections stay visually clean and unobtrusive.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActivitySectionBar(
    tabs: List<ActivityTabItem>,
    selected: ActivitySection,
    onSelect: (ActivitySection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedRequester = remember(selected) { BringIntoViewRequester() }
    var selectedPlaced by remember(selected) { mutableStateOf(false) }
    LaunchedEffect(selectedRequester, selectedPlaced) {
        if (selectedPlaced) selectedRequester.bringIntoView()
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l)
            .heightIn(min = Dimens.touch),
        contentAlignment = Alignment.CenterStart,
    ) {
        Surface(
            modifier = Modifier.matchParentSize().padding(vertical = 5.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
            content = {},
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val isSelected = tab.section == selected
                val reveal = if (isSelected) {
                    Modifier.bringIntoViewRequester(selectedRequester).onPlaced { selectedPlaced = true }
                } else {
                    Modifier
                }
                ActivitySectionTab(
                    tab = tab,
                    selected = isSelected,
                    onClick = { onSelect(tab.section) },
                    modifier = reveal,
                )
            }
        }
    }
}

@Composable
private fun ActivitySectionTab(
    tab: ActivityTabItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spoken = tab.count?.let { "${tab.label} ($it)" } ?: tab.label
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val pillBg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
    Box(
        modifier = modifier
            .heightIn(min = Dimens.touch)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                text = AnnotatedString(spoken)
                role = Role.Tab
                this.selected = selected
                onClick {
                    onClick()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .padding(vertical = 8.dp)
                .heightIn(min = 32.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(pillBg)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = tab.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp),
            )
            tab.count?.let { count ->
                val badgeBg = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.primary
                }
                val badgeFg = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onPrimary
                }
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = badgeFg,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeBg)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
    }
}
