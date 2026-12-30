package app.yomu.feature.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.AnimatedCounter
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.CoverTypeBadge
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ExpandChevronIcon
import app.yomu.core.ui.components.ExpressiveSlider
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.PagerDots
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.StateContent
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuAlertDialog
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCircularProgress
import app.yomu.core.ui.components.YomuCompactCard
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuOptions
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.yomuTabTransition
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.components.workTypeDescription
import app.yomu.core.ui.components.workTypeIcon
import app.yomu.core.ui.components.yomuAnimateContentSize
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor
import app.yomu.data.repository.ReadingHistoryRepository
import app.yomu.data.repository.TitleInfo
import app.yomu.domain.repository.StatsRepository
import app.yomu.domain.stats.GenreReading
import app.yomu.domain.stats.GenreStats
import app.yomu.domain.stats.StatsCalculator
import app.yomu.domain.stats.StatsPeriod
import app.yomu.domain.stats.StatsSummary
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StatsUi(
    val summary: StatsSummary,
    val titles: Map<String, TitleInfo>,
    val goalMinutes: Int,
    val finished: Int,
    /** Reading time over every session, independent of the chosen period. */
    val allTimeMs: Long,
    val favoriteGenres: List<GenreReading> = emptyList(),
)

class ReadingStatsViewModel(
    private val stats: StatsRepository,
    private val history: ReadingHistoryRepository,
    private val settings: AppSettings,
) : ViewModel() {
    val period = MutableStateFlow(StatsPeriod.WEEK)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<UiState<StatsUi>> = combine(stats.observeSessions(), period, settings.dailyGoalMinutes.flow) { s, p, g -> Triple(s, p, g) }
        .mapLatest { (sessions, p, goal) ->
            if (sessions.isEmpty()) return@mapLatest UiState.Empty
            val zone = ZoneId.systemDefault()
            val now = System.currentTimeMillis()
            val summary = StatsCalculator.compute(sessions, p, now, zone)
            val titles = history.describe(summary.topTitles.map { it.key })
            val genres = GenreStats.favoriteGenres(history.genresFor(summary.allTitles.map { it.key }), summary.allTitles).take(MAX_FAVORITE_GENRES)
            val from = if (p == StatsPeriod.ALL) 0L else summary.from.atStartOfDay(zone).toInstant().toEpochMilli()
            val allTime = if (p == StatsPeriod.ALL) summary else StatsCalculator.compute(sessions, StatsPeriod.ALL, now, zone)
            UiState.Data(StatsUi(summary, titles, goal, history.finishedBooksSince(from), allTime.totalMs, genres))
        }
        // The summary goes over every session ever recorded: not on the main thread (it made the tab stutter).
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun setGoal(minutes: Int) = viewModelScope.launch(ScreenErrors) { settings.dailyGoalMinutes.set(minutes) }
    fun reset() = viewModelScope.launch(ScreenErrors) { stats.resetStats() }

    private companion object {
        const val MAX_FAVORITE_GENRES = 8
    }
}

@Composable
fun ReadingStatsScreen(viewModel: ReadingStatsViewModel, onBack: () -> Unit) {
    val topBarBackdrop = rememberHazeState()
    Scaffold(
        contentWindowInsets = topLevelContentInsets(),
        topBar = {
            GlassTopBarBackground(topBarBackdrop) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = { TopBarTitle(stringResource(R.string.stats_title)) },
                    navigationIcon = { GlassIconButton(onClick = onBack) { Icon(ActionIcons.Back, stringResource(CoreR.string.back)) } },
                    actions = { ReadingStatsActions(viewModel) },
                )
            }
        },
    ) { padding ->
        TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(topBarBackdrop), drawBehindTopBar = true) {
            ReadingStatsPane(viewModel, Modifier.fillMaxSize(), topInset = padding.calculateTopPadding())
        }
    }
}

