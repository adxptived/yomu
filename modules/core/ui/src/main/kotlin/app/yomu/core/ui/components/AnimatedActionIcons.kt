package app.yomu.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val GRID = 24f
private const val STROKE = 1.9f

private fun Modifier.a11y(description: String?): Modifier =
    if (description == null) this else semantics { contentDescription = description }

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Use the parent control's interaction so the artwork never owns a second click target. */
@Composable
fun Modifier.actionIconPress(source: InteractionSource): Modifier {
    if (LocalReduceMotion.current) return this
    val pressed by source.collectIsPressedAsState()
    val zoom = animateFloatAsState(
        if (pressed) .87f else 1f,
        animationSpec = if (pressed) tween(YomuMotion.PRESS_DOWN_MS, easing = GlassEase) else YomuMotion.pressReturnSpring(),
        label = "action-icon-press",
    )
    return drawWithContent {
        if (zoom.value == 1f) drawContent()
        else scale(zoom.value) { this@drawWithContent.drawContent() }
    }
}

/** Gently nudges a trailing chevron in the reading direction while its parent row or pill is pressed. */
@Composable
fun Modifier.actionChevronPress(source: InteractionSource): Modifier {
    if (LocalReduceMotion.current) return this
    val pressed by source.collectIsPressedAsState()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shift = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (pressed) tween(YomuMotion.PRESS_DOWN_MS, easing = GlassEase) else YomuMotion.pressReturnSpring(),
        label = "action-chevron-press",
    )
    return drawWithContent {
        val v = shift.value
        if (v == 0f) {
            drawContent()
        } else {
            val dx = (if (rtl) -2.4.dp else 2.4.dp).toPx() * v
            translate(left = dx) { this@drawWithContent.drawContent() }
        }
    }
}

/** A change of selection lifts the glyph without moving the text or measuring the row again. */
@Composable
fun Modifier.selectionLift(selected: Boolean): Modifier {
    if (LocalReduceMotion.current) return this
    val phase = animateMotionFloat(if (selected) 1f else 0f, "selection-lift")
    return drawWithContent {
        val t = phase.value
        val lift = 4f * t * (1f - t)
        if (lift == 0f) {
            drawContent()
        } else {
            translate(top = -1.6.dp.toPx() * lift) {
                scale(1f + .09f * lift) { this@drawWithContent.drawContent() }
            }
        }
    }
}

/** The three dots unfold in order. The same phase runs backwards when the menu closes. */
@Composable
fun MoreActionIcon(
    expanded: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    val target = if (expanded) 1f else 0f
    val phase = if (LocalReduceMotion.current) null else animateFloatAsState(
        targetValue = target,
        animationSpec = tween(if (expanded) YomuMotion.MENU_OPEN_MS else YomuMotion.MENU_CLOSE_MS, easing = GlassEase),
        label = "more-menu",
    )
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val unit = size.minDimension / GRID
        val progress = phase?.value ?: target
        for (row in 0..2) {
            val t = ((progress - row * .12f) / .76f).coerceIn(0f, 1f)
            val y = center.y + (row - 1) * lerpF(6.5f, 5.5f, t) * unit
            val radius = lerpF(1.8f, 1.05f, t) * unit
            val halfWidth = radius + 6.5f * t * unit
            drawRoundRect(
                color = tint,
                topLeft = Offset(center.x - halfWidth, y - radius),
                size = Size(2f * halfWidth, 2f * radius),
                cornerRadius = CornerRadius(radius),
            )
        }
    }
}

