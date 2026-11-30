package app.yomu.data.dictionary

import android.content.Context
import android.net.Uri
import app.yomu.core.common.AppError
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.importing.ImportLimits
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * R4: a dictionary archive is unpacked against a budget of bytes and entries, and two dictionaries that use the same
 * file names in different folders both survive. The budget counts bytes actually read, so a declared header size
 * cannot be used to bypass it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DictionaryArchiveBudgetTest {
    private val context get() = RuntimeEnvironment.getApplication() as Context
    private var db: YomuDatabase? = null

    @After fun close() {
        db?.close()
    }

    private fun repository(limits: ImportLimits = ImportLimits()): DictionaryRepository {
        val database = YomuDatabase.build(context, inMemory = true).also { db = it }
        return DictionaryRepository(
            context = context,
            db = database,
            settings = AppSettings(context),
            monitor = NetworkMonitor(context),
            client = { OkHttpClient() },
            importLimits = limits,
        )
    }

    private fun dsl(name: String, word: String): ByteArray = """
        #NAME "$name"
        #INDEX_LANGUAGE "English"
        #CONTENTS_LANGUAGE "Russian"

        $word
        	definition of $word
    """.trimIndent().toByteArray()

    private fun archive(entries: Map<String, ByteArray>): File {
        val file = File(context.cacheDir, "dict-budget-${System.nanoTime()}.zip")
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }

    @Test fun theSameFileNamesInDifferentFoldersAreBothImported() = runBlocking {
        val repo = repository()
        val file = archive(
            mapOf(
                "english/dict.dsl" to dsl("English one", "apple"),
                "russian/dict.dsl" to dsl("Russian one", "run"),
            ),
        )
        assertEquals(2, repo.import(listOf(Uri.fromFile(file))))
        assertEquals(2, repo.observeDictionaries().first().size)
    }

    @Test fun anEntryOverTheBudgetLeavesNoDictionary() = runBlocking {
        val repo = repository(ImportLimits(maxTotalBytes = 512, maxEntryBytes = 512, maxEntries = 10))
        val file = archive(mapOf("big.dsl" to ByteArray(4096) { 'x'.code.toByte() }))

        val error = runCatching { repo.import(listOf(Uri.fromFile(file))) }.exceptionOrNull()

        assertTrue("expected ImportTooLarge, got $error", error is AppError.ImportTooLarge)
        assertTrue(repo.observeDictionaries().first().isEmpty())
    }

    @Test fun anArchiveWithTooManyEntriesIsRefused() = runBlocking {
        val repo = repository(ImportLimits(maxEntries = 2))
        val file = archive((1..3).associate { "d$it/x.dsl" to dsl("Diction $it", "word$it") })

        val error = runCatching { repo.import(listOf(Uri.fromFile(file))) }.exceptionOrNull()

        assertTrue("expected ImportTooLarge, got $error", error is AppError.ImportTooLarge)
        assertEquals(AppError.ImportTooLarge.Kind.ENTRIES, (error as AppError.ImportTooLarge).kind)
        assertTrue(repo.observeDictionaries().first().isEmpty())
    }
}
