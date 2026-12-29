package app.yomu.core.ui.components

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** Hardware path for glass contact. Only shade the common vicinity of the two edges. */
@RequiresApi(33)
internal class GlassSurfaceBlend {
    private val shader by lazy { RuntimeShader(SURFACE) }
    private val paint by lazy { Paint().also { it.shader = shader } }

    fun draw(
        canvas: Canvas,
        first: Rect,
        second: Rect,
        firstRest: Rect,
        secondRest: Rect,
        firstColor: Color,
        secondColor: Color,
        reach: Float,
        adhesion: Float,
        protectFirst: Boolean,
        protectSecond: Boolean,
    ) {
        val margin = reach * 2.5f + 2f
        val area = first.inflate(margin).intersect(second.inflate(margin))
        if (area.isEmpty) return
        setCapsule("a", first, firstRest)
        setCapsule("b", second, secondRest)
        shader.setFloatUniform("material", 0f, 0f, 0f)
        shader.setColorUniform("inkA", firstColor.toArgb())
        shader.setColorUniform("inkB", secondColor.toArgb())
        shader.setFloatUniform("reach", reach)
        shader.setFloatUniform("adhesion", adhesion)
        shader.setFloatUniform("protectedEdge", if (protectFirst) 1f else 0f, if (protectSecond) 1f else 0f)
        canvas.drawRect(area.left, area.top, area.right, area.bottom, paint)
    }

    // Mask a single live blur before tinting it. Cover the full offscreen layer so
    // pixels outside both capsules are cleared as well.
    fun mask(
        canvas: Canvas,
        bounds: Rect,
        pair: GlassJoin,
        origin: Offset,
        firstRadius: Float? = null,
        secondRadius: Float? = null,
        thirdRadius: Float? = null,
    ) {
        setCapsule("a", pair.primary.box.translate(-origin), pair.primary.rest, firstRadius)
        setCapsule("b", pair.box.translate(-origin), pair.movingRest, secondRadius)
        setExtra(pair.extra, origin, thirdRadius)
        shader.setFloatUniform("material", -1f, 0f, pair.primary.width)
        paint.blendMode = BlendMode.DST_IN
        canvas.drawRect(bounds.left, bounds.top, bounds.right, bounds.bottom, paint)
        paint.blendMode = BlendMode.SRC_OVER
    }

    fun drawMaterial(
        canvas: Canvas,
        box: Rect,
        rest: Rect,
        tint: Color,
        role: GlassFinishRole,
        dark: Boolean,
        density: Float,
        neighbour: Rect,
        neighbourRest: Rect,
        otherTint: Color,
        width: Float,
        extra: GlassLink?,
        origin: Offset,
        firstRadius: Float? = null,
        secondRadius: Float? = null,
        thirdRadius: Float? = null,
    ) {
        val third = setExtra(extra, origin, thirdRadius)
        setCapsule("a", box, rest, firstRadius)
        setCapsule("b", neighbour, neighbourRest, secondRadius)
        shader.setColorUniform("inkA", tint.toArgb())
        shader.setColorUniform("inkB", otherTint.toArgb())
        shader.setFloatUniform("material", density, if (dark) 1f else 0f, width)
        shader.setFloatUniform("finish", role.upperRim, role.lowerRim, role.lift)
        val area = Rect(
            minOf(box.left, neighbour.left, third?.left ?: box.left), minOf(box.top, neighbour.top, third?.top ?: box.top),
            maxOf(box.right, neighbour.right, third?.right ?: box.right), maxOf(box.bottom, neighbour.bottom, third?.bottom ?: box.bottom),
        ).inflate((width + (extra?.width ?: 0f)) / 6f + 1f)
        canvas.drawRect(area.left, area.top, area.right, area.bottom, paint)
    }

    private fun setExtra(extra: GlassLink?, origin: Offset, radius: Float? = null): Rect? {
        shader.setFloatUniform("extraWidth", extra?.width ?: 0f)
        if (extra == null) return null
        val box = extra.box.translate(-origin)
        setCapsule("c", box, extra.rest, radius)
        shader.setColorUniform("inkC", extra.material.color.value.toArgb())
        return box
    }

