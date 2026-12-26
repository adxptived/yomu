package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import app.yomu.core.ui.R
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** What [FastScroller] needs from a lazy layout, so lists and grids share one implementation. */
class FastScrollTarget internal constructor(
    internal val itemCount: () -> Int,
    internal val firstVisibleIndex: () -> Int,
    internal val visibleCount: () -> Int,
    internal val isScrolling: () -> Boolean,
    internal val scrollToItem: suspend (Int) -> Unit,
) {
    internal fun scrollFraction(): Float {
        val scrollable = itemCount() - visibleCount()
        if (scrollable <= 0) return 0f
        return (firstVisibleIndex().toFloat() / scrollable).coerceIn(0f, 1f)
    }
}

@Composable
fun LazyListState.asFastScrollTarget(): FastScrollTarget = remember(this) {
    FastScrollTarget(
        { layoutInfo.totalItemsCount }, { firstVisibleItemIndex }, { layoutInfo.visibleItemsInfo.size },
        { isScrollInProgress }, { scrollToItem(it) },
    )
}

@Composable
fun LazyGridState.asFastScrollTarget(): FastScrollTarget = remember(this) {
    FastScrollTarget(
        { layoutInfo.totalItemsCount }, { firstVisibleItemIndex }, { layoutInfo.visibleItemsInfo.size },
        { isScrollInProgress }, { scrollToItem(it) },
    )
}

private val ThumbTouchHeight = 48.dp
private val ThumbTouchWidth = 32.dp
private const val MIN_SCREENS = 3
private const val HIDE_DELAY_MS = 1500L

/**
 * A draggable scroll thumb on the end edge, laid over a lazy list or grid (put it in a Box with the layout).
 * Shown while scrolling or dragging and only when the content is longer than a few screens. While dragging,
 * a bubble shows [label] for the item at the current position (null: no text).
 */
@Composable
fun FastScroller(
    target: FastScrollTarget,
    contentDescription: String,
    modifier: Modifier = Modifier,
    label: (index: Int) -> String?,
) {
    val long by remember(target) {
        derivedStateOf {
            val total = target.itemCount()
            val visible = target.visibleCount()
            visible > 0 && total > visible * MIN_SCREENS
        }
    }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var shown by remember { mutableStateOf(false) }
    val scrolling by remember(target) { derivedStateOf { target.isScrolling() } }
    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) shown = true else { delay(HIDE_DELAY_MS); shown = false }
    }
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    var trackPx by remember { mutableIntStateOf(0) }
    val thumbPx = with(LocalDensity.current) { ThumbTouchHeight.roundToPx() }
    val range = (trackPx - thumbPx).coerceAtLeast(1)

    val text = if (dragging) {
        val total = target.itemCount()
        if (total > 0) {
            val index = (dragFraction * (total - 1)).roundToInt().coerceIn(0, total - 1)
            label(index)
        } else null
    } else null

    var lastText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(text) {
        if (dragging && text != null && lastText != null && text != lastText) haptic.tick()
        lastText = text
    }

    val startLabel = stringResource(R.string.fast_scroll_start)
    val endLabel = stringResource(R.string.fast_scroll_end)
    val reduce = LocalReduceMotion.current
    Box(modifier.fillMaxHeight().onSizeChanged { trackPx = it.height }) {
        AnimatedVisibility(
            visible = long && (shown || dragging),
            enter = if (reduce) EnterTransition.None else fadeIn(tween(150, easing = GlassEase)),
            exit = if (reduce) ExitTransition.None else fadeOut(tween(100, easing = GlassEase)),
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            Row(
                Modifier.offset {
                    val f = if (dragging) dragFraction else target.scrollFraction()
                    IntOffset(0, (f * range).roundToInt())
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedVisibility(
                    visible = text != null,
                    enter = if (reduce) {
                        EnterTransition.None
                    } else {
                        fadeIn(tween(220, easing = YomuMotion.IconEase)) +
                            scaleIn(tween(240, easing = YomuMotion.IconEase), initialScale = 0.86f)
                    },
                    exit = if (reduce) {
                        ExitTransition.None
                    } else {
                        fadeOut(tween(150, easing = GlassEase)) +
                            scaleOut(tween(160, easing = GlassEase), targetScale = 0.9f)
                    },
                ) {
                    Box(
                        Modifier
                            .padding(end = 6.dp)
                            .glassFinish(GlassFinishRole.Dock, RoundedCornerShape(18.dp), GlassBackdrop.AlreadyBlurred)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
                Box(
                    Modifier
                        .size(ThumbTouchWidth, ThumbTouchHeight)
                        .semantics {
                            this.contentDescription = contentDescription
                            // A drag is unavailable to TalkBack: offer the two jumps as accessibility actions.
                            customActions = listOf(
                                CustomAccessibilityAction(startLabel) {
                                    scope.launch { target.scrollToItem(0) }
                                    true
                                },
                                CustomAccessibilityAction(endLabel) {
                                    scope.launch { target.scrollToItem((target.itemCount() - 1).coerceAtLeast(0)) }
                                    true
                                },
                            )
                        }
                        .pointerInput(target, range) {
                            detectVerticalDragGestures(
                                onDragStart = { dragFraction = target.scrollFraction(); dragging = true },
                                onDragEnd = { dragging = false },
                                onDragCancel = { dragging = false },
                            ) { change, dy ->
                                change.consume()
                                dragFraction = (dragFraction + dy / range).coerceIn(0f, 1f)
                                // The list can empty while the thumb is held (a filter, a refresh): no index to jump to.
                                val total = target.itemCount()
                                if (total <= 0) return@detectVerticalDragGestures
                                val i = (dragFraction * (total - 1)).roundToInt().coerceIn(0, total - 1)
                                scope.launch { target.scrollToItem(i) }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val thumbWidth by animateDpAsState(
                        targetValue = if (dragging) 8.dp else 6.dp,
                        animationSpec = motionSpec(tween(160, easing = GlassEase)),
                        label = "fast-thumb-width",
                    )
                    val thumbAlpha by animateFloatAsState(
                        targetValue = if (dragging) 1f else 0.7f,
                        animationSpec = motionSpec(tween(160, easing = GlassEase)),
                        label = "fast-thumb-alpha",
                    )
                    Box(
                        Modifier
                            .width(thumbWidth).height(40.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = thumbAlpha), CircleShape),
                    )
                }
            }
        }
    }
}
