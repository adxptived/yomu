package app.yomu

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.ui.components.CoverTheme
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.LocalCoverAccentEnabled
import app.yomu.core.ui.components.LocalRadialDrag
import app.yomu.core.ui.components.LocalRadialLabelMode
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.RadialState
import app.yomu.core.ui.components.RadialWheelLabelMode
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.audio.NowPlayingBar
import app.yomu.feature.audio.PlayerSnapshot
import app.yomu.feature.catalog.CatalogHomeViewModel
import app.yomu.feature.catalog.OnlineLibraryPane
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import app.yomu.core.ui.R as CoreR
import app.yomu.feature.audio.R as AudioR

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class GlassInteractionsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun tearDown() = stopKoin()

    @Test
    fun dropdownMenuScrubSelectsTargetAndOutsideReleaseCancels() {
        var firstClicks = 0
        var secondClicks = 0
        var expanded by mutableStateOf(true)
        compose.setContent {
            YomuTheme {
                Box(Modifier.fillMaxSize().padding(24.dp)) {
                    YomuDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        YomuMenuItem("Item One", icon = Icons.Default.Check, onClick = { firstClicks++ })
                        YomuMenuItem("Item Two", icon = Icons.Default.Star, onClick = { secondClicks++ })
                    }
                }
            }
        }
        val popup = compose.onNode(isPopup() and hasAnyDescendant(hasText("Item One")))
        popup.assertIsDisplayed()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        val oneBounds = compose.onNode(hasText("Item One")).fetchSemanticsNode().boundsInRoot
        val oneCenter = oneBounds.center
        val twoBounds = compose.onNode(hasText("Item Two")).fetchSemanticsNode().boundsInRoot
        val window = popup.fetchSemanticsNode().boundsInRoot
        val travel = with(compose.density) { 28.dp.toPx() }
        assertTrue("Popup clips top or bottom", oneBounds.top >= travel && window.bottom - twoBounds.bottom >= travel)
        assertTrue("Popup clips sides", oneBounds.left >= travel && window.right - oneBounds.right >= travel)
        popup.performTouchInput {
            down(oneCenter)
            moveTo(twoBounds.center)
            up()
        }
        compose.waitForIdle()
        assertEquals(0, firstClicks)
        assertEquals(1, secondClicks)

        // Dragging outside horizontally before releasing cancels without activating any entry.
        popup.performTouchInput {
            down(oneCenter)
            moveTo(Offset(twoBounds.right + 160f, twoBounds.center.y))
            up()
        }
        compose.waitForIdle()
        assertEquals(0, firstClicks)
        assertEquals(1, secondClicks)
        popup.performTouchInput {
            down(Offset(travel / 2f, oneCenter.y))
            up()
        }
        compose.waitForIdle()
        assertTrue("Transparent space must dismiss the menu", !expanded)
    }

    @Test
    fun segmentedTabsHorizontalScrubUpdatesSelection() {
        var selected by mutableStateOf("first")
        val tabs = listOf(
            YomuSegmentedTab("first", "First"),
            YomuSegmentedTab("second", "Second"),
            YomuSegmentedTab("third", "Third"),
        )
        compose.setContent {
            YomuTheme {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    YomuSegmentedTabs(tabs = tabs, selectedKey = selected, onSelect = { selected = it })
                }
            }
        }
        compose.waitForIdle()
        val start = compose.onNode(hasText("First")).fetchSemanticsNode().boundsInRoot.center
        val end = compose.onNode(hasText("Third")).fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput {
            down(start)
            moveTo(end)
            up()
        }
        compose.waitForIdle()
        assertEquals("third", selected)
    }

    @Test
    fun nowPlayingBarSupportsVerticalAndHorizontalSwipesPlusButtons() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val stopLabel = ctx.getString(AudioR.string.audio_stop)
        var swipedUp by mutableIntStateOf(0)
        var swipedDown by mutableIntStateOf(0)
        var stopped by mutableIntStateOf(0)
        var duration by mutableLongStateOf(0L)
        var seekTarget by mutableLongStateOf(-1L)

        compose.setContent {
            YomuTheme {
                Box(Modifier.fillMaxSize().padding(top = 200.dp)) {
                    NowPlayingBar(
                        state = PlayerSnapshot(
                            bookId = 1L,
                            bookTitle = "Audio Title",
                            trackTitle = "Chapter 1",
                            artworkUri = null,
                            isPlaying = true,
                            isBuffering = false,
                            playWhenReady = true,
                            track = 0,
                            trackCount = 3,
                            positionMs = 20_000L,
                            durationMs = duration,
                            speed = 1f,
                            sleepAt = 0L,
                            sleepEndOfChapter = false,
                            skipSilence = false,
                            error = null,
                        ),
                        onOpen = {},
                        onToggle = {},
                        onStop = { stopped++ },
                        onSeek = { seekTarget = it },
                        onSwipeUp = { swipedUp++ },
                        onSwipeDown = { swipedDown++ },
                    )
                }
            }
        }
        compose.waitForIdle()

        // Vertical swipes work even before track duration is known (duration == 0L).
        val titleBounds = compose.onNode(hasText("Audio Title")).fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput {
            down(titleBounds.center)
            moveTo(Offset(titleBounds.center.x, titleBounds.center.y - 240f))
            up()
        }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals(1, swipedUp)

        // Plain stop icon click continues to work.
        compose.onNode(hasContentDescription(stopLabel)).performClick()
        compose.waitForIdle()
        assertEquals(1, stopped)

        // Horizontal seek scrub works once duration is positive.
        duration = 100_000L
        compose.waitForIdle()
        val barBounds = compose.onNode(hasText("Audio Title")).fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput {
            down(Offset(barBounds.left + 20f, barBounds.center.y))
            moveTo(Offset(barBounds.right - 10f, barBounds.center.y))
            up()
        }
        compose.waitForIdle()
        assertTrue("Expected horizontal seek target > 0, got $seekTarget", seekTarget > 0L)

        // Swipe down stays dismissed without bouncing back or triggering extra stops.
        compose.onRoot().performTouchInput {
            down(barBounds.center)
            moveTo(Offset(barBounds.center.x, barBounds.center.y + 240f))
            up()
        }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals(1, swipedDown)
    }

    @Test
    fun radialMenuTapDragCenterCancelAndOverflowWork() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val moreLabel = ctx.getString(CoreR.string.more)
        var picked by mutableStateOf<String?>(null)
        var dismissed by mutableIntStateOf(0)
        var radialState by mutableStateOf<RadialState?>(null)

        compose.setContent {
            YomuTheme {
                Box(Modifier.fillMaxSize()) {
                    radialState?.let { st ->
                        RadialMenu(state = st, dragSelect = false, onDismiss = { dismissed++; radialState = null })
                    }
                }
            }
        }

        fun openFour() {
            picked = null
            radialState = RadialState(
                anchor = Offset(540f, 960f),
                actions = listOf(
                    RadialAction(Icons.Default.Star, "Top") { picked = "Top" },
                    RadialAction(Icons.Default.Info, "Right") { picked = "Right" },
                    RadialAction(Icons.Default.Bookmark, "Bottom") { picked = "Bottom" },
                    RadialAction(Icons.Default.Share, "Left") { picked = "Left" },
                ),
                title = "Actions",
            )
            compose.mainClock.advanceTimeBy(400)
            compose.waitForIdle()
        }

        // 1. Direct tap triggers the tapped action once.
        openFour()
        compose.onNode(hasText("Top") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("Top", picked)
        assertEquals(1, dismissed)

        // 2. Press-and-drag across sectors steers to the final hovered sector ("Right").
        openFour()
        val popup = compose.onNode(isPopup() and hasAnyDescendant(hasText("Top")))
        val topCenter = compose.onNode(hasText("Top")).fetchSemanticsNode().boundsInRoot.center
        val rightCenter = compose.onNode(hasText("Right")).fetchSemanticsNode().boundsInRoot.center
        popup.performTouchInput {
            down(topCenter)
            moveTo(rightCenter)
            up()
        }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("Right", picked)
        assertEquals(2, dismissed)

        // 3. Dragging back to center cancels and dismisses without invoking an action.
        openFour()
        val topC = compose.onNode(hasText("Top")).fetchSemanticsNode().boundsInRoot.center
        val bottomC = compose.onNode(hasText("Bottom")).fetchSemanticsNode().boundsInRoot.center
        val wheelCenter = Offset(topC.x, (topC.y + bottomC.y) / 2f)
        compose.onNode(isPopup() and hasAnyDescendant(hasText("Top"))).performTouchInput {
            down(topC)
            moveTo(wheelCenter)
            up()
        }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals(null, picked)
        assertEquals(3, dismissed)

        // 4. Overflow "More" opens the glass list with remaining actions.
        radialState = RadialState(
            anchor = Offset(540f, 960f),
            actions = List(10) { i -> RadialAction(Icons.Default.Delete, "Action $i", destructive = i == 9) { picked = "Action $i" } },
            title = "Many",
        )
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        compose.onNode(hasText(moreLabel) and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Action 9") and hasClickAction()).assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("Action 9", picked)
    }

    @Test
    fun yomuDialogPairedAccentAndDestructiveButtonsTriggerActions() {
        var confirmed by mutableIntStateOf(0)
        var cancelled by mutableIntStateOf(0)
        var destructive by mutableStateOf(false)

        compose.setContent {
            YomuTheme {
                Box(Modifier.fillMaxSize()) {
                    YomuDialog(
                        onDismissRequest = {},
                        title = { Text("Confirm") },
                        text = { Text("Proceed?") },
                        confirmButton = {
                            GlassButton(
                                accent = !destructive,
                                destructive = destructive,
                                onClick = { confirmed++ },
                            ) { Text(if (destructive) "Delete" else "Save") }
                        },
                        dismissButton = {
                            YomuSecondaryButton(onClick = { cancelled++ }) { Text("Cancel") }
                        },
                    )
                }
            }
        }
        compose.onNode(hasText("Save")).assertIsDisplayed().performClick()
        compose.onNode(hasText("Cancel")).assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals(1, confirmed)
        assertEquals(1, cancelled)

        destructive = true
        compose.waitForIdle()
        compose.onNode(hasText("Delete")).assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals(2, confirmed)
    }

    @Test
    fun radialWheelLabelModesRespectPreferenceAndAccessibility() {
        var mode by mutableStateOf(RadialWheelLabelMode.SHORT)
        var state by mutableStateOf<RadialState?>(
            RadialState(
                anchor = Offset(540f, 960f),
                actions = listOf(
                    RadialAction(Icons.Default.Delete, "Remove from library", destructive = true, shortLabel = "Remove") {},
                    RadialAction(Icons.Default.Info, "Details", shortLabel = "Details") {},
                    RadialAction(Icons.Default.Star, "Add to favorites", shortLabel = "Favorite") {},
                ),
            ),
        )
        compose.setContent {
            YomuTheme {
                CompositionLocalProvider(LocalRadialLabelMode provides mode) {
                    Box(Modifier.fillMaxSize()) {
                        state?.let { RadialMenu(state = it, dragSelect = false, onDismiss = { state = null }) }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        // SHORT shows concise label and preserves full label in accessibility contentDescription.
        compose.onNode(hasText("Remove")).assertIsDisplayed()
        assertTrue(compose.onAllNodes(hasText("Remove from library")).fetchSemanticsNodes().isEmpty())
        compose.onNode(hasContentDescription("Remove from library")).assertIsDisplayed()

        // ICONS_ONLY hides text inside the ring while keeping contentDescription intact.
        mode = RadialWheelLabelMode.ICONS_ONLY
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(hasText("Remove")).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodes(hasText("Remove from library")).fetchSemanticsNodes().isEmpty())
        compose.onNode(hasContentDescription("Remove from library")).assertIsDisplayed()

        // FULL shows the complete unshortened action label inside the ring.
        mode = RadialWheelLabelMode.FULL
        compose.waitForIdle()
        compose.onNode(hasText("Remove from library")).assertIsDisplayed()
    }

    @Test
    fun radialHostSingleGestureHoldDragReleaseRunsHoveredAction() = radialDrag("release", "Top")

    @Test
    fun cancellingRadialDragDoesNotChooseHoveredAction() = radialDrag("cancel", null)

    @Test
    fun secondPointerCancelsRadialDrag() = radialDrag("second", null)

    private fun radialDrag(end: String, expected: String?) {
        var chosen by mutableStateOf<String?>(null)
        compose.setContent {
            YomuTheme {
                CompositionLocalProvider(LocalRadialDrag provides true) {
                    val controller = rememberRadialWheelController()
                    val actions = listOf(
                        RadialAction(Icons.Default.Star, "Top", shortLabel = "Top") { chosen = "Top" },
                        RadialAction(Icons.Default.Check, "Right", shortLabel = "Right") { chosen = "Right" },
                        RadialAction(Icons.Default.Bookmark, "Bottom", shortLabel = "Bottom") { chosen = "Bottom" },
                        RadialAction(Icons.Default.Share, "Left", shortLabel = "Left") { chosen = "Left" },
                    )
                    Box(Modifier.fillMaxSize().radialHost(controller), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .size(120.dp)
                                .pointerInput(Unit) {
                                    detectTapGestures(onLongPress = { controller.open(actions, "Book") })
                                },
                        ) {
                            Text("Hold target", modifier = Modifier.align(Alignment.Center))
                        }
                        controller.state?.let { st ->
                            RadialMenu(state = st, dragSelect = controller.dragSelect, onDismiss = controller::dismiss)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Hold target").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 200L)
            moveBy(Offset(0f, -220f))
            when (end) {
                "cancel" -> cancel()
                "second" -> {
                    down(1, center)
                    up(1)
                    up(0)
                }
                else -> up()
            }
        }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals(expected, chosen)
    }

    @Test
    fun coverThemeKeepsAppAccentWhenDisabledAndAppliesCoverWhenEnabled() {
        var coverAccentEnabled by mutableStateOf(false)
        var basePrimary: Color = Color.Unspecified
        var resolvedPrimary: Color = Color.Unspecified
        compose.setContent {
            YomuTheme {
                basePrimary = MaterialTheme.colorScheme.primary
                CompositionLocalProvider(LocalCoverAccentEnabled provides coverAccentEnabled) {
                    CoverTheme(Color(0xFF0077FF)) {
                        resolvedPrimary = MaterialTheme.colorScheme.primary
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals(basePrimary, resolvedPrimary)

        coverAccentEnabled = true
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertNotEquals(basePrimary, resolvedPrimary)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun onlineLibraryFilterAndSortControlsOpenDistinctMenus() {
        runBlocking {
            val db = GlobalContext.get().get<YomuDatabase>()
            val now = System.currentTimeMillis()
            db.catalog().insert(
                CatalogItemEntity(
                    sourceId = 9_999_998L,
                    url = "/t1",
                    title = "Sample Entry",
                    author = "Author",
                    artist = null,
                    description = "Summary",
                    genres = "Action",
                    status = 1,
                    coverUrl = null,
                    type = "MANGA",
                    favorite = true,
                    categoryId = null,
                    addedAt = now,
                    lastUpdateAt = now,
                    initialized = true,
                ),
            )
        }
        compose.setContent {
            YomuTheme {
                val catalog = koinViewModel<CatalogHomeViewModel>()
                OnlineLibraryPane(
                    viewModel = catalog,
                    snackbar = remember { SnackbarHostState() },
                    query = "",
                    topInset = 0.dp,
                    gridState = rememberLazyGridState(),
                    onOpenTitle = {},
                    onBrowse = {},
                )
            }
        }
        compose.awaitText("Sample Entry")
        compose.awaitText("Filter")
        compose.awaitText("Last update")

        // Filter button opens the filter sheet (not sort radio options).
        compose.onNodeWithText("Filter").performClick()
        compose.awaitText("With unread chapters")
        assertTrue(compose.onAllNodes(hasText("Date added")).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()

        // Sort button opens the sort dropdown menu (not filter checkboxes).
        compose.onNodeWithText("Last update").performClick()
        compose.awaitText("Date added")
        assertTrue(compose.onAllNodes(hasText("With unread chapters")).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Date added").performClick()
        compose.awaitText("Date added")
    }

    @Test
    fun nowPlayingBarSwipeDownDismissesAndUnmountsCleanlyWithoutResetBounce() {
        var visible by mutableStateOf(true)
        var swipedDown by mutableStateOf(false)
        compose.setContent {
            YomuTheme {
                Box(Modifier.fillMaxSize().padding(top = 240.dp)) {
                    AnimatedVisibility(
                        visible = visible,
                        enter = EnterTransition.None,
                        exit = if (swipedDown) ExitTransition.None else slideOutVertically { it / 2 } + fadeOut(),
                    ) {
                        NowPlayingBar(
                            state = PlayerSnapshot(
                                bookId = 7L,
                                bookTitle = "Dismissible Audiobook",
                                trackTitle = "Chapter 2",
                                artworkUri = null,
                                isPlaying = true,
                                isBuffering = false,
                                playWhenReady = true,
                                track = 1,
                                trackCount = 5,
                                positionMs = 15_000L,
                                durationMs = 90_000L,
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
                            onSwipeDown = {
                                swipedDown = true
                                visible = false
                            },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        val bounds = compose.onNode(hasText("Dismissible Audiobook")).fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput {
            down(bounds.center)
            moveTo(Offset(bounds.center.x, bounds.center.y + 260f))
            up()
        }
        compose.mainClock.advanceTimeBy(350)
        compose.waitForIdle()
        assertTrue(swipedDown)
        assertTrue(compose.onAllNodes(hasText("Dismissible Audiobook")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun nowPlayingBarSwipeDownStaysDismissedWhenUnmountIsDelayed() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val stopLabel = ctx.getString(AudioR.string.audio_stop)
        var swipedDownCount by mutableIntStateOf(0)
        var stopCount by mutableIntStateOf(0)
        compose.setContent {
            YomuTheme {
                Box(Modifier.fillMaxSize().padding(top = 240.dp)) {
                    NowPlayingBar(
                        state = PlayerSnapshot(
                            bookId = 8L,
                            bookTitle = "Delayed Unmount Audiobook",
                            trackTitle = "Chapter 3",
                            artworkUri = null,
                            isPlaying = true,
                            isBuffering = false,
                            playWhenReady = true,
                            track = 0,
                            trackCount = 3,
                            positionMs = 10_000L,
                            durationMs = 90_000L,
                            speed = 1f,
                            sleepAt = 0L,
                            sleepEndOfChapter = false,
                            skipSilence = false,
                            error = null,
                        ),
                        onOpen = {},
                        onToggle = {},
                        onStop = { stopCount++ },
                        onSeek = {},
                        onSwipeDown = { swipedDownCount++ },
                    )
                }
            }
        }
        compose.waitForIdle()
        // The cover fallback also renders the title, sometimes with zero area. Swipe the open-player action.
        val bounds = compose.onNode(hasText("Delayed Unmount Audiobook") and hasClickAction())
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput {
            down(bounds.center)
            moveTo(Offset(bounds.center.x, bounds.center.y + 260f))
            up()
        }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals(1, swipedDownCount)

        // Even while still in the tree before unmount, the bar must stay dismissed (disabled & hidden, never snapping back).
        compose.onNode(hasContentDescription(stopLabel)).performClick()
        compose.waitForIdle()
        assertEquals(0, stopCount)
    }
}