    private fun setCapsule(name: String, box: Rect, rest: Rect, radius: Float? = null) {
        // Apply the same nonuniform scaling to the end caps as to the rendered button.
        val r = (radius ?: (rest.minDimension * 0.5f)).coerceIn(0.01f, rest.minDimension * 0.5f)
        shader.setFloatUniform(name, box.center.x, box.center.y, box.width * 0.5f, box.height * 0.5f)
        shader.setFloatUniform(name + "Radius", r * box.width / rest.width, r * box.height / rest.height)
    }

    internal companion object {
        /** Shared per-process instance on the UI thread so AGSL RuntimeShader compiles once instead of per button. */
        val shared: GlassSurfaceBlend by lazy { GlassSurfaceBlend() }

        const val SURFACE = """
            uniform float4 a, b, c;
            uniform float extraWidth;
            layout(color) uniform half4 inkC;
            uniform float2 aRadius, bRadius, cRadius;
            layout(color) uniform half4 inkA;
            layout(color) uniform half4 inkB;
            uniform float reach, adhesion;
            uniform float2 protectedEdge;
            uniform float3 material;
            uniform float3 finish;

            float distanceToGlass(float2 p, float4 box, float2 r) {
                float2 delta = abs(p - box.xy) - (box.zw - r);
                return (length(max(delta, float2(0.0)) / r) - 1.0) * min(r.x, r.y)
                    + min(max(delta.x, delta.y), 0.0);
            }

            // Reflections belong to the exposed perimeter. The colour blend can
            // finish well before the old specular highlight fades out, so mask
            // the whole facing region using distances to both surfaces.
            float contactMask(float da, float db, float radius) {
                return 1.0 - smoothstep(0.45, 1.15, max(da, db) / radius);
            }

            half4 main(float2 p) {
                float da = distanceToGlass(p, a, aRadius);
                float db = distanceToGlass(p, b, bRadius);
                float nearest = min(da, db);
                if (material.x != 0.0) {
                    float width = material.z;
                    float dab = nearest;
                    if (width > 0.0) {
                        float hab = max(1.0 - abs(da - db) / width, 0.0);
                        dab -= width * hab * hab * hab / 6.0;
                    }
                    // Both the blur mask and the fill use this same three-way contour.
                    // Blend (a <-> b) and (b <-> c) independently so stationary anchors a and c
                    // never bulge toward each other or wash out each other's rim lighting.
                    float seam = width > 0.0 ? contactMask(da, db, min(a.w, b.w)) : 0.0;
                    float d = dab;
                    float dbc = db;
                    float dc = 1e6;
                    if (extraWidth > 0.0) {
                        dc = distanceToGlass(p, c, cRadius);
                        seam = max(seam, contactMask(db, dc, min(c.w, b.w)));
                        float hbc = max(1.0 - abs(db - dc) / extraWidth, 0.0);
                        dbc = min(db, dc) - extraWidth * hbc * hbc * hbc / 6.0;
                        d = min(dab, dbc);
                    }
                    if (material.x < 0.0) return half4(1.0 - smoothstep(-0.65, 0.65, d));
                    float wAB = width > 0.0 ? min(width * 0.6, min(a.w, b.w) * 1.25) : 0.5;
                    float tAB = width > 0.0 ? smoothstep(-wAB, wAB, da - db) : (db < da ? 1.0 : 0.0);
                    float yA = (p.y - a.y) / (2.0 * a.w) + 0.5;
                    float yB = (p.y - b.y) / (2.0 * b.w) + 0.5;
                    float y = mix(yA, yB, tAB);
                    half4 colA = half4(inkA.rgb * inkA.a, inkA.a);
                    half4 colB = half4(inkB.rgb * inkB.a, inkB.a);
                    half4 color = mix(colA, colB, half(tAB));
                    if (extraWidth > 0.0) {
                        float wBC = min(extraWidth * 0.6, min(c.w, b.w) * 1.25);
                        float tBC = smoothstep(-wBC, wBC, dc - db);
                        float useC = smoothstep(-1.0, 1.0, dab - dbc);
                        float yC = (p.y - c.y) / (2.0 * c.w) + 0.5;
                        y = mix(y, mix(yC, yB, tBC), useC);
                        half4 colC = half4(inkC.rgb * inkC.a, inkC.a);
                        color = mix(color, mix(colC, colB, half(tBC)), half(useC));
                    }
                    float top = 1.0 - smoothstep(0.0, 0.30, y);
                    float bottom = smoothstep(0.80, 1.0, y);
                    float rim = finish.x * max(1.0 - y * 2.4, 0.0) * mix(1.6, 1.0, material.y)
                              + finish.y * max(y * 2.7 - 1.7, 0.0) * mix(-0.55, 1.0, material.y);
                    float edge = smoothstep(-1.5, -0.5, d)
                              + 0.22 * smoothstep(-material.x - 0.5, -material.x + 0.5, d)
                              + 0.16 * smoothstep(-2.5 * material.x - 0.5, -2.5 * material.x + 0.5, d);
                    float light = finish.z * (top * mix(1.5, 1.0, material.y) + bottom * mix(1.0, 1.25, material.y))
                                - mix(0.02, 0.035, material.y) * max(1.0 - abs(y - 0.64) * 4.0, 0.0)
                                + rim * edge;
                    // Retain the thin outer rim around the waist, never a second
                    // band across the interior, even for a shallow vertical join.
                    light = mix(light, rim * edge, seam);
                    color = mix(color, half4(half3(step(0.0, light)), 1.0), half(abs(light)));
                    return color * half(1.0 - smoothstep(-0.65, 0.65, d));
                }
                // A smooth minimum gives a shared contour tangent to both surfaces.
                float width = 2.18 * reach * adhesion;
                float h = max(1.0 - abs(da - db) / max(width, 0.01), 0.0);
                float surface = nearest - width * h * h * h / 6.0;
                float radius = min(min(aRadius.x, aRadius.y), min(bRadius.x, bRadius.y));
                float coverage = 1.0 - smoothstep(-0.75, 0.75, surface);
                // Outside either shape keep the whole tangent arc opaque. Inside, mask
                // both old rims, then fade before reaching the icons and progress ring.
                float separation = abs(da - db);
                float seam = 1.0 - smoothstep(0.43 * radius, 0.86 * radius, separation);
                float outer = smoothstep(-0.38 * radius, -0.14 * radius, surface);
                coverage *= max(outer, seam) * smoothstep(0.0, 0.28, h) * smoothstep(0.0, 0.42, adhesion);
                // Fade out before the resume progress stroke, even when the dock is the moving side.
                float2 depth = -float2(da, db) / float2(min(aRadius.x, aRadius.y), min(bRadius.x, bRadius.y));
                coverage *= 1.0 - smoothstep(0.10, 0.20, dot(depth, protectedEdge));
                float mixWidth = 0.85 * radius;
                float t = smoothstep(-mixWidth, mixWidth, da - db);
                half4 ink = mix(half4(inkA.rgb * inkA.a, inkA.a), half4(inkB.rgb * inkB.a, inkB.a), half(t));
                // A legacy control still paints its own fill. Only add the missing coat
                // outside the original capsules, avoiding a second tint on the inside.
                float interior = 1.0 - smoothstep(-2.0, 0.0, nearest);
                coverage *= 1.0 - interior * (1.0 - smoothstep(0.94, 1.0, float(ink.a)));
                // Rebuild the reflection once along the union, including the soft falloff
                // inside the edge. A flat patch here leaves a dark arc on lit material.
                float rim = 1.0 - smoothstep(0.0, 1.5, abs(surface + 0.55));
                float glow = smoothstep(-0.42 * radius, 0.0, surface);
                ink = mix(ink, half4(1.0), half(0.055 * rim + 0.026 * glow));
                return ink * half(coverage);
            }
        """
    }
}
