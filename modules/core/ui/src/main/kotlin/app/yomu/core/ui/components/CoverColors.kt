package app.yomu.core.ui.components

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.size.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SAMPLE = 48
private const val NONE = Int.MIN_VALUE

// Caches the miss too (NONE), so covers without a usable colour aren't decoded again.
private val cache = LruCache<Any, Int>(256)
private val secondaryCache = LruCache<Any, Int>(256)

/** Releases cached cover colour samples when the process trims memory. */
fun clearCoverColorCache() {
    cache.evictAll()
    secondaryCache.evictAll()
}

/** Pre-samples and caches the dominant cover colour in background so detail screens open without a theme flash. */
suspend fun prewarmCoverColor(context: android.content.Context, model: Any?) {
    if (model == null) return
    val key: Any = CoverCache.remoteCoverUrl(model)?.let { it to CoverCache.revision } ?: model
    if (cache[key] != null && secondaryCache[key] != null) return
    withContext(Dispatchers.Default) {
        val request = ImageRequest.Builder(context)
            .data(model)
            .size(Size(SAMPLE, SAMPLE))
            .allowHardware(false)
            .allowRgb565(true)
            .build()
        val bitmap = ((SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image as? BitmapImage)?.bitmap
        val (p1, p2) = bitmap?.let(::vibrantPair) ?: (NONE to NONE)
        cache.put(key, p1)
        secondaryCache.put(key, p2)
    }
}

/**
 * Primary and secondary vibrant colours sampled from the cover (single 48×48 decode, LRU-cached).
 * Ideal for soft multi-stop ambient lighting behind audio players and cover heroes.
 */
@Composable
fun rememberCoverAmbientColors(model: Any?, fallback: Color? = null): Pair<Color?, Color?> {
    val context = LocalContext.current
    val hidden = LocalHideCovers.current
    val key: Any = CoverCache.remoteCoverUrl(model)?.let { it to CoverCache.revision } ?: model ?: Unit
    val fallbackSecondary = fallback?.let(::shiftedAmbientAccent)
    val initial: Pair<Color?, Color?> = when {
        model == null || hidden -> fallback to fallbackSecondary
        else -> {
            val c1 = cache[key]
            val c2 = secondaryCache[key]
            if (c1 != null && c2 != null) {
                (if (c1 == NONE) fallback else Color(c1)) to (if (c2 == NONE) fallbackSecondary else Color(c2))
            } else {
                fallback to fallbackSecondary
            }
        }
    }
    val state = produceState(initial, model, hidden, fallback, key) {
        if (model == null || hidden) {
            value = fallback to fallbackSecondary
            return@produceState
        }
        val c1 = cache[key]
        val c2 = secondaryCache[key]
        if (c1 != null && c2 != null) {
            value = (if (c1 == NONE) fallback else Color(c1)) to (if (c2 == NONE) fallbackSecondary else Color(c2))
            return@produceState
        }
        val pair = withContext(Dispatchers.Default) {
            val request = ImageRequest.Builder(context).data(model).size(Size(SAMPLE, SAMPLE)).allowHardware(false).allowRgb565(true).build()
            val bitmap = ((SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image as? BitmapImage)?.bitmap
            val (p1, p2) = bitmap?.let(::vibrantPair) ?: (NONE to NONE)
            cache.put(key, p1)
            secondaryCache.put(key, p2)
            p1 to p2
        }
        val primaryColor = if (pair.first == NONE) fallback else Color(pair.first)
        val secondaryColor = if (pair.second == NONE) primaryColor?.let(::shiftedAmbientAccent) ?: fallbackSecondary else Color(pair.second)
        value = primaryColor to secondaryColor
    }
    return state.value
}

private fun shiftedAmbientAccent(color: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(
        android.graphics.Color.argb(
            255,
            (color.red * 255f).toInt().coerceIn(0, 255),
            (color.green * 255f).toInt().coerceIn(0, 255),
            (color.blue * 255f).toInt().coerceIn(0, 255),
        ),
        hsv,
    )
    hsv[0] = (hsv[0] + 36f) % 360f
    hsv[1] = (hsv[1] * 0.9f).coerceIn(0.35f, 0.85f)
    hsv[2] = (hsv[2] * 0.95f).coerceIn(0.4f, 0.82f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/**
 * A vibrant dominant colour of the cover. Null while loading; [fallback] (e.g. the generated placeholder's colour) when
 * there is no cover or it has no usable colour.
 */
@Composable
fun rememberCoverColor(model: Any?, fallback: Color? = null): Color? {
    val context = LocalContext.current
    val hidden = LocalHideCovers.current
    // A refreshed remote cover may be a different picture, so its colour is sampled again; a local file is unchanged.
    val key: Any = CoverCache.remoteCoverUrl(model)?.let { it to CoverCache.revision } ?: model ?: Unit
    val initial: Color? = when {
        model == null || hidden -> fallback
        else -> cache[key]?.let { if (it == NONE) fallback else Color(it) }
    }
    val state = produceState(initial, model, hidden, fallback, key) {
        if (model == null || hidden) { value = fallback; return@produceState }
        val cached = cache[key]
        if (cached != null) {
            value = if (cached == NONE) fallback else Color(cached)
            return@produceState
        }
        val argb = withContext(Dispatchers.Default) {
            val request = ImageRequest.Builder(context).data(model).size(Size(SAMPLE, SAMPLE)).allowHardware(false).allowRgb565(true).build()
            val bitmap = ((SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image as? BitmapImage)?.bitmap
            (bitmap?.let(::vibrant) ?: NONE).also { cache.put(key, it) }
        }
        value = if (argb == NONE) fallback else Color(argb)
    }
    return state.value
}

/** A soft vertical wash of the cover [color] fading to transparent; the colour animates in. No-op for null. */
@Composable
fun Modifier.coverTint(color: Color?): Modifier {
    // The app's own theme decides, not the system one: the app may be forced dark or light.
    val alpha = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) 0.35f else 0.25f
    val animated by animateColorAsState(
        color?.copy(alpha = alpha) ?: Color.Transparent,
        animationSpec = motionSpec(),
        label = "coverTint",
    )
    return this.background(Brush.verticalGradient(listOf(animated, Color.Transparent)))
}

/** Buckets pixels by hue and picks the heaviest bucket, weighting saturated mid-lightness pixels. */
private fun vibrant(src: Bitmap): Int = vibrantPair(src).first

private fun vibrantPair(src: Bitmap): Pair<Int, Int> {
    val w = src.width
    val h = src.height
    val pixels = IntArray(w * h).also { src.getPixels(it, 0, w, 0, 0, w, h) }
    val weight = FloatArray(12)
    val sums = Array(12) { FloatArray(3) }
    val hsv = FloatArray(3)
    for (p in pixels) {
        if ((p ushr 24) < 200) continue
        android.graphics.Color.colorToHSV(p, hsv)
        val s = hsv[1]
        val v = hsv[2]
        if (s < 0.2f || v < 0.25f || v > 0.95f) continue
        val bucket = (hsv[0] / 30f).toInt().coerceIn(0, 11)
        val wgt = s * (1f - kotlin.math.abs(v - 0.65f))
        weight[bucket] += wgt
        sums[bucket][0] += hsv[0] * wgt
        sums[bucket][1] += s * wgt
        sums[bucket][2] += v * wgt
    }
    val best = weight.indices.maxByOrNull { weight[it] } ?: return NONE to NONE
    if (weight[best] <= 0f) return NONE to NONE
    fun colorOf(idx: Int): Int {
        val n = weight[idx]
        return android.graphics.Color.HSVToColor(
            floatArrayOf(
                sums[idx][0] / n,
                (sums[idx][1] / n).coerceIn(0.45f, 0.9f),
                (sums[idx][2] / n).coerceIn(0.5f, 0.85f),
            ),
        )
    }
    val primary = colorOf(best)
    val second = weight.indices
        .filter { i ->
            val dist = kotlin.math.min(kotlin.math.abs(i - best), 12 - kotlin.math.abs(i - best))
            dist >= 2 && weight[i] > weight[best] * 0.18f
        }
        .maxByOrNull { weight[it] }
    val secondary = second?.let(::colorOf) ?: NONE
    return primary to secondary
}
