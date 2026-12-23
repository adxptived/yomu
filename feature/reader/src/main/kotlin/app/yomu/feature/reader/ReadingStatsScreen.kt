package app.yomu.feature.reader

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.key
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.YomuOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.StateContent
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuAlertDialog
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCompactCard
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.topLevelContentInsets
import kotlin.math.roundToInt
import app.yomu.core.ui.theme.Dimens
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.yomu.data.repository.ReadingHistoryRepository
import app.yomu.data.repository.TitleInfo
import app.yomu.domain.repository.StatsRepository
import app.yomu.domain.stats.GenreReading
import app.yomu.domain.stats.GenreStats
import app.yomu.domain.stats.StatsCalculator
import app.yomu.domain.stats.StatsPeriod
import app.yomu.domain.stats.StatsSummary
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
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import app.yomu.core.ui.R as CoreR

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
        GlassIconButton(onClick = { menu = true }) { Icon(ActionIcons.More, stringResource(CoreR.string.more)) }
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
    ) { s -> StatsContent(s, period, { viewModel.period.value = it }, modifier, showTopTitles, achievements, topInset) }
}

@Composable
private fun StatsContent(
    ui: StatsUi,
    period: StatsPeriod,
    onPeriod: (StatsPeriod) -> Unit,
    modifier: Modifier,
    showTopTitles: Boolean,
    achievements: (@Composable () -> Unit)?,
    topInset: Dp,
) {
    val s = ui.summary
    val locale = TimeFormat.localeOf(LocalContext.current)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Dimens.l, end = Dimens.l, top = topInset + Dimens.s, bottom = navBarBottomPadding(Dimens.l)),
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
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item(key = "today") {
            TodayCard(s, ui.goalMinutes)
        }

        // Hero: time in the period and the change against the previous one.
        item(key = "hero") {
            YomuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Dimens.l)) {
                    // The all-time total stays visible next to a shorter period, so the journal's brief card leads here.
                    if (period != StatsPeriod.ALL && ui.allTimeMs > s.totalMs) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.stats_all), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text(duration(ui.allTimeMs), style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(stringResource(R.string.stats_total), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(duration(s.totalMs), style = MaterialTheme.typography.displaySmall)
                    if (period != StatsPeriod.ALL && s.previousTotalMs > 0) {
                        val change = ((s.totalMs - s.previousTotalMs) * 100 / s.previousTotalMs).toInt()
                        val color = if (change >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        Text(
                            stringResource(if (change >= 0) R.string.stats_more_than_before else R.string.stats_less_than_before, kotlin.math.abs(change)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = color,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    ActivityChart(s, ui.goalMinutes)
                }
            }
        }

        item(key = "metrics") {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
                maxItemsInEachRow = 2,
            ) {
                val cell = Modifier.weight(1f)
                StatCard(stringResource(R.string.stats_avg_day), duration(s.avgPerDayMs), cell)
                StatCard(stringResource(R.string.stats_active_days), s.activeDays.toString(), cell)
                StatCard(stringResource(R.string.stats_sessions), s.sessions.toString(), cell)
                StatCard(stringResource(R.string.stats_avg_session), duration(s.avgSessionMs), cell)
                StatCard(stringResource(R.string.stats_pages), s.pages.toString(), cell)
                StatCard(
                    stringResource(R.string.stats_speed),
                    if (s.chars > 0) stringResource(R.string.stats_cpm, s.charsPerMinute) else stringResource(R.string.stats_pph, s.pagesPerHour),
                    cell,
                )
                StatCard(stringResource(R.string.stats_longest), duration(s.longestSessionMs), cell)
                StatCard(stringResource(R.string.stats_finished), ui.finished.toString(), cell)
                s.bestDay?.let { d ->
                    StatCard(
                        stringResource(R.string.stats_best_day),
                        stringResource(R.string.stats_best_day_value, duration(s.bestDayMs), shortDate(d, locale)),
                        cell,
                    )
                }
                StatCard(stringResource(R.string.stats_best), pluralStringResource(R.plurals.stats_days, s.bestStreak, s.bestStreak), cell)
            }
        }

        if (achievements != null) {
            item(key = "achievements") {
                achievements()
            }
        }

        if (showTopTitles && s.topTitles.isNotEmpty()) {
            item(key = "top_titles") {
                YomuCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.stats_top_titles), style = MaterialTheme.typography.titleMedium)
                        val max = s.topTitles.maxOf { it.ms }.coerceAtLeast(1)
                        s.topTitles.forEach { t ->
                            val info = ui.titles[t.key]
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val cover: Any? = info?.cover?.let { c -> if (t.key.startsWith("b:")) File(c) else c }
                                CoverImage(cover, info?.title ?: "?", Modifier.width(40.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(info?.title ?: stringResource(R.string.stats_deleted_title), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        stringResource(R.string.stats_pair, duration(t.ms), pluralStringResource(R.plurals.stats_sessions_count, t.sessions, t.sessions)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    LinearProgressIndicator(
                                        progress = { t.ms.toFloat() / max },
                                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp),
                                        drawStopIndicator = {},
                                    )
                                }
                            }
                        }
                        if (s.titlesCount > s.topTitles.size) {
                            Text(
                                pluralStringResource(R.plurals.stats_titles_total, s.titlesCount, s.titlesCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        if (ui.favoriteGenres.isNotEmpty()) {
            item(key = "genres") {
                FavoriteGenresCard(ui.favoriteGenres)
            }
        }

        item(key = "heatmap") {
            YomuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Dimens.l)) {
                    Text(stringResource(R.string.stats_heatmap), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Heatmap(s)
                }
            }
        }

        if (s.totalMs > 0) {
            item(key = "time_distribution") {
                YomuCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Dimens.l)) {
                        Text(stringResource(R.string.stats_by_hour), style = MaterialTheme.typography.titleMedium)
                        val peak = s.byHour.indices.maxBy { s.byHour[it] }
                        Text(stringResource(R.string.stats_peak_hour, partOfDay(peak)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        SimpleBars(s.byHour, labels = (0..23).map { if (it % 6 == 0) "$it" else "" }, height = 96)
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.stats_by_weekday), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        SimpleBars(s.byWeekday, labels = DayOfWeek.entries.map { it.getDisplayName(TextStyle.SHORT, locale) }, height = 96)
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteGenresCard(genres: List<GenreReading>) {
    YomuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.stats_favorite_genres), style = MaterialTheme.typography.titleMedium)
            val maxMs = genres.maxOf { it.readingMs }.coerceAtLeast(1L)
            genres.forEach { genre ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = genre.genre,
                            style = MaterialTheme.typography.titleSmall,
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
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (genre.readingMs.toFloat() / maxMs).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        drawStopIndicator = {},
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayCard(s: StatsSummary, goalMinutes: Int) {
    val minutes = (s.todayMs / 60_000).toInt()
    val goal = goalMinutes.coerceAtLeast(1)
    YomuCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(Dimens.l), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { (minutes.toFloat() / goal).coerceIn(0f, 1f) },
                    modifier = Modifier.size(64.dp),
                    strokeWidth = 7.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Text("$minutes", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.stats_today_of_goal, minutes, goal), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (minutes >= goal) stringResource(R.string.stats_goal_reached) else stringResource(R.string.stats_goal_left, goal - minutes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Default.LocalFireDepartment, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                    Text(
                        stringResource(
                            R.string.stats_streak_line,
                            stringResource(R.string.stats_streak),
                            pluralStringResource(R.plurals.stats_days, s.streakDays, s.streakDays),
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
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
    var selected by remember(s) { mutableStateOf<Int?>(null) }
    val bar = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val goalColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
    val highlight = MaterialTheme.colorScheme.tertiary
    val daily = buckets.none { it.isMonth }
    val goalMs = goalMinutes * 60_000L
    val max = maxOf(buckets.maxOf { it.ms }, if (daily) goalMs else 0L).coerceAtLeast(60_000L)
    // A month and its first day are different buckets. New dates start at their actual height.
    val heights = buckets.map { bucket ->
        key(bucket.start, bucket.isMonth) {
            animateFloatAsState(bucket.ms.toFloat() / max, motionSpec(tween(240, easing = GlassEase)), label = "reading-duration")
        }
    }
    val locale = TimeFormat.localeOf(LocalContext.current)
    val shown = selected?.let { buckets.getOrNull(it) } ?: buckets.lastOrNull()
    shown?.let { b ->
        val label = if (b.isMonth) b.start.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) } + " " + b.start.year
        else shortDate(b.start, locale)
        Text("$label: ${duration(b.ms)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(8.dp))
    val description = buckets.joinToString { (it.ms / 60_000).toString() }
    Canvas(
        Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = description }
            .pointerInput(buckets) {
                detectTapGestures { o ->
                    val w = size.width.toFloat() / buckets.size
                    selected = (o.x / w).toInt().coerceIn(0, buckets.lastIndex)
                }
            },
    ) {
        val gap = if (buckets.size > 20) 2.dp.toPx() else 6.dp.toPx()
        val step = (size.width + gap) / buckets.size
        val w = (step - gap).coerceIn(1f, 44.dp.toPx())
        val highlightedIndex = selected ?: buckets.lastIndex
        buckets.forEachIndexed { i, b ->
            val x = step * (i + 0.5f) - (gap + w) / 2
            drawRoundRect(track, Offset(x, 0f), Size(w, size.height), CornerRadius(w / 4))
            val h = size.height * heights[i].value
            if (h > 0f) drawRoundRect(if (highlightedIndex == i) highlight else bar, Offset(x, size.height - h), Size(w, h), CornerRadius(w / 4))
        }
        if (daily && goalMs > 0) {
            val y = size.height - size.height * goalMs / max
            drawLine(goalColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.75.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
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
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        content = {
            ticks.forEach { (_, label) ->
                Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    ) { measurables, constraints ->
        val labels = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val width = constraints.maxWidth
        val gap = if (buckets.size > 20) 2.dp.toPx() else 6.dp.toPx()
        val step = (width + gap) / buckets.size
        layout(width, labels.maxOf { it.height }) {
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

/** GitHub-style calendar of the last weeks: one column per week, Monday on top. */
@Composable
private fun Heatmap(s: StatsSummary) {
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val full = MaterialTheme.colorScheme.primary
    val today = LocalDate.now()
    val weeks = StatsSummary.HEATMAP_WEEKS
    val max = (s.heatmap.values.maxOrNull() ?: 0L).coerceAtLeast(15 * 60_000L)
    val activeDays = s.heatmap.count { it.value > 0 }
    val locale = TimeFormat.localeOf(LocalContext.current)
    val description = stringResource(
        R.string.stats_heatmap_description, shortDate(s.heatmapStart, locale), shortDate(today, locale), activeDays,
    )
    var expanded by remember { mutableStateOf(false) }
    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = description }) {
        val gap = 3.dp.toPx()
        val cell = minOf((size.width - gap * (weeks - 1)) / weeks, (size.height - gap * 6) / 7)
        val left = (size.width - (cell * weeks + gap * (weeks - 1))) / 2
        for (w in 0 until weeks) {
            for (d in 0 until 7) {
                val day = s.heatmapStart.plusDays((w * 7 + d).toLong())
                if (day.isAfter(today)) continue
                val ms = s.heatmap[day] ?: 0L
                val color = if (ms <= 0) empty else lerp(empty, full, (0.25f + 0.75f * (ms.toFloat() / max)).coerceIn(0f, 1f))
                drawRoundRect(color, Offset(left + w * (cell + gap), d * (cell + gap)), Size(cell, cell), CornerRadius(cell / 4))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.stats_less), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        listOf(0f, 0.35f, 0.65f, 1f).forEach { f ->
            Canvas(Modifier.padding(horizontal = 2.dp).size(10.dp)) { drawRoundRect(if (f == 0f) empty else lerp(empty, full, f), cornerRadius = CornerRadius(3f)) }
        }
        Text(stringResource(R.string.stats_more), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    TextButton(onClick = { expanded = !expanded }) {
        Text(stringResource(if (expanded) R.string.stats_hide_days else R.string.stats_show_days))
    }
    if (expanded) {
        for (offset in 0 until weeks * 7) {
            val day = s.heatmapStart.plusDays(offset.toLong())
            if (day > today) break
            Text(
                stringResource(R.string.stats_pair, shortDate(day, locale), duration(s.heatmap[day] ?: 0L)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun SimpleBars(values: List<Long>, labels: List<String>, height: Int) {
    val bar = MaterialTheme.colorScheme.secondary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Canvas(Modifier.fillMaxWidth().height(height.dp)) {
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (values.size - 1)) / values.size
        values.forEachIndexed { i, v ->
            val x = i * (w + gap)
            drawRoundRect(track, Offset(x, 0f), Size(w, size.height), CornerRadius(w / 4))
            val h = size.height * v / max
            if (h > 0f) drawRoundRect(bar, Offset(x, size.height - h), Size(w, h), CornerRadius(w / 4))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        labels.forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
                Text(stringResource(R.string.stats_goal_minutes, value.toInt()), style = MaterialTheme.typography.headlineSmall)
                Slider(value = value, onValueChange = { value = (it / 5).toInt() * 5f }, valueRange = 5f..180f, steps = 34)
                Text(stringResource(R.string.stats_goal_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier = Modifier) {
    YomuCompactCard(modifier.widthIn(min = 140.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge)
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
