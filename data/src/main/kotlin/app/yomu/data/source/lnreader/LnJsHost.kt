package app.yomu.data.source.lnreader

import app.yomu.core.common.runCatchingApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

typealias LnJsEvaluate = suspend (
    script: String,
    call: String,
    args: List<String>,
    settings: Map<String, String>,
) -> String

/** Restricted execution boundary. The concrete QuickJS adapter is injected so no Android capability leaks into JS. */
class LnJsHost(
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(2),
    private val timeoutMs: Long = 10_000,
    private val evaluate: LnJsEvaluate,
) {

    suspend fun validate(script: String): Boolean = runCatchingApp {
        call(script, "__yomu_validate", emptyList(), emptyMap())
        true
    }.getOrDefault(false)

    suspend fun call(
        script: String,
        function: String,
        args: List<String>,
        settings: Map<String, String> = emptyMap(),
    ): String = withContext(dispatcher) {
        try {
            withTimeout(timeoutMs) { evaluate(script, function, args, settings) }
        } catch (_: TimeoutCancellationException) {
            throw LnJsTimeoutException(function, timeoutMs)
        }
    }
}

class LnJsTimeoutException(function: String, timeoutMs: Long) : Exception("LN plugin call $function timed out after ${timeoutMs}ms")
