package app.yomu.data.translation

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import app.yomu.core.common.AppError
import kotlinx.coroutines.runBlocking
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
