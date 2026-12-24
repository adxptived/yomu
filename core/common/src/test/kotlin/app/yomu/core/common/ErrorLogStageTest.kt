package app.yomu.core.common

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Q04: a report names a typed stage and still masks a secret before it reaches the file. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ErrorLogStageTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun startupDefersRetentionUntilTheBackgroundCrashCheck() {
        val dir = java.io.File(context.filesDir, "logs").apply { mkdirs() }
        try {
            repeat(51) { index ->
                dir.resolve("error-test-$index.txt").apply {
                    writeText("old")
                    setLastModified(1000L * (index + 1))
                }
            }
            dir.resolve("crash-test.txt").writeText("Yomu test / crash")
            ErrorLog.install(context, "test")
            assertEquals(52, ErrorLog.entries().size)
            assertEquals("Yomu test / crash", ErrorLog.lastCrash("test")?.text)
            assertEquals(50, ErrorLog.entries().size)
            assertFalse(dir.resolve("error-test-0.txt").exists())
        } finally {
            ErrorLog.clear()
        }
    }

    @Test
    fun aReportNamesItsStageAndMasksSecrets() {
        ErrorLog.install(context, "test")
        ErrorLog.clear()
        ErrorLog.handled(DiagStage.DOWNLOAD, IllegalStateException("GET https://example.org?token=abcdef123456 failed"))
        val text = ErrorLog.entries().maxByOrNull { it.name }!!.readText()
        assertTrue(text.contains("Stage: DOWNLOAD"))
        assertTrue(text.contains("Stage:"))
        assertFalse("a token must not reach the journal", text.contains("abcdef123456"))
        assertTrue(text.contains("[redacted]"))
    }

    @Test
    fun aScreenRouteSelectsTheStage() {
        ErrorLog.install(context, "test")
        ErrorLog.clear()
        ErrorLog.screen("ReaderRoute")
        ErrorLog.handled(IllegalStateException("reader boom"))
        ErrorLog.screen("LibraryRoute")
        ErrorLog.handled(IllegalStateException("library boom"))
        val texts = ErrorLog.entries().map { it.readText() }
        assertTrue(texts.any { it.contains("Stage: READER") && it.contains("reader boom") })
        assertTrue(texts.any { it.contains("Stage: LIBRARY") && it.contains("library boom") })
    }
}
