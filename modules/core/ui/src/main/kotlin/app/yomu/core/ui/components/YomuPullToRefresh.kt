package app.yomu.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay

private const val PTR_MAX_VISIBLE_MS = 1_800L

/**
 * Liquid Glass pull-to-refresh container with a translucent [GlassFinishRole.Dock] capsule indicator,
 * seamless [RefreshSpinIcon] pull-to-spin transition, haptic tick on arm, immediate dismissal when
 * the user scrolls down, and a [PTR_MAX_VISIBLE_MS] visibility cap so slow sources never pin the
 * spinner over content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YomuPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    state: PullToRefreshState = rememberPullToRefreshState(),
    contentAlignment: Alignment = Alignment.TopStart,
    indicatorTopPadding: Dp = 0.dp,
    backdrop: HazeState? = null,
    indicator: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val haptic = rememberHaptic()
    val armed = remember { mutableStateOf(false) }
    var dismissedByScroll by remember { mutableStateOf(false) }
    var timedOut by remember { mutableStateOf(false) }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            dismissedByScroll = false
            timedOut = false
            delay(PTR_MAX_VISIBLE_MS)
            timedOut = true
        } else {
            dismissedByScroll = false
            timedOut = false
        }
    }

    val effectiveRefreshing = isRefreshing && !dismissedByScroll && !timedOut
    val refreshingRef = rememberUpdatedState(effectiveRefreshing)
    val scrollDismiss = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (refreshingRef.value && available.y < -6f) {
                    dismissedByScroll = true
                }
                return Offset.Zero
            }
        }
    }

    val crossed = state.distanceFraction >= 1f
    LaunchedEffect(crossed) {
        if (crossed && !armed.value) haptic.tick()
        armed.value = crossed
    }

    val resolvedIndicator: @Composable BoxScope.() -> Unit = indicator ?: {
        val fraction = state.distanceFraction.coerceIn(0f, 1.3f)
        val pulling = fraction > 0.04f && !dismissedByScroll && !timedOut
        val active = effectiveRefreshing || pulling
        val reveal by animateFloatAsState(
            targetValue = if (active) 1f else 0f,
            animationSpec = motionSpec(
                if (active) tween(180, easing = YomuMotion.IconEase)
                else tween(240, easing = YomuMotion.IconEase),
            ),
            label = "ptr-reveal",
        )
        if (reveal > 0.01f) {
            val finishBackdrop = backdrop?.let { GlassBackdrop.Capture(it) } ?: GlassBackdrop.AlreadyBlurred
            val pullProgress = if (effectiveRefreshing) 1f else fraction.coerceIn(0f, 1.15f)
            val scale = (if (effectiveRefreshing) 1f else (0.55f + 0.45f * pullProgress.coerceAtMost(1f))) *
                (0.72f + 0.28f * reveal)
            val tint = if (effectiveRefreshing || fraction >= 1f) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            }
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = indicatorTopPadding + 6.dp)
                    .graphicsLayer {
                        val pullOffsetPx = if (effectiveRefreshing) {
                            4.dp.toPx()
                        } else {
                            (pullProgress * 36.dp.toPx() - 20.dp.toPx()).coerceAtMost(24.dp.toPx())
                        }
                        translationY = pullOffsetPx - (1f - reveal) * 18.dp.toPx()
                        scaleX = scale
                        scaleY = scale
                        alpha = reveal * if (effectiveRefreshing) 1f else (pullProgress * 1.6f).coerceIn(0f, 1f)
                    }
                    .size(40.dp)
                    .glassFinish(GlassFinishRole.Dock, CircleShape, finishBackdrop),
                contentAlignment = Alignment.Center,
            ) {
                RefreshSpinIcon(
                    spinning = effectiveRefreshing,
                    tint = tint,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            if (!effectiveRefreshing) rotationZ = fraction * 220f
                        },
                )
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = effectiveRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        contentAlignment = contentAlignment,
        indicator = resolvedIndicator,
    ) {
        Box(
            modifier = Modifier.matchParentSize().nestedScroll(scrollDismiss),
            contentAlignment = contentAlignment,
            content = content,
        )
    }
}
