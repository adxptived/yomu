package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import app.yomu.core.ui.components.QuickActionMenu
import app.yomu.core.ui.components.QuickMenuItem
import app.yomu.domain.model.QuickMenuStyle
import app.yomu.domain.model.SelectionAction
import app.yomu.domain.model.SelectionActionConfig
import app.yomu.feature.annotations.SelectionMenu
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ReaderSelectionMenuTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun listCommandReceivesActiveSelection() = assertHighlightUsesActiveSelection(QuickMenuStyle.LIST)

    @Test
    fun radialCommandReceivesActiveSelection() = assertHighlightUsesActiveSelection(QuickMenuStyle.RADIAL)

    @Test
    @Config(qualifiers = "w360dp-h480dp-xhdpi")
    fun rtlListMenuClampsStaleAnchorAndReturnsFocusAfterOutsideTap() {
        val open = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OutlinedTextField(value = "Search", onValueChange = {})
                if (open.value) {
                    QuickActionMenu(
                        radial = false,
                        anchor = Offset(9_000f, 9_000f),
                        items = listOf(QuickMenuItem("select", Icons.Filled.Check, "Select") {}),
                        onDismiss = { open.value = false },
                    )
                }
            }
        }
        val field = compose.onNode(hasSetTextAction())
        field.performClick().assertIsFocused()
        compose.runOnIdle { open.value = true }
        val menuItem = hasText("Select") and hasClickAction()
        val item = compose.onNode(menuItem)
        item.assertIsDisplayed()
        compose.onNode(isPopup() and hasAnyDescendant(menuItem)).performTouchInput { click(Offset(10f, 10f)) }
        item.assertDoesNotExist()
        field.assertIsFocused()
    }

    private fun assertHighlightUsesActiveSelection(style: QuickMenuStyle) {
        var selection: String? = "Selected passage"
        var highlighted: String? = null
        compose.setContent {
            SelectionMenu(
                style = style,
                anchor = Rect(160f, 170f, 250f, 200f),
                actions = listOf(SelectionActionConfig(SelectionAction.HIGHLIGHT, enabled = true)),
                customActions = emptyList(),
                currentColor = null,
                onHighlight = { _, _ -> highlighted = selection },
                onAction = {},
                onCustom = {},
                onDelete = null,
                onDismiss = { selection = null },
            )
        }
        compose.onNode(hasText("Highlight") and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals("Selected passage", highlighted) }
    }
}
