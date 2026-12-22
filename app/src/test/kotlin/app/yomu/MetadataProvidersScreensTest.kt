package app.yomu

import androidx.compose.ui.test.assertIsSelected
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.yomu.core.common.AppError
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.MetadataAvailability
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.model.MetadataProviderState
import app.yomu.feature.catalog.MetadataMatchScreen
import app.yomu.feature.catalog.TitleViewModel
import app.yomu.feature.settings.AppUpdates
import app.yomu.feature.settings.SettingsLinks
import app.yomu.feature.settings.SettingsScreen
import app.yomu.feature.settings.SettingsSection
import app.yomu.feature.settings.SettingsViewModel
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Metadata screens: searching, preview without writes, provider setup and the
 * provider preference in the catalog settings. Robolectric renders them; the services themselves are not called.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class MetadataProvidersScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val settings: AppSettings get() = GlobalContext.get().get()

    @After
    fun tearDown() {
        stopKoin()
    }

    private fun providers(malConfigured: Boolean = false) = listOf(
        MetadataProviderState(MetadataProvider.ANILIST, MetadataAvailability.READY),
        MetadataProviderState(MetadataProvider.SHIKIMORI, MetadataAvailability.READY),
        MetadataProviderState(
            MetadataProvider.MYANIMELIST,
            if (malConfigured) MetadataAvailability.READY else MetadataAvailability.NEEDS_CLIENT_ID,
        ),
        MetadataProviderState(MetadataProvider.MANGABAKA, MetadataAvailability.READY),
    )

    private val results = listOf(
        ExternalMetadata(
            provider = "AniList", id = 118586, title = "A Map of the Tides",
            altTitle = "Cartography of the Winter Sea", year = 2020, format = "MANGA",
            description = "Картограф ищет потерянную цепь маяков.",
            provenance = listOf("title", "description", "year", "format"),
        ),
        ExternalMetadata(
            provider = "AniList", id = 30002, title = "Cartography of the Winter Sea",
            year = 2021, format = "NOVEL",
            description = "Роман по той же истории.",
            provenance = listOf("title", "year", "format"),
        ),
    )

    @OptIn(ExperimentalRoborazziApi::class)
    private fun shotScreen(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/$name.png")
    }

    @OptIn(ExperimentalTestApi::class)
    private fun awaitText(text: String) = compose.awaitText(text)

    private val state = mutableStateOf<TitleViewModel.MetadataSearchState>(TitleViewModel.MetadataSearchState.Idle)
    private val provider = mutableStateOf(MetadataProvider.ANILIST)
    private val write = mutableStateOf<TitleViewModel.MetadataWrite>(TitleViewModel.MetadataWrite.Idle)
    private val searches = mutableListOf<Pair<MetadataProvider, String>>()
    private var picked: ExternalMetadata? = null
    private var backs = 0
    private var sourceUses = 0

    @androidx.compose.runtime.Composable
    private fun screen(mode: ThemeMode = ThemeMode.DARK, linked: ExternalMetadata? = null) {
        val current by state
        val active by provider
        val saving by write
        YomuTheme(ThemeConfig(mode = mode)) {
            MetadataMatchScreen(
                state = current,
                linked = linked,
                initialQuery = "A Map of the Tides",
                providers = providers(),
                provider = active,
                onProvider = { next, query -> provider.value = next; searches += next to query },
                onSearch = { searches += active to it },
                onPick = { picked = it },
                onUseSource = { sourceUses++ },
                onBack = { backs++ },
                write = saving,
            )
        }
    }

    private fun assertActionPair(left: String, right: String) {
        val first = compose.onNodeWithText(left).fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithText(right).fetchSemanticsNode().boundsInRoot
        assertTrue(first.right < second.left && first.top == second.top && first.bottom == second.bottom)
        assertTrue(kotlin.math.abs(first.width - second.width) <= 1f)
    }

    @Test
    fun cancelReturnsToEditedSearchWithoutSaving() {
        state.value = TitleViewModel.MetadataSearchState.Ready(MetadataProvider.ANILIST, results)
        compose.setContent { screen() }
        compose.onNode(hasSetTextAction()).performTextReplacement("Winter Sea")
        compose.onNodeWithContentDescription("Найти").performClick()
        compose.onNodeWithText("2020 · Manga").performClick()
        assertActionPair("Отмена", "Применить")
        compose.onNodeWithText("Отмена").performClick()
        compose.onNode(hasSetTextAction() and hasText("Winter Sea")).assertExists()
        assertEquals(listOf(MetadataProvider.ANILIST to "Winter Sea"), searches)
        assertNull(picked)
        assertEquals(0, sourceUses)
        assertEquals(0, backs)
    }

    @Test
    fun previewDoesNotApplyAndBackReturnsToResults() {
        state.value = TitleViewModel.MetadataSearchState.Ready(MetadataProvider.ANILIST, results)
        compose.setContent { screen() }
        awaitText("Внешние сведения")
        shotScreen("metadata_match_fullscreen")
        compose.onNodeWithText("2020 · Manga").performClick()
        awaitText("Предпросмотр")
        assertNull(picked)
        shotScreen("metadata_match_preview")
        compose.onNodeWithContentDescription("Назад").performClick()
        awaitText("2020 · Manga")
        assertEquals(0, backs)
        assertNull(picked)
        compose.onNodeWithContentDescription("Назад").performClick()
        assertEquals(1, backs)
        assertNull(picked)
    }

    @Test
    fun explicitApplyAndSourceAreSeparateActions() {
        state.value = TitleViewModel.MetadataSearchState.Ready(MetadataProvider.ANILIST, results)
        compose.setContent { screen(linked = results.last().copy(provider = "Shikimori")) }
        shotScreen("metadata_linked")
        compose.onNodeWithText("2020 · Manga").performClick()
        compose.runOnIdle { write.value = TitleViewModel.MetadataWrite.Failed(AppError.NoSpace()) }
        awaitText("Не удалось сохранить сведения. Попробуйте ещё раз.")
        assertEquals(0, backs)
        compose.onNodeWithText("Применить").performClick()
        assertEquals(results.first(), picked)
        compose.runOnIdle { write.value = TitleViewModel.MetadataWrite.Idle }
        assertEquals(0, sourceUses)
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithContentDescription("Вернуть данные источника").performClick()
        assertEquals(0, sourceUses)
        awaitText("Вернуть исходные данные")
        shotScreen("metadata_reset_confirm")
        compose.onNodeWithText("Вернуть исходные данные").performClick()
        compose.waitForIdle()
        assertEquals(1, sourceUses)
    }

    @Test
    fun switchingProvidersReplacesResultsEvenWhenIdsCoincide() {
        compose.setContent { screen() }
        for (next in listOf(MetadataProvider.SHIKIMORI, MetadataProvider.MANGABAKA, MetadataProvider.ANILIST)) {
            compose.onNodeWithContentDescription("Выбрать провайдера").performClick()
            compose.onNode(hasText(provider.value.displayName) and androidx.compose.ui.test.isSelected()).assertIsSelected()
            compose.onNodeWithText(next.displayName).performClick()
            assertEquals(next, provider.value)
            val match = results.first().copy(provider = next.displayName, title = "Result ${next.displayName}")
            compose.runOnIdle { state.value = TitleViewModel.MetadataSearchState.Ready(next, listOf(match)) }
            awaitText(match.title)
        }
    }

    @Test
    fun providerUsesEditedQueryAndExplainsMissingClientId() {
        compose.setContent { screen() }
        compose.onNode(hasSetTextAction()).performTextReplacement("Winter Sea")
        assertEquals(emptyList<Pair<MetadataProvider, String>>(), searches)
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("AniList").performClick()
        shotScreen("metadata_services")
        compose.onNodeWithText("MyAnimeList").performClick()
        awaitText("Для поиска в MyAnimeList нужен client ID")
        awaitText("Укажите client ID MyAnimeList в настройках трекеров")
        assertEquals(listOf(MetadataProvider.ANILIST to "Winter Sea", MetadataProvider.MYANIMELIST to "Winter Sea"), searches)
    }

    @Test
    fun emptyResultsAndRestoredQueryDoNotRepeatSearch() {
        state.value = TitleViewModel.MetadataSearchState.Ready(MetadataProvider.ANILIST, emptyList())
        val restoration = StateRestorationTester(compose)
        restoration.setContent { screen() }
        awaitText("В AniList ничего не найдено")
        compose.onNodeWithContentDescription("Найти").assertExists()
        shotScreen("metadata_match_empty")
        compose.onNode(hasSetTextAction()).performTextReplacement("Very long synthetic title about the Winter Sea")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction() and hasText("Very long synthetic title about the Winter Sea")).assertExists()
        assertEquals(0, searches.size)
    }

    @Test
    @Config(qualifiers = "en-w320dp-h720dp-xhdpi")
    fun narrowEmptySearch() {
        state.value = TitleViewModel.MetadataSearchState.Ready(MetadataProvider.ANILIST, emptyList())
        compose.setContent { screen(ThemeMode.LIGHT) }
        awaitText("No matches on AniList")
        shotScreen("metadata_narrow_light")
        compose.onNodeWithText("Search on Shikimori").performClick()
        assertEquals(listOf(MetadataProvider.SHIKIMORI to "A Map of the Tides"), searches)
    }

    @Test
    @Config(qualifiers = "ru-w360dp-h800dp-xhdpi")
    fun largeTextStillAllowsProviderSwitching() {
        state.value = TitleViewModel.MetadataSearchState.Ready(MetadataProvider.ANILIST, results)
        compose.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, 2f),
            ) { screen() }
        }
        shotScreen("metadata_large_text")
        compose.onNodeWithText("AniList").performClick()
        compose.onNodeWithText("MyAnimeList").performClick()
        assertEquals(MetadataProvider.MYANIMELIST, provider.value)
    }

    @Test
    fun refreshFailureKeepsResultsAndAllowsRetry() {
        val page = TitleViewModel.MetadataSearchState.Ready(MetadataProvider.ANILIST, results)
        state.value = page.copy(refreshing = true)
        compose.setContent { screen() }
        awaitText("2020 · Manga")
        compose.runOnIdle { state.value = page.copy(refreshError = AppError.NoSpace()) }
        awaitText("Не удалось обновить. Нажмите, чтобы повторить.")
        compose.onNodeWithText("2020 · Manga").assertExists()
        shotScreen("metadata_refresh_failure")
        compose.onNodeWithText("Не удалось обновить. Нажмите, чтобы повторить.").performClick()
        assertEquals(listOf(MetadataProvider.ANILIST to "A Map of the Tides"), searches)
    }

    @Test
    @Config(qualifiers = "en-w800dp-h900dp-xhdpi")
    fun wideProviderPicker() {
        state.value = TitleViewModel.MetadataSearchState.Ready(MetadataProvider.ANILIST, results)
        compose.setContent { screen(ThemeMode.LIGHT) }
        shotScreen("metadata_wide")
        compose.onNodeWithText("AniList").performClick()
        awaitText("MangaBaka")
        compose.onNodeWithText("Shikimori").performClick()
        assertEquals(MetadataProvider.SHIKIMORI, provider.value)
    }

    @Test
    fun restoredPreviewStillRequiresExplicitConfirmation() {
        state.value = TitleViewModel.MetadataSearchState.Ready(MetadataProvider.ANILIST, results)
        val restoration = StateRestorationTester(compose)
        restoration.setContent { screen() }
        compose.onNodeWithText("2020 · Manga").performClick()
        restoration.emulateSavedInstanceStateRestore()
        awaitText("Предпросмотр")
        assertNull(picked)
        compose.onNodeWithText("Применить").performClick()
        assertEquals(results.first(), picked)
        assertEquals(0, searches.size)
    }

    @Test
    fun theProviderPreferenceIsInTheCatalogSettings() {
        val koin = GlobalContext.get()
        val vm = SettingsViewModel(
            context, settings, koin.get(), koin.get(), koin.get(), koin.get(),
            AppUpdates(context, settings, fetch = { null }, installer = {}),
            koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get(),
        )
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                SettingsScreen(vm, SettingsLinks(), initialSection = SettingsSection.CATALOG)
            }
        }
        awaitText("Сведения на карточке тайтла")
        shotScreen("c1_settings_metadata_provider")
    }
}
