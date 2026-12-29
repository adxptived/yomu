package app.yomu.feature.reader.manga

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StripGesturesTest {
    @Test
    fun `zoom and reset preserve the image point even when the list consumes vertical pan`() {
        val focus = Offset(-432f, 624f)
        for (scale in listOf(1.5f, 2.5f)) {
            val zoom = stripZoomOffset(focus, Offset.Zero, 1f, scale)
            val scroll = -zoom.y / scale
            assertEquals(focus.y, scroll + focus.y / scale, 0.001f)
            val reset = stripZoomOffset(focus, Offset(zoom.x, 0f), scale, 1f)
            assertEquals(0f, reset.x, 0.001f)
            assertEquals(0f, scroll - reset.y, 0.001f)
        }
    }

    @Test
    fun `pair respects system timing and circular slop at the edges`() {
        fun pair(delay: Long, x: Float = 3f, y: Float = 4f) =
            stripTapPair(delay, 40L, 300L, Offset(x, y), 5f)
        assertFalse(pair(39))
        assertTrue(pair(40))
        assertTrue(pair(85))
        assertTrue(pair(300))
        assertFalse(pair(301))
        assertFalse(pair(85, 4f, 4f))
    }

    @Test
    fun `hit test uses clipped physical pages and excludes gaps boundaries and errors`() {
        for (scale in listOf(1f, 1.5f)) {
            val images = mapOf(
                2 to Rect(30f, 0f, 600f, 1f),
                3 to Rect(30f, 10f * scale, 600f, 200f * scale),
                5 to Rect(30f, 440f * scale, 600f, 800f),
            )
            fun page(y: Float, x: Float = 500f) = stripPageAt(Offset(x, y), 2..5, images::get)
            assertEquals(2, page(0.5f))
            assertNull(page(1f))
            assertEquals(3, page(10f * scale))
            assertNull(page(100f, 29f))
            assertNull(page(200f * scale))
            assertNull(page(320f * scale))
            assertEquals(5, page(450f * scale))
        }
    }
}
