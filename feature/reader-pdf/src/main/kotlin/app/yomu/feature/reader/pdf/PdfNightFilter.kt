package app.yomu.feature.reader.pdf

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect

// Rec.709 luminance weights for hue-preserving 180° rotation.
private const val LUMA_R = 0.2126f
private const val LUMA_G = 0.7152f
private const val LUMA_B = 0.0722f

// Night paper (#121212 = 18) and off-white ink (#DCDCDC = 220).
private const val NIGHT_PAPER = 18f
private const val NIGHT_INK = 220f

/**
 * Builds the GPU [ColorMatrix] for PDF page rendering.
 *
 * When [night] is enabled (and not [grayscale]), uses hue-preserving smart dark inversion:
 * linear luminance inversion into `[18..220]` composed with a 180° hue rotation around the
 * Rec.709 luminance axis (`2*Y - c`). White paper becomes `#121212`, black text becomes
 * `#DCDCDC`, and colored elements keep their hue instead of turning into RGB negatives.
 */
internal fun buildPdfColorMatrix(
    night: Boolean,
    contrast: Float,
    grayscale: Boolean,
): ColorMatrix = ColorMatrix().apply {
    if (grayscale) setToSaturation(0f)
    if (night) {
        val invScale = -(NIGHT_INK - NIGHT_PAPER) / 255f
        timesAssign(
            ColorMatrix(
                floatArrayOf(
                    invScale, 0f, 0f, 0f, NIGHT_INK,
                    0f, invScale, 0f, 0f, NIGHT_INK,
                    0f, 0f, invScale, 0f, NIGHT_INK,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
        if (!grayscale) {
            timesAssign(hueRotate180Matrix())
        }
    }
    if (contrast != 1f) {
        val t = (1f - contrast) * 127.5f
        timesAssign(
            ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, t,
                    0f, contrast, 0f, 0f, t,
                    0f, 0f, contrast, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    }
}

internal fun hueRotate180Matrix(): ColorMatrix {
    val r2 = 2f * LUMA_R
    val g2 = 2f * LUMA_G
    val b2 = 2f * LUMA_B
    return ColorMatrix(
        floatArrayOf(
            r2 - 1f, g2, b2, 0f, 0f,
            r2, g2 - 1f, b2, 0f, 0f,
            r2, g2, b2 - 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
}

internal fun buildPdfColorFilter(
    night: Boolean,
    contrast: Float,
    grayscale: Boolean,
    useSmartShader: Boolean,
): ColorFilter? {
    // On API 33+ when the smart AGSL shader handles night inversion, only apply contrast/grayscale here.
    val matrixNight = night && !useSmartShader
    if (!matrixNight && contrast == 1f && !grayscale) return null
    return ColorFilter.colorMatrix(buildPdfColorMatrix(matrixNight, contrast, grayscale))
}

private const val SMART_PDF_NIGHT_AGSL = """
uniform shader content;

half4 main(float2 coord) {
    half4 src = content.eval(coord);
    half3 rgb = src.rgb;
    half maxC = max(rgb.r, max(rgb.g, rgb.b));
    half minC = min(rgb.r, min(rgb.g, rgb.b));
    half sat = (maxC > 0.001) ? ((maxC - minC) / maxC) : 0.0;
    half lum = dot(rgb, half3(0.2126, 0.7152, 0.0722));

    // Hue-preserving luminance inversion: white -> #121212 (0.071), black -> #DCDCDC (0.863).
    half invScale = (220.0 - 18.0) / 255.0;
    half ink = 220.0 / 255.0;
    half3 invRgb = half3(ink) - rgb * invScale;
    half invLum = dot(invRgb, half3(0.2126, 0.7152, 0.0722));
    half3 smartInv = clamp(half3(2.0 * invLum) - invRgb, 0.0, 1.0);

    // Preserve natural colors for mid-tone/bright photographic pixels while dimming glare.
    // Dark colored text/links (low lum) stay on smartInv so they remain readable on #121212.
    half photoWeight = smoothstep(0.16, 0.42, sat) * smoothstep(0.18, 0.36, lum) * 0.80;
    half3 dimmedNatural = rgb * 0.86;
    half3 outRgb = mix(smartInv, dimmedNatural, photoWeight);
    return half4(outRgb, src.a);
}
"""

/**
 * Creates an AGSL GPU [RenderEffect] for smart PDF night mode on Android 13+ (API 33+).
 * Returns null on older API levels where [buildPdfColorMatrix] provides the hue-preserving fallback.
 */
internal fun createSmartPdfNightRenderEffect(): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return runCatching {
        val shader = RuntimeShader(SMART_PDF_NIGHT_AGSL)
        AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }.getOrNull()
}
