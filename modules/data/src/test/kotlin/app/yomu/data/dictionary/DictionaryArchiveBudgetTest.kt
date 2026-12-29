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
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.GZIPOutputStream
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

    @Test fun sanitizedFileNamesCannotOverwriteEarlierZipOrTarEntries() = runBlocking {
        val repo = repository()
        val entries = mapOf("bundle/a?.dsl" to dsl("First", "apple"), "bundle/a*.dsl" to dsl("Second", "orange"))
        val zip = archive(entries)
        val tar = File.createTempFile("dict-collision-", ".tar", context.cacheDir)
        try {
            TarArchiveOutputStream(tar.outputStream()).use { output ->
                entries.forEach { (name, bytes) ->
                    output.putArchiveEntry(TarArchiveEntry(name).apply { size = bytes.size.toLong() })
                    output.write(bytes)
                    output.closeArchiveEntry()
                }
            }
            for (file in listOf(zip, tar)) {
                val error = runCatching { repo.import(listOf(Uri.fromFile(file))) }.exceptionOrNull()
                assertTrue("expected a collision in ${file.extension}, got $error", error is AppError.CorruptedFile)
                assertTrue(repo.observeDictionaries().first().isEmpty())
            }
        } finally {
            zip.delete()
            tar.delete()
        }
    }

    @Test fun directoryEntriesAreCountedEvenWhenTheyHaveNoPayload() = runBlocking {
        val repo = repository(ImportLimits(maxEntries = 2))
        val file = archive(mapOf("a/" to byteArrayOf(), "b/" to byteArrayOf(), "a/dict.dsl" to dsl("One", "word")))
        try {
            val error = runCatching { repo.import(listOf(Uri.fromFile(file))) }.exceptionOrNull()
            assertTrue(error is AppError.ImportTooLarge)
            assertTrue(repo.observeDictionaries().first().isEmpty())
        } finally {
            file.delete()
        }
    }

    @Test fun zipDirectoryPayloadIsRefusedBeforeImport() = runBlocking {
        val repo = repository()
        val file = archive(mapOf("a/" to byteArrayOf(1), "a/dict.dsl" to dsl("One", "word")))
        try {
            val error = runCatching { repo.import(listOf(Uri.fromFile(file))) }.exceptionOrNull()
            assertTrue(error is AppError.CorruptedFile)
            assertTrue(repo.observeDictionaries().first().isEmpty())
        } finally {
            file.delete()
        }
    }

    @Test fun looseStarDictPartsAreImportedTogether() = runBlocking {
        val repo = repository()
        val dir = java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(), "loose-dict-").toFile()
        try {
            val uris = starDict(32).map { (name, bytes) -> Uri.fromFile(File(dir, name).apply { writeBytes(bytes) }) }
            assertEquals(1, repo.import(uris))
            assertEquals(1, repo.observeDictionaries().first().single().entryCount)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun nestedDictzipOutputCountsAgainstTheImportBudget() = runBlocking {
        val repo = repository(ImportLimits(maxTotalBytes = 512, maxEntryBytes = 512))
        val file = archive(starDict(4096))
        try {
            val error = runCatching { repo.import(listOf(Uri.fromFile(file))) }.exceptionOrNull()
            assertTrue("expected ImportTooLarge, got $error", error is AppError.ImportTooLarge)
            assertTrue(repo.observeDictionaries().first().isEmpty())
        } finally {
            file.delete()
        }
    }

    @Test fun nestedIndexOutputCountsAgainstTheSameBudget() = runBlocking {
        val repo = repository(ImportLimits(maxTotalBytes = 512, maxEntryBytes = 512))
        val parts = starDict(32).toMutableMap()
        val index = parts.remove("test.idx")!!
        parts["test.idx.gz"] = ByteArrayOutputStream().also { bytes ->
            GZIPOutputStream(bytes).use { it.write(index + ByteArray(4096)) }
        }.toByteArray()
        val file = archive(parts)
        try {
            val error = runCatching { repo.import(listOf(Uri.fromFile(file))) }.exceptionOrNull()
            assertTrue("expected ImportTooLarge, got $error", error is AppError.ImportTooLarge)
            assertTrue(repo.observeDictionaries().first().isEmpty())
        } finally {
            file.delete()
        }
    }

    @Test fun compressedDslJmdictAndWiktionaryUseTheBatchBudget() = runBlocking {
        val repo = repository(ImportLimits(maxTotalBytes = 512, maxEntryBytes = 512))
        val definition = "a".repeat(4096)
        val inputs = mapOf(
            "test.dsl.dz" to "#NAME \"DSL\"\nword\n\t$definition\n",
            "jmdict.xml.gz" to "<JMdict>\n<entry>\n<keb>word</keb>\n<gloss>$definition</gloss>\n</entry>\n</JMdict>\n",
            "test.jsonl.gz" to """{"word":"word","definition":"$definition"}""",
        )
        for ((name, content) in inputs) {
            val gzip = ByteArrayOutputStream().also { out ->
                GZIPOutputStream(out).use { it.write(content.toByteArray()) }
            }.toByteArray()
            val file = archive(mapOf(name to gzip))
            try {
                val result = repo.importReport(listOf(Uri.fromFile(file))).single()
                assertTrue("expected ImportTooLarge for $name, got $result", result is DictImportResult.Failed && result.error is AppError.ImportTooLarge)
                assertTrue(repo.observeDictionaries().first().isEmpty())
            } finally {
                file.delete()
            }
        }
    }

    @Test fun compressedWiktionaryAtTheExactBudgetIsReadOnce() = runBlocking {
        val json = "{\n  \"apple\": \"A fruit\"\n}\n".toByteArray()
        val gzip = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(json) }
        }.toByteArray()
        val repo = repository(ImportLimits(maxTotalBytes = gzip.size.toLong() + json.size))
        val file = archive(mapOf("test.json.gz" to gzip))
        try {
            assertEquals(listOf(DictImportResult.Imported("test", 1)), repo.importReport(listOf(Uri.fromFile(file))))
        } finally {
            file.delete()
        }
    }

    @Test fun aBrokenDictionaryDoesNotPreventImportingAnotherInTheSameArchive() = runBlocking {
        val repo = repository()
        val parts = starDict(32).toMutableMap()
        parts["test.idx"] = parts.getValue("test.idx").copyOf(6)
        parts["working.dsl"] = dsl("Working", "apple")
        val file = archive(parts)
        try {
            val results = repo.importReport(listOf(Uri.fromFile(file)))
            assertEquals(2, results.size)
            val failure = results.filterIsInstance<DictImportResult.Failed>().single()
            assertEquals("Test", failure.name)
            assertTrue(failure.error is AppError.CorruptedFile)
            assertEquals(DictImportResult.Imported("Working", 1), results.filterIsInstance<DictImportResult.Imported>().single())
            assertEquals(listOf("Working"), repo.observeDictionaries().first().map { it.name })
        } finally {
            file.delete()
        }
    }

    private fun starDict(size: Int): Map<String, ByteArray> {
        val index = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).use { entry ->
                entry.writeBytes("word")
                entry.writeByte(0)
                entry.writeInt(0)
                entry.writeInt(size)
            }
        }
        val payload = ByteArrayOutputStream().also { bytes ->
            GZIPOutputStream(bytes).use { it.write(ByteArray(size) { 'a'.code.toByte() }) }
        }
        return mapOf(
            "test.ifo" to "bookname=Test\nsametypesequence=m\n".toByteArray(),
            "test.idx" to index.toByteArray(),
            "test.dict.dz" to payload.toByteArray(),
        )
    }
}
