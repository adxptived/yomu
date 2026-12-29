package app.yomu.core.ui.components

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.isDarkScheme
import kotlin.math.sqrt

internal class GlassPose(val x: Float, val y: Float, val sx: Float, val sy: Float)

internal val LocalGlassContacts = staticCompositionLocalOf<MutableSet<GlassContact>?> { null }

/** Coordinates are outside the animated layer. Look them up only while a neighbour moves. */
internal class GlassContact(
    val material: GlassMaterial?,
    val pressure: () -> Float,
    val visible: State<Boolean>,
    val fill: State<Color>,
    val protectRing: Boolean,
    private val glassSize: State<IntSize>?,
    val pose: Density.(Size) -> GlassPose,
) {
    var coordinates: LayoutCoordinates? = null

    // The painted child is centred inside a potentially larger Material touch target.
    // Read its measurement at draw time, independently for every control in this window.
    val inset: Offset
        get() {
            val visual = glassSize?.value ?: return Offset.Zero
            val target = coordinates?.size ?: return Offset.Zero
            return Offset(
                (target.width - visual.width).coerceAtLeast(0) / 2f,
                if (material?.topAligned == true) 0f else (target.height - visual.height).coerceAtLeast(0) / 2f,
            )
        }

    fun bounds(): Rect? {
        val c = coordinates ?: return null
        if (!visible.value || !c.isAttached) return null
        val inset = this.inset
        val start = c.positionInRoot() + inset
        // Supporting text is laid out below a form field, outside its surface.
        val height = if (material?.topAligned == true) glassSize?.value?.height?.toFloat() else null
        val size = Size(c.size.width - 2 * inset.x, height ?: (c.size.height - 2 * inset.y))
        return if (size.isEmpty()) null else Rect(start, size)
    }

    fun transformed(rect: Rect, density: Density): Rect {
        val size = coordinates?.size ?: return rect
        val p = pose(density, Size(size.width.toFloat(), size.height.toFloat()))
        val half = Offset(rect.width * p.sx, rect.height * p.sy) / 2f
        val centre = rect.center + Offset(p.x, p.y)
        return Rect(centre - half, centre + half)
    }
}