/** Smooth bookmark ribbon that dips and fills from the bottom up on toggle (`580 ms`). */
@Composable
fun BookmarkAnimatedIcon(
    bookmarked: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val fill by animateFloatAsState(
        targetValue = if (bookmarked) 1f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_GESTURE_MS, easing = YomuMotion.IconEase)),
        label = "bookmark-fill",
    )
    val dip = remember { Animatable(1f) }
    val prev = remember { booleanArrayOf(bookmarked) }
    LaunchedEffect(bookmarked) {
        if (reduce || prev[0] == bookmarked) {
            prev[0] = bookmarked
            dip.snapTo(1f)
            return@LaunchedEffect
        }
        prev[0] = bookmarked
        dip.snapTo(0f)
        dip.animateTo(1f, tween(YomuMotion.ICON_GESTURE_MS, easing = LinearEasing))
    }
    val ribbon = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val dy = 2.4f * u * velvetGesture(dip.value, 0.18f)
        ribbon.reset()
        ribbon.moveTo(5.5f * u, 20.8f * u)
        ribbon.lineTo(5.5f * u, 6f * u)
        ribbon.quadraticTo(5.5f * u, 3f * u, 8.5f * u, 3f * u)
        ribbon.lineTo(15.5f * u, 3f * u)
        ribbon.quadraticTo(18.5f * u, 3f * u, 18.5f * u, 6f * u)
        ribbon.lineTo(18.5f * u, 20.8f * u)
        ribbon.lineTo(12f * u, 16.8f * u)
        ribbon.close()
        translate(top = dy) {
            if (fill > 0.01f) {
                clipPath(ribbon) {
                    val topY = lerpF(21f * u, 2f * u, fill)
                    drawRect(tint, topLeft = Offset(0f, topY), size = Size(size.width, size.height - topY))
                }
            }
            drawPath(ribbon, tint, style = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

enum class DownloadIconState { Idle, Downloading, Done }

/** Three-phase download icon: arrow into tray -> progress arc -> drawn checkmark. */
@Composable
fun DownloadStateIcon(
    state: DownloadIconState,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
    completionFraction: Float? = null,
) {
    val checkProgress = completionFraction ?: animateFloatAsState(
        targetValue = if (state == DownloadIconState.Done) 1f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase)),
        label = "download-check",
    ).value
    val spin = if (state == DownloadIconState.Downloading && progress == null && repeatingMotionEnabled()) {
        rememberInfiniteTransition(label = "download-spin").animateFloat(
            0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "download-angle",
        )
    } else null
    val trayPath = remember { Path() }
    val checkPath = remember { Path() }
    val segment = remember { Path() }
    val measure = remember { PathMeasure() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (state) {
            DownloadIconState.Idle -> {
                drawLine(tint, Offset(12f * u, 3.5f * u), Offset(12f * u, 14.5f * u), STROKE * u, StrokeCap.Round)
                drawLine(tint, Offset(7.5f * u, 10f * u), Offset(12f * u, 14.5f * u), STROKE * u, StrokeCap.Round)
                drawLine(tint, Offset(16.5f * u, 10f * u), Offset(12f * u, 14.5f * u), STROKE * u, StrokeCap.Round)
                trayPath.reset()
                trayPath.moveTo(3.5f * u, 15.5f * u)
                trayPath.lineTo(3.5f * u, 17.5f * u)
                trayPath.quadraticTo(3.5f * u, 20.5f * u, 6.5f * u, 20.5f * u)
                trayPath.lineTo(17.5f * u, 20.5f * u)
                trayPath.quadraticTo(20.5f * u, 20.5f * u, 20.5f * u, 17.5f * u)
                trayPath.lineTo(20.5f * u, 15.5f * u)
                drawPath(trayPath, tint, style = stroke)
            }
            DownloadIconState.Downloading -> {
                drawCircle(tint.copy(alpha = 0.2f), radius = 8.5f * u, style = stroke)
                val start = (spin?.value ?: 0f) - 90f
                val sweep = if (progress != null) (progress.coerceIn(0.05f, 1f) * 360f) else 110f
                drawArc(
                    color = tint,
                    startAngle = start,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(3.5f * u, 3.5f * u),
                    size = Size(17f * u, 17f * u),
                    style = stroke,
                )
            }
            DownloadIconState.Done -> {
                checkPath.reset()
                checkPath.moveTo(4f * u, 12.2f * u)
                checkPath.lineTo(9.3f * u, 17.5f * u)
                checkPath.lineTo(20f * u, 6.5f * u)
                measure.setPath(checkPath, false)
                segment.reset()
                measure.getSegment(0f, measure.length * checkProgress.coerceIn(0.01f, 1f), segment, true)
                drawPath(segment, tint, style = stroke)
            }
        }
    }
}

/** Smooth 360° refresh glyph with continuous spin when [spinning] is true. */
@Composable
fun RefreshSpinIcon(
    spinning: Boolean,
    modifier: Modifier = Modifier,
    trigger: Int = 0,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val continuous = if (spinning && repeatingMotionEnabled()) {
        rememberInfiniteTransition(label = "refresh-spin").animateFloat(
            0f, 360f, infiniteRepeatable(tween(820, easing = LinearEasing)), label = "refresh-angle",
        )
    } else null
    val once = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (!reduce && trigger > 0) {
            once.snapTo(0f)
            once.animateTo(360f, tween(YomuMotion.ICON_SPIN_MS, easing = YomuMotion.IconEase))
        }
    }
    val path = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val angle = continuous?.value ?: once.value
        path.reset()
        path.moveTo(20f * u, 9f * u)
        path.cubicTo(18.8f * u, 5.7f * u, 15.7f * u, 3.5f * u, 12f * u, 3.5f * u)
        path.cubicTo(7.3f * u, 3.5f * u, 3.5f * u, 7.3f * u, 3.5f * u, 12f * u)
        path.cubicTo(3.5f * u, 16.7f * u, 7.3f * u, 20.5f * u, 12f * u, 20.5f * u)
        path.cubicTo(15.7f * u, 20.5f * u, 18.8f * u, 18.3f * u, 20f * u, 15f * u)
        path.moveTo(20f * u, 3.8f * u)
        path.lineTo(20f * u, 9f * u)
        path.lineTo(14.8f * u, 9f * u)
        rotate(angle) {
            drawPath(path, tint, style = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Smooth morph between Play triangle and Pause bars (`460 ms`). */
@Composable
fun PlayPauseMorphIcon(
    playing: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val t by animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase)),
        label = "play-pause",
    )
    val left = remember { Path() }
    val right = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        left.reset()
        left.moveTo(lerpF(7f, 6f, t) * u, lerpF(4.5f, 4.5f, t) * u)
        left.lineTo(lerpF(13f, 10f, t) * u, lerpF(8.2f, 4.5f, t) * u)
        left.lineTo(lerpF(13f, 10f, t) * u, lerpF(15.8f, 19.5f, t) * u)
        left.lineTo(lerpF(7f, 6f, t) * u, lerpF(19.5f, 19.5f, t) * u)
        left.close()

        right.reset()
        right.moveTo(lerpF(13f, 14f, t) * u, lerpF(8.2f, 4.5f, t) * u)
        right.lineTo(lerpF(19.5f, 18f, t) * u, lerpF(12f, 4.5f, t) * u)
        right.lineTo(lerpF(19.5f, 18f, t) * u, lerpF(12f, 19.5f, t) * u)
        right.lineTo(lerpF(13f, 14f, t) * u, lerpF(15.8f, 19.5f, t) * u)
        right.close()

        drawPath(left, tint)
        drawPath(right, tint)
    }
}

