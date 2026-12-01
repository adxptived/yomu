package app.yomu.data.translation

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import app.yomu.core.common.AppError
import com.google.android.gms.tasks.TaskCompletionSource
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OfflineModelDownloadTest {
    @Test
    fun cancellingTheWaiterKeepsTheSharedDownloadAlive() = runBlocking {
        val downloads = ModelDownloads()
        val pending = TaskCompletionSource<Void>()
        val shared = downloads.getOrStart("de", true) { pending.task }
        val waiter = launch(start = CoroutineStart.UNDISPATCHED) { shared.awaitTask() }

        waiter.cancelAndJoin()

        assertEquals(shared, downloads.getOrStart("de", true) { error("Started a duplicate download") })
        pending.setResult(null)
        assertTrue(shared.isSuccessful)
    }

    @Test
    fun matchingDownloadsShareTheSdkTaskUntilItFails() {
        val downloads = ModelDownloads()
        val first = TaskCompletionSource<Void>().task
        val wifi = TaskCompletionSource<Void>().task
        val retry = TaskCompletionSource<Void>()
        val failing = TaskCompletionSource<Void>()

        assertEquals(first, downloads.getOrStart("fr", false) { first })
        assertEquals(wifi, downloads.getOrStart("fr", true) { wifi })
        assertEquals(failing.task, downloads.getOrStart("de", true) { failing.task })
        assertEquals(failing.task, downloads.getOrStart("de", true) { error("Started a duplicate download") })
        failing.setException(IllegalStateException("Download failed"))
        assertEquals(retry.task, downloads.getOrStart("de", true) { retry.task })
    }

    @Test
    fun sdkResourceClosesOnlyAfterItsTaskCompletes() {
        val task = TaskCompletionSource<String>()
        var closes = 0

        task.task.closeOnCompletion { closes++ }
        assertEquals(0, closes)

        task.setResult("translated")
        assertEquals(1, closes)
    }

    @Test
    fun germanDownloadWithoutNetworkFailsImmediately() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(ConnectivityManager::class.java)
        shadowOf(manager).setActiveNetworkInfo(null)

        val error = runCatching { MlKitEngine(context).download("de", wifiOnly = true) }.exceptionOrNull()

        assertTrue("Expected a connection error, got $error", error is AppError.NoNetwork)
    }

    @Test
    fun wifiOnlyGermanDownloadExplainsWhyItCannotStartOnMobileData() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(capabilities).addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
        shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, capabilities)

        val error = runCatching { MlKitEngine(context).download("de", wifiOnly = true) }.exceptionOrNull()

        assertTrue("Expected a Wi-Fi requirement, got $error", error is ModelDownloadWifiRequired)
    }
}
