package app.yomu.data.source.lnreader

import app.yomu.core.common.runCatchingApp
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull

typealias LnJsEvaluate = suspend (
    script: String,
    call: String,
    args: List<String>,
    settings: Map<String, String>,
    plugin: LnPlugin?,
) -> String

/**
 * Restricted execution boundary. The concrete QuickJS adapter is injected so no Android capability leaks into JS.
 *
 * The timeout includes queue time. Native calls retain their permits until they return,
 * even when their caller has already timed out.
 */
class LnJsHost(
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val timeoutMs: Long = 30_000,
    private val maxConcurrency: Int = 2,
    private val evaluate: LnJsEvaluate,
) {
    private val gate = Semaphore(maxConcurrency.coerceAtLeast(1))
    private val isolatedScope = CoroutineScope(SupervisorJob() + dispatcher)

    suspend fun validate(script: String): Boolean = runCatchingApp {
        call(script, "__yomu_validate", emptyList(), emptyMap())
        true
    }.getOrDefault(false)

    suspend fun call(
        script: String,
        function: String,
        args: List<String>,
        settings: Map<String, String> = emptyMap(),
        plugin: LnPlugin? = null,
    ): String {
        return withTimeoutOrNull(timeoutMs) {
            gate.acquire()
            val task = isolatedScope.async { evaluate(script, function, args, settings, plugin) }
            // A native call may ignore cancellation. Keep its permit until it actually exits.
            task.invokeOnCompletion { gate.release() }
            try {
                task.await()
            } finally {
                task.cancel()
            }
        } ?: throw LnJsTimeoutException(function, timeoutMs)
    }
}

class LnJsTimeoutException(function: String, timeoutMs: Long) : Exception("LN plugin call $function timed out after ${timeoutMs}ms")
