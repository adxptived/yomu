package app.yomu.feature.catalog

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CatalogHeaderStateTest {
    @Test
    fun primarySortIsNotDuplicatedInTagsOrCounter() {
        val sort = ActiveFilter(listOf(1), "Date", ActiveFilter.Kind.SORT)
        val second = ActiveFilter(listOf(2, 1), "Rating", ActiveFilter.Kind.SORT)
        val tag = ActiveFilter(listOf(3), "Action", ActiveFilter.Kind.INCLUDE)
        val all = listOf(sort, tag, second)
        assertEquals(listOf(tag, second), all.toolbarFilters(sort.path))
        assertEquals(all, all.toolbarFilters(null))
        assertEquals(emptyList<ActiveFilter>(), listOf(sort).toolbarFilters(sort.path))
    }

    @Test
    fun collapsesOnDownwardDragAndRevealsTelegramStyleOnUpwardScrollOrFlick() = runTest {
        val header = CatalogHeaderState(
            collapseThreshold = 30f,
            expandThreshold = 84f,
            topPullThreshold = 20f,
            flingExpandVelocity = 1100f,
        )
        fun drag(y: Float) {
            assertEquals(Offset.Zero, header.onPostScroll(Offset(0f, y), Offset.Zero, NestedScrollSource.UserInput))
        }
        // Horizontal drag and side effects do not collapse or expand.
        header.onPostScroll(Offset(150f, 0f), Offset.Zero, NestedScrollSource.UserInput)
        header.onPostScroll(Offset(0f, -150f), Offset.Zero, NestedScrollSource.SideEffect)
        assertFalse(header.compact)

        // Downward drag past threshold collapses.
        drag(-18f)
        assertFalse(header.compact)
        drag(-15f)
        assertTrue(header.compact)

        // Repeated slow small upward nudges separated by slow flings do NOT accumulate to expand.
        drag(50f)
        assertTrue(header.compact)
        assertEquals(Velocity.Zero, header.onPreFling(Velocity(0f, 400f)))
        drag(50f)
        assertTrue(header.compact)
        assertEquals(Velocity.Zero, header.onPreFling(Velocity(0f, 400f)))

        // Comfortable sustained upward drag expands.
        drag(48f)
        assertTrue(header.compact)
        drag(40f)
        assertFalse(header.compact)

        // Brisk Telegram-style upward flick expands immediately even without meeting drag distance.
        drag(-40f)
        assertTrue(header.compact)
        assertEquals(Velocity.Zero, header.onPreFling(Velocity(0f, 1200f)))
        assertFalse(header.compact)

        // Collapse again and verify gentle pull at the top boundary expands cleanly.
        drag(-40f)
        assertTrue(header.compact)
        header.onPostScroll(Offset.Zero, Offset(0f, 10f), NestedScrollSource.UserInput)
        assertTrue(header.compact)
        header.onPostScroll(Offset.Zero, Offset(0f, 12f), NestedScrollSource.UserInput)
        assertFalse(header.compact)
    }
}
