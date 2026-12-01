package app.yomu.data.work

import app.yomu.data.backup.SyncHttpException
import app.yomu.data.backup.SyncProblemInfo
import app.yomu.data.backup.asStored
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * A stopped sync names what went wrong with a localized sentence: the notification and the conflicts screen never
 * repeat a message of an exception, so an address, a token or a private path cannot reach them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncFailureReportTest {
    private val context = RuntimeEnvironment.getApplication()
    private val secretAddress = "https://reader:hunter2@dav.example.org/yomu?token=supersecret"

    @Test
    fun failuresAreClassifiedWithoutTheirMessage() {
        val cases = mapOf(
            SyncHttpException(401, "GET $secretAddress failed") to SyncFailureInfo(SyncFailure.AUTH, 401),
            SyncHttpException(403, "GET $secretAddress failed") to SyncFailureInfo(SyncFailure.AUTH, 403),
            SyncHttpException(507, "PUT $secretAddress failed") to SyncFailureInfo(SyncFailure.SPACE, 507),
            SyncHttpException(503, "PUT $secretAddress failed") to SyncFailureInfo(SyncFailure.SERVER, 503),
            SecurityException("Denied: $secretAddress") to SyncFailureInfo(SyncFailure.PERMISSION),
            UnknownHostException("dav.example.org") to SyncFailureInfo(SyncFailure.NETWORK),
            SocketTimeoutException("read timed out") to SyncFailureInfo(SyncFailure.NETWORK),
            IllegalStateException("boom") to SyncFailureInfo(SyncFailure.UNKNOWN),
        )
        for ((error, expected) in cases) assertEquals(error.toString(), expected, syncFailureOf(error))
    }

    @Test
    fun everyReasonHasItsOwnExplanation() {
        val texts = SyncFailure.entries.map { syncFailureText(context, SyncFailureInfo(it, 503)) }
        assertTrue(texts.all { it.isNotBlank() })
        assertEquals("each reason is explained separately", texts.size, texts.toSet().size)
    }

    @Test
    fun theServerExplanationNamesOnlyTheStatus() {
        val auth = syncFailureText(context, SyncFailureInfo(SyncFailure.AUTH))
        val space = syncFailureText(context, SyncFailureInfo(SyncFailure.SERVER, 507))
        for (text in listOf(auth, space)) {
            assertFalse(text, text.contains("hunter2"))
            assertFalse(text, text.contains("supersecret"))
            assertFalse(text, text.contains("token="))
            assertFalse(text, text.contains("https://"))
        }
        assertTrue("the status stays useful", space.contains("507"))
    }

    @Test
    fun aRecordedProblemIsStoredWithoutCredentials() {
        val stored = SyncProblemInfo(
            id = "error",
            kind = "error",
            subject = "",
            detail = "GET $secretAddress failed",
            at = 1,
        ).asStored()

        assertFalse(stored.detail.contains("hunter2"))
        assertFalse(stored.detail.contains("supersecret"))
        assertTrue(stored.detail.contains("https://[redacted]@dav.example.org/yomu"))
    }
}
