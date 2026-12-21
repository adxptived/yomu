package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.CancelableSearchField
import app.yomu.core.ui.components.ChipItem
import app.yomu.core.ui.components.FilterChipsRow
import androidx.compose.ui.test.assertIsDisplayed
import app.yomu.core.ui.components.FloatingNavBar
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassOverlayHost
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.HeaderMotion
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.NavItem
import app.yomu.core.ui.components.NavResumeAction
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SearchTransition
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.catalog.TitleTags
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi")
class TitleGlassScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val theme = ThemeConfig(mode = ThemeMode.DARK)
    private val longTag = "An unusually long title tag about mapping the currents under a frozen winter sea"
    private val tags = listOf("Winter sea", "  WINTER   SEA ", longTag) + (1..110).map { "Chart series $it" }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun shot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun compactTagPreviewOnlyExposesTwoRowsAndTheSheetIsSearchable() {
        compose.setContent {
            YomuTheme(theme) {
                LazyColumn(Modifier.fillMaxSize().testTag("title")) {
                    item { Text("Map of the Tides", Modifier.padding(16.dp)) }
                    item { TitleTags(tags) }
                    items(20) { Text("Chapter ${it + 1}", Modifier.fillMaxWidth().padding(16.dp)) }
                }
            }
        }
        compose.onAllNodesWithText("Winter sea").assertCountEquals(1)
        compose.onNodeWithText("Chart series 1").assertDoesNotExist()
        compose.onNodeWithText("Chapter 1").assertExists()
        shot("title_tags_compact")
        compose.onNodeWithText("All tags (112)").performClick()
        shot("title_tags_fullscreen")
        compose.onNode(hasSetTextAction()).performTextReplacement("series 110")
        compose.onNodeWithText("Chart series 110").assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement("mapping the currents")
        // One ellipsized label behind the modal, one wrapping row in the sheet.
        compose.onAllNodesWithText(longTag).assertCountEquals(2)
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Chapter 1").assertExists()
        compose.onNodeWithTag("title").performScrollToNode(hasText("Chapter 20"))
    }

    @Test
    fun pinnedSearchRetainsFocusAndReservesTheSameInsetWhenScrollingBothWays() {
        val offset = mutableStateOf(0)
        val motion = HeaderMotion(64.dp) { offset.value }
        val focus = FocusRequester()
        compose.setContent {
            YomuTheme(theme) {
                Column(Modifier.testTag("header").then(motion.reserveInset())) {
                    Box(motion.fadingTitle().height(64.dp)) { Text("Settings") }
                    var query by remember { mutableStateOf("") }
                    SearchField(query, { query = it }, "Search settings", focusRequester = focus)
                }
            }
        }
        compose.runOnIdle { focus.requestFocus() }
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("Winter")
        val start = field.getUnclippedBoundsInRoot().top
        val header = compose.onNodeWithTag("header")
        val height = header.getUnclippedBoundsInRoot().bottom
        for (distance in listOf(32, 64, 128, 16, 0)) {
            compose.runOnIdle { offset.value = with(compose.density) { distance.dp.roundToPx() } }
            val top = field.assertIsFocused().getUnclippedBoundsInRoot().top
            assertEquals(start - distance.coerceAtMost(64).dp, top)
            assertEquals(height, header.getUnclippedBoundsInRoot().bottom)
            compose.onNodeWithText("Winter").assertExists()
        }
    }

    @Test
    fun closingDuringRevealCancelsFocusAndAllowsReopening() {
        val open = mutableStateOf(false)
        val focus = FocusRequester()
        compose.setContent {
            YomuTheme(theme) {
                SearchTransition(open.value, focus) { active ->
                    if (active) SearchField("", {}, "Find", focusRequester = focus) else Text("Library")
                }
            }
        }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { open.value = true }
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { open.value = false }
        compose.mainClock.autoAdvance = true
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.runOnIdle { open.value = true }
        compose.onNode(hasSetTextAction()).assertIsFocused().assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun restoredFilterIsVisibleAndCanBeChanged() {
        val selected = mutableStateOf(7)
        compose.setContent {
            YomuTheme(theme) {
                FilterChipsRow((0..7).map { index ->
                    ChipItem("Filter $index", selected.value == index, { selected.value = index })
                })
            }
        }
        compose.onNodeWithText("Filter 7").assertIsSelected().assertIsDisplayed().assertTouchHeightIsEqualTo(48.dp)
        compose.runOnIdle { selected.value = 0 }
        compose.onNodeWithText("Filter 0").assertIsSelected().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h640dp-xhdpi")
    fun cancelIsSeparateFromClearEvenOnNarrowScreens() {
        val focus = FocusRequester()
        var cancelled = 0
        compose.setContent {
            YomuTheme(theme) {
                var query by remember { mutableStateOf("") }
                CancelableSearchField(query, { query = it }, "Поиск", focus, onCancel = { cancelled++ })
            }
        }
        val field = compose.onNode(hasSetTextAction())
        val cancel = compose.onNodeWithContentDescription("Закрыть")
        compose.onNodeWithText("Отмена").assertDoesNotExist()
        cancel.assertTouchHeightIsEqualTo(48.dp).assertTouchWidthIsEqualTo(48.dp)
        val clear = compose.onNodeWithContentDescription("Очистить")
        clear.assertDoesNotExist()
        assertTrue(cancel.getUnclippedBoundsInRoot().left > field.getUnclippedBoundsInRoot().right)
        field.performTextReplacement("Atlas")
        clear.performClick()
        clear.assertDoesNotExist()
        assertEquals(0, cancelled)
        cancel.performClick()
        assertEquals(1, cancelled)
    }

    @Test
    fun compactFormKeepsTheLabelAndEditedValue() {
        compose.setContent {
            YomuTheme(theme) {
                var value by remember { mutableStateOf("") }
                GlassTextField(value, { value = it }, label = { Text("Name") })
            }
        }
        compose.onNode(hasSetTextAction()).performTextReplacement("Atlas")
        compose.onNodeWithText("Atlas").assertExists()
        compose.onNodeWithText("Name").assertExists()
    }

    @Test
    fun searchKeepsFocusImeClearAndTrailingAction() {
        var submitted = ""
        var trailing = 0
        val focus = FocusRequester()
        compose.setContent {
            YomuTheme(theme) {
                var query by remember { mutableStateOf("") }
                GlassOverlayHost {
                    SearchField(query, { query = it }, "Find a map", onSearch = { submitted = it }, focusRequester = focus,
                        glass = GlassBackdrop.Solid, trailing = {
                            GlassIconButton(onClick = { trailing++ }) { Icon(Icons.Filled.MoreVert, "Extra action") }
                        },
                    )
                }
            }
        }
        compose.runOnIdle { focus.requestFocus() }
        val field = compose.onNode(hasSetTextAction())
        field.assertIsFocused().performTextReplacement("Winter sea")
        field.performTouchInput {
            down(center)
            moveTo(center.copy(y = center.y * 5f))
            up()
        }
        compose.waitForIdle()
        field.assertIsFocused().performTextInputSelection(TextRange(0, 6))
        field.performTextInput("Summer")
        field.performImeAction()
        assertEquals("Summer sea", submitted)
        compose.onNodeWithContentDescription("Clear").performClick()
        field.assertIsFocused()
        compose.onNodeWithText("Find a map").assertExists()
        compose.onNodeWithContentDescription("Extra action").performClick()
        assertEquals(1, trailing)
    }

    @Test
    @Config(sdk = [27])
    fun toolbarAndDockKeepTheirSemanticsAndPopupActionsFireOnce() {
        assertFalse(HazeDefaults.blurEnabled())
        var performed = 0
        var openedDetails = 0
        compose.setContent {
            YomuTheme(theme) {
                androidx.compose.runtime.CompositionLocalProvider(LocalReduceMotion provides true) {
                    val haze = rememberHazeState()
                    var menu by remember { mutableStateOf(false) }
                    var selected by remember { mutableStateOf(0) }
                    Box(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize().hazeSource(haze), verticalArrangement = Arrangement.SpaceEvenly) {
                            listOf(Color(0xFFFFEBBD), Color(0xFF32759B), Color(0xFFAC4E5E)).forEach { color ->
                                Box(Modifier.fillMaxWidth().height(120.dp).background(color)) { Text("Chart of the Winter Sea") }
                            }
                        }
                        GlassTopBarBackground(haze) {
                            Text("Map of the Tides", Modifier.align(Alignment.CenterStart).padding(16.dp))
                            Row(Modifier.align(Alignment.CenterEnd)) {
                                GlassIconButton(onClick = { performed++ }, enabled = false) {
                                    Icon(Icons.Filled.Book, "Disabled book")
                                }
                                Box {
                                    GlassIconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Title menu") }
                                    YomuDropdownMenu(menu, onDismissRequest = { menu = false }) {
                                        YomuMenuItem("Refresh title", onClick = { menu = false; performed++ })
                                    }
                                }
                            }
                        }
                        FloatingNavBar(
                            items = listOf(
                                NavItem("Library", Icons.Filled.Book, Icons.Filled.Book),
                                NavItem("Catalog", Icons.Filled.Search, Icons.Filled.Search),
                            ),
                            selected = selected,
                            showLabels = true,
                            onSelect = { selected = it },
                            modifier = Modifier.align(Alignment.BottomCenter),
                            backdrop = haze,
                            resume = NavResumeAction("Map of the Tides", {}, { openedDetails++ }),
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("Library").assertIsSelected()
        val disabled = compose.onNodeWithContentDescription("Disabled book").assertIsNotEnabled().getUnclippedBoundsInRoot()
        val action = compose.onNodeWithContentDescription("Title menu")
        action.assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        val boundsInBar = action.getUnclippedBoundsInRoot()
        assertTrue(boundsInBar.left - disabled.left >= 48.dp)
        shot("title_glass_top_bar")
        compose.onNodeWithText("Catalog").performClick().assertIsSelected()
        shot("title_glass_bottom_dock")
        compose.onNodeWithContentDescription("Title menu").performClick()
        compose.onNodeWithText("Refresh title").performClick()
        assertEquals(1, performed)
        compose.onNodeWithText("Refresh title").assertDoesNotExist()
        val resume = compose.onNodeWithContentDescription("Continue: Map of the Tides")
        val bounds = resume.getUnclippedBoundsInRoot()
        assertTrue(bounds.bottom - bounds.top >= 48.dp)
        resume.performTouchInput { longClick() }
        compose.onNodeWithText("Open details").performClick()
        assertEquals(1, openedDetails)
    }
}
