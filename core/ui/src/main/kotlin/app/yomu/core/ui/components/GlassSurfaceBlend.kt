package app.yomu.core.ui.components

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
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
        shader.setColorUniform("inkA", firstColor.toArgb())
        shader.setColorUniform("inkB", secondColor.toArgb())
        shader.setFloatUniform("reach", reach)
        shader.setFloatUniform("adhesion", adhesion)
        shader.setFloatUniform("protectedEdge", if (protectFirst) 1f else 0f, if (protectSecond) 1f else 0f)
        canvas.drawRect(area.left, area.top, area.right, area.bottom, paint)
    }

    fun drawTab(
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
    ) {
        setCapsule("a", box, rest)
        setCapsule("b", neighbour, neighbourRest)
        shader.setColorUniform("inkA", tint.toArgb())
        shader.setColorUniform("inkB", otherTint.toArgb())
        shader.setFloatUniform("tab", density, if (dark) 1f else 0f, width)
        shader.setFloatUniform("finish", role.upperRim, role.lowerRim, role.lift)
        val area = Rect(
            minOf(box.left, neighbour.left), minOf(box.top, neighbour.top),
            maxOf(box.right, neighbour.right), maxOf(box.bottom, neighbour.bottom),
        ).inflate(width / 6f + 1f)
        canvas.drawRect(area.left, area.top, area.right, area.bottom, paint)
    }

    private fun setCapsule(name: String, box: Rect, rest: Rect) {
        // Apply the same nonuniform scaling to the end caps as to the rendered button.
        val r = rest.minDimension * 0.5f
        shader.setFloatUniform(name, box.center.x, box.center.y, box.width * 0.5f, box.height * 0.5f)
        shader.setFloatUniform(name + "Radius", r * box.width / rest.width, r * box.height / rest.height)
    }

    private companion object {
        const val SURFACE = """
            uniform float4 a, b;
            uniform float2 aRadius, bRadius;
            layout(color) uniform half4 inkA;
            layout(color) uniform half4 inkB;
            uniform float reach, adhesion;
            uniform float2 protectedEdge;
            uniform float3 tab;
            uniform float3 finish;

            float distanceToGlass(float2 p, float4 box, float2 r) {
                float2 delta = max(abs(p - box.xy) - (box.zw - r), float2(0.0));
                return (length(delta / r) - 1.0) * min(r.x, r.y);
            }

            half4 main(float2 p) {
                float da = distanceToGlass(p, a, aRadius);
                float db = distanceToGlass(p, b, bRadius);
                float nearest = min(da, db);
                if (tab.x > 0.0) {
                    float width = tab.z;
                    float t = 0.0;
                    float d = nearest;
                    if (width > 0.0) {
                        float h = max(1.0 - abs(da - db) / width, 0.0);
                        d -= width * h * h * h / 6.0;
                        float blend = min(width * 0.6, min(aRadius.y, bRadius.y) * 1.25);
                        t = smoothstep(-blend, blend, da - db);
                    }
                    float y = mix((p.y - a.y) / a.w, (p.y - b.y) / b.w, t) * 0.5 + 0.5;
                    float top = 1.0 - smoothstep(0.0, 0.30, y);
                    float bottom = smoothstep(0.80, 1.0, y);
                    float rim = finish.x * max(1.0 - y * 2.4, 0.0) * mix(1.6, 1.0, tab.y)
                              + finish.y * max(y * 2.7 - 1.7, 0.0) * mix(-0.55, 1.0, tab.y);
                    float edge = smoothstep(-1.5, -0.5, d)
                              + 0.22 * smoothstep(-tab.x - 0.5, -tab.x + 0.5, d)
                              + 0.16 * smoothstep(-2.5 * tab.x - 0.5, -2.5 * tab.x + 0.5, d);
                    float light = finish.z * (top * mix(1.5, 1.0, tab.y) + bottom * mix(1.0, 1.25, tab.y))
                                - mix(0.02, 0.035, tab.y) * max(1.0 - abs(y - 0.64) * 4.0, 0.0)
                                + rim * edge;
                    half4 ink = mix(inkA, inkB, half(t));
                    half4 color = half4(ink.rgb * ink.a, ink.a);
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
                half3 rgb = mix(inkA.rgb, inkB.rgb, half(t));
                // Rebuild the reflection once along the union, including the soft falloff
                // inside the edge. A flat patch here leaves a dark arc on lit material.
                float rim = 1.0 - smoothstep(0.0, 1.5, abs(surface + 0.55));
                float glow = smoothstep(-0.42 * radius, 0.0, surface);
                rgb = mix(rgb, half3(1.0), half(0.055 * rim + 0.026 * glow));
                return half4(rgb * half(coverage), half(coverage));
            }
        """
    }
}
