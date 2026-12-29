package app.yomu.core.ui.components

import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SheetFlingBoundaryTest {
    @Test
    fun absorbsOnlyRemainingUpwardMomentum() = runBlocking {
        val boundary = SheetFlingBoundary
        assertEquals(Velocity(0f, -9000f), boundary.onPostFling(Velocity(0f, -400f), Velocity(75f, -9000f)))
        assertEquals(Velocity.Zero, boundary.onPostFling(Velocity.Zero, Velocity(75f, 1500f)))
        assertEquals(Velocity.Zero, boundary.onPostFling(Velocity.Zero, Velocity.Zero))
    }
}
