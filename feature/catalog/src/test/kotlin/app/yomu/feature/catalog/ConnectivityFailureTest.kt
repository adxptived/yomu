package app.yomu.feature.catalog

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ConnectivityFailureTest {
    @Test fun onlyOfflineFailuresShareRetry() {
        assertTrue(UnknownHostException().isConnectivityFailure())
        assertTrue(ConnectException().isConnectivityFailure())
        assertTrue(SocketTimeoutException().isConnectivityFailure())
        assertFalse(IllegalArgumentException("invalid source").isConnectivityFailure())
        assertFalse(SecurityException("login").isConnectivityFailure())
        assertFalse(null.isConnectivityFailure())
    }
}
