package app.yomu.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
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
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import app.yomu.R
import app.yomu.core.datastore.AppSettings
import app.yomu.feature.audio.AudioPlaybackService
import app.yomu.feature.audio.AudioWidgetContract
import app.yomu.feature.audio.AudioWidgetState
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The audiobook transport widget (A03c).
 *
 * Yomu Liquid Glass media card supporting compact 4×1 and expanded 4×2 layouts: cover art, book/chapter title,
 * elapsed & remaining timestamps, playback speed badge, and explicit service intents for play/pause, back, forward.
 */
class AudioWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = render(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        render(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == AudioWidgetContract.ACTION_UPDATE) render(context)
    }

    internal fun render(context: Context) {
        val ids = widgetIds(context)
        if (ids.isEmpty()) return
        val settings = GlobalContext.getOrNull()?.getOrNull<AppSettings>()
        val hideCovers = settings?.let { runCatching { runBlocking { it.hideCovers.get() } }.getOrDefault(false) } ?: false
        val theme = settings?.let { runCatching { runBlocking { WidgetThemes.current(context, it) } }.getOrNull() }
        renderWith(context, hideCovers, theme, ids)
    }

    internal fun renderWith(
        context: Context,
        hideCovers: Boolean,
        theme: WidgetTheme?,
        ids: IntArray = widgetIds(context),
    ) {
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context)
        val state = if (AudioWidgetContract.canExposePlayback()) AudioWidgetContract.read(context) else null
        val allowCovers = !hideCovers && (theme?.showCovers != false)
        val cover = if (state != null && allowCovers) loadSquareCover(state.coverPath) else null
        ids.forEach { id ->
            manager.updateAppWidget(
                id,
                sizedWidgetViews(manager.getAppWidgetOptions(id)) { _, height ->
                    val large = height != null && height >= LARGE_HEIGHT_DP
                    views(context, state, cover, theme, id, large)
                },
            )
        }
    }

    private fun views(
        context: Context,
        state: AudioWidgetState?,
        cover: Bitmap?,
        theme: WidgetTheme?,
        widgetId: Int,
        large: Boolean,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, if (large) R.layout.widget_audio_large else R.layout.widget_audio)
        if (theme != null) {
            v.applyCardBackground(R.id.widget_audio_root, theme)
            v.setTextColor(R.id.widget_audio_title, theme.onBackground)
            v.setTextColor(R.id.widget_audio_subtitle, theme.onBackgroundVariant)
            v.tintBackground(R.id.widget_audio_toggle, theme.accentSurface)
            v.tintIcon(R.id.widget_audio_toggle, theme.onAccentSurface)
            v.applyGlassCircle(R.id.widget_audio_back, theme)
            v.tintIcon(R.id.widget_audio_back, theme.onBackground)
            v.applyGlassCircle(R.id.widget_audio_forward, theme)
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
                v.tintBackground(R.id.widget_audio_speed, theme.accentSurface)
                v.setTextColor(R.id.widget_audio_speed, theme.onAccentSurface)
                v.setTextColor(R.id.widget_audio_time_start, theme.onBackgroundVariant)
                v.setTextColor(R.id.widget_audio_time_end, theme.onBackgroundVariant)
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

        val placeholder = theme?.let {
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
            if (large) {
                v.setViewVisibility(R.id.widget_audio_controls, View.GONE)
                v.setViewVisibility(R.id.widget_audio_time_row, View.GONE)
                v.setViewVisibility(R.id.widget_audio_speed, View.GONE)
            }
            return v
        }

        v.setViewVisibility(R.id.widget_audio_launch, View.GONE)
        if (large) v.setViewVisibility(R.id.widget_audio_controls, View.VISIBLE)
        v.setTextViewText(R.id.widget_audio_title, state.bookTitle)
        if (large) {
            v.setTextViewText(R.id.widget_audio_subtitle, state.trackTitle)
        } else {
            v.setTextViewText(
                R.id.widget_audio_subtitle,
                listOfNotNull(state.trackTitle.takeIf { it.isNotBlank() }, formatTime(state)).joinToString(" · "),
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
            val showSpeed = abs(state.speed - 1f) >= 0.04f
            v.setViewVisibility(R.id.widget_audio_speed, if (showSpeed) View.VISIBLE else View.GONE)
            if (showSpeed) {
                val formatted = if ((state.speed * 100).roundToInt() % 10 == 0) {
                    "%.1f×".format(state.speed)
                } else {
                    "%.2f×".format(state.speed)
                }
                v.setTextViewText(R.id.widget_audio_speed, formatted)
            }
            if (state.durationMs > 0) {
                v.setViewVisibility(R.id.widget_audio_time_row, View.VISIBLE)
                v.setTextViewText(R.id.widget_audio_time_start, formatDuration(state.positionMs))
                val remaining = (state.durationMs - state.positionMs).coerceAtLeast(0L)
                v.setTextViewText(R.id.widget_audio_time_end, "-${formatDuration(remaining)}")
            } else {
                v.setViewVisibility(R.id.widget_audio_time_row, View.GONE)
            }
        }
        v.setViewVisibility(R.id.widget_audio_toggle, View.VISIBLE)
        v.setViewVisibility(R.id.widget_audio_back, View.VISIBLE)
        v.setViewVisibility(R.id.widget_audio_forward, View.VISIBLE)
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
            Intent(context, AudioPlaybackService::class.java).setAction(action),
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

    private fun loadSquareCover(path: String?): Bitmap? = runCatching {
        if (path.isNullOrBlank()) return null
        val size = WidgetCoverLoader.AUDIO_SIZE
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= size && bounds.outHeight / (sample * 2) >= size) sample *= 2
        val raw = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val scale = maxOf(size / raw.width.toFloat(), size / raw.height.toFloat())
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate((size - raw.width * scale) / 2f, (size - raw.height * scale) / 2f)
        }
        val shader = BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
        Canvas(out).drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 22f, 22f, paint)
        out
    }.getOrNull()

    companion object {
        fun widgetIds(context: Context): IntArray = runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, AudioWidgetProvider::class.java))
        }.getOrDefault(IntArray(0))

        fun hasWidgets(context: Context): Boolean = widgetIds(context).isNotEmpty()

        private const val REQUESTS_PER_WIDGET = 4
        private const val PROGRESS_MAX = 1000
        private const val LARGE_HEIGHT_DP = 135
    }
}
