package app.yomu.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch

private val SnackbarShape = RoundedCornerShape(22.dp)
private const val DISMISS_DISTANCE_FRACTION = 0.30f
private const val DISMISS_VELOCITY_PX = 900f

/** Floating glass snackbar host matching the app's glass dock and menus. */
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

/** Floating dark/light glass snackbar card styled with [GlassFinishRole.Menu], swipeable left/right to dismiss. */
@Composable
fun YomuSnackbar(
    data: SnackbarData,
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
    surfaceModifier: Modifier = Modifier,
) {
    val finishBackdrop = backdrop?.let { GlassBackdrop.Capture(it) } ?: GlassBackdrop.Solid
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    var widthPx by remember { mutableFloatStateOf(0f) }
    var dismissing by remember { mutableStateOf(false) }
    val dragState = rememberDraggableState { delta ->
        if (!dismissing) {
            scope.launch { offsetX.snapTo(offsetX.value + delta) }
        }
    }
    val settleBackSpec = motionSpec<Float>(YomuMotion.navBarSpring())

    Surface(
        modifier = modifier
            .onSizeChanged { if (it.width > 0) widthPx = it.width.toFloat() }
            .graphicsLayer {
                translationX = offsetX.value
                val denom = widthPx.coerceAtLeast(300f) * 0.85f
                val progress = (abs(offsetX.value) / denom).coerceIn(0f, 1f)
                alpha = 1f - progress * 0.85f
            }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                enabled = !dismissing,
                onDragStopped = { velocity ->
                    if (dismissing) return@draggable
                    val threshold = widthPx.coerceAtLeast(300f) * DISMISS_DISTANCE_FRACTION
                    val shouldDismiss = abs(offsetX.value) > threshold || abs(velocity) > DISMISS_VELOCITY_PX
                    if (shouldDismiss) {
                        dismissing = true
                        if (reduceMotion) {
                            data.dismiss()
                        } else {
                            val dir = when {
                                abs(velocity) > DISMISS_VELOCITY_PX -> sign(velocity)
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
                                        initialVelocity = velocity,
                                    )
                                } finally {
                                    data.dismiss()
                                }
                            }
                        }
                    } else {
                        scope.launch {
                            offsetX.animateTo(0f, animationSpec = settleBackSpec)
                        }
                    }
                },
            )
            .padding(horizontal = Dimens.l, vertical = Dimens.s)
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
                .glassFinish(GlassFinishRole.Menu, SnackbarShape, finishBackdrop)
                .padding(horizontal = Dimens.l, vertical = Dimens.m),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Text(
                    text = data.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                data.visuals.actionLabel?.let { actionLabel ->
                    TextButton(
                        onClick = { data.performAction() },
                        contentPadding = PaddingValues(horizontal = Dimens.s, vertical = Dimens.xs),
                    ) {
                        Text(
                            text = actionLabel,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (data.visuals.withDismissAction) {
                    IconButton(onClick = { data.dismiss() }) {
                        Icon(
                            imageVector = ActionIcons.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
