package app.yomu.feature.editor

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * R5: the WebView of the visual editor may only read files of the book's working copy. The handler is the policy that
 * decides, and it is pure, so the escape paths are checked without a WebView.
 */
class BookResourceHandlerTest {
    @TempDir
    lateinit var root: File

    private fun file(path: String, text: String = "x"): File =
        File(root, path).apply { parentFile?.mkdirs(); writeText(text) }

    @Test fun aChapterAndItsResourcesAreServedWithTheirTypes() {
        val chapter = file("text/ch1.xhtml", "<html/>")
        val image = file("images/cover.png")

        assertEquals(BookResource(chapter.canonicalFile, "application/xhtml+xml"), resolveBookResource(root, "text/ch1.xhtml"))
        assertEquals(BookResource(image.canonicalFile, "image/png"), resolveBookResource(root, "images/cover.png"))
        assertEquals("text/css", bookMime("styles/book.css"))
        assertEquals("font/woff2", bookMime("fonts/serif.woff2"))
    }

    @Test fun aPathOutsideTheWorkingCopyIsRefused() {
        val outside = File(root.parentFile, "secret.txt").apply { writeText("secret") }
        try {
            assertNull(resolveBookResource(root, "../secret.txt"))
            assertNull(resolveBookResource(root, "text/../../secret.txt"))
            // An absolute path must not replace the root either.
            assertNull(resolveBookResource(root, outside.absolutePath))
        } finally {
            outside.delete()
        }
    }

    @Test fun onlyBookTypesAreServed() {
        file("text/script.exe")
        file("text/archive.zip")
        assertNull(resolveBookResource(root, "text/script.exe"))
        assertNull(resolveBookResource(root, "text/archive.zip"))
        assertNull(resolveBookResource(root, "text/missing.xhtml"))
        assertNull(resolveBookResource(root, "text/"))
    }

    @Test fun thePageAddressIsTheBookOrigin() {
        assertEquals(
            "https://appassets.androidplatform.net/book/text/ch1.xhtml",
            BookResourceHandler.url("text/ch1.xhtml"),
        )
        // Spaces and other characters of a chapter name are encoded, not left as a path separator.
        assertEquals(
            "https://appassets.androidplatform.net/book/text/ch%201.xhtml",
            BookResourceHandler.url("text/ch 1.xhtml"),
        )
    }
}
