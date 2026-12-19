package app.yomu.data.library

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StorageAccessTest {
    @Test
    fun revokedGrantAndDelayedSelectionDoNotBlockRetryOrOverwriteIt() = runBlocking {
        val resolver = mockk<ContentResolver>()
        val context = mockk<Context> { every { contentResolver } returns resolver }
        val denied = mockk<Uri>()
        val slow = mockk<Uri>()
        val retry = mockk<Uri>()
        val entered = CompletableDeferred<Thread>()
        every { resolver.takePersistableUriPermission(denied, any()) } throws SecurityException("revoked")
        every { resolver.takePersistableUriPermission(slow, any()) } answers {
            entered.complete(Thread.currentThread())
            Thread.sleep(2000)
        }
        every { resolver.takePersistableUriPermission(retry, any()) } returns Unit
        val error = runCatching { prepareStorageAccess(context, listOf(denied), directory = true) }.exceptionOrNull()
        assertTrue(error is SecurityException)
        var selected = ""
        val previous = launch {
            prepareStorageAccess(context, listOf(slow), directory = false)
            selected = "old"
        }
        assertNotSame(Thread.currentThread(), withTimeout(5000) { entered.await() })
        previous.cancel()
        prepareStorageAccess(context, listOf(retry), directory = false)
        selected = "new"
        previous.join()
        assertEquals("new", selected)
    }
}
