package app.yomu

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.SourceManager
import app.yomu.data.source.lnreader.LnHttpBridge
import app.yomu.data.source.lnreader.LnPluginManifest
import app.yomu.data.source.lnreader.LnPluginManager
import app.yomu.feature.catalog.ExtensionsScreen
import app.yomu.feature.catalog.ExtensionsViewModel
import app.yomu.feature.catalog.LnPluginSettingsPanel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class LnPluginsUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var server: MockWebServer
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val settings: AppSettings get() = GlobalContext.get().get()

    @Before
    fun setup() {
        resetScreenState()
        File(context.filesDir, "lnplugins").deleteRecursively()
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
        File(context.filesDir, "lnplugins").deleteRecursively()
        stopKoin()
    }

    private fun localhostUrl(path: String): String =
        server.url(path).toString().replace("127.0.0.1", "localhost")

    @OptIn(ExperimentalTestApi::class)
    private fun awaitText(text: String) = compose.awaitText(text)

    @Test
    fun extensionsRepositoriesTabLoadsRepoShowsWarningInstallsRemovesAndUpdatesLimits() {
        val repoUrl = localhostUrl("/plugins.min.json")
        server.enqueue(
            MockResponse().setBody(
                """[{"id":"ui.novel","name":"UI Novel Source","version":"2.1","lang":"en","url":"/ui-novel.js","site":"https://ui.example"}]""",
            ),
        )
        server.enqueue(MockResponse().setBody("// ui novel source"))

        val koin = GlobalContext.get()
        val bridge = LnHttpBridge({ OkHttpClient() }, delayMsProvider = { 0L })
        val lnManager = LnPluginManager(context, validator = { true }, httpBridge = bridge)
        val vm = ExtensionsViewModel(
            context = context,
            extensions = koin.get<ExtensionManager>(),
            settings = settings,
            sources = koin.get<SourceManager>(),
            lnPlugins = lnManager,
        )

        compose.setContent {
            YomuTheme {
                ExtensionsScreen(viewModel = vm, onBack = {})
            }
        }

        // Open Repositories tab via More menu
        compose.onNodeWithContentDescription("More").performClick()
        awaitText("Repositories")
        compose.onNode(hasText("Repositories") and hasClickAction()).performClick()
        awaitText("+ Add repository")
        compose.onNodeWithText("+ Add repository").performClick()
        compose.onNodeWithText("LNReader").performClick()
        compose.onNode(hasSetTextAction()).performTextInput(repoUrl)
        // Pasting a complete plugins.min.json address starts the preview automatically.
        awaitText("1 plugin available")
        assertEquals(false, repoUrl in runBlocking { settings.lnReaderRepos.get() })
        compose.onNode(hasText("Add repository") and hasClickAction()).performScrollTo().performClick()
        compose.awaitCondition { repoUrl in vm.lnRepos.value }
        assertEquals(1, server.requestCount)
        // Open the persistent menu instead of relying on a transient snackbar.
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNode(hasText("Available") and hasClickAction()).performClick()
        awaitText("UI Novel Source 2.1")
        assertEquals(true, repoUrl in runBlocking { settings.lnReaderRepos.get() })

        // Click Install -> security confirmation dialog appears
        compose.onNode(hasText("Install") and hasClickAction()).performClick()
        awaitText("Install JavaScript plugin?")
        awaitText("Make sure you trust this repository")
        assertEquals(0, lnManager.plugins.value.size)
        compose.onNode(hasText("Install plugin") and hasClickAction()).performClick()

        // Installed plugin appears in list with settings & delete actions
        compose.awaitCondition { lnManager.plugins.value.any { it.manifest.id == "ui.novel" } }
        assertEquals(2, server.requestCount)
        compose.onNodeWithContentDescription("More").performClick()
        awaitText("Installed")
        compose.onNode(hasText("Installed") and hasClickAction()).performClick()
        awaitText("UI Novel Source 2.1")

        compose.onNodeWithContentDescription("Remove plugin").performScrollTo().performClick()
        awaitText("Remove plugin")
        compose.onNode(hasText("Delete") and hasClickAction()).performClick()
        compose.awaitCondition { lnManager.plugins.value.none { it.manifest.id == "ui.novel" } }

        // Adjust concurrency & delay controls
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNode(hasText("Repositories") and hasClickAction()).performClick()
        awaitText("+ Add repository")
        compose.onNode(hasScrollToIndexAction()).performScrollToKey("network")
        compose.onNodeWithText("Network limits").performClick()
        awaitText("500 ms")
        compose.onNode(hasText("4") and hasClickAction()).performClick()
        compose.onNode(hasText("500 ms") and hasClickAction()).performClick()
        compose.awaitCondition { runBlocking { settings.lnReaderConcurrency.flow.first() == 4 && settings.lnReaderDelayMs.flow.first() == 500L } }
    }

    @Test
    fun lnPluginSettingsPanelEditsAndSavesValues() {
        val bridge = LnHttpBridge({ OkHttpClient() }, delayMsProvider = { 0L })
        val lnManager = LnPluginManager(context, validator = { true }, httpBridge = bridge)
        runBlocking {
            lnManager.install(LnPluginManifest(id = "cfg.novel", name = "Configured Novel", version = "1.0"), "// plugin")
            lnManager.saveSettings("cfg.novel", mapOf("domain" to "old.example"))
        }

        var saved: Map<String, String>? = null
        compose.setContent {
            YomuTheme {
                LnPluginSettingsPanel(
                    pluginName = "Configured Novel",
                    initial = lnManager.settings("cfg.novel"),
                    onSave = {
                        lnManager.saveSettings("cfg.novel", it)
                        saved = it
                    },
                    onDismiss = {},
                )
            }
        }

        awaitText("Configured Novel")
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("new.example")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("language")
        compose.onAllNodes(hasSetTextAction())[2].performTextInput("en")
        compose.onNode(hasText("Save") and hasClickAction()).performClick()

        compose.awaitCondition { saved != null }
        assertEquals(mapOf("domain" to "new.example", "language" to "en"), lnManager.settings("cfg.novel"))
    }
}
