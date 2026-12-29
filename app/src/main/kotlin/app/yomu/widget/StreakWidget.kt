package app.yomu.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import app.yomu.AppLockController
import app.yomu.R
import app.yomu.core.datastore.AppSettings
import app.yomu.domain.model.ReadingSession
import app.yomu.domain.repository.StatsRepository
import app.yomu.domain.stats.StatsCalculator
import app.yomu.domain.stats.StatsPeriod
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import timber.log.Timber
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * The "Reading streak" home-screen widget: days in a row, daily goal ring, and a 7-day activity chart on wide sizes.
 * Tapping opens Statistics directly; follows privacy rules (incognito/locked) and the active Yomu theme.
 */
class StreakWidget : BaseYomuWidgetProvider() {
    override val scope: CoroutineScope get() = StreakWidgets.scope
    override fun startObserving(appContext: Context) = StreakWidgets.start(appContext)
    override fun stopObserving() = StreakWidgets.stop()
    override suspend fun refreshNow(appContext: Context) = StreakWidgets.refresh(appContext)
}

object StreakWidgets : KoinComponent {
    internal data class Streak(
        val days: Int,
        val todayMs: Long,
        val hasSessions: Boolean,
        val bestStreak: Int = 0,
        val dailyGoalMinutes: Int = 20,
        val lastSevenDaysMs: List<Long> = emptyList(),
        val lastSevenLabels: List<String> = emptyList(),
        val hidden: Boolean = false,
    )

