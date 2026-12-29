package app.yomu.ui

import app.yomu.core.ui.components.LocalAnimatedDock
import app.yomu.BuildConfig
import android.app.Activity
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.AppLockController
import app.yomu.MainViewModel
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassOverlayHost
import app.yomu.core.ui.components.HintStore
import app.yomu.core.ui.components.LauncherIcons
import app.yomu.core.ui.components.LocalCoverAccentEnabled
import app.yomu.core.ui.components.LocalHapticsEnabled
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.LocalHintStore
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.LocalLauncherIcons
import app.yomu.core.ui.components.LocalRadialDrag
import app.yomu.core.ui.components.LocalRadialLabelMode
import app.yomu.core.ui.components.LocalDimTopBars
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.RadialWheelLabelMode
import app.yomu.core.ui.theme.ThemeReveal
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.domain.model.RadialLabelStyle
import app.yomu.feature.settings.AppLockScreen
import app.yomu.navigation.LocalHomeEntering
import app.yomu.navigation.YomuNavigation
import kotlinx.coroutines.flow.combine

private data class AppUiState(
    val incognito: Boolean = false,
    val paperPress: Boolean = true,
    val coverAccent: Boolean = false,
    val radialDrag: Boolean = true,
    val radialLabelStyle: RadialLabelStyle = RadialLabelStyle.SHORT,
)

