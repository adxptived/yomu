package app.yomu.feature.catalog

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CatalogHeaderStateTest {
    @Test
    fun tabsFollowDeliberateVerticalDragsWithoutConsumingScroll() {
        val header = CatalogHeaderState(collapseThreshold = 20f, expandThreshold = 100f)
        fun drag(y: Float) {
            assertEquals(Offset.Zero, header.onPostScroll(Offset(0f, y), Offset.Zero, NestedScrollSource.UserInput))
        }
        header.onPostScroll(Offset(120f, 0f), Offset.Zero, NestedScrollSource.UserInput)
        header.onPostScroll(Offset(0f, -100f), Offset.Zero, NestedScrollSource.SideEffect)
        drag(-12f)
        assertFalse(header.compact)
        drag(-9f)
        assertTrue(header.compact)
        drag(4f)
        assertTrue(header.compact)
        // Small upward scroll mid-list keeps the header compact; deliberate upward drag expands it.
        drag(18f)
        assertTrue(header.compact)
        drag(40f)
        assertTrue(header.compact)
        drag(42f)
        assertFalse(header.compact)
        drag(-30f)
        assertTrue(header.compact)
        header.onPostScroll(Offset.Zero, Offset(0f, 1f), NestedScrollSource.UserInput)
        assertFalse(header.compact)
    }
}