/** Four gently breathing equalizer bars for active TTS or audiobook playback. */
@Composable
fun AudioWaveIcon(
    active: Boolean = true,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val wave = if (active && repeatingMotionEnabled()) {
        rememberInfiniteTransition(label = "audio-wave").animateFloat(
            0f, (2.0 * PI).toFloat(),
            infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
            label = "wave-phase",
        )
    } else null
    val offsets = remember { floatArrayOf(0f, 1.3f, 2.5f, 3.7f) }
    val rest = remember { floatArrayOf(0.35f, 0.72f, 0.52f, 0.30f) }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val base = wave?.value ?: 0f
        val barW = 2.6f * u
        for (i in 0..3) {
            val hFrac = if (active && wave != null) {
                0.24f + 0.62f * (0.5f + 0.5f * sin(base + offsets[i]))
            } else rest[i]
            val h = 16f * u * hFrac
            val x = (4.2f + i * 4.4f) * u
            val y = (size.height - h) / 2f
            drawRoundRect(tint, topLeft = Offset(x, y), size = Size(barW, h), cornerRadius = CornerRadius(barW / 2f))
        }
    }
}

/** Smooth 90° morph from Search magnifier to Close cross (`460 ms`). */
@Composable
fun SearchCloseMorphIcon(
    isClose: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val t by animateFloatAsState(
        targetValue = if (isClose) 1f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase)),
        label = "search-close",
    )
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        rotate(90f * t) {
            if (t < 0.99f) {
                drawCircle(
                    color = tint.copy(alpha = 1f - t),
                    radius = 7.1f * u * (1f - 0.3f * t),
                    center = Offset(10.4f * u, 10.4f * u),
                    style = Stroke(STROKE * u),
                )
            }
            val aStart = Offset(lerpF(15.5f, 5.5f, t) * u, lerpF(15.5f, 5.5f, t) * u)
            val aEnd = Offset(lerpF(20.8f, 18.5f, t) * u, lerpF(20.8f, 18.5f, t) * u)
            drawLine(tint, aStart, aEnd, STROKE * u, StrokeCap.Round)
            if (t > 0.01f) {
                val bStart = Offset(18.5f * u, 5.5f * u)
                val bEnd = Offset(5.5f * u, 18.5f * u)
                drawLine(tint.copy(alpha = t), bStart, bEnd, STROKE * u, StrokeCap.Round)
            }
        }
    }
}

/** Two filter sliders that glide smoothly when [active] toggles or [trigger] increments (`480 ms`). */
@Composable
fun FilterAdjustIcon(
    active: Boolean,
    modifier: Modifier = Modifier,
    trigger: Int = 0,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val baseT by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = motionSpec(tween(460, easing = YomuMotion.IconEase)),
        label = "filter-adjust",
    )
    val nudge = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (!reduce && trigger > 0) {
            nudge.snapTo(0f)
            nudge.animateTo(1f, tween(440, easing = LinearEasing))
        }
    }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val kick = if (nudge.value >= 1f) 0f else 0.42f * velvetGesture(nudge.value, 0.2f) * (if (active) -1f else 1f)
        val t = (baseT + kick).coerceIn(0f, 1f)
        val topX = lerpF(8.5f, 15.5f, t) * u
        val botX = lerpF(15.5f, 8.5f, t) * u
        val r = 2.4f * u
        // top rail
        drawLine(tint, Offset(3f * u, 7.5f * u), Offset(topX - r, 7.5f * u), STROKE * u, StrokeCap.Round)
        drawCircle(tint, r, Offset(topX, 7.5f * u), style = Stroke(STROKE * u))
        drawLine(tint, Offset(topX + r, 7.5f * u), Offset(21f * u, 7.5f * u), STROKE * u, StrokeCap.Round)
        // bottom rail
        drawLine(tint, Offset(3f * u, 16.5f * u), Offset(botX - r, 16.5f * u), STROKE * u, StrokeCap.Round)
        drawCircle(tint, r, Offset(botX, 16.5f * u), style = Stroke(STROKE * u))
        drawLine(tint, Offset(botX + r, 16.5f * u), Offset(21f * u, 16.5f * u), STROKE * u, StrokeCap.Round)
    }
}

/** Smooth 180° rotating sort direction arrow (`460 ms`). */
@Composable
fun SortDirectionIcon(
    ascending: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val angle by animateFloatAsState(
        targetValue = if (ascending) 180f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase)),
        label = "sort-direction",
    )
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        rotate(angle) {
            drawLine(tint, Offset(12f * u, 4.5f * u), Offset(12f * u, 19.5f * u), STROKE * u, StrokeCap.Round)
            drawLine(tint, Offset(6.5f * u, 14f * u), Offset(12f * u, 19.5f * u), STROKE * u, StrokeCap.Round)
            drawLine(tint, Offset(17.5f * u, 14f * u), Offset(12f * u, 19.5f * u), STROKE * u, StrokeCap.Round)
        }
    }
}

/** Eye icon with an animated diagonal slash for hidden/incognito states (`460 ms`). */
@Composable
fun VisibilitySlashIcon(
    hidden: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val t by animateFloatAsState(
        targetValue = if (hidden) 1f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase)),
        label = "visibility-slash",
    )
    val eye = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        eye.reset()
        eye.moveTo(2.5f * u, 12f * u)
        eye.quadraticTo(12f * u, 3.5f * u, 21.5f * u, 12f * u)
        eye.quadraticTo(12f * u, 20.5f * u, 2.5f * u, 12f * u)
        eye.close()
        drawPath(eye, tint.copy(alpha = 1f - 0.3f * t), style = Stroke(STROKE * u, join = StrokeJoin.Round))
        drawCircle(tint.copy(alpha = 1f - 0.4f * t), radius = 3f * u, style = Stroke(STROKE * u))
        if (t > 0.01f) {
            drawLine(
                color = tint,
                start = Offset(4f * u, 4f * u),
                end = Offset(lerpF(4f, 20f, t) * u, lerpF(4f, 20f, t) * u),
                strokeWidth = STROKE * u,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** Bell icon with gentle damped swing from the top pivot (`680 ms`). */
@Composable
fun BellSwingIcon(
    trigger: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val phase = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (!reduce && trigger > 0) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(YomuMotion.ICON_SPIN_MS, easing = LinearEasing))
        }
    }
    val bell = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val swing = if (phase.value >= 1f) 0f else 18f * sin(phase.value * 3f * PI.toFloat()) * (1f - phase.value)
        rotate(swing, pivot = Offset(12f * u, 3.5f * u)) {
            bell.reset()
            bell.moveTo(5f * u, 17f * u)
            bell.lineTo(19f * u, 17f * u)
            bell.lineTo(17.5f * u, 15f * u)
            bell.lineTo(17.5f * u, 10f * u)
            bell.cubicTo(17.5f * u, 6.2f * u, 15.2f * u, 3.8f * u, 12f * u, 3.8f * u)
            bell.cubicTo(8.8f * u, 3.8f * u, 6.5f * u, 6.2f * u, 6.5f * u, 10f * u)
            bell.lineTo(6.5f * u, 15f * u)
            bell.close()
            drawPath(bell, tint, style = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(tint, Offset(10f * u, 20f * u), Offset(14f * u, 20f * u), STROKE * u, StrokeCap.Round)
        }
    }
}

