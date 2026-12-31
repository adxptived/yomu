package app.yomu.feature.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.BookGridItem
import app.yomu.core.ui.components.rememberTabSwipeState
import app.yomu.core.ui.components.tabSwipeContainer
import app.yomu.data.library.LibraryProjectionItem
import app.yomu.domain.model.Book
import app.yomu.domain.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class LibraryFocusHubTest {
    @get:Rule val compose = createComposeRule()
    private val events = mutableListOf<String>()

    private fun book(id: Long) = Book(id = id, title = "Title $id", format = BookFormat.EPUB, uri = "file:///$id.epub")

    private fun show(pinCount: Int = 1, recentCount: Int = 1) {
        compose.setContent {
            MaterialTheme {
                val parent = rememberTabSwipeState(0, 2, onSelectTab = { events += "parent" })
                Box(Modifier.width(320.dp).tabSwipeContainer(parent)) {
                    LibraryFocusHub(
                        continueItems = List(recentCount + 1) { ContinueItem.BookItem(book(it + 1L)) },
                        positions = emptyMap(),
                        recentEnabled = true,
                        pins = List(pinCount) { LibraryProjectionItem.Local(book(3L + it)) },
                        showProgress = true,
                        onOpenBook = { events += "open ${it.id}" },
                        onBookDetails = { events += "details ${it.id}" },
                        onContinueOnline = {},
                        onOpenTitle = {},
                        onLongClickBook = { events += "hold ${it.id}" },
                        onLongClickOnline = {},
                    )
                }
            }
        }
    }

    @Test fun fullRowAndShelvesKeepTheirActions() {
        show()
        compose.onNodeWithText("Title 1").performTouchInput { click(Offset(width - 3f, center.y)) }
        compose.onNodeWithText("Title 1").performTouchInput { longClick() }
        compose.onNodeWithText("Title 3").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Recent 1").performClick()
        compose.onNodeWithText("Title 2").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { assertEquals(listOf("open 1", "hold 1", "details 3", "details 2"), events) }
    }

    @Test fun doubleTapOpensOnceWithoutDetailsOrLongPress() {
        show()
        compose.onNodeWithText("Title 3").performTouchInput { doubleClick() }
        compose.onNodeWithText("Recent 1").performClick()
        compose.onNodeWithText("Title 2").performTouchInput { doubleClick() }
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { assertEquals(listOf("open 3", "open 2"), events) }
    }

    @Test fun singleTapAndHoldOnRecentNeverStartReading() {
        show()
        compose.onNodeWithText("Recent 1").performClick()
        compose.onNodeWithText("Title 2").performTouchInput { click() }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Title 2").performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(listOf("details 2", "hold 2"), events) }
    }

    @Test fun switchingShelvesCancelsPendingSingleTap() {
        show()
        compose.onNodeWithText("Title 3").performTouchInput { click() }
        compose.onNodeWithText("Recent 1").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Recent 1").assertIsSelected()
        compose.runOnIdle { assertEquals(emptyList<String>(), events) }
    }

    private fun showGridTile(selecting: Boolean) {
        compose.setContent {
            MaterialTheme {
                BookGridItem(
                    title = "Grid book", subtitle = "Author", cover = null, progress = 0f,
                    modifier = Modifier.width(112.dp), selectionMode = selecting,
                    onClick = { events += "tap" }, onDoubleClick = { events += "read" },
                    onLongClick = { events += "hold" },
                )
            }
        }
    }

    @Test fun gridDoubleTapSkipsDetails() {
        showGridTile(false)
        compose.onNodeWithText("Grid book").performTouchInput { doubleClick() }
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { assertEquals(listOf("read"), events) }
    }

    @Test fun selectionModeDoesNotStartReading() {
        showGridTile(true)
        compose.onNodeWithText("Grid book").performTouchInput { doubleClick() }
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { assertEquals(listOf("tap", "tap"), events) }
    }

    @Test fun shelfEdgesMatchTheTabsForOneAndTwoBooks() {
        show(pinCount = 2)
        val start = compose.onNodeWithText("Pinned 2").fetchSemanticsNode().boundsInRoot.left
        val end = compose.onNodeWithText("Recent 1").fetchSemanticsNode().boundsInRoot.right
        val first = compose.onNodeWithText("Title 3").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithText("Title 4").fetchSemanticsNode().boundsInRoot
        assertEquals(start, first.left, 1f)
        assertEquals(end, second.right, 1f)
        assertEquals(first.width, second.width, 1f)
        compose.onNodeWithText("Recent 1").performClick()
        compose.waitForIdle()
        val single = compose.onNodeWithText("Title 2").fetchSemanticsNode().boundsInRoot
        assertEquals(start, single.left, 1f)
        assertEquals(end, single.right, 1f)
    }

    @Test fun recentOnlyUsesAHeadingAndKeepsDoubleTap() {
        show(pinCount = 0, recentCount = 3)
        compose.onNodeWithText("Recent").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("Pinned", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Title 2").performTouchInput { doubleClick() }
        compose.runOnIdle { assertEquals(listOf("open 2"), events) }
    }

    @Test fun pinsOnlyUsesAHeadingWithoutAnEmptyRecentTab() {
        show(pinCount = 2, recentCount = 0)
        compose.onNodeWithText("Pinned").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("Recent", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Title 4").assertIsDisplayed()
    }

    @Test fun swipesStayInsideTheHub() {
        show()
        compose.onNodeWithText("Pinned 1").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Recent 1").assertIsSelected()
        compose.onNodeWithText("Title 2").performTouchInput { swipeRight() }
        compose.onNodeWithText("Pinned 1").assertIsSelected()
        compose.runOnIdle { assertEquals(emptyList<String>(), events) }
    }

    @Test fun threeBooksPreviewTheThirdAndRememberEachShelfPosition() {
        show(pinCount = 3, recentCount = 3)
        val first = compose.onNodeWithText("Title 3").fetchSemanticsNode().boundsInRoot
        val preview = compose.onNodeWithText("Title 5").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(preview.width > 0 && preview.width < first.width)
        compose.onNodeWithText("Title 4").performTouchInput { swipeLeft(durationMillis = 500) }
        compose.onNodeWithText("Pinned 3").assertIsSelected()
        compose.onNodeWithText("Title 5").assertIsDisplayed()
        compose.onNodeWithText("Recent 3").performClick()
        compose.onNodeWithText("Title 2").assertIsDisplayed()
        compose.onNodeWithText("Title 3").performTouchInput { swipeLeft(durationMillis = 500) }
        compose.onNodeWithText("Title 4").performTouchInput { doubleClick() }
        compose.onNodeWithText("Pinned 3").performClick()
        compose.onNodeWithText("Title 5").performTouchInput { doubleClick() }
        compose.runOnIdle { assertEquals(listOf("open 4", "open 5"), events) }
    }

    @Test fun lastOfTwentyBooksCanBeOpened() {
        show(pinCount = 20)
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(19)
        compose.onNodeWithText("Title 22").performTouchInput { doubleClick() }
        compose.runOnIdle { assertEquals(listOf("open 22"), events) }
    }

    @Test fun booksScrollBeforeSwitchingShelves() {
        show(pinCount = 20)
        compose.onNodeWithText("Title 3").performTouchInput { swipeLeft(durationMillis = 600) }
        compose.onNodeWithText("Pinned 20").assertIsSelected()
        compose.onNodeWithText("Title 5").assertIsDisplayed()
        compose.runOnIdle { assertEquals(emptyList<String>(), events) }
    }
}
