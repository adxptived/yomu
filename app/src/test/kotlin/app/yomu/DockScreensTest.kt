package app.yomu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.glassFieldPull
import app.yomu.core.ui.components.GlassOverlayHost
import app.yomu.core.ui.components.glassPress
import app.yomu.core.ui.components.glassPanelPull
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.yomu.core.ui.components.FloatingNavBar
import app.yomu.core.ui.components.LocalAnimatedDock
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
        compose.onNodeWithText("Activity").performTouchInput { click() }
        compose.mainClock.advanceTimeBy(96)
        captureScreenRoboImage("build/outputs/roborazzi/dock_accent_mid.png")
        compose.onNodeWithText("Library").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("Library").assertIsSelected()
        captureScreenRoboImage("build/outputs/roborazzi/dock_accent_end.png")
        val library = compose.onNodeWithText("Library")
        library.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(100)
        library.performTouchInput { moveTo(center.copy(y = -center.y * 6f)) }
        compose.mainClock.advanceTimeBy(650)
        captureScreenRoboImage("build/outputs/roborazzi/dock_vertical.png")
        library.performTouchInput { moveTo(center.copy(x = center.x * 13f, y = -center.y)) }
        compose.mainClock.advanceTimeBy(450)
        captureScreenRoboImage("build/outputs/roborazzi/dock_horizontal.png")
        library.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(800)
        library.assertIsSelected()
        captureScreenRoboImage("build/outputs/roborazzi/dock_return.png")
        val resume = compose.onNodeWithContentDescription("Continue: Atlas")
        // Track the play glyph in the original hit area, independent of the animated outline.
        val bounds = resume.fetchSemanticsNode().boundsInRoot
        fun playCentreX() = compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(bounds.right.toInt() + 1, bounds.bottom.toInt() + 1, Bitmap.Config.ARGB_8888)
            try {
                compose.activity.findViewById<View>(android.R.id.content).draw(Canvas(bitmap))
                val y = bounds.center.y.toInt()
                (bounds.left.toInt() until bounds.right.toInt())
                    .filter { android.graphics.Color.green(bitmap.getPixel(it, y)) > 125 }
                    .average()
            } finally {
                bitmap.recycle()
            }
        }
        val idleX = playCentreX()
        resume.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(112)
        resume.performTouchInput { moveTo(center.copy(x = center.x - 420f)) }
        compose.mainClock.advanceTimeBy(700)
        org.junit.Assert.assertTrue("Continue should follow the finger towards the dock", playCentreX() < idleX - 12)
        resume.performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(idleX, playCentreX(), 2.0)
        compose.mainClock.autoAdvance = false
        resume.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(112)
        resume.performTouchInput { moveTo(center.copy(y = -center.y * 5f)) }
        compose.mainClock.advanceTimeBy(900)
        captureScreenRoboImage("build/outputs/roborazzi/dock_accent_pull.png")
        resume.performTouchInput { moveTo(center.copy(x = -center.x * 5f, y = -center.y * 5f)) }
        compose.mainClock.advanceTimeBy(200)
        captureScreenRoboImage("build/outputs/roborazzi/dock_accent_diagonal.png")
        resume.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(600)
        assertEquals(0, clicks)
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

    @Test
    fun readerPanelMovesOnlyFromFreeSpaceAndReturns() {
        var hit: androidx.compose.ui.geometry.Offset? = null
        compose.setContent {
            GlassOverlayHost(Modifier.size(180.dp).background(Color.Black)) {
                Box(
                    Modifier.size(150.dp, 80.dp).testTag("panel")
                        .glassPanelPull { hit = it; it.y < 100f }
                        .background(Color.White),
                ) {
                    Box(Modifier.size(40.dp).clickable { error("Drag activated a child") })
                }
            }
        }
        compose.waitForIdle()
        val panel = compose.onNodeWithTag("panel")
        fun sample() = compose.runOnIdle {
            val image = Bitmap.createBitmap(320, 200, Bitmap.Config.ARGB_8888)
            try {
                compose.activity.findViewById<View>(android.R.id.content).draw(Canvas(image))
                android.graphics.Color.red(image.getPixel(150, 170))
            } finally {
                image.recycle()
            }
        }
        fun drag(x: Float, y: Float, expected: Int) {
            compose.mainClock.autoAdvance = false
            hit = null
            panel.performTouchInput { down(center.copy(x = x, y = y)) }
            compose.mainClock.advanceTimeBy(128)
            panel.performTouchInput { moveTo(center.copy(x = x, y = y + 480f)) }
            compose.mainClock.advanceTimeBy(650)
            assertEquals("Start ($x, $y), hit $hit, bounds ${panel.fetchSemanticsNode().boundsInRoot}", expected, sample())
            panel.performTouchInput { up() }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            assertEquals(0, sample())
        }
        drag(150f, 60f, 255) // panel background
        drag(150f, 120f, 0) // excluded seek track
        drag(40f, 40f, 0) // child button
    }

    @Test
    fun glassPullEscapesClippedParentAndReturns() {
        compose.setContent {
            GlassOverlayHost(Modifier.size(160.dp).background(Color.Black)) {
                Box(Modifier.size(48.dp).clipToBounds()) {
                    Box(
                        Modifier.size(48.dp).testTag("pull")
                            .glassPress(remember { MutableInteractionSource() })
                            .background(Color.White),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        // At xhdpi the row ends at y=96. Sample the pulled button below that boundary.
        fun belowRow() = compose.runOnIdle {
            val image = Bitmap.createBitmap(120, 150, Bitmap.Config.ARGB_8888)
            try {
                compose.activity.findViewById<View>(android.R.id.content).draw(Canvas(image))
                android.graphics.Color.red(image.getPixel(48, 106))
            } finally {
                image.recycle()
            }
        }
        val button = compose.onNodeWithTag("pull")
        assertEquals(0, belowRow())
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(128)
        button.performTouchInput { moveTo(center.copy(y = 360f)) }
        compose.mainClock.advanceTimeBy(600)
        assertEquals(255, belowRow())
        button.performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(0, belowRow())
    }

    @Test
    fun approachingGlassConnectsAcrossAnEmptyGapAndSeparatesOnRelease() {
        compose.setContent {
            GlassOverlayHost(Modifier.size(160.dp).background(Color.Black)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(2) { i ->
                        Box(
                            Modifier.size(48.dp).testTag("glass-$i")
                                .glassPress(
                                    remember { MutableInteractionSource() },
                                    contactTint = if (i == 0) Color.Red else Color.Blue,
                                )
                                .background(if (i == 0) Color.Red else Color.Blue, CircleShape),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        // The first circle ends at x=96. Even during this pull the other starts past x=105.
        fun gap(y: Int, x: Int = 101) = compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(220, 100, Bitmap.Config.ARGB_8888)
            try {
                compose.activity.findViewById<View>(android.R.id.content).draw(Canvas(bitmap))
                bitmap.getPixel(x, y)
            } finally {
                bitmap.recycle()
            }
        }
        val button = compose.onNodeWithTag("glass-1")
        assertEquals(android.graphics.Color.BLACK, gap(48))
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(120)
        button.performTouchInput { moveTo(center.copy(x = center.x - 280f)) }
        compose.mainClock.advanceTimeBy(600)
        val left = gap(48, 98)
        val right = gap(48, 104)
        org.junit.Assert.assertTrue(android.graphics.Color.red(left) > android.graphics.Color.red(right))
        org.junit.Assert.assertTrue(android.graphics.Color.blue(right) > android.graphics.Color.blue(left))
        org.junit.Assert.assertTrue(android.graphics.Color.red(right) > 0 && android.graphics.Color.blue(left) > 0)
        assertEquals(android.graphics.Color.BLACK, gap(12))
        button.performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(android.graphics.Color.BLACK, gap(48))
    }

    @Test
    fun stackedPillsJoinAcrossTheirSharedEdgeWithoutRelayout() {
        compose.setContent {
            GlassOverlayHost(Modifier.size(160.dp).background(Color.Black)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(2) { i ->
                        Box(
                            Modifier.size(if (i == 0) 146.dp else 120.dp, 48.dp)
                                .testTag("stack-$i")
                                .glassPress(remember { MutableInteractionSource() })
                                .background(Color.White, CircleShape),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        // Sample the gap outside both bodies, well away from the midpoint of the pills.
        fun edgePixels() = compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(300, 225, Bitmap.Config.ARGB_8888)
            try {
                compose.activity.findViewById<View>(android.R.id.content).draw(Canvas(bitmap))
                listOf(65, 120, 175, 275).map { bitmap.getPixel(it, 101) != android.graphics.Color.BLACK }
            } finally {
                bitmap.recycle()
            }
        }
        val separated = List(4) { false }
        val lower = compose.onNodeWithTag("stack-1")
        assertEquals(separated, edgePixels())
        lower.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(120)
        lower.performTouchInput { moveTo(center.copy(y = center.y - 280f)) }
        compose.mainClock.advanceTimeBy(600)
        assertEquals(listOf(true, true, true, false), edgePixels())
        lower.performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(separated, edgePixels())
    }

    @Test
    fun glassIconContactFollowsVisibleSizeInCompactAndPaddedRows() {
        compose.setContent {
            GlassOverlayHost(Modifier.size(200.dp).background(Color.Black)) {
                Column {
                    for (target in listOf(40, 48)) {
                        CompositionLocalProvider(
                            androidx.compose.material3.LocalMinimumInteractiveComponentSize provides target.dp,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(if (target == 40) 8.dp else 4.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(100.dp, 40.dp).glassFieldPull().background(Color.White, CircleShape))
                                GlassIconButton({}, Modifier.testTag("menu-$target")) {}
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        // Both rows have the same 16 px gap at xhdpi. The compact icon has no outer padding.
        fun joined(y: Int) = compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
            try {
                compose.activity.findViewById<View>(android.R.id.content).draw(Canvas(bitmap))
                android.graphics.Color.red(bitmap.getPixel(202, y)) > 0
            } finally {
                bitmap.recycle()
            }
        }
        for ((target, y) in listOf(40 to 40, 48 to 128)) {
            val menu = compose.onNodeWithTag("menu-$target")
            assertEquals(false, joined(y))
            compose.mainClock.autoAdvance = false
            menu.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(112)
            menu.performTouchInput { moveTo(center.copy(x = center.x - 156f)) }
            compose.mainClock.advanceTimeBy(600)
            assertEquals(true, joined(y))
            menu.performTouchInput { up() }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            assertEquals(false, joined(y))
        }
    }

    @Test
    @OptIn(ExperimentalRoborazziApi::class)
    fun dockFramesAndCancelledPress() {
        var selected by mutableIntStateOf(0)
        var selections = 0
        var animated by mutableStateOf(true)
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.LIGHT)) {
                CompositionLocalProvider(LocalAnimatedDock provides animated) {
                    FloatingNavBar(
                        NavTab.entries.map { it.item() }, selected, true,
                        { selected = it; selections++ }, windowInsets = WindowInsets(0),
                    )
                }
            }
        }
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(500)
        val library = compose.onNodeWithText("Library")
        library.performTouchInput {
            down(center)
            moveTo(center.copy(x = center.x + 1f))
            cancel()
        }
        compose.mainClock.advanceTimeBy(500)
        library.assertIsSelected()
        assertEquals(0, selections)
        for (tab in listOf("Catalog", "Library")) {
            compose.onNodeWithText(tab).performClick()
            compose.mainClock.advanceTimeByFrame()
            repeat(5) { frame ->
                if (frame > 0) compose.mainClock.advanceTimeBy(200, ignoreFrameDuration = true)
                captureScreenRoboImage("build/outputs/roborazzi/dock_motion/${tab}_${frame * 25}.png")
            }
            compose.onNodeWithText(tab).assertIsSelected()
        }
        assertEquals(2, selections)
        compose.mainClock.advanceTimeBy(1000)
        captureScreenRoboImage("build/outputs/roborazzi/dock_motion/Library_settled.png")
        animated = false
        compose.mainClock.advanceTimeBy(500)
        captureScreenRoboImage("build/outputs/roborazzi/dock_motion/Library_original.png")
        compose.mainClock.autoAdvance = true
    }

    @Test
    @OptIn(ExperimentalRoborazziApi::class)
    fun dockBaselineAndMotionOnTheSameClock() {
        var selected by mutableIntStateOf(0)
        var animated by mutableStateOf(false)
        var reduce by mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                CompositionLocalProvider(LocalAnimatedDock provides animated, LocalReduceMotion provides reduce) {
                    FloatingNavBar(
                        NavTab.entries.map { it.item() }, selected, true,
                        { selected = it; clicks++ }, windowInsets = WindowInsets(0),
                    )
                }
            }
        }
        compose.mainClock.autoAdvance = false
        val dir = "build/outputs/roborazzi/dock_compare"
        for (variant in listOf("before", "after")) {
            animated = variant == "after"
            selected = 0
            compose.mainClock.advanceTimeBy(1200)
            compose.onNodeWithText("Catalog").performClick()
            compose.mainClock.advanceTimeByFrame()
            repeat(9) { frame ->
                if (frame > 0) compose.mainClock.advanceTimeBy(100, ignoreFrameDuration = true)
                captureScreenRoboImage("$dir/${variant}_$frame.png")
            }
        }
        for (at in listOf(240L, 560L)) {
            compose.onNodeWithText("Library").performClick()
            compose.mainClock.advanceTimeBy(at)
            compose.onNodeWithText("Catalog").performClick()
            compose.mainClock.advanceTimeBy(1000)
            compose.onNodeWithText("Catalog").assertIsSelected()
        }
        for (tab in listOf("Library", "Activity", "Catalog", "Words", "Settings")) {
            compose.onNodeWithText(tab).performClick()
            compose.mainClock.advanceTimeBy(48)
        }
        compose.onNodeWithText("Settings").assertIsSelected()
        reduce = true
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Catalog").performClick()
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithText("Catalog").assertIsSelected()
        assertEquals(12, clicks)
        compose.mainClock.autoAdvance = true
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
