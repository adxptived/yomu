package app.yomu

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.core.app.ApplicationProvider
import app.yomu.core.common.SecretCipher
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.backup.AppFolderOAuth
import app.yomu.data.backup.AppFolderOAuthConfig
import app.yomu.data.backup.AppFolderProvider
import app.yomu.data.backup.BackupManager
import app.yomu.data.backup.SyncManager
import app.yomu.data.work.WorkScheduler
import app.yomu.domain.backup.KotatsuBackupEntry
import app.yomu.domain.backup.KotatsuBackupFile
import app.yomu.data.backup.KotatsuBackupCodec
import app.yomu.feature.settings.AppUpdates
import app.yomu.feature.settings.SettingsLinks
import app.yomu.feature.settings.SettingsScreen
import app.yomu.feature.settings.SettingsSection
import app.yomu.feature.settings.SettingsViewModel
import app.yomu.ui.OnboardingScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import java.io.File
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class CloudAndKotatsuUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var server: MockWebServer
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private class MemoryDataStore : DataStore<Preferences> {
        private val lock = Mutex()
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            lock.withLock {
                val updated = transform(state.value.toPreferences()).toPreferences()
                state.value = updated
                updated
            }
    }

    private fun testCipherSettings(): AppSettings {
        val key = KeyGenerator.getInstance("AES").apply { init(128) }.generateKey()
        return AppSettings(MemoryDataStore(), SecretCipher("cloud-ui-test-${System.nanoTime()}", key))
    }

    private fun testOAuth(settings: AppSettings): AppFolderOAuth {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            chain.proceed(req.newBuilder().url(server.url(req.url.encodedPath)).build())
        }.build()
        return AppFolderOAuth(
            settings = settings,
            client = { client },
            config = AppFolderOAuthConfig(dropbox = "test-dbx", oneDrive = "test-od"),
        )
    }

    @Before
    fun setup() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
        stopKoin()
    }

    private fun viewModelWith(settings: AppSettings): SettingsViewModel {
        val koin = GlobalContext.get()
        return SettingsViewModel(
            context,
            settings,
            koin.get(),
            koin.get(),
            koin.get<WorkScheduler>(),
            koin.get(),
            AppUpdates(context, settings, fetch = { null }),
            koin.get(),
            koin.get(),
            koin.get(),
            koin.get(),
            koin.get(),
            koin.get(),
        )
    }

    @Test
    fun trackLoginActivityHandlesCloudRedirectAndFetchesProfile() {
        val settings = testCipherSettings()
        val oauth = testOAuth(settings)
        GlobalContext.loadKoinModules(
            module {
                single<AppFolderOAuth> { oauth }
            },
        )

        val authUrl = runBlocking { oauth.start(AppFolderProvider.DROPBOX) }
        val state = authUrl.substringAfter("state=").substringBefore("&")
        val callback = Uri.parse(AppFolderProvider.DROPBOX.redirect).buildUpon()
            .appendQueryParameter("state", state)
            .appendQueryParameter("code", "code-xyz")
            .build()

        server.enqueue(MockResponse().setBody("""{"access_token":"tok-dbx","refresh_token":"ref-dbx","expires_in":3600}"""))
        server.enqueue(
            MockResponse().setBody(
                """{"account_id":"dbid:1","name":{"display_name":"Clara Cloud"},"email":"clara@example.org"}""",
            ),
        )

        val controller = Robolectric.buildActivity(
            TrackLoginActivity::class.java,
            Intent(Intent.ACTION_VIEW, callback),
        ).setup()

        val deadline = System.currentTimeMillis() + 10_000L
        while (!controller.get().isFinishing && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(controller.get().isFinishing)
        assertTrue(ShadowToast.getTextOfLatestToast().orEmpty().contains("Clara Cloud"))
    }

    @Test
    fun syncSectionRendersProfileCardRevokedStatusAndSignOut() {
        val settings = testCipherSettings()
        val oauth = testOAuth(settings)
        GlobalContext.loadKoinModules(
            module {
                single<AppFolderOAuth> { oauth }
            },
        )
        runBlocking {
            settings.syncBackend.set(SyncManager.ONEDRIVE)
            val url = oauth.start(AppFolderProvider.ONEDRIVE)
            val state = url.substringAfter("state=").substringBefore("&")
            server.enqueue(MockResponse().setBody("""{"access_token":"tok-1","refresh_token":"ref-1"}"""))
            server.enqueue(
                MockResponse().setBody(
                    """{"id":"od-9","displayName":"Noah OneDrive","mail":"noah@outlook.com"}""",
                ),
            )
            oauth.finish(
                Uri.parse(AppFolderProvider.ONEDRIVE.redirect).buildUpon()
                    .appendQueryParameter("state", state)
                    .appendQueryParameter("code", "od-code")
                    .build(),
            )
            oauth.refreshProfile(AppFolderProvider.ONEDRIVE)
        }

        val vm = viewModelWith(settings)
        compose.setContent {
            YomuTheme {
                SettingsScreen(viewModel = vm, links = SettingsLinks(), initialSection = SettingsSection.SYNC)
            }
        }

        compose.awaitText("Noah OneDrive")
        compose.awaitText("noah@outlook.com")
        compose.awaitText("Only over Wi-Fi")

        // Flip revoked flag -> card renders re-login prompt & "Sign in again".
        runBlocking { settings.onedriveRevoked.set(true) }
        compose.awaitText("Session expired or revoked — sign in again")
        compose.awaitText("Sign in again")

        // Sign out via confirmation dialog -> status becomes Signed out.
        compose.onNode(hasText("Sign out") and hasClickAction()).performScrollTo().performClick()
        compose.awaitText("Disconnect OneDrive from Yomu?")
        compose.onAllNodes(hasText("Sign out") and hasClickAction())[1].performClick()
        compose.awaitText("Not signed in")
    }

    @Test
    fun backupSectionShowsKotatsuImportExportAndSkippedReport() {
        val koin = GlobalContext.get()
        val db = koin.get<YomuDatabase>()
        val settings = koin.get<AppSettings>()
        val backup = BackupManager(context, db, settings)
        val vm = SettingsViewModel(
            context,
            settings,
            backup,
            koin.get(),
            koin.get(),
            koin.get(),
            AppUpdates(context, settings, fetch = { null }),
            koin.get(),
            koin.get(),
            koin.get(),
            koin.get(),
            koin.get(),
            koin.get(),
        )
        val kotatsuFile = File.createTempFile("kotatsu-ui-", ".bk.zip", context.cacheDir)
        try {
            kotatsuFile.outputStream().use { out ->
                KotatsuBackupCodec().write(
                    KotatsuBackupFile(
                        categories = listOf("Imported Shelf"),
                        favorites = listOf(
                            KotatsuBackupEntry(
                                url = "/bad/entry",
                                title = "Incompatible Source Book",
                                source = "UnknownKotatsuSource",
                            ),
                        ),
                    ),
                    out,
                )
            }

            compose.setContent {
                YomuTheme {
                    SettingsScreen(viewModel = vm, links = SettingsLinks(), initialSection = SettingsSection.BACKUP)
                }
            }

            compose.awaitText("Import from Kotatsu")
            compose.awaitText("Export to Kotatsu")

            compose.runOnIdle { vm.importKotatsu(Uri.fromFile(kotatsuFile)) }
            compose.awaitText("Kotatsu import finished")
            compose.awaitText("Skipped or unsupported (1):")
            compose.awaitText("Incompatible Source Book (UnknownKotatsuSource)", timeoutMillis = 10_000)
            compose.onNodeWithText("Close").performClick()
        } finally {
            kotatsuFile.delete()
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun onboardingLanguageStepAndBackKeepTheChosenGoal() {
        val settings = testCipherSettings()
        compose.setContent { YomuTheme { OnboardingScreen(settings = settings, onDone = {}) } }
        val next = compose.onNodeWithText("Next")
        val skip = compose.onNodeWithText("Skip")
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/onboarding_goal.png")
        val half = next.getUnclippedBoundsInRoot().let { it.right - it.left }
        assertEquals(half, skip.getUnclippedBoundsInRoot().let { it.right - it.left })
        val height = next.getUnclippedBoundsInRoot().let { it.bottom - it.top }
        assertEquals(height, skip.getUnclippedBoundsInRoot().let { it.bottom - it.top })
        // The final goal should be discoverable without scrolling past appearance controls.
        compose.onNodeWithText("Learn a language").assertIsDisplayed().performScrollTo().performClick()
        compose.onNodeWithText("Learn a language").assertIsSelected()
        next.performClick()
        compose.awaitText("Import from Kotatsu")
        next.performClick()
        compose.awaitText("Translate into")
        skip.assertDoesNotExist()
        val start = compose.onNodeWithText("Get started")
        assertTrue(start.getUnclippedBoundsInRoot().let { it.right - it.left } > half)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.awaitText("Import from Kotatsu")
        next.assertIsDisplayed()
    }

    @Test
    fun onboardingPageShowsKotatsuImportButton() {
        val settings = testCipherSettings()
        compose.setContent {
            YomuTheme {
                OnboardingScreen(settings = settings, onDone = {})
            }
        }
        compose.onNode(hasText("Next") and hasClickAction()).performClick()
        compose.awaitText("Import from Kotatsu")
        compose.onNodeWithText("Import from Kotatsu").assertIsDisplayed()
        compose.onNodeWithText("Get started").assertIsDisplayed()
        compose.onNodeWithText("Skip").assertDoesNotExist()
        assertEquals(SyncManager.FOLDER, runBlocking { settings.syncBackend.flow.first() })
    }
}
