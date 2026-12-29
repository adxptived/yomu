package app.yomu.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.asFastScrollTarget
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import app.yomu.core.ui.components.YomuCircularProgress
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.TimeFormat
import app.yomu.core.common.UiState
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.BookListItem
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.SearchableBarTitle
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.StateContent
import app.yomu.core.ui.components.SwipeAction
import app.yomu.core.ui.components.SwipeActionsBox
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.repository.ReadingHistoryItem
import app.yomu.data.repository.ReadingHistoryRepository
import app.yomu.domain.repository.StatsRepository
import app.yomu.domain.stats.StatsCalculator
import app.yomu.domain.stats.StatsPeriod
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryDay(val day: LocalDate, val totalMs: Long, val items: List<ReadingHistoryItem>)

data class TodaySummary(val todayMs: Long, val goalMinutes: Int, val streakDays: Int)

class HistoryViewModel(
    private val history: ReadingHistoryRepository,
    stats: StatsRepository,
    settings: AppSettings,
) : ViewModel() {
    val query = MutableStateFlow("")
    private val entries = history.observe().shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** null while loading so callers never flash empty/start cards before the first DB answer. */
    val recent: StateFlow<List<ReadingHistoryItem>?> = history.observeRecent(8)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    /** null while loading. */
    val days: StateFlow<List<HistoryDay>?> = combine(entries, query) { items, q ->
        val needle = q.trim()
        items.filter { needle.isEmpty() || it.title.contains(needle, true) || it.subtitle?.contains(needle, true) == true }
            .groupBy { it.day }
            .map { (day, list) -> HistoryDay(day, list.sumOf { it.durationMs }, list.sortedByDescending { it.readAt }) }
            .sortedByDescending { it.day }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val today: StateFlow<TodaySummary?> = combine(stats.observeSessions(), settings.dailyGoalMinutes.flow) { sessions, goal ->
        if (sessions.isEmpty()) null else {
            val s = StatsCalculator.compute(sessions, StatsPeriod.WEEK, System.currentTimeMillis(), ZoneId.systemDefault())
            TodaySummary(s.todayMs, goal, s.streakDays)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The clock format of the history rows; changes take effect without leaving the screen. */
    val timeFormat: StateFlow<String> =
        settings.timeFormat.flow.stateIn(viewModelScope, SharingStarted.Eagerly, settings.timeFormat.default)

    fun remove(item: ReadingHistoryItem) = viewModelScope.launch(ScreenErrors) { history.remove(item) }
    fun clear() = viewModelScope.launch(ScreenErrors) { history.clear() }

    /** Chapter to open for an online title (next unread when the last one was finished). */
    suspend fun resumeChapter(item: ReadingHistoryItem): Long? = item.catalogItemId?.let { history.resumeChapter(it, item.chapterId) }
}

/** Reading history of books and online titles, grouped by day (a screen of its own; the profile shows [HistoryPane]). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onOpenBook: (Long) -> Unit,
    onBookDetails: (Long) -> Unit,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    onOpenStats: () -> Unit,
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val topBarBackdrop = rememberHazeState()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = topLevelContentInsets(),
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = topBarBackdrop) },
        topBar = {
            GlassTopBarBackground(topBarBackdrop) { TopAppBar(
                colors = glassTopBarColors(),
                scrollBehavior = scroll,
                title = {
                    HistoryHeader(viewModel, searching, { searching = it }, onOpenStats)
                },
            ) }
        },
    ) { padding ->
        TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(topBarBackdrop), drawBehindTopBar = true) {
            HistoryPane(
                viewModel = viewModel,
                snackbar = snackbar,
                onOpenBook = onOpenBook,
                onBookDetails = onBookDetails,
                onReadChapter = onReadChapter,
                onOpenTitle = onOpenTitle,
                onOpenStats = onOpenStats,
                modifier = Modifier.fillMaxSize(),
                topInset = padding.calculateTopPadding(),
            )
        }
    }
}

/** Keep the filter strip and the visible session anchored while the title turns into the editor. */
@Composable
fun HistoryHeader(
    viewModel: HistoryViewModel,
    searching: Boolean,
    onSearching: (Boolean) -> Unit,
    onOpenStats: () -> Unit,
    statsLabel: String = stringResource(R.string.history_stats),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val close = {
        viewModel.query.value = ""
        onSearching(false)
    }
    BackHandler(enabled = searching, onBack = close)
    SearchableBarTitle(
        searching = searching,
        onOpen = { onSearching(true) },
        onClose = close,
        query = query,
        onQueryChange = { viewModel.query.value = it },
        placeholder = stringResource(R.string.history_search),
        title = { TopBarTitle(stringResource(R.string.history_title)) },
        beforeSearch = {
            GlassIconButton(onClick = onOpenStats) {
                Icon(Icons.Outlined.BarChart, statsLabel)
            }
        },
        actions = { HistoryMenu(viewModel) },
    )
}

@Composable
private fun HistoryMenu(viewModel: HistoryViewModel) {
    val days by viewModel.days.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    Box {
        GlassIconButton(onClick = { menu = true }) { MoreActionIcon(expanded = menu, contentDescription = stringResource(CoreR.string.more)) }
        YomuDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            YomuMenuItem(
                text = stringResource(R.string.history_clear_all),
                icon = Icons.Outlined.DeleteSweep,
                destructive = true,
                enabled = !days.isNullOrEmpty(),
                onClick = { menu = false; confirmClear = true },
            )
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.history_clear_all),
            text = stringResource(R.string.history_clear_all_text),
            confirmLabel = stringResource(CoreR.string.clear),
            onConfirm = viewModel::clear,
            onDismiss = { confirmClear = false },
            destructive = true,
        )
    }
}

/**
 * The history list without a top bar: today's goal ([showToday]) and the days.
 * Lists leave room for the floating navigation bar when it is drawn over them.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryPane(
    viewModel: HistoryViewModel,
    snackbar: SnackbarHostState,
    onOpenBook: (Long) -> Unit,
    onBookDetails: (Long) -> Unit,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    onOpenStats: () -> Unit,
    modifier: Modifier = Modifier,
    showToday: Boolean = true,
    /** The list state of the host screen: the journal keeps the place while statistics open on top. */
    listState: LazyListState = rememberLazyListState(),
    topInset: Dp = 0.dp,
) {
    val days by viewModel.days.collectAsStateWithLifecycle()
    val today = if (showToday) viewModel.today.collectAsStateWithLifecycle().value else null
    val query by viewModel.query.collectAsStateWithLifecycle()
    val timeFormat by viewModel.timeFormat.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val haptic = rememberHaptic()
    val wheel = rememberRadialWheelController()
    val wheelOpenShort = stringResource(R.string.history_open_short)
    val wheelListen = stringResource(R.string.details_continue_listening)
    val wheelRead = stringResource(R.string.history_continue)
    val wheelBookDetails = stringResource(R.string.history_book_details)
    val wheelDetailsShort = stringResource(R.string.library_details)
    val wheelOpenTitle = stringResource(R.string.history_open_title)
    val wheelRemove = stringResource(R.string.history_remove)
    val wheelRemoveShort = stringResource(R.string.history_remove_short)

    fun open(item: ReadingHistoryItem) {
        val bookId = item.bookId
        val itemId = item.catalogItemId
        when {
            bookId != null -> onOpenBook(bookId)
            itemId != null -> scope.launch(ScreenErrors) {
                val chapter = viewModel.resumeChapter(item)
                if (chapter != null) onReadChapter(chapter) else onOpenTitle(itemId)
            }
        }
    }

    fun details(item: ReadingHistoryItem) {
        item.bookId?.let(onBookDetails) ?: item.catalogItemId?.let(onOpenTitle)
    }

    fun openWheel(item: ReadingHistoryItem, onRemove: () -> Unit) {
        haptic.perform()
        val isLocal = item.bookId != null
        wheel.open(
            actions = listOf(
                RadialAction(
                    icon = Icons.Default.PlayArrow,
                    label = if (item.isAudio) wheelListen else wheelRead,
                    shortLabel = wheelOpenShort,
                    onClick = { open(item) },
                ),
                RadialAction(
                    icon = Icons.Outlined.Info,
                    label = if (isLocal) wheelBookDetails else wheelOpenTitle,
                    shortLabel = if (isLocal) wheelDetailsShort else wheelOpenShort,
                    onClick = { details(item) },
                ),
                RadialAction(
                    icon = Icons.Outlined.DeleteOutline,
                    label = wheelRemove,
                    destructive = true,
                    shortLabel = wheelRemoveShort,
                    onClick = {
                        haptic.confirm()
                        onRemove()
                    },
                ),
            ),
            title = item.title,
        )
    }

    StateContent(
        state = days?.let { UiState.Data(it) } ?: UiState.Loading,
        loading = { SkeletonList(modifier.padding(top = topInset)) },
    ) { rawList ->
        Column(modifier.fillMaxSize().radialHost(wheel)) {
            var typeFilter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("all") }
            val list = remember(rawList, typeFilter) {
                when (typeFilter) {
                    "audio" -> rawList.mapNotNull { d -> d.items.filter { it.isAudio }.takeIf { it.isNotEmpty() }?.let { d.copy(items = it) } }
                    "books" -> rawList.mapNotNull { d -> d.items.filter { !it.isAudio && it.bookId != null }.takeIf { it.isNotEmpty() }?.let { d.copy(items = it) } }
                    "manga" -> rawList.mapNotNull { d -> d.items.filter { !it.isAudio && it.catalogItemId != null }.takeIf { it.isNotEmpty() }?.let { d.copy(items = it) } }
                    else -> rawList
                }
            }
            if (rawList.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState(), overscrollEffect = null)
                        .padding(horizontal = Dimens.l, vertical = Dimens.xs)
                        .padding(top = topInset),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        Triple("all", stringResource(CoreR.string.pages_filter_all), Icons.Outlined.GridView),
                        Triple("books", stringResource(CoreR.string.history_filter_books), Icons.AutoMirrored.Outlined.MenuBook),
                        Triple("manga", stringResource(CoreR.string.history_filter_manga), Icons.Outlined.AutoStories),
                        Triple("audio", stringResource(CoreR.string.history_filter_audio), Icons.Outlined.Headphones),
                    ).forEach { (key, label, icon) ->
                        YomuFilterChip(
                            selected = typeFilter == key,
                            onClick = { typeFilter = key },
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(label) },
                        )
                    }
                }
            }
            val listContentTop = if (rawList.isEmpty()) topInset else 0.dp
            when {
                list.isEmpty() && query.isBlank() && typeFilter == "all" -> EmptyState(
                    title = stringResource(R.string.history_empty_title),
                    message = stringResource(R.string.history_empty_text),
                    icon = Icons.Outlined.History,
                    modifier = Modifier.padding(top = listContentTop),
                )
                list.isEmpty() -> EmptyState(
                    title = stringResource(R.string.history_nothing_found),
                    icon = ActionIcons.Search,
                    actionLabel = stringResource(R.string.library_clear_search),
                    onAction = {
                        viewModel.query.value = ""
                        typeFilter = "all"
                    },
                    modifier = Modifier.padding(top = listContentTop),
                )
                else -> Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(top = listContentTop, bottom = navBarBottomPadding(Dimens.xl)),
                    ) {
                        if (showToday) {
                            today?.takeIf { query.isBlank() }?.let { t ->
                                item(key = "today") { TodayCard(t, onOpenStats) }
                            }
                        }
                        list.forEach { day ->
                            stickyHeader(key = "d:${day.day}") { DayHeader(day) }
                            items(day.items, key = { it.key }) { item ->
                                val remove: () -> Unit = {
                                    viewModel.remove(item)
                                    scope.launch {
                                        snackbar.currentSnackbarData?.dismiss()
                                        snackbar.showSnackbar(resources.getString(R.string.history_removed, item.title))
                                    }
                                }
                                SwipeActionsBox(
                                    modifier = motionItem(),
                                    end = SwipeAction.destructive(stringResource(R.string.history_remove), remove),
                                ) {
                                    HistoryRow(
                                        item = item,
                                        timeFormat = timeFormat,
                                        onOpen = { open(item) },
                                        onDetails = { details(item) },
                                        onRemove = remove,
                                        onLongClick = { openWheel(item, remove) },
                                    )
                                }
                            }
                        }
                    }
                    app.yomu.core.ui.components.FastScroller(
                        target = listState.asFastScrollTarget(),
                        contentDescription = stringResource(R.string.history_search),
                        modifier = Modifier.align(Alignment.CenterEnd).padding(top = listContentTop, bottom = navBarBottomPadding(Dimens.xl)),
                        label = { null },
                    )
                }
            }
        }
    }
    wheel.state?.let { w ->
        RadialMenu(state = w, dragSelect = wheel.dragSelect, onDismiss = wheel::dismiss)
    }
}