@Composable
internal fun Modifier.glassContacts(
    moving: Boolean,
    glassSize: State<IntSize>?,
    tint: Color,
    pose: Density.(Size) -> GlassPose,
    protectRing: Boolean,
    material: GlassMaterial?,
    pressure: () -> Float,
): Modifier {
    val group = LocalGlassContacts.current ?: return this
    val visible = LocalSharedElementsEnabled.current
    val colors = MaterialTheme.colorScheme
    val base = GlassFinishRole.Tool.base(colors.background, colors.surfaceContainerHigh, isDarkScheme())
    // Explicit fills already include the component's alpha (including chips).
    // Never bake the page colour into a bridge over live content.
    val fill = rememberUpdatedState(if (tint == Color.Transparent) base.onBlurredBar(isDarkScheme()) else tint)
    val contact = remember(group, visible, glassSize, pose, protectRing, material) {
        GlassContact(material, pressure, visible, fill, protectRing, glassSize, pose)
    }
    DisposableEffect(group, contact) {
        group.add(contact)
        material?.row?.members?.add(contact)
        onDispose {
            group.remove(contact)
            material?.row?.members?.remove(contact)
        }
    }
    val placed = onPlaced {
        contact.coordinates = it
        material?.contact = contact
    }
    if (!moving) return placed
    val renderer = if (Build.VERSION.SDK_INT >= 33) GlassSurfaceBlend.shared else null
    return placed.drawWithContent {
        drawContent()
        // A small rebound after release should not create a second connection.
        val adhesion = ((pressure() - 0.12f) / 0.55f).coerceIn(0f, 1f)
        if (adhesion == 0f) return@drawWithContent
        val rest = contact.bounds() ?: return@drawWithContent
        val current = contact.transformed(rest, this)
        val origin = rest.topLeft - contact.inset
        for (other in group) {
            if (other === contact || (material != null && material.row === other.material?.row)) continue
            val neighbour = other.bounds() ?: continue
            val dx = maxOf(rest.left - neighbour.right, neighbour.left - rest.right)
            val dy = maxOf(rest.top - neighbour.bottom, neighbour.top - rest.bottom)
            // Skip nested controls. For diagonal neighbours measure the actual rounded ends.
            if (maxOf(dx, dy) < 0f || maxOf(dx, dy) > 22.dp.toPx()) continue
            if (other.coordinates?.boundsInRoot()?.contains(neighbour.center) != true) continue
            val target = other.transformed(neighbour, this)
            val a = current.translate(-origin)
            val b = target.translate(-origin)
            val from = a.capTowards(b)
            val to = b.capTowards(a)
            val r1 = a.minDimension / 2f
            val r2 = b.minDimension / 2f
            val gap = (to - from).getDistance() - r1 - r2
            val radius = minOf(r1, r2)
            if (radius <= 1f) continue
            val initialGap = (rest.capTowards(neighbour) - neighbour.capTowards(rest)).getDistance() -
                (rest.minDimension + neighbour.minDimension) / 2f
            val reach = minOf(11.dp.toPx(), radius * 0.62f, initialGap + 4.dp.toPx())
            if (gap >= reach || gap >= initialGap || reach <= 0f) continue
            val approach = ((initialGap - gap) / minOf(5.dp.toPx(), radius * 0.3f)).coerceIn(0f, 1f)
            val canvas = drawContext.canvas.nativeCanvas
            if (Build.VERSION.SDK_INT >= 33 && renderer != null && canvas.isHardwareAccelerated) {
                renderer.draw(
                    canvas, a, b, rest, neighbour, fill.value, other.fill.value,
                    reach, adhesion * approach, contact.protectRing, other.protectRing,
                )
            } else {
                drawNeck(a, b, from, to, gap, reach, fill.value, other.fill.value, adhesion * approach)
            }
        }
    }
}

internal val LocalGlassSurfaces = staticCompositionLocalOf<GlassSurfaceGroup?> { null }

internal class GlassSurfaceGroup {
    val members = mutableStateListOf<GlassContact>()
    var layerCoordinates: LayoutCoordinates? = null
    internal val isPressed = derivedStateOf { members.any { it.pressure() > 0.01f } }
    private val active = derivedStateOf { members.firstOrNull { it.pressure() > 0.12f } }

    // A stationary surface can be inside a clipped scrolling row. Lift its
    // shared fill below the moving content and any third label in the overlay.
    fun overlayOrder(material: GlassMaterial, density: Density): Float? {
        val pair = join(density) ?: return null
        return when {
            !pair.hasAnchor(material) -> null
            pair.dockMaterial != null -> 0f
            pair.primary.material === material -> -1f
            else -> 0f
        }
    }

    // Decide at touch slop, before a scrolling parent can move the source under the dock.
    fun resumeBelow(source: GlassContact, density: Density): GlassContact? = with(density) {
        val box = source.bounds() ?: return null
        return members.firstOrNull { candidate ->
            if (!candidate.protectRing) return@firstOrNull false
            val target = candidate.bounds() ?: return@firstOrNull false
            target.center.x in box.left..box.right && target.top >= box.bottom - 2.dp.toPx() &&
                target.top - box.bottom <= minOf(16.dp.toPx(), box.height * 0.44f)
        }
    }

