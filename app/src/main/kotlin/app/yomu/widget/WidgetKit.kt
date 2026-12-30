package app.yomu.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import androidx.annotation.ColorInt
import androidx.annotation.IdRes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.yomu.YomuActivity
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.theme.Accent
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.schemeFor
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.math.roundToInt

/** Visual material for home-screen widgets (configurable in Settings → Appearance → Home-screen widgets). */
enum class WidgetStyle { GLASS, CLEAR, MATERIAL }

/**
 * Resolved color palette and style preferences for home-screen widgets, synchronized with Yomu's active
 * [AppSettings] theme (light/dark/system, custom accent, AMOLED, dynamic colors, and widget style/options).
 */
data class WidgetTheme(
    @ColorInt val background: Int,
    @ColorInt val surface: Int,
    @ColorInt val onBackground: Int,
    @ColorInt val onBackgroundVariant: Int,
    @ColorInt val accent: Int,
    @ColorInt val accentSurface: Int,
    @ColorInt val onAccentSurface: Int,
    @ColorInt val track: Int,
    @ColorInt val outline: Int,
    val dark: Boolean,
    val amoled: Boolean,
    val style: WidgetStyle = WidgetStyle.MATERIAL,
    val audioLargeCover: Boolean = false,
    val audioCoverBackground: Boolean = false,
    val showCovers: Boolean = true,
    val showPercent: Boolean = true,
    val showBadges: Boolean = true,
)

object WidgetThemes {
    private data class Prefs(
        val style: WidgetStyle,
        val audioLargeCover: Boolean,
        val showCovers: Boolean,
        val showPercent: Boolean,
        val showBadges: Boolean,
    )

    fun observe(context: Context, settings: AppSettings): Flow<WidgetTheme> {
        val base = combine(
            settings.themeMode.flow,
            settings.accent.flow,
            settings.accentCustom.flow,
            settings.amoled.flow,
            settings.dynamicColor.flow,
        ) { mode, accent, custom, amoled, dynamic ->
            resolve(context, mode, accent, custom, amoled, dynamic)
        }
        val widgetPrefs = combine(
            settings.widgetStyle.flow,
            settings.widgetShowCovers.flow,
            settings.widgetShowPercent.flow,
            settings.widgetShowBadges.flow,
            settings.widgetAudioLayout.flow,
        ) { styleRaw, showCovers, showPercent, showBadges, audioLayout ->
            Prefs(
                audioLargeCover = audioLayout == "COVER",
                style = runCatching { WidgetStyle.valueOf(styleRaw) }.getOrDefault(WidgetStyle.MATERIAL),
                showCovers = showCovers,
                showPercent = showPercent,
                showBadges = showBadges,
            )
        }
        return combine(base, widgetPrefs, settings.widgetAudioCoverBackground.flow) { theme, p, tint ->
            theme.copy(
                style = p.style,
                audioLargeCover = p.audioLargeCover,
                audioCoverBackground = tint,
                showCovers = p.showCovers,
                showPercent = p.showPercent,
                showBadges = p.showBadges,
            )
        }
    }

    suspend fun current(context: Context, settings: AppSettings): WidgetTheme =
        observe(context, settings).first()

