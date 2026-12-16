package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.reader.TtsMiniPlayerOverlay
import app.yomu.feature.reader.TtsRulesDialog
import app.yomu.feature.reader.TtsRulesPanel
import app.yomu.feature.settings.SettingsLinks
import app.yomu.feature.settings.SettingsScreen
import app.yomu.feature.settings.SettingsSection
import app.yomu.feature.settings.SettingsViewModel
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class TtsUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun miniPlayerSpeedPresetsAndTransportControlsInvokeCallbacks() {
        var speed = 1f
        var toggled = false
        var stopped = false
        var prev = false
        var next = false
        var settingsOpened = false

        compose.setContent {
            YomuTheme {
                TtsMiniPlayerOverlay(
                    playing = true,
                    collapsed = false,
                    chapterTitle = "Chapter One",
                    progress = 2 to 5,
                    onPlayPause = { toggled = true },
                    onPrevious = { prev = true },
                    onNext = { next = true },
                    onStop = { stopped = true },
                    onExpand = {},
                    onCollapse = {},
                    onSettings = { settingsOpened = true },
                    speed = speed,
                    onSpeed = { speed = it },
                )
            }
        }

        compose.onNodeWithText("Chapter One").assertIsDisplayed()
        compose.onNodeWithText("2 / 5").assertIsDisplayed()
        compose.onNodeWithText("1.5x").performClick()
        assertEquals(1.5f, speed, 0.01f)

        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Previous sentence").performClick()
        compose.onNodeWithContentDescription("Next sentence").performClick()
        compose.onNodeWithContentDescription("Stop").performClick()
        compose.onNode(hasContentDescription("Read aloud") and hasClickAction()).performClick()
        assertTrue(toggled && prev && next && stopped && settingsOpened)
    }

    @Test
    fun ttsRulesDialogOpensAndSwitchesRuleGroups() {
        val settings = GlobalContext.get().get<AppSettings>()
        compose.setContent {
            YomuTheme {
                TtsRulesDialog(
                    settings = settings,
                    allowSample = true,
                    onSample = {},
                    onDismiss = {},
                )
            }
        }
        compose.awaitText("Speech rules")
        compose.onNodeWithText("Skip").performClick()
        compose.onNodeWithText("No rules in this group.").assertIsDisplayed()
        compose.onNodeWithText("Add rule").assertIsDisplayed()
    }

    @Test
    fun ttsRulesDialogPersistsPronunciationAndSkipRules() {
        val settings = GlobalContext.get().get<AppSettings>()
        compose.setContent {
            YomuTheme {
                TtsRulesPanel(
                    settings = settings,
                    allowSample = true,
                    onSample = {},
                    onDismiss = {},
                )
            }
        }

        compose.onNodeWithText("Add rule").performClick()
        compose.awaitText("Find text")
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("Dr.")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("Doctor")
        compose.onNodeWithText("Save").performClick()

        compose.awaitText("Add rule")
        compose.awaitNode(hasText("Dr. → Doctor") and !hasSetTextAction())
        compose.onNodeWithText("Skip").performClick()
        compose.onNodeWithText("Add rule").performClick()
        compose.awaitText("Find text")
        compose.onNode(hasSetTextAction()).performTextInput("[fn]")
        compose.onNodeWithText("Save").performClick()

        compose.awaitText("Add rule")
        compose.awaitNode(hasText("[fn]") and !hasSetTextAction())
        val pronJson = runBlocking { settings.ttsPronunciationRulesJson.get() }
        val skipJson = runBlocking { settings.ttsSkipRulesJson.get() }
        assertTrue(pronJson.contains("Dr.") && pronJson.contains("Doctor"))
        assertTrue(skipJson.contains("[fn]"))
    }

    @Test
    fun settingsReaderShowsTtsRulesAndVoicesByLanguage() {
        compose.setContent {
            YomuTheme {
                SettingsScreen(
                    viewModel = koinViewModel<SettingsViewModel>(),
                    links = SettingsLinks(),
                    initialSection = SettingsSection.READER,
                )
            }
        }
        compose.awaitText("Pronunciation and skip rules")
        compose.onNode(hasText("Voices by language")).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Install voice data")).performScrollTo().assertIsDisplayed()

        compose.onNode(hasText("Pronunciation and skip rules")).performScrollTo().performClick()
        compose.awaitText("No rules yet.")
    }
}
