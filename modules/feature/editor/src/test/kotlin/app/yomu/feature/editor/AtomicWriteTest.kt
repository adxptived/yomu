package app.yomu.feature.editor

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import kotlinx.coroutines.runBlocking
import java.io.IOException
import org.junit.jupiter.api.io.TempDir
import java.io.File

class AtomicWriteTest {
    @Test fun replacesContentWithoutLeavingTempFile(@TempDir dir: File) {
        val f = File(dir, "a/draft.json")
        writeTextAtomic(f, "one")
        writeTextAtomic(f, "two")
        assertEquals("two", f.readText())
        assertFalse(File(f.parentFile, "draft.json.tmp").exists())
    }
    @Test fun failedLibraryCommitRestoresTheOriginalBytes(@TempDir dir: File) = runBlocking {
        val original = File(dir, "book.epub").apply { writeText("original bytes") }
        val staged = File(dir, "staged.epub").apply { writeText("edited bytes") }
        val swap = File(dir, "book.epub.new")
        val error = runCatching {
            replaceBookAtomically(staged, original, swap) {
                assertEquals("edited bytes", original.readText())
                throw IOException("library unavailable")
            }
        }.exceptionOrNull()
        assertEquals("library unavailable", error?.message)
        assertEquals("original bytes", original.readText())
        assertEquals(listOf("book.epub", "staged.epub"), dir.list()!!.sorted())
    }
}
