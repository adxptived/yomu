package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.settings.SettingsLinks
import app.yomu.feature.settings.SettingsScreen
import app.yomu.feature.settings.SettingsSection
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class GlassButtonSettingsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun reset() {
        runBlocking { GlobalContext.get().get<AppSettings>().vividGlassButtons.reset() }
    }

    @After
    fun tearDown() = stopKoin()

    @Test
    fun buttonStyleSurvivesReopeningDataStore() = runBlocking {
        val file = java.io.File.createTempFile("buttons", ".preferences_pb", compose.activity.cacheDir)
        suspend fun open(block: suspend (AppSettings) -> Unit) {
            val job = SupervisorJob()
            val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
            try {
                block(AppSettings(store))
            } finally {
                job.cancelAndJoin()
            }
        }
        try {
            open { check(!it.vividGlassButtons.get()); it.vividGlassButtons.set(true) }
            open { check(it.vividGlassButtons.get()); it.vividGlassButtons.set(false) }
            open { check(!it.vividGlassButtons.get()) }
        } finally {
            file.delete()
        }
    }

    @Test
    fun appearanceSwitchChangesButtonPreviewAndPersistsBothChoices() {
        val pref = GlobalContext.get().get<AppSettings>().vividGlassButtons
        check(!runBlocking { pref.get() })
        compose.setContent {
            val vivid = pref.flow.collectAsState(initial = false)
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK, vividGlassButtons = vivid.value)) {
                SettingsScreen(viewModel = koinViewModel(), links = SettingsLinks(), initialSection = SettingsSection.APPEARANCE)
            }
        }
        val toggle = compose.onNode(hasText("Vivid glass buttons"))
        toggle.performScrollTo()
        for (expected in listOf(true, false)) {
            toggle.performClick()
            compose.waitUntil(5_000) { runBlocking { pref.get() } == expected }
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/glass_buttons_$expected.png")
        }
    }
}
