package app.yomu

import androidx.compose.foundation.lazy.items
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.layoutChangeMotion
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.yomu.core.common.UiState
import app.yomu.core.database.BookEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.ChoiceDialog
import app.yomu.core.ui.components.FloatingNavBar
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalNavBarInset
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.NavTab
import app.yomu.core.ui.components.PagerDots
import app.yomu.core.ui.components.SkeletonBox
import app.yomu.core.ui.components.StateContent
import app.yomu.core.ui.components.TabCrossfade
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.item
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.components.yomuAnimateContentSize
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.domain.repository.StatsRepository
import app.yomu.navigation.TabsHost
import app.yomu.navigation.TabsState
import app.yomu.navigation.TopLevel
import app.yomu.profile.ProfileScreen
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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

@OptIn(ExperimentalRoborazziApi::class, ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class MotionTransitionsScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val dark = ThemeConfig(mode = ThemeMode.DARK)

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun settingsDrillDownSupportsBackAndPredictiveBackCancelAndCommit() {
        val settings = GlobalContext.get().get<AppSettings>()
        val koin = GlobalContext.get()
        runBlocking {
            settings.whatsNewSeen.set(BuildConfig.VERSION_CODE.toLong())
            settings.onboardingDone.set(true)
        }
        compose.setContent {
            YomuTheme(dark) {
                app.yomu.feature.settings.SettingsScreen(
                    viewModel = koinViewModel(),
                    links = app.yomu.feature.settings.SettingsLinks(),
                )
            }
        }
        compose.awaitText("Search settings")
        val initialSearchTop = compose.onAllNodes(hasSetTextAction())[0].getUnclippedBoundsInRoot().top

        compose.onNode(hasText("Appearance") and hasClickAction()).performClick()
        compose.awaitText("Theme")

        // Cancel predictive back inside section: section stays open.
        compose.activityRule.scenario.onActivity { activity ->
            val dispatcher = activity.onBackPressedDispatcher
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 300f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(140f, 300f, 0.45f, BackEventCompat.EDGE_LEFT))
        }
        compose.mainClock.advanceTimeByFrame()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Theme").assertIsDisplayed()

        // Commit predictive back: returns to Settings root with identical resting search position.
        compose.activityRule.scenario.onActivity { activity ->
            val dispatcher = activity.onBackPressedDispatcher
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 300f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(240f, 300f, 0.78f, BackEventCompat.EDGE_LEFT))
        }
        compose.mainClock.advanceTimeByFrame()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.awaitText("Search settings")
        val returnedSearchTop = compose.onAllNodes(hasSetTextAction())[0].getUnclippedBoundsInRoot().top
        assertEquals(initialSearchTop, returnedSearchTop)

        // Ensure Koin stays initialized cleanly until tearDown.
        assertTrue(koin.getOrNull<AppSettings>() != null)
    }

    @Test
    fun activityOverviewToHistorySupportsPredictiveBackCancelAndCommit() {
        val db = GlobalContext.get().get<YomuDatabase>()
        val stats = GlobalContext.get().get<StatsRepository>()
        runBlocking {
            val bookId = db.books().insert(
                BookEntity(
                    title = "Motion Book", sortTitle = "Motion Book", authorsText = "Author", seriesName = null,
                    seriesId = null, seriesIndex = null, language = "en", description = null, publisher = null,
                    format = "EPUB", uri = "file:///motion-book.epub", isLinked = false, fileSize = 10,
                    fileHash = "motion-book", coverPath = null, status = "READING", isManga = false,
                    addedAt = 1, lastReadAt = null, progress = 0.2f, readerSettingsJson = null,
                ),
            )
            val now = System.currentTimeMillis()
            stats.recordSession(bookId, now - 15 * 60_000L, 15 * 60_000L, pages = 10, chars = 9_000L)
        }
        compose.setContent {
            YomuTheme(dark) {
                ProfileScreen(
                    viewModel = koinViewModel(),
                    historyViewModel = koinViewModel(),
                    statsViewModel = koinViewModel(),
                    onOpenBook = {},
                    onBookDetails = {},
                    onReadChapter = {},
                    onOpenTitle = {},
                    onOpenSettings = {},
                )
            }
        }
        compose.awaitText("Motion Book")
        compose.onNode(hasText("History") and hasClickAction()).performClick()
        compose.awaitNode(hasText("History") and !hasClickAction())

        compose.activityRule.scenario.onActivity { activity ->
            val dispatcher = activity.onBackPressedDispatcher
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 300f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(120f, 300f, 0.4f, BackEventCompat.EDGE_LEFT))
        }
        compose.mainClock.advanceTimeByFrame()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNode(hasText("History") and !hasClickAction()).assertIsDisplayed()

        compose.activityRule.scenario.onActivity { activity ->
            val dispatcher = activity.onBackPressedDispatcher
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 300f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(240f, 300f, 0.8f, BackEventCompat.EDGE_LEFT))
        }
        compose.mainClock.advanceTimeByFrame()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.awaitText("Motion Book")
        compose.onNode(hasText("Activity sections")).assertIsDisplayed()
    }

    // Draw directly because a paused Compose clock cannot service a window capture's forced redraw.
    private fun brightness(x: Int, y: Int) = compose.runOnIdle {
        val bitmap = Bitmap.createBitmap(x + 1, y + 1, Bitmap.Config.ARGB_8888)
        try {
            compose.activity.findViewById<View>(android.R.id.content).draw(Canvas(bitmap))
            android.graphics.Color.red(bitmap.getPixel(x, y)) / 255f
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h640dp-xhdpi")
    fun swipeSharesTheCapsuleAndReducedMotionKeepsReaderLinesSubtle() {
        val reduce = mutableStateOf(false)
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.LIGHT)) {
                CompositionLocalProvider(LocalReduceMotion provides reduce.value) {
                    Column(Modifier.background(Color.White)) {
                        val pager = rememberPagerState(initialPageOffsetFraction = 0.4f) { 3 }
                        PagerDots(pager, active = Color.Black, inactive = Color.White)
                        SkeletonBox(Modifier.size(60.dp, 24.dp), Color.Black.copy(alpha = 0.12f))
                    }
                }
            }
        }
        // At 2x density the first dot ends near x=29 during the swipe, or x=40 at rest.
        assertTrue(brightness(35, 6) > 0.95f)
        compose.runOnIdle { reduce.value = true }
        assertTrue(brightness(35, 6) < 0.05f)
        assertTrue(brightness(35, 32) in 0.85f..0.96f)
    }

    @Test
    fun reversingTabSwitchDoesNotFlashTheInterruptedDestination() = checkReversal(slide = true)

    @Test
    fun reversingTabFadeKeepsTheCurrentBlend() = checkReversal(slide = false)

    private fun checkReversal(slide: Boolean) {
        val state = TabsState(TopLevel.LIBRARY)
        compose.setContent {
            YomuTheme(dark) {
                TabsHost(state, reduceMotion = false, slideTransition = slide) { tab ->
                    Surface(Modifier.fillMaxSize(), color = if (tab == TopLevel.LIBRARY) Color.Black else Color.White) {}
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        fun nextFrame(): Float {
            compose.mainClock.advanceTimeByFrame()
            return brightness(150, 150)
        }
        compose.runOnIdle { state.select(TopLevel.SETTINGS) }
        // A newly composed destination may need a layout pass before its first animation frame.
        val entry = List(6) { nextFrame() }
        val mid = entry.last()
        assertTrue("Expected a blend, got $entry", mid in 0.01f..0.9f)
        compose.runOnIdle { state.select(TopLevel.LIBRARY) }
        val reversal = List(5) { nextFrame() }
        assertTrue("Interrupted tab flashed from $mid to $reversal", reversal.max() <= mid + 0.18f)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(0f, brightness(150, 150), 0.01f)
    }

    @Test
    fun tabsHostRapidInterruptionAndReduceMotionSettleCleanly() {
        val state = TabsState(TopLevel.LIBRARY)
        val reduceMotion = mutableStateOf(false)
        compose.setContent {
            YomuTheme(dark) {
                TabsHost(state, reduceMotion = reduceMotion.value, slideTransition = true) { tab ->
                    Text("Tab ${tab.name}")
                }
            }
        }
        compose.onNodeWithText("Tab LIBRARY").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        for (delay in listOf(50L, 100L, 300L)) {
            for (tab in listOf(TopLevel.CATALOG, TopLevel.SETTINGS, TopLevel.LIBRARY)) {
                compose.runOnUiThread { state.select(tab) }
                compose.mainClock.advanceTimeBy(delay)
            }
            compose.mainClock.advanceTimeBy(1_000)
            compose.onNodeWithText("Tab LIBRARY").assertIsDisplayed()
            compose.onAllNodesWithText("Tab CATALOG").assertCountEquals(0)
            compose.onAllNodesWithText("Tab SETTINGS").assertCountEquals(0)
        }
        compose.runOnUiThread { state.select(TopLevel.CATALOG) }
        compose.mainClock.advanceTimeBy(80)
        compose.runOnUiThread { state.select(TopLevel.SETTINGS) }
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithText("Tab SETTINGS").assertIsDisplayed()
        compose.onAllNodesWithText("Tab LIBRARY").assertCountEquals(0)
        compose.onAllNodesWithText("Tab CATALOG").assertCountEquals(0)

        compose.runOnIdle {
            reduceMotion.value = true
            state.select(TopLevel.LIBRARY)
        }
        compose.waitForIdle()
        compose.onNodeWithText("Tab LIBRARY").assertIsDisplayed()
        compose.onAllNodesWithText("Tab SETTINGS").assertCountEquals(0)
    }

    @Test
    fun layoutSwitchOnlyRevealsTheCurrentModeAndHonorsReducedMotion() {
        var grid by mutableStateOf(true)
        var reduce by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalReduceMotion provides reduce) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.fillMaxSize().layoutChangeMotion(grid).background(Color.White)) {
                        Text(if (grid) "Grid" else "List")
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        try {
            fun frames(count: Int) = repeat(count) {
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
            }
            frames(2)
            assertTrue(brightness(150, 150) > 0.98f)
            compose.runOnIdle { grid = false }
            frames(4)
            compose.onAllNodesWithText("Grid").assertCountEquals(0)
            compose.onNodeWithText("List").assertIsDisplayed()
            val midway = brightness(150, 150)
            assertTrue("midway=$midway", midway in 0.35f..0.97f)
            frames(18)
            assertTrue(brightness(150, 150) > 0.98f)
            compose.runOnIdle { grid = true }
            frames(3)
            compose.runOnIdle { grid = false }
            frames(2)
            compose.onAllNodesWithText("List").assertCountEquals(1)
            compose.runOnIdle { reduce = true; grid = true }
            frames(2)
            assertTrue(brightness(150, 150) > 0.98f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun keyedBookRowsMoveWithoutLosingTheirIdentity() {
        var books by mutableStateOf(listOf("A", "B", "C"))
        var reduce by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalReduceMotion provides reduce) {
                LazyColumn {
                    items(books, key = { it }) { book ->
                        Text(book, motionItem().size(64.dp))
                    }
                }
            }
        }
        fun top() = compose.onNodeWithText("B").getUnclippedBoundsInRoot().top
        val start = top()
        compose.mainClock.autoAdvance = false
        try {
            fun frames(count: Int) = repeat(count) {
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
            }
            compose.runOnIdle { books = listOf("A", "C", "B") }
            frames(7)
            val middle = top()
            frames(20)
            val end = top()
            assertTrue("start=$start middle=$middle end=$end", start < middle && middle < end)
            compose.runOnIdle { books = listOf("A", "B", "D") }
            frames(24)
            compose.onNodeWithText("D").assertIsDisplayed()
            compose.onAllNodesWithText("C").assertCountEquals(0)
            assertEquals(start, top())
            compose.runOnIdle { reduce = true; books = listOf("A", "D", "B") }
            frames(2)
            assertEquals(end, top())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun skeletonFadesOnceAndCardResizesWithoutRestartingLoading() {
        var state by mutableStateOf<UiState<Int>>(UiState.Loading)
        var reduced by mutableStateOf(false)
        compose.setContent {
            YomuTheme(dark) {
                CompositionLocalProvider(LocalReduceMotion provides reduced) {
                    Column {
                        StateContent(
                            state = state,
                            loading = {
                                Box {
                                    SkeletonBox(Modifier.size(80.dp))
                                    Text("Loading")
                                }
                            },
                        ) { height ->
                            Box(Modifier.fillMaxWidth().yomuAnimateContentSize()) {
                                Text("Loaded", Modifier.size(height.dp))
                            }
                        }
                        Text("Next card")
                    }
                }
            }
        }
        // A new layer needs a layout pass before its fade and size clocks can start.
        fun frames(count: Int) = repeat(count) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        fun nextTop() = compose.onNodeWithText("Next card").getUnclippedBoundsInRoot().top
        compose.onNodeWithText("Loading").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { state = UiState.Data(80) }
            frames(5)
            compose.onNodeWithText("Loading").assertIsDisplayed()
            compose.onNodeWithText("Loaded").assertIsDisplayed()
            compose.mainClock.advanceTimeBy(600)
            compose.onAllNodesWithText("Loading").assertCountEquals(0)
            val start = nextTop()
            compose.runOnIdle { state = UiState.Data(200) }
            frames(10)
            val middle = nextTop()
            compose.onAllNodesWithText("Loading").assertCountEquals(0)
            compose.mainClock.advanceTimeBy(600)
            val end = nextTop()
            assertTrue(start < middle && middle < end)
            compose.runOnIdle {
                reduced = true
                state = UiState.Data(80)
            }
            frames(2)
            assertEquals(start, nextTop())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun ratingsSwitchKeepsOnlyTheSelectedScaleAccessible() {
        val reduced = mutableStateOf(false)
        compose.setContent {
            YomuTheme(dark) {
                CompositionLocalProvider(LocalReduceMotion provides reduced.value) {
                    app.yomu.profile.RatingsPane(koinViewModel(), {}, {}, 0.dp, 0)
                }
            }
        }
        compose.onNodeWithText("Stars").performClick()
        compose.awaitText("Average")
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithText("Tier List").performClick()
            compose.mainClock.advanceTimeBy(96)
            compose.onNodeWithText("In tiers").assertIsDisplayed()
            compose.onAllNodesWithText("Average").assertCountEquals(0)
            compose.onNodeWithText("1–10").performClick()
            compose.mainClock.advanceTimeBy(500)
            compose.onNodeWithText("Average").assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.runOnIdle { reduced.value = true }
        compose.onNodeWithText("Tier List").performClick()
        compose.onNodeWithText("In tiers").assertIsDisplayed()
        compose.onAllNodesWithText("Average").assertCountEquals(0)
    }

    @Test
    fun tabCrossfadePreservesSaveableStateAndRespectsReduceMotion() {
        val selected = mutableIntStateOf(0)
        val reduced = mutableStateOf(false)
        compose.setContent {
            YomuTheme(dark) {
                CompositionLocalProvider(LocalReduceMotion provides reduced.value) {
                    TabCrossfade(selected.intValue) { pane ->
                        var count by rememberSaveable { mutableIntStateOf(0) }
                        Column {
                            Text("Pane $pane count=$count")
                            Button(onClick = { count++ }) { Text("Inc $pane") }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Inc 0").performClick()
        compose.onNodeWithText("Pane 0 count=1").assertIsDisplayed()

        compose.runOnIdle { selected.intValue = 2 }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Pane 2 count=0").assertIsDisplayed()
        compose.onAllNodesWithText("Pane 0", substring = true).assertCountEquals(0)

        compose.runOnIdle {
            reduced.value = true
            selected.intValue = 0
        }
        compose.waitForIdle()
        compose.onNodeWithText("Pane 0 count=1").assertIsDisplayed()
    }

    @Test
    fun choiceDialogOptionTapSelectsAndDismisses() {
        var open by mutableStateOf(true)
        var picked by mutableStateOf("A")
        compose.setContent {
            YomuTheme(dark) {
                if (open) {
                    ChoiceDialog(
                        title = "Pick one",
                        options = listOf("A" to "Alpha", "B" to "Beta"),
                        selected = picked,
                        onSelect = { picked = it },
                        onDismiss = { open = false },
                    )
                }
            }
        }
        compose.onNodeWithText("Beta").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals("B", picked)
        assertTrue(!open)
    }

    @Test
    fun settingsPushAndPopMotionFramesRenderCleanly() {
        val settings = GlobalContext.get().get<AppSettings>()
        runBlocking {
            settings.whatsNewSeen.set(BuildConfig.VERSION_CODE.toLong())
            settings.onboardingDone.set(true)
        }
        compose.setContent {
            YomuTheme(dark) {
                app.yomu.feature.settings.SettingsScreen(
                    viewModel = koinViewModel(),
                    links = app.yomu.feature.settings.SettingsLinks(),
                )
            }
        }
        compose.awaitText("Search settings")
        compose.waitForIdle()
        val initialSearchTop = compose.onAllNodes(hasSetTextAction())[0].getUnclippedBoundsInRoot().top

        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("build/outputs/roborazzi/motion_audit/settings_00_root.png")

        compose.onNode(hasText("Appearance") and hasClickAction()).performClick()
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        captureScreenRoboImage("build/outputs/roborazzi/motion_audit/settings_02_push.png")
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        captureScreenRoboImage("build/outputs/roborazzi/motion_audit/settings_05_push.png")
        repeat(5) { compose.mainClock.advanceTimeByFrame() }
        captureScreenRoboImage("build/outputs/roborazzi/motion_audit/settings_10_section.png")

        compose.mainClock.autoAdvance = true
        compose.awaitText("Theme")
        compose.waitForIdle()

        compose.mainClock.autoAdvance = false
        compose.onNode(hasContentDescription("Back") and hasClickAction()).performClick()
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        captureScreenRoboImage("build/outputs/roborazzi/motion_audit/settings_13_pop.png")
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        captureScreenRoboImage("build/outputs/roborazzi/motion_audit/settings_16_pop.png")
        repeat(6) { compose.mainClock.advanceTimeByFrame() }
        captureScreenRoboImage("build/outputs/roborazzi/motion_audit/settings_22_rest.png")

        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(1_000)
        compose.awaitText("Search settings")
        val returnedSearchTop = compose.onAllNodes(hasSetTextAction())[0].getUnclippedBoundsInRoot().top
        assertEquals(initialSearchTop, returnedSearchTop)
    }

    @Test
    fun tabsHostWithNavBarMotionFramesRenderCleanly() {
        val tabOrder = listOf(TopLevel.LIBRARY, TopLevel.SETTINGS)
        val state = TabsState(TopLevel.LIBRARY)
        compose.setContent {
            YomuTheme(dark) {
                val backdrop = rememberHazeState()
                val shownTabs = listOf(NavTab.LIBRARY, NavTab.SETTINGS)
                val items = shownTabs.map { it.item() }
                Box(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalNavBarInset provides 84.dp) {
                        TabsHost(
                            state = state,
                            reduceMotion = false,
                            slideTransition = true,
                            tabOrder = tabOrder,
                            modifier = Modifier.fillMaxSize().hazeSource(backdrop),
                        ) { tab ->
                            val tabBackdrop = rememberHazeState()
                            Scaffold(
                                contentWindowInsets = topLevelContentInsets(),
                                topBar = {
                                    GlassTopBarBackground(tabBackdrop) {
                                        TopAppBar(
                                            colors = glassTopBarColors(),
                                            title = { Text(if (tab == TopLevel.LIBRARY) "Library pane" else "Settings pane") },
                                        )
                                    }
                                },
                            ) { padding ->
                                TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(tabBackdrop), drawBehindTopBar = true) {
                                    LazyColumn(
                                        contentPadding = PaddingValues(
                                            start = 16.dp,
                                            end = 16.dp,
                                            top = padding.calculateTopPadding() + 12.dp,
                                            bottom = padding.calculateBottomPadding() + 16.dp,
                                        ),
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        items(4) { idx ->
                                            Surface(
                                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                shape = MaterialTheme.shapes.large,
                                            ) {
                                                Text(
                                                    "${if (tab == TopLevel.LIBRARY) "Book card" else "Option row"} $idx",
                                                    modifier = Modifier.padding(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    FloatingNavBar(
                        items = items,
                        selected = tabOrder.indexOf(state.selected),
                        showLabels = true,
                        onSelect = { index -> tabOrder.getOrNull(index)?.let(state::select) },
                        onPress = { index -> tabOrder.getOrNull(index)?.let(state::prepare) },
                        backdrop = backdrop,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        compose.awaitText("Library pane")
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("build/outputs/roborazzi/motion_audit/tabs_00_start.png")

        val settingsTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText("Settings")
        compose.onNode(settingsTab).performClick()
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        captureScreenRoboImage("build/outputs/roborazzi/motion_audit/tabs_03_exit.png")
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        captureScreenRoboImage("build/outputs/roborazzi/motion_audit/tabs_06_enter.png")
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/motion_audit/tabs_12_end.png")
        compose.onNodeWithText("Settings pane").assertIsDisplayed()
        compose.onAllNodesWithText("Library pane").assertCountEquals(0)
        compose.mainClock.autoAdvance = false
        for (tab in listOf("Library", "Settings", "Library", "Settings", "Library")) {
            compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText(tab)).performClick()
            compose.mainClock.advanceTimeBy(if (tab == "Library") 90 else 210)
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Library pane").assertIsDisplayed()
        compose.onAllNodesWithText("Settings pane").assertCountEquals(0)
    }
}