    // Keep the two closest contacts independently. Stable drawing order prevents
    // the colour and highlight from flipping as the drag crosses the bisector.
    fun join(density: Density): GlassJoin? = with(density) {
        val moving = active.value ?: return null
        val rest = moving.bounds() ?: return null
        val dockTarget = moving.material?.dockTarget?.value
        val fromDock = moving.material?.role == GlassFinishRole.Dock
        val box = moving.transformed(rest, this)
        var first: GlassLink? = null
        var second: GlassLink? = null
        for (other in members) {
            if (other === moving || other.pressure() > 0.12f) continue
            if (dockTarget != null && other !== dockTarget) continue
            val next = other.bounds() ?: continue
            val toContent = moving.protectRing && box.center.y < rest.center.y &&
                next.bottom <= rest.top && rest.center.x in next.left..next.right
            if (dockTarget == null && !toContent && fromDock != (other.material?.role == GlassFinishRole.Dock)) continue
            val dx = maxOf(rest.left - next.right, next.left - rest.right)
            val dy = maxOf(rest.top - next.bottom, next.top - rest.bottom)
            if (other !== dockTarget && maxOf(dx, dy) !in 0f..22.dp.toPx()) continue
            if (other.coordinates?.boundsInRoot()?.contains(next.center) != true) continue
            val rMoving = moving.material?.radius(rest, this, LayoutDirection.Ltr) ?: (rest.minDimension / 2f)
            val rOther = other.material?.radius(next, this, LayoutDirection.Ltr) ?: (next.minDimension / 2f)
            val initial = rest.roundedGapTo(rMoving, next, rOther).coerceAtLeast(0f)
            val target = other.transformed(next, this)
            val rMovingBox = rMoving * minOf(box.width / rest.width, box.height / rest.height)
            val rOtherBox = rOther * minOf(target.width / next.width, target.height / next.height)
            val gap = box.roundedGapTo(rMovingBox, target, rOtherBox)
            val radius = minOf(rMovingBox, rOtherBox)
            val reach = minOf(11.dp.toPx(), radius * 0.62f, initial + 4.dp.toPx())
            if (radius <= 1f || gap > 6.dp.toPx() || gap >= minOf(initial, reach)) continue
            val approach = ((initial - gap) / minOf(5.dp.toPx(), radius * 0.3f)).coerceIn(0f, 1f)
            val width = 2.18f * reach * approach * ((moving.pressure() - 0.12f) / 0.55f).coerceIn(0f, 1f)
            // The smooth minimum only connects once the gap is below width / 3.
            if (gap > width / 3f + 1f) continue
            val link = GlassLink(other, next, target, width, gap)
            if (first == null || gap < first.gap) {
                second = first
                first = link
            } else if (second == null || gap < second.gap) {
                second = link
            }
        }
        val closest = first ?: return null
        val extra = second
        if (extra != null && members.indexOf(extra.contact) < members.indexOf(closest.contact)) {
            GlassJoin(moving, rest, box, extra, closest)
        } else GlassJoin(moving, rest, box, closest, extra)
    }
}

private fun Rect.roundedGapTo(r1: Float, other: Rect, r2: Float): Float {
    val ra = r1.coerceIn(0f, minDimension / 2f)
    val rb = r2.coerceIn(0f, other.minDimension / 2f)
    fun nearest(mid: Float, half: Float, opposite: Float, span: Float): Float {
        val low = maxOf(mid - half, opposite - span)
        val high = minOf(mid + half, opposite + span)
        return if (low <= high) (low + high) / 2f else opposite.coerceIn(mid - half, mid + half)
    }
    val ax = nearest(center.x, width / 2f - ra, other.center.x, other.width / 2f - rb)
    val ay = nearest(center.y, height / 2f - ra, other.center.y, other.height / 2f - rb)
    val bx = nearest(other.center.x, other.width / 2f - rb, center.x, width / 2f - ra)
    val by = nearest(other.center.y, other.height / 2f - rb, center.y, height / 2f - ra)
    return (Offset(ax, ay) - Offset(bx, by)).getDistance() - (ra + rb)
}

internal class GlassLink(
    val contact: GlassContact,
    val rest: Rect,
    val box: Rect,
    val width: Float,
    val gap: Float,
) {
    val material = requireNotNull(contact.material)
}

internal class GlassJoin(
    val moving: GlassContact,
    val movingRest: Rect,
    val box: Rect,
    val primary: GlassLink,
    val extra: GlassLink?,
) {
    fun contains(material: GlassMaterial) = moving.material === material || hasAnchor(material)

    val dockMaterial = moving.material?.takeIf { it.role == GlassFinishRole.Dock }
        ?: primary.material.takeIf { it.role == GlassFinishRole.Dock }
        ?: extra?.material?.takeIf { it.role == GlassFinishRole.Dock }

    fun hasAnchor(material: GlassMaterial) = primary.material === material || extra?.material === material
}