    fun resolve(
        context: Context,
        modeRaw: String,
        accentRaw: String,
        customColor: Long,
        amoledEnabled: Boolean,
        dynamicColor: Boolean,
    ): WidgetTheme {
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val dark = when (runCatching { ThemeMode.valueOf(modeRaw) }.getOrDefault(ThemeMode.SYSTEM)) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        val amoled = dark && amoledEnabled
        val accent = runCatching { Accent.valueOf(accentRaw) }.getOrDefault(Accent.YOMU)
        val scheme = when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val dyn = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                if (amoled) {
                    dyn.copy(
                        background = Color.Black,
                        surface = Color.Black,
                        surfaceContainer = Color(0xFF111111),
                        surfaceContainerHigh = Color(0xFF181818),
                    )
                } else {
                    dyn
                }
            }
            else -> schemeFor(accent, dark, amoled, customColor)
        }
        val accentColor = scheme.primary.toArgb()
        // Follow DESIGN.md / yomuAccentContainerColor():
        // Dark mode uses unified primaryContainer / onPrimaryContainer (matching glassAccent);
        // Light mode uses primary / onPrimary with crisp glass translucency.
        val accentGlass = if (dark) {
            scheme.primaryContainer.copy(alpha = 0.88f).toArgb()
        } else {
            scheme.primary.copy(alpha = 0.90f).toArgb()
        }
        val onAccentGlass = if (dark) {
            scheme.onPrimaryContainer.toArgb()
        } else {
            scheme.onPrimary.toArgb()
        }
        val glassTrack = if (dark) {
            Color.White.copy(alpha = 0.14f).toArgb()
        } else {
            Color.Black.copy(alpha = 0.10f).toArgb()
        }
        return WidgetTheme(
            background = scheme.surface.toArgb(),
            surface = if (dark) scheme.surfaceContainerHigh.toArgb() else scheme.surfaceContainer.toArgb(),
            onBackground = scheme.onSurface.toArgb(),
            onBackgroundVariant = scheme.onSurfaceVariant.toArgb(),
            accent = accentColor,
            accentSurface = accentGlass,
            onAccentSurface = onAccentGlass,
            track = glassTrack,
            outline = scheme.outlineVariant.toArgb(),
            dark = dark,
            amoled = amoled,
        )
    }
}

/**
 * Applies widget card background according to [WidgetTheme.style]:
 * - [WidgetStyle.GLASS]: Yomu Liquid Glass (default)
 * - [WidgetStyle.CLEAR]: ultra-airy transparent glass
 * - [WidgetStyle.MATERIAL]: opaque Material 3 surface card
 */
internal fun RemoteViews.applyCardBackground(@IdRes viewId: Int, theme: WidgetTheme) {
    val bgRes = when (theme.style) {
        WidgetStyle.GLASS -> when {
            theme.amoled -> app.yomu.R.drawable.widget_background_amoled
            theme.dark -> app.yomu.R.drawable.widget_background_dark
            else -> app.yomu.R.drawable.widget_background_light
        }
        WidgetStyle.CLEAR -> if (theme.dark) {
            app.yomu.R.drawable.widget_background_clear_dark
        } else {
            app.yomu.R.drawable.widget_background_clear_light
        }
        WidgetStyle.MATERIAL -> when {
            theme.amoled -> app.yomu.R.drawable.widget_background_material_amoled
            theme.dark -> app.yomu.R.drawable.widget_background_material_dark
            else -> app.yomu.R.drawable.widget_background_material_light
        }
    }
    setInt(viewId, "setBackgroundResource", bgRes)
}

/** Applies inner tile/row surface matching [WidgetTheme.style] (Material solid, Yomu Glass, or Clear Glass). */
internal fun RemoteViews.applyGlassTile(@IdRes viewId: Int, theme: WidgetTheme) {
    val res = when (theme.style) {
        WidgetStyle.MATERIAL -> if (theme.dark) {
            app.yomu.R.drawable.widget_material_tile_dark
        } else {
            app.yomu.R.drawable.widget_material_tile_light
        }
        WidgetStyle.GLASS -> if (theme.dark) {
            app.yomu.R.drawable.widget_glass_tile_dark
        } else {
            app.yomu.R.drawable.widget_glass_tile_light
        }
        WidgetStyle.CLEAR -> if (theme.dark) {
            app.yomu.R.drawable.widget_glass_tile_clear_dark
        } else {
            app.yomu.R.drawable.widget_glass_tile_clear_light
        }
    }
    setInt(viewId, "setBackgroundResource", res)
}

