package app.yomu.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import app.yomu.R
import app.yomu.core.ui.components.coverPlaceholderColor
import app.yomu.core.datastore.AppSettings
import app.yomu.feature.audio.AudioWidgetContract
import app.yomu.feature.audio.AudioWidgetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.context.GlobalContext
import kotlin.math.roundToInt

/**
 * The audiobook transport widget (A03c).
 *
 * Yomu Liquid Glass media card supporting compact 4×1 and expanded 4×2 layouts: cover art, book/chapter title,
 * elapsed & remaining timestamps, playback speed badge, and explicit service intents for play/pause, back, forward.
 */
class AudioWidgetProvider : BaseYomuWidgetProvider() {
    override val scope get() = renderScope

    // The service and YomuApp already observe playback and privacy respectively.
    override fun startObserving(appContext: Context) = Unit
    override fun stopObserving() = Unit
    override suspend fun refreshNow(appContext: Context) = render(appContext)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AudioWidgetContract.ACTION_UPDATE) refreshAsync(context)
        else super.onReceive(context, intent)
    }

    internal suspend fun render(context: Context) {
        val ids = widgetIds(context)
        if (ids.isEmpty()) return
        val settings = GlobalContext.getOrNull()?.getOrNull<AppSettings>()
        val hideCovers = settings?.hideCovers?.get() ?: true
        val theme = settings?.let { WidgetThemes.current(context, it) }
        renderWith(context, hideCovers, theme, ids)
    }

    internal fun renderWith(
        context: Context,
        hideCovers: Boolean,
        theme: WidgetTheme?,
        ids: IntArray = widgetIds(context),
    ) = synchronized(renderLock) {
        if (ids.isEmpty()) return@synchronized
        val manager = AppWidgetManager.getInstance(context)
        val state = if (AudioWidgetContract.canExposePlayback()) AudioWidgetContract.read(context) else null
        val allowCovers = !hideCovers && (theme?.showCovers != false)
        val coverKey = if (state != null && allowCovers) {
            state.coverPath?.takeIf { it.isNotBlank() }?.let { "file:$it" } ?: "mono:${state.bookTitle}"
        } else null
        val cover = if (state != null && allowCovers) {
            loadSquareCover(state.coverPath) ?: monogram(state.bookTitle)
        } else null
        ids.forEach { id ->
            manager.updateAppWidget(
                id,
                sizedWidgetViews(manager.getAppWidgetOptions(id)) { width, height ->
                    views(context, state, cover, coverKey, theme, id, width, height)
                },
            )
        }
    }

    private fun views(
        context: Context,
        state: AudioWidgetState?,
        cover: Bitmap?,
        coverKey: String?,
        theme: WidgetTheme?,
        widgetId: Int,
        width: Int?,
        height: Int?,
    ): RemoteViews {
        // Some launchers allocate almost twice the minimum height for a single grid row.
        val roomy = (height ?: 0) >= 112 && (width ?: 0) >= 228
        val large = roomy && theme?.audioLargeCover == true
        val stacked = roomy && !large
        val layout = when {
            large -> R.layout.widget_audio_large
            stacked -> R.layout.widget_audio_medium
            else -> R.layout.widget_audio
        }
        val v = RemoteViews(context.packageName, layout)
        // Compact transport needs 126 dp, plus 57 dp for artwork and 24 dp of padding.
        // Keep the title and play/pause visible even on a narrow launcher grid.
        val showArtwork = large || stacked || width == null || width >= 300
        val showSkips = large || stacked || width == null || width >= 240
        v.setViewVisibility(R.id.widget_audio_cover, if (showArtwork) View.VISIBLE else View.GONE)
        if (theme != null) {
            v.applyCardBackground(R.id.widget_audio_root, theme)
            v.setTextColor(R.id.widget_audio_title, theme.onBackground)
            v.setTextColor(R.id.widget_audio_subtitle, theme.onBackgroundVariant)
            v.tintBackground(R.id.widget_audio_toggle, theme.accentSurface)
            v.tintIcon(R.id.widget_audio_toggle, theme.onAccentSurface)
            if (!roomy) v.applyGlassCircle(R.id.widget_audio_back, theme)
            v.tintIcon(R.id.widget_audio_back, theme.onBackground)
            if (!roomy) v.applyGlassCircle(R.id.widget_audio_forward, theme)
            v.tintIcon(R.id.widget_audio_forward, theme.onBackground)
            v.tintBackground(R.id.widget_audio_launch, theme.accentSurface)
            v.setTextColor(R.id.widget_audio_launch, theme.onAccentSurface)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                v.setColorStateList(
                    R.id.widget_audio_progress,
                    "setProgressTintList",
                    android.content.res.ColorStateList.valueOf(theme.accent),
                )
                v.setColorStateList(
                    R.id.widget_audio_progress,
                    "setProgressBackgroundTintList",
                    android.content.res.ColorStateList.valueOf(theme.track),
                )
            }
            if (large) {
                v.setTextColor(R.id.widget_audio_time_start, theme.onBackgroundVariant)
                v.setTextColor(R.id.widget_audio_time_end, theme.onBackgroundVariant)
            }
        }

        if (roomy) {
            val background = if (theme?.audioCoverBackground == true && !theme.amoled && cover != null) {
                wash(coverKey, cover, theme.dark, large)
            } else null
            if (background != null) {
                v.setViewVisibility(R.id.widget_audio_wash, View.VISIBLE)
                v.setImageViewBitmap(R.id.widget_audio_wash, background)
            } else {
                v.setViewVisibility(R.id.widget_audio_wash, View.GONE)
            }
            if (stacked) v.setTextColor(R.id.widget_audio_speed, theme?.onBackground ?: android.graphics.Color.WHITE)
            if (android.os.Build.VERSION.SDK_INT >= 31 && height != null && width != null) {
                val size = if (large) minOf(width * 0.33f, height * 0.72f, 128f) else
                    minOf(width * 0.21f, height - 72f, 88f)
                v.setViewLayoutWidth(R.id.widget_audio_cover, size, android.util.TypedValue.COMPLEX_UNIT_DIP)
                v.setViewLayoutHeight(R.id.widget_audio_cover, size, android.util.TypedValue.COMPLEX_UNIT_DIP)
            }
        }

        val open = if (state != null && state.bookId > 0) {
            WidgetIntents.openBook(context, state.bookId, widgetId * REQUESTS_PER_WIDGET, "yomu-audio")
        } else {
            WidgetIntents.openApp(context, widgetId * REQUESTS_PER_WIDGET)
        }
        v.setOnClickPendingIntent(R.id.widget_audio_open, open)
        v.setOnClickPendingIntent(R.id.widget_audio_cover, open)
        v.setOnClickPendingIntent(R.id.widget_audio_launch, open)

        val placeholder = theme?.takeIf { cover == null }?.let {
            WidgetGraphics.coverPlaceholder(
                context,
                WidgetCoverLoader.AUDIO_SIZE,
                WidgetCoverLoader.AUDIO_SIZE,
                22f,
                R.drawable.widget_ic_headphones,
                it,
                bookSpine = false,
            )
        }
        if (state == null) {
            v.setTextViewText(R.id.widget_audio_title, context.getString(R.string.widget_audio_label))
            v.setTextViewText(R.id.widget_audio_subtitle, context.getString(R.string.widget_audio_empty))
            if (placeholder != null) {
                v.setImageViewBitmap(R.id.widget_audio_cover, placeholder)
            } else {
                v.setImageViewResource(R.id.widget_audio_cover, R.drawable.widget_cover_placeholder_audio)
            }
            v.setViewVisibility(R.id.widget_audio_launch, View.VISIBLE)
            v.setViewVisibility(R.id.widget_audio_toggle, View.GONE)
            v.setViewVisibility(R.id.widget_audio_back, View.GONE)
            v.setViewVisibility(R.id.widget_audio_forward, View.GONE)
            v.setViewVisibility(R.id.widget_audio_progress, View.GONE)
            if (large || stacked) v.setViewVisibility(R.id.widget_audio_controls, View.GONE)
            if (large) {
                v.setViewVisibility(R.id.widget_audio_time_row, View.GONE)
            }
            return v
        }

        v.setViewVisibility(R.id.widget_audio_launch, View.GONE)
        if (large || stacked) v.setViewVisibility(R.id.widget_audio_controls, View.VISIBLE)
        v.setTextViewText(R.id.widget_audio_title, state.bookTitle)
        val chapter = state.trackTitle.trim().takeUnless { it.isEmpty() || it.equals(state.bookTitle.trim(), ignoreCase = true) }
        if (large) {
            v.setViewVisibility(R.id.widget_audio_subtitle, if (chapter != null && height != null && height >= 148) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.widget_audio_subtitle, chapter.orEmpty())
        } else {
            v.setTextViewText(
                R.id.widget_audio_subtitle,
                listOfNotNull(formatTime(state), chapter).joinToString(" · "),
            )
        }
        if (cover != null) {
            v.setImageViewBitmap(R.id.widget_audio_cover, cover)
        } else if (placeholder != null) {
            v.setImageViewBitmap(R.id.widget_audio_cover, placeholder)
        } else {
            v.setImageViewResource(R.id.widget_audio_cover, R.drawable.widget_cover_placeholder_audio)
        }
        if (large) {
            if (state.durationMs > 0) {
                v.setViewVisibility(R.id.widget_audio_time_row, View.VISIBLE)
                v.setTextViewText(R.id.widget_audio_time_start, formatDuration(state.positionMs))
                val remaining = (state.durationMs - state.positionMs).coerceAtLeast(0L)
                v.setTextViewText(R.id.widget_audio_time_end, "-${formatDuration(remaining)}")
            } else {
                v.setViewVisibility(R.id.widget_audio_time_row, View.GONE)
            }
        }
        if (roomy) {
            v.setImageViewBitmap(R.id.widget_audio_back, seekIcon(state.backSeconds, false))
            v.setImageViewBitmap(R.id.widget_audio_forward, seekIcon(state.forwardSeconds, true))
            if (stacked) {
                val speed = if ((state.speed * 100).roundToInt() % 10 == 0) "%.1f×" else "%.2f×"
                v.setTextViewText(R.id.widget_audio_speed, speed.format(state.speed))
                v.setOnClickPendingIntent(
                    R.id.widget_audio_speed,
                    serviceIntent(context, AudioWidgetContract.ACTION_SPEED, widgetId * REQUESTS_PER_WIDGET + 4),
                )
            }
        }
        v.setViewVisibility(R.id.widget_audio_toggle, View.VISIBLE)
        v.setViewVisibility(R.id.widget_audio_back, if (showSkips) View.VISIBLE else View.GONE)
        v.setViewVisibility(R.id.widget_audio_forward, if (showSkips) View.VISIBLE else View.GONE)
        v.setImageViewResource(
            R.id.widget_audio_toggle,
            if (state.playing) R.drawable.widget_ic_pause else R.drawable.widget_ic_play,
        )
        v.setContentDescription(
            R.id.widget_audio_toggle,
            context.getString(if (state.playing) R.string.widget_audio_pause else R.string.widget_audio_play),
        )
        if (state.durationMs > 0) {
            val fraction = (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
            v.setProgressBar(R.id.widget_audio_progress, PROGRESS_MAX, (fraction * PROGRESS_MAX).roundToInt(), false)
            v.setViewVisibility(R.id.widget_audio_progress, View.VISIBLE)
        } else {
            v.setViewVisibility(R.id.widget_audio_progress, View.GONE)
        }
        v.setOnClickPendingIntent(R.id.widget_audio_toggle, serviceIntent(context, AudioWidgetContract.ACTION_TOGGLE, widgetId * REQUESTS_PER_WIDGET + 1))
        v.setOnClickPendingIntent(R.id.widget_audio_back, serviceIntent(context, AudioWidgetContract.ACTION_BACK, widgetId * REQUESTS_PER_WIDGET + 2))
        v.setOnClickPendingIntent(R.id.widget_audio_forward, serviceIntent(context, AudioWidgetContract.ACTION_FORWARD, widgetId * REQUESTS_PER_WIDGET + 3))
        return v
    }

    private fun serviceIntent(context: Context, action: String, request: Int): PendingIntent =
        PendingIntent.getService(
            context,
            request,
            AudioWidgetContract.command(context, action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun formatTime(state: AudioWidgetState): String? {
        if (state.positionMs <= 0 && state.durationMs <= 0) return null
        val pos = formatDuration(state.positionMs)
        return if (state.durationMs > 0) "$pos / ${formatDuration(state.durationMs)}" else pos
    }

    private fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    // A tiny resampled cover gives a soft colour wash without blurring a full launcher bitmap.
    private fun wash(coverKey: String?, cover: Bitmap, dark: Boolean, large: Boolean): Bitmap {
        val cacheKey = coverKey?.let { "$it|$dark|$large" }
        if (cacheKey != null) washCache[cacheKey]?.let { return it }
        val image = Bitmap.createBitmap(320, 152, Bitmap.Config.ARGB_8888)
        val sample = Bitmap.createScaledBitmap(cover, 4, 4, true)
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                shader = BitmapShader(sample, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(Matrix().apply { setScale(80f, 38f) })
                }
                alpha = if (!dark) 65 else if (large) 84 else 112
            }
            Canvas(image).drawRoundRect(0f, 0f, 320f, 152f, 30f, 30f, paint)
        } finally {
            if (sample !== cover) sample.recycle()
        }
        if (cacheKey != null) {
            if (washCache.size >= 4) washCache.clear()
            washCache[cacheKey] = image
        }
        return image
    }

    private fun seekIcon(seconds: Int, forward: Boolean): Bitmap {
        val cacheKey = (seconds shl 1) or if (forward) 1 else 0
        seekIconCache[cacheKey]?.let { return it }
        val image = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 7f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.save()
        if (forward) canvas.scale(-1f, 1f, 48f, 48f)
        canvas.drawArc(14f, 18f, 82f, 86f, -100f, 310f, false, paint)
        canvas.drawLine(41f, 18f, 55f, 6f, paint)
        canvas.drawLine(41f, 18f, 54f, 30f, paint)
        canvas.restore()
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        paint.textSize = if (seconds >= 100) 23f else 30f
        canvas.drawText(seconds.toString(), 48f, 54f - (paint.ascent() + paint.descent()) / 2, paint)
        if (seekIconCache.size >= 16) seekIconCache.clear()
        seekIconCache[cacheKey] = image
        return image
    }

    private fun monogram(title: String): Bitmap? {
        val words = title.split(' ', '-', ':').filter { it.firstOrNull()?.isLetterOrDigit() == true }
        if (words.isEmpty()) return null
        val letters = listOfNotNull(words.first(), words.last().takeIf { words.size > 1 })
            .joinToString("") { it.first().uppercase() }
        val size = WidgetCoverLoader.AUDIO_SIZE
        val side = size.toFloat()
        val color = coverPlaceholderColor(title).toArgb()
        val base = androidx.core.graphics.ColorUtils.blendARGB(color, android.graphics.Color.BLACK, 0.52f)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(0f, 0f, side, side, color, base, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(0f, 0f, side, side, 30f, 30f, paint)
        paint.shader = null
        paint.color = android.graphics.Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        paint.textSize = side * 0.39f
        if (paint.measureText(letters) > side * 0.82f) paint.textSize *= side * 0.82f / paint.measureText(letters)
        canvas.drawText(letters, side / 2, (side - paint.ascent() - paint.descent()) / 2, paint)
        return bitmap
    }

    private fun loadSquareCover(path: String?): Bitmap? = runCatching {
        if (path.isNullOrBlank()) return null
        val file = java.io.File(path)
        val cacheKey = "$path|${file.lastModified()}"
        coverCache[cacheKey]?.let { return it }
        val size = WidgetCoverLoader.AUDIO_SIZE
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= size && bounds.outHeight / (sample * 2) >= size) sample *= 2
        val raw = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        try {
            val scale = maxOf(size / raw.width.toFloat(), size / raw.height.toFloat())
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate((size - raw.width * scale) / 2f, (size - raw.height * scale) / 2f)
            }
            val shader = BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
            Canvas(out).drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 22f, 22f, paint)
        } finally {
            raw.recycle()
        }
        if (coverCache.size >= 4) coverCache.clear()
        coverCache[cacheKey] = out
        out
    }.getOrNull()

    companion object {
        private val renderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val renderLock = Any()
        private val coverCache = HashMap<String, Bitmap>()
        private val washCache = HashMap<String, Bitmap>()
        private val seekIconCache = HashMap<Int, Bitmap>()

        fun widgetIds(context: Context): IntArray = runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, AudioWidgetProvider::class.java))
        }.getOrDefault(IntArray(0))

        fun hasWidgets(context: Context): Boolean = widgetIds(context).isNotEmpty()

        private const val REQUESTS_PER_WIDGET = 5
        private const val PROGRESS_MAX = 1000
    }
}
