package app.yomu.data.catalog

import app.yomu.core.common.AppError
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceHealthTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verifies [SourceHealthTracker] circuit-breaker isolation and recovery rules. */
class NetworkErrorMatrixTest {

    @Test
    fun offline404AndWebViewDoNotPoisonSourceHealth() {
        var now = 10_000L
        val tracker = SourceHealthTracker(clock = { now })
        val src = 101L

        tracker.failure(src, AppError.NoNetwork())
        tracker.failure(src, AppError.Http(404))
        tracker.failure(src, AppError.NeedsWebView("https://example.invalid/check"))

        val health = tracker[src]
        assertEquals(0, health.failures)
        assertFalse(health.unstable)
        assertFalse(tracker.isCircuitOpen(src))
    }

    @Test
    fun failingSourceOpensCircuitWithoutAffectingHealthyPeers() {
        var now = 100_000L
        val tracker = SourceHealthTracker(clock = { now })
        val badSource = 1L
        val fastA = 2L
        val fastB = 3L

        // Two healthy peers respond quickly.
        tracker.success(fastA, latencyMs = 120L)
        tracker.success(fastB, latencyMs = 180L)

        // Third source hits 503 repeatedly and opens its circuit breaker.
        repeat(SourceHealth.CIRCUIT_OPEN_AFTER) {
            tracker.failure(badSource, AppError.Http(503))
        }
        assertTrue(tracker[badSource].unstable)
        assertTrue(tracker.isCircuitOpen(badSource))

        // Fast peers remain completely unaffected.
        assertFalse(tracker[fastA].unstable)
        assertFalse(tracker.isCircuitOpen(fastA))
        assertFalse(tracker[fastB].unstable)
        assertFalse(tracker.isCircuitOpen(fastB))

        // After cooldown elapses, half-open probe is allowed and success resets failures.
        now += SourceHealth.BASE_COOLDOWN_MS + 1L
        assertFalse(tracker.isCircuitOpen(badSource))
        tracker.success(badSource, latencyMs = 200L)
        assertEquals(0, tracker[badSource].failures)
    }
}
