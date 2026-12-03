package app.yomu

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.work.Configuration
import androidx.work.WorkManager
import app.yomu.core.database.DownloadTaskEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.data.work.DownloadActionReceiver
import app.yomu.data.work.Notifications
import app.yomu.domain.model.DownloadStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** Buttons and taps of the download notifications: "Pause", "Resume", "Retry" act on the queue, a tap opens it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationActionsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        // Workers must not process the queue under the test.
        runCatching { WorkManager.initialize(context, Configuration.Builder().setExecutor { }.build()) }
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    private fun press(action: String) =
        DownloadActionReceiver().onReceive(context, Intent(context, DownloadActionReceiver::class.java).setAction(action))

    private suspend fun YomuDatabase.awaitStatus(ids: List<Long>, status: DownloadStatus) = withTimeout(10_000) {
        while (ids.any { downloads().get(it)?.status != status.name }) delay(20)
    }

    @Test
    fun buttonsActOnTheQueue() = runBlocking {
        val db = GlobalContext.get().get<YomuDatabase>()
        val now = System.currentTimeMillis()
        fun task(n: Int, status: DownloadStatus) = DownloadTaskEntity(
            kind = "BOOK", title = "Book $n", url = "https://example.org/$n.epub", headersJson = null, status = status.name,
            bytesDownloaded = 0, bytesTotal = 0, pagesDone = 0, pagesTotal = 0, error = null, chapterId = null, itemId = null,
            sourceId = null, destPath = null, mimeType = "application/epub+zip", createdAt = now + n, updatedAt = now + n, attempts = 0,
        )
        val waiting = listOf(db.downloads().insert(task(1, DownloadStatus.QUEUED)), db.downloads().insert(task(2, DownloadStatus.RUNNING)))
        val failed = db.downloads().insert(task(3, DownloadStatus.FAILED))

        val previous = DownloadActionReceiver.canControlDownloads
        try {
            val checked = kotlinx.coroutines.CompletableDeferred<Unit>()
            DownloadActionReceiver.canControlDownloads = { checked.complete(Unit); false }
            press(DownloadActionReceiver.ACTION_PAUSE)
            withTimeout(5_000) { checked.await() }
            assertEquals(DownloadStatus.QUEUED.name, db.downloads().get(waiting.first())?.status)

            DownloadActionReceiver.canControlDownloads = { true }
            press(DownloadActionReceiver.ACTION_PAUSE)
            db.awaitStatus(waiting, DownloadStatus.PAUSED)
            assertEquals(DownloadStatus.FAILED.name, db.downloads().get(failed)?.status)

            press(DownloadActionReceiver.ACTION_RETRY)
            db.awaitStatus(listOf(failed), DownloadStatus.QUEUED)
            assertEquals(DownloadStatus.PAUSED.name, db.downloads().get(waiting.first())?.status)

            press(DownloadActionReceiver.ACTION_RESUME)
            db.awaitStatus(waiting, DownloadStatus.QUEUED)

            // Anything else sent to the receiver is ignored.
            press("app.yomu.action.SOMETHING_ELSE")
            delay(200)
            db.awaitStatus(waiting + failed, DownloadStatus.QUEUED)
        } finally {
            DownloadActionReceiver.canControlDownloads = previous
        }
    }

    @Test
    fun postedDownloadNotificationIsRedactedWithoutLosingProgress() {
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        Notifications.createChannels(context)
        val id = Notifications.ID_DOWNLOAD
        try {
            manager.notify(
                id,
                Notifications.builder(context, Notifications.DOWNLOADS)
                    .setContentTitle("Private book").setContentText("Private chapter")
                    .setProgress(100, 40, false).setOngoing(true).build(),
            )
            Notifications.redactActive(context)

            val notice = manager.activeNotifications.single { it.id == id }.notification
            assertEquals(android.app.Notification.VISIBILITY_SECRET, notice.visibility)
            assertEquals(
                context.getString(app.yomu.data.R.string.notif_private_title),
                notice.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString(),
            )
            assertEquals(
                context.getString(app.yomu.data.R.string.notif_private_text),
                notice.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString(),
            )
            assertEquals(40, notice.extras.getInt(android.app.Notification.EXTRA_PROGRESS))
        } finally {
            manager.cancel(id)
        }
    }

    @Test
    fun foregroundNotificationHidesBookDetailsWhenExternalControlsAreUnavailable() {
        val previous = DownloadActionReceiver.canControlDownloads
        DownloadActionReceiver.canControlDownloads = { false }
        try {
            val notification = Notifications.foreground(
                context, 1, Notifications.DOWNLOADS, "Private book", 0.4f, "Private chapter",
            ).notification
            assertEquals(android.app.Notification.VISIBILITY_SECRET, notification.visibility)
            assertEquals(
                context.getString(app.yomu.data.R.string.notif_private_title),
                notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString(),
            )
            assertEquals(
                context.getString(app.yomu.data.R.string.notif_private_text),
                notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString(),
            )
        } finally {
            DownloadActionReceiver.canControlDownloads = previous
        }
    }

    @Test
    fun tapOpensTheQueue() = runBlocking {
        val koin = GlobalContext.get()
        val lock = AppLockController(koin.get())
        val main = MainViewModel(koin.get(), koin.get(), koin.get(), koin.get(), lock)
        main.handleIntent(Intent(Notifications.ACTION_OPEN_DOWNLOADS))
        assertNull(withTimeoutOrNull(100) { main.events.first() })
        lock.unlock()
        assertEquals(MainEvent.OpenDownloads, withTimeout(5_000) { main.events.first() })
    }

    @Test
    fun sharedFileIsImportedOnlyAfterUnlock() = runBlocking {
        val koin = GlobalContext.get()
        val db = koin.get<YomuDatabase>()
        val lock = AppLockController(koin.get())
        val main = MainViewModel(koin.get(), koin.get(), koin.get(), koin.get(), lock)
        val source = File.createTempFile("locked-share-", ".txt", context.cacheDir)
        try {
            source.writeText("A shared book for the lock regression.")
            val before = db.books().all().size
            main.handleIntent(Intent(Intent.ACTION_VIEW, Uri.fromFile(source)))
            assertNull(withTimeoutOrNull(300) { main.events.first() })
            assertEquals(before, db.books().all().size)

            lock.unlock()
            val received = async { main.events.first() }
            val event = withTimeout(10_000) {
                while (!received.isCompleted) {
                    shadowOf(Looper.getMainLooper()).idle()
                    delay(20)
                }
                received.await()
            } as MainEvent.OpenBook
            assertEquals(before + 1, db.books().all().size)
            assertEquals(event.bookId, db.books().all().last { it.id == event.bookId }.id)
        } finally {
            source.delete()
        }
    }

    @Test
    fun aSharedLinkOpensTheConnectionWizardInsteadOfGuessing() = runBlocking {
        val koin = GlobalContext.get()
        val lock = AppLockController(koin.get()).apply { unlock() }
        val main = MainViewModel(koin.get(), koin.get(), koin.get(), koin.get(), lock)
        main.handleIntent(
            Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "Example library\nhttps://example.org/feed.xml"),
        )
        assertEquals(MainEvent.AddSource("https://example.org/feed.xml"), withTimeout(5_000) { main.events.first() })
    }
}
