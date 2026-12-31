package app.yomu.feature.library

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import app.yomu.core.datastore.LibraryCoverBadge
import app.yomu.core.datastore.LibraryHeaderStyle
import app.yomu.core.datastore.LibraryLayout
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.library.LibraryProjectionItem
import app.yomu.domain.model.Book
import app.yomu.domain.model.BookFormat
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.LibrarySort
import java.io.File
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class LibraryFocusRenderTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var root: View

    private fun draw(count: Int, dark: Boolean = true, scale: Float = 1f, recent: Boolean = true, progress: Float = 1f) {
        val titles = listOf("One Piece", "manga test", "Monte Cristo", "The Tides", "The Hobbit")
        val fractions = listOf(0f, progress, .36f, .62f, .8f)
        fun book(i: Int) = Book(
            id = i.toLong(), title = titles[i], format = BookFormat.EPUB,
            uri = "file:///$i.epub", progress = fractions[i],
        )
        compose.setContent {
            YomuTheme(forceDark = dark) {
                root = LocalView.current
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    Surface(Modifier.width(if (dark) 376.dp else 320.dp).testTag("card"), color = MaterialTheme.colorScheme.surface) {
                        LibraryFocusHub(
                            continueItems = List(4) { ContinueItem.BookItem(book(it)) },
                            positions = emptyMap(),
                            recentEnabled = recent,
                            pins = List(count) { LibraryProjectionItem.Local(book(it + 1)) },
                            showProgress = true,
                            onOpenBook = {}, onBookDetails = {}, onContinueOnline = {},
                            onOpenTitle = {}, onLongClickBook = {}, onLongClickOnline = {},
                        )
                    }
                }
            }
        }
        if (scale > 1f) {
            compose.onNodeWithContentDescription("Закреплено").assertIsDisplayed()
            compose.onNodeWithContentDescription("Недавние").assertIsDisplayed()
        }
        save(when {
            progress < 1f -> "partial"
            !recent -> "pins"
            scale > 1f -> "large"
            else -> "host$count"
        })
        if (count == 3) {
            compose.onNodeWithText("Monte Cristo").performTouchInput { swipeLeft(durationMillis = 550) }
            save("hostEnd")
        }
    }

    @Test fun recentOnly() = draw(0)
    @Test fun pinsOnly() = draw(2, recent = false)
    @Test fun partial() = draw(1, progress = .63f)
    @Test fun one() = draw(1)
    @Test fun three() = draw(3)
    @Test fun narrow() = draw(4, dark = false)

    @Test
    @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi")
    fun largeText() = draw(1, dark = false, scale = 2f)

    private fun save(name: String) {
        val bounds = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
        val bitmap = Bitmap.createBitmap(bounds.width.toInt(), bounds.height.toInt(), Bitmap.Config.ARGB_8888)
        compose.runOnIdle {
            val canvas = Canvas(bitmap)
            canvas.translate(-bounds.left, -bounds.top)
            root.draw(canvas)
        }
        val dir = File("build/outputs/focus").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private data class Display(
        val layout: LibraryLayout = LibraryLayout.GRID,
        val columns: Int = 3,
        val badge: LibraryCoverBadge = LibraryCoverBadge.ICON,
        val separate: Boolean = false,
        val compact: Boolean = false,
        val pinCount: Int = 1,
        val recent: Boolean = true,
        val resume: Boolean = true,
        val details: Boolean = true,
        val unified: Boolean = true,
        val carousel: Boolean = false,
        val controls: Boolean = true,
        val sort: LibrarySort = LibrarySort.LAST_READ,
    )

    @Test fun layoutsAndHeaderSettings() = verifyDisplay(dark = true)

    @Test
    @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi")
    fun narrowLibrarySettings() = verifyDisplay(dark = false)

    private fun verifyDisplay(dark: Boolean) {
        val state = mutableStateOf(Display())
        val titles = listOf("The Count of Monte Cristo", "The Tides", "Treasure Island", "Dune", "A very long title for a book", "Emma", "Poems", "Manuscript")
        val books = titles.mapIndexed { index, title ->
            Book(
                id = index + 1L, title = title, authors = listOf("Example Author"),
                format = if (index == 1) BookFormat.AUDIO else BookFormat.EPUB,
                uri = "file:///$index.epub", progress = .45f, addedAt = index.toLong(),
            )
        }
        val online = CatalogEntry(
            id = 100, sourceId = 1, title = "Online novel", author = "Online Author",
            url = "/novel", addedAt = 100, lastReadAt = 100, unread = 7, chapterCount = 10,
        )
        val pages = flowOf(PagingData.from(books))
        val resume = books.take(3).map { ContinueItem.BookItem(it) }
        compose.setContent {
            val options = state.value
            val pinned = books.drop(3).take(options.pinCount)
            val items = if (options.resume) resume else emptyList()
            root = LocalView.current
            YomuTheme(forceDark = dark, reduceMotionOverride = true) {
                Surface(Modifier.width(if (dark) 376.dp else 320.dp).testTag("card"), color = MaterialTheme.colorScheme.surface) {
                    LibraryGrid(
                        badgeMode = options.badge, gridState = rememberLazyGridState(), listState = rememberLazyListState(),
                        books = pages.collectAsLazyPagingItems(), showBooks = true, batchImport = false,
                        layout = options.layout,
                        headerStyle = if (options.separate) LibraryHeaderStyle.SEPARATE else LibraryHeaderStyle.FOCUS,
                        focusContinueItems = items, focusPositions = emptyMap(), focusRecentEnabled = options.recent,
                        onFocusContinueOnline = {}, columns = options.columns, showAuthor = options.details,
                        showProgress = options.details, showUnreadBadge = options.details, topInset = 0.dp,
                        selection = emptySet(), selectionMode = false,
                        onlineTiles = if (options.carousel) emptyList() else listOf(online),
                        unified = options.unified, ascending = false, pins = pinned.map { "book:${it.id}" }.toSet(),
                        pinnedOnline = emptyList(), pinnedBooks = pinned, compactPins = options.compact,
                        controlsEnabled = options.controls, openSort = {}, openView = {},
                        header = {
                            if (options.separate && items.isNotEmpty()) {
                                ContinueReading(
                                    options.badge, if (options.recent) items else items.take(1), emptyMap(),
                                    options.details, options.details, options.details, {}, {}, {}, {}, {}, {},
                                )
                            }
                            if (options.carousel) {
                                OnlineShelf(
                                    options.badge, listOf(online), 1, options.details, options.details, options.details,
                                    {}, {}, {}, {}, false, {}, {},
                                )
                            }
                        },
                        sectionLabels = !options.unified, onOpenTitle = {}, onOnlineLongPress = {},
                        onClick = {}, onQuickOpen = {}, onLongClick = {}, sort = options.sort, swipeEnabled = true,
                        onToggleRead = {}, onRemove = {},
                    )
                }
            }
        }
        fun check(name: String, display: Display) {
            compose.runOnIdle { state.value = display }
            compose.waitForIdle()
            if (display.pinCount == 1) compose.onAllNodesWithText("Dune").assertCountEquals(1)
            if (!display.details) {
                compose.onAllNodesWithText("Example Author", substring = true).assertCountEquals(0)
                compose.onAllNodesWithText("Online Author", substring = true).assertCountEquals(0)
                compose.onAllNodesWithText("45%").assertCountEquals(0)
            }
            save((if (dark) "en" else "ru") + name)
        }
        check("focus", Display())
        check("classic", Display(separate = true))
        check("compactPins", Display(separate = true, compact = true, recent = false))
        check("classicMany", Display(separate = true, compact = true, pinCount = 4))
        check("recentOnly", Display(pinCount = 0))
        check("classicHidden", Display(separate = true, compact = true, details = false))
        check("hidden", Display(details = false))
        check("carousel", Display(carousel = true, unified = false, details = false, resume = false))
        check("sections", Display(unified = false, resume = false))
        check("noControls", Display(controls = false, resume = false, recent = false))
        LibraryLayout.entries.forEach { check(it.name, Display(layout = it, resume = false)) }
        listOf(0, 2, 3, 4, 5, 6).forEach { check("columns$it", Display(columns = it, resume = false)) }
        LibraryCoverBadge.entries.forEach { check("badge$it", Display(badge = it, resume = false)) }
        LibrarySort.entries.forEach { check("sort$it", Display(sort = it, resume = false)) }
    }
}
