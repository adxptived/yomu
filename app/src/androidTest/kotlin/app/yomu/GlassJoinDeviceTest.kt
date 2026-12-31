package app.yomu

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuSecondaryButton
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import app.yomu.core.ui.components.FloatingNavBar
import app.yomu.core.ui.components.FloatingNavBarDefaults
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.feature.audio.NowPlayingBar
import app.yomu.feature.audio.PlayerSnapshot
import app.yomu.core.ui.components.LiquidActionDock
import app.yomu.core.ui.components.GlassOverlayHost
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.PillTabRow
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.NavResumeAction
import app.yomu.core.ui.components.NavTab
import app.yomu.core.ui.components.item
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 33)
class GlassJoinDeviceTest {
    @get:Rule val compose = createComposeRule()

    private fun saveFrame(name: String, image: androidx.compose.ui.graphics.ImageBitmap) {
        if (InstrumentationRegistry.getArguments().getString("saveGlassImages") != "true") return
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        dir.resolve("glass-$name.png").outputStream().use {
            image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun outlinedButtonMeetsChip() = checkMixedJoin(ThemeMode.DARK, chip = true)

    @Test fun outlinedButtonMeetsButton() = checkMixedJoin(ThemeMode.LIGHT, chip = false)

    @Test fun outlinedButtonMeetsFormField() = checkMixedJoin(ThemeMode.DARK, chip = false, field = true)

    private fun checkMixedJoin(mode: ThemeMode, chip: Boolean, field: Boolean = false) {
        compose.setContent {
            YomuTheme(ThemeConfig(mode = mode)) {
                GlassOverlayHost {
                    Row(
                        Modifier.fillMaxSize().background(Color.Red).padding(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (field) {
                            GlassTextField("A", {}, Modifier.width(110.dp), readOnly = true)
                        } else if (chip) {
                            YomuFilterChip(true, {}, { Text("A") }, Modifier.width(90.dp))
                        } else {
                            GlassButton({}, Modifier.width(90.dp)) { Text("A") }
                        }
                        YomuSecondaryButton({}, Modifier.width(90.dp), border = BorderStroke(2.dp, Color.Green)) {
                            Text("B")
                        }
                    }
                }
            }
        }
        val a = compose.onNodeWithText("A")
        val b = compose.onNodeWithText("B").fetchSemanticsNode().boundsInRoot
        val edge = b.left.toInt()
        val y = b.center.y.toInt()
        val band = (b.height * 0.08f).toInt()
        fun hasRim(frame: androidx.compose.ui.graphics.ImageBitmap): Boolean {
            val pixels = frame.toPixelMap()
            return (edge - band..edge + band).any { pixels[it, y].green > 0.8f }
        }
        assertTrue("Missing initial border", hasRim(compose.onRoot().captureToImage()))
        a.performTouchInput {
            down(center)
            moveTo(center + Offset(b.height * 3f, 0f))
        }
        val frame = compose.onRoot().captureToImage()
        saveFrame(if (field) "field" else "mixed-$mode", frame)
        a.performTouchInput { up() }
        assertTrue("Separate border inside shared surface", !hasRim(frame))
        assertTrue("Border did not return after release", hasRim(compose.onRoot().captureToImage()))
    }

    @Test fun segmentedTrackJoinsAcrossItsWidthAndStillSelectsHorizontally() {
        val selected = mutableStateOf("History")
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                GlassOverlayHost {
                    Column(Modifier.fillMaxSize().background(Color(0xff101012)).padding(16.dp)) {
                        SearchField("p", {}, "Search")
                        YomuSegmentedTabs(
                            listOf("Global", "Sources", "History").map { YomuSegmentedTab(it, it) },
                            selected.value, { selected.value = it }, contentPadding = PaddingValues(0.dp), glass = true,
                        )
                    }
                }
            }
        }
        val tab = compose.onNodeWithContentDescription("History")
        val rect = tab.fetchSemanticsNode().boundsInRoot
        val first = compose.onNodeWithContentDescription("Global").fetchSemanticsNode().boundsInRoot
        val y = rect.top.toInt()
        fun gap(frame: androidx.compose.ui.graphics.ImageBitmap): List<Float> {
            val pixels = frame.toPixelMap()
            return (first.center.x.toInt()..rect.center.x.toInt()).map { pixels[it, y].red }
        }
        assertTrue("Missing gap at rest", gap(compose.onRoot().captureToImage()).all { it < 0.08f })
        tab.performTouchInput {
            down(center)
            moveTo(center - Offset(0f, rect.height * 4f))
        }
        val frame = compose.onRoot().captureToImage()
        saveFrame("track", frame)
        tab.performTouchInput { up() }
        assertTrue("Only part of the track joined", gap(frame).all { it > 0.09f })
        // Sample clear glass between the first two labels. A three-level
        // highlight is visible on the dark page even with no exposed gap.
        val pixels = frame.toPixelMap()
        val x = first.right.toInt()
        val band = (rect.height * 0.24f).toInt()
        val profile = (y - band..y + band).map { pixels[x, it].red }
        assertTrue("Residual glass reflection: $profile", profile.max() - profile.min() < 1.6f / 255f)
        assertTrue("Vertical pull changed tab", selected.value == "History")
        assertTrue("Track did not separate", gap(compose.onRoot().captureToImage()).all { it < 0.08f })
        tab.performTouchInput {
            down(center)
            moveTo(center + Offset(first.center.x - rect.center.x, 0f))
            up()
        }
        compose.waitForIdle()
        assertTrue("Horizontal selection blocked", selected.value == "Global")
    }

    @Test fun toolbarAndScrollingRowShareOneContour() {
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                GlassOverlayHost {
                    Column(Modifier.fillMaxSize().background(Color.Red).padding(16.dp)) {
                        GlassIconButton({}) { Text("F") }
                        PillTabRow(emptyList(), "", {}, addLabel = "Add", onAdd = {}, contentPadding = PaddingValues(0.dp))
                    }
                }
            }
        }
        val filter = compose.onNodeWithText("F")
        val upper = filter.fetchSemanticsNode().boundsInRoot
        val lower = compose.onNodeWithContentDescription("Add").fetchSemanticsNode().boundsInRoot
        filter.performTouchInput {
            down(center)
            moveTo(center + Offset(0f, upper.height * 4f))
        }
        val frame = compose.onRoot().captureToImage()
        saveFrame("rows", frame)
        filter.performTouchInput { up() }
        val pixels = frame.toPixelMap()
        val band = (lower.height * 0.09f).toInt()
        val edge = (lower.center.y - lower.height * 0.375f).toInt()
        val reds = (edge - band..edge + band).map { pixels[lower.center.x.toInt(), it].red }
        assertTrue("Gap or old rim between rows: $reds", reds.max() < 0.65f && reds.max() - reds.min() < 0.10f &&
            reds.zipWithNext().all { (a, b) -> kotlin.math.abs(a - b) < 0.025f })
    }

    @Test fun threePillsDetachIndependently() {
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    GlassOverlayHost {
                        Box(Modifier.fillMaxSize().background(Color.Red), contentAlignment = Alignment.Center) {
                            GlassPill({}, Modifier.offset(y = (-54).dp).size(48.dp)) { Text("A") }
                            GlassPill({}, Modifier.offset(x = (-54).dp).size(48.dp), selected = true) { Text("B") }
                            GlassPill({}, Modifier.size(48.dp)) { Text("C") }
                        }
                    }
                }
            }
        }
        val c = compose.onNodeWithText("C")
        val center = c.fetchSemanticsNode().boundsInRoot.center
        val step = center.x - compose.onNodeWithText("B").fetchSemanticsNode().boundsInRoot.center.x
        val left = Offset(center.x - step * 0.55f, center.y - step * 0.06f)
        val above = Offset(center.x - step * 0.06f, center.y - step * 0.55f)
        fun joined(frame: androidx.compose.ui.graphics.ImageBitmap, point: Offset) =
            frame.toPixelMap()[point.x.toInt(), point.y.toInt()].red < 0.75f
        c.performTouchInput {
            down(this.center)
            moveTo(this.center - Offset(step, step) * 3f)
        }
        val three = compose.onRoot().captureToImage()
        saveFrame("three", three)
        c.performTouchInput { moveTo(this.center - Offset(0f, step * 3f)) }
        val two = compose.onRoot().captureToImage()
        saveFrame("two", two)
        c.performTouchInput { up() }
        assertTrue("Both contacts should be filled", joined(three, above) && joined(three, left))
        assertTrue("Only the upper contact should remain", joined(two, above) && !joined(two, left))
    }

    @Test fun verticalPullKeepsTheListStillAndRemovesBothRims() {
        val scroll = ScrollState(160)
        val progress = mutableStateOf<Float?>(null)
        var clicks = 0
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    GlassOverlayHost {
                        val haze = rememberHazeState()
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize().hazeSource(haze).background(Color.Red).verticalScroll(scroll)) {
                                Box(Modifier.height(1600.dp))
                                GlassPill(
                                    onClick = { clicks++ },
                                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 16.dp)
                                        .offset { androidx.compose.ui.unit.IntOffset(0, 160) },
                                ) { Text("All", Modifier.padding(horizontal = 16.dp)) }
                            }
                            FloatingNavBar(
                                NavTab.entries.map { it.item() }, 0, false, {},
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp),
                                windowInsets = WindowInsets(0), backdrop = haze,
                                resume = NavResumeAction("Atlas", {}, {}, progress.value),
                            )
                        }
                    }
                }
            }
        }
        val all = compose.onNodeWithText("All")
        val resume = compose.onNodeWithContentDescription("Atlas", substring = true).fetchSemanticsNode().boundsInRoot
        val x = resume.center.x.toInt()
        val y = resume.top.toInt()
        val button = compose.onNodeWithContentDescription("Atlas", substring = true)
        val label = all.fetchSemanticsNode().boundsInRoot
        val allBottom = label.bottom.toInt()
        button.performTouchInput {
            down(center)
            moveTo(center - Offset(0f, resume.height * 2.5f))
        }
        // Measure the bare material without sampling the progress arc, which
        // crosses the old All boundary. Keep the arc in the three-way check.
        val upward = compose.onRoot().captureToImage()
        compose.runOnIdle { progress.value = 0.45f }
        button.performTouchInput { moveTo(center - Offset(resume.width * 2f, resume.height * 2.5f)) }
        val diagonal = compose.onRoot().captureToImage()
        saveFrame("diagonal", diagonal)
        val both = diagonal.toPixelMap()
        val sideX = (resume.left - resume.width * 0.08f).toInt()
        val sideY = (resume.center.y - resume.height * 0.10f).toInt()
        // Probe the neck above the progress arc. The midpoint of the original
        // gap can land on the bright stroke once the action moves upward.
        val topX = (resume.center.x - resume.width * 0.10f).toInt()
        val neckY = allBottom + (y - allBottom) / 4
        assertTrue("Missing dock connection", both[sideX, sideY].red < 0.7f)
        assertTrue("Missing All connection", both[topX, neckY].red < 0.7f)
        button.performTouchInput { up() }
        compose.waitForIdle()
        assertTrue("Pulling Continue scrolled the list", scroll.value == 160)
        val upPixels = upward.toPixelMap()
        val readable = (label.top.toInt() until allBottom).any { row ->
            (label.left.toInt() until label.right.toInt()).any { col -> upPixels[col, row].green > 0.65f }
        }
        assertTrue("The joined glass covered the All label", readable)
        val band = (resume.height * 0.055f).toInt()
        val seam = (allBottom - band..allBottom + band).map { upPixels[x, it].green }
        assertTrue("Old All rim: $seam", seam.max() - seam.min() < 0.06f && upPixels[x, allBottom].red < 0.65f)
        compose.runOnIdle { progress.value = null }
        all.performTouchInput {
            down(center)
            moveTo(center + Offset(0f, resume.height * 1.5f))
        }
        val image = compose.onRoot().captureToImage()
        saveFrame("up", upward)
        saveFrame("vertical", image)
        all.performTouchInput { up() }
        compose.waitForIdle()
        assertTrue("Scroll changed to ${scroll.value}", scroll.value == 160 && clicks == 0)
        val pixels = image.toPixelMap()
        val radius = (resume.height * 0.06f).toInt()
        val reds = (y - radius..y + radius).map { pixels[x, it].red }
        assertTrue("Gap or internal rim: $reds", reds.max() < 0.65f && reds.max() - reds.min() < 0.09f)
    }

    @Test fun dockJoinRetainsTheBackdrop() = checkDockBackdrop(reader = false)

    @Test fun readerDockJoinsMoreAndReleasesWithoutOpeningIt() = checkDockBackdrop(reader = true)

    private fun checkDockBackdrop(reader: Boolean) {
        var clicks = 0
        val background = mutableStateOf(Color.Red)
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    GlassOverlayHost {
                        val haze = rememberHazeState()
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Box(Modifier.fillMaxSize().hazeSource(haze).background(background.value))
                            if (reader) {
                                LiquidActionDock(
                                    diameter = 56.dp, backdrop = GlassBackdrop.Capture(haze),
                                    onAction = { clicks++ }, action = { Text("More") },
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                ) {
                                    Box(Modifier.height(56.dp).width(120.dp), contentAlignment = Alignment.Center) {
                                        Text("Chapters")
                                    }
                                }
                            } else FloatingNavBar(
                                NavTab.entries.map { it.item() }, 0, true, {},
                                windowInsets = WindowInsets(0), backdrop = haze,
                                resume = NavResumeAction("Atlas", {}, {}, 0.45f),
                            )
                        }
                    }
                }
            }
        }
        val button = if (reader) compose.onNodeWithText("More") else compose.onNodeWithContentDescription("Atlas", substring = true)
        val bounds = button.fetchSemanticsNode().boundsInRoot
        val x = (bounds.left - bounds.width * 0.045f).toInt()
        val y = bounds.center.y.toInt()
        fun sample(name: String): Color {
            val image = compose.onRoot().captureToImage()
            saveFrame(if (reader) "reader-$name" else name, image)
            return image.toPixelMap()[x, y]
        }
        assertTrue("The resting gap should show the background", sample("rest").red > 0.9f)
        button.performTouchInput {
            down(center)
            moveTo(center - Offset(bounds.width * 2.5f, 0f))
        }
        val red = sample("red")
        compose.runOnIdle { background.value = Color.Blue }
        val blue = sample("blue")
        button.performTouchInput { up() }
        assertTrue("The gap should reopen after release", sample("released").blue > 0.9f)
        assertTrue("Pulling must not activate More", clicks == 0)
        // A flat join has no response. An open gap shows the full background.
        assertTrue("Red backdrop: $red, blue backdrop: $blue", red.red - blue.red in 0.08f..0.5f &&
            blue.blue - red.blue in 0.08f..0.5f)
    }

    @Test fun miniPlayerMeetsFloatingNavBar() {
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    GlassOverlayHost {
                        val haze = rememberHazeState()
                        val dockHeight = FloatingNavBarDefaults.height(true)
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize().hazeSource(haze).background(Color.Red))
                            FloatingNavBar(
                                NavTab.entries.map { it.item() }, 0, true, {},
                                modifier = Modifier.align(Alignment.BottomCenter).testTag("mini-nav-dock"),
                                windowInsets = WindowInsets(0), backdrop = haze,
                                resume = NavResumeAction("Atlas", {}, {}, 0.45f),
                            )
                            NowPlayingBar(
                                state = PlayerSnapshot(
                                    bookId = 1L,
                                    bookTitle = "Dune",
                                    trackTitle = "Chapter 1",
                                    artworkUri = null,
                                    isPlaying = true,
                                    isBuffering = false,
                                    playWhenReady = true,
                                    track = 0,
                                    trackCount = 1,
                                    positionMs = 10_000L,
                                    durationMs = 60_000L,
                                    speed = 1f,
                                    sleepAt = 0L,
                                    sleepEndOfChapter = false,
                                    skipSilence = false,
                                    error = null,
                                ),
                                onOpen = {},
                                onToggle = {},
                                onStop = {},
                                onSeek = {},
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = dockHeight),
                                backdrop = haze,
                            )
                        }
                    }
                }
            }
        }
        val navTab = compose.onNodeWithText("Activity")
        val navBounds = navTab.fetchSemanticsNode().boundsInRoot
        // The outer dock starts at the bottom of the player including its bottom padding.
        // This boundary lies inside the gap regardless of title and tab label metrics.
        val dockBounds = compose.onNodeWithTag("mini-nav-dock").fetchSemanticsNode().boundsInRoot
        val gapX = navBounds.center.x.toInt()
        val gapY = dockBounds.top.toInt()
        fun sample(name: String): Color {
            val image = compose.onRoot().captureToImage()
            saveFrame("mini-nav-$name", image)
            return image.toPixelMap()[gapX, gapY]
        }
        assertTrue("The resting gap between mini player and nav bar should show red", sample("rest").red > 0.85f)
        navTab.performTouchInput {
            down(center)
            moveTo(center - Offset(0f, navBounds.height * 3.5f))
        }
        val joined = sample("joined")
        navTab.performTouchInput { up() }
        val released = sample("released")
        assertTrue("Nav bar should join with mini player on upward pull: $joined", joined.red < 0.72f)
        assertTrue("Gap should reopen after release: $released", released.red > 0.85f)
    }
}
