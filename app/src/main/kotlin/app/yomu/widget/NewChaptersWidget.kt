package app.yomu.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import app.yomu.AppLockController
import app.yomu.R
import app.yomu.core.database.NewChapterRow
import app.yomu.core.datastore.AppSettings
import app.yomu.data.catalog.CatalogRepository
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import timber.log.Timber

/**
 * The "New chapters" home-screen widget (U03): new unread chapters of favourite titles, from the local database.
 *
 * It never asks a source: the projection is what the last update check found. Respects hideCovers, incognito,
 * AppLockController, and the active Yomu theme.
 */
class NewChaptersWidget : BaseYomuWidgetProvider() {
    override val scope: CoroutineScope get() = NewChaptersWidgets.scope
    override fun startObserving(appContext: Context) = NewChaptersWidgets.start(appContext)
    override fun stopObserving() = NewChaptersWidgets.stop()
    override suspend fun refreshNow(appContext: Context) = NewChaptersWidgets.refresh(appContext)
}

object NewChaptersWidgets : KoinComponent {
    const val ACTION_OPEN_CHAPTER = "app.yomu.action.WIDGET_OPEN_CHAPTER"
    const val ACTION_OPEN_UPDATES = "app.yomu.action.WIDGET_OPEN_UPDATES"
    const val EXTRA_ID = "app.yomu.extra.ID"
    private const val MAX_ROWS = 3
    private const val HEADER_DP = 52
    private const val ROW_DP = 62
    private const val SMALL_HEIGHT_DP = 120
    private const val SMALL_WIDTH_DP = 200
    private const val WIDE_WIDTH_DP = 300

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val refreshMutex = Mutex()

    private val rowIds = intArrayOf(R.id.nc_row_0, R.id.nc_row_1, R.id.nc_row_2)
    private val coverIds = intArrayOf(R.id.nc_cover_0, R.id.nc_cover_1, R.id.nc_cover_2)
    private val titleIds = intArrayOf(R.id.nc_title_0, R.id.nc_title_1, R.id.nc_title_2)
    private val subtitleIds = intArrayOf(R.id.nc_subtitle_0, R.id.nc_subtitle_1, R.id.nc_subtitle_2)
    private val dotIds = intArrayOf(R.id.nc_dot_0, R.id.nc_dot_1, R.id.nc_dot_2)
    private val chevronIds = intArrayOf(R.id.nc_chevron_0, R.id.nc_chevron_1, R.id.nc_chevron_2)