/** Copy icon that smoothly fades its sheets into a drawn checkmark (`460 ms`). */
@Composable
fun CopyCheckIcon(
    copied: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val t by animateFloatAsState(
        targetValue = if (copied) 1f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase)),
        label = "copy-check",
    )
    val backPath = remember { Path() }
    val checkPath = remember { Path() }
    val segment = remember { Path() }
    val measure = remember { PathMeasure() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (t < 0.99f) {
            val alpha = 1f - t
            drawRoundRect(
                tint.copy(alpha = alpha),
                topLeft = Offset(8.5f * u, 8.5f * u),
                size = Size(11f * u, 12f * u),
                cornerRadius = CornerRadius(2f * u),
                style = stroke,
            )
            backPath.reset()
            backPath.moveTo(5.5f * u, 15.5f * u)
            backPath.lineTo(5.5f * u, 5.5f * u)
            backPath.quadraticTo(5.5f * u, 3.5f * u, 7.5f * u, 3.5f * u)
            backPath.lineTo(15f * u, 3.5f * u)
            drawPath(backPath, tint.copy(alpha = alpha), style = stroke)
        }
        if (t > 0.01f) {
            checkPath.reset()
            checkPath.moveTo(4f * u, 12.2f * u)
            checkPath.lineTo(9.3f * u, 17.5f * u)
            checkPath.lineTo(20f * u, 6.5f * u)
            measure.setPath(checkPath, false)
            segment.reset()
            measure.getSegment(0f, measure.length * t, segment, true)
            drawPath(segment, tint, style = stroke)
        }
    }
}

/** Trash icon whose lid smoothly lifts and tilts when [open] is true (`460 ms`). */
@Composable
fun DeleteLidIcon(
    open: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val t by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase)),
        label = "delete-lid",
    )
    val bodyPath = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        rotate(-20f * t, pivot = Offset(4f * u, 6f * u)) {
            translate(top = -1.6f * u * t) {
                drawLine(tint, Offset(3.5f * u, 6f * u), Offset(20.5f * u, 6f * u), STROKE * u, StrokeCap.Round)
                drawLine(tint, Offset(9f * u, 6f * u), Offset(9f * u, 3.5f * u), STROKE * u, StrokeCap.Round)
                drawLine(tint, Offset(9f * u, 3.5f * u), Offset(15f * u, 3.5f * u), STROKE * u, StrokeCap.Round)
                drawLine(tint, Offset(15f * u, 3.5f * u), Offset(15f * u, 6f * u), STROKE * u, StrokeCap.Round)
            }
        }
        bodyPath.reset()
        bodyPath.moveTo(5.5f * u, 7f * u)
        bodyPath.lineTo(6.4f * u, 18.5f * u)
        bodyPath.quadraticTo(6.6f * u, 21f * u, 8.8f * u, 21f * u)
        bodyPath.lineTo(15.2f * u, 21f * u)
        bodyPath.quadraticTo(17.4f * u, 21f * u, 17.6f * u, 18.5f * u)
        bodyPath.lineTo(18.5f * u, 7f * u)
        drawPath(bodyPath, tint, style = stroke)
        drawLine(tint, Offset(10f * u, 10.5f * u), Offset(10f * u, 17f * u), STROKE * u, StrokeCap.Round)
        drawLine(tint, Offset(14f * u, 10.5f * u), Offset(14f * u, 17f * u), STROKE * u, StrokeCap.Round)
    }
}

/** Smooth 180° rotating expand chevron (`460 ms`, [YomuMotion.IconEase]). */
@Composable
fun ExpandChevronIcon(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val angle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase)),
        label = "expand-chevron",
    )
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        rotate(angle) {
            drawLine(tint, Offset(6f * u, 9.5f * u), Offset(12f * u, 15.5f * u), STROKE * u, StrokeCap.Round)
            drawLine(tint, Offset(18f * u, 9.5f * u), Offset(12f * u, 15.5f * u), STROKE * u, StrokeCap.Round)
        }
    }
}

/**
 * Heart icon that fills smoothly from bottom tip upward (`460 ms`) with a velvet pulse on add,
 * matching the TitleScreen "In library" concept in YOMU_LIQUID_MOTION.md.
 */
