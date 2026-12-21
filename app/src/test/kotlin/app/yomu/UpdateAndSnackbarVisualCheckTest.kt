package app.yomu

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.AppUpdateBadgeState
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalAppUpdateBadge
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.UpdateTopBarBadge
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.settings.AppUpdates
import app.yomu.feature.settings.ReleaseInfo
import app.yomu.feature.settings.UpdateDialog
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class UpdateAndSnackbarVisualCheckTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var settings: AppSettings
    private var updates: AppUpdates? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        settings = AppSettings(context)
    }

    @After
    fun tearDown() {
        updates?.shutdown()
        stopKoin()
    }

    @Test
    fun captureUpdateDialogScrolled() {
        val sampleNotes = """
            ### Added
            - Swipe left or right on floating notifications to dismiss them smoothly.
            - App-wide update badge in the top bar when a newer release is available.
            - Shared Telegram-style collapsible search header in Settings and Dictionary.
            - Pinned source filters and unified source/global search UI.

            ### Changed
            - Translucent blurred top bar inside the update changelog sheet.
            - Hourly update checks on app start and resume.
            - Restored catalog header collapse, compacted the Sources tab, and refined the sources rail.
            - Aligned reader, player, and browser controls with the standard top bar.
            - Refined metadata matching, navigation, and shared controls across the app.
            - Softened the crimson rim and palette for incognito glass.

            ### Fixed
            - Hidden duplicate bottom page indicator while reader controls are open.
            - Completed stability, UX, WebView transparency, and source management audit fixes.
            - Bypassed stale Gradle cache on the Release APK workflow step.
            - Fixed edge-to-edge padding on compact screens with large font scale.
        """.trimIndent()
        val release = ReleaseInfo(
            version = "3.0.4",
            notes = sampleNotes,
            pageUrl = "https://github.com/adxptived/yomu/releases/tag/v3.0.4",
            apkUrl = "https://github.com/adxptived/yomu/releases/download/v3.0.4/yomu.apk",
            apkSize = 42_500_000L,
        )
        val u = AppUpdates(context, settings, fetch = { release }, installer = {}).also { updates = it }
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        UpdateDialog(release, u)
                    }
                }
            }
        }
        compose.waitForIdle()
        // Scroll the changelog up so bullets slide right under the translucent top bar.
        compose.onNodeWithText("Hourly update checks on app start and resume.", substring = true)
            .performTouchInput {
                swipe(start = Offset(centerX, centerY), end = Offset(centerX, centerY - 600f), durationMillis = 300)
            }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/visual_update_dialog_scrolled.png")
    }

    @Test
    fun captureTopBarUpdateBadge() {
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                val backdrop = rememberHazeState()
                val badge = AppUpdateBadgeState(version = "3.0.4", onClick = {})
                CompositionLocalProvider(
                    LocalReduceMotion provides true,
                    LocalAppUpdateBadge provides badge,
                ) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .hazeSource(backdrop)
                                .padding(top = 84.dp, start = Dimens.l, end = Dimens.l),
                            verticalArrangement = Arrangement.spacedBy(Dimens.m),
                        ) {
                            repeat(6) { i ->
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(92.dp)
                                        .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large)
                                        .padding(Dimens.l),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text("Library item ${i + 1}", color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        GlassTopBarBackground(backdrop, Modifier.align(Alignment.TopCenter)) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(start = Dimens.l, end = Dimens.m, top = Dimens.m, bottom = Dimens.m),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Library",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                UpdateTopBarBadge()
                                GlassIconButton(onClick = {}) { Icon(ActionIcons.Search, "Search") }
                                GlassIconButton(onClick = {}) { Icon(ActionIcons.More, "More") }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/visual_topbar_update_badge.png")
    }

    @Test
    fun captureSnackbarRestingAndMidSwipe() {
        val hostState = SnackbarHostState()
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                LaunchedEffect(hostState) {
                    hostState.showSnackbar("Added to library (Library → Online)", withDismissAction = true)
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .testTag("root"),
                ) {
                    YomuSnackbarHost(
                        hostState = hostState,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("root").captureRoboImage("build/outputs/roborazzi/visual_snackbar_resting.png")

        // Hold finger mid-swipe to verify horizontal translation + alpha fade.
        compose.onNodeWithText("Added to library", substring = true).performTouchInput {
            down(center)
            moveBy(Offset(260f, 0f))
        }
        compose.waitForIdle()
        compose.onNodeWithTag("root").captureRoboImage("build/outputs/roborazzi/visual_snackbar_swiped.png")
        compose.onNodeWithText("Added to library", substring = true).performTouchInput { up() }
        compose.waitForIdle()
    }
}
