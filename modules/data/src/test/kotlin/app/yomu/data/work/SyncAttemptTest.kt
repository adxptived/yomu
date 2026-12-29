package app.yomu.data.work

import androidx.work.ListenableWorker.Result
import app.yomu.data.backup.SyncHttpException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.IOException

class SyncAttemptTest {
    @Test
    fun webDavErrorsRetryOnlyWhenTheyCanRecoverWithoutUserAction() = runBlocking {
        for (status in listOf(401, 403, 404, 408, 429, 503, 507)) {
            var reported = 0
            val result = runSyncAttempt(0, { throw SyncHttpException(status, "HTTP $status") }) { reported++ }
            val retryable = status in listOf(408, 429, 503)
            assertEquals(if (retryable) Result.retry() else Result.failure(), result)
            assertEquals(if (retryable) 0 else 1, reported)
        }
    }

    @Test
    fun backgroundStepPropagatesCancellation() = runBlocking {
        val cancellation = CancellationException("Stopped")
        val error = runCatching {
            runWorkerStep { throw cancellation }
        }.exceptionOrNull()

        assertSame(cancellation, error)
    }

    @Test
    fun backgroundStepReturnsOrdinaryFailureForCallerToHandle() = runBlocking {
        val failure = IOException("Connection lost")

        assertSame(failure, runWorkerStep { throw failure }.exceptionOrNull())
    }

    @Test
    fun cancellationAtFinalAttemptSkipsFailureReporting() = runBlocking {
        val cancellation = CancellationException("Stopped")
        val error = runCatching {
            runSyncAttempt(3, { throw cancellation }, { error("Reported cancellation") })
        }.exceptionOrNull()

        assertSame(cancellation, error)
    }

    @Test
    fun retryableFailureReportsOnlyWhenAttemptsRunOut() = runBlocking {
        val failure = IOException("Connection lost")
        val sync: suspend () -> Unit = { throw failure }
        var reported = 0

        assertEquals(Result.retry(), runSyncAttempt(2, sync) { reported++ })
        assertEquals(0, reported)
        assertEquals(Result.failure(), runSyncAttempt(3, sync) { reported++ })
        assertEquals(1, reported)
    }

    @Test
    fun revokedPermissionFailsWithoutRetry() = runBlocking {
        var reported = 0

        val result = runSyncAttempt(0, { throw SecurityException("Permission revoked") }) { reported++ }

        assertEquals(Result.failure(), result)
        assertEquals(1, reported)
    }

    @Test
    fun theLastAttemptReportsTheReasonAndTheStatus() = runBlocking {
        val reported = mutableListOf<SyncFailureInfo>()

        val result = runSyncAttempt(3, { throw SyncHttpException(401, "GET https://reader:hunter2@dav.example.org/yomu failed") }) {
            reported += it
        }

        assertEquals(Result.failure(), result)
        assertEquals(listOf(SyncFailureInfo(SyncFailure.AUTH, 401)), reported)
    }
}