internal class GlassMaterial(
    val row: GlassSurfaceGroup,
    val role: GlassFinishRole,
    val dark: Boolean,
    private val shape: Shape? = null,
    val topAligned: Boolean = false,
    val liftWhenAnchored: Boolean = false,
) {
    fun radius(box: Rect, density: Density, direction: LayoutDirection): Float {
        val outline = shape?.createOutline(box.size, direction, density)
        return when (outline) {
            is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
            is Outline.Rectangle -> 0f
            else -> box.minDimension / 2f
        }
    }

    var contact: GlassContact? = null
    val dockTarget = mutableStateOf<GlassContact?>(null)
    lateinit var color: State<Color>
}

// Paint once underneath both labels. Inset visuals keep their original touch bounds.
@RequiresApi(33)
@Composable
internal fun Modifier.drawGlassMaterial(
    material: GlassMaterial,
    tint: Color,
    highlight: Color,
    joinedOnly: Boolean = false,
): Modifier {
    material.color = rememberUpdatedState(highlight.compositeOver(tint))
    val renderer = GlassSurfaceBlend.shared
    return drawBehind {
        val canvas = drawContext.canvas.nativeCanvas
        val contact = material.contact
        val rest = contact?.bounds()
        if (contact == null || rest == null || !canvas.isHardwareAccelerated) {
            if (!joinedOnly) drawRoundRect(material.color.value, cornerRadius = CornerRadius(size.minDimension / 2f))
            return@drawBehind
        }
        val pair = material.row.join(this)
        if (joinedOnly && pair?.contains(material) != true) return@drawBehind
        if (pair?.moving === contact || pair?.extra?.contact === contact ||
            (pair?.primary?.contact === contact && pair.dockMaterial != null)
        ) return@drawBehind
        val box = contact.transformed(rest, this)
        val origin = box.topLeft
        val other = pair?.takeIf { it.primary.contact === contact }
        val inset = contact.inset
        translate(inset.x, inset.y) {
            withTransform({ scale(rest.width / box.width, rest.height / box.height, Offset.Zero) }) {
                val local = box.translate(-origin)
                renderer.drawMaterial(
                    canvas, local, rest, material.color.value, material.role, material.dark, density,
                    other?.box?.translate(-origin) ?: local, other?.movingRest ?: rest,
                    other?.moving?.material?.color?.value ?: material.color.value, other?.primary?.width ?: 0f, other?.extra, origin,
                    firstRadius = material.radius(rest, this, layoutDirection),
                    secondRadius = other?.moving?.material?.radius(other.movingRest, this, layoutDirection),
                    thirdRadius = other?.extra?.let { it.material.radius(it.rest, this, layoutDirection) },
                )
            }
        }
    }
}

// A capsule is a line segment swept by a circle. Use the nearest points on the two segments.
private fun Rect.capTowards(other: Rect): Offset {
    fun nearest(mid: Float, half: Float, opposite: Float, span: Float): Float {
        val low = maxOf(mid - half, opposite - span)
        val high = minOf(mid + half, opposite + span)
        return if (low <= high) (low + high) / 2f else opposite.coerceIn(mid - half, mid + half)
    }
    // A stretched circle may be taller than it is wide. Its ends then move vertically.
    return Offset(
        nearest(center.x, (width - minDimension) / 2f, other.center.x, (other.width - other.minDimension) / 2f),
        nearest(center.y, (height - minDimension) / 2f, other.center.y, (other.height - other.minDimension) / 2f),
    )
}

