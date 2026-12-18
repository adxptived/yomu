package app.yomu.data.source

import app.yomu.core.common.AppError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Recent behaviour of a source, collected from catalog calls (kept in memory for the running session). */
data class SourceHealth(
    /** Failures in a row since the last success. */
    val failures: Int = 0,
    val lastError: Throwable? = null,
    val lastFailureAt: Long = 0,
    val lastSuccessAt: Long = 0,
    /** Duration of the last successful call. */
    val lastLatencyMs: Long = 0,
    /** Epoch ms until which the circuit breaker stays open (half-open probe allowed after). */
    val openUntilMs: Long = 0,
) {
    /** Failed repeatedly and has not answered since: shown as "not responding" in the source list and global search. */
    val unstable: Boolean get() = failures >= UNSTABLE_AFTER

    /** Answered but slowly (the last call took longer than [SLOW_MS]). */
    val slow: Boolean get() = failures == 0 && lastLatencyMs >= SLOW_MS

    /** True while the circuit breaker is open at [nowMs]. */
    fun isCircuitOpen(nowMs: Long = System.currentTimeMillis()): Boolean =
        failures >= CIRCUIT_OPEN_AFTER && nowMs < openUntilMs

    companion object {
        const val UNSTABLE_AFTER = 2
        const val CIRCUIT_OPEN_AFTER = 3
        const val SLOW_MS = 8_000L
        const val BASE_COOLDOWN_MS = 2 * 60_000L
        const val MAX_COOLDOWN_MS = 10 * 60_000L
    }
}

/** Tracks successes and failures per source id. Device-offline, 404, and captcha errors are not counted. */
class SourceHealthTracker(private val clock: () -> Long = System::currentTimeMillis) {
    private val _state = MutableStateFlow<Map<Long, SourceHealth>>(emptyMap())
    val state: StateFlow<Map<Long, SourceHealth>> = _state.asStateFlow()

    operator fun get(sourceId: Long): SourceHealth = _state.value[sourceId] ?: SourceHealth()

    fun isCircuitOpen(sourceId: Long): Boolean = get(sourceId).isCircuitOpen(clock())

    fun success(sourceId: Long, latencyMs: Long) {
        _state.update { it + (sourceId to SourceHealth(lastSuccessAt = clock(), lastLatencyMs = latencyMs)) }
    }

    fun failure(sourceId: Long, error: Throwable) {
        val mapped = AppError.from(error)
        if (mapped is AppError.NoNetwork || mapped is AppError.NeedsWebView) return
        if (mapped is AppError.Http && mapped.code == 404) return
        val now = clock()
        _state.update { m ->
            val old = m[sourceId] ?: SourceHealth()
            val failures = old.failures + 1
            val openUntil = if (failures >= SourceHealth.CIRCUIT_OPEN_AFTER) {
                val shift = (failures - SourceHealth.CIRCUIT_OPEN_AFTER).coerceIn(0, 3)
                val cooldown = (SourceHealth.BASE_COOLDOWN_MS shl shift).coerceAtMost(SourceHealth.MAX_COOLDOWN_MS)
                now + cooldown
            } else 0L
            m + (sourceId to old.copy(failures = failures, lastError = error, lastFailureAt = now, openUntilMs = openUntil))
        }
    }

    fun reset(sourceId: Long) {
        _state.update { it - sourceId }
    }
}
