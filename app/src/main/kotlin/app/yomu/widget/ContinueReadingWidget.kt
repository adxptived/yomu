package app.yomu.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import app.yomu.AppLockController
import app.yomu.R
import app.yomu.core.datastore.AppSettings
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.repository.BookRepositoryImpl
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
import kotlin.math.roundToInt

/** A book or an online title on the "Continue reading" widget. */
data class WidgetEntry(
    val id: Long,
    val online: Boolean,
    val title: String,
    val author: String?,
    val progress: Float,
    val unread: Int,
    val cover: String?,
    val time: Long,
)

/**
 * The "Continue reading" home-screen widget: the books and online titles in progress, the most recent first.
 * Adapts between a compact Hero card (large cover + progress pill) and a multi-row list with quick search.
 */
class ContinueReadingWidget : BaseYomuWidgetProvider() {
    override val scope: CoroutineScope get() = ContinueWidgets.scope
    override fun startObserving(appContext: Context) = ContinueWidgets.start(appContext)
    override fun stopObserving() = ContinueWidgets.stop()
    override suspend fun refreshNow(appContext: Context) = ContinueWidgets.refresh(appContext)
}

object ContinueWidgets : KoinComponent {
    const val ACTION_OPEN_BOOK = "app.yomu.action.WIDGET_OPEN_BOOK"
    const val ACTION_OPEN_ONLINE = "app.yomu.action.WIDGET_OPEN_ONLINE"
    const val EXTRA_ID = "app.yomu.extra.ID"
    private const val MAX_ROWS = 3

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val rowIds = intArrayOf(R.id.widget_row_0, R.id.widget_row_1, R.id.widget_row_2)
    private val coverIds = intArrayOf(R.id.widget_cover_0, R.id.widget_cover_1, R.id.widget_cover_2)
    private val titleIds = intArrayOf(R.id.widget_title_0, R.id.widget_title_1, R.id.widget_title_2)
    private val subtitleIds = intArrayOf(R.id.widget_subtitle_0, R.id.widget_subtitle_1, R.id.widget_subtitle_2)
    private val progressIds = intArrayOf(R.id.widget_progress_0, R.id.widget_progress_1, R.id.widget_progress_2)
    private val percentIds = intArrayOf(R.id.widget_percent_0, R.id.widget_percent_1, R.id.widget_percent_2)

    private data class State(
        val entries: List<WidgetEntry>,
        val hidden: Boolean,
        val theme: WidgetTheme,
    )

