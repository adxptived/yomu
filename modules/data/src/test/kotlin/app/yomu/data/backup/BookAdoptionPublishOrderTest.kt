package app.yomu.data.backup

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/**
 * R2: a replacement marker is the commit point for the other devices, so it must appear only after the new bytes
 * are on the target. A failed upload leaves the index, the shared metadata and the book row as they were; the same
 * journal then resumes the adoption instead of starting over.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BookAdoptionPublishOrderTest : BookAdoptionTestBase() {
    @Test fun aFailedUploadPublishesNothing() = runBlocking {
        val a = Device("a"); val server = FakeBackend()
        val bookId = a.add("example.txt", "original content".toByteArray())
        a.sync(server)
        val old = a.db.books().get(bookId)!!.fileHash!!
        val file = bookFile(a.db.books().get(bookId)!!.uri)
        file.writeBytes("changed content".toByteArray())
        val new = file.inputStream().use { BookFileSync.digest(it) }

        server.failUpload = new.sha256
        try {
            BookAdoption(a.context, a.db, a.settings, server, server.id).adopt(bookId)
            fail("the upload must fail")
        } catch (_: IOException) {
            // expected: the version cannot be published
        }

        val index = BookFileSync.decodeIndex(server.readBookIndex()?.bytes)
        assertNull("the index must not point at a version that is not on the target", index.replaced[old])
        assertTrue(index.books.any { it.bookHash == old })
        assertEquals(old, a.db.books().get(bookId)!!.fileHash)

        // The journal is the retry: with the target reachable the same adoption finishes.
        server.failUpload = null
        BookAdoption(a.context, a.db, a.settings, server, server.id).adopt(bookId)
        val resumed = BookFileSync.decodeIndex(server.readBookIndex()?.bytes)
        assertEquals(a.db.books().get(bookId)!!.fileHash, resumed.replaced[old])
        assertNotNull(server.blobs[new.sha256])
        assertNull(BookAdoption.loadJournal(a.context))
    }
}