@Composable
fun HeartFillAnimatedIcon(
    filled: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val fill by animateFloatAsState(
        targetValue = if (filled) 1f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase)),
        label = "heart-fill",
    )
    val pulse = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    val prev = remember { booleanArrayOf(filled) }
    LaunchedEffect(filled, reduce) {
        val added = filled && !prev[0]
        prev[0] = filled
        if (reduce || !added) {
            pulse.snapTo(1f)
            burst.snapTo(1f)
            return@LaunchedEffect
        }
        coroutineScope {
            launch {
                pulse.snapTo(0.84f)
                pulse.animateTo(1.22f, tween(170, easing = YomuMotion.IconEase))
                pulse.animateTo(1f, tween(290, easing = YomuMotion.IconEase))
            }
            launch {
                burst.snapTo(0f)
                burst.animateTo(1f, tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase))
            }
        }
    }
    val heart = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val b = burst.value
        if (b > 0.01f && b < 0.99f) {
            val dotAlpha = (1f - b) * (b * 3f).coerceAtMost(1f)
            val dist = lerpF(6.5f, 11.4f, b) * u
            val dotR = lerpF(1.35f, 0.45f, b) * u
            for (k in 0 until 6) {
                val rad = (k * 60f - 30f) * (PI / 180.0)
                val cx = center.x + cos(rad).toFloat() * dist
                val cy = center.y + sin(rad).toFloat() * dist
                drawCircle(tint.copy(alpha = tint.alpha * dotAlpha), radius = dotR, center = Offset(cx, cy))
            }
        }
        heart.reset()
        heart.moveTo(12f * u, 20.4f * u)
        heart.cubicTo(6.2f * u, 16.4f * u, 3f * u, 12.6f * u, 3f * u, 8.6f * u)
        heart.cubicTo(3f * u, 5.4f * u, 5.5f * u, 3.4f * u, 8.2f * u, 3.4f * u)
        heart.cubicTo(10f * u, 3.4f * u, 11.3f * u, 4.4f * u, 12f * u, 5.7f * u)
        heart.cubicTo(12.7f * u, 4.4f * u, 14f * u, 3.4f * u, 15.8f * u, 3.4f * u)
        heart.cubicTo(18.5f * u, 3.4f * u, 21f * u, 5.4f * u, 21f * u, 8.6f * u)
        heart.cubicTo(21f * u, 12.6f * u, 17.8f * u, 16.4f * u, 12f * u, 20.4f * u)
        heart.close()
        val s = pulse.value
        scale(s, s, pivot = center) {
            if (fill > 0.01f) {
                clipPath(heart) {
                    val topY = lerpF(21f * u, 2.5f * u, fill)
                    drawRect(tint, topLeft = Offset(0f, topY), size = Size(size.width, size.height - topY))
                }
            }
            drawPath(heart, tint, style = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/**
 * Four tiles that separate, tilt subtly mid-flight, and morph into two horizontal list rows (`460 ms`).
 * Implements the Grid/List choreography from YOMU_LIQUID_MOTION.md.
 */
@Composable
fun GridListMorphIcon(
    isGrid: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val t by animateFloatAsState(
        targetValue = if (isGrid) 0f else 1f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase)),
        label = "grid-list-morph",
    )
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val midTwist = sin(t * PI.toFloat()) * 14f
        // Top-left tile -> Top row left bar
        val tlX = lerpF(3.5f, 3.5f, t) * u
        val tlY = lerpF(3.5f, 6f, t) * u
        val tlW = lerpF(7f, 17f, t) * u
        val tlH = lerpF(7f, 4f, t) * u
        rotate(-midTwist, pivot = Offset(tlX + tlW / 2f, tlY + tlH / 2f)) {
            drawRoundRect(tint, Offset(tlX, tlY), Size(tlW, tlH), CornerRadius(2f * u), style = stroke)
        }
        // Bottom-left tile -> Bottom row bar
        val blX = lerpF(3.5f, 3.5f, t) * u
        val blY = lerpF(13.5f, 14f, t) * u
        val blW = lerpF(7f, 17f, t) * u
        val blH = lerpF(7f, 4f, t) * u
        rotate(midTwist, pivot = Offset(blX + blW / 2f, blY + blH / 2f)) {
            drawRoundRect(tint, Offset(blX, blY), Size(blW, blH), CornerRadius(2f * u), style = stroke)
        }
        // Right two tiles merge/fade out cleanly as the left tiles expand into full rows
        val rightAlpha = (1f - t * 1.45f).coerceIn(0f, 1f)
        if (rightAlpha > 0.01f) {
            val spread = t * 2.5f * u
            rotate(midTwist, pivot = Offset(17f * u, 7f * u)) {
                drawRoundRect(
                    tint.copy(alpha = tint.alpha * rightAlpha),
                    Offset(13.5f * u + spread, 3.5f * u),
                    Size(7f * u, 7f * u),
                    CornerRadius(2f * u),
                    style = stroke,
                )
            }
            rotate(-midTwist, pivot = Offset(17f * u, 17f * u)) {
                drawRoundRect(
                    tint.copy(alpha = tint.alpha * rightAlpha),
                    Offset(13.5f * u + spread, 13.5f * u),
                    Size(7f * u, 7f * u),
                    CornerRadius(2f * u),
                    style = stroke,
                )
            }
        }
    }
}

/** Crossing shuffle arrows that swap heights smoothly when [trigger] increments (`460 ms`). */
@Composable
fun ShuffleAnimatedIcon(
    trigger: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val phase = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (!reduce && trigger > 0) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(YomuMotion.ICON_MORPH_MS, easing = LinearEasing))
        }
    }
    val upper = remember { Path() }
    val lower = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val g = velvetGesture(phase.value, 0.22f)
        val yA = lerpF(7f, 17f, g * 0.55f) * u
        val yB = lerpF(17f, 7f, g * 0.55f) * u
        upper.reset()
        upper.moveTo(3.5f * u, yA)
        upper.lineTo(8.5f * u, yA)
        upper.lineTo(15.5f * u, yB)
        upper.lineTo(20.5f * u, yB)
        drawPath(upper, tint, style = stroke)
        // Arrowhead 1
        drawLine(tint, Offset(17.5f * u, yB - 3f * u), Offset(20.5f * u, yB), STROKE * u, StrokeCap.Round)
        drawLine(tint, Offset(17.5f * u, yB + 3f * u), Offset(20.5f * u, yB), STROKE * u, StrokeCap.Round)

        lower.reset()
        lower.moveTo(3.5f * u, yB)
        lower.lineTo(8.5f * u, yB)
        lower.lineTo(15.5f * u, yA)
        lower.lineTo(20.5f * u, yA)
        drawPath(lower, tint, style = stroke)
        // Arrowhead 2
        drawLine(tint, Offset(17.5f * u, yA - 3f * u), Offset(20.5f * u, yA), STROKE * u, StrokeCap.Round)
        drawLine(tint, Offset(17.5f * u, yA + 3f * u), Offset(20.5f * u, yA), STROKE * u, StrokeCap.Round)
    }
}

