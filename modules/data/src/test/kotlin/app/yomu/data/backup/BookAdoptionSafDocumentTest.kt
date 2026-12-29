package app.yomu.data.backup

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.io.IOException

/**
 * R2: a book whose document belongs to the user (a SAF `content:` URI) is never opened for writing. The other
 * device's version becomes a private copy and the row is switched to it; the user's document keeps its bytes even
 * when the app is killed at any point of the install.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BookAdoptionSafDocumentTest : BookAdoptionTestBase() {
    private val providerAuthority = "app.yomu.booktest"
    private lateinit var document: File
    private var writes = 0
    private var readRevoked = false

    private val provider = object : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
        override fun getType(uri: Uri): String = "application/octet-stream"
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            if (mode.contains('w')) {
                writes++
                return ParcelFileDescriptor.open(document, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE or ParcelFileDescriptor.MODE_CREATE)
            }
            if (readRevoked) throw SecurityException("The picker grant was revoked")
            return ParcelFileDescriptor.open(document, ParcelFileDescriptor.MODE_READ_ONLY)
        }
    }

    @Before fun registerDocument() {
        val app = RuntimeEnvironment.getApplication()
        document = File(app.cacheDir, "user-book.txt").apply { writeBytes("original content".toByteArray()) }
        writes = 0
        provider.attachInfo(app, ProviderInfo().apply { authority = providerAuthority; exported = true })
        ShadowContentResolver.registerProviderInternal(providerAuthority, provider)
    }

    @After fun removeDocument() {
        document.delete()
    }

    @Test fun theUserDocumentIsNotRewritten() = runBlocking {
        val a = Device("a"); val b = Device("b"); val server = FakeBackend()
        val bookId = a.add("example.txt", "original content".toByteArray())
        a.sync(server); b.sync(server)
        val bId = b.db.books().all().single().id
        // B imported a private copy, then the user linked their own document (the file picker schema).
        b.db.books().update(b.db.books().get(bId)!!.copy(uri = "content://$providerAuthority/book.txt"))
        assertEquals("original content", document.readText())

        bookFile(a.db.books().get(bookId)!!.uri).writeBytes("version adopted by A".toByteArray())
        BookAdoption(a.context, a.db, a.settings, server, server.id).adopt(bookId)

        b.sync(server)

        val row = b.db.books().get(bId)!!
        assertEquals("the user's document must not be opened for writing", 0, writes)
        assertEquals("original content", document.readText())
        assertEquals(a.db.books().get(bookId)!!.fileHash, row.fileHash)
        val active = Uri.parse(row.uri)
        assertEquals("file", active.scheme)
        assertEquals("version adopted by A", File(active.path!!).readText())
    }

    @Test fun shortRemoteCopyKeepsRevokedDocumentAndCanBeRetried() = runBlocking {
        val a = Device("a")
        val b = Device("b")
        val server = FakeBackend()
        val aId = a.add("example.txt", "original content".toByteArray())
        a.sync(server)
        b.sync(server)

        val linked = b.db.books().all().single().copy(uri = "content://$providerAuthority/book.txt")
        b.db.books().update(linked)
        val installedCopies = File(b.context.filesDir, "synced-books")
        val copiesBefore = installedCopies.list().orEmpty().toSet()
        readRevoked = true
        bookFile(a.db.books().get(aId)!!.uri).writeText("version adopted by A")
        BookAdoption(a.context, a.db, a.settings, server, server.id).adopt(aId)
        val replacement = BookFileSync.decodeIndex(server.readBookIndex()?.bytes).books.single()
        val bytes = server.blobs.getValue(replacement.sha256)
        server.blobs[replacement.sha256] = bytes.copyOf(bytes.size - 1)

        val first = BookAdoption(b.context, b.db, b.settings, server, server.id)
        assertTrue(runCatching { first.follow(linked.id, forced = false) }.exceptionOrNull() is IOException)
        assertEquals(linked, b.db.books().get(linked.id))
        assertEquals("original content", document.readText())
        assertEquals(copiesBefore, installedCopies.list().orEmpty().toSet())

        server.blobs[replacement.sha256] = bytes
        val reopened = BookAdoption(b.context, b.db, b.settings, server, server.id)
        assertTrue(reopened.follow(linked.id, forced = false))
        val installed = b.db.books().get(linked.id)!!
        assertEquals(replacement.bookHash, installed.fileHash)
        assertEquals("version adopted by A", bookFile(installed.uri).readText())
        assertEquals("original content", document.readText())
        assertEquals(0, writes)
        assertNull(BookAdoption.loadJournal(b.context))
    }
}