    fun widgetIds(context: Context): IntArray = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, ContinueReadingWidget::class.java))
    }.getOrDefault(IntArray(0))

    /** Keeps the widgets up to date while the app process lives (only when there is a widget on the home screen). */
    @OptIn(FlowPreview::class)
    @Synchronized
    fun start(context: Context) {
        if (job?.isActive == true || widgetIds(context).isEmpty()) return
        job = scope.launch {
            observeState(context).debounce(DEBOUNCE_MS).distinctUntilChanged().collectLatest { state ->
                runCatching { render(context, state) }.onFailure { Timber.w(it, "Widget update failed") }
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
    }

    /** Redraws the widgets right away (a widget was added, resized or the system asked for it). */
    suspend fun refresh(context: Context) {
        runCatching { render(context, observeState(context).first()) }
            .onFailure { Timber.w(it, "Widget update failed") }
    }

    private fun observeState(context: Context): Flow<State> {
        val books = get<BookRepositoryImpl>()
        val catalog = get<CatalogRepository>()
        val settings = get<AppSettings>()
        val lock = get<AppLockController>()
        val itemsFlow = combine(
            books.observeContinueReading(MAX_ROWS),
            catalog.observeFavorites(),
            settings.hideCovers.flow,
            settings.incognito.flow,
            lock.locked,
        ) { b, o, hide, incognito, locked ->
            if (incognito || locked != false) return@combine emptyList<WidgetEntry>() to true
            val local = b.map {
                WidgetEntry(
                    id = it.id,
                    online = false,
                    title = it.title,
                    author = it.authors.firstOrNull(),
                    progress = it.progress,
                    unread = 0,
                    cover = it.coverPath.takeUnless { hide },
                    time = it.lastReadAt ?: 0,
                )
            }
            val remote = o.filter { it.lastReadAt > 0 && it.unread > 0 }.map { e ->
                val fraction = if (e.chapterCount <= 0) 0f else (e.chapterCount - e.unread).coerceAtLeast(0).toFloat() / e.chapterCount
                WidgetEntry(
                    id = e.id,
                    online = true,
                    title = e.title,
                    author = e.author,
                    progress = fraction,
                    unread = e.unread,
                    cover = e.coverUrl.takeUnless { hide },
                    time = e.lastReadAt,
                )
            }
            (local + remote).sortedByDescending { it.time }.take(MAX_ROWS) to false
        }
        return combine(itemsFlow, WidgetThemes.observe(context, settings)) { (list, hidden), theme ->
            State(list, hidden, theme)
        }
    }

    private suspend fun render(context: Context, state: State) {
        val ids = widgetIds(context)
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context)
        val listCovers = state.entries.associate { e ->
            e.key to if (state.theme.showCovers) {
                WidgetCoverLoader.load(context, e.cover, e.online, WidgetCoverLoader.LIST_W, WidgetCoverLoader.LIST_H, 14f)
            } else {
                null
            }
        }
        val heroCover = if (state.theme.showCovers) {
            state.entries.firstOrNull()?.let { e ->
                WidgetCoverLoader.load(context, e.cover, e.online, WidgetCoverLoader.HERO_W, WidgetCoverLoader.HERO_H, 20f)
            }
        } else {
            null
        }
        ids.forEach { id ->
            manager.updateAppWidget(
                id,
                sizedWidgetViews(manager.getAppWidgetOptions(id)) { width, height ->
                    val rows = rowsFor(width, height)
                    val useHero = state.entries.isNotEmpty() && (rows == 1 || (state.entries.size == 1 && (height ?: 200) < 170))
                    if (useHero) {
                        heroViews(context, state.entries.first(), heroCover, state.theme, id)
                    } else {
                        listViews(context, state, listCovers, rows, id)
                    }
                },
            )
        }
    }

    private val WidgetEntry.key: String get() = (if (online) "o" else "b") + id

    /** How many rows fit the widget: a small tile shows one useful item, a wide one shows the list. */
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

    private fun heroViews(
        context: Context,
        entry: WidgetEntry,
        cover: Bitmap?,
        theme: WidgetTheme,
        widgetId: Int,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_continue_hero)
        v.applyCardBackground(R.id.widget_root, theme)
        v.setTextColor(R.id.widget_header_title, theme.accent)
        v.setTextColor(R.id.widget_title_0, theme.onBackground)
        v.setTextColor(R.id.widget_subtitle_0, theme.onBackgroundVariant)
        v.tintBackground(R.id.widget_percent_0, theme.accentSurface)
        v.setTextColor(R.id.widget_percent_0, theme.onAccentSurface)

        v.setTextViewText(R.id.widget_title_0, entry.title)
        val subtitle = subtitleFor(context, entry)
        v.setViewVisibility(R.id.widget_subtitle_0, if (subtitle.isBlank()) View.GONE else View.VISIBLE)
        v.setTextViewText(R.id.widget_subtitle_0, subtitle)
        val percent = (entry.progress.coerceIn(0f, 1f) * 100).roundToInt()
        v.setViewVisibility(R.id.widget_percent_0, if (theme.showPercent) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.widget_percent_0, "$percent%")
        v.setImageViewBitmap(R.id.widget_progress_0, WidgetGraphics.progressBar(context, entry.progress, theme, 5f))
        v.setImageViewBitmap(
            R.id.widget_cover_0,
            cover ?: WidgetGraphics.coverPlaceholder(
                context,
                WidgetCoverLoader.HERO_W,
                WidgetCoverLoader.HERO_H,
                20f,
                R.drawable.widget_ic_book,
                theme,
                seed = entry.title,
            ),
        )
        val openEntry = openIntent(context, entry, widgetId * REQUESTS_PER_WIDGET + 1)
        v.setOnClickPendingIntent(R.id.widget_root, openEntry)
        return v
    }

    private fun listViews(
        context: Context,
        state: State,
        covers: Map<String, Bitmap?>,
        rows: Int,
        widgetId: Int,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_continue)
        val theme = state.theme
        v.applyCardBackground(R.id.widget_root, theme)
        v.applyGlassCircle(R.id.widget_header_icon, theme)
        v.tintIcon(R.id.widget_header_icon, theme.accent)
        v.setTextColor(R.id.widget_header_title, theme.onBackground)
        v.applyGlassCircle(R.id.widget_search_btn, theme)
        v.tintIcon(R.id.widget_search_btn, theme.onBackground)
        v.setTextColor(R.id.widget_empty, theme.onBackgroundVariant)

        val openApp = WidgetIntents.openApp(context, widgetId * REQUESTS_PER_WIDGET)
        v.setOnClickPendingIntent(R.id.widget_header, openApp)
        v.setOnClickPendingIntent(R.id.widget_empty, openApp)
        v.setOnClickPendingIntent(R.id.widget_search_btn, WidgetIntents.openSearch(context, widgetId * REQUESTS_PER_WIDGET + 5))

        val list = state.entries
        v.setViewVisibility(R.id.widget_empty, if (list.isEmpty()) View.VISIBLE else View.GONE)
        if (list.isEmpty()) {
            v.setTextViewText(
                R.id.widget_empty,
                context.getString(if (state.hidden) R.string.widget_privacy_hidden else R.string.widget_continue_empty),
            )
        }
        for (i in 0 until MAX_ROWS) {
            val e = list.getOrNull(i)
            if (e == null || i >= rows) {
                v.setViewVisibility(rowIds[i], View.GONE)
                continue
            }
            v.setViewVisibility(rowIds[i], View.VISIBLE)
            v.applyGlassTile(rowIds[i], theme)
            v.setTextColor(titleIds[i], theme.onBackground)
            v.setTextColor(subtitleIds[i], theme.onBackgroundVariant)
            v.setTextColor(percentIds[i], theme.accent)

            v.setTextViewText(titleIds[i], e.title)
            val percent = (e.progress.coerceIn(0f, 1f) * 100).roundToInt()
            val subtitle = subtitleFor(context, e)
            v.setViewVisibility(subtitleIds[i], if (subtitle.isBlank()) View.GONE else View.VISIBLE)
            v.setTextViewText(subtitleIds[i], subtitle)
            v.setViewVisibility(percentIds[i], if (theme.showPercent) View.VISIBLE else View.GONE)
            v.setTextViewText(percentIds[i], "$percent%")
            v.setImageViewBitmap(progressIds[i], WidgetGraphics.progressBar(context, e.progress, theme, 5f))
            val cover = covers[e.key]
            v.setImageViewBitmap(
                coverIds[i],
                cover ?: WidgetGraphics.coverPlaceholder(
                    context,
                    WidgetCoverLoader.LIST_W,
                    WidgetCoverLoader.LIST_H,
                    14f,
                    R.drawable.widget_ic_book,
                    theme,
                    seed = e.title,
                ),
            )
            v.setOnClickPendingIntent(rowIds[i], openIntent(context, e, widgetId * REQUESTS_PER_WIDGET + i + 1))
        }
        return v
    }

    private fun subtitleFor(context: Context, e: WidgetEntry): String = if (e.online) {
        context.resources.getQuantityString(R.plurals.widget_unread_chapters, e.unread, e.unread)
    } else {
        e.author?.takeIf { it.isNotBlank() }.orEmpty()
    }

    private fun openIntent(context: Context, e: WidgetEntry, requestCode: Int) = if (e.online) {
        WidgetIntents.openOnline(context, e.id, requestCode, "yomu-widget")
    } else {
        WidgetIntents.openBook(context, e.id, requestCode, "yomu-widget")
    }

    private const val DEBOUNCE_MS = 1_500L
    private const val HEADER_DP = 52
    private const val ROW_DP = 62
    private const val SMALL_HEIGHT_DP = 120
    private const val SMALL_WIDTH_DP = 200
    private const val WIDE_WIDTH_DP = 300
    private const val REQUESTS_PER_WIDGET = 8
}