    private data class State(val streak: Streak, val theme: WidgetTheme)

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    internal fun widgetIds(context: Context): IntArray = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, StreakWidget::class.java))
    }.getOrDefault(IntArray(0))

    /** Keeps the widget current while the process lives; only starts when a widget is on the home screen. */
    @OptIn(FlowPreview::class)
    @Synchronized
    fun start(context: Context) {
        if (job?.isActive == true || widgetIds(context).isEmpty()) return
        job = scope.launch {
            observeState(context).debounce(DEBOUNCE_MS).distinctUntilChanged().collectLatest { state ->
                runCatching { render(context, state) }.onFailure { Timber.w(it, "Streak widget update failed") }
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
    }

    suspend fun refresh(context: Context) {
        runCatching { render(context, observeState(context).first()) }
            .onFailure { Timber.w(it, "Streak widget update failed") }
    }

    private fun observeState(context: Context): Flow<State> {
        val stats = get<StatsRepository>()
        val settings = get<AppSettings>()
        val lock = get<AppLockController>()
        val streakFlow = combine(
            stats.observeSessions(),
            settings.dailyGoalMinutes.flow,
            settings.incognito.flow,
            lock.locked,
        ) { sessions, goalMin, incognito, locked ->
            if (incognito || locked != false) {
                Streak(0, 0, false, dailyGoalMinutes = goalMin.coerceAtLeast(1), hidden = true)
            } else {
                summarize(sessions, dailyGoalMinutes = goalMin.coerceAtLeast(1))
            }
        }
        return combine(streakFlow, WidgetThemes.observe(context, settings)) { streak, theme ->
            State(streak, theme)
        }
    }

    internal fun summarize(
        sessions: List<ReadingSession>,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
        dailyGoalMinutes: Int = 20,
    ): Streak {
        if (sessions.isEmpty()) return Streak(0, 0, false, dailyGoalMinutes = dailyGoalMinutes)
        val summary = StatsCalculator.compute(sessions, StatsPeriod.WEEK, now, zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val locale = Locale.getDefault()
        val byDate = summary.buckets.associate { it.start to it.ms }
        val daysMs = (6 downTo 0).map { offset -> byDate[today.minusDays(offset.toLong())] ?: 0L }
        val labels = (6 downTo 0).map { offset ->
            today.minusDays(offset.toLong()).dayOfWeek
                .getDisplayName(TextStyle.NARROW, locale)
                .uppercase(locale)
        }
        return Streak(
            days = summary.streakDays,
            todayMs = summary.todayMs,
            hasSessions = true,
            bestStreak = summary.bestStreak,
            dailyGoalMinutes = dailyGoalMinutes,
            lastSevenDaysMs = daysMs,
            lastSevenLabels = labels,
        )
    }

    private suspend fun render(context: Context, state: State) {
        val ids = widgetIds(context)
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context)
        ids.forEach { id ->
            manager.updateAppWidget(
                id,
                sizedWidgetViews(manager.getAppWidgetOptions(id)) { width, height ->
                    views(context, state.streak, state.theme, id, width, height)
                },
            )
        }
    }

    internal fun views(
        context: Context,
        streak: Streak,
        theme: WidgetTheme,
        widgetId: Int,
        width: Int? = null,
        height: Int? = null,
    ): RemoteViews {
        val isCompactStrip = height != null && height < COMPACT_HEIGHT_DP
        val isWide = !isCompactStrip && width != null && width >= WIDE_WIDTH_DP
        val layout = when {
            isCompactStrip -> R.layout.widget_streak_compact
            isWide -> R.layout.widget_streak_wide
            else -> R.layout.widget_streak
        }
        val v = RemoteViews(context.packageName, layout)
        v.applyCardBackground(R.id.widget_streak_root, theme)
        v.applyGlassCircle(R.id.widget_streak_icon, theme)
        v.tintIcon(R.id.widget_streak_icon, theme.accent)
        v.setTextColor(R.id.widget_streak_number, theme.accent)
        v.setTextColor(R.id.widget_streak_days, theme.onBackground)
        v.tintBackground(R.id.widget_streak_today, theme.accentSurface)
        v.setTextColor(R.id.widget_streak_today, theme.onAccentSurface)
        v.setTextColor(R.id.widget_streak_empty, theme.onBackgroundVariant)
        if (!isCompactStrip) {
            v.applyGlassTile(R.id.widget_streak_empty, theme)
            v.setTextColor(R.id.widget_streak_header_title, if (isWide) theme.onBackground else theme.onBackgroundVariant)
        }

        val openStats = WidgetIntents.openStats(context, widgetId * REQUESTS_PER_WIDGET)
        v.setOnClickPendingIntent(R.id.widget_streak_root, openStats)
        v.setOnClickPendingIntent(R.id.widget_streak_empty, openStats)

        if (!streak.hasSessions) {
            v.setViewVisibility(R.id.widget_streak_body, View.GONE)
            v.setViewVisibility(R.id.widget_streak_empty, View.VISIBLE)
            v.setTextViewText(R.id.widget_streak_number, "0")
            v.setTextViewText(
                R.id.widget_streak_empty,
                context.getString(if (streak.hidden) R.string.widget_privacy_hidden else R.string.widget_streak_empty),
            )
            if (isWide) v.setTextViewText(R.id.widget_streak_best, "")
            return v
        }

        v.setViewVisibility(R.id.widget_streak_body, View.VISIBLE)
        v.setViewVisibility(R.id.widget_streak_empty, View.GONE)
        v.setTextViewText(R.id.widget_streak_number, streak.days.toString())
        val days = if (streak.days <= 0) {
            context.getString(R.string.widget_streak_days_zero)
        } else {
            context.resources.getQuantityString(R.plurals.widget_streak_days, streak.days)
        }
        v.setTextViewText(R.id.widget_streak_days, days)
        val today = if (streak.todayMs > 0) {
            context.getString(R.string.widget_streak_today, duration(context, streak.todayMs))
        } else {
            context.getString(R.string.widget_streak_today_none)
        }
        v.setTextViewText(R.id.widget_streak_today, today)

        val goalMs = streak.dailyGoalMinutes.coerceAtLeast(1) * 60_000L
        val goalFraction = (streak.todayMs.toFloat() / goalMs.toFloat()).coerceIn(0f, 1f)

        if (!isCompactStrip && !isWide) {
            v.setImageViewBitmap(R.id.widget_streak_ring, WidgetGraphics.goalRing(context, goalFraction, theme, 52))
        }
        if (isWide) {
            v.setTextColor(R.id.widget_streak_best, theme.onBackgroundVariant)
            v.applyGlassTile(R.id.widget_streak_chart_box, theme)
            val bestLabel = if (streak.bestStreak > 0) {
                context.getString(R.string.widget_streak_best, streak.bestStreak)
            } else {
                ""
            }
            v.setTextViewText(R.id.widget_streak_best, bestLabel)
            val rawDays = streak.lastSevenDaysMs.ifEmpty { List(7) { 0L } }
            val maxMs = maxOf(rawDays.maxOrNull() ?: 0L, goalMs).coerceAtLeast(60_000L)
            val fractions = rawDays.map { (it.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f) }
            val goalLine = (goalMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f)
            val chart = WidgetGraphics.weeklyChart(
                context = context,
                dayFractions = fractions,
                dayLabels = streak.lastSevenLabels,
                todayIndex = fractions.lastIndex,
                goalFraction = goalLine,
                theme = theme,
            )
            v.setImageViewBitmap(R.id.widget_streak_chart, chart)
        }
        return v
    }

    /** "12 min" or "1 h 5 min"; a session shorter than a minute still reads as a minute. */
    internal fun duration(context: Context, ms: Long): String {
        val minutes = (ms / 60_000).toInt().coerceAtLeast(1)
        return if (minutes < 60) {
            context.getString(R.string.widget_streak_minutes, minutes)
        } else {
            context.getString(R.string.widget_streak_hours, minutes / 60, minutes % 60)
        }
    }

    private const val DEBOUNCE_MS = 1_500L
    private const val REQUESTS_PER_WIDGET = 2
    private const val COMPACT_HEIGHT_DP = 110
    private const val WIDE_WIDTH_DP = 240
}
