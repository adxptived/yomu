package app.yomu.data.source

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import timber.log.Timber
import java.io.IOException

/** Quarantine state of an extension that repeatedly crashed. */
data class QuarantinedExtension(
    val id: String,
    val crashCount: Int,
    val lastError: String,
    val quarantinedAtMs: Long,
)

/**
 * Isolates crashing APK and JS extensions so a broken source cannot crash Yomu.
 * After [threshold] crashes within [windowMs], the extension is quarantined until the user
 * re-enables or updates it.
 */
class ExtensionCrashGuard(
    private val threshold: Int = DEFAULT_THRESHOLD,
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private val crashTimes = HashMap<String, ArrayDeque<Long>>()
    private val _quarantined = MutableStateFlow<Map<String, QuarantinedExtension>>(emptyMap())
    val quarantined: StateFlow<Map<String, QuarantinedExtension>> = _quarantined.asStateFlow()

    fun isQuarantined(extensionId: String): Boolean = extensionId in _quarantined.value

    fun unquarantine(extensionId: String) {
        synchronized(lock) {
            crashTimes.remove(extensionId)
            _quarantined.update { it - extensionId }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            crashTimes.clear()
            _quarantined.value = emptyMap()
        }
    }

    /** Records a crash for [extensionId] and quarantines it if the rolling threshold is reached. */
    fun recordCrash(extensionId: String, error: Throwable): Boolean {
        val now = clock()
        val msg = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        synchronized(lock) {
            val deque = crashTimes.getOrPut(extensionId) { ArrayDeque() }
            while (deque.isNotEmpty() && now - deque.first() > windowMs) {
                deque.removeFirst()
            }
            deque.addLast(now)
            Timber.w(error, "ExtensionCrashGuard: %s failed (%d/%d)", extensionId, deque.size, threshold)
            if (deque.size >= threshold) {
                _quarantined.update { current ->
                    current + (extensionId to QuarantinedExtension(extensionId, deque.size, msg, now))
                }
                return true
            }
            return false
        }
    }

    /**
     * Runs [block] inside a crash boundary for [extensionId].
     * [CancellationException] is always rethrown; any other [Throwable] (including [LinkageError]
     * and [RuntimeException] from third-party extension code) is recorded and converted to [IOException].
     */
    suspend inline fun <T> guard(extensionId: String, crossinline block: suspend () -> T): T {
        if (isQuarantined(extensionId)) {
            throw ExtensionQuarantinedException(extensionId)
        }
        return try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (recordCrash(extensionId, e)) {
                throw ExtensionQuarantinedException(extensionId, e)
            }
            throw e
        } catch (t: Throwable) {
            if (recordCrash(extensionId, t)) {
                throw ExtensionQuarantinedException(extensionId, t)
            }
            throw IOException("Extension $extensionId failed: ${t.message ?: t.javaClass.simpleName}", t)
        }
    }

    companion object {
        const val DEFAULT_THRESHOLD = 3
        const val DEFAULT_WINDOW_MS = 10 * 60 * 1000L

        /** Shared guard instance used across APK and JS extension loaders. */
        val shared = ExtensionCrashGuard()
    }
}

class ExtensionQuarantinedException(val extensionId: String, cause: Throwable? = null) :
    IOException("Extension $extensionId was quarantined after repeated crashes", cause)
