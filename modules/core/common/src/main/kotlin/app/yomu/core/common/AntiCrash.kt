package app.yomu.core.common

import android.content.Context
import kotlinx.coroutines.CoroutineExceptionHandler
import timber.log.Timber
import java.io.File

/**
 * Startup crash-loop detector and Safe Mode coordinator.
 *
 * Records uncaught crash timestamps in a plain text file inside `filesDir` (safe from SharedPreferences locks
 * inside `UncaughtExceptionHandler`). If 2 or more crashes occur within 30 seconds before [markHealthy] runs,
 * the next launch enters [safeMode]: volatile caches are cleared, non-essential background warmups are paused,
 * and the UI can offer log export or DB backup restore.
 */
object AntiCrash {
    private const val WINDOW_MS = 30_000L
    private const val CRASH_THRESHOLD = 2
    private const val FILE_NAME = "anticrash_stamps.txt"

    @Volatile private var stampsFile: File? = null
    @Volatile var safeMode: Boolean = false
        private set
    @Volatile var recentCrashCount: Int = 0
        private set

    /** Background coroutine exception handler that logs instead of terminating the process. */
    val backgroundHandler: CoroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught background coroutine error")
    }

    /** Evaluates previous crash stamps on process start and activates [safeMode] if a crash loop is detected. */
    fun init(context: Context): Boolean {
        val file = File(context.filesDir, FILE_NAME)
        stampsFile = file
        val now = System.currentTimeMillis()
        val recent = readStamps(file).filter { now - it in 0L..WINDOW_MS }
        recentCrashCount = recent.size
        safeMode = recent.size >= CRASH_THRESHOLD
        if (safeMode) {
            val appCtx = context.applicationContext
            Thread({ purgeVolatileCaches(appCtx) }, "yomu-anticrash-purge").start()
        }
        return safeMode
    }

    /** Called synchronously from [ErrorLog]'s uncaught exception handler before process termination. */
    fun recordCrash(nowMs: Long = System.currentTimeMillis()) {
        val file = stampsFile ?: return
        runCatching {
            val recent = (readStamps(file).filter { nowMs - it in 0L..WINDOW_MS } + nowMs).takeLast(5)
            file.parentFile?.mkdirs()
            file.writeText(recent.joinToString("\n"))
        }
    }

    /** Marks the current session healthy once the first screen has stayed alive past startup. */
    fun markHealthy() {
        val file = stampsFile ?: return
        if (!safeMode) {
            runCatching { if (file.exists()) file.delete() }
            recentCrashCount = 0
        }
    }

    /** Exits Safe Mode explicitly after the user chooses to continue or finishes recovery. */
    fun clearSafeMode() {
        safeMode = false
        recentCrashCount = 0
        val file = stampsFile ?: return
        Thread({ runCatching { if (file.exists()) file.delete() } }, "yomu-anticrash-clear").start()
    }

    /** Clears volatile caches that are safe to rebuild (HTTP, DoH, decoded pages, whole-book HTML). */
    fun purgeVolatileCaches(context: Context) {
        runCatching {
            for (name in listOf("http", "doh", "pages", "book-html")) {
                File(context.cacheDir, name).deleteRecursively()
            }
        }
    }

    private fun readStamps(file: File): List<Long> = runCatching {
        if (!file.isFile) return emptyList()
        file.readLines().mapNotNull { it.trim().toLongOrNull() }
    }.getOrDefault(emptyList())
}