/** The goal and "reset" of the statistics, for the top bar of the screen or of the profile tab that shows them. */
@Composable
fun ReadingStatsActions(viewModel: ReadingStatsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var goalDialog by remember { mutableStateOf(false) }
    var resetDialog by remember { mutableStateOf(false) }
    GlassIconButton(onClick = { goalDialog = true }) { Icon(Icons.Outlined.Flag, stringResource(R.string.stats_goal)) }
    Box {
        GlassIconButton(onClick = { menu = true }) { MoreActionIcon(expanded = menu, contentDescription = stringResource(CoreR.string.more)) }
        YomuDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            YomuMenuItem(
                text = stringResource(R.string.stats_reset),
                icon = Icons.Outlined.RestartAlt,
                destructive = true,
                onClick = { menu = false; resetDialog = true },
            )
        }
    }
    if (goalDialog) {
        val goal = (state as? UiState.Data)?.value?.goalMinutes ?: 20
        GoalDialog(goal, onDismiss = { goalDialog = false }, onSave = { viewModel.setGoal(it); goalDialog = false })
    }
    if (resetDialog) {
        ConfirmDialog(
            title = stringResource(R.string.stats_reset),
            text = stringResource(R.string.stats_reset_text),
            confirmLabel = stringResource(R.string.stats_reset_confirm),
            onConfirm = viewModel::reset,
            onDismiss = { resetDialog = false },
            destructive = true,
        )
    }
}

/**
 * The statistics without a top bar: the period, today, the charts and the top titles. Used by the statistics screen
 * and by the Statistics tab of the profile (1.8.0), where it scrolls on under the floating navigation bar.
 */
@Composable
fun ReadingStatsPane(
    viewModel: ReadingStatsViewModel,
    modifier: Modifier = Modifier,
    /** Most read titles are a journal block of their own and can be hidden in Settings. */
    showTopTitles: Boolean = true,
    /** Milestones (achievements) come from the journal, which owns the profile settings. */
    achievements: (@Composable () -> Unit)? = null,
    achievementsTitle: String? = null,
    topInset: Dp = 0.dp,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()
    StateContent(
        state = state,
        modifier = modifier,
        onRetry = {},
        loading = { SkeletonList(modifier.padding(top = topInset)) },
        empty = {
            EmptyState(
                title = stringResource(R.string.stats_empty),
                message = stringResource(R.string.stats_empty_text),
                icon = Icons.Outlined.QueryStats,
                modifier = modifier.padding(top = topInset),
            )
        },
    ) { s -> StatsContent(s, period, { viewModel.period.value = it }, modifier, showTopTitles, achievements, achievementsTitle, topInset) }
}

private enum class StatsCarouselCardId { HERO, TIME_DISTRIBUTION, GENRES, ACHIEVEMENTS }

