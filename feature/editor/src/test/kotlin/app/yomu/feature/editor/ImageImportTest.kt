package app.yomu.feature.editor

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.assertThrows
import java.io.File
import java.io.IOException

class ImageImportTest {
    @Test
    fun `pixel cap applies without integer overflow`() {
        assertTrue(ImageOps.validDimensions(6000, 4000))
        assertFalse(ImageOps.validDimensions(6001, 4000))
        assertFalse(ImageOps.validDimensions(Int.MAX_VALUE, Int.MAX_VALUE))
        assertFalse(ImageOps.validDimensions(-1, -1))
    }

    @Test
    fun `revoked access leaves no temporary image`(@TempDir cache: File) {
        assertThrows<SecurityException> { ImageOps.importImage(cache) { throw SecurityException() } }
        assertTrue(cache.list()!!.isEmpty())
        assertThrows<IOException> { ImageOps.importImage(cache) { throw IOException("offline") } }
        assertTrue(cache.list()!!.isEmpty())
    }
}
