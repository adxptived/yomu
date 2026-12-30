package app.yomu.core.ui.components

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Push enter transition for standard drill-down destinations (crisp fade with gentle depth scale). */
fun yomuPushEnter(rtl: Boolean, reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(tween(YomuMotion.TAB_FADE_MS, easing = YomuMotion.ScreenEase)) +
            scaleIn(tween(YomuMotion.SCREEN_ENTER_MS, easing = YomuMotion.ScreenEase), initialScale = 0.985f)
    }

/** Push exit transition for standard drill-down destinations. */
fun yomuPushExit(rtl: Boolean, reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        ExitTransition.None
    } else {
        fadeOut(tween(YomuMotion.TAB_FADE_MS, easing = YomuMotion.ScreenEase))
    }

/** Pop enter transition for returning to a parent screen, synced with predictive back. */
fun yomuPopEnter(rtl: Boolean, reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(tween(YomuMotion.TAB_FADE_MS, easing = YomuMotion.ScreenEase))
    }

/** Pop exit transition for closing a child screen, synced with predictive back. */
fun yomuPopExit(rtl: Boolean, reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        ExitTransition.None
    } else {
        fadeOut(tween(YomuMotion.TAB_FADE_MS, easing = YomuMotion.ScreenEase)) +
            scaleOut(tween(YomuMotion.SCREEN_POP_MS, easing = YomuMotion.ScreenEase), targetScale = 0.985f)
    }

/** Enter transition for cover-centric detail routes so shared-element cover flights stay clear. */
fun yomuCoverDetailEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(tween(260, easing = YomuMotion.ScreenEase)) +
            scaleIn(tween(YomuMotion.SCREEN_ENTER_MS, easing = YomuMotion.ScreenEase), initialScale = 0.97f)
    }

/** Exit transition behind cover-centric detail routes without a blank dip. */
fun yomuCoverDetailExit(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        ExitTransition.None
    } else {
        fadeOut(tween(YomuMotion.SCREEN_EXIT_MS, easing = YomuMotion.ScreenEase), targetAlpha = 0.72f)
    }

/** Pop enter transition when returning from cover-centric detail routes. */
fun yomuCoverDetailPopEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(tween(YomuMotion.SCREEN_POP_MS, easing = YomuMotion.ScreenEase), initialAlpha = 0.72f)
    }

/** Pop exit transition when closing cover-centric detail routes. */
fun yomuCoverDetailPopExit(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        ExitTransition.None
    } else {
        fadeOut(tween(240, delayMillis = 20, easing = YomuMotion.ScreenEase)) +
            scaleOut(tween(YomuMotion.SCREEN_POP_MS, easing = YomuMotion.ScreenEase), targetScale = 0.94f)
    }

/** Enter transition for immersive reading and editing routes. */
fun yomuImmersiveEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(tween(260, easing = YomuMotion.ScreenEase)) +
            scaleIn(tween(YomuMotion.SCREEN_ENTER_MS, easing = YomuMotion.ScreenEase), initialScale = 0.96f)
    }

/** Exit transition behind immersive routes. */
fun yomuImmersiveExit(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        ExitTransition.None
    } else {
        fadeOut(tween(YomuMotion.SCREEN_EXIT_MS, easing = YomuMotion.ScreenEase), targetAlpha = 0.72f)
    }

/** Pop enter transition when leaving immersive routes. */
fun yomuImmersivePopEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(tween(YomuMotion.SCREEN_POP_MS, easing = YomuMotion.ScreenEase), initialAlpha = 0.72f)
    }

/** Pop exit transition when closing immersive routes. */
fun yomuImmersivePopExit(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        ExitTransition.None
    } else {
        fadeOut(tween(240, easing = YomuMotion.ScreenEase)) +
            scaleOut(tween(YomuMotion.SCREEN_POP_MS, easing = YomuMotion.ScreenEase), targetScale = 0.95f)
    }

/** Enter transition for full-screen modal forms and matchers. */
fun yomuModalEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(tween(YomuMotion.MODAL_ENTER_MS, easing = YomuMotion.ScreenEase)) +
            scaleIn(tween(YomuMotion.MODAL_ENTER_MS, easing = YomuMotion.ScreenEase), initialScale = 0.965f)
    }

/** Exit transition behind full-screen modal forms. */
fun yomuModalExit(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        ExitTransition.None
    } else {
        fadeOut(tween(YomuMotion.MODAL_EXIT_MS, easing = YomuMotion.ScreenEase))
    }

