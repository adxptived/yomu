package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.yomu.core.ui.components.FloatingNavBar
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.PillTab
import app.yomu.core.ui.components.PillTabRow
import app.yomu.core.ui.components.NavResumeAction
import app.yomu.core.ui.components.NavTab
import app.yomu.core.ui.components.item
import app.yomu.core.ui.theme.Accent
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w390dp-h800dp-xhdpi")
class DockScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "en-w420dp-h800dp-xhdpi")
    @OptIn(ExperimentalRoborazziApi::class)
    fun interruptedSelectionAndResume() {
        var clicks = 0
        var reduce by mutableStateOf(false)
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                CompositionLocalProvider(LocalReduceMotion provides reduce) {
                    var selected by remember { mutableIntStateOf(2) }
                    Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                        PillTabRow(
                            listOf(PillTab("2", "All"), PillTab("1", "Favorites"), PillTab("0", "Finished")),
                            selected.toString(), { selected = it.toInt() },
                        )
                        FloatingNavBar(
                            NavTab.entries.map { it.item() }, selected, false, { selected = it },
                            windowInsets = WindowInsets(0),
                            resume = NavResumeAction("Atlas", { clicks++ }, {}, progress = 0.64f),
                        )
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(500)
        captureScreenRoboImage("build/outputs/roborazzi/dock_accent_start.png")
        compose.onNodeWithText("Activity").performClick()
        compose.mainClock.advanceTimeBy(96)
        captureScreenRoboImage("build/outputs/roborazzi/dock_accent_mid.png")
        compose.onNodeWithText("Library").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("Library").assertIsSelected()
        captureScreenRoboImage("build/outputs/roborazzi/dock_accent_end.png")
        reduce = true
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Catalog").performClick()
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithText("Catalog").assertIsSelected()
        captureScreenRoboImage("build/outputs/roborazzi/dock_accent_reduced.png")
        compose.mainClock.autoAdvance = true
        compose.onNodeWithContentDescription("Continue: Atlas")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "64%"))
            .performClick()
        assertEquals(1, clicks)
    }

    @Test fun standard() = render("dock_accent_standard")

    @Test
    @Config(qualifiers = "ru-w320dp-h800dp-xhdpi")
    fun narrow() {
        RuntimeEnvironment.setFontScale(2f)
        try {
            render("dock_accent_narrow")
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun render(name: String) {
        compose.setContent {
            Column {
                listOf(
                    ThemeConfig(mode = ThemeMode.DARK),
                    ThemeConfig(mode = ThemeMode.LIGHT),
                    ThemeConfig(mode = ThemeMode.DARK, amoled = true, accent = Accent.CUSTOM, customColor = 0xFF179D80),
                ).forEach { theme ->
                    YomuTheme(theme) {
                        Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                            val items = defaultNavTabs.map { it.item() }
                            val resume = NavResumeAction("Map of the Tides", {}, {}, progress = 0.64f)
                            FloatingNavBar(items, 2, false, {}, windowInsets = WindowInsets(0), resume = resume)
                            FloatingNavBar(items, 1, true, {}, windowInsets = WindowInsets(0), resume = NavResumeAction("Online", {}, {}))
                            FloatingNavBar(items, 0, false, {}, windowInsets = WindowInsets(0))
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/$name.png")
    }
}
