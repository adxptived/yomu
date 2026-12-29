package app.yomu.data.source.lnreader

import app.yomu.core.common.runCatchingApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeout

typealias LnJsEvaluate = suspend (
    script: String,
    call: String,
    args: List<String>,
    settings: Map<String, String>,
) -> String

/**
 * Restricted execution boundary. The concrete QuickJS adapter is injected so no Android capability leaks into JS.
 *
 * Uses a semaphore-bounded concurrency limit over [dispatcher] (default [Dispatchers.IO]) rather than a fixed 2-thread
 * pool, so a hung non-interruptible QuickJS call stays isolated on its own thread and never starves other plugins.
 */
class LnJsHost(
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val timeoutMs: Long = 10_000,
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
    ): String {
        gate.acquire()
        var released = false
        fun releaseOnce() {
            if (!released) {
                released = true
                gate.release()
            }
        }
        val result = CompletableDeferred<String>()
        val job = isolatedScope.launch {
            try {
                result.complete(evaluate(script, function, args, settings))
            } catch (t: Throwable) {
                result.completeExceptionally(t)
            }
        }
        return try {
            withTimeout(timeoutMs) { result.await() }
        } catch (_: TimeoutCancellationException) {
            job.cancel()
            throw LnJsTimeoutException(function, timeoutMs)
        } finally {
            releaseOnce()
        }
    }
}

class LnJsTimeoutException(function: String, timeoutMs: Long) : Exception("LN plugin call $function timed out after ${timeoutMs}ms")
