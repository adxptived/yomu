package app.yomu.data.source

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber
import java.io.File
import java.io.IOException

/** How extension APKs (and optional self-updates) are installed. */
enum class ExtensionInstallMode {
    /** Yomu's default: private APK storage loaded via ClassLoader without system installer prompts. */
    PRIVATE,

    /** Android's [PackageInstaller] session API for system-wide shared APKs. */
    PACKAGE_INSTALLER,

    /** Silent install/update via Shizuku privileged service (when Shizuku is running and granted). */
    SHIZUKU,
    ;

    companion object {
        fun of(raw: String?): ExtensionInstallMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PRIVATE
    }
}

/**
 * Installs APK files via Android's [PackageInstaller] session API or silently via Shizuku when available.
 * Shizuku is probed dynamically without hard compile-time coupling so builds without Shizuku never fail.
 */
object ExtensionInstaller {
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val ACTION_INSTALL_RESULT = "app.yomu.action.EXTENSION_INSTALL_RESULT"

    /** True if the Shizuku manager app is installed on this device. */
    fun isShizukuInstalled(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        }
        true
    }.getOrDefault(false)

    /** True if Shizuku binder is active and permission is granted (checked via reflection if SDK is linked). */
    fun isShizukuReady(context: Context): Boolean {
        if (!isShizukuInstalled(context)) return false
        return runCatching {
            val clazz = Class.forName("rikka.shizuku.Shizuku")
            val ping = clazz.getMethod("pingBinder").invoke(null) as? Boolean ?: false
            if (!ping) return@runCatching false
            val granted = clazz.getMethod("checkSelfPermission").invoke(null) as? Int
            granted == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    /**
     * Stages and commits [apk] through Android's [PackageInstaller] session API.
     * On Android 12+ with `setRequireUserAction(USER_ACTION_NOT_REQUIRED)`, updates to packages
     * originally installed by Yomu can complete silently without a confirmation dialog.
     */
    suspend fun installWithPackageInstaller(context: Context, apk: File): Int = withContext(Dispatchers.IO) {
        if (!apk.isFile || apk.length() <= 0L) throw IOException("APK file is missing or empty")
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        var committed = false
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("extension.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
                    session.fsync(out)
                }
                val callbackIntent = Intent(ACTION_INSTALL_RESULT).setPackage(context.packageName)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val sender = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags).intentSender
                session.commit(sender)
                committed = true
            }
        } catch (e: Exception) {
            if (!committed) runCatching { installer.abandonSession(sessionId) }
            Timber.w(e, "PackageInstaller commit failed for %s", apk.name)
            throw e
        }
        sessionId
    }

    /**
     * Silently installs [apk] via Shizuku's privileged shell (`pm install -r -S <size>`).
     * Throws [IOException] if Shizuku is unavailable or the install command fails.
     */
    suspend fun installWithShizuku(context: Context, apk: File) = withContext(Dispatchers.IO) {
        if (!apk.isFile || apk.length() <= 0L) throw IOException("APK file is missing or empty")
        if (!isShizukuReady(context)) throw IOException("Shizuku is not running or permission is not granted")
        val shizukuClass = Class.forName("rikka.shizuku.Shizuku")
        val newProcess = shizukuClass.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        newProcess.isAccessible = true
        val cmd = arrayOf("pm", "install", "-r", "-S", apk.length().toString())
        val process = newProcess.invoke(null, cmd, null, null) as Process
        try {
            process.outputStream.use { out ->
                apk.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
                out.flush()
            }
            val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
            val err = process.errorStream.bufferedReader().use { it.readText() }.trim()
            val code = process.waitFor()
            if (code != 0) {
                throw IOException("Shizuku install failed (exit $code): ${err.ifBlank { output }}")
            }
        } finally {
            runCatching { process.destroy() }
        }
    }
}

/** Handles [PackageInstaller] session commit callbacks for system-installed extensions. */
class ExtensionInstallReceiver : BroadcastReceiver(), KoinComponent {
    private val extensions: ExtensionManager by inject()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ExtensionInstaller.ACTION_INSTALL_RESULT) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirm) }
                        .onFailure { Timber.w(it, "Could not launch extension install confirmation") }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        extensions.reload()
                    } finally {
                        pending.finish()
                    }
                }
            }
            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                Timber.w("PackageInstaller finished with status=%d: %s", status, message)
            }
        }
    }
}
