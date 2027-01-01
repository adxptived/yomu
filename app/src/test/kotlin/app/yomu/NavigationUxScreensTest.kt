package app.yomu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.webkit.WebView
import androidx.activity.BackEventCompat
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasImeAction
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performImeAction
import androidx.core.view.descendants
import app.yomu.core.datastore.AppSettings
import app.yomu.data.book.EpubBuilder
import app.yomu.data.book.EpubMeta
import app.yomu.data.library.ImportOutcome
import app.yomu.data.library.ImportService
import app.yomu.feature.dictionary.DictionaryViewModel
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Settings search (phone and the tablet two-pane layout) and the reader's first-run tap-zone diagram. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = IsolatedSettingsApplication::class)
class NavigationUxScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<YomuActivity>()

    @After
    fun tearDown() {
        stopKoin()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun awaitText(text: String) = compose.awaitText(text)

    private fun shot(name: String) {
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun tab(label: String) = hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun skipOnboarding() {
        compose.waitUntil(20_000) {
            listOf("Welcome to Yomu", "Library").any { compose.onAllNodes(hasText(it, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        }
        if (compose.onAllNodes(hasText("Welcome to Yomu")).fetchSemanticsNodes().isNotEmpty()) {
            compose.onAllNodesWithText("Next")[0].performClick()
            awaitText("Appearance")
            compose.onAllNodesWithText("Next")[0].performClick()
            awaitText("What genres do you like?")
            compose.onAllNodesWithText("Skip")[0].performClick()
            awaitText("Where are your books?")
            compose.onAllNodesWithText("Get started")[0].performClick()
        }
        awaitText("Library")
    }

    private fun searchSettings(query: String) {
        compose.onAllNodes(tab("Settings"))[0].performClick()
        awaitText("Search settings")
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(query)
        awaitText("Settings ›")
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun sourceAddressCanBeCorrectedAfterValidationFails() {
        skipOnboarding()
        compose.onAllNodes(tab("Catalog"))[0].performClick()
        val sources = hasContentDescription("Sources", substring = true) and hasClickAction()
        compose.awaitNode(sources)
        compose.onNode(sources).performClick()
        awaitText("Mine")
        compose.onNode(hasText("Add") and hasClickAction()).performClick()
        awaitText("Import")
        compose.onNode(hasText("Import") and hasClickAction()).performClick()
        awaitText("Source link")
        val linkField = hasImeAction(ImeAction.Done) and hasSetTextAction()
        compose.awaitNode(linkField)
        val invalid = "ftp://example.test/episode.mp3"
        compose.onNode(linkField).performTextInput(invalid)
        compose.onNode(linkField).performImeAction()
        awaitText("The source was not added")
        compose.onNode(hasText("Change the address") and hasClickAction()).performClick()
        awaitText(invalid)
        compose.onNode(linkField).performTextReplacement("https://example.test/episode.mp3")
        compose.onNode(linkField).performImeAction()
        awaitText("What was found")
        awaitText("Audio")
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun lightCompactLargeTextRoutes() = auditTopLevelRoutes("LIGHT", amoled = false, fontScale = 2f)

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun darkCompactRoutes() = auditTopLevelRoutes("DARK", amoled = false, fontScale = 1f)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun amoledExpandedLargeTextRoutes() = auditTopLevelRoutes("DARK", amoled = true, fontScale = 2f)

    private fun auditTopLevelRoutes(mode: String, amoled: Boolean, fontScale: Float) {
        val settings = GlobalContext.get().get<AppSettings>()
        runBlocking {
            settings.dynamicColor.set(false)
            settings.themeMode.set(mode)
            settings.amoled.set(amoled)
        }
        RuntimeEnvironment.setFontScale(fontScale)
        compose.activityRule.scenario.recreate()
        org.junit.Assert.assertEquals(fontScale, compose.activity.resources.configuration.fontScale)
        skipOnboarding()
        val scenario = if (amoled) "amoled_expanded" else "${mode.lowercase()}_compact"
        compose.onAllNodes(tab("Library"))[0].assertIsDisplayed()
        shot("ui_audit_${scenario}_library")

        compose.onAllNodes(tab("Catalog"))[0].performClick()
        awaitText("Internet Archive")
        val sources = hasContentDescription("Sources", substring = true) and hasClickAction()
        compose.awaitNode(sources)
        compose.onNode(sources).assertIsDisplayed().performClick()
        awaitText("Mine")
        compose.awaitNode(hasSetTextAction())
        shot("ui_audit_${scenario}_catalog")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.awaitNode(sources)
        compose.onNode(sources).assertIsDisplayed()

        searchSettings("font")
        compose.onAllNodes(hasText("Settings ›", substring = true))[0].performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onAllNodesWithText("Font size")[0].assertIsDisplayed()
        if (!amoled) {
            val fontSlider = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress) and SemanticsMatcher(
                "font scale range",
            ) { it.config[SemanticsProperties.ProgressBarRangeInfo].range == 50f..250f }
            val slider = compose.onNode(fontSlider)
            val navigation = compose.onAllNodes(tab("Settings"))[0]
            assertTrue("Font size slider is covered by the bottom navigation",
                slider.getUnclippedBoundsInRoot().bottom <= navigation.getUnclippedBoundsInRoot().top)
        }
        shot("ui_audit_${scenario}_settings")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun phoneSettingsSearch() {
        skipOnboarding()
        searchSettings("font")
        shot("320_settings_search_results")
        compose.onAllNodes(hasText("Settings ›", substring = true))[0].performClick()
        compose.mainClock.advanceTimeBy(2_000)
        // The found option is scrolled to and flashed inside its section.
        compose.onNodeWithText("Font size").assertIsDisplayed()
        shot("321_settings_search_opened")
        // Back from the section: the search field keeps the query and the results are still listed.
        compose.onAllNodes(hasContentDescription("Back"))[0].performClick()
        compose.mainClock.advanceTimeBy(1_000)
        awaitText("Settings ›")
        compose.onNode(hasText("font") and hasSetTextAction()).assertExists()
    }

    /** 2.20.0: the journal renamed the profile tab; settings search finds its blocks by the everyday word. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun journalBlocksAreFoundInSettingsSearch() {
        skipOnboarding()
        compose.onAllNodes(tab("Settings"))[0].performClick()
        awaitText("Search settings")
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("journal")
        awaitText("Activity")
        shot("326_settings_search_journal")
        // The section itself is the result: its row opens the Activity blocks (skip the bottom nav tab with Role.Tab).
        val sectionRow = hasText("Activity") and hasClickAction() and
            SemanticsMatcher("not a tab") { SemanticsProperties.Role !in it.config || it.config[SemanticsProperties.Role] != Role.Tab }
        compose.awaitNode(sectionRow)
        compose.onAllNodes(sectionRow)[0].performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onAllNodesWithText("Activity blocks")[0].assertIsDisplayed()
        shot("327_settings_journal_opened")
        compose.onAllNodes(hasContentDescription("Back"))[0].performClick()
        compose.mainClock.advanceTimeBy(1_000)
        awaitText("Settings ›")
        compose.onNode(hasText("journal") and hasSetTextAction()).assertExists()
    }

    /** "Reduce motion" is found by "animations", not only by its own label (the plan's acceptance). */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun reduceMotionIsFoundByAnimations() {
        skipOnboarding()
        searchSettings("animations")
        awaitText("Reduce motion")
        shot("328_settings_search_animations")
        compose.onAllNodes(hasText("Settings ›", substring = true))[0].performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onAllNodesWithText("Reduce motion")[0].assertIsDisplayed()
        shot("329_settings_reduce_motion_opened")
    }

    @Test
    fun cancellingPredictiveBackKeepsTheActiveTab() {
        skipOnboarding()
        compose.onAllNodes(tab("Settings"))[0].performClick()
        awaitText("Search settings")
        compose.activityRule.scenario.onActivity { activity ->
            val dispatcher = activity.onBackPressedDispatcher
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 300f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(120f, 300f, 0.45f, BackEventCompat.EDGE_LEFT))
        }
        compose.mainClock.advanceTimeByFrame()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNode(tab("Settings") and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).assertIsDisplayed()
        compose.onAllNodesWithText("Search settings")[0].assertIsDisplayed()
    }

    @Test
    fun editingLookupClearsThePreviousResult() {
        skipOnboarding()
        val model = GlobalContext.get().get<DictionaryViewModel>()
        compose.runOnIdle {
            model.search("zz_yomu_lookup_regression_927")
            assertTrue(model.result.value == app.yomu.core.common.UiState.Loading)
            model.setQuery("another word")
            org.junit.Assert.assertNull(model.result.value)
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun tabletSettingsTwoPane() {
        skipOnboarding()
        compose.onAllNodes(tab("Settings"))[0].performClick()
        awaitText("Search settings")
        shot("322_tablet_settings_two_pane")
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("font")
        awaitText("Settings ›")
        compose.onAllNodes(hasText("Settings ›", substring = true))[0].performClick()
        compose.mainClock.advanceTimeBy(2_000)
        // The pane shows the found option; the root beside it keeps the query and the results.
        compose.onAllNodesWithText("Font size")[0].assertIsDisplayed()
        compose.onAllNodes(hasText("Settings ›", substring = true))[0].assertIsDisplayed()
        shot("323_tablet_settings_search_opened")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun readerTapZonesOnFirstOpen() {
        skipOnboarding()
        resetScreenState()
        compose.onAllNodes(tab("Library"))[0].performClick()
        val bmp = Bitmap.createBitmap(300, 450, Bitmap.Config.ARGB_8888).also { Canvas(it).drawPaint(Paint().apply { color = 0xFF7C3AED.toInt() }) }
        val png = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val epub = File(compose.activity.cacheDir, "zones.epub")
        EpubBuilder(EpubMeta(title = "Zones", authors = listOf("A. Reader"), language = "en")).apply {
            coverHref = addResource("cover.png", "image/png", png)
            addChapter("Chapter 1", "<p>First page.</p>")
        }.writeTo(epub)
        val outcome = runBlocking { GlobalContext.get().get<ImportService>().importLocalFile(epub, "zones.epub") }
        assertTrue("import failed: $outcome", outcome is ImportOutcome.Added)
        awaitText("Zones")
        compose.mainClock.advanceTimeBy(1_000)
        // A tile opens the card; the card's read action opens the reader with the first-run tap zones.
        compose.onAllNodesWithText("Zones")[0].performClick()
        val readAction = hasText("Read") and hasClickAction()
        compose.awaitNode(readAction)
        // The card's read action is the wide "Read" button (the tile itself opens the card, not the reader).
        compose.onNode(readAction).performClick()
        // Robolectric does not execute reader.js. Drive its actual ready callback
        // only after checking that the layout overlay covers the unrestored book.
        awaitText("Laying out the pages…")
        compose.waitUntil(10_000) {
            val root = compose.activity.window.decorView as android.view.ViewGroup
            root.descendants.filterIsInstance<WebView>()
                .any { org.robolectric.Shadows.shadowOf(it).getJavascriptInterface("YomuBridge") != null }
        }
        compose.runOnIdle {
            val root = compose.activity.window.decorView as android.view.ViewGroup
            val bridge = root.descendants.filterIsInstance<WebView>()
                .mapNotNull { org.robolectric.Shadows.shadowOf(it).getJavascriptInterface("YomuBridge") }
                .single()
            bridge.javaClass.getDeclaredMethod("onReady", String::class.java).apply {
                isAccessible = true
                invoke(bridge, """{"pages":1,"starts":[0]}""")
            }
        }
        awaitText("Next")
        shot("324_reader_tap_zones")
        compose.onAllNodesWithText("Got it")[0].performClick()
        awaitText("Long-press a word")
        shot("325_reader_hint_after_zones")
    }
}