/**
 * Speedometer icon matching yomu-motion.html Concept 03: stationary dial arc,
 * needle rotates `-42°` as the speed capsule opens (`380 ms`).
 */
@Composable
fun SpeedometerAnimatedIcon(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val angle by animateFloatAsState(
        targetValue = if (expanded) -42f else 0f,
        animationSpec = motionSpec(tween(380, easing = YomuMotion.IconEase)),
        label = "speedometer-needle",
    )
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(3f * u, 6f * u),
            size = Size(18f * u, 18f * u),
            style = stroke,
        )
        rotate(angle, pivot = Offset(12f * u, 17f * u)) {
            drawLine(tint, Offset(12f * u, 17f * u), Offset(17.2f * u, 11f * u), STROKE * u, StrokeCap.Round)
        }
        drawCircle(tint, radius = 1.4f * u, center = Offset(12f * u, 17f * u))
    }
}

/** Crosshair icon whose 4 ticks converge toward the center on tap (`420 ms`). */
@Composable
fun TargetConvergeIcon(
    trigger: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val phase = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (!reduce && trigger > 0) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(420, easing = LinearEasing))
        }
    }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val g = velvetGesture(phase.value, 0.18f)
        val inset = 2.0f * u * g
        drawCircle(tint, radius = 6.5f * u, center = center, style = Stroke(STROKE * u))
        drawCircle(tint, radius = (2.1f + 0.5f * g) * u, center = center)
        // 4 ticks converging inward
        drawLine(tint, Offset(12f * u, 2.5f * u + inset), Offset(12f * u, 5.5f * u + inset), STROKE * u, StrokeCap.Round)
        drawLine(tint, Offset(12f * u, 21.5f * u - inset), Offset(12f * u, 18.5f * u - inset), STROKE * u, StrokeCap.Round)
        drawLine(tint, Offset(2.5f * u + inset, 12f * u), Offset(5.5f * u + inset, 12f * u), STROKE * u, StrokeCap.Round)
        drawLine(tint, Offset(21.5f * u - inset, 12f * u), Offset(18.5f * u - inset, 12f * u), STROKE * u, StrokeCap.Round)
    }
}

/** Three TOC lines that gently spread apart on tap (`380 ms`). */
@Composable
fun TocSpreadIcon(
    trigger: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val phase = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (!reduce && trigger > 0) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(380, easing = LinearEasing))
        }
    }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val spread = 2.0f * u * velvetGesture(phase.value, 0.2f)
        val ys = floatArrayOf(7f * u - spread, 12f * u, 17f * u + spread)
        val ends = floatArrayOf(20f * u, 18f * u, 15.5f * u)
        for (i in 0..2) {
            drawCircle(tint, radius = 1.2f * u, center = Offset(4.5f * u, ys[i]))
            drawLine(tint, Offset(8.5f * u, ys[i]), Offset(ends[i], ys[i]), STROKE * u, StrokeCap.Round)
        }
    }
}

/** Gear icon whose outer teeth spin smoothly on tap while the center ring stays anchored (`440 ms`). */
@Composable
fun SettingsGearSpinIcon(
    trigger: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val phase = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (!reduce && trigger > 0) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(440, easing = LinearEasing))
        }
    }
    val teeth = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val angle = -36f * velvetGesture(phase.value, 0.2f)
        teeth.reset()
        teeth.moveTo(10f * u, 3f * u)
        teeth.lineTo(14f * u, 3f * u)
        teeth.lineTo(14.8f * u, 5.5f * u)
        teeth.lineTo(17f * u, 6.4f * u)
        teeth.lineTo(19.5f * u, 5.4f * u)
        teeth.lineTo(21.4f * u, 8.6f * u)
        teeth.lineTo(19.5f * u, 10.7f * u)
        teeth.lineTo(19.5f * u, 13.3f * u)
        teeth.lineTo(21.4f * u, 15.4f * u)
        teeth.lineTo(19.5f * u, 18.6f * u)
        teeth.lineTo(17f * u, 17.6f * u)
        teeth.lineTo(14.8f * u, 18.5f * u)
        teeth.lineTo(14f * u, 21f * u)
        teeth.lineTo(10f * u, 21f * u)
        teeth.lineTo(9.2f * u, 18.5f * u)
        teeth.lineTo(7f * u, 17.6f * u)
        teeth.lineTo(4.5f * u, 18.6f * u)
        teeth.lineTo(2.6f * u, 15.4f * u)
        teeth.lineTo(4.5f * u, 13.3f * u)
        teeth.lineTo(4.5f * u, 10.7f * u)
        teeth.lineTo(2.6f * u, 8.6f * u)
        teeth.lineTo(4.5f * u, 5.4f * u)
        teeth.lineTo(7f * u, 6.4f * u)
        teeth.lineTo(9.2f * u, 5.5f * u)
        teeth.close()
        rotate(angle) {
            drawPath(teeth, tint, style = stroke)
        }
        drawCircle(tint, radius = 3.2f * u, center = center, style = stroke)
    }
}

