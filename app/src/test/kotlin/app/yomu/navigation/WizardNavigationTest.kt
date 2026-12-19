package app.yomu.navigation

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavDestination.Companion.hasRoute
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WizardNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun externalLinkReturnsToExistingWizardWithoutPuttingUrlsInArguments() {
        lateinit var nav: NavHostController
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = HomeRoute) {
                composable<HomeRoute> { Text("home") }
                composable<SourceConnectionRoute> { Text("wizard") }
                composable<WebViewRoute> { Text("site") }
            }
        }
        compose.runOnIdle { nav.openSourceWizard("https://first.test/catalog") }
        compose.onNodeWithText("wizard").assertExists()
        val wizard = compose.runOnIdle { checkNotNull(nav.currentBackStackEntry) }
        compose.runOnIdle {
            assertEquals("https://first.test/catalog", ViewModelProvider(wizard)[WizardLink::class.java].pending.value)
            nav.openBrowser("https://first.test/?token=fixture")
            val site = checkNotNull(nav.currentBackStackEntry)
            assertTrue(site.arguments?.toString()?.contains("fixture") != true)
            nav.openBrowser("https://first.test/?token=fixture")
            assertSame(site, nav.currentBackStackEntry)
        }
        compose.onNodeWithText("site").assertExists()
        compose.runOnIdle { nav.openSourceWizard("https://second.test/feed") }
        compose.onNodeWithText("wizard").assertExists()
        compose.runOnIdle {
            assertSame(wizard, nav.currentBackStackEntry)
            assertEquals("https://second.test/feed", ViewModelProvider(wizard)[WizardLink::class.java].pending.value)
            assertTrue(wizard.arguments?.toString()?.contains(".test") != true)
            assertTrue(nav.previousBackStackEntry?.destination?.hasRoute<HomeRoute>() == true)
        }
    }

    @Test
    fun repeatedLaunchAndWidgetReturnLeaveOneHome() {
        lateinit var nav: NavHostController
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = HomeRoute) {
                composable<HomeRoute> { Text("home") }
                composable<SourceConnectionRoute> { Text("wizard") }
            }
        }
        repeat(20) { cycle ->
            compose.runOnIdle {
                repeat(1 + cycle % 3) { nav.openSourceWizard() }
            }
            compose.onNodeWithText("wizard").assertExists()
            compose.runOnIdle {
                assertTrue(nav.previousBackStackEntry?.destination?.hasRoute<HomeRoute>() == true)
                if (cycle % 2 == 0) assertTrue(nav.popBackStack()) else nav.returnHome()
            }
            compose.onNodeWithText("home").assertExists()
        }
        compose.runOnIdle {
            nav.navigate(SourceConnectionRoute) { popUpTo<HomeRoute> { inclusive = true } }
            nav.returnHome()
            nav.returnHome()
        }
        compose.onNodeWithText("home").assertExists()
        compose.runOnIdle { assertTrue(nav.previousBackStackEntry == null) }
    }
}
