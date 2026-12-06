package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.yomu.core.ui.components.ConnectedActionButtons
import app.yomu.core.ui.components.ExpressiveDialog
import app.yomu.core.ui.components.ExpressiveMenu
import app.yomu.core.ui.components.ExpressiveMenuItem
import app.yomu.core.ui.components.ExpressiveSlider
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.PaperPressIndication
import app.yomu.core.ui.components.connectedLeadingShape
import app.yomu.core.ui.components.connectedTrailingShape
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeReveal
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.reader.BookmarkRibbon
import app.yomu.ui.YomuRevealOverlay
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class ExpressiveUiScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun yomuThemeBindsPaperPressIndication() {
        var bound = false
        compose.setContent {
            YomuTheme(ThemeConfig(paperPressEnabled = true)) {
                bound = LocalIndication.current is PaperPressIndication
            }
        }
        compose.runOnIdle { assertTrue(bound) }
    }

    @Test
    fun expressiveMenuAndDialogInvokeActionsAndLocalizedClose() {
        var menuClicked = false
        var dismissed = false
        val menuOpen = mutableStateOf(true)
        val dialogOpen = mutableStateOf(true)
        compose.setContent {
            YomuTheme {
                ExpressiveMenu(
                    expanded = menuOpen.value,
                    onDismissRequest = { menuOpen.value = false },
                    items = listOf(ExpressiveMenuItem("Action One") { menuClicked = true }),
                )
                ExpressiveDialog(
                    visible = dialogOpen.value,
                    title = "Dialog Title",
                    onDismissRequest = { dismissed = true; dialogOpen.value = false },
                ) {
                    Text("Body copy")
                }
            }
        }
        compose.onNodeWithText("Dialog Title").assertIsDisplayed()
        compose.onNodeWithText("Body copy").assertIsDisplayed()
        compose.onNodeWithText("Action One").performClick()
        assertTrue(menuClicked)

        compose.onNodeWithContentDescription("Close").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun connectedActionButtonsAndExpressiveSliderPreserveIndependentActions() {
        var readClicked = false
        var editClicked = false
        val sliderValue = mutableStateOf(0.5f)
        compose.setContent {
            YomuTheme {
                Column {
                    ConnectedActionButtons {
                        Button(onClick = { readClicked = true }, shape = connectedLeadingShape) { Text("Read") }
                        FilledTonalButton(onClick = { editClicked = true }, shape = connectedTrailingShape) { Text("Edit") }
                    }
                    ExpressiveSlider(
                        value = sliderValue.value,
                        onValueChange = { sliderValue.value = it },
                        valueRange = 0f..1f,
                        valueLabel = { "${(it * 100).toInt()}%" },
                        modifier = Modifier,
                    )
                }
            }
        }
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNode(hasStateDescription("50%")).assertIsDisplayed()
        assertTrue(readClicked && editClicked)
    }

    @Test
    fun bookmarkRibbonAndRevealOverlaysRespectReduceMotion() {
        var finished = false
        val bookmarked = mutableStateOf(true)
        compose.setContent {
            YomuTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    ThemeReveal(triggerKey = 1, color = Color.Magenta, reduceMotion = true) {
                        BookmarkRibbon(bookmarked = bookmarked.value, color = Color.Red, label = "Bookmark ribbon")
                    }
                    YomuRevealOverlay(visible = true) { finished = true }
                }
            }
        }
        compose.onNodeWithContentDescription("Bookmark ribbon").assertIsDisplayed()
        compose.runOnIdle { assertTrue(finished) }
        compose.runOnUiThread { bookmarked.value = false }
        compose.waitForIdle()
    }
}
