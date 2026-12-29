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
import app.yomu.domain.model.LibraryQuery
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

/**
 * The "Shelf" home-screen widget: titles of the shelf chosen in Settings → Library (or the whole library,
 * including both local books and online favorites). Adapts between a 3-cover bookshelf grid and a detailed list.
 */
class ShelfWidget : BaseYomuWidgetProvider() {
    override val scope: CoroutineScope get() = ShelfWidgets.scope
    override fun startObserving(appContext: Context) = ShelfWidgets.start(appContext)
    override fun stopObserving() = ShelfWidgets.stop()
    override suspend fun refreshNow(appContext: Context) = ShelfWidgets.refresh(appContext)
}

object ShelfWidgets : KoinComponent {
    internal data class ShelfItem(
        val id: Long,
        val online: Boolean,
        val title: String,
        val author: String,
        val cover: String?,
        val unread: Int,
        val sortTime: Long,
    ) {
        val key: String get() = (if (online) "o" else "b") + id
    }

    internal data class ShelfData(
        val header: String,
        val totalCount: Int,
        val items: List<ShelfItem>,
        val hidden: Boolean,
        val theme: WidgetTheme,
    )

    private const val MAX_ROWS = 3
    private const val HEADER_DP = 52
    private const val ROW_DP = 62
    private const val REQUESTS_PER_WIDGET = 8
    private const val DEBOUNCE_MS = 1_500L
    private const val GRID_MIN_WIDTH_DP = 240
    private const val GRID_MAX_HEIGHT_DP = 190

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val rowIds = intArrayOf(R.id.widget_shelf_row_0, R.id.widget_shelf_row_1, R.id.widget_shelf_row_2)
    private val coverIds = intArrayOf(R.id.widget_shelf_cover_0, R.id.widget_shelf_cover_1, R.id.widget_shelf_cover_2)
    private val titleIds = intArrayOf(R.id.widget_shelf_title_0, R.id.widget_shelf_title_1, R.id.widget_shelf_title_2)
    private val subtitleIds = intArrayOf(R.id.widget_shelf_subtitle_0, R.id.widget_shelf_subtitle_1, R.id.widget_shelf_subtitle_2)
    private val badgeIds = intArrayOf(R.id.widget_shelf_badge_0, R.id.widget_shelf_badge_1, R.id.widget_shelf_badge_2)
    private val chevronIds = intArrayOf(R.id.widget_shelf_chevron_0, R.id.widget_shelf_chevron_1, R.id.widget_shelf_chevron_2)

