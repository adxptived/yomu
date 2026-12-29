package app.yomu.core.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Above the sector cap the ring keeps the first actions plus "More"; nothing is dropped or shrunk. */
class WheelLayoutTest {
    @Test
    fun `oversized text and narrow windows switch to the complete list`() {
        val phone = IntSize(720, 1440)
        assertTrue(Density(2f).wheelFits(8, phone))
        assertFalse(Density(2f, fontScale = 1.5f).wheelFits(7, phone))
        assertFalse(Density(2f).wheelFits(8, IntSize(1440, 550)))
    }

    @Test
    fun `a small wheel shows every action directly`() {
        assertEquals(listOf(0), WheelLayout.ringIndices(1))
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), WheelLayout.ringIndices(7))
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7), WheelLayout.ringIndices(8))
        assertEquals(-1, WheelLayout.moreIndex(7))
        assertEquals(-1, WheelLayout.moreIndex(8))
        assertTrue(WheelLayout.overflowIndices(8).isEmpty())
    }

    @Test
    fun `nine actions keep seven and add More`() {
        val ring = WheelLayout.ringIndices(9)
        assertEquals(WheelLayout.MAX_WHEEL_SECTORS, ring.size)
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 9), ring)
        assertEquals(9, WheelLayout.moreIndex(9))
        assertTrue(WheelLayout.isMore(9, ring.lastIndex))
        assertFalse(WheelLayout.isMore(9, 0))
    }

    @Test
    fun `twenty actions stay reachable behind More`() {
        val ring = WheelLayout.ringIndices(20)
        assertEquals(WheelLayout.MAX_WHEEL_SECTORS, ring.size)
        assertEquals(listOf(7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19), WheelLayout.overflowIndices(20))
        // Every real action is on the ring or in the list exactly once.
        val all = ring.filter { it < 20 } + WheelLayout.overflowIndices(20)
        assertEquals((0 until 20).toList(), all.sorted())
    }

    @Test
    fun `an empty wheel has no sectors and no More`() {
        assertTrue(WheelLayout.ringIndices(0).isEmpty())
        assertEquals(-1, WheelLayout.moreIndex(0))
        assertTrue(WheelLayout.overflowIndices(0).isEmpty())
    }

    @Test
    fun `the ring radius only grows with the visible sectors`() {
        // The radius depends on the ring size, so a wheel with More keeps the size of an eight-sector wheel.
        assertEquals(radialRadiusDp(WheelLayout.ringIndices(20).size), radialRadiusDp(WheelLayout.MAX_WHEEL_SECTORS))
        assertEquals(radialRadiusDp(4), radialRadiusDp(WheelLayout.ringIndices(4).size))
    }

    @Test
    fun `compact geometry constants keep ~20 percent smaller radial footprint`() {
        assertEquals(74.dp, radialRadiusDp(5))
        assertEquals(84.dp, radialRadiusDp(7))
        assertEquals(92.dp, radialRadiusDp(8))
        assertEquals(54.dp, RADIAL_BUTTON_DP)
        assertEquals(48.dp, RADIAL_CENTER_DP)
        assertEquals(8.dp, RADIAL_DISC_MARGIN_DP)
    }

    @Test
    fun `wheelCenter clamps inside safe drawing insets`() {
        val center = wheelCenter(
            anchor = Offset(10f, 10f),
            radiusPx = 148f,
            buttonPx = 108f,
            marginPx = 16f,
            widthPx = 1080f,
            heightPx = 2400f,
            insetLeftPx = 40f,
            insetTopPx = 120f,
            insetRightPx = 20f,
            insetBottomPx = 80f,
        )
        // reach = 148 + 54 + 16 * 2 = 234
        assertEquals(274f, center.x, 0.01f)
        assertEquals(354f, center.y, 0.01f)
    }

    @Test
    fun `wheelSectorAt returns null in dead zone and clockwise sectors outside it`() {
        val density = Density(2f)
        val window = IntSize(1080, 1920)
        val anchor = Offset(540f, 960f)
        val actions = List(4) { i -> RadialAction(Icons.Default.Star, "Action $i") {} }
        val state = RadialState(anchor, actions)
        with(density) {
            assertNull(wheelSectorAt(state, anchor, window))
            assertNull(wheelSectorAt(state, Offset(540f, 960f + 10.dp.toPx()), window))
            assertEquals(0, wheelSectorAt(state, Offset(540f, 960f - 70.dp.toPx()), window))
            assertEquals(1, wheelSectorAt(state, Offset(540f + 70.dp.toPx(), 960f), window))
            assertEquals(2, wheelSectorAt(state, Offset(540f, 960f + 70.dp.toPx()), window))
            assertEquals(3, wheelSectorAt(state, Offset(540f - 70.dp.toPx(), 960f), window))
        }
    }
}