private val CAROUSEL_CARD_HEIGHT = 368.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsContent(
    ui: StatsUi,
    period: StatsPeriod,
    onPeriod: (StatsPeriod) -> Unit,
    modifier: Modifier,
    showTopTitles: Boolean,
    achievements: (@Composable () -> Unit)?,
    achievementsTitle: String?,
    topInset: Dp,
) {
    val s = ui.summary
    val colors = MaterialTheme.colorScheme
    val locale = TimeFormat.localeOf(LocalContext.current)
    val reduce = LocalReduceMotion.current

    val carouselCards = remember(s.totalMs > 0, ui.favoriteGenres.isNotEmpty(), achievements != null) {
        buildList {
            add(StatsCarouselCardId.HERO)
            if (s.totalMs > 0) add(StatsCarouselCardId.TIME_DISTRIBUTION)
            if (ui.favoriteGenres.isNotEmpty()) add(StatsCarouselCardId.GENRES)
            if (achievements != null) add(StatsCarouselCardId.ACHIEVEMENTS)
        }
    }
    val pagerState = rememberPagerState(pageCount = { carouselCards.size })
    LaunchedEffect(carouselCards.size) {
        if (carouselCards.isNotEmpty() && pagerState.currentPage >= carouselCards.size) {
            pagerState.scrollToPage(carouselCards.lastIndex)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset + Dimens.s, bottom = navBarBottomPadding(Dimens.xl)),
        verticalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        item(key = "period") {
            val options =
                listOf(StatsPeriod.WEEK to R.string.stats_week, StatsPeriod.MONTH to R.string.stats_month, StatsPeriod.YEAR to R.string.stats_year, StatsPeriod.ALL to R.string.stats_all)
            YomuOptions(
                labels = options.map { stringResource(it.second) },
                selectedIndex = options.indexOfFirst { (p, _) -> period == p },
                onSelect = { index ->
                    val (p, _) = options[index]
                    onPeriod(p)
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
            )
        }

        item(key = "today") {
            Box(Modifier.padding(horizontal = Dimens.l)) {
                TodayCard(s, ui.goalMinutes)
            }
        }

        // Uniform-height swipeable cards in the Time-of-day card style: Time read, Time of day, Favorite genres, Milestones.
        item(key = "cards_carousel") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = Dimens.l),
                    pageSpacing = Dimens.l,
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth(),
                ) { pageIndex ->
                    val cardModifier = Modifier.fillMaxWidth().height(CAROUSEL_CARD_HEIGHT)
                    when (carouselCards[pageIndex]) {
                        StatsCarouselCardId.HERO -> {
                            YomuCard(cardModifier) {
                                AnimatedContent(
                                    targetState = ui,
                                    contentKey = { it.summary.period },
                                    transitionSpec = {
                                        yomuTabTransition(forward = true, rtl = false, reduceMotion = reduce, shiftPx = 0)
                                    },
                                    label = "stats-period",
                                ) { snapshot ->
                                    PeriodSummary(snapshot)
                                }
                            }
                        }
                        StatsCarouselCardId.TIME_DISTRIBUTION -> TimeDistributionCard(s, locale, cardModifier)
                        StatsCarouselCardId.GENRES -> FavoriteGenresCard(ui.favoriteGenres, cardModifier)
                        StatsCarouselCardId.ACHIEVEMENTS -> Box(cardModifier) { achievements?.invoke() }
                    }
                }

                if (carouselCards.size > 1) {
                    Box(Modifier.fillMaxWidth().padding(top = Dimens.xs), contentAlignment = Alignment.Center) {
                        PagerDots(
                            pager = pagerState,
                            active = colors.primary,
                            inactive = colors.onSurface.copy(alpha = 0.22f),
                        )
                    }
                }
            }
        }

        // Activity heatmap right below the horizontal carousel.
        item(key = "heatmap") {
            Box(Modifier.padding(horizontal = Dimens.l)) {
                HeatmapCard(s)
            }
        }

        item(key = "metrics") {
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
                maxItemsInEachRow = 2,
            ) {
                val cell = Modifier.weight(1f)
                StatCard(stringResource(R.string.stats_avg_day), duration(s.avgPerDayMs), Icons.Outlined.Schedule, cell)
                StatCard(stringResource(R.string.stats_active_days), s.activeDays.toString(), Icons.Outlined.CalendarMonth, cell)
                StatCard(stringResource(R.string.stats_sessions), s.sessions.toString(), Icons.Outlined.LocalLibrary, cell)
                StatCard(stringResource(R.string.stats_avg_session), duration(s.avgSessionMs), Icons.Outlined.Timer, cell)
                StatCard(stringResource(R.string.stats_pages), s.pages.toString(), Icons.AutoMirrored.Outlined.MenuBook, cell)
                StatCard(
                    stringResource(R.string.stats_speed),
                    if (s.chars > 0) stringResource(R.string.stats_cpm, s.charsPerMinute) else stringResource(R.string.stats_pph, s.pagesPerHour),
                    Icons.Outlined.Speed,
                    cell,
                )
                StatCard(stringResource(R.string.stats_longest), duration(s.longestSessionMs), Icons.Outlined.HourglassBottom, cell)
                StatCard(stringResource(R.string.stats_finished), ui.finished.toString(), Icons.Outlined.CheckCircle, cell)
                s.bestDay?.let { d ->
                    StatCard(
                        title = stringResource(R.string.stats_best_day),
                        value = duration(s.bestDayMs),
                        icon = Icons.Outlined.EmojiEvents,
                        modifier = cell,
                        subtitle = shortDate(d, locale),
                    )
                }
                StatCard(
                    stringResource(R.string.stats_best),
                    pluralStringResource(R.plurals.stats_days, s.bestStreak, s.bestStreak),
                    Icons.Default.LocalFireDepartment,
                    cell,
                    accent = colors.tertiary,
                )
            }
        }

        if (showTopTitles && s.topTitles.isNotEmpty()) {
            item(key = "top_titles") {
                Box(Modifier.padding(horizontal = Dimens.l)) {
                    TopTitlesCard(ui)
                }
            }
        }
    }
}