/** Checkmark that smoothly draws its stroke via PathMeasure (`380 ms`, [YomuMotion.IconEase]). */
@Composable
fun AnimatedCheckIcon(
    visible: Boolean = true,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val progress = remember(reduce) { Animatable(if (visible && reduce) 1f else 0f) }
    LaunchedEffect(visible, reduce) {
        val target = if (visible) 1f else 0f
        if (reduce) {
            progress.snapTo(target)
        } else {
            progress.animateTo(target, tween(380, easing = YomuMotion.IconEase))
        }
    }
    val checkPath = remember { Path() }
    val segment = remember { Path() }
    val measure = remember { PathMeasure() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val p = progress.value
        if (p <= 0.01f) return@Canvas
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        checkPath.reset()
        checkPath.moveTo(4f * u, 12.2f * u)
        checkPath.lineTo(9.3f * u, 17.5f * u)
        checkPath.lineTo(20f * u, 6.5f * u)
        measure.setPath(checkPath, false)
        segment.reset()
        measure.getSegment(0f, measure.length * p, segment, true)
        drawPath(segment, tint, style = stroke)
    }
}

/** Push-pin icon that tilts upright, dips into place and fills smoothly when [pinned] toggles (`460 ms`). */
@Composable
fun PinTiltIcon(
    pinned: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val t by animateFloatAsState(
        targetValue = if (pinned) 1f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.ICON_MORPH_MS, easing = YomuMotion.IconEase)),
        label = "pin-tilt",
    )
    val dip = remember { Animatable(1f) }
    val prev = remember { booleanArrayOf(pinned) }
    LaunchedEffect(pinned) {
        val changed = prev[0] != pinned
        prev[0] = pinned
        if (reduce || !changed) {
            dip.snapTo(1f)
            return@LaunchedEffect
        }
        dip.snapTo(0f)
        dip.animateTo(1f, tween(440, easing = LinearEasing))
    }
    val head = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val angle = lerpF(38f, 0f, t)
        val dy = (if (pinned) 1.8f else -1.2f) * u * velvetGesture(dip.value, 0.2f)
        rotate(angle, pivot = Offset(12f * u, 14f * u)) {
            translate(top = dy) {
                head.reset()
                head.moveTo(8f * u, 4.5f * u)
                head.lineTo(16f * u, 4.5f * u)
                head.lineTo(15f * u, 10.5f * u)
                head.lineTo(17.5f * u, 13.5f * u)
                head.lineTo(6.5f * u, 13.5f * u)
                head.lineTo(9f * u, 10.5f * u)
                head.close()
                if (t > 0.01f) {
                    drawPath(head, tint.copy(alpha = tint.alpha * t))
                }
                drawPath(head, tint, style = stroke)
                drawLine(tint, Offset(12f * u, 13.5f * u), Offset(12f * u, 20.5f * u), STROKE * u, StrokeCap.Round)
            }
        }
    }
}

/** Curved Undo / Redo arrow that arcs gently on tap (`420 ms`). */
@Composable
fun UndoRedoArrowIcon(
    redo: Boolean,
    trigger: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val phase = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (!reduce && trigger > 0) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(420, easing = LinearEasing))
        }
    }
    val arc = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val dir = if (redo) 1f else -1f
        val swing = dir * 24f * velvetGesture(phase.value, 0.22f)
        rotate(swing, pivot = Offset(12f * u, 14f * u)) {
            if (redo) {
                arc.reset()
                arc.moveTo(19.5f * u, 9.5f * u)
                arc.lineTo(10.5f * u, 9.5f * u)
                arc.cubicTo(6.2f * u, 9.5f * u, 4f * u, 12f * u, 4f * u, 15.2f * u)
                arc.cubicTo(4f * u, 17.8f * u, 6.2f * u, 19.5f * u, 9f * u, 19.5f * u)
                drawPath(arc, tint, style = stroke)
                drawLine(tint, Offset(15.5f * u, 5.5f * u), Offset(19.5f * u, 9.5f * u), STROKE * u, StrokeCap.Round)
                drawLine(tint, Offset(15.5f * u, 13.5f * u), Offset(19.5f * u, 9.5f * u), STROKE * u, StrokeCap.Round)
            } else {
                arc.reset()
                arc.moveTo(4.5f * u, 9.5f * u)
                arc.lineTo(13.5f * u, 9.5f * u)
                arc.cubicTo(17.8f * u, 9.5f * u, 20f * u, 12f * u, 20f * u, 15.2f * u)
                arc.cubicTo(20f * u, 17.8f * u, 17.8f * u, 19.5f * u, 15f * u, 19.5f * u)
                drawPath(arc, tint, style = stroke)
                drawLine(tint, Offset(8.5f * u, 5.5f * u), Offset(4.5f * u, 9.5f * u), STROKE * u, StrokeCap.Round)
                drawLine(tint, Offset(8.5f * u, 13.5f * u), Offset(4.5f * u, 9.5f * u), STROKE * u, StrokeCap.Round)
            }
        }
    }
}