    internal fun widgetIds(context: Context): IntArray = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, ShelfWidget::class.java))
    }.getOrDefault(IntArray(0))

    /** Keeps the widget current while the process lives; only starts when a widget is on the home screen. */
    @OptIn(FlowPreview::class)
    @Synchronized
    fun start(context: Context) {
        if (job?.isActive == true || widgetIds(context).isEmpty()) return
        job = scope.launch {
            observeState(context).debounce(DEBOUNCE_MS).distinctUntilChanged().collectLatest { shelf ->
                runCatching { render(context, shelf) }.onFailure { Timber.w(it, "Shelf widget update failed") }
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
            .onFailure { Timber.w(it, "Shelf widget update failed") }
    }

    private data class Gate(val shelfId: Long, val hideCovers: Boolean, val incognito: Boolean, val locked: Boolean?)

    private fun gate(): Flow<Gate> {
        val settings = get<AppSettings>()
        val lock = get<AppLockController>()
        return combine(
            settings.widgetShelfId.flow,
            settings.hideCovers.flow,
            settings.incognito.flow,
            lock.locked,
        ) { shelfId, hide, incognito, locked -> Gate(shelfId, hide, incognito, locked) }
    }

    private fun observeState(context: Context): Flow<ShelfData> {
        val catalog = get<CatalogRepository>()
        val books = get<BookRepositoryImpl>()
        val settings = get<AppSettings>()
        val core = combine(
            catalog.observeFavorites(),
            books.observeBooks(LibraryQuery()),
            catalog.tabs.observe(),
            catalog.tabs.observeOnline(),
            gate(),
        ) { favorites, localBooks, shelves, memberships, gate ->
            if (gate.incognito || gate.locked != false) return@combine Triple("", 0, emptyList<ShelfItem>()) to true
            val onlineItems = if (gate.shelfId == 0L) {
                favorites
            } else {
                favorites.filter { gate.shelfId in memberships[it.id].orEmpty() }
            }.map { entry ->
                ShelfItem(
                    id = entry.id,
                    online = true,
                    title = entry.title,
                    author = entry.author.orEmpty(),
                    cover = entry.coverUrl.takeUnless { gate.hideCovers },
                    unread = entry.unread,
                    sortTime = maxOf(entry.lastReadAt, entry.addedAt),
                )
            }
            val localItems = if (gate.shelfId == 0L) {
                localBooks.map { book ->
                    ShelfItem(
                        id = book.id,
                        online = false,
                        title = book.title,
                        author = book.authors.firstOrNull().orEmpty(),
                        cover = book.coverPath.takeUnless { gate.hideCovers },
                        unread = 0,
                        sortTime = maxOf(book.lastReadAt ?: 0L, book.addedAt),
                    )
                }
            } else {
                emptyList()
            }
            val all = (onlineItems + localItems).sortedByDescending { it.sortTime }
            val header = shelves.firstOrNull { it.id == gate.shelfId }?.name.orEmpty()
            Triple(header, all.size, all.take(MAX_ROWS)) to false
        }
        return combine(core, WidgetThemes.observe(context, settings)) { (triple, hidden), theme ->
            ShelfData(triple.first, triple.second, triple.third, hidden, theme)
        }
    }

    private suspend fun render(context: Context, data: ShelfData) {
        val ids = widgetIds(context)
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context)
        val listCovers = data.items.associate { item ->
            item.key to if (data.theme.showCovers) {
                WidgetCoverLoader.load(context, item.cover, item.online, WidgetCoverLoader.LIST_W, WidgetCoverLoader.LIST_H, 14f)
            } else {
                null
            }
        }
        val gridCovers = data.items.take(2).associate { item ->
            item.key to if (data.theme.showCovers) {
                WidgetCoverLoader.load(context, item.cover, item.online, WidgetCoverLoader.LIST_W, WidgetCoverLoader.LIST_H, 14f)
            } else {
                null
            }
        }
        ids.forEach { id ->
            manager.updateAppWidget(
                id,
                sizedWidgetViews(manager.getAppWidgetOptions(id)) { width, height ->
                    val useGrid = data.items.size >= 2 &&
                        width != null && width >= GRID_MIN_WIDTH_DP &&
                        height != null && height in 115 until GRID_MAX_HEIGHT_DP
                    if (useGrid) {
                        gridViews(context, data, gridCovers, id)
                    } else {
                        listViews(context, data, listCovers, rowsFor(height), id)
                    }
                },
            )
        }
    }

    private fun rowsFor(height: Int?): Int {
        val h = height ?: return MAX_ROWS
        return ((h - HEADER_DP) / ROW_DP).coerceIn(1, MAX_ROWS)
    }

    private fun openIntent(context: Context, item: ShelfItem, requestCode: Int) = if (item.online) {
        WidgetIntents.openOnline(context, item.id, requestCode, "yomu-shelf")
    } else {
        WidgetIntents.openBook(context, item.id, requestCode, "yomu-shelf")
    }

    private fun gridViews(
        context: Context,
        data: ShelfData,
        covers: Map<String, Bitmap?>,
        widgetId: Int,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_shelf_grid)
        val theme = data.theme
        v.applyCardBackground(R.id.widget_shelf_root, theme)
        v.applyGlassCircle(R.id.widget_shelf_header_icon, theme)
        v.tintIcon(R.id.widget_shelf_header_icon, theme.accent)
        v.setTextColor(R.id.widget_shelf_header_text, theme.onBackground)
        v.setTextColor(R.id.widget_shelf_count, theme.onBackgroundVariant)

        v.setOnClickPendingIntent(R.id.widget_shelf_header, WidgetIntents.openApp(context, widgetId * REQUESTS_PER_WIDGET))
        v.setTextViewText(R.id.widget_shelf_header_text, data.header.ifBlank { context.getString(R.string.widget_shelf_label) })
        v.setViewVisibility(R.id.widget_shelf_count, if (data.totalCount > 0) View.VISIBLE else View.GONE)
        if (data.totalCount > 0) v.setTextViewText(R.id.widget_shelf_count, data.totalCount.toString())

        for (i in 0 until 2) {
            val item = data.items.getOrNull(i)
            if (item == null) {
                v.setViewVisibility(rowIds[i], View.GONE)
                continue
            }
            v.setViewVisibility(rowIds[i], View.VISIBLE)
            v.applyGlassTile(rowIds[i], theme)
            v.setTextColor(titleIds[i], theme.onBackground)
            v.setTextColor(subtitleIds[i], theme.onBackgroundVariant)
            v.setTextViewText(titleIds[i], item.title)
            v.setViewVisibility(subtitleIds[i], if (item.author.isBlank()) View.GONE else View.VISIBLE)
            v.setTextViewText(subtitleIds[i], item.author)

            if (item.unread > 0 && theme.showBadges) {
                v.setViewVisibility(badgeIds[i], View.VISIBLE)
                v.tintBackground(badgeIds[i], theme.accentSurface)
                v.setTextColor(badgeIds[i], theme.onAccentSurface)
                v.setTextViewText(badgeIds[i], item.unread.toString())
            } else {
                v.setViewVisibility(badgeIds[i], View.GONE)
            }
            val cover = covers[item.key] ?: WidgetGraphics.coverPlaceholder(
                context,
                WidgetCoverLoader.LIST_W,
                WidgetCoverLoader.LIST_H,
                14f,
                R.drawable.widget_ic_book,
                theme,
                seed = item.title,
            )
            v.setImageViewBitmap(coverIds[i], cover)
            v.setOnClickPendingIntent(rowIds[i], openIntent(context, item, widgetId * REQUESTS_PER_WIDGET + i + 1))
        }
        return v
    }

    private fun listViews(
        context: Context,
        data: ShelfData,
        covers: Map<String, Bitmap?>,
        rows: Int,
        widgetId: Int,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_shelf)
        val theme = data.theme
        v.applyCardBackground(R.id.widget_shelf_root, theme)
        v.applyGlassCircle(R.id.widget_shelf_header_icon, theme)
        v.tintIcon(R.id.widget_shelf_header_icon, theme.accent)
        v.setTextColor(R.id.widget_shelf_header_text, theme.onBackground)
        v.setTextColor(R.id.widget_shelf_count, theme.onBackgroundVariant)
        v.setTextColor(R.id.widget_shelf_empty, theme.onBackgroundVariant)

        val openApp = WidgetIntents.openApp(context, widgetId * REQUESTS_PER_WIDGET)
        v.setOnClickPendingIntent(R.id.widget_shelf_header, openApp)
        v.setOnClickPendingIntent(R.id.widget_shelf_empty, openApp)
        v.setTextViewText(R.id.widget_shelf_header_text, data.header.ifBlank { context.getString(R.string.widget_shelf_label) })
        v.setViewVisibility(R.id.widget_shelf_count, if (data.totalCount > 0) View.VISIBLE else View.GONE)
        if (data.totalCount > 0) v.setTextViewText(R.id.widget_shelf_count, data.totalCount.toString())

        v.setViewVisibility(R.id.widget_shelf_empty, if (data.items.isEmpty()) View.VISIBLE else View.GONE)
        if (data.items.isEmpty()) {
            v.setTextViewText(
                R.id.widget_shelf_empty,
                context.getString(if (data.hidden) R.string.widget_privacy_hidden else R.string.widget_shelf_empty),
            )
        }
        for (i in 0 until MAX_ROWS) {
            val item = data.items.getOrNull(i)
            if (item == null || i >= rows) {
                v.setViewVisibility(rowIds[i], View.GONE)
                continue
            }
            v.setViewVisibility(rowIds[i], View.VISIBLE)
            v.applyGlassTile(rowIds[i], theme)
            v.setTextColor(titleIds[i], theme.onBackground)
            v.setTextColor(subtitleIds[i], theme.onBackgroundVariant)
            v.tintIcon(chevronIds[i], theme.onBackgroundVariant)

            v.setTextViewText(titleIds[i], item.title)
            val subtitle = item.author.ifBlank {
                if (item.unread > 0) context.resources.getQuantityString(R.plurals.widget_unread_chapters, item.unread, item.unread) else ""
            }
            v.setViewVisibility(subtitleIds[i], if (subtitle.isBlank()) View.GONE else View.VISIBLE)
            v.setTextViewText(subtitleIds[i], subtitle)

            if (item.unread > 0 && theme.showBadges) {
                v.setViewVisibility(badgeIds[i], View.VISIBLE)
                v.tintBackground(badgeIds[i], theme.accentSurface)
                v.setTextColor(badgeIds[i], theme.onAccentSurface)
                v.setTextViewText(badgeIds[i], item.unread.toString())
            } else {
                v.setViewVisibility(badgeIds[i], View.GONE)
            }

            val listCover = covers[item.key] ?: WidgetGraphics.coverPlaceholder(
                context,
                WidgetCoverLoader.LIST_W,
                WidgetCoverLoader.LIST_H,
                14f,
                R.drawable.widget_ic_book,
                theme,
                seed = item.title,
            )
            v.setImageViewBitmap(coverIds[i], listCover)
            v.setOnClickPendingIntent(rowIds[i], openIntent(context, item, widgetId * REQUESTS_PER_WIDGET + i + 1))
        }
        return v
    }
}
