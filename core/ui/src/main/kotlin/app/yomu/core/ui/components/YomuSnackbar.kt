package app.yomu.core.ui.components

import android.animation.ValueAnimator
import android.view.animation.LinearInterpolator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch

private val SnackbarShape = RoundedCornerShape(26.dp)
private const val DISMISS_DISTANCE_FRACTION = 0.30f
private const val DISMISS_VERTICAL_FRACTION = 0.35f
private const val DISMISS_VELOCITY_PX = 900f
private const val DISMISS_VERTICAL_VELOCITY_PX = 650f

/** Floating translucent Liquid Glass snackbar host matching the app's floating dock and reader bars. */
@Composable
fun YomuSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
    surfaceModifier: Modifier = Modifier,
) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        key(data) {
            YomuSnackbar(data, backdrop = backdrop, surfaceModifier = surfaceModifier)
        }
    }
}

/**
 * Floating translucent Liquid Glass snackbar styled with [GlassFinishRole.Dock]
 * (real Haze capture when [backdrop] is provided, translucent [GlassBackdrop.AlreadyBlurred] otherwise),
 * swipeable in any direction (left, right, up, down) to dismiss, with a subtle bottom countdown indicator.
 */
@Composable
fun YomuSnackbar(
    data: SnackbarData,
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
    surfaceModifier: Modifier = Modifier,
    showTimeoutBar: Boolean = true,
) {
    val finishBackdrop = backdrop?.let { GlassBackdrop.Capture(it) } ?: GlassBackdrop.AlreadyBlurred
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    var widthPx by remember { mutableFloatStateOf(0f) }
    var heightPx by remember { mutableFloatStateOf(0f) }
    var dismissing by remember { mutableStateOf(false) }
    val minVerticalDismissPx = with(density) { 28.dp.toPx() }
    val minVerticalTravelPx = with(density) { 140.dp.toPx() }
    val settleBackSpec = motionSpec<Float>(YomuMotion.navBarSpring())
    val enter = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(data) {
        if (reduceMotion) enter.snapTo(1f)
        else enter.animateTo(1f, tween(YomuMotion.SNACKBAR_ENTER_MS, easing = YomuMotion.IconEase))
    }
    val timeoutDurationMs = when (data.visuals.duration) {
        SnackbarDuration.Short -> 4000
        SnackbarDuration.Long -> 10000
        SnackbarDuration.Indefinite -> 0
    }
    var remaining by remember(data) { mutableFloatStateOf(1f) }
    DisposableEffect(data, showTimeoutBar, reduceMotion, timeoutDurationMs) {
        if (showTimeoutBar && !reduceMotion && timeoutDurationMs > 0) {
            remaining = 1f
            val animator = ValueAnimator.ofFloat(1f, 0f).apply {
                duration = timeoutDurationMs.toLong()
                interpolator = LinearInterpolator()
                addUpdateListener { remaining = it.animatedValue as Float }
                start()
            }
            onDispose { animator.cancel() }
        } else {
            onDispose {}
        }
    }

    Surface(
        modifier = modifier
            .onSizeChanged {
                if (it.width > 0) widthPx = it.width.toFloat()
                if (it.height > 0) heightPx = it.height.toFloat()
            }
            .graphicsLayer {
                val e = enter.value
                translationX = offsetX.value
                translationY = (1f - e) * 24.dp.toPx() + offsetY.value
                val s = 0.94f + 0.06f * e
                scaleX = s
                scaleY = s
                val denomX = widthPx.coerceAtLeast(300f) * 0.85f
                val denomY = heightPx.coerceAtLeast(120f) * 1.6f
                val progressX = (abs(offsetX.value) / denomX).coerceIn(0f, 1f)
                val progressY = (abs(offsetY.value) / denomY).coerceIn(0f, 1f)
                val progress = maxOf(progressX, progressY)
                alpha = e * (1f - progress * 0.85f)
            }
            .pointerInput(data, dismissing, reduceMotion) {
                if (dismissing) return@pointerInput
                var lockedAxis: Orientation? = null
                var totalX = 0f
                var totalY = 0f
                val velocityTracker = VelocityTracker()
                detectDragGestures(
                    onDragStart = {
                        lockedAxis = null
                        totalX = 0f
                        totalY = 0f
                        velocityTracker.resetTracking()
                    },
                    onDragCancel = {
                        if (!dismissing) {
                            scope.launch { offsetX.animateTo(0f, animationSpec = settleBackSpec) }
                            scope.launch { offsetY.animateTo(0f, animationSpec = settleBackSpec) }
                        }
                    },
                    onDragEnd = {
                        if (dismissing) return@detectDragGestures
                        val velocity = velocityTracker.calculateVelocity()
                        when (lockedAxis) {
                            Orientation.Horizontal -> {
                                val threshold = widthPx.coerceAtLeast(300f) * DISMISS_DISTANCE_FRACTION
                                val shouldDismiss = abs(offsetX.value) > threshold || abs(velocity.x) > DISMISS_VELOCITY_PX
                                if (shouldDismiss) {
                                    dismissing = true
                                    if (reduceMotion) {
                                        data.dismiss()
                                    } else {
                                        val dir = when {
                                            abs(velocity.x) > DISMISS_VELOCITY_PX -> sign(velocity.x)
                                            offsetX.value != 0f -> sign(offsetX.value)
                                            else -> 1f
                                        }
                                        val target = dir * widthPx.coerceAtLeast(600f)
                                        scope.launch {
                                            try {
                                                offsetX.animateTo(
                                                    targetValue = target,
                                                    animationSpec = tween(
                                                        durationMillis = 180,
                                                        easing = YomuMotion.EmphasizedAccelerate,
                                                    ),
                                                    initialVelocity = velocity.x,
                                                )
                                            } finally {
                                                data.dismiss()
                                            }
                                        }
                                    }
                                } else {
                                    scope.launch { offsetX.animateTo(0f, animationSpec = settleBackSpec) }
                                }
                            }
                            Orientation.Vertical -> {
                                val threshold = maxOf(heightPx * DISMISS_VERTICAL_FRACTION, minVerticalDismissPx)
                                val shouldDismiss = abs(offsetY.value) > threshold || abs(velocity.y) > DISMISS_VERTICAL_VELOCITY_PX
                                if (shouldDismiss) {
                                    dismissing = true
                                    if (reduceMotion) {
                                        data.dismiss()
                                    } else {
                                        val dir = when {
                                            abs(velocity.y) > DISMISS_VERTICAL_VELOCITY_PX -> sign(velocity.y)
                                            offsetY.value != 0f -> sign(offsetY.value)
                                            else -> 1f
                                        }
                                        val target = dir * maxOf(heightPx * 2.2f, minVerticalTravelPx)
                                        scope.launch {
                                            try {
                                                offsetY.animateTo(
                                                    targetValue = target,
                                                    animationSpec = tween(
                                                        durationMillis = 180,
                                                        easing = YomuMotion.EmphasizedAccelerate,
                                                    ),
                                                    initialVelocity = velocity.y,
                                                )
                                            } finally {
                                                data.dismiss()
                                            }
                                        }
                                    }
                                } else {
                                    scope.launch { offsetY.animateTo(0f, animationSpec = settleBackSpec) }
                                }
                            }
                            null -> Unit
                        }
                    },
                    onDrag = { change, dragAmount ->
                        if (dismissing) return@detectDragGestures
                        change.consume()
                        totalX += dragAmount.x
                        totalY += dragAmount.y
                        velocityTracker.addPosition(change.uptimeMillis, Offset(totalX, totalY))
                        if (lockedAxis == null) {
                            lockedAxis = if (abs(dragAmount.x) >= abs(dragAmount.y)) {
                                Orientation.Horizontal
                            } else {
                                Orientation.Vertical
                            }
                        }
                        when (lockedAxis) {
                            Orientation.Horizontal -> scope.launch { offsetX.snapTo(offsetX.value + dragAmount.x) }
                            Orientation.Vertical -> scope.launch { offsetY.snapTo(offsetY.value + dragAmount.y) }
                            null -> Unit
                        }
                    },
                )
            }
            .padding(horizontal = Dimens.l, vertical = Dimens.xs)
            .widthIn(max = 520.dp)
            .fillMaxWidth(),
        shape = SnackbarShape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box(
            modifier = surfaceModifier
                .glassFinish(GlassFinishRole.Dock, SnackbarShape, finishBackdrop),
        ) {
            Column(Modifier.fillMaxWidth()) {
                val hasTrailing = data.visuals.actionLabel != null || data.visuals.withDismissAction
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(
                            start = 18.dp,
                            end = if (hasTrailing) 8.dp else 18.dp,
                            top = 4.dp,
                            bottom = if (showTimeoutBar && !reduceMotion && timeoutDurationMs > 0) 2.dp else 4.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Text(
                        text = data.visuals.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                    )
                    data.visuals.actionLabel?.let { actionLabel ->
                        YomuTextButton(
                            onClick = { data.performAction() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            contentColor = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    if (data.visuals.withDismissAction) {
                        val closeInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = closeInteraction,
                                    indication = glassIndication(),
                                    role = Role.Button,
                                    onClick = { data.dismiss() },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = ActionIcons.Close,
                                contentDescription = stringResource(R.string.close),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                if (showTimeoutBar && !reduceMotion && timeoutDurationMs > 0) {
                    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                    val progressColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, bottom = 5.dp)
                            .height(2.dp)
                            .drawBehind {
                                val radius = CornerRadius(size.height / 2f, size.height / 2f)
                                drawRoundRect(color = trackColor, cornerRadius = radius)
                                val fraction = remaining.coerceIn(0f, 1f)
                                if (fraction > 0f) {
                                    drawRoundRect(
                                        color = progressColor,
                                        size = Size(size.width * fraction, size.height),
                                        cornerRadius = radius,
                                    )
                                }
                            },
                    )
                }
            }
        }
    }
}
