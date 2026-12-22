package app.yomu

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import app.yomu.core.ui.components.FloatingNavBar
import app.yomu.core.ui.components.FloatingNavBarDefaults
import app.yomu.core.ui.components.NavTab
import app.yomu.core.ui.components.item
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.IncognitoIndicator
import app.yomu.core.ui.components.LocalIncognito
import androidx.compose.runtime.CompositionLocalProvider
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.backup.SyncManager
import app.yomu.feature.settings.AppUpdates
import app.yomu.feature.settings.SettingsLinks
import app.yomu.feature.settings.SettingsScreen
import app.yomu.feature.settings.SettingsSection
import app.yomu.feature.settings.SettingsViewModel
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowStatFs

/** Incognito on the settings root (with the floating indicator) and GitHub sync in Settings → Sync. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class Release210ScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val dark = ThemeConfig(mode = ThemeMode.DARK)
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val settings: AppSettings get() = GlobalContext.get().get()

    @After
    fun tearDown() {
        stopKoin()
    }

    private fun model(): SettingsViewModel {
        val koin = GlobalContext.get()
        return SettingsViewModel(context, settings, koin.get(), koin.get(), koin.get(), koin.get(), AppUpdates(context, settings, fetch = { null }), koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get())
    }

    @OptIn(ExperimentalTestApi::class)
    private fun awaitText(text: String) = compose.awaitText(text)

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun incognitoPreview(
        theme: ThemeConfig,
        vm: SettingsViewModel,
        selected: Int,
        showLabels: Boolean,
        onTurnOff: () -> Unit = {},
    ) {
        compose.setContent {
            YomuTheme(theme) {
                CompositionLocalProvider(LocalIncognito provides true) {
                    val backdrop = rememberHazeState()
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.hazeSource(backdrop)) {
                            SettingsScreen(viewModel = vm, links = SettingsLinks())
                        }
                        val bottom = Modifier.align(Alignment.BottomCenter)
                        FloatingNavBar(
                            items = listOf(NavTab.LIBRARY, NavTab.HISTORY, NavTab.CATALOG, NavTab.SETTINGS).map { it.item() },
                            selected = selected,
                            showLabels = showLabels,
                            onSelect = {},
                            modifier = bottom,
                            windowInsets = WindowInsets(0, 0, 0, 0),
                            backdrop = backdrop,
                        )
                        IncognitoIndicator(
                            onTurnOff = onTurnOff,
                            backdrop = backdrop,
                            modifier = bottom.padding(bottom = FloatingNavBarDefaults.height(showLabels)),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun incognitoBannerLightTheme() {
        var turnedOff = false
        incognitoPreview(
            theme = ThemeConfig(mode = ThemeMode.LIGHT),
            vm = model(),
            selected = 3,
            showLabels = true,
            onTurnOff = { turnedOff = true },
        )
        awaitText("Incognito mode")
        shot("220_incognito_light")
        compose.onNodeWithContentDescription("Incognito mode, Turn off").performClick()
        assertTrue(turnedOff)
    }

    @Test
    fun incognitoOnTheSettingsRoot() {
        val vm = model()
        incognitoPreview(
            theme = dark,
            vm = vm,
            selected = 3,
            showLabels = true,
        )
        awaitText("Incognito mode")
        // The switch on the settings root turns the mode on.
        compose.onNodeWithText("Incognito mode").performClick()
        // A DataStore write of a cold test JVM can take longer than a few seconds on a loaded CI runner.
        compose.waitUntil(30_000) { runBlocking { settings.incognito.flow.first() } }
        assertTrue(runBlocking { settings.incognito.get() })
        shot("220_incognito_settings_root")
    }

    @Test
    fun incognitoAmoledTheme() {
        incognitoPreview(
            theme = ThemeConfig(mode = ThemeMode.DARK, amoled = true),
            vm = model(),
            selected = 3,
            showLabels = true,
        )
        awaitText("Incognito mode")
        shot("220_incognito_amoled")
    }

    @Test
    fun incognitoCapsuleModeDark() {
        incognitoPreview(
            theme = dark,
            vm = model(),
            selected = 0,
            showLabels = false,
        )
        awaitText("Incognito mode")
        shot("220_incognito_capsule_dark")
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xxhdpi")
    fun incognitoNarrowWidthDark() {
        incognitoPreview(
            theme = dark,
            vm = model(),
            selected = 3,
            showLabels = true,
        )
        awaitText("Incognito mode")
        shot("220_incognito_narrow_360")
    }

    @Test
    fun readerBarTransparencyCanBeTurnedOffAndBackOn() {
        runBlocking { settings.commonReader.update { it.copy(transparentBars = true) } }
        val vm = model()
        compose.setContent {
            YomuTheme(dark) {
                SettingsScreen(viewModel = vm, links = SettingsLinks(), initialSection = SettingsSection.READER)
            }
        }

        awaitText("Transparent reader bars")
        val preference = compose.onNodeWithText("Transparent reader bars").performScrollTo()
        fun awaitSetting(enabled: Boolean) {
            val state = if (enabled) androidx.compose.ui.test.isOn() else androidx.compose.ui.test.isOff()
            compose.waitUntil(30_000) { compose.onAllNodes(hasText("Transparent reader bars") and state).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(enabled, runBlocking { settings.commonReader.get().transparentBars })
        }

        awaitSetting(true)
        val follow = compose.onNodeWithText("Match controls to page").performScrollTo()
        fun awaitPalette(enabled: Boolean) {
            compose.waitUntil(10_000) { runBlocking { settings.commonReader.get().barsFollowPage } == enabled }
        }
        awaitPalette(false)
        follow.performClick()
        awaitPalette(true)
        preference.performScrollTo().performClick()
        awaitSetting(false)
        awaitPalette(true)
        preference.performClick()
        awaitSetting(true)
        follow.performScrollTo().performClick()
        awaitPalette(false)
        awaitSetting(true)
    }

    @Test
    fun githubSync() {
        runBlocking { settings.syncBackend.set(SyncManager.GITHUB) }
        compose.setContent {
            YomuTheme(dark) { SettingsScreen(viewModel = model(), links = SettingsLinks(), initialSection = SettingsSection.SYNC) }
        }
        awaitText("GitHub token")
        compose.onNodeWithText("Create a private repository").performScrollTo()
        shot("221_settings_sync_github")
    }

    @Test
    fun syncCategories() {
        compose.setContent {
            YomuTheme(dark) { SettingsScreen(viewModel = model(), links = SettingsLinks(), initialSection = SettingsSection.SYNC) }
        }
        awaitText("What to sync")
        compose.onNodeWithText("Tracker links").performScrollTo()
        shot("222_settings_sync_categories")
    }

    @Test
    fun restoreRequiresASelectionAndCancelLeavesPreferencesAlone() {
        val vm = model()
        val archive = File(context.cacheDir, "settings-test.zip")
        ShadowStatFs.registerStats(context.filesDir, 1024, 512, 512)
        runBlocking {
            settings.profileShowStats.set(false)
            val settingsJson = settings.exportJson()
            ZipOutputStream(archive.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("backup.json"))
                zip.write("""{"format":"yomu-backup","version":1,"settings":$settingsJson,"tables":{}}""".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("files/books/test.epub"))
                zip.write(ByteArray(2048))
            }
            settings.profileShowStats.set(true)
        }
        compose.setContent {
            YomuTheme(dark) { SettingsScreen(viewModel = vm, links = SettingsLinks(), initialSection = SettingsSection.BACKUP) }
        }
        compose.runOnIdle { vm.previewBackup(Uri.fromFile(archive)) }
        awaitText("What is in this backup")
        compose.onNodeWithText("Available in app storage: 2.0 MB").assertExists()
        compose.onNodeWithText("Selected files: 2.0 KB").assertExists()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/224_backup_restore_preview.png")
        val categories = listOf(
            "Books and progress", "Highlights, notes, bookmarks", "Words", "Catalog and tracking",
            "Reading sessions", "Settings", "Book files", "Glossary notes",
        )
        for (category in categories) {
            compose.onNodeWithText(category).performScrollTo().performClick()
        }
        compose.onNodeWithText("Selected files: 0 B").assertExists()
        compose.onNodeWithText("Restore").assertIsNotEnabled()
        compose.onNodeWithText("Cancel").performClick()

        compose.onNodeWithText("What is in this backup").assertDoesNotExist()
        assertEquals(true, runBlocking { settings.profileShowStats.get() })
    }

    @Test
    fun notificationSettings() {
        compose.setContent {
            YomuTheme(dark) { SettingsScreen(viewModel = model(), links = SettingsLinks(), initialSection = SettingsSection.NOTIFICATIONS) }
        }
        awaitText("Notify about")
        compose.onNodeWithText("Review reminders").performScrollTo()
        shot("223_settings_notifications")
    }
}