@Composable
private fun TopTitlesCard(ui: StatsUi) {
    val s = ui.summary
    val colors = MaterialTheme.colorScheme
    YomuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                StatsSectionIcon(Icons.Outlined.AutoStories, tint = colors.primary)
                Text(
                    stringResource(R.string.stats_top_titles),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (s.titlesCount > s.topTitles.size) {
                    StatsPill(
                        text = pluralStringResource(R.plurals.stats_titles_total, s.titlesCount, s.titlesCount),
                        containerColor = colors.surfaceContainerHighest,
                        contentColor = colors.onSurfaceVariant,
                    )
                }
            }
            val max = s.topTitles.maxOf { it.ms }.coerceAtLeast(1)
            s.topTitles.forEachIndexed { index, t ->
                val info = ui.titles[t.key]
                val typeLabel = info?.let { workTypeDescription(it.isManga, it.isAudio, it.format) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    Box(Modifier.width(44.dp)) {
                        val cover: Any? = info?.cover?.let { c -> if (t.key.startsWith("b:")) File(c) else c }
                        CoverImage(cover, info?.title ?: "?", Modifier.width(44.dp).clip(RoundedCornerShape(10.dp)))
                        Surface(
                            shape = CircleShape,
                            color = if (index == 0) yomuAccentContainerColor() else colors.surfaceContainerHighest,
                            contentColor = if (index == 0) yomuAccentContentColor() else colors.onSurface,
                            modifier = Modifier.align(Alignment.TopStart).padding(2.dp),
                        ) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                        if (info != null) {
                            CoverTypeBadge(
                                icon = workTypeIcon(info.isManga, info.isAudio, info.format),
                                modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp),
                                compact = true,
                            )
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            info?.title ?: stringResource(R.string.stats_deleted_title),
                            modifier = if (typeLabel == null) Modifier else Modifier.semantics {
                                contentDescription = "${info?.title}, $typeLabel"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(R.string.stats_pair, duration(t.ms), pluralStringResource(R.plurals.stats_sessions_count, t.sessions, t.sessions)),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                        )
                        YomuProgressBar(
                            progress = t.ms.toFloat() / max,
                            height = 5.dp,
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeatmapCard(s: StatsSummary) {
    val colors = MaterialTheme.colorScheme
    YomuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Dimens.l).yomuAnimateContentSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                StatsSectionIcon(Icons.Outlined.GridView, tint = colors.primary)
                Text(
                    stringResource(R.string.stats_heatmap),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(Dimens.m))
            Heatmap(s)
        }
    }
}

@Composable
private fun TimeDistributionCard(s: StatsSummary, locale: Locale, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    YomuCard(modifier) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            val peak = s.byHour.indices.maxBy { s.byHour[it] }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                StatsSectionIcon(Icons.Outlined.Schedule, tint = colors.primary)
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.stats_by_hour),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.stats_peak_hour, partOfDay(peak)),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            SimpleBars(
                values = s.byHour,
                labels = (0..23).map { if (it % 6 == 0) "$it" else "" },
                height = 92,
                highlightIndex = peak,
            )
            Spacer(Modifier.height(Dimens.s))
            Text(
                stringResource(R.string.stats_by_weekday),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            val peakDay = s.byWeekday.indices.maxBy { s.byWeekday[it] }
            SimpleBars(
                values = s.byWeekday,
                labels = DayOfWeek.entries.map { it.getDisplayName(TextStyle.SHORT, locale) },
                height = 92,
                highlightIndex = peakDay,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodSummary(ui: StatsUi) {
    val colors = MaterialTheme.colorScheme
    val s = ui.summary
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Dimens.l)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            StatsSectionIcon(Icons.Outlined.BarChart, tint = colors.primary)
            Text(
                stringResource(R.string.stats_total),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (s.period != StatsPeriod.ALL && ui.allTimeMs > s.totalMs) {
                StatsPill(
                    text = "${stringResource(R.string.stats_all)} · ${duration(ui.allTimeMs)}",
                    containerColor = colors.surfaceContainerHighest,
                    contentColor = colors.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(Dimens.s))
        FlowRow(
            Modifier.fillMaxWidth(),
            itemVerticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Text(
                duration(s.totalMs),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
            )
            if (s.period != StatsPeriod.ALL && s.previousTotalMs > 0) {
                val change = ((s.totalMs - s.previousTotalMs) * 100.0 / s.previousTotalMs).toLong()
                val positive = change >= 0
                val tint = if (positive) colors.primary else colors.error
                Surface(
                    shape = CircleShape,
                    color = tint.copy(alpha = 0.14f),
                    contentColor = tint,
                ) {
                    Row(
                        Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            if (positive) Icons.AutoMirrored.Outlined.TrendingUp else Icons.AutoMirrored.Outlined.TrendingDown,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            stringResource(if (positive) R.string.stats_more_than_before else R.string.stats_less_than_before, kotlin.math.abs(change)),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(Dimens.m))
        ActivityChart(s, ui.goalMinutes)
    }
}

@Composable
private fun StatsSectionIcon(icon: ImageVector, tint: Color) {
    Box(
        Modifier.size(34.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
    }
}

@Composable
private fun StatsPill(text: String, containerColor: Color, contentColor: Color) {
    Surface(shape = CircleShape, color = containerColor, contentColor = contentColor) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun FavoriteGenresCard(genres: List<GenreReading>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    YomuCard(modifier) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                StatsSectionIcon(Icons.Outlined.Style, tint = colors.primary)
                Text(
                    stringResource(R.string.stats_favorite_genres),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            val maxMs = genres.maxOf { it.readingMs }.coerceAtLeast(1L)
            genres.forEach { genre ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = genre.genre,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(
                                R.string.stats_pair,
                                pluralStringResource(R.plurals.stats_genre_titles, genre.titleCount, genre.titleCount),
                                duration(genre.readingMs),
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                        )
                    }
                    YomuProgressBar(
                        progress = (genre.readingMs.toFloat() / maxMs).coerceIn(0f, 1f),
                        height = 5.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayCard(s: StatsSummary, goalMinutes: Int) {
    val colors = MaterialTheme.colorScheme
    val minutes = (s.todayMs / 60_000).toInt()
    val goal = goalMinutes.coerceAtLeast(1)
    val frac = (minutes.toFloat() / goal).coerceIn(0f, 1f)
    val pct = (frac * 100).toInt()
    YomuCard(
        color = colors.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(Dimens.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.l),
        ) {
            Box(contentAlignment = Alignment.Center) {
                YomuCircularProgress(
                    progress = frac,
                    modifier = Modifier.size(72.dp),
                    strokeWidth = 7.dp,
                    trackColor = colors.onSurface.copy(alpha = 0.10f),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedCounter(
                        count = minutes,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        "$pct%",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.stats_today_of_goal, minutes, goal),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (minutes >= goal) stringResource(R.string.stats_goal_reached) else stringResource(R.string.stats_goal_left, goal - minutes),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Surface(
                    shape = CircleShape,
                    color = colors.tertiary.copy(alpha = 0.14f),
                    contentColor = colors.tertiary,
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Default.LocalFireDepartment, null, modifier = Modifier.size(15.dp))
                        Text(
                            stringResource(
                                R.string.stats_streak_line,
                                stringResource(R.string.stats_streak),
                                pluralStringResource(R.plurals.stats_days, s.streakDays, s.streakDays),
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        }
    }
}

/** Bars per day (week/month) or per month (year/all) with the daily goal as a dashed line; tap a bar for its value. */
@Composable
private fun ActivityChart(s: StatsSummary, goalMinutes: Int) {
    val buckets = s.buckets
    if (buckets.isEmpty()) return
    val haptic = rememberHaptic()
    var selected by remember(s) { mutableStateOf<Int?>(null) }
    val colors = MaterialTheme.colorScheme
    val bar = colors.primary.copy(alpha = 0.72f)
    val track = colors.onSurface.copy(alpha = 0.06f)
    val goalColor = colors.onSurfaceVariant.copy(alpha = 0.55f)
    val highlight = colors.primary
    val daily = buckets.none { it.isMonth }
    val goalMs = goalMinutes * 60_000L
    val max = maxOf(buckets.maxOf { it.ms }, if (daily) goalMs else 0L).coerceAtLeast(60_000L)
    // A month and its first day are different buckets. New dates start at their actual height.
    val heights = buckets.map { bucket ->
        key(bucket.start, bucket.isMonth) {
            animateFloatAsState(
                targetValue = bucket.ms.toFloat() / max,
                animationSpec = motionSpec(tween(420, easing = YomuMotion.IconEase)),
                label = "reading-duration",
            )
        }
    }
    val locale = TimeFormat.localeOf(LocalContext.current)
    val shown = selected?.let { buckets.getOrNull(it) } ?: buckets.lastOrNull()
    shown?.let { b ->
        val label = if (b.isMonth) b.start.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) } + " " + b.start.year
        else shortDate(b.start, locale)
        StatsPill(
            text = "$label · ${duration(b.ms)}",
            containerColor = colors.surfaceContainerHighest,
            contentColor = colors.onSurface,
        )
    }
    Spacer(Modifier.height(Dimens.m))
    val description = buckets.joinToString { (it.ms / 60_000).toString() }
    Canvas(
        Modifier.fillMaxWidth().height(148.dp).semantics { contentDescription = description }
            .pointerInput(buckets) {
                detectTapGestures { o ->
                    val w = size.width.toFloat() / buckets.size
                    val next = (o.x / w).toInt().coerceIn(0, buckets.lastIndex)
                    if (selected != next) haptic.tick()
                    selected = next
                }
            },
    ) {
        val gap = if (buckets.size > 20) 2.dp.toPx() else 7.dp.toPx()
        val step = (size.width + gap) / buckets.size
        val w = (step - gap).coerceIn(1f, 38.dp.toPx())
        val radius = CornerRadius(w / 2f)
        val highlightedIndex = selected ?: buckets.lastIndex
        buckets.forEachIndexed { i, _ ->
            val x = step * (i + 0.5f) - (gap + w) / 2
            drawRoundRect(track, Offset(x, 0f), Size(w, size.height), radius)
            val h = size.height * heights[i].value
            if (h > 0f) {
                drawRoundRect(
                    if (highlightedIndex == i) highlight else bar,
                    Offset(x, size.height - h),
                    Size(w, h),
                    radius,
                )
            }
        }
        if (daily && goalMs > 0) {
            val y = size.height - size.height * goalMs / max
            drawLine(
                goalColor,
                Offset(0f, y),
                Offset(size.width, y),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
        }
    }
    // Give each tick its natural width. A two-digit day is wider than a single bar in month view.
    val ticks = buckets.mapIndexedNotNull { index, bucket ->
        val label = when {
            bucket.isMonth && buckets.size <= 3 -> bucket.start.format(DateTimeFormatter.ofPattern("MMM yyyy", locale))
            bucket.isMonth && (buckets.size <= 12 || index % 3 == 0) ->
                bucket.start.month.getDisplayName(TextStyle.NARROW_STANDALONE, locale)
            bucket.isMonth -> null
            buckets.size <= 7 -> bucket.start.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale)
            index % 5 == 0 || index == buckets.lastIndex -> bucket.start.dayOfMonth.toString()
            else -> null
        }
        label?.let { index to it }
    }
    Layout(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        content = {
            val activeIdx = selected ?: buckets.lastIndex
            ticks.forEach { (idx, label) ->
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (idx == activeIdx) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    color = if (idx == activeIdx) colors.primary else colors.onSurfaceVariant,
                )
            }
        },
    ) { measurables, constraints ->
        val labels = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val width = constraints.maxWidth
        val gap = if (buckets.size > 20) 2.dp.toPx() else 7.dp.toPx()
        val step = (width + gap) / buckets.size
        layout(width, labels.maxOfOrNull { it.height } ?: 0) {
            var right = width
            // Keep the most recent date when large type would cause neighbouring ticks to overlap.
            for (i in labels.indices.reversed()) {
                val label = labels[i]
                val center = step * (ticks[i].first + 0.5f) - gap / 2
                val left = (center - label.width / 2f).roundToInt().coerceIn(0, width - label.width)
                if (left + label.width <= right) {
                    label.place(left, 0)
                    right = left - 4.dp.roundToPx()
                }
            }
        }
    }
}

/** GitHub-style calendar of the last weeks: one column per week, Monday on top, tap a cell to inspect. */
@Composable
private fun Heatmap(s: StatsSummary) {
    val colors = MaterialTheme.colorScheme
    val haptic = rememberHaptic()
    val empty = colors.onSurface.copy(alpha = 0.08f)
    val full = colors.primary
    val today = LocalDate.now()
    val weeks = StatsSummary.HEATMAP_WEEKS
    val max = (s.heatmap.values.maxOrNull() ?: 0L).coerceAtLeast(15 * 60_000L)
    val activeDays = s.heatmap.count { it.value > 0 }
    val locale = TimeFormat.localeOf(LocalContext.current)
    val description = stringResource(
        R.string.stats_heatmap_description, shortDate(s.heatmapStart, locale), shortDate(today, locale), activeDays,
    )
    var expanded by remember { mutableStateOf(false) }
    var tappedDay by remember(s) { mutableStateOf<LocalDate?>(null) }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .semantics { contentDescription = description }
            .pointerInput(s, weeks) {
                detectTapGestures { offset ->
                    val gap = 3.dp.toPx()
                    val cell = minOf((size.width - gap * (weeks - 1)) / weeks, (size.height - gap * 6) / 7)
                    val left = (size.width - (cell * weeks + gap * (weeks - 1))) / 2
                    val w = ((offset.x - left) / (cell + gap)).toInt()
                    val d = (offset.y / (cell + gap)).toInt()
                    if (w in 0 until weeks && d in 0 until 7) {
                        val candidate = s.heatmapStart.plusDays((w * 7 + d).toLong())
                        if (!candidate.isAfter(today)) {
                            haptic.tick()
                            tappedDay = candidate
                        }
                    }
                }
            },
    ) {
        val gap = 3.dp.toPx()
        val cell = minOf((size.width - gap * (weeks - 1)) / weeks, (size.height - gap * 6) / 7)
        val left = (size.width - (cell * weeks + gap * (weeks - 1))) / 2
        for (w in 0 until weeks) {
            for (d in 0 until 7) {
                val day = s.heatmapStart.plusDays((w * 7 + d).toLong())
                if (day.isAfter(today)) continue
                val ms = s.heatmap[day] ?: 0L
                val color = if (ms <= 0) empty else lerp(empty, full, (0.28f + 0.72f * (ms.toFloat() / max)).coerceIn(0f, 1f))
                val x = left + w * (cell + gap)
                val y = d * (cell + gap)
                drawRoundRect(color, Offset(x, y), Size(cell, cell), CornerRadius(cell / 3.2f))
                if (tappedDay == day) {
                    drawRoundRect(
                        colors.onSurface,
                        Offset(x, y),
                        Size(cell, cell),
                        CornerRadius(cell / 3.2f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()),
                    )
                }
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(top = Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (tappedDay != null) {
            val day = tappedDay!!
            StatsPill(
                text = "${shortDate(day, locale)} · ${duration(s.heatmap[day] ?: 0L)}",
                containerColor = colors.surfaceContainerHighest,
                contentColor = colors.onSurface,
            )
        } else {
            Spacer(Modifier.width(1.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.stats_less), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            listOf(0f, 0.35f, 0.68f, 1f).forEach { f ->
                Canvas(Modifier.padding(horizontal = 2.dp).size(10.dp)) {
                    drawRoundRect(if (f == 0f) empty else lerp(empty, full, f), cornerRadius = CornerRadius(3f))
                }
            }
            Text(stringResource(R.string.stats_more), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
    YomuTextButton(onClick = { expanded = !expanded }) {
        Text(stringResource(if (expanded) R.string.stats_hide_days else R.string.stats_show_days))
        ExpandChevronIcon(expanded = expanded, modifier = Modifier.padding(start = 4.dp).size(16.dp), tint = colors.primary)
    }
    if (expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (offset in 0 until weeks * 7) {
                val day = s.heatmapStart.plusDays(offset.toLong())
                if (day > today) break
                Text(
                    stringResource(R.string.stats_pair, shortDate(day, locale), duration(s.heatmap[day] ?: 0L)),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SimpleBars(
    values: List<Long>,
    labels: List<String>,
    height: Int,
    highlightIndex: Int = -1,
) {
    val colors = MaterialTheme.colorScheme
    val bar = colors.primary.copy(alpha = 0.50f)
    val peakBar = colors.primary
    val track = colors.onSurface.copy(alpha = 0.06f)
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Canvas(Modifier.fillMaxWidth().height(height.dp)) {
        val gap = if (values.size > 12) 2.5.dp.toPx() else 6.dp.toPx()
        val w = (size.width - gap * (values.size - 1)) / values.size
        val r = CornerRadius(w / 2f)
        values.forEachIndexed { i, v ->
            val x = i * (w + gap)
            drawRoundRect(track, Offset(x, 0f), Size(w, size.height), r)
            val h = size.height * v / max
            if (h > 0f) {
                drawRoundRect(
                    if (i == highlightIndex) peakBar else bar,
                    Offset(x, size.height - h),
                    Size(w, h),
                    r,
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        labels.forEachIndexed { i, text ->
            Text(
                text,
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (i == highlightIndex) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1,
                color = if (i == highlightIndex) colors.primary else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GoalDialog(current: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var value by remember { mutableFloatStateOf(current.toFloat()) }
    YomuAlertDialog(
        title = stringResource(R.string.stats_goal),
        onDismiss = onDismiss,
        confirmButton = { requestClose ->
            GlassButton(accent = true, onClick = { requestClose { onSave(value.toInt().coerceAtLeast(5)) } }) { Text(stringResource(CoreR.string.save)) }
        },
        dismissButton = { requestClose ->
            YomuSecondaryButton(onClick = { requestClose() }) { Text(stringResource(CoreR.string.cancel)) }
        },
        text = {
            Column {
                Text(
                    stringResource(R.string.stats_goal_minutes, value.toInt()),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                )
                ExpressiveSlider(value = value, onValueChange = { value = (it / 5).toInt() * 5f }, valueRange = 5f..180f, steps = 34, valueLabel = { "${it.toInt()}" })
                Text(stringResource(R.string.stats_goal_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    subtitle: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    YomuCompactCard(modifier.widthIn(min = 140.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = accent)
                }
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Text(
                value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun partOfDay(hour: Int): String = stringResource(
    when (hour) {
        in 5..11 -> R.string.stats_morning
        in 12..16 -> R.string.stats_afternoon
        in 17..22 -> R.string.stats_evening
        else -> R.string.stats_night
    },
)

private fun shortDate(d: LocalDate, locale: Locale): String = DateTimeFormatter.ofPattern("d MMM", locale).format(d)

@Composable
private fun duration(ms: Long): String {
    val min = (ms / 60_000).toInt()
    return if (min >= 60) stringResource(R.string.reader_hours_minutes, min / 60, min % 60) else stringResource(R.string.reader_minutes, min)
}
