package app.yomu.core.ui.components

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoverFailureWindowTest {
    @Test
    fun scrollingDoesNotRestartABrokenRequestAndFailuresExpire() {
        var now = 0L
        val failures = CoverFailureWindow { now }
        failures.record("one")
        assertFalse(failures.blocked("another"))
        now = 59_999L
        assertTrue(failures.blocked("one"))
        now++
        assertFalse(failures.blocked("one"))
    }

    @Test
    fun refreshAndNewHeadersAllowImmediateRecovery() {
        val failures = CoverFailureWindow { 1L }
        failures.record("a")
        failures.record("b")
        failures.remove("a")
        assertFalse(failures.blocked("a"))
        assertTrue(failures.blocked("b"))
        failures.clear()
        assertFalse(failures.blocked("b"))
    }
}