    fun widgetIds(context: Context): IntArray = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, NewChaptersWidget::class.java))
    }.getOrDefault(IntArray(0))

    /** Keeps the widget current while the process lives; only starts when a widget is on the home screen. */
    @OptIn(FlowPreview::class)
    @Synchronized
    fun start(context: Context) {
        if (job?.isActive == true || widgetIds(context).isEmpty()) return
        job = scope.launch {
            observeState(context).debounce(DEBOUNCE_MS).distinctUntilChanged().collectLatest { data ->
                refreshMutex.withLock {
                    runCatching { render(context, data) }.onFailure { Timber.w(it, "New chapters widget update failed") }
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
    }

    suspend fun refresh(context: Context) {
        refreshMutex.withLock {
            runCatching { render(context, observeState(context).first()) }
                .onFailure { Timber.w(it, "New chapters widget update failed") }
        }
    }

    private data class WidgetData(
        val chapters: List<NewChapterRow>,
        val total: Int,
        val hideCovers: Boolean,
        val hidden: Boolean,
        val theme: WidgetTheme,
    )

    private fun observeState(context: Context): Flow<WidgetData> {
        val catalog = get<CatalogRepository>()
        val settings = get<AppSettings>()
        val lock = get<AppLockController>()
        val core = combine(
            catalog.observeNewChapters(MAX_ROWS),
            catalog.observeNewCount(),
            settings.hideCovers.flow,
            settings.incognito.flow,
            lock.locked,
        ) { chapters, total, hideCovers, incognito, locked ->
            val hidden = incognito || locked != false
            if (hidden) Triple(emptyList<NewChapterRow>(), 0, true to hideCovers)
            else Triple(chapters, total, false to hideCovers)
        }
        return combine(core, WidgetThemes.observe(context, settings)) { (chapters, total, flags), theme ->
            WidgetData(chapters, total, hideCovers = flags.second, hidden = flags.first, theme = theme)
        }
    }

    private suspend fun render(context: Context, data: WidgetData) {
        val ids = widgetIds(context)
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context)
        val hiddenNow = data.hidden || get<AppSettings>().incognito.get() || get<AppLockController>().locked.value != false
        val visible = if (hiddenNow) data.copy(chapters = emptyList(), total = 0, hidden = true) else data
        val covers = visible.chapters.associate { row ->
            row.chapterId to if (visible.hideCovers || !visible.theme.showCovers) {
                null
            } else {
                WidgetCoverLoader.load(context, row.coverUrl, online = true, WidgetCoverLoader.LIST_W, WidgetCoverLoader.LIST_H, 14f)
            }
        }
        ids.forEach { id ->
            val options = manager.getAppWidgetOptions(id)
            manager.updateAppWidget(
                id,
                sizedWidgetViews(options) { width, height ->
                    views(
                        context = context,
                        data = visible,
                        covers = covers,
                        rows = rowsFor(width, height),
                        widgetId = id,
                        compact = width?.let { it < SMALL_WIDTH_DP } == true,
                        tiny = width?.let { it < 125 } == true || height?.let { it < 92 } == true,
                    )
                },
            )
        }
    }

    /** A small tile shows one item; a wide one shows up to three. */
    private fun rowsFor(w: Int?, h: Int?): Int {
        if (h != null && h < SMALL_HEIGHT_DP) return 1
        val byHeight = h?.let { ((it - HEADER_DP) / ROW_DP).coerceAtLeast(1) } ?: MAX_ROWS
        val byWidth = when {
            w == null -> MAX_ROWS
            w < SMALL_WIDTH_DP -> 1
            w < WIDE_WIDTH_DP -> 2
            else -> MAX_ROWS
        }
        return minOf(byHeight, byWidth).coerceIn(1, MAX_ROWS)
    }

    internal fun rowsForTest(width: Int, height: Int): Int = rowsFor(width, height)

    private fun views(
        context: Context,
        data: WidgetData,
        covers: Map<Long, Bitmap?>,
        rows: Int,
        widgetId: Int,
        compact: Boolean,
        tiny: Boolean,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, if (tiny) R.layout.widget_new_chapters_tiny else R.layout.widget_new_chapters)
        val theme = data.theme
        val openUpdates = WidgetIntents.openUpdates(context, widgetId * REQUESTS_PER_WIDGET)
        v.setOnClickPendingIntent(R.id.nc_header, openUpdates)

        if (tiny) {
            v.tintBackground(R.id.nc_header, theme.accentSurface)
            v.setTextColor(R.id.nc_count, theme.onAccentSurface)
            v.setTextColor(R.id.nc_tiny_label, theme.onAccentSurface)
            v.setTextViewText(R.id.nc_count, "%d".format(data.total))
            val description = if (data.total > 0) {
                context.getString(R.string.widget_new_chapters_count, data.total)
            } else {
                context.getString(R.string.widget_new_chapters_label)
            }
            v.setContentDescription(R.id.nc_header, description)
            return v
        }

        v.applyCardBackground(R.id.nc_root, theme)
        v.applyGlassCircle(R.id.nc_header_icon, theme)
        v.tintIcon(R.id.nc_header_icon, theme.accent)
        v.setTextColor(R.id.nc_label, theme.onBackground)
        v.tintBackground(R.id.nc_count, theme.accentSurface)
        v.setTextColor(R.id.nc_count, theme.onAccentSurface)
        v.applyGlassTile(R.id.nc_empty, theme)
        v.setTextColor(R.id.nc_empty, theme.onBackgroundVariant)

        v.setOnClickPendingIntent(R.id.nc_empty, openUpdates)
        val showCount = data.total > 0 && theme.showBadges
        v.setViewVisibility(R.id.nc_count, if (showCount) View.VISIBLE else View.GONE)
        if (showCount) v.setTextViewText(R.id.nc_count, context.getString(R.string.widget_new_chapters_count, data.total))
        v.setViewVisibility(R.id.nc_label, if (compact && showCount) View.GONE else View.VISIBLE)
        v.setViewVisibility(R.id.nc_empty, if (data.chapters.isEmpty()) View.VISIBLE else View.GONE)
        if (data.chapters.isEmpty()) {
            v.setTextViewText(
                R.id.nc_empty,
                context.getString(if (data.hidden) R.string.widget_privacy_hidden else R.string.widget_new_chapters_empty),
            )
        }
        for (i in 0 until MAX_ROWS) {
            val row = data.chapters.getOrNull(i)
            if (row == null || i >= rows) {
                v.setViewVisibility(rowIds[i], View.GONE)
                continue
            }
            v.setViewVisibility(rowIds[i], View.VISIBLE)
            v.applyGlassTile(rowIds[i], theme)
            v.setTextColor(titleIds[i], theme.onBackground)
            v.setTextColor(subtitleIds[i], theme.onBackgroundVariant)
            v.tintIcon(dotIds[i], theme.accent)
            v.tintIcon(chevronIds[i], theme.onBackgroundVariant)

            v.setTextViewText(titleIds[i], row.title)
            v.setTextViewText(subtitleIds[i], row.chapter)
            val cover = covers[row.chapterId]
            v.setImageViewBitmap(
                coverIds[i],
                cover ?: WidgetGraphics.coverPlaceholder(
                    context,
                    WidgetCoverLoader.LIST_W,
                    WidgetCoverLoader.LIST_H,
                    14f,
                    R.drawable.widget_ic_book,
                    theme,
                ),
            )
            v.setOnClickPendingIntent(rowIds[i], WidgetIntents.openChapter(context, row.chapterId, widgetId * REQUESTS_PER_WIDGET + i + 1))
        }
        return v
    }

    private const val DEBOUNCE_MS = 1_500L
    private const val REQUESTS_PER_WIDGET = 8
}