/** Applies icon circle matching [WidgetTheme.style] (smoked glass circle vs solid Material circle). */
internal fun RemoteViews.applyGlassCircle(@IdRes viewId: Int, theme: WidgetTheme) {
    val res = if (theme.style == WidgetStyle.MATERIAL) {
        if (theme.dark) app.yomu.R.drawable.widget_material_circle_dark else app.yomu.R.drawable.widget_material_circle_light
    } else {
        if (theme.dark) app.yomu.R.drawable.widget_glass_circle_dark else app.yomu.R.drawable.widget_glass_circle_light
    }
    setInt(viewId, "setBackgroundResource", res)
}

/** Tints a View's shape background on Android 12+ so accent glass pills follow the user's exact Yomu accent. */
internal fun RemoteViews.tintBackground(@IdRes viewId: Int, @ColorInt color: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setColorStateList(viewId, "setBackgroundTintList", ColorStateList.valueOf(color))
    }
}

/** Tints an ImageView vector icon on all supported API levels (26+). */
internal fun RemoteViews.tintIcon(@IdRes viewId: Int, @ColorInt color: Int) {
    setInt(viewId, "setColorFilter", color)
}

/** Shared LRU-cached cover loader for all widgets (local book covers and online Coil URLs). */
object WidgetCoverLoader {
    const val LIST_W = 120
    const val LIST_H = 168
    const val HERO_W = 180
    const val HERO_H = 252
    const val GRID_W = 180
    const val GRID_H = 252
    const val AUDIO_SIZE = 156

    private const val CACHE_MAX = 18

    private val cache = object : LinkedHashMap<String, Bitmap>(CACHE_MAX, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > CACHE_MAX
    }

    suspend fun load(
        context: Context,
        source: String?,
        online: Boolean,
        width: Int = LIST_W,
        height: Int = LIST_H,
        cornerRadiusPx: Float = 16f,
    ): Bitmap? {
        if (source.isNullOrBlank()) return null
        val key = "$online|$width|$height|${cornerRadiusPx.roundToInt()}|$source"
        synchronized(cache) { cache[key] }?.let { return it }
        val bitmap = runCatching {
            val raw = if (online) {
                val request = ImageRequest.Builder(context)
                    .data(source)
                    .size(width, height)
                    .allowHardware(false)
                    .build()
                SingletonImageLoader.get(context).execute(request).image?.toBitmap()
            } else {
                decodeSampled(source, width, height)
            } ?: return null
            rounded(raw, width, height, cornerRadiusPx)
        }.onFailure { Timber.w(it, "Widget cover load failed") }.getOrNull()
        if (bitmap != null) {
            synchronized(cache) { cache[key] = bitmap }
        }
        return bitmap
    }

    private fun decodeSampled(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= reqWidth && bounds.outHeight / (sample * 2) >= reqHeight) {
            sample *= 2
        }
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun rounded(src: Bitmap, width: Int, height: Int, cornerRadiusPx: Float): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val scale = maxOf(width / src.width.toFloat(), height / src.height.toFloat())
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate((width - src.width * scale) / 2f, (height - src.height * scale) / 2f)
        }
        val shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
        Canvas(out).drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), cornerRadiusPx, cornerRadiusPx, paint)
        return out
    }
}