@Composable
private fun TodayCard(t: TodaySummary, onOpenStats: () -> Unit) {
    val minutes = (t.todayMs / 60_000).toInt()
    val goal = t.goalMinutes.coerceAtLeast(1)
    YomuCard(
        onClick = onOpenStats,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
    ) {
        Row(Modifier.padding(Dimens.l), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                YomuCircularProgress(
                    progress = (minutes.toFloat() / goal).coerceIn(0f, 1f),
                    modifier = Modifier.size(56.dp),
                    strokeWidth = 6.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Text("$minutes", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.width(Dimens.l))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.history_today_goal, minutes, goal), style = MaterialTheme.typography.titleSmall)
                val text = if (minutes >= goal) stringResource(R.string.history_goal_done) else stringResource(R.string.history_goal_left, goal - minutes)
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (t.streakDays > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Icon(Icons.Default.LocalFireDepartment, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                        Text(
                            pluralStringResource(R.plurals.history_streak, t.streakDays, t.streakDays),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
            Icon(ActionIcons.ChevronRight, stringResource(R.string.history_stats), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DayHeader(day: HistoryDay) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.background.copy(alpha = 0.92f))
            .padding(horizontal = Dimens.l, vertical = Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            dayLabel(day.day),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.primary,
            modifier = Modifier.weight(1f),
        )
        if (day.totalMs >= 60_000) {
            Box(
                Modifier.glassFinish(GlassFinishRole.Tool, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    formatDuration(day.totalMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(
    item: ReadingHistoryItem,
    timeFormat: String,
    onOpen: () -> Unit,
    onDetails: () -> Unit,
    onRemove: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val time = remember(item.readAt, timeFormat) { TimeFormat.format(context, timeFormat, item.readAt) }
    val meta = buildList {
        add(time)
        if (item.durationMs >= 60_000) add(formatDuration(item.durationMs))
        else if (item.durationMs >= 1_000) add("< 1 min")
        if (item.bookId != null) {
            item.format?.takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
            if (item.finished) add(stringResource(R.string.history_finished))
            else item.progress?.takeIf { it > 0f }?.let { add("${(it * 100).toInt()}%") }
        } else {
            if (item.chaptersRead > 1) add(pluralStringResource(R.plurals.history_chapters, item.chaptersRead, item.chaptersRead))
            item.sourceName?.let { add(it) }
        }
    }.joinToString(" · ")
    BookListItem(
        title = item.title,
        subtitle = item.subtitle,
        cover = item.cover?.let { c -> if (item.bookId != null) File(c) else c },
        progress = if (item.bookId != null && !item.finished) item.progress ?: 0f else 0f,
        meta = meta,
        onClick = onOpen,
        onLongClick = onLongClick,
        modifier = modifier,
        trailing = {
            Box {
                GlassIconButton(onClick = { menu = true }) { MoreActionIcon(expanded = menu, contentDescription = stringResource(CoreR.string.more)) }
                YomuDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    YomuMenuItem(
                        text = stringResource(if (item.bookId != null) R.string.history_book_details else R.string.history_open_title),
                        icon = Icons.Outlined.Info,
                        onClick = { menu = false; onDetails() },
                    )
                    YomuMenuItem(
                        text = stringResource(R.string.history_remove),
                        icon = Icons.Outlined.DeleteOutline,
                        destructive = true,
                        onClick = { menu = false; onRemove() },
                    )
                }
            }
        },
    )
}

@Composable
private fun dayLabel(day: LocalDate): String {
    val locale = TimeFormat.localeOf(LocalContext.current)
    val today = LocalDate.now()
    return when (day) {
        today -> stringResource(R.string.history_today)
        today.minusDays(1) -> stringResource(R.string.history_yesterday)
        else -> {
            val pattern = if (day.year == today.year) "EEEE, d MMMM" else "d MMMM yyyy"
            DateTimeFormatter.ofPattern(pattern, locale).format(day).replaceFirstChar { it.titlecase(locale) }
        }
    }
}