private fun DrawScope.drawNeck(
    first: Rect, second: Rect, a: Offset, b: Offset, gap: Float, reach: Float,
    fromColor: Color, toColor: Color, adhesion: Float,
) {
    val ra = first.minDimension / 2f
    val rb = second.minDimension / 2f
    val radius = minOf(ra, rb)
    // A pair of stacked pills can share a whole straight edge.
    val sharedHalf = ((minOf(first.right - ra, second.right - rb) -
        maxOf(first.left + ra, second.left + rb)) / 2f).coerceAtLeast(0f)
    // Blend the facing arcs in their own coordinate system. Grow the cross section
    // continuously through contact instead of switching from a line to overlapping discs.
    val overlap = (-gap / radius).coerceAtLeast(0f)
    if (overlap >= 0.85f) return
    val direction = (b - a) / (b - a).getDistance()
    val normal = Offset(-direction.y, direction.x)
    val onset = ((reach - gap) / (0.55f * reach)).coerceIn(0f, 1f)
    val opacity = adhesion * onset * onset * (3f - 2f * onset) * ((0.85f - overlap) / 0.25f).coerceIn(0f, 1f)
    val waist = sqrt(adhesion * radius * (reach - gap) * (0.55f + 0.22f * overlap))
        .coerceAtMost(radius * 0.88f)
    val middle = a + direction * (ra + gap / 2f)
    val path = Path()
    val rim = Path()
    fun edge(start: Offset, end: Offset, firstRect: Rect, secondRect: Rect, sign: Float) {
        val along = direction * sign
        val across = normal * sign
        val tangent = 0.53f - 0.34f * overlap
        val height = sqrt(1f - tangent * tangent)
        val m = middle + across * (waist + sharedHalf)
        // Land tangent to a flat side when one pill extends beyond the other's corner.
        fun attachment(center: Offset, rect: Rect, inward: Offset): Pair<Offset, Offset> {
            val r = rect.minDimension / 2f
            val anchor = center + across * sharedHalf
            val extension = if (across.x > 0f) rect.right - r - anchor.x else anchor.x - rect.left - r
            val flat = if (a.x == b.x) (extension / r).coerceIn(0f, 1f) else 0f
            val arc = anchor + (inward * tangent + across * height) * (r * 0.95f)
            val handle = ((1f - tangent) * r + gap / 2f) * 0.50f
            val curve = arc + (inward * height - across * tangent) * handle
            val side = anchor + inward * r + across * (waist + radius * 0.56f)
            val control = side - across * (radius * 0.40f)
            return (arc + (side - arc) * flat) to (curve + (control - curve) * flat)
        }
        val (p, c) = attachment(start, firstRect, along)
        val (q, d) = attachment(end, secondRect, -along)
        fun handleLength(v: Offset) = (v.x * along.x + v.y * along.y).coerceAtLeast(0f) * 0.36f
        val h1 = m - along * handleLength(m - p)
        val h2 = m + along * handleLength(q - m)
        fun Path.trace() {
            cubicTo(c.x, c.y, h1.x, h1.y, m.x, m.y)
            cubicTo(h2.x, h2.y, d.x, d.y, q.x, q.y)
        }
        if (sign > 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        path.trace()
        rim.moveTo(p.x, p.y)
        rim.trace()
    }
    edge(a, b, first, second, 1f)
    edge(b, a, second, first, -1f)
    path.close()

    // Feather over both facing rims. Limit the blend to the outer glass so progress,
    // icons and labels remain visible even at maximum overlap.
    val inset = when {
        a.x == b.x -> 0.24f
        fromColor == toColor -> 0.30f
        else -> 0.43f
    }
    val span = radius * inset + gap.coerceAtLeast(0f) / 2f
    val edge = direction * span
    val feather = 0.085f * radius / span
    val midColor = lerp(fromColor, toColor, 0.5f)
    val brush = Brush.linearGradient(
        0f to fromColor.copy(alpha = 0f),
        feather to fromColor,
        0.5f to midColor,
        1f - feather to toColor,
        1f to toColor.copy(alpha = 0f),
        start = middle - edge, end = middle + edge,
    )
    drawPath(path, brush, alpha = opacity)
    val highlight = Brush.linearGradient(
        listOf(Color.Transparent, Color.White, Color.Transparent),
        start = middle - edge, end = middle + edge,
    )
    drawPath(rim, highlight, alpha = opacity * 0.105f, style = Stroke(0.6.dp.toPx()))
}