/** High-DPI Canvas renderers for launcher-independent widget progress bars, rings, and charts. */
object WidgetGraphics {
    /**
     * Crisp Yomu book-spine cover placeholder bitmap: deep gradient tinted by the active accent,
     * subtle book-spine crease on the left edge (matching Yomu's library cover cards), specular border,
     * and centered icon.
     */
    fun coverPlaceholder(
        context: Context,
        width: Int,
        height: Int,
        cornerRadiusPx: Float,
        @androidx.annotation.DrawableRes iconRes: Int,
        theme: WidgetTheme,
        bookSpine: Boolean = true,
        seed: String = "",
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val save = canvas.save()
        val clipPath = android.graphics.Path().apply { addRoundRect(rect, cornerRadiusPx, cornerRadiusPx, android.graphics.Path.Direction.CW) }
        canvas.clipPath(clipPath)

        // Deep tinted book cover gradient with subtle per-book hue variety
        val darkPalettes = arrayOf(
            0xFF282B42.toInt() to 0xFF1A1C2E.toInt(), // indigo
            0xFF33263E.toInt() to 0xFF201829.toInt(), // plum
            0xFF22303C.toInt() to 0xFF162029.toInt(), // slate teal
            0xFF372830.toInt() to 0xFF23181E.toInt(), // burgundy
            0xFF25322C.toInt() to 0xFF18221D.toInt(), // forest
        )
        val lightPalettes = arrayOf(
            0xFFDCD8EE.toInt() to 0xFFC8C2E2.toInt(),
            0xFFE7D8EC.toInt() to 0xFFD5C0DE.toInt(),
            0xFFD4E4EC.toInt() to 0xFFBDD4DF.toInt(),
            0xFFECD8DF.toInt() to 0xFFDEC1CB.toInt(),
            0xFFD5E6DC.toInt() to 0xFFBFD7C9.toInt(),
        )
        val idx = if (seed.isBlank()) 0 else Math.floorMod(seed.hashCode(), darkPalettes.size)
        val (topColor, bottomColor) = if (theme.dark) darkPalettes[idx] else lightPalettes[idx]
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(topColor, bottomColor),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect, bgPaint)

