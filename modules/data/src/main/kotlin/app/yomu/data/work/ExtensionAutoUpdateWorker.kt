package app.yomu.data.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.yomu.core.datastore.AppSettings
import app.yomu.data.source.ExtensionManager
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * Periodically refreshes extension stores and silently updates trusted private extensions in the background.
 */
class ExtensionAutoUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val settings: AppSettings by inject()
    private val extensions: ExtensionManager by inject()

    override suspend fun doWork(): Result {
        if (!settings.autoUpdateExtensions.get()) return Result.success()
        return try {
            extensions.refreshStores()
            val pending = extensions.updates.value.filter { it.installed.isPrivate }
            if (pending.isEmpty()) return Result.success()
            val report = extensions.updateAll(pending)
            Timber.i("ExtensionAutoUpdateWorker: updated=%d failed=%d", report.updated.size, report.failed.size)
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "ExtensionAutoUpdateWorker failed")
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val NAME = "yomu_extension_auto_update"

        fun schedule(context: Context, enabled: Boolean, wifiOnly: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<ExtensionAutoUpdateWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
