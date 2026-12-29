package app.yomu.core.common

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class BookFontsTest {
    @Test
    fun refreshEnumeratesOffCallerThreadAndExcludesStagedFiles(@TempDir root: File) = runBlocking {
        val caller = Thread.currentThread()
        val context = mockk<Context>()
        every { context.filesDir } answers {
            assertNotSame(caller, Thread.currentThread())
            root
        }
        val fonts = File(root, "fonts").apply { mkdirs() }
        File(fonts, ".font.part").createNewFile()
        for (count in listOf(0, 100, 500)) {
            repeat(count) { File(fonts, "$it.ttf").createNewFile() }
            val start = System.nanoTime()
            BookFonts.refresh(context)
            val elapsed = System.nanoTime() - start
            println("BookFonts files=$count refreshNs=$elapsed")
            assertEquals(count, BookFonts.list.value.size)
        }
        BookFonts.remove(context, "0.ttf")
        assertEquals(499, BookFonts.list.value.size)
    }
}