/** Theme, global locals, onboarding, the navigation shell and the app lock overlay. */
@Composable
fun YomuRoot(viewModel: MainViewModel, lock: AppLockController, hints: HintStore, launcherIcons: LauncherIcons? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val locked by lock.locked.collectAsStateWithLifecycle()
    val whatsNew by viewModel.whatsNew.collectAsStateWithLifecycle()
    val crash by viewModel.crash.collectAsStateWithLifecycle()
    val hideCovers by viewModel.hideCovers.collectAsStateWithLifecycle()
    val uiStateFlow = remember(viewModel.settings) {
        combine(
            viewModel.settings.incognito.flow,
            viewModel.settings.paperPressIndicationEnabled.flow,
            viewModel.settings.coverAccentColors.flow,
            viewModel.settings.radialDrag.flow,
            viewModel.settings.radialLabelStyle.flow,
        ) { incognito, paperPress, coverAccent, radialDrag, radialLabelStyle ->
            AppUiState(
                incognito = incognito,
                paperPress = paperPress,
                coverAccent = coverAccent,
                radialDrag = radialDrag,
                radialLabelStyle = radialLabelStyle,
            )
        }
    }
    val uiState by uiStateFlow.collectAsStateWithLifecycle(initialValue = AppUiState())
    val radialLabelMode = when (uiState.radialLabelStyle) {
        RadialLabelStyle.SHORT -> RadialWheelLabelMode.SHORT
        RadialLabelStyle.ICONS_ONLY -> RadialWheelLabelMode.ICONS_ONLY
        RadialLabelStyle.FULL -> RadialWheelLabelMode.FULL
    }
    // Android's own "Remove animations" (animator duration scale 0) is respected next to the app setting.
    val systemReduceMotion = rememberSystemReduceMotion()
    val s = state ?: return
    val startupChecked by viewModel.startupChecked.collectAsStateWithLifecycle()
    app.yomu.core.ui.components.StartupFrame(
        when {
            locked == true -> "locked"
            locked == false && !s.onboardingDone -> "onboarding"
            else -> null
        },
    )
    val reduceMotion = s.reduceMotion || systemReduceMotion
    YomuTheme(s.theme.copy(paperPressEnabled = uiState.paperPress), reduceMotionOverride = reduceMotion) {
        val view = LocalView.current
        val lightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f
        // Reapply only when the app theme changes. A reader can override the icon tone for its paper.
        DisposableEffect(view, lightBackground) {
            val controller = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
            val previous = controller?.isAppearanceLightStatusBars
            controller?.isAppearanceLightStatusBars = lightBackground
            onDispose { if (previous != null) controller.isAppearanceLightStatusBars = previous }
        }
        CompositionLocalProvider(
            app.yomu.core.ui.components.LocalReportLibraryFrame provides (locked == false && startupChecked && s.onboardingDone),
            LocalHapticsEnabled provides s.haptics,
            LocalHideCovers provides hideCovers,
            LocalIncognito provides uiState.incognito,
            LocalHintStore provides hints,
            LocalLauncherIcons provides launcherIcons,
            LocalDimTopBars provides s.dimTopBars,
            LocalReduceMotion provides reduceMotion,
            LocalAnimatedDock provides (BuildConfig.BUILD_TYPE != "planQa" ||
                (view.context as? Activity)?.intent?.getBooleanExtra("dockBaseline", false) != true),
            LocalCoverAccentEnabled provides uiState.coverAccent,
            LocalRadialDrag provides uiState.radialDrag,
            LocalRadialLabelMode provides radialLabelMode,
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                var showReveal by rememberSaveable { mutableStateOf(true) }
                val launchProgress = remember { Animatable(if (showReveal && !reduceMotion) 0f else 1f) }
                LaunchedEffect(showReveal, reduceMotion) {
                    if (!showReveal || reduceMotion) {
                        launchProgress.snapTo(1f)
                    } else if (launchProgress.value < 1f) {
                        launchProgress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 360f))
                    }
                }
                val themeTrigger = Triple(s.theme.mode, s.theme.amoled, s.theme.accent to s.theme.customColor)
                ThemeReveal(
                    triggerKey = themeTrigger,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        val handoff = updateTransition(s.onboardingDone, label = "onboarding-handoff")
                        handoff.AnimatedContent(
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                val p = launchProgress.value
                                if (p < 1f) {
                                    val sc = 0.965f + 0.035f * p
                                    scaleX = sc
                                    scaleY = sc
                                    alpha = 0.72f + 0.28f * p
                                }
                            },
                            transitionSpec = {
                                if (reduceMotion) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else if (targetState) {
                                    // Draw the incoming home once at its final size. Only the opaque
                                    // welcome screen above it needs to fade to reveal the destination.
                                    (EnterTransition.None togetherWith
                                        (fadeOut(tween(280, easing = GlassEase)) +
                                            scaleOut(tween(280, easing = GlassEase), targetScale = 0.985f)))
                                        .apply { targetContentZIndex = -1f }
                                } else {
                                    fadeIn(tween(220, easing = GlassEase)) togetherWith fadeOut(tween(180, easing = GlassEase))
                                }
                            },
                        ) { done ->
                            val isCurrent = done == s.onboardingDone
                            Box(
                                if (isCurrent) {
                                    Modifier.fillMaxSize()
                                } else {
                                    Modifier.fillMaxSize().clearAndSetSemantics {}.pointerInput(done) {
                                        awaitPointerEventScope {
                                            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                        }
                                    }
                                },
                            ) {
                                GlassOverlayHost {
                                    if (done) {
                                        CompositionLocalProvider(LocalHomeEntering provides !handoff.currentState) {
                                            YomuNavigation(viewModel, reduceMotion, s.navLabels, s.navTabs)
                                        }
                                    } else {
                                        OnboardingScreen(viewModel.settings, onDone = viewModel::finishOnboarding)
                                    }
                                }
                            }
                        }
                        when (locked) {
                            true -> Box(
                                Modifier.fillMaxSize().pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                                    }
                                },
                            ) {
                                // Never draw content from the underlying window over the lock screen.
                                GlassOverlayHost {
                                    AppLockScreen(viewModel.settings, onUnlocked = lock::unlock)
                                }
                            }
                            // Settings not read yet: cover the content instead of flashing it.
                            null -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
                            false -> Unit
                        }
                        YomuRevealOverlay(
                            visible = showReveal && !reduceMotion,
                            onFinished = { showReveal = false },
                        )
                    }
                }
                val report = crash
                when {
                    !s.onboardingDone || locked != false -> Unit
                    // The crash first: the list of news waits until the next start or until the dialog is closed.
                    report != null -> CrashReportDialog(report, onDismiss = viewModel::dismissCrash)
                    whatsNew.isNotEmpty() -> WhatsNewSheet(whatsNew, onDismiss = viewModel::dismissWhatsNew)
                }
            }
        }
    }
}

/**
 * Android's animator duration scale, observed while the app runs: when it is 0 (Developer options → "Remove
 * animations", or a device that turns them off in battery saver) decorative motion is skipped exactly like the app's
 * own "Reduce motion" setting. The value can change without leaving the screen.
 */
@Composable
internal fun rememberSystemReduceMotion(): Boolean {
    val context = LocalContext.current
    var reduce by remember { mutableStateOf(readSystemReduceMotion(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduce = readSystemReduceMotion(context)
            }
        }
        val resolver = context.contentResolver
        runCatching { resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer) }
        onDispose { runCatching { resolver.unregisterContentObserver(observer) } }
    }
    return reduce
}

private fun readSystemReduceMotion(context: android.content.Context): Boolean =
    runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
