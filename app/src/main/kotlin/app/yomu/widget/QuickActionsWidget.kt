package app.yomu.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import app.yomu.AppLockController
import app.yomu.R
import app.yomu.core.datastore.AppSettings
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.repository.BookRepositoryImpl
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
import java.time.ZoneId

/**
 * The "Yomu Quick Hub" (4×1) home-screen command bar:
 * 1-tap Continue reading (opens latest book or online title), Global Search, Updates (with live new badge),
 * and Reading Statistics (with live streak badge).
 */
class QuickActionsWidget : BaseYomuWidgetProvider() {
    override val scope: CoroutineScope get() = QuickActionsWidgets.scope
    override fun startObserving(appContext: Context) = QuickActionsWidgets.start(appContext)
    override fun stopObserving() = QuickActionsWidgets.stop()
    override suspend fun refreshNow(appContext: Context) = QuickActionsWidgets.refresh(appContext)
}

object QuickActionsWidgets : KoinComponent {
    private const val DEBOUNCE_MS = 1_500L
    private const val REQUESTS_PER_WIDGET = 6

    internal data class ResumeTarget(val id: Long, val online: Boolean)

    private data class HubData(
        val resume: ResumeTarget?,
        val newChapters: Int,
        val streakDays: Int,
        val theme: WidgetTheme,
    )

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    internal fun widgetIds(context: Context): IntArray = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, QuickActionsWidget::class.java))
    }.getOrDefault(IntArray(0))

    @OptIn(FlowPreview::class)
    @Synchronized
    fun start(context: Context) {
        if (job?.isActive == true || widgetIds(context).isEmpty()) return
        job = scope.launch {
            observeState(context).debounce(DEBOUNCE_MS).distinctUntilChanged().collectLatest { data ->
                runCatching { render(context, data) }.onFailure { Timber.w(it, "Quick hub widget update failed") }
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
            .onFailure { Timber.w(it, "Quick hub widget update failed") }
    }

    private fun observeState(context: Context): Flow<HubData> {
        val books = get<BookRepositoryImpl>()
        val catalog = get<CatalogRepository>()
        val stats = get<StatsRepository>()
        val settings = get<AppSettings>()
        val lock = get<AppLockController>()

        val resumeFlow = combine(books.observeContinueReading(1), catalog.observeFavorites()) { b, o ->
            val latestBook = b.firstOrNull()
            val latestOnline = o.filter { it.lastReadAt > 0 && it.unread > 0 }.maxByOrNull { it.lastReadAt }
            val bookTime = latestBook?.lastReadAt ?: -1L
            val onlineTime = latestOnline?.lastReadAt ?: -1L
            when {
                latestBook != null && bookTime >= onlineTime -> ResumeTarget(latestBook.id, online = false)
                latestOnline != null -> ResumeTarget(latestOnline.id, online = true)
                else -> null
            }
        }
        val core = combine(
            resumeFlow,
            catalog.observeNewCount(),
            stats.observeSessions(),
            settings.incognito.flow,
            lock.locked,
        ) { resume, newCount, sessions, incognito, locked ->
            if (incognito || locked != false) return@combine Triple(null, 0, 0)
            val streak = if (sessions.isEmpty()) 0 else {
                StatsCalculator.compute(sessions, StatsPeriod.WEEK, System.currentTimeMillis(), ZoneId.systemDefault()).streakDays
            }
            Triple(resume, newCount, streak)
        }
        return combine(core, WidgetThemes.observe(context, settings)) { (resume, newCount, streak), theme ->
            HubData(resume, newCount, streak, theme)
        }
    }

    private fun render(context: Context, data: HubData) {
        val ids = widgetIds(context)
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context)
        ids.forEach { id -> manager.updateAppWidget(id, views(context, data, id)) }
    }

    private fun views(context: Context, data: HubData, widgetId: Int): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_hub)
        val theme = data.theme
        v.applyCardBackground(R.id.widget_hub_root, theme)

        // 1. Continue tile (accented)
        v.tintBackground(R.id.widget_hub_continue, theme.accentSurface)
        v.tintIcon(R.id.widget_hub_continue_icon, theme.onAccentSurface)
        v.setTextColor(R.id.widget_hub_continue_label, theme.onAccentSurface)
        val continueIntent = when (val target = data.resume) {
            null -> WidgetIntents.openApp(context, widgetId * REQUESTS_PER_WIDGET)
            else -> if (target.online) {
                WidgetIntents.openOnline(context, target.id, widgetId * REQUESTS_PER_WIDGET, "yomu-hub")
            } else {
                WidgetIntents.openBook(context, target.id, widgetId * REQUESTS_PER_WIDGET, "yomu-hub")
            }
        }
        v.setOnClickPendingIntent(R.id.widget_hub_continue, continueIntent)

        // 2. Search tile
        v.applyGlassTile(R.id.widget_hub_search, theme)
        v.tintIcon(R.id.widget_hub_search_icon, theme.onBackground)
        v.setTextColor(R.id.widget_hub_search_label, theme.onBackground)
        v.setOnClickPendingIntent(R.id.widget_hub_search, WidgetIntents.openSearch(context, widgetId * REQUESTS_PER_WIDGET + 1))

        // 3. Updates tile
        v.applyGlassTile(R.id.widget_hub_updates, theme)
        v.tintIcon(R.id.widget_hub_updates_icon, theme.accent)
        v.setTextColor(R.id.widget_hub_updates_label, theme.onBackground)
        v.setOnClickPendingIntent(R.id.widget_hub_updates, WidgetIntents.openUpdates(context, widgetId * REQUESTS_PER_WIDGET + 2))
        if (data.newChapters > 0 && theme.showBadges) {
            v.setViewVisibility(R.id.widget_hub_updates_badge, View.VISIBLE)
            v.tintBackground(R.id.widget_hub_updates_badge, theme.accentSurface)
            v.setTextColor(R.id.widget_hub_updates_badge, theme.onAccentSurface)
            v.setTextViewText(R.id.widget_hub_updates_badge, if (data.newChapters > 99) "99+" else data.newChapters.toString())
        } else {
            v.setViewVisibility(R.id.widget_hub_updates_badge, View.GONE)
        }

        // 4. Stats tile
        v.applyGlassTile(R.id.widget_hub_stats, theme)
        v.tintIcon(R.id.widget_hub_stats_icon, theme.accent)
        v.setTextColor(R.id.widget_hub_stats_label, theme.onBackground)
        v.setOnClickPendingIntent(R.id.widget_hub_stats, WidgetIntents.openStats(context, widgetId * REQUESTS_PER_WIDGET + 3))
        if (data.streakDays > 0 && theme.showBadges) {
            v.setViewVisibility(R.id.widget_hub_stats_badge, View.VISIBLE)
            v.tintBackground(R.id.widget_hub_stats_badge, theme.accentSurface)
            v.setTextColor(R.id.widget_hub_stats_badge, theme.onAccentSurface)
            v.setTextViewText(R.id.widget_hub_stats_badge, data.streakDays.toString())
        } else {
            v.setViewVisibility(R.id.widget_hub_stats_badge, View.GONE)
        }
        return v
    }
}
