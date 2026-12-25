package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.yomu.core.common.AppError
import app.yomu.core.common.DiagnosticException
import app.yomu.core.common.ErrorDiagnosticContext
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.DataSaver
import app.yomu.core.network.DataSaverMode
import app.yomu.core.network.DataSaverPreset
import app.yomu.core.network.TrafficCategory
import app.yomu.core.network.TrafficMeter
import app.yomu.core.ui.components.DataSaverQuickDialog
import app.yomu.core.ui.components.ErrorActionHandlers
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.GlassOverlayHost
import app.yomu.core.ui.components.LocalErrorActions
import app.yomu.core.ui.theme.Accent
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.settings.SettingsLinks
import app.yomu.feature.settings.SettingsScreen
import app.yomu.feature.settings.SettingsSection
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-rRU-w411dp-h891dp-xxhdpi")
class NetworkAndErrorVisualTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val dark = ThemeConfig(mode = ThemeMode.DARK, accent = Accent.YOMU)

    @After
    fun tearDown() {
        DataSaver.resetForTests()
        TrafficMeter.reset()
        stopKoin()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun seedTraffic() {
        TrafficMeter.reset()
        TrafficMeter.record(96L * 1024 * 1024, metered = false, category = TrafficCategory.PAGES, host = "uploads.mangadex.org")
        TrafficMeter.record(32L * 1024 * 1024, metered = true, category = TrafficCategory.PAGES, host = "img.ranobelib.me")
        TrafficMeter.record(42L * 1024 * 1024, metered = false, category = TrafficCategory.COVERS, host = "jumpg-assets.tokyo-cdn.com")
        TrafficMeter.record(24L * 1024 * 1024, metered = false, category = TrafficCategory.AUDIO, host = "r3---sn.googlevideo.com")
        TrafficMeter.record(14L * 1024 * 1024, metered = true, category = TrafficCategory.CATALOG, host = "api.lib.social")
        TrafficMeter.record(8L * 1024 * 1024, metered = false, category = TrafficCategory.DOWNLOADS, host = "api.mangadex.org")
        repeat(128) { TrafficMeter.recordCacheHit() }
        TrafficMeter.refresh()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun networkSettingsPopulatedRussian() {
        val settings = GlobalContext.get().get<AppSettings>()
        runBlocking {
            settings.setDataSaverMode(DataSaverMode.ALWAYS.name)
            settings.applyDataSaverPreset(DataSaverPreset.BALANCED.name)
        }
        seedTraffic()
        compose.setContent {
            YomuTheme(dark) {
                SettingsScreen(
                    viewModel = koinViewModel(),
                    links = SettingsLinks(),
                    initialSection = SettingsSection.NETWORK,
                )
            }
        }
        compose.awaitText("Экономия трафика")
        compose.mainClock.advanceTimeBy(1_000)
        shot("new_01_network_ru_top")

        compose.onAllNodesWithText("DNS-over-HTTPS")[0].performScrollTo()
        compose.mainClock.advanceTimeBy(600)
        shot("new_02_network_ru_doh")

        compose.onAllNodesWithText("Топ доменов")[0].performScrollTo()
        compose.mainClock.advanceTimeBy(600)
        shot("new_03_network_ru_traffic")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun dataSaverQuickDialogRussian() {
        compose.setContent {
            YomuTheme(dark) {
                GlassOverlayHost {
                    Surface(Modifier.fillMaxSize()) {
                        DataSaverQuickDialog(
                            mode = "ALWAYS",
                            preset = "BALANCED",
                            sessionBytes = 14L * 1024 * 1024 + 350_000L,
                            onSelectMode = {},
                            onSelectPreset = {},
                            onOpenSettings = {},
                            onDismiss = {},
                        )
                    }
                }
            }
        }
        compose.awaitText("Экономия")
        compose.mainClock.advanceTimeBy(1_000)
        shot("new_04_datasaver_quick_dialog_ru")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun diagnosticErrorStatesRussian() {
        val prevOnline = AppError.isOnlineProvider
        val prevNet = AppError.networkSummaryProvider
        try {
            AppError.isOnlineProvider = { true }
            AppError.networkSummaryProvider = { "Wi-Fi / Unmetered · DoH: OFF · DataSaver: ALWAYS/BALANCED" }
            val handlers = ErrorActionHandlers(
                onOpenWebView = {},
                onOpenNetworkSettings = {},
                onOpenExtensions = {},
            )
            val dnsError = DiagnosticException(
                ErrorDiagnosticContext(
                    sourceName = "RanobeLib",
                    stage = "pages",
                    url = "https://api.lib.social/api/manga/1--orv/chapters",
                    host = "api.lib.social",
                    durationMs = 1_840L,
                ),
                UnknownHostException("Unable to resolve host \"api.lib.social\": No address associated with hostname"),
            )
            compose.setContent {
                YomuTheme(dark) {
                    CompositionLocalProvider(LocalErrorActions provides handlers) {
                        Surface(Modifier.fillMaxSize()) {
                            ErrorState(error = dnsError, onRetry = {})
                        }
                    }
                }
            }
            compose.awaitText("Домен недоступен (DNS)")
            compose.mainClock.advanceTimeBy(1_000)
            shot("new_05_error_dns_ru")

            compose.onAllNodesWithText("Подробнее")[0].performClick()
            compose.mainClock.advanceTimeBy(1_000)
            shot("new_06_error_dns_details_ru")
        } finally {
            AppError.isOnlineProvider = prevOnline
            AppError.networkSummaryProvider = prevNet
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun diagnosticHttp503AndSslStatesRussian() {
        val prevOnline = AppError.isOnlineProvider
        val prevNet = AppError.networkSummaryProvider
        try {
            AppError.isOnlineProvider = { true }
            AppError.networkSummaryProvider = { "Mobile (metered) · DoH: CLOUDFLARE · DataSaver: MOBILE_ONLY/BALANCED" }
            val handlers = ErrorActionHandlers(
                onOpenWebView = {},
                onOpenNetworkSettings = {},
                onOpenExtensions = {},
            )
            val httpError = DiagnosticException(
                ErrorDiagnosticContext(
                    sourceName = "MangaDex",
                    stage = "details",
                    url = "https://api.mangadex.org/manga/a96676e5",
                    host = "api.mangadex.org",
                    httpCode = 503,
                    durationMs = 2_420L,
                ),
                IOException("HTTP 503 for https://api.mangadex.org/manga/a96676e5"),
            )
            compose.setContent {
                YomuTheme(dark) {
                    CompositionLocalProvider(LocalErrorActions provides handlers) {
                        Surface(Modifier.fillMaxSize()) {
                            ErrorState(error = httpError, onRetry = {})
                        }
                    }
                }
            }
            compose.awaitText("Сайт вернул ошибку")
            compose.mainClock.advanceTimeBy(1_000)
            shot("new_07_error_http503_ru")
        } finally {
            AppError.isOnlineProvider = prevOnline
            AppError.networkSummaryProvider = prevNet
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun diagnosticSslStateRussian() {
        val prevOnline = AppError.isOnlineProvider
        try {
            AppError.isOnlineProvider = { true }
            val handlers = ErrorActionHandlers(
                onOpenWebView = {},
                onOpenNetworkSettings = {},
                onOpenExtensions = {},
            )
            val sslError = DiagnosticException(
                ErrorDiagnosticContext(
                    sourceName = "NovelBin",
                    stage = "content",
                    url = "https://novelbin.com/b/shadow-slave/chapter-1",
                    host = "novelbin.com",
                    durationMs = 920L,
                ),
                SSLHandshakeException("java.security.cert.CertPathValidatorException: Trust anchor for certification path not found."),
            )
            compose.setContent {
                YomuTheme(dark) {
                    CompositionLocalProvider(LocalErrorActions provides handlers) {
                        Surface(Modifier.fillMaxSize()) {
                            ErrorState(error = sslError, onRetry = {})
                        }
                    }
                }
            }
            compose.awaitText("Ошибка SSL / сертификата")
            compose.mainClock.advanceTimeBy(1_000)
            shot("new_08_error_ssl_ru")
        } finally {
            AppError.isOnlineProvider = prevOnline
        }
    }
}
