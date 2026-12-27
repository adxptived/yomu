package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.AnimatedCountLabel
import app.yomu.core.ui.components.AnimatedCounter
import app.yomu.core.ui.components.AudioWaveIcon
import app.yomu.core.ui.components.BellSwingIcon
import app.yomu.core.ui.components.BookmarkAnimatedIcon
import app.yomu.core.ui.components.ConnectedActionButtons
import app.yomu.core.ui.components.CopyCheckIcon
import app.yomu.core.ui.components.DeleteLidIcon
import app.yomu.core.ui.components.DownloadIconState
import app.yomu.core.ui.components.DownloadStateIcon
import app.yomu.core.ui.components.ExpandChevronIcon
import app.yomu.core.ui.components.ExpandableText
import app.yomu.core.ui.components.ExpressiveMenu
import app.yomu.core.ui.components.ExpressiveMenuItem
import app.yomu.core.ui.components.ExpressiveSlider
import app.yomu.core.ui.components.FilterAdjustIcon
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.GridListMorphIcon
import app.yomu.core.ui.components.HeartFillAnimatedIcon
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.PaperPressIndication
import app.yomu.core.ui.components.PlayPauseMorphIcon
import app.yomu.core.ui.components.RefreshSpinIcon
import app.yomu.core.ui.components.SearchCloseMorphIcon
import app.yomu.core.ui.components.SettingsGearSpinIcon
import app.yomu.core.ui.components.ShuffleAnimatedIcon
import app.yomu.core.ui.components.SortDirectionIcon
import app.yomu.core.ui.components.SpeedometerAnimatedIcon
import app.yomu.core.ui.components.TargetConvergeIcon
import app.yomu.core.ui.components.TocSpreadIcon
import app.yomu.core.ui.components.VisibilitySlashIcon
import app.yomu.core.ui.components.YomuBadge
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuCircularProgress
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuFab
import app.yomu.core.ui.components.YomuListItem
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuRadioButton
import app.yomu.core.ui.components.YomuRatingBar
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.YomuTriStateCheckbox
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.connectedLeadingShape
import app.yomu.core.ui.components.connectedTrailingShape
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.ThemeReveal
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.reader.BookmarkRibbon
import app.yomu.ui.YomuRevealOverlay
import org.junit.After
import org.junit.Assert.assertEquals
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
                if (dialogOpen.value) {
                    YomuDialog(
                        title = { Text("Dialog Title") },
                        text = { Text("Body copy") },
                        onDismissRequest = { dismissed = true; dialogOpen.value = false },
                        confirmButton = {
                            YomuTextButton(onClick = { dismissed = true; dialogOpen.value = false }) {
                                Text("Close")
                            }
                        },
                    )
                }
            }
        }
        compose.onNodeWithText("Dialog Title").assertIsDisplayed()
        compose.onNodeWithText("Body copy").assertIsDisplayed()
        compose.onNodeWithText("Action One").performClick()
        assertTrue(menuClicked)

        compose.onNodeWithText("Close").performClick()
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

    @Test
    fun velvetIconsAndControlsHandleKeyframesAndMidFlightInterrupts() {
        val active = mutableStateOf(false)
        val triState = mutableStateOf(ToggleableState.Off)
        val rating = mutableIntStateOf(2)
        val loading = mutableStateOf(false)
        val done = mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            YomuTheme {
                Column {
                    Row {
                        BookmarkAnimatedIcon(bookmarked = active.value, contentDescription = "Bookmark")
                        DownloadStateIcon(
                            state = if (active.value) DownloadIconState.Done else DownloadIconState.Downloading,
                            progress = 0.5f,
                            contentDescription = "Download",
                        )
                        RefreshSpinIcon(spinning = active.value, trigger = if (active.value) 1 else 0, contentDescription = "Refresh")
                        PlayPauseMorphIcon(playing = active.value, contentDescription = "PlayPause")
                        AudioWaveIcon(active = active.value, contentDescription = "Wave")
                        SearchCloseMorphIcon(isClose = active.value, contentDescription = "SearchClose")
                        FilterAdjustIcon(active = active.value, contentDescription = "FilterAdjust")
                        SortDirectionIcon(ascending = active.value, contentDescription = "SortDir")
                        VisibilitySlashIcon(hidden = active.value, contentDescription = "Visibility")
                        BellSwingIcon(trigger = if (active.value) 1 else 0, contentDescription = "Bell")
                        CopyCheckIcon(copied = active.value, contentDescription = "Copy")
                        DeleteLidIcon(open = active.value, contentDescription = "Delete")
                        ExpandChevronIcon(expanded = active.value, contentDescription = "Expand")
                    }
                    Row {
                        HeartFillAnimatedIcon(filled = active.value, contentDescription = "Heart")
                        GridListMorphIcon(isGrid = active.value, contentDescription = "GridList")
                        ShuffleAnimatedIcon(trigger = if (active.value) 1 else 0, contentDescription = "Shuffle")
                        SpeedometerAnimatedIcon(expanded = active.value, contentDescription = "Speedometer")
                        TargetConvergeIcon(trigger = if (active.value) 1 else 0, contentDescription = "Target")
                        TocSpreadIcon(trigger = if (active.value) 1 else 0, contentDescription = "Toc")
                        SettingsGearSpinIcon(trigger = if (active.value) 1 else 0, contentDescription = "Gear")
                    }
                    YomuSwitch(checked = active.value, onCheckedChange = { active.value = it }, modifier = Modifier.testTag("sw"))
                    YomuCheckbox(checked = active.value, onCheckedChange = { active.value = it }, modifier = Modifier.testTag("cb"))
                    YomuTriStateCheckbox(state = triState.value, onClick = {
                        triState.value = when (triState.value) {
                            ToggleableState.Off -> ToggleableState.On
                            ToggleableState.On -> ToggleableState.Indeterminate
                            ToggleableState.Indeterminate -> ToggleableState.Off
                        }
                    }, modifier = Modifier.testTag("tri"))
                    YomuRadioButton(selected = active.value, onClick = { active.value = !active.value }, modifier = Modifier.testTag("rb"))
                    YomuRatingBar(rating = rating.intValue, onRatingChange = { rating.intValue = it })
                    GlassButton(
                        onClick = {},
                        loading = loading.value,
                        done = done.value,
                        modifier = Modifier.testTag("glass-btn"),
                    ) { Text("Save changes") }
                }
            }
        }
        // Frame 0%
        compose.mainClock.advanceTimeByFrame()
        val idleWidth = compose.onNodeWithTag("glass-btn").getUnclippedBoundsInRoot().let { it.right - it.left }

        // Start transitions and interrupt at ~30% (140 ms) and ~70% (320 ms)
        compose.runOnUiThread {
            active.value = true
            triState.value = ToggleableState.On
            rating.intValue = 5
            loading.value = true
        }
        compose.mainClock.advanceTimeBy(140L) // ~30%
        val loadingWidth = compose.onNodeWithTag("glass-btn").getUnclippedBoundsInRoot().let { it.right - it.left }
        assertEquals(idleWidth.value, loadingWidth.value, 1.5f)

        // Interrupt mid-flight back and forward
        compose.runOnUiThread {
            active.value = false
            triState.value = ToggleableState.Indeterminate
        }
        compose.mainClock.advanceTimeBy(180L) // ~70%
        compose.runOnUiThread {
            active.value = true
            loading.value = false
            done.value = true
        }
        compose.mainClock.advanceTimeBy(800L) // 100% settled
        val doneWidth = compose.onNodeWithTag("glass-btn").getUnclippedBoundsInRoot().let { it.right - it.left }
        assertEquals(idleWidth.value, doneWidth.value, 1.5f)
        compose.onNodeWithContentDescription("Bookmark").assertIsDisplayed()
        compose.onNodeWithContentDescription("PlayPause").assertIsDisplayed()
        compose.onNodeWithContentDescription("FilterAdjust").assertIsDisplayed()
    }

    @Test
    fun yomuControlsMeetTouchTargetsAndRenderAcrossLightDarkAndAmoled() {
        val count = mutableIntStateOf(3)
        val query = mutableStateOf("hello")
        val themeIndex = mutableIntStateOf(0)
        val modes = listOf(
            ThemeConfig(mode = ThemeMode.LIGHT),
            ThemeConfig(mode = ThemeMode.DARK),
            ThemeConfig(mode = ThemeMode.DARK, amoled = true),
        )
        compose.setContent {
            val idx = themeIndex.intValue
            YomuTheme(modes[idx]) {
                CompositionLocalProvider(LocalReduceMotion provides (idx == 2)) {
                    Column {
                        Row {
                            YomuSwitch(checked = true, onCheckedChange = {}, modifier = Modifier.testTag("sw"))
                            YomuCheckbox(checked = true, onCheckedChange = {}, modifier = Modifier.testTag("cb"))
                            YomuRadioButton(selected = true, onClick = {}, modifier = Modifier.testTag("rb"))
                            YomuTextButton(onClick = {}, modifier = Modifier.testTag("tb")) { Text("Action") }
                        }
                        Row {
                            AnimatedCounter(count = count.intValue, modifier = Modifier.testTag("counter"))
                            AnimatedCountLabel(count = count.intValue, formatted = "${count.intValue} selected")
                            YomuBadge(text = "", visible = true, modifier = Modifier.testTag("dot"))
                            YomuBadge(text = "7", modifier = Modifier.testTag("badge"))
                        }
                        YomuProgressBar(progress = 0.65f)
                        YomuCircularProgress(progress = 0.65f)
                        ExpandableText(text = "Line 1\nLine 2\nLine 3\nLine 4\nLine 5", collapsedMaxLines = 2)
                        YomuListItem(headlineContent = { Text("Item") }, onClick = {})
                        YomuFab(text = "Add", icon = ActionIcons.Add, onClick = {}, expanded = idx != 1)
                        GlassTextField(value = query.value, onValueChange = { query.value = it }, onClear = { query.value = "" })
                    }
                }
            }
        }
        for (idx in modes.indices) {
            compose.runOnUiThread { themeIndex.intValue = idx }
            compose.waitForIdle()
            compose.onNodeWithTag("sw").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            compose.onNodeWithTag("cb").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            compose.onNodeWithTag("rb").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            compose.onNodeWithTag("tb").assertHeightIsAtLeast(48.dp)
            compose.onNodeWithTag("dot").assertIsDisplayed()
            compose.onNodeWithTag("badge").assertIsDisplayed()
        }
        compose.runOnUiThread { count.intValue = 12 }
        compose.waitForIdle()
        compose.onNodeWithText("12 selected").assertIsDisplayed()
        compose.onNodeWithTag("counter").assertIsDisplayed()
    }
}