        // Subtle accent wash from top-left
        val accentNoAlpha = theme.accent and 0x00FFFFFF
        val washPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, 0f, width * 0.85f, height * 0.85f,
                (accentNoAlpha or (if (theme.dark) 0x2E000000 else 0x22000000)),
                0x00000000,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect, washPaint)

        // Tactile book-spine crease on the left edge (like Yomu's library cards)
        if (bookSpine) {
            val spineX = width * 0.11f
            val spineShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (theme.dark) 0x33000000 else 0x1A000000
                strokeWidth = (width * 0.025f).coerceAtLeast(2f)
            }
            val spineHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (theme.dark) 0x24FFFFFF else 0x55FFFFFF
                strokeWidth = (width * 0.02f).coerceAtLeast(1.5f)
            }
            canvas.drawLine(spineX, 0f, spineX, height.toFloat(), spineShadow)
            canvas.drawLine(spineX + spineShadow.strokeWidth, 0f, spineX + spineShadow.strokeWidth, height.toFloat(), spineHighlight)
        }

        // Centered icon (refined 34% proportion)
        val drawable = androidx.core.content.ContextCompat.getDrawable(context, iconRes)?.mutate()
        if (drawable != null) {
            drawable.setTint(if (theme.dark) theme.onAccentSurface else theme.accent)
            val iconSize = (minOf(width, height) * 0.34f).roundToInt().coerceAtLeast(22)
            val left = (width - iconSize) / 2 + if (bookSpine) (width * 0.03f).roundToInt() else 0
            val top = (height - iconSize) / 2
            drawable.setBounds(left, top, left + iconSize, top + iconSize)
            drawable.draw(canvas)
        }

        canvas.restoreToCount(save)

        // Delicate glass rim around cover
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = if (theme.dark) 0x2EFFFFFF else 0x33000000
        }
        canvas.drawRoundRect(RectF(0.75f, 0.75f, width - 0.75f, height - 0.75f), cornerRadiusPx, cornerRadiusPx, rimPaint)
        return bitmap
    }

    /** Smooth rounded pill progress bar. */
    fun progressBar(
        context: Context,
        fraction: Float,
        theme: WidgetTheme,
        heightDp: Float = 5f,
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        val height = (heightDp * density).roundToInt().coerceAtLeast(3)
        val width = 480
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = height / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.track }
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, paint)
        val clamped = fraction.coerceIn(0f, 1f)
        if (clamped > 0f) {
            paint.color = theme.accent
            val fill = (width * clamped).coerceAtLeast(height.toFloat())
            canvas.drawRoundRect(RectF(0f, 0f, fill, height.toFloat()), radius, radius, paint)
        }
        return bitmap
    }

    /** Circular daily reading goal ring with rounded stroke caps and center percentage. */
    fun goalRing(
        context: Context,
        fraction: Float,
        theme: WidgetTheme,
        sizeDp: Int = 56,
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        val size = (sizeDp * density).roundToInt().coerceAtLeast(48)
        val stroke = (5.5f * density).coerceAtLeast(4f)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val inset = stroke / 2f + density
        val rect = RectF(inset, inset, size - inset, size - inset)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = theme.track
        }
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)

        val clamped = fraction.coerceIn(0f, 1f)
        if (clamped > 0f) {
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                color = theme.accent
            }
            canvas.drawArc(rect, -90f, (360f * clamped).coerceAtLeast(6f), false, arcPaint)
        }

        val pct = "${(clamped * 100).roundToInt()}%"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (clamped >= 1f) theme.accent else theme.onBackground
            textSize = 11.5f * density
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val fm = textPaint.fontMetrics
        val textY = size / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(pct, size / 2f, textY, textPaint)
        return bitmap
    }

    /** 7-day reading activity bar chart with rounded bars, subtle goal line, and day-of-week labels. */
    fun weeklyChart(
        context: Context,
        dayFractions: List<Float>,
        dayLabels: List<String>,
        todayIndex: Int,
        goalFraction: Float?,
        theme: WidgetTheme,
        widthDp: Int = 164,
        heightDp: Int = 84,
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        val width = (widthDp * density).roundToInt().coerceAtLeast(120)
        val height = (heightDp * density).roundToInt().coerceAtLeast(64)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val count = dayFractions.size.coerceAtLeast(1)
        val labelHeight = 14f * density
        val topPad = 4f * density
        val barAreaHeight = (height - labelHeight - topPad).coerceAtLeast(16f)
        val slotW = width.toFloat() / count
        val barW = (slotW * 0.48f).coerceIn(5f * density, 14f * density)
        val radius = barW / 2f

        if (goalFraction != null && goalFraction in 0.05f..0.98f) {
            val goalY = topPad + barAreaHeight * (1f - goalFraction)
            val goalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.outline
                strokeWidth = 1f * density
                style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(4f * density, 3f * density), 0f)
            }
            canvas.drawLine(0f, goalY, width.toFloat(), goalY, goalPaint)
        }

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.track }
        val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent }
        val mutedActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (theme.accent and 0x00FFFFFF) or (0x99 shl 24)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9.5f * density
            textAlign = Paint.Align.CENTER
        }

        for (i in 0 until count) {
            val cx = slotW * i + slotW / 2f
            val left = cx - barW / 2f
            val right = cx + barW / 2f
            val bottom = topPad + barAreaHeight

            // Subtle background track capsule
            canvas.drawRoundRect(RectF(left, topPad, right, bottom), radius, radius, trackPaint)

            val frac = dayFractions[i].coerceIn(0f, 1f)
            if (frac > 0f) {
                val barH = (barAreaHeight * frac).coerceAtLeast(barW)
                val paint = if (i == todayIndex) activePaint else mutedActivePaint
                canvas.drawRoundRect(RectF(left, bottom - barH, right, bottom), radius, radius, paint)
            }

            val label = dayLabels.getOrNull(i).orEmpty()
            if (label.isNotEmpty()) {
                labelPaint.color = if (i == todayIndex) theme.accent else theme.onBackgroundVariant
                labelPaint.isFakeBoldText = i == todayIndex
                canvas.drawText(label, cx, height - 2f * density, labelPaint)
            }
        }
        return bitmap
    }
}

/** Shared deep-link PendingIntent builders for all widgets. */
object WidgetIntents {
    const val ACTION_OPEN_STATS = "app.yomu.action.WIDGET_OPEN_STATS"
    const val ACTION_OPEN_REVIEW = "app.yomu.action.WIDGET_OPEN_REVIEW"
    const val ACTION_OPEN_SEARCH = "app.yomu.action.WIDGET_OPEN_SEARCH"