/** Padlock whose shackle lifts smoothly when unlocked and latches shut when [locked] (`400 ms`). */
@Composable
fun LockLatchIcon(
    locked: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val t by animateFloatAsState(
        targetValue = if (locked) 1f else 0f,
        animationSpec = motionSpec(tween(400, easing = YomuMotion.IconEase)),
        label = "lock-latch",
    )
    val bump = remember { Animatable(1f) }
    val prev = remember { booleanArrayOf(locked) }
    LaunchedEffect(locked) {
        val changed = prev[0] != locked
        prev[0] = locked
        if (reduce || !changed) {
            bump.snapTo(1f)
            return@LaunchedEffect
        }
        bump.snapTo(0f)
        bump.animateTo(1f, tween(380, easing = LinearEasing))
    }
    val shackle = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val openLift = (1f - t) * 2.4f * u
        val openSwing = (1f - t) * -18f
        val bodyDy = (if (locked) 1.0f else -0.8f) * u * velvetGesture(bump.value, 0.2f)
        translate(top = bodyDy) {
            // Shackle pivoting around its left stem
            rotate(openSwing, pivot = Offset(8.5f * u, 10.5f * u)) {
                translate(top = -openLift) {
                    shackle.reset()
                    shackle.moveTo(8.5f * u, 11f * u)
                    shackle.lineTo(8.5f * u, 7.8f * u)
                    shackle.cubicTo(8.5f * u, 5.2f * u, 10f * u, 3.8f * u, 12f * u, 3.8f * u)
                    shackle.cubicTo(14f * u, 3.8f * u, 15.5f * u, 5.2f * u, 15.5f * u, 7.8f * u)
                    shackle.lineTo(15.5f * u, lerpF(9.2f, 11f, t) * u)
                    drawPath(shackle, tint, style = stroke)
                }
            }
            // Body
            drawRoundRect(
                color = tint,
                topLeft = Offset(5.5f * u, 11f * u),
                size = Size(13f * u, 9.5f * u),
                cornerRadius = CornerRadius(2.4f * u),
                style = stroke,
            )
            // Keyhole dot
            drawCircle(tint, radius = lerpF(1.1f, 1.5f, t) * u, center = Offset(12f * u, 15.6f * u))
        }
    }
}

/** Auto-scroll cue that morphs smoothly between double downward chevrons and active pause bars (`440 ms`). */
@Composable
fun AutoScrollIcon(
    active: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val t by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = motionSpec(tween(440, easing = YomuMotion.IconEase)),
        label = "auto-scroll-morph",
    )
    val drift = if (active && repeatingMotionEnabled()) {
        rememberInfiniteTransition(label = "auto-scroll-drift").animateFloat(
            0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Reverse), label = "drift",
        )
    } else null
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (t < 0.99f) {
            val a = 1f - t
            val shift = t * 2f * u
            // Top chevron
            drawLine(tint.copy(alpha = tint.alpha * a), Offset(7f * u, (7.5f + shift) * u), Offset(12f * u, (12f + shift) * u), STROKE * u, StrokeCap.Round)
            drawLine(tint.copy(alpha = tint.alpha * a), Offset(17f * u, (7.5f + shift) * u), Offset(12f * u, (12f + shift) * u), STROKE * u, StrokeCap.Round)
            // Bottom chevron
            drawLine(tint.copy(alpha = tint.alpha * a), Offset(7f * u, (13f + shift) * u), Offset(12f * u, (17.5f + shift) * u), STROKE * u, StrokeCap.Round)
            drawLine(tint.copy(alpha = tint.alpha * a), Offset(17f * u, (13f + shift) * u), Offset(12f * u, (17.5f + shift) * u), STROKE * u, StrokeCap.Round)
        }
        if (t > 0.01f) {
            val pulse = 1f + 0.06f * ((drift?.value ?: 0.5f) - 0.5f)
            scale(pulse, pulse, pivot = center) {
                val halfH = lerpF(2f, 6.5f, t) * u
                drawLine(tint.copy(alpha = tint.alpha * t), Offset(8.5f * u, center.y - halfH), Offset(8.5f * u, center.y + halfH), STROKE * 1.25f * u, StrokeCap.Round)
                drawLine(tint.copy(alpha = tint.alpha * t), Offset(15.5f * u, center.y - halfH), Offset(15.5f * u, center.y + halfH), STROKE * 1.25f * u, StrokeCap.Round)
            }
        }
    }
}

/** Search magnifier that gently tilts and pulses on tap (`420 ms`). */
@Composable
fun SearchLensNudgeIcon(
    trigger: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val phase = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (!reduce && trigger > 0) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(420, easing = LinearEasing))
        }
    }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val g = velvetGesture(phase.value, 0.22f)
        rotate(-14f * g, pivot = Offset(10.4f * u, 10.4f * u)) {
            scale(1f + 0.08f * g, 1f + 0.08f * g, pivot = Offset(10.4f * u, 10.4f * u)) {
                drawCircle(tint, radius = 7.1f * u, center = Offset(10.4f * u, 10.4f * u), style = Stroke(STROKE * u))
                drawLine(tint, Offset(15.5f * u, 15.5f * u), Offset(20.8f * u, 20.8f * u), STROKE * u, StrokeCap.Round)
            }
        }
    }
}

/** Three stacked layers whose top & bottom planes gently separate on tap (`420 ms`). */
@Composable
fun LayersSpreadIcon(
    trigger: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val phase = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (!reduce && trigger > 0) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(420, easing = LinearEasing))
        }
    }
    val topPlane = remember { Path() }
    val midPlane = remember { Path() }
    val botPlane = remember { Path() }
    Canvas(modifier.size(24.dp).a11y(contentDescription)) {
        val u = size.minDimension / GRID
        val stroke = Stroke(STROKE * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val spread = 1.8f * u * velvetGesture(phase.value, 0.2f)
        topPlane.reset()
        topPlane.moveTo(12f * u, 3.8f * u - spread)
        topPlane.lineTo(20.5f * u, 8.2f * u - spread)
        topPlane.lineTo(12f * u, 12.6f * u - spread)
        topPlane.lineTo(3.5f * u, 8.2f * u - spread)
        topPlane.close()
        drawPath(topPlane, tint, style = stroke)

        midPlane.reset()
        midPlane.moveTo(3.5f * u, 12.5f * u)
        midPlane.lineTo(12f * u, 16.9f * u)
        midPlane.lineTo(20.5f * u, 12.5f * u)
        drawPath(midPlane, tint, style = stroke)

        botPlane.reset()
        botPlane.moveTo(3.5f * u, 16.5f * u + spread)
        botPlane.lineTo(12f * u, 20.9f * u + spread)
        botPlane.lineTo(20.5f * u, 16.5f * u + spread)
        drawPath(botPlane, tint, style = stroke)
    }
}
