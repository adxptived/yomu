package app.yomu.data.importing

import app.yomu.core.common.AppError
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class ImportLimitsTest {
    @Test
    fun readBoundedReturnsInputWhenWithinLimit() {
        val bytes = "safe input".toByteArray()
        assertArrayEquals(bytes, ByteArrayInputStream(bytes).readBounded(bytes.size.toLong()))
    }

    @Test
    fun readBoundedRejectsExpansionBeforeAllocatingUnboundedOutput() {
        val error = try {
            ByteArrayInputStream(ByteArray(17)).readBounded(16)
            null
        } catch (e: AppError.ImportTooLarge) {
            e
        }
        assertEquals(AppError.ImportTooLarge.Kind.BYTES, error?.kind)
        assertEquals(16L, error?.limit)
    }
}
