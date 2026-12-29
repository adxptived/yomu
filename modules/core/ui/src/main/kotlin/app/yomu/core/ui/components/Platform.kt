package app.yomu.core.ui.components

import android.animation.ValueAnimator
import android.view.animation.LinearInterpolator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.yomu.core.common.ScreenErrors
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shared element support: NavHost provides both scopes, screens use [Modifier.sharedCover]. */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

// Dialogs and popups inherit composition locals but have a separate coordinate space.
internal val LocalGlassOverlayView = staticCompositionLocalOf<android.view.View?> { null }

/** One overlay per window, outside scrolling, shape and fade masks. */
@Composable
fun GlassOverlayHost(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    SharedTransitionLayout(modifier) {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this,
            LocalGlassOverlayView provides LocalView.current,
            LocalGlassSurfaces provides remember { GlassSurfaceGroup() },
            LocalGlassContacts provides remember { linkedSetOf<GlassContact>() },
            LocalNavAnimatedScope provides null,
            content = content,
        )
    }
}

@Composable
fun GlassDialogWindow(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest, properties) { GlassOverlayHost(content = content) }
}

@Composable
fun GlassPopupWindow(
    popupPositionProvider: PopupPositionProvider,
    onDismissRequest: () -> Unit,
    properties: PopupProperties,
    content: @Composable () -> Unit,
) {
    Popup(popupPositionProvider, onDismissRequest, properties) {
        GlassOverlayHost(Modifier.padding(vertical = 10.dp), content)
    }
}

val LocalNavAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Whether the shared elements below may take part in a transition (1.9.0). False in a top-level tab that stays
 * composed while another one is on screen: its covers must not fly in from where they would be. A state read only when
 * a transition looks for its elements, so switching tabs does not recompose the covers.
 */
val LocalSharedElementsEnabled = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(true) }

@Composable
fun Modifier.sharedCover(key: String): Modifier {
    if (LocalReduceMotion.current) return this
    val shared = LocalSharedTransitionScope.current ?: return this
    val anim = LocalNavAnimatedScope.current ?: return this
    val enabled = LocalSharedElementsEnabled.current
    val config = remember(enabled) {
        object : SharedTransitionScope.SharedContentConfig {
            override val SharedTransitionScope.SharedContentState.isEnabled: Boolean get() = enabled.value
        }
    }
    return with(shared) {
        this@sharedCover.sharedElement(
            rememberSharedContentState("cover-$key", config),
            anim,
            boundsTransform = { _, _ -> tween(YomuMotion.SCREEN_ENTER_MS, easing = YomuMotion.ScreenEase) },
        )
    }
}

/** Haptics that respect the user setting. */
val LocalHapticsEnabled = staticCompositionLocalOf { true }

/** [perform] is the strong "something was saved" buzz; the others are lighter, for toggles, steps and thresholds. */
interface Haptic {
    fun perform()
    fun tick() = Unit
    fun confirm() = perform()
    fun toggle(on: Boolean) = tick()
}

@Composable
fun rememberHaptic(): Haptic {
    val enabled = LocalHapticsEnabled.current
    val h = LocalHapticFeedback.current
    return remember(enabled, h) {
        object : Haptic {
            private fun play(type: HapticFeedbackType) { if (enabled) h.performHapticFeedback(type) }
            override fun perform() = play(HapticFeedbackType.LongPress)
            override fun tick() = play(HapticFeedbackType.SegmentTick)
            override fun confirm() = play(HapticFeedbackType.Confirm)
            override fun toggle(on: Boolean) = play(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        }
    }
}

/** One-time hints ("tap on a word", manga tap zones). Backed by the settings store in the app. */
interface HintStore {
    suspend fun isShown(key: String): Boolean
    suspend fun markShown(key: String)
}

val LocalHintStore = staticCompositionLocalOf<HintStore?> { null }

/**
 * [after]: shown only once that hint has been dismissed, so a screen never stacks several hints at once.
 * Automatically dismisses after [autoDismissMs] with a bottom countdown progress bar matching [YomuSnackbar].
 */
@Composable
fun OneTimeHint(
    key: String,
    text: String,
    modifier: Modifier = Modifier,
    after: String? = null,
    autoDismissMs: Long = 7_500L,
) {
    val store = LocalHintStore.current ?: return
    val reduceMotion = LocalReduceMotion.current
    var visible by remember(store, key, after) { mutableStateOf(false) }
    var remaining by remember(store, key, after) { mutableFloatStateOf(1f) }
    val scope = rememberCoroutineScope()
    fun dismiss() {
        if (!visible) return
        visible = false
        scope.launch(ScreenErrors) { store.markShown(key) }
    }
    LaunchedEffect(store, key, after) {
        visible = !store.isShown(key) && (after == null || store.isShown(after))
    }
    LaunchedEffect(visible, autoDismissMs) {
        if (!visible || autoDismissMs <= 0L) return@LaunchedEffect
        delay(autoDismissMs)
        dismiss()
    }
    DisposableEffect(visible, reduceMotion, autoDismissMs) {
        if (visible && !reduceMotion && autoDismissMs > 0L) {
            remaining = 1f
            val animator = ValueAnimator.ofFloat(1f, 0f).apply {
                duration = autoDismissMs
                interpolator = LinearInterpolator()
                addUpdateListener { remaining = it.animatedValue as Float }
                start()
            }
            onDispose { animator.cancel() }
        } else {
            onDispose {}
        }
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(220, easing = GlassEase)),
        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(180, easing = GlassEase)),
    ) {
        val colors = MaterialTheme.colorScheme
        val hintShape = MaterialTheme.shapes.large
        Box(
            Modifier
                .padding(horizontal = Dimens.l, vertical = Dimens.s)
                .fillMaxWidth()
                .glassFinish(GlassFinishRole.Dock, hintShape, GlassBackdrop.Solid)
                .clip(hintShape)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.got_it), onClick = ::dismiss),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(start = Dimens.l, end = Dimens.m, top = Dimens.m, bottom = Dimens.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text, Modifier.weight(1f).padding(end = Dimens.m), color = colors.onSurface, style = MaterialTheme.typography.bodyMedium)
                Icon(ActionIcons.Close, null, Modifier.size(20.dp), tint = colors.primary)
            }
            if (autoDismissMs > 0L) {
                val trackColor = colors.onSurface.copy(alpha = 0.08f)
                val progressColor = colors.primary.copy(alpha = 0.78f)
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .drawBehind {
                            drawRect(color = trackColor)
                            val fraction = (if (reduceMotion) 1f else remaining).coerceIn(0f, 1f)
                            if (fraction > 0f) {
                                drawRect(
                                    color = progressColor,
                                    size = Size(size.width * fraction, size.height),
                                )
                            }
                        },
                )
            }
        }
    }
}