/** Pop enter transition when returning from full-screen modal forms. */
fun yomuModalPopEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(tween(YomuMotion.MODAL_EXIT_MS, easing = YomuMotion.ScreenEase))
    }

/** Pop exit transition when closing full-screen modal forms. */
fun yomuModalPopExit(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        ExitTransition.None
    } else {
        fadeOut(tween(YomuMotion.MODAL_EXIT_MS, easing = YomuMotion.ScreenEase)) +
            scaleOut(tween(YomuMotion.MODAL_EXIT_MS, easing = YomuMotion.ScreenEase), targetScale = 0.965f)
    }

@Immutable
private data class DeckKey<T>(val value: T)

/**
 * Hierarchical section deck with directional push/pop transitions and interactive predictive back.
 * Each page owns its layout and top bar so header height changes never shift an exiting sibling.
 */
@Composable
fun <S> HierarchicalDeck(
    current: S,
    canGoBack: (S) -> Boolean,
    parentOf: (S) -> S,
    depthOf: (S) -> Int,
    onBackCommit: (S) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "hierarchical-deck",
    content: @Composable (S) -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val canBack = canGoBack(current)
    if (reduce) {
        BackHandler(enabled = canBack) {
            onBackCommit(parentOf(current))
        }
        Box(modifier.fillMaxSize()) { content(current) }
        return
    }
    val currentKey = DeckKey(current)
    val initialDepth = remember { depthOf(current) }
    val transitionState = remember { SeekableTransitionState(currentKey) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(currentKey) {
        if (transitionState.currentState != currentKey || transitionState.targetState != currentKey) {
            if (transitionState.currentState == transitionState.targetState) {
                val back = depthOf(current) < depthOf(transitionState.currentState.value)
                val duration = if (back) YomuMotion.SCREEN_POP_MS else YomuMotion.SCREEN_ENTER_MS
                val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
                if (scale <= 0f) {
                    transitionState.snapTo(currentKey)
                    return@LaunchedEffect
                }
                // Lay out the destination before starting the clock. When the first
                // database result replaces a skeleton, a single expensive frame
                // must not skip the rest of the crossfade.
                transitionState.seekTo(0f, currentKey)
                var previous = withFrameNanos { it }
                var progress = 0f
                while (progress < 1f) {
                    val now = withFrameNanos { it }
                    // A predictive back gesture has taken control of the deck.
                    if (transitionState.targetState != currentKey) return@LaunchedEffect
                    val elapsed = (now - previous).coerceAtMost(32_000_000L)
                    previous = now
                    progress += elapsed / (duration * scale * 1_000_000f)
                    if (progress < 1f) {
                        transitionState.seekTo(FastOutLinearInEasing.transform(progress), currentKey)
                    }
                }
                transitionState.snapTo(currentKey)
            } else {
                // Continue an interactive back gesture or an interrupted navigation in place.
                transitionState.animateTo(currentKey, tween(YomuMotion.BACK_SETTLE_MS, easing = GlassEase))
            }
        }
    }

    PredictiveBackHandler(enabled = canBack) { events ->
        val target = parentOf(current)
        if (target == current) return@PredictiveBackHandler
        val targetKey = DeckKey(target)
        try {
            events.collect { e ->
                transitionState.seekTo(e.progress.coerceIn(0f, 0.999f), targetKey)
            }
            onBackCommit(target)
        } catch (c: CancellationException) {
            if (scope.isActive && transitionState.targetState == targetKey) {
                withContext(NonCancellable) {
                    transitionState.animateTo(currentKey, tween(YomuMotion.BACK_SETTLE_MS, easing = GlassEase))
                }
            }
            throw c
        }
    }

    val transition = rememberTransition(transitionState, label = label)
    transition.AnimatedContent(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        transitionSpec = {
            val from = initialState.value
            val to = targetState.value
            val isBack = depthOf(to) < depthOf(from) || (canGoBack(from) && parentOf(from) == to)
            // Seek the same push/pop used by NavHost, including on predictive Back.
            val transform = if (isBack) {
                yomuPopEnter(false, reduce) togetherWith yomuPopExit(false, reduce)
            } else {
                yomuPushEnter(false, reduce) togetherWith yomuPushExit(false, reduce)
            }
            transform.apply {
                targetContentZIndex = (depthOf(to) - initialDepth).toFloat()
            }
        },
    ) { key ->
        val isCurrent = key.value == current
        Box(
            if (isCurrent) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .clearAndSetSemantics {}
                    .pointerInput(key) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    }
            },
        ) {
            content(key.value)
        }
    }
}
