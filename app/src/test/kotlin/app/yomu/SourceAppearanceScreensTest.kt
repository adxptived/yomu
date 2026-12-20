package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SourceAppearance
import app.yomu.core.datastore.SourceViews
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.catalog.ExtensionsScreen
import app.yomu.feature.catalog.SourceConnectionScreen
import app.yomu.feature.catalog.R as CatalogR
import com.github.takahirom.roborazzi.captureRoboImage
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
@Config(sdk = [35], application = IsolatedSettingsApplication::class)
class SourceAppearanceScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun reset() = resetScreenState()
    @After
    fun close() {
        try {
            runBlocking { GlobalContext.get().get<AppSettings>().sourceViews.reset() }
        } finally {
            stopKoin()
        }
    }

    @Test @Config(qualifiers = "en-w320dp-h680dp-xhdpi")
    fun smallEnglish() = matrix("en320", 2f)

    @Test @Config(qualifiers = "ru-w320dp-h680dp-xhdpi")
    fun smallRussian() = matrix("ru320", 2f)

    @Test @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    fun mediumEnglish() = matrix("en360", 1.3f)

    @Test @Config(qualifiers = "ru-w360dp-h800dp-xhdpi")
    fun mediumRussian() = matrix("ru360", 1.3f)

    @Test @Config(qualifiers = "en-w412dp-h890dp-xhdpi")
    fun largeEnglish() = matrix("en412", 1f)

    @Test @Config(qualifiers = "ru-w412dp-h890dp-xhdpi")
    fun largeRussian() = matrix("ru412", 1f)

    @OptIn(ExperimentalTestApi::class)
    private fun matrix(profile: String, scale: Float) {
        val settings = GlobalContext.get().get<AppSettings>()
        var screen by mutableIntStateOf(-1)
        compose.setContent {
            YomuTheme(forceDark = scale != 1f) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    key(screen) {
                        when (screen) {
                            SourceViews.WIZARD -> SourceConnectionScreen(koinViewModel(), {}, {})
                            in 0..2 -> ExtensionsScreen(
                                koinViewModel(), onBack = {}, openAvailable = screen == 1, openRepositories = screen == 2,
                            )
                            else -> Unit
                        }
                    }
                }
            }
        }
        for (expanded in listOf(false, true)) {
            val screens = (0..SourceViews.WIZARD).associateWith { SourceAppearance(expanded = expanded) }
            runBlocking { settings.sourceViews.set(SourceViews(screens)) }
            for (index in screens.keys) {
                compose.runOnIdle { screen = index }
                val title = compose.activity.getString(
                    when (index) {
                        0 -> CatalogR.string.ext_installed_tab
                        1 -> CatalogR.string.ext_available_tab
                        2 -> CatalogR.string.ext_repos_tab
                        else -> CatalogR.string.connection_title
                    },
                )
                compose.awaitText(title)
                compose.mainClock.advanceTimeBy(1_000)
                compose.onAllNodesWithText(title)[0].assertIsDisplayed()
                compose.onRoot().captureRoboImage("build/outputs/roborazzi/sources_${profile}_${index}_$expanded.png")
            }
        }
    }
}
