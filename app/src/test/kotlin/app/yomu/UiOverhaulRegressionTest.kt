@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package app.yomu

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.core.os.ConfigurationCompat
import androidx.core.os.LocaleListCompat
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.test.core.app.ApplicationProvider
import app.yomu.core.database.BookEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.WebViewLocaleFix
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.domain.model.LibraryFilter
import app.yomu.domain.model.LibraryQuery
import app.yomu.domain.model.QuickMenuStyle
import app.yomu.domain.model.SelectionAction
import app.yomu.domain.model.SelectionActionConfig
import app.yomu.feature.annotations.SelectionMenu
import app.yomu.feature.catalog.ActiveFilter
import app.yomu.feature.catalog.BrowseModel
import app.yomu.feature.catalog.BrowseTab
import app.yomu.feature.catalog.CatalogEvent
import app.yomu.feature.catalog.SearchResults
import app.yomu.feature.catalog.SourceBrowseScreen
import app.yomu.source.FilterList
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class UiOverhaulRegressionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        WebViewLocaleFix.applicationLocalesProvider = null
        stopKoin()
    }

    @Test
    fun yomuSnackbarHostDisplaysMessageAndTriggersAction() {
        val hostState = SnackbarHostState()
        var result: SnackbarResult? = null
        compose.setContent {
            YomuTheme {
                LaunchedEffect(hostState) {
                    result = hostState.showSnackbar("Saved offline", actionLabel = "Undo")
                }
                YomuSnackbarHost(hostState)
            }
        }
        compose.awaitText("Saved offline")
        compose.onNodeWithText("Undo").assertIsDisplayed().performClick()
        compose.awaitCondition { result == SnackbarResult.ActionPerformed }
    }

    @Test
    fun incognitoHidesShareActionsInSelectionMenu() {
        val actions = listOf(
            SelectionActionConfig(SelectionAction.HIGHLIGHT, enabled = true),
            SelectionActionConfig(SelectionAction.COPY, enabled = true),
            SelectionActionConfig(SelectionAction.SHARE, enabled = true),
            SelectionActionConfig(SelectionAction.SHARE_IMAGE, enabled = true),
        )
        compose.setContent {
            YomuTheme {
                CompositionLocalProvider(LocalIncognito provides true) {
                    SelectionMenu(
                        style = QuickMenuStyle.LIST,
                        anchor = Rect(120f, 160f, 240f, 196f),
                        actions = actions,
                        customActions = emptyList(),
                        currentColor = null,
                        onHighlight = { _, _ -> },
                        onAction = {},
                        onCustom = {},
                        onDelete = null,
                        onDismiss = {},
                    )
                }
            }
        }
        compose.awaitText("Highlight")
        compose.onNode(hasText("Copy") and hasClickAction()).assertIsDisplayed()
        compose.onNode(hasText("Share") and hasClickAction()).assertDoesNotExist()
        compose.onNode(hasText("Share as image") and hasClickAction()).assertDoesNotExist()
    }

    @Suppress("DEPRECATION")
    @Test
    fun webViewLocaleFixRestoresDriftedConfigurationAndDefaultLocale() {
        val originalDefault = Locale.getDefault()
        try {
            val ru = Locale.forLanguageTag("ru-RU")
            Locale.setDefault(ru)
            WebViewLocaleFix.applicationLocalesProvider = { LocaleListCompat.create(ru) }

            val drifted = Configuration(context.resources.configuration).apply {
                setLocales(LocaleList.forLanguageTags("en-US"))
            }
            context.resources.updateConfiguration(drifted, context.resources.displayMetrics)
            Locale.setDefault(Locale.US)

            WebViewLocaleFix.restoreIfReset(context)

            assertEquals("ru", Locale.getDefault().language)
            assertEquals("ru", ConfigurationCompat.getLocales(context.resources.configuration)[0]?.language)
        } finally {
            WebViewLocaleFix.applicationLocalesProvider = null
            Locale.setDefault(originalDefault)
        }
    }

    @Test
    fun sourceBrowseDetailedListCardDisplaysMetadataGenresAndSynopsis() {
        val items = listOf(
            SItem(
                url = "/comics/wide-1",
                title = "Wide Comic",
                author = "Author Alex",
                description = "<p>Rich <b>synopsis</b> preview text.</p>",
                genres = listOf("Fantasy", "Action", "Comedy"),
                status = 1,
                type = SourceContent.MANGA,
            ),
        )
        val fakeModel = object : BrowseModel {
            override val sourceId = 101L
            override val exists = true
            override val title = "AComics Test"
            override val isNavigation = false
            override val supportsSearch = false
            override val content = SourceContent.MANGA
            override val webUrl: String? = null
            override val tabs = listOf(BrowseTab.POPULAR)
            override val initialTab = BrowseTab.POPULAR
            override val popular: Flow<PagingData<SItem>> = flowOf(
                PagingData.from(items, LoadStates(LoadState.NotLoading(false), LoadState.NotLoading(true), LoadState.NotLoading(true))),
            )
            override val latest: Flow<PagingData<SItem>> = emptyFlow()
            override val results = MutableStateFlow<SearchResults?>(null)
            override val query = MutableStateFlow("")
            override val filters = MutableStateFlow(FilterList())
            override val filterVersion = MutableStateFlow(0)
            override val activeFilters = MutableStateFlow(emptyList<ActiveFilter>())
            override val searchHistory = MutableStateFlow(emptyList<String>())
            override val inLibrary = MutableStateFlow(emptySet<String>())
            override val events: Flow<CatalogEvent> = emptyFlow()
            override fun submit() = Unit
            override fun searchFromHistory(q: String) = Unit
            override fun removeSearchQuery(query: String) = Unit
            override fun clearSearchHistory() = Unit
            override fun onFilterChanged() = Unit
            override fun resetFilters() = Unit
            override fun resetFilter(path: List<Int>) = Unit
            override fun clearFilters() = Unit
            override fun open(item: SItem) = Unit
            override fun toggleLibrary(item: SItem) = Unit
        }
        compose.setContent {
            YomuTheme {
                SourceBrowseScreen(
                    viewModel = fakeModel,
                    onBack = {},
                    onOpenTitle = {},
                    onOpenNavigation = { _, _, _ -> },
                    onOpenWebView = {},
                )
            }
        }
        compose.awaitText("Wide Comic")
        // Cycle GRID_3 -> GRID_2 -> DETAILED_LIST
        compose.onNodeWithContentDescription("3-column grid").performClick()
        compose.awaitNode(hasContentDescription("2-column grid") and hasClickAction())
        compose.onNodeWithContentDescription("2-column grid").performClick()
        compose.awaitText("Rich synopsis preview text.")
        compose.onNodeWithText("Author Alex", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Fantasy").assertIsDisplayed()
        compose.onNodeWithText("Action").assertIsDisplayed()
    }

    @Test
    fun bookRepositoryObserveBooksLoadsTagsAndMatchesGenreQuery() {
        val koin = GlobalContext.get()
        val db = koin.get<YomuDatabase>()
        val repo = BookRepositoryImpl(context, db, koin.get())
        runBlocking {
            val entity = BookEntity(
                title = "Neuromancer",
                sortTitle = "neuromancer",
                authorsText = "William Gibson",
                seriesName = null,
                seriesId = null,
                seriesIndex = null,
                language = "en",
                description = null,
                publisher = null,
                format = "EPUB",
                uri = "file:///neuromancer.epub",
                isLinked = false,
                fileSize = 1024L,
                fileHash = null,
                coverPath = null,
                status = "READING",
                isManga = false,
                addedAt = 1_700_000_000_000L,
                lastReadAt = null,
                progress = 0f,
                readerSettingsJson = null,
            )
            val id = repo.insert(entity, authors = listOf("William Gibson"), tags = listOf("Sci-Fi", "Cyberpunk"))
            assertTrue(id > 0L)

            val allBooks = repo.observeBooks(LibraryQuery()).first()
            assertEquals(listOf("Cyberpunk", "Sci-Fi"), allBooks.single().tags)

            val byTagFilter = repo.observeBooks(LibraryQuery(filter = LibraryFilter(tag = "Cyberpunk"))).first()
            assertEquals(listOf(id), byTagFilter.map { it.id })

            val bySearchText = repo.observeBooks(LibraryQuery(search = "Cyberpunk")).first()
            assertEquals(listOf(id), bySearchText.map { it.id })
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun readerTopBarGlassCapsuleAndLightPaperSnackbarRenderLegibly() {
        val hostState = SnackbarHostState()
        compose.setContent {
            YomuTheme(forceDark = false) {
                LaunchedEffect(hostState) {
                    hostState.showSnackbar("Chapter saved offline", actionLabel = "Undo")
                }
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    // Split dark/light background simulating an illustrated PDF spread.
                    Row(Modifier.matchParentSize()) {
                        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF1A1625)))
                        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFF6F4EF)))
                    }
                    app.yomu.feature.reader.ReaderTopBar(
                        backdrop = null,
                        transparent = true,
                        paper = Color.White,
                        preview = null,
                        title = "Minecraft Game Design (2019)",
                        subtitle = "Chapter 2 · Page 15",
                        bookmarked = false,
                        onBack = {},
                        onBookmark = {},
                    )
                    YomuSnackbarHost(
                        hostState = hostState,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
                    )
                }
            }
        }
        compose.awaitText("Minecraft Game Design (2019)")
        compose.awaitText("Chapter saved offline")
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/reader_glass_title_and_light_snackbar.png")
    }
}
