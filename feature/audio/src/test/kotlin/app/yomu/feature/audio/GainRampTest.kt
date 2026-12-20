package app.yomu.feature.audio

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GainRampTest {
    @Test fun delayedGainDoesNotJumpOrOverrideAnotherTrack() = runTest {
        var generation = 1
        val values = mutableListOf(1f)
        assertFalse(rampGain(1f, 0.1f, { generation == 1 }) {
            values.add(it)
            if (values.size == 4) generation++
        })
        assertEquals(4, values.size)
        generation++
        assertFalse(rampGain(values.last(), 0.1f, { generation == 1 }) { error("stale A") })
        assertTrue(rampGain(values.last(), 1f, { generation == 3 }) { values.add(it) })
        assertEquals(1f, values.last())
        assertTrue(values.zipWithNext().all { (a, b) -> kotlin.math.abs(b - a) < 0.1f })
    }
}
