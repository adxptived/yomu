package app.yomu

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.PathInterpolator
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.HintStore
import app.yomu.core.ui.components.KeyBus
import app.yomu.core.ui.components.LauncherIcons
import app.yomu.core.ui.components.WebViewLocaleFix
import app.yomu.ui.YomuRoot
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * The only activity. The launcher starts it through one of the activity-aliases in the manifest (one per launcher
 * icon, see [AppLauncherIcons]); the classic alias keeps the pre-1.7.0 name `app.yomu.MainActivity`.
 */
class YomuActivity : AppCompatActivity() {
    private val viewModel: MainViewModel by viewModel()
    private val lock: AppLockController by inject()
    private val settings: AppSettings by inject()
    private val hints: HintStore by inject()
    private val launcherIcons: LauncherIcons by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartMs = SystemClock.elapsedRealtime()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            app.yomu.core.common.traceWork("Yomu.settings.ready") { viewModel.state.first { it != null } }
        }
        splashScreen.setKeepOnScreenCondition {
            val ready = viewModel.state.value != null && lock.locked.value != null
            !ready && (SystemClock.elapsedRealtime() - splashStartMs) < SPLASH_TIMEOUT_MS
        }
        splashScreen.setOnExitAnimationListener { provider ->
            val scale = runCatching {
                Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            }.getOrDefault(1f)
            if (scale == 0f || viewModel.state.value?.reduceMotion == true) {
                provider.remove()
                return@setOnExitAnimationListener
            }
            val interp = PathInterpolator(0.22f, 0.62f, 0.24f, 1f)
            val anims = mutableListOf<Animator>(
                ObjectAnimator.ofFloat(provider.view, View.ALPHA, 1f, 0f).apply {
                    duration = 110L
                    interpolator = interp
                },
            )
            runCatching { provider.iconView }.getOrNull()?.let { icon ->
                anims += ObjectAnimator.ofFloat(icon, View.SCALE_X, 1f, 1.12f).apply {
                    duration = 100L
                    interpolator = interp
                }
                anims += ObjectAnimator.ofFloat(icon, View.SCALE_Y, 1f, 1.12f).apply {
                    duration = 100L
                    interpolator = interp
                }
                anims += ObjectAnimator.ofFloat(icon, View.ALPHA, 1f, 0f).apply {
                    duration = 90L
                    interpolator = interp
                }
            }
            AnimatorSet().apply {
                playTogether(anims)
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = provider.remove()
                    override fun onAnimationCancel(animation: Animator) = provider.remove()
                })
                start()
            }
        }
        WebViewLocaleFix.applicationLocalesProvider = { AppCompatDelegate.getApplicationLocales() }
        WebViewLocaleFix.captureInitial(this)
        // Reopening from the recent apps list delivers the old intent again: the shared file or notification was handled then.
        val fromHistory = intent?.flags?.and(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (savedInstanceState == null && !fromHistory) viewModel.handleIntent(intent)

        // Cover the first frame until the persisted privacy settings have loaded.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                // FLAG_SECURE is on while the app lock is showing too: the recent-apps thumbnail and screenshots
                // must not show the library behind the lock overlay.
                combine(
                    settings.secureScreen.flow,
                    lock.locked.filterNotNull(),
                    settings.incognito.flow,
                ) { secure, locked, incognito -> secure || locked || incognito }
                    .distinctUntilChanged()
                    .collect { hide ->
                        if (hide) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hide)
                    }
            }
        }
        setContent { YomuRoot(viewModel, lock, hints, launcherIcons) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.handleIntent(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        WebViewLocaleFix.restoreIfReset(this)
    }

    /** Volume keys turn pages while the reader asks for it; page-turner and D-pad keys follow the same bus. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (KeyBus.onVolume(up = keyCode == KeyEvent.KEYCODE_VOLUME_UP)) return true
        }
        when (app.yomu.domain.reader.ReaderKeys.action(keyCode, KeyBus.rtl)) {
            app.yomu.domain.reader.ReaderKeyAction.NEXT -> if (KeyBus.onPage(forward = true)) return true
            app.yomu.domain.reader.ReaderKeyAction.PREVIOUS -> if (KeyBus.onPage(forward = false)) return true
            app.yomu.domain.reader.ReaderKeyAction.IGNORE -> Unit
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) && KeyBus.volumeHandler != null) return true
        // A page key that was consumed on the way down must not also reach the platform on the way up.
        if (KeyBus.pageHandler != null && app.yomu.domain.reader.ReaderKeys.action(keyCode, KeyBus.rtl) != app.yomu.domain.reader.ReaderKeyAction.IGNORE) return true
        return super.onKeyUp(keyCode, event)
    }

    private companion object {
        const val SPLASH_TIMEOUT_MS = 1_500L
    }
}
