package app.yomu.data.work

import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import app.yomu.data.backup.SyncManager
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncWorkerTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val sync = mockk<SyncManager>()

    @Before
    fun setup() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        startKoin { modules(module { single { sync } }) }
    }

    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
        stopKoin()
    }

    @Test
    fun stoppingRunningSyncCancelsItWithoutReportingAProblem() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        coEvery { sync.isConfigured() } returns true
        coEvery { sync.syncNow() } coAnswers {
            started.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                stopped.complete(Unit)
            }
        }
        val manager = WorkManager.getInstance(context)
        val workName = "${SyncWorker.NAME}_now"
        SyncWorker.runNow(context).result.get(10, TimeUnit.SECONDS)
        withTimeout(10_000) { started.await() }
        val work = manager.getWorkInfosForUniqueWork(workName).get(10, TimeUnit.SECONDS).single()
        assertEquals(WorkInfo.State.RUNNING, work.state)

        manager.cancelWorkById(work.id).result.get(10, TimeUnit.SECONDS)
        withTimeout(10_000) { stopped.await() }

        assertEquals(WorkInfo.State.CANCELLED, manager.getWorkInfoById(work.id).get(10, TimeUnit.SECONDS)?.state)
        val log = NotificationLog.get(context)
        log.flush()
        assertTrue(log.entries.value.none { it.kind == NotifyKind.SYNC.name })
    }
}