    fun openApp(context: Context, requestCode: Int): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, YomuActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun openBook(context: Context, bookId: Long, requestCode: Int, scheme: String = "yomu-book"): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, YomuActivity::class.java)
                .setAction(ContinueWidgets.ACTION_OPEN_BOOK)
                .putExtra(ContinueWidgets.EXTRA_ID, bookId)
                .setData(Uri.parse("$scheme://$bookId"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun openOnline(context: Context, entryId: Long, requestCode: Int, scheme: String = "yomu-online"): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, YomuActivity::class.java)
                .setAction(ContinueWidgets.ACTION_OPEN_ONLINE)
                .putExtra(ContinueWidgets.EXTRA_ID, entryId)
                .setData(Uri.parse("$scheme://$entryId"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun openChapter(context: Context, chapterId: Long, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, YomuActivity::class.java)
                .setAction(NewChaptersWidgets.ACTION_OPEN_CHAPTER)
                .putExtra(NewChaptersWidgets.EXTRA_ID, chapterId)
                .setData(Uri.parse("yomu-new-chapters://$chapterId"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun openUpdates(context: Context, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, YomuActivity::class.java)
                .setAction(NewChaptersWidgets.ACTION_OPEN_UPDATES)
                .setData(Uri.parse("yomu-new-chapters://updates"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun openStats(context: Context, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, YomuActivity::class.java)
                .setAction(ACTION_OPEN_STATS)
                .setData(Uri.parse("yomu-widget://stats"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun openReview(context: Context, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, YomuActivity::class.java)
                .setAction(ACTION_OPEN_REVIEW)
                .setData(Uri.parse("yomu-widget://review"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun openSearch(context: Context, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, YomuActivity::class.java)
                .setAction(ACTION_OPEN_SEARCH)
                .setData(Uri.parse("yomu-widget://search"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

/** Common provider base eliminating duplicated goAsync() and broadcast-budget boilerplate. */
abstract class BaseYomuWidgetProvider : AppWidgetProvider() {
    protected abstract val scope: CoroutineScope
    protected abstract fun startObserving(appContext: Context)
    protected abstract fun stopObserving()
    protected abstract suspend fun refreshNow(appContext: Context)

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refreshAsync(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refreshAsync(context)

    override fun onEnabled(context: Context) {
        startObserving(context.applicationContext)
    }

    override fun onDisabled(context: Context) = stopObserving()

    protected fun refreshAsync(context: Context, beforeRefresh: (suspend () -> Unit)? = null) {
        val app = context.applicationContext
        startObserving(app)
        // Null when the call does not come from a broadcast (a launcher or a test calling the provider directly).
        val pending: BroadcastReceiver.PendingResult? = goAsync()
        scope.launch {
            try {
                withTimeoutOrNull(BROADCAST_BUDGET_MS) {
                    beforeRefresh?.invoke()
                    refreshNow(app)
                }
            } finally {
                pending?.finish()
            }
        }
    }

    private companion object {
        /** goAsync() leaves a receiver about ten seconds. */
        const val BROADCAST_BUDGET_MS = 8_000L
    }
}

/** Resolve actual width/height pairs on newer launchers, with portrait and landscape estimates on older ones. */
internal fun sizedWidgetViews(options: Bundle?, create: (width: Int?, height: Int?) -> RemoteViews): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        @Suppress("DEPRECATION")
        val sizes = options?.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            .orEmpty().filter { it.width > 0 && it.height > 0 }.distinct().take(8)
        if (sizes.isNotEmpty()) return RemoteViews(sizes.associateWith { create(it.width.toInt(), it.height.toInt()) })
    }
    fun dimension(key: String) = options?.getInt(key)?.takeIf { it > 0 }
    val minWidth = dimension(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val maxWidth = dimension(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
    val minHeight = dimension(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    val maxHeight = dimension(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    val portrait = create(minWidth ?: maxWidth, maxHeight ?: minHeight)
    return if (minWidth != null && minHeight != null && maxWidth != null && maxHeight != null &&
        (minWidth != maxWidth || minHeight != maxHeight)
    ) RemoteViews(create(maxWidth, minHeight), portrait) else portrait
}
