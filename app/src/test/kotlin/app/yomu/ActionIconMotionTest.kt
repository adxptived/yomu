package app.yomu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.LocalTabVisible
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.theme.YomuTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w320dp-h640dp-xhdpi", application = IsolatedSettingsApplication::class)
class ActionIconMotionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun openingAndReversingKeepTheMenuButtonAnchored() = checkMenu(false)
    @Test fun reducedMotionGoesDirectlyToTheOpenGlyph() = checkMenu(true)

    @Test fun loadingBarStopsOnHiddenTabAndRestartsWhenVisible() {
        val visible = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalTabVisible provides visible) {
                YomuProgressBar(color = Color.Green, trackColor = Color.Black)
            }
        }
        compose.mainClock.autoAdvance = false
        fun leadingEdge() = compose.runOnIdle {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(Canvas(bitmap))
                (0 until view.width).firstOrNull {
                    val pixel = bitmap.getPixel(it, 3)
                    android.graphics.Color.green(pixel) > 210 && android.graphics.Color.red(pixel) < 50
                } ?: -1
            } finally {
                bitmap.recycle()
            }
        }
        fun sampleAfterDelay(): Int {
            compose.runOnIdle { Snapshot.sendApplyNotifications() }
            compose.mainClock.advanceTimeBy(480)
            return leadingEdge()
        }
        val still = sampleAfterDelay()
        assertTrue("Expected a stationary bar, leading edge was $still", still > 0)
        assertEquals(still, sampleAfterDelay())
        visible.value = true
        val first = sampleAfterDelay()
        assertTrue(first != sampleAfterDelay())
        visible.value = false
        assertEquals(still, sampleAfterDelay())
        compose.mainClock.autoAdvance = true
    }

    @Test fun filterLabelMovesWithTheCheckmarkAndReturnsToItsOrigin() {
        val selected = mutableStateOf(false)
        compose.setContent {
            YomuTheme {
                YomuFilterChip(
                    selected = selected.value,
                    onClick = { selected.value = !selected.value },
                    label = { Text("Filter") },
                    leadingIcon = { Box(Modifier.background(Color.White)) },
                    showLeadingIconOnlyWhenSelected = true,
                )
            }
        }
        val chip = compose.onNodeWithText("Filter")
        val label = compose.onNodeWithText("Filter", useUnmergedTree = true)
        fun left() = label.fetchSemanticsNode().boundsInRoot.left
        val start = left()
        val bounds = chip.getUnclippedBoundsInRoot()
        compose.mainClock.autoAdvance = false
        chip.performClick()
        compose.runOnIdle { Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(96)
        val middle = left()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val end = left()
        assertTrue("Label position $start -> $middle -> $end", middle > start && middle < end)
        chip.performClick()
        compose.waitForIdle()
        assertEquals(start, left(), 0.1f)
        assertEquals(bounds, chip.getUnclippedBoundsInRoot())
    }

    @Test fun segmentedIndicatorSurvivesReversalAndTabRemoval() {
        val selected = mutableStateOf("A")
        val tabs = mutableStateOf(listOf("A", "B", "C"))
        compose.setContent {
            YomuTheme {
                YomuSegmentedTabs(
                    tabs = tabs.value.map { YomuSegmentedTab(it, it) },
                    selectedKey = selected.value,
                    onSelect = { selected.value = it },
                )
            }
        }
        val first = compose.onNodeWithContentDescription("A")
        val bounds = first.getUnclippedBoundsInRoot()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("C").performClick()
        compose.mainClock.advanceTimeBy(96)
        assertEquals(bounds, first.getUnclippedBoundsInRoot())
        compose.onNodeWithContentDescription("B").performClick()
        compose.mainClock.advanceTimeBy(48)
        compose.runOnIdle { tabs.value = listOf("A", "B") }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithContentDescription("B").assertIsSelected()
        first.performClick()
        first.assertIsSelected()
    }

    private fun checkMenu(reduce: Boolean) {
        val expanded = mutableStateOf(false)
        var taps = 0
        compose.setContent {
            YomuTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduce) {
                    Box(Modifier.background(Color.Black)) {
                        GlassIconButton(onClick = { taps++; expanded.value = !expanded.value }) {
                            MoreActionIcon(expanded.value, "Menu", tint = Color.White)
                        }
                    }
                }
            }
        }
        val button = compose.onNodeWithContentDescription("Menu")
        val bounds = button.getUnclippedBoundsInRoot()
        val center = button.fetchSemanticsNode().boundsInRoot.center
        fun inkWidth() = compose.runOnIdle {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(Canvas(bitmap))
                val x = center.x.toInt()
                val y = center.y.toInt()
                (x - 22..x + 22).count { android.graphics.Color.red(bitmap.getPixel(it, y)) > 210 }
            } finally {
                bitmap.recycle()
            }
        }
        val dots = inkWidth()
        assertTrue("Missing glyph at $center, bounds $bounds", dots > 0)
        compose.mainClock.autoAdvance = false
        fun tap() {
            button.performClick()
            // Make the click visible to the paused frame clock before sampling the next draw.
            compose.runOnIdle { Snapshot.sendApplyNotifications() }
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        tap()
        if (!reduce) compose.mainClock.advanceTimeBy(96)
        val middle = inkWidth()
        assertTrue("Dots width $dots, menu width $middle", middle > dots)
        if (!reduce) {
            tap()
            compose.mainClock.advanceTimeBy(48)
            assertTrue(inkWidth() in dots..middle)
            tap()
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        if (reduce) assertEquals(middle, inkWidth()) else assertTrue(inkWidth() > middle)
        assertEquals(bounds, button.getUnclippedBoundsInRoot())
        button.performClick()
        compose.waitForIdle()
        assertEquals(dots, inkWidth())
        assertEquals(if (reduce) 2 else 4, taps)
    }
}
