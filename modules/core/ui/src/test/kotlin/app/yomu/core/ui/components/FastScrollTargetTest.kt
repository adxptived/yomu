package app.yomu.core.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FastScrollTargetTest {
    @Test
    fun `drag starts at the live position after a fling without a size change`() {
        var count = 110
        var first = 10
        val target = FastScrollTarget({ count }, { first }, { 10 }, { false }, {})
        assertEquals(0.1f, target.scrollFraction())
        first = 80
        assertEquals(0.8f, target.scrollFraction())
        count = 0
        assertEquals(0f, target.scrollFraction())
    }
}
