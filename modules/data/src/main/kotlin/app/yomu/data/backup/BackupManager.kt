package app.yomu.data.backup

import app.yomu.data.importing.publishFile
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.DocumentsContract
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import androidx.room.withTransaction
import app.yomu.data.audio.AudiobookStore
import app.yomu.data.importing.readBounded
import app.yomu.domain.model.AudiobookManifest
import app.yomu.core.common.AppError
import app.yomu.core.common.Files
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.source.SourceManager
import app.yomu.domain.backup.KotatsuBackupReport
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class RestoreResult(
    val tables: Int,
    val rows: Int,
    val files: Int,
    val skipped: Int = 0,
    /** Null when settings were absent from the backup or excluded from the restore. */
    val settingsApplied: Boolean?,
    val syncReset: Boolean,
    internal val pendingSettings: PendingRestoreSettings? = null,
) {
    val canRetry: Boolean get() = !syncReset || pendingSettings != null
}

class PendingRestoreSettings internal constructor(internal val values: JsonObject)

/** What a restore may take. Merge keeps the library and adds what is missing; replace clears the selected categories. */
enum class BackupCategory { BOOKS, ANNOTATIONS, WORDS, CATALOG, SESSIONS, SETTINGS, FILES, GLOSSARY }

data class BackupOptions(
    val merge: Boolean = true,
    val categories: Set<BackupCategory> = BackupCategory.entries.toSet(),
) {
    val replace: Boolean get() = !merge
}

/**
 * What a backup file contains, read from its manifest before anything is written: the date, the counts of the records
 * that matter for a choice, and whether book files travel with it. Shown in the restore dialog instead of a blind
 * confirmation.
 */
data class BackupPreview(
    val createdAt: Long = 0,
    val version: Int = 0,
    val books: Int = 0,
    val highlights: Int = 0,
    val notes: Int = 0,
    val bookmarks: Int = 0,
    val words: Int = 0,
    /** Book and cover files inside the archive. */
    val files: Int = 0,
    /** Confirmed book/audio files inside the archive (excluding covers and auxiliary files). */
    val bookFiles: Int = 0,
    /** Cover images inside the archive. */
    val coverFiles: Int = 0,
    /** Uncompressed size of those files. */
    val bytes: Long = 0,
    val hasSettings: Boolean = false,
    /** Rows per category, from the manifest or derived from the tables of an older archive. */
    val categories: Map<BackupCategory, Int> = emptyMap(),
    /** Sources the archive names (the restore keeps them even when the extension is not installed yet). */
    val sources: Int = 0,
    /** SHA-256 of the archive bytes, so a restore can refuse a file that changed after this preview. */
    val fingerprint: String? = null,
)

/**
 * Backup = zip with backup.json (settings + database tables as JSON rows) and optionally the copied book files and covers.
 * Large derived tables (dictionary entries, caches) are not included; dictionaries must be imported again.
 */
class BackupManager(
    private val context: Context,
    private val db: YomuDatabase,
    private val settings: AppSettings,
    private val publication: Mutex = Mutex(),
    private val sources: (() -> SourceManager)? = null,
) {
    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    private val kotatsu = KotatsuBackupCodec()
    private val autoBackupMutex = Mutex()

    /** Reads a Kotatsu .bk.zip through the same bounded import entry point used by backup UI. */
    suspend fun importKotatsu(input: InputStream): app.yomu.domain.backup.KotatsuBackupFile = withContext(Dispatchers.IO) {
        kotatsu.read(input)
    }

    /** Writes only compatible library state; credentials and application settings are never exported. */
    suspend fun exportKotatsu(file: app.yomu.domain.backup.KotatsuBackupFile, output: OutputStream) = withContext(Dispatchers.IO) {
        kotatsu.write(file, output)
    }

    /** Reads a Kotatsu `.bk.zip` and applies library entries, progress, shelves and tracker links to Yomu DAOs. */
    suspend fun importKotatsuAndApply(input: InputStream): KotatsuBackupReport = withContext(Dispatchers.IO) {
        publication.withLock {
            val manager = sources?.invoke()
            KotatsuImporter(
                db = db,
                resolveSource = ::resolveKotatsuSource,
                contentOf = { id -> manager?.get(id)?.content },
            ).import(input)
        }
    }

    /** Exports Yomu's online library state into a Kotatsu `.bk.zip` (settings & secrets are omitted). */
    suspend fun exportKotatsuLibrary(output: OutputStream): KotatsuExportResult = withContext(Dispatchers.IO) {
        val manager = sources?.invoke()
        KotatsuExporter(
            db = db,
            sourceNameOf = { id -> manager?.get(id)?.name },
        ).export(output)
    }

    private fun resolveKotatsuSource(sourceName: String, url: String): Long? {
        val manager = sources?.invoke() ?: return null
        return resolveKotatsuSourceId(manager, sourceName, url)
    }

    class FilesLimitExceeded : IOException("Backup file limit exceeded")

    suspend fun create(out: OutputStream, includeFiles: Boolean) = create(out, includeFiles, MAX_TOTAL_FILES_BYTES)

    internal suspend fun create(out: OutputStream, includeFiles: Boolean, maxFileBytes: Long) = withContext(Dispatchers.IO) {
        val folders = if (includeFiles) {
            listOf("books", "synced-books", "covers", "downloads/books", "fonts", "audiobooks")
        } else listOf("covers")
        val files = mutableListOf<Pair<File, Long>>()
        var remaining = maxFileBytes
        var bookFileCount = 0
        for (folder in folders) {
            for (file in File(context.filesDir, folder).walkTopDown().onFail { _, error -> throw error }) {
                ensureActive()
                if (!file.isFile || file.name.endsWith(".part") || file.name.endsWith(".part.meta")) continue
                if (files.size >= MAX_FILE_ENTRIES) throw FilesLimitExceeded()
                val size = file.length()
                if (size > remaining) throw FilesLimitExceeded()
                files += file to size
                remaining -= size
                val rel = file.relativeTo(context.filesDir).invariantSeparatorsPath
                if (BOOK_FILE_PREFIXES.any { rel.startsWith(it) }) bookFileCount++
            }
        }
        val settingsJson = settings.exportJson()
        val precomputedDigests = precomputeBookDigests()
        ZipOutputStream(BufferedOutputStream(out, STREAM_BUFFER_BYTES)).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            zip.putNextEntry(ZipEntry("backup.json"))
            val bounded = BoundedNonClosingOutputStream(zip, MAX_METADATA_BYTES)
            val osw = OutputStreamWriter(bounded, Charsets.UTF_8)
            val bufferedWriter = BufferedWriter(osw, STREAM_BUFFER_BYTES)
            val writer = JsonWriter(bufferedWriter)
            writer.beginObject()
            writer.name("format").value(FORMAT)
            writer.name("version").value(VERSION.toLong())
            writer.name("createdAt").value(System.currentTimeMillis())
            writer.name("filesDir").value(context.filesDir.absolutePath)
            writer.name("settings")
            writeJsonElement(writer, settingsJson)
            val tableCounts = HashMap<String, Int>(TABLES.size)
            db.withTransaction {
                val sqlDb = db.openHelper.readableDatabase
                val folderIds = HashSet<String>()
                writer.name("tables")
                writer.beginObject()
                TABLES.forEach { t ->
                    ensureActive()
                    writer.name(t)
                    writer.beginArray()
                    var count = 0
                    sqlDb.query("SELECT * FROM `$t`").use { c ->
                        val columns = Array(c.columnCount) { c.getColumnName(it) }
                        val sanitizeOpds = t == "sources"
                        val kindIdx = if (sanitizeOpds) c.getColumnIndex("kind") else -1
                        val configIdx = if (sanitizeOpds) c.getColumnIndex("configJson") else -1
                        val isBooks = t == "books"
                        val formatIdx = if (isBooks) c.getColumnIndex("format") else -1
                        val fileHashIdx = if (isBooks) c.getColumnIndex("fileHash") else -1
                        val uriIdx = if (isBooks) c.getColumnIndex("uri") else -1
                        val hasBookDigestColumn = isBooks && BOOK_DIGEST in columns
                        while (c.moveToNext()) {
                            if ((count and 0xFF) == 0) ensureActive()
                            var extraName: String? = null
                            var extraValue: String? = null
                            if (isBooks) {
                                val format = c.stringOrNull(formatIdx)
                                val fileHash = c.stringOrNull(fileHashIdx)
                                if (format == "FOLDER" && fileHash != null) folderIds += fileHash
                                if (!hasBookDigestColumn && !hasStableBookIdentity(format, fileHash)) {
                                    val uri = c.stringOrNull(uriIdx)
                                    val digest = if (!uri.isNullOrBlank()) precomputedDigests[uri] ?: bookDigest(uri) else null
                                    if (digest != null) {
                                        extraName = BOOK_DIGEST
                                        extraValue = digest
                                    }
                                }
                            }
                            writeCursorRow(
                                writer = writer,
                                c = c,
                                columns = columns,
                                sanitizeOpds = sanitizeOpds,
                                kindIdx = kindIdx,
                                configIdx = configIdx,
                                extraFieldName = extraName,
                                extraFieldValue = extraValue,
                            )
                            count++
                        }
                    }
                    writer.endArray()
                    tableCounts[t] = count
                }
                writer.endObject()
                writer.name("folderPositionRevisions")
                writer.beginArray()
                db.folderSyncBases().forTarget(FolderRevisionCommit.LOCAL).forEach { base ->
                    // An unknown/corrupt base must not be invented or silently trusted after restore.
                    val entry = runCatching { FolderManifestCodec.decode(base.revisionJson.toByteArray()).folders.single() }.getOrNull()
                    if (entry != null && entry.id == base.folderId && entry.id in folderIds) {
                        writer.value(base.revisionJson)
                    }
                }
                writer.endArray()
            }
            // A manifest of categories, so a restore can show what each one holds and take only the chosen ones.
            writer.name("categories")
            writer.beginObject()
            BackupCategory.entries.forEach { category ->
                val count = when (category) {
                    BackupCategory.SETTINGS -> 1
                    BackupCategory.FILES -> bookFileCount
                    else -> TABLES.filter { categoryOf(it) == category }.sumOf { tableCounts[it] ?: 0 }
                }
                writer.name(category.name).value(count.toLong())
            }
            writer.endObject()
            writer.endObject()
            writer.flush()
            bufferedWriter.flush()
            osw.flush()
            zip.closeEntry()
            val buffer = ByteArray(Files.BUFFER)
            for ((file, size) in files) {
                zip.putNextEntry(ZipEntry("files/" + file.relativeTo(context.filesDir).invariantSeparatorsPath))
                file.inputStream().use { input ->
                    var left = size
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        if (n > left) throw IOException("File grew during backup")
                        zip.write(buffer, 0, n)
                        left -= n
                    }
                    if (left != 0L) throw IOException("File shrank during backup")
                }
                zip.closeEntry()
            }
        }
    }

    private suspend fun precomputeBookDigests(): Map<String, String> {
        val uris = ArrayList<String>()
        db.openHelper.readableDatabase.query("SELECT DISTINCT uri, format, fileHash FROM `books`").use { c ->
            while (c.moveToNext()) {
                val uri = c.stringOrNull(0)
                val format = c.stringOrNull(1)
                val fileHash = c.stringOrNull(2)
                if (!uri.isNullOrBlank() && !hasStableBookIdentity(format, fileHash)) {
                    uris += uri
                }
            }
        }
        val digests = HashMap<String, String>(uris.size)
        for (uri in uris) {
            currentCoroutineContext().ensureActive()
            bookDigest(uri)?.let { digests[uri] = it }
        }
        return digests
    }

    private fun Cursor.stringOrNull(index: Int): String? =
        if (index >= 0 && getType(index) == Cursor.FIELD_TYPE_STRING) getString(index) else null

    private fun Cursor.valueAsText(index: Int): String? = when (getType(index)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> getLong(index).toString()
        Cursor.FIELD_TYPE_FLOAT -> getDouble(index).toString()
        Cursor.FIELD_TYPE_STRING -> getString(index)
        else -> null
    }

    private fun hasStableBookIdentity(format: String?, fileHash: String?): Boolean =
        (format == "FOLDER" && fileHash != null && FolderManifestCodec.validId(fileHash)) ||
            isAudioCollection(fileHash)

    private fun writeCursorRow(
        writer: JsonWriter,
        c: Cursor,
        columns: Array<String>,
        sanitizeOpds: Boolean,
        kindIdx: Int,
        configIdx: Int,
        extraFieldName: String? = null,
        extraFieldValue: String? = null,
    ) {
        val isOpds = sanitizeOpds && c.stringOrNull(kindIdx) == "opds"
        writer.beginObject()
        for (i in columns.indices) {
            writer.name(columns[i])
            if (isOpds && i == configIdx) {
                val raw = c.stringOrNull(i)
                val sanitized = sanitizeOpdsConfigJson(raw)
                if (sanitized != null) writer.value(sanitized) else writer.nullValue()
                continue
            }
            when (c.getType(i)) {
                Cursor.FIELD_TYPE_NULL -> writer.nullValue()
                Cursor.FIELD_TYPE_INTEGER -> writer.value(c.getLong(i))
                Cursor.FIELD_TYPE_FLOAT -> {
                    val d = c.getDouble(i)
                    if (d.isFinite()) writer.value(d) else writer.nullValue()
                }
                Cursor.FIELD_TYPE_STRING -> writer.value(c.getString(i))
                else -> writer.nullValue()
            }
        }
        if (extraFieldName != null && extraFieldValue != null) {
            writer.name(extraFieldName).value(extraFieldValue)
        }
        writer.endObject()
    }

    private fun writeJsonElement(writer: JsonWriter, element: JsonElement) {
        when (element) {
            is JsonNull -> writer.nullValue()
            is JsonPrimitive -> when {
                element.isString -> writer.value(element.content)
                element.booleanOrNull != null -> writer.value(element.booleanOrNull!!)
                element.longOrNull != null -> writer.value(element.longOrNull!!)
                element.doubleOrNull != null -> {
                    val d = element.doubleOrNull!!
                    if (d.isFinite()) writer.value(d) else writer.nullValue()
                }
                else -> writer.value(element.content)
            }
            is JsonArray -> {
                writer.beginArray()
                for (item in element) writeJsonElement(writer, item)
                writer.endArray()
            }
            is JsonObject -> {
                writer.beginObject()
                for ((k, v) in element) {
                    writer.name(k)
                    writeJsonElement(writer, v)
                }
                writer.endObject()
            }
        }
    }

    private fun JsonObject.string(key: String): String? =
        (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content

    private fun sanitizeOpdsConfigJson(raw: String?): String? {
        if (raw == null) return null
        val address = runCatching { json.parseToJsonElement(raw).jsonObject.string("url") }.getOrNull() ?: return null
        // Rebuild from the public address, so malformed or old configurations cannot export unknown secret fields.
        val uri = Uri.parse(address)
        val authority = uri.encodedAuthority
        val publicUrl = if (uri.encodedUserInfo != null && authority != null) {
            uri.buildUpon().encodedAuthority(authority.substringAfterLast('@')).build().toString()
        } else address
        return buildJsonObject { put("url", publicUrl) }.toString()
    }

    private fun digest(input: InputStream, countBytes: (Int) -> Unit = {}): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = ByteArray(Files.BUFFER)
        while (true) {
            val n = input.read(bytes)
            if (n < 0) break
            countBytes(n)
            digest.update(bytes, 0, n)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun bookDigest(uri: String?, staged: File? = null): String? {
        if (uri.isNullOrBlank() && staged == null) return null
        return runCatching {
            (staged?.inputStream() ?: Files.open(context, Uri.parse(uri))).use { digest(it) }
        }.getOrNull()
    }

    /**
     * Reads only the manifest and the file listing of [input]; the database and the files on disk stay untouched, so a
     * damaged or foreign archive is refused before the restore prompt.
     */
    suspend fun preview(input: InputStream): BackupPreview =
        withContext(Dispatchers.IO) { previewZip(input, MAX_TOTAL_FILES_BYTES) { ensureActive() } }

    /**
     * The same preview for a document the user picked. A small archive is copied to a private temp file and read
     * through the ZIP central directory (no entry is decompressed); a large or size-less stream is read once with the
     * streaming parser. Either way the returned fingerprint covers the exact bytes that were checked.
     */
    suspend fun preview(uri: Uri): BackupPreview = withContext(Dispatchers.IO) {
        val scheme = uri.scheme
        if (scheme == "file" || scheme == null) {
            return@withContext previewFile(File(uri.path ?: throw IOException("Cannot read the file")))
        }
        val length = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L
        if (length in 1..PREVIEW_COPY_LIMIT) {
            val dir = File(context.cacheDir, "backup-preview").apply { mkdirs() }
            val temp = File.createTempFile("preview-", ".zip", dir)
            try {
                val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot read the file")
                val copied = input.use {
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(Files.BUFFER)
                        var size = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            size += n
                            if (size > PREVIEW_COPY_LIMIT) break
                            output.write(buffer, 0, n)
                        }
                        size <= PREVIEW_COPY_LIMIT
                    }
                }
                if (copied) return@withContext previewFile(temp)
            } finally {
                temp.delete()
            }
        }
        context.contentResolver.openInputStream(uri)?.use { previewZip(it, MAX_TOTAL_FILES_BYTES) { ensureActive() } }
            ?: throw IOException("Cannot read the file")
    }

    suspend fun restore(
        input: InputStream,
        options: BackupOptions = BackupOptions(),
        /** The fingerprint of the preview the user confirmed; a different archive is refused before anything changes. */
        expectedFingerprint: String? = null,
        control: RestoreControl = RestoreControl(),
    ): RestoreResult = restore(input, options, expectedFingerprint, MAX_TOTAL_FILES_BYTES, control)

    internal suspend fun restore(
        input: InputStream,
        options: BackupOptions,
        expectedFingerprint: String?,
        maxFileBytes: Long,
        control: RestoreControl = RestoreControl(),
    ): RestoreResult = withContext(Dispatchers.IO) {
        // The only cancellable part is staging; the publish below is claimed separately. The digest covers the whole
        // archive, so a file replaced between the preview and this call is detected before the database is touched.
        val jobContext = currentCoroutineContext()
        fun checkPreparing() {
            jobContext.ensureActive()
            control.checkPreparing()
        }
        checkPreparing()
        val archiveDigest = MessageDigest.getInstance("SHA-256")
        val source = java.security.DigestInputStream(input.buffered(), archiveDigest)
        // Extract to a private staging directory first. No existing book or cover may be
        // overwritten by a broken, conflicting or malicious archive.
        val filesRoot = context.filesDir.canonicalFile
        val filesRootPath = filesRoot.toPath()
        val staging = java.nio.file.Files.createTempDirectory(filesRootPath, ".yomu-restore-").toFile()
        val filesSelected = BackupCategory.FILES in options.categories
        val booksSelected = BackupCategory.BOOKS in options.categories
        val selectedTables = TABLES.filter { categoryOf(it) in options.categories }
        val selected = selectedTables.toSet()
        val neededTables = buildSet {
            addAll(selectedTables)
            if (booksSelected || options.categories.any { it in BOOK_REFERENCING_CATEGORIES }) add("books")
            selectedTables.forEach { child ->
                REFERENCES[child]?.values?.forEach { parent -> add(parent) }
            }
        }
        var publicationAcquired = false
        try {
            var stagedManifest: StagedRestoreManifest? = null
            val stagedFiles = LinkedHashMap<String, File>()
            val legacyDigests = HashMap<String, String>()
            var needsEmbeddedProofs = options.categories.any { it in BOOK_REFERENCING_CATEGORIES }
            var processedBytes = 0L
            var processedEntries = 0
            fun trackBytes(bytes: Int) {
                checkPreparing()
                processedBytes += bytes
                if (processedBytes > maxFileBytes) throw IOException("Backup files are too large")
            }
            ZipInputStream(source).use { zip ->
                val drain = ByteArray(Files.BUFFER)
                while (true) {
                    checkPreparing()
                    val e = zip.nextEntry ?: break
                    if (++processedEntries > MAX_ARCHIVE_ENTRIES) throw IOException("Backup has too many entries")
                    when {
                        e.name == "backup.json" -> {
                            if (stagedManifest != null || e.isDirectory) throw java.io.IOException("Duplicate or invalid backup.json")
                            val manifest = stageRestoreManifest(
                                input = zip,
                                staging = staging,
                                selectedTables = selected,
                                booksSelected = booksSelected,
                                neededTables = neededTables,
                                checkActive = ::checkPreparing,
                            )
                            stagedManifest = manifest
                            if (needsEmbeddedProofs && !filesSelected) {
                                needsEmbeddedProofs = manifest.hasUnidentifiedBook
                            }
                        }
                        e.name.startsWith("files/") && !e.isDirectory -> if (filesSelected) {
                            val rel = e.name.removePrefix("files/")
                            val segments = rel.split('/')
                            val allowed = listOf(
                                "books/", "synced-books/", "covers/", "downloads/books/", "fonts/", "audiobooks/",
                            )
                            if (allowed.none { rel.startsWith(it) } || segments.any { it.isEmpty() || it == "." || it == ".." || '\\' in it || it.any { c -> c.code < 32 } })
                                throw java.io.IOException("Unsafe file path in backup")
                            if (rel in stagedFiles) throw java.io.IOException("Duplicate file path in backup: $rel")
                            if (stagedFiles.size >= MAX_FILE_ENTRIES) throw java.io.IOException("Backup has too many files")
                            // Archive paths are only needed for the final placement. Stage the bytes under a generated name.
                            val staged = java.nio.file.Files.createTempFile(staging.toPath(), "entry-", ".tmp").toFile()
                            staged.outputStream().use { out ->
                                val buffer = ByteArray(Files.BUFFER)
                                while (true) {
                                    val n = zip.read(buffer)
                                    if (n < 0) break
                                    trackBytes(n)
                                    out.write(buffer, 0, n)
                                }
                            }
                            stagedFiles[rel] = staged
                        } else if (needsEmbeddedProofs) {
                            val rel = e.name.removePrefix("files/")
                            if (BOOK_FILE_PREFIXES.any(rel::startsWith)) {
                                if (rel in legacyDigests || legacyDigests.size >= MAX_FILE_ENTRIES) throw IOException("Invalid book entries in backup")
                                // A legacy archive with files can identify a book for an annotations-only restore.
                                // Read its proof without publishing a file that the user did not select.
                                legacyDigests[rel] = digest(zip, ::trackBytes)
                            }
                        }
                    }
                    while (true) {
                        checkPreparing()
                        val n = zip.read(drain)
                        if (n < 0) break
                        trackBytes(n)
                    }
                }
                // A ZIP comment (or padding) after the last entry still belongs to the file the user picked.
                do {
                    checkPreparing()
                } while (source.read(drain) >= 0)
            }
            val actualFingerprint = archiveDigest.digest().joinToString("") { "%02x".format(it) }
            if (expectedFingerprint != null && !actualFingerprint.equals(expectedFingerprint, ignoreCase = true)) {
                throw AppError.BackupChanged()
            }
            val manifest = stagedManifest ?: throw IOException("backup.json missing")
            backupVersion(manifest.format, manifest.version)
            val oldFiles = manifest.filesDir?.takeIf { it.isNotBlank() }
            val newFiles = context.filesDir.absolutePath
            // Audiobook manifests keep absolute paths to their downloaded tracks; rows are rewritten on insert, the
            // manifest files themselves must be rewritten too, or the restored book points at the old installation.
            if (oldFiles != null && oldFiles != newFiles) {
                stagedFiles.forEach { (rel, staged) ->
                    checkPreparing()
                    if (rel.startsWith("audiobooks/") && rel.substringBefore('?').endsWith(".${AudiobookManifest.EXTENSION}", ignoreCase = true)) {
                        relocateAudioManifest(staged, oldFiles, newFiles)
                    }
                }
            }
            // A revision qualifies local reading positions, but per-target merge bases must be reset.
            // Old backups contain no such revision; mark stable folders as unknown and fail closed.
            val restoredFolderIds = manifest.restoredFolderIds
            require(restoredFolderIds.size == restoredFolderIds.toSet().size) { "Duplicate restored folder identity" }
            val positions = LinkedHashMap<String, String>()
            if (manifest.invalidFolderPositions) throw java.io.IOException("Invalid folder position revisions in backup")
            if (manifest.invalidFolderPositionItem) throw java.io.IOException("Invalid folder position revision in backup")
            for (raw in manifest.folderPositionRevisions) {
                checkPreparing()
                val entry = FolderManifestCodec.decode(raw.toByteArray()).folders.singleOrNull()
                    ?: throw java.io.IOException("Invalid folder position revision in backup")
                if (entry.id !in restoredFolderIds || positions.put(entry.id, raw) != null)
                    throw java.io.IOException("Unexpected or duplicate folder position revision in backup")
            }
            // Validate every destination before publishing any staged file. Only files inside the
            // app's known backup directories are accepted, and symlink aliases are rejected.
            val destinations = stagedFiles.map { (rel, staged) ->
                checkPreparing()
                val requested = filesRootPath.resolve(rel)
                val destination = requested.toFile().canonicalFile
                if (!destination.toPath().startsWith(filesRootPath) || destination.path != requested.toString() || destination == filesRoot)
                    throw java.io.IOException("Unsafe backup destination: $rel")
                if (destination.exists() && (!destination.isFile || !sameFile(destination, staged, ::checkPreparing)))
                    throw java.io.IOException("Backup file conflicts with an existing file: $rel")
                staged to destination
            }
            val sqlDb = db.openHelper.writableDatabase
            var rows = 0
            var skipped = 0
            // Files created by this restore. If the transaction fails, they are removed again so a failed restore never
            // leaves orphan files next to a rolled-back database.
            val published = mutableListOf<File>()
            // Merge keeps local rows and maps archive ids onto them; replace starts from empty categories and keeps ids.
            val idMaps = HashMap<String, MutableMap<Long, Long>>()
            val skippedIds = HashMap<String, MutableSet<Long>>()
            val localIdentities = HashMap<String, MutableMap<String, MutableSet<Long>>>()
            val unselectedParentIdentities = HashMap<String, Map<Long, String?>>()
            val ambiguousIds = manifest.ambiguousIds
            if (options.replace && ambiguousIds.values.any { it.isNotEmpty() }) {
                throw IOException("Backup contains duplicate row identities")
            }
            val localFolderBases = HashSet<String>()

            fun bookIdentityFromFields(format: String?, hash: String?, rawUri: String?, exportedDigest: String?): String? {
                val stable = when {
                    format == "FOLDER" && hash != null && FolderManifestCodec.validId(hash) -> "folder:$hash"
                    isAudioCollection(hash) -> "audio:$hash"
                    else -> null
                }
                if (stable != null) return stable
                val uri = rawUri?.let(Uri::parse)?.takeIf { it.scheme == "file" || it.scheme == null }
                val prefix = oldFiles?.replace('\\', '/')?.trim('/')?.let { "$it/" }
                val path = uri?.path?.replace('\\', '/')?.trimStart('/')
                val rel = path?.takeIf { prefix != null && it.startsWith(prefix) }?.removePrefix(prefix.orEmpty())
                val staged = stagedFiles[rel]
                val exported = exportedDigest?.takeIf { BOOK_DIGEST_PATTERN.matches(it) }
                val embedded = staged?.let { bookDigest(null, it) } ?: legacyDigests[rel]
                if ((staged != null && embedded == null) || (embedded != null && exported != null && exported != embedded)) {
                    throw IOException("Backup book bytes do not match the archive metadata")
                }
                val finalDigest = embedded ?: exported
                return if (finalDigest != null) "content:$format:$finalDigest" else null
            }

            fun identityFromValues(table: String, values: ContentValues, rawBookUri: String?, exportedBookDigest: String?): String? =
                when (table) {
                    "books" -> bookIdentityFromFields(
                        format = values.getAsString("format"),
                        hash = values.getAsString("fileHash"),
                        rawUri = rawBookUri,
                        exportedDigest = exportedBookDigest,
                    )
                    else -> IDENTITY[table]?.joinToString("\u0000") { field ->
                        values.get(field)?.toString().orEmpty()
                    }
                }

            fun identityIndex(table: String): MutableMap<String, MutableSet<Long>> = localIdentities.getOrPut(table) {
                val out = HashMap<String, MutableSet<Long>>()
                if (table !in IDENTITY) return@getOrPut out
                val hasId = sqlDb.query("PRAGMA table_info(`$table`)").use { c ->
                    val nameIdx = c.getColumnIndexOrThrow("name")
                    var found = false
                    while (c.moveToNext()) {
                        if (c.getString(nameIdx) == "id") {
                            found = true
                            break
                        }
                    }
                    found
                }
                if (table == "books") {
                    val sql = if (hasId) "SELECT `id`, `format`, `fileHash`, `uri` FROM `books`" else "SELECT `format`, `fileHash`, `uri` FROM `books`"
                    sqlDb.query(sql).use { c ->
                        val offset = if (hasId) 1 else 0
                        while (c.moveToNext()) {
                            val format = c.stringOrNull(offset)
                            val hash = c.stringOrNull(offset + 1)
                            val uri = c.stringOrNull(offset + 2)
                            val key = when {
                                format == "FOLDER" && hash != null && FolderManifestCodec.validId(hash) -> "folder:$hash"
                                isAudioCollection(hash) -> "audio:$hash"
                                else -> bookDigest(uri)?.let { "content:$format:$it" }
                            } ?: continue
                            out.getOrPut(key) { mutableSetOf() }.add(if (hasId) c.getLong(0) else 0L)
                        }
                    }
                } else {
                    val fields = IDENTITY.getValue(table)
                    val cols = fields.joinToString(", ") { "`$it`" }
                    val sql = if (hasId) "SELECT `id`, $cols FROM `$table`" else "SELECT $cols FROM `$table`"
                    sqlDb.query(sql).use { c ->
                        val offset = if (hasId) 1 else 0
                        while (c.moveToNext()) {
                            val key = fields.indices.joinToString("\u0000") { idx ->
                                val raw = c.valueAsText(offset + idx).orEmpty()
                                if (fields[idx] == "uri" && oldFiles != null && oldFiles != newFiles) raw.replace(oldFiles, newFiles) else raw
                            }
                            out.getOrPut(key) { mutableSetOf() }.add(if (hasId) c.getLong(0) else 0L)
                        }
                    }
                }
                out
            }

            fun matchUnselectedParent(table: String, old: Long): Long? {
                val index = unselectedParentIdentities.getOrPut(table) {
                    val seen = HashMap<Long, String?>()
                    val duplicates = HashSet<Long>()
                    val tableFile = manifest.tableFiles[table]
                    if (tableFile != null) {
                        val isBooks = table == "books"
                        val idFields = IDENTITY[table]
                        val idFieldSet = idFields?.toSet()
                        val fieldValues = if (idFields != null) HashMap<String, String>(idFields.size) else null
                        JsonReader(InputStreamReader(BufferedInputStream(tableFile.inputStream(), STREAM_BUFFER_BYTES), Charsets.UTF_8)).use { reader ->
                            reader.beginArray()
                            while (reader.hasNext()) {
                                var rowId: Long? = null
                                var bookFormat: String? = null
                                var bookHash: String? = null
                                var bookRawUri: String? = null
                                var bookDigestVal: String? = null
                                fieldValues?.clear()
                                reader.beginObject()
                                while (reader.hasNext()) {
                                    val k = reader.nextName()
                                    if (k == "id") {
                                        rowId = readLongOrNull(reader)
                                    } else if (isBooks && (k == "format" || k == "fileHash" || k == "uri" || k == BOOK_DIGEST)) {
                                        val s = if (reader.peek() == JsonToken.STRING) reader.nextString() else {
                                            reader.skipValue()
                                            null
                                        }
                                        when (k) {
                                            "format" -> bookFormat = s
                                            "fileHash" -> bookHash = s
                                            "uri" -> bookRawUri = s
                                            BOOK_DIGEST -> bookDigestVal = s
                                        }
                                    } else if (idFieldSet != null && k in idFieldSet) {
                                        val raw = when (reader.peek()) {
                                            JsonToken.STRING, JsonToken.NUMBER -> reader.nextString()
                                            JsonToken.BOOLEAN -> reader.nextBoolean().toString()
                                            else -> {
                                                reader.skipValue()
                                                null
                                            }
                                        }
                                        if (raw != null) {
                                            val adjusted = if (k == "uri" && oldFiles != null && oldFiles != newFiles) raw.replace(oldFiles, newFiles) else raw
                                            fieldValues!![k] = adjusted
                                        }
                                    } else {
                                        reader.skipValue()
                                    }
                                }
                                reader.endObject()
                                val id = rowId ?: continue
                                if (id in duplicates) continue
                                if (id in seen) {
                                    seen.remove(id)
                                    duplicates += id
                                } else {
                                    seen[id] = if (isBooks) {
                                        bookIdentityFromFields(bookFormat, bookHash, bookRawUri, bookDigestVal)
                                    } else {
                                        idFields?.joinToString("\u0000") { fieldValues!![it].orEmpty() }
                                    }
                                }
                            }
                            reader.endArray()
                        }
                    }
                    seen
                }
                val identity = index[old] ?: return null
                return identityIndex(table)[identity]?.singleOrNull()
            }

            fun remap(table: String, old: Long, new: Long) {
                idMaps.getOrPut(table) { HashMap() }[old] = new
            }

            fun markSkipped(table: String, old: Long) {
                skippedIds.getOrPut(table) { HashSet() }.add(old)
            }

            // Uploading or reading the sync base must finish before restore changes the library and clears that base.
            coroutineScope {
                val waiting = this
                val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
                    control.phase.first { it == RestorePhase.CANCELLING }
                    waiting.cancel("Backup restore cancelled")
                }
                try {
                    publication.lock()
                    publicationAcquired = true
                } finally {
                    cancellation.cancel()
                }
            }
            checkPreparing()
            control.beginApplying()
            // Validate table JSON types before deleting anything in replace mode (A4).
            selectedTables.forEach { t ->
                if (t in manifest.invalidTables) {
                    throw IOException("Backup table $t has invalid format")
                }
            }
            val tablesPresent = selectedTables.filter { it in manifest.tablesPresent }
            val presentSet = tablesPresent.toSet()
            var committed = false
            var primaryError: Throwable? = null
            var commitFailure: Throwable? = null
            sqlDb.beginTransaction()
            try {
                if (options.replace) {
                    val effectiveReplaced = presentSet + buildSet {
                        if (BackupCategory.BOOKS in options.categories && "books" in presentSet) add("work_ratings")
                        if (BackupCategory.CATALOG in options.categories && "catalog_items" in presentSet) add("work_ratings")
                    }
                    ensureExcludedReferencesSurvive(sqlDb, effectiveReplaced)
                    // Replace is an explicit choice: only tables actually present in the archive are cleared,
                    // so restoring an older archive format never wipes newer local categories (A4).
                    if (BackupCategory.BOOKS in options.categories && "books" in presentSet) {
                        sqlDb.execSQL("DELETE FROM folder_sync_bases")
                        if ("work_ratings" !in presentSet) {
                            // Prevent newly restored books from inheriting stale work_ratings by recycled ID (A6).
                            sqlDb.execSQL("DELETE FROM work_ratings WHERE bookId IS NOT NULL OR workKey LIKE 'book:%'")
                        }
                    }
                    if (BackupCategory.CATALOG in options.categories && "catalog_items" in presentSet && "work_ratings" !in presentSet) {
                        sqlDb.execSQL("DELETE FROM work_ratings WHERE catalogItemId IS NOT NULL OR workKey LIKE 'title:%'")
                    }
                    tablesPresent.asReversed().forEach { sqlDb.execSQL("DELETE FROM `$it`") }
                }
                // A matching book row does not imply that its current locators still use the
                // backup's page revision. Never replace an existing local baseline silently.
                for (id in restoredFolderIds) {
                    val existing = sqlDb.query("SELECT id FROM books WHERE fileHash = ?", arrayOf(id)).use { cursor ->
                        val ids = mutableListOf<Long>()
                        while (cursor.moveToNext()) ids += cursor.getLong(0)
                        ids
                    }
                    if (existing.size > 1) throw java.io.IOException("Duplicate existing folder identity")
                    if (existing.isNotEmpty()) {
                        val incomingId = manifest.folderIncomingIds[id]
                        val current = sqlDb.query(
                            "SELECT revisionJson FROM folder_sync_bases WHERE targetId = ? AND folderId = ?",
                            arrayOf(FolderRevisionCommit.LOCAL, id),
                        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                        // A folder is identified by its hash, not by the id of one installation: keep the local book
                        // and its page revision, and let the row remap attach the archive's children to it.
                        if (incomingId != null && existing.single() != incomingId) {
                            remap("books", incomingId, existing.single())
                        }
                        if (current != null) localFolderBases += id
                        val incoming = positions[id]
                        val currentEntry = current?.takeIf { it != "unknown-after-restore" }?.let { raw -> runCatching { FolderManifestCodec.decode(raw.toByteArray()).folders.single() }.getOrNull() }
                        val incomingEntry = incoming?.let { raw ->
                            FolderManifestCodec.decode(raw.toByteArray()).folders.singleOrNull()
                                ?: throw java.io.IOException("Incoming folder page revision is invalid: $id")
                        }
                        if (current != null && current != "unknown-after-restore" && currentEntry == null)
                            throw java.io.IOException("Existing folder page revision is invalid: $id")
                        // The rest of the backup must not be abandoned because this device read further in one folder:
                        // keep the local page revision (local wins) and report the skipped record.
                        if (currentEntry != null && (incomingEntry == null || incomingEntry != currentEntry)) {
                            positions[id] = current
                            skipped++
                        }
                    }
                }
                // Series precedes books when resolving a book's parent reference.
                (listOf("series").filter { it in selected } + selectedTables.filterNot { it == "series" }).forEach { t ->
                    val tableFile = manifest.tableFiles[t] ?: return@forEach
                    val columns = mutableSetOf<String>()
                    val colList = ArrayList<String>()
                    val pkColumns = mutableListOf<String>()
                    // Required columns without a default (added after the backup was made) get a neutral value.
                    val required = mutableMapOf<String, String>()
                    sqlDb.query("PRAGMA table_info(`$t`)").use { c ->
                        while (c.moveToNext()) {
                            val name = c.getString(c.getColumnIndexOrThrow("name"))
                            columns += name
                            colList += name
                            val notNull = c.getInt(c.getColumnIndexOrThrow("notnull")) == 1
                            val hasDefault = !c.isNull(c.getColumnIndexOrThrow("dflt_value"))
                            val pk = c.getInt(c.getColumnIndexOrThrow("pk")) > 0
                            if (notNull && !hasDefault && !pk) required[name] = c.getString(c.getColumnIndexOrThrow("type")).orEmpty().uppercase()
                            if (pk) pkColumns += name
                        }
                    }
                    val ambiguousForTable = ambiguousIds[t].orEmpty()
                    val refsForTable = REFERENCES[t]
                    val isBooks = t == "books"
                    val isSources = t == "sources"
                    val isWorkRatings = t == "work_ratings"
                    val isChapters = t == "chapters"
                    val relocatePaths = oldFiles != null && oldFiles != newFiles
                    val insertSql = if (colList.isNotEmpty()) {
                        "INSERT INTO `$t` (${colList.joinToString(", ") { "`$it`" }}) VALUES (${colList.joinToString(", ") { "?" }})"
                    } else null
                    val compiledInsert = insertSql?.let { sqlDb.compileStatement(it) }
                    val values = ContentValues(colList.size)
                    try {
                        JsonReader(InputStreamReader(BufferedInputStream(tableFile.inputStream(), STREAM_BUFFER_BYTES), Charsets.UTF_8)).use { reader ->
                            reader.beginArray()
                            while (reader.hasNext()) {
                                values.clear()
                                var rawBookUri: String? = null
                                var exportedBookDigest: String? = null
                                reader.beginObject()
                                while (reader.hasNext()) {
                                    val k = reader.nextName()
                                    if (isBooks && k == BOOK_DIGEST) {
                                        exportedBookDigest = if (reader.peek() == JsonToken.STRING) reader.nextString() else {
                                            reader.skipValue()
                                            null
                                        }
                                        continue
                                    }
                                    if (k !in columns) {
                                        reader.skipValue()
                                        continue
                                    }
                                    when (reader.peek()) {
                                        JsonToken.NULL -> {
                                            reader.nextNull()
                                            if (k !in required) values.putNull(k)
                                        }
                                        JsonToken.STRING -> {
                                            val s = reader.nextString()
                                            if (isBooks && k == "uri") rawBookUri = s
                                            values.put(k, if (relocatePaths) s.replace(oldFiles, newFiles) else s)
                                        }
                                        JsonToken.NUMBER -> {
                                            val raw = reader.nextString()
                                            val l = raw.toLongOrNull()
                                            if (l != null) values.put(k, l)
                                            else raw.toDoubleOrNull()?.let { values.put(k, it) }
                                        }
                                        JsonToken.BOOLEAN -> values.put(k, if (reader.nextBoolean()) 1 else 0)
                                        else -> {
                                            reader.skipValue()
                                            if (k !in required) values.putNull(k)
                                        }
                                    }
                                }
                                reader.endObject()
                                if (isSources && values.getAsString("kind") == "opds") {
                                    val sanitized = sanitizeOpdsConfigJson(values.getAsString("configJson"))
                                    if (sanitized != null) values.put("configJson", sanitized) else values.putNull("configJson")
                                }
                                required.forEach { (k, type) ->
                                    if (!values.containsKey(k) || values.get(k) == null) {
                                        when {
                                            type.contains("INT") -> values.put(k, 0L)
                                            type.contains("REAL") || type.contains("FLOA") || type.contains("DOUB") -> values.put(k, 0.0)
                                            else -> values.put(k, "")
                                        }
                                    }
                                }
                                val oldId = values.getAsLong("id")
                                if (oldId != null && oldId in ambiguousForTable) {
                                    markSkipped(t, oldId)
                                    skipped++
                                    continue
                                }
                                var orphan = false
                                refsForTable?.forEach { (column, parent) ->
                                    val old = values.getAsLong(column) ?: return@forEach
                                    val mapped = when {
                                        old in skippedIds[parent].orEmpty() -> null
                                        parent in selected -> idMaps[parent]?.get(old)
                                        else -> matchUnselectedParent(parent, old)
                                    }
                                    if (mapped == null) orphan = true else values.put(column, mapped)
                                }
                                if (orphan) {
                                    if (options.replace) throw IOException("Backup cannot identify the parent of a row in $t")
                                    if (oldId != null) markSkipped(t, oldId)
                                    skipped++
                                    continue
                                }
                                // A6: Rebuild work_ratings.workKey from remapped bookId/catalogItemId so ratings stay bound to the right work.
                                if (isWorkRatings) {
                                    val mappedBookId = values.getAsLong("bookId")
                                    val mappedItemId = values.getAsLong("catalogItemId")
                                    when {
                                        mappedBookId != null -> values.put("workKey", "book:$mappedBookId")
                                        mappedItemId != null -> values.put("workKey", "title:$mappedItemId")
                                    }
                                }
                                // B4: Never mark a chapter as downloaded unless its local file actually exists and has valid content.
                                if (isChapters && values.getAsInteger("downloaded") == 1) {
                                    val lp = values.getAsString("localPath")
                                    val localFile = lp?.takeIf { it.isNotBlank() }?.let(::File)
                                    val validLocal = localFile != null && when {
                                        localFile.isDirectory -> app.yomu.data.download.ChapterDownloadFiles.valid(
                                            app.yomu.domain.model.ContentType.MANGA,
                                            localFile,
                                        )
                                        localFile.isFile && localFile.extension.lowercase() == "cbz" ->
                                            app.yomu.data.download.ChapterDownloadFiles.valid(
                                                app.yomu.domain.model.ContentType.MANGA,
                                                localFile,
                                            )
                                        localFile.isFile -> app.yomu.data.download.ChapterDownloadFiles.readHtml(localFile) != null
                                        else -> false
                                    }
                                    if (!validLocal) {
                                        values.put("downloaded", 0)
                                        values.putNull("localPath")
                                    }
                                }
                                val identity = identityFromValues(t, values, rawBookUri, exportedBookDigest)
                                if (options.merge) {
                                    val matches = identity?.let { identityIndex(t)[it] }.orEmpty()
                                    if (matches.isNotEmpty()) {
                                        if (oldId != null) {
                                            val local = matches.singleOrNull()
                                            if (local == null) markSkipped(t, oldId) else remap(t, oldId, local)
                                        }
                                        skipped++
                                        continue
                                    }
                                    // URI uniqueness alone cannot establish that two unreadable books are the same.
                                    if (isBooks && values.getAsString("uri")?.let { uri ->
                                            sqlDb.query("SELECT 1 FROM books WHERE uri = ?", arrayOf(uri)).use { it.moveToFirst() }
                                        } == true
                                    ) {
                                        if (oldId != null) markSkipped(t, oldId)
                                        skipped++
                                        continue
                                    }
                                    // A colliding primary key that is another record: insert it under a fresh id and map
                                    // every child row to that id. A row without a stable identity keeps local data instead.
                                    if (oldId != null) {
                                        val exists = sqlDb.query("SELECT 1 FROM `$t` WHERE id = ?", arrayOf(oldId)).use { it.moveToFirst() }
                                        if (exists) {
                                            if (identity != null || isBooks) {
                                                values.remove("id")
                                            } else {
                                                markSkipped(t, oldId)
                                                skipped++
                                                continue
                                            }
                                        }
                                    }
                                }
                                val inserted = try {
                                    if (compiledInsert != null && values.size() == colList.size) {
                                        compiledInsert.clearBindings()
                                        for (i in colList.indices) {
                                            val bindIdx = i + 1
                                            when (val v = values.get(colList[i])) {
                                                null -> compiledInsert.bindNull(bindIdx)
                                                is Long -> compiledInsert.bindLong(bindIdx, v)
                                                is Int -> compiledInsert.bindLong(bindIdx, v.toLong())
                                                is Double -> compiledInsert.bindDouble(bindIdx, v)
                                                is Float -> compiledInsert.bindDouble(bindIdx, v.toDouble())
                                                is Boolean -> compiledInsert.bindLong(bindIdx, if (v) 1L else 0L)
                                                is ByteArray -> compiledInsert.bindBlob(bindIdx, v)
                                                else -> compiledInsert.bindString(bindIdx, v.toString())
                                            }
                                        }
                                        compiledInsert.executeInsert()
                                    } else {
                                        sqlDb.insert(t, SQLiteDatabase.CONFLICT_ABORT, values)
                                    }
                                } catch (e: android.database.sqlite.SQLiteConstraintException) {
                                    // An exact pre-existing row is harmless; a row whose primary key already exists means this
                                    // device is newer, so it is kept. Any other conflict must not replace a newer record or
                                    // cascade-delete its dependent data.
                                    val entries = values.keySet().map { key -> key to values.get(key) }
                                    val where = entries.joinToString(" AND ") { "`${it.first}` IS ?" }
                                    val query = androidx.sqlite.db.SimpleSQLiteQuery(
                                        "SELECT 1 FROM `$t` WHERE $where LIMIT 1", entries.map { it.second }.toTypedArray(),
                                    )
                                    val same = sqlDb.query(query).use { it.moveToFirst() }
                                    if (same) {
                                        if (oldId != null) markSkipped(t, oldId)
                                        skipped++
                                        continue
                                    }
                                    if (pkColumns.isNotEmpty() && pkColumns.all { values.containsKey(it) }) {
                                        val keyWhere = pkColumns.joinToString(" AND ") { "`$it` = ?" }
                                        val args = pkColumns.map { values.get(it) }.toTypedArray()
                                        val exists = sqlDb.query(androidx.sqlite.db.SimpleSQLiteQuery("SELECT 1 FROM `$t` WHERE $keyWhere LIMIT 1", args))
                                            .use { it.moveToFirst() }
                                        if (exists) {
                                            if (oldId != null) markSkipped(t, oldId)
                                            skipped++
                                            continue
                                        }
                                    }
                                    throw java.io.IOException("Backup conflicts with existing data in $t", e)
                                }
                                if (inserted <= 0) {
                                    skipped++
                                    continue
                                }
                                rows++
                                if (oldId != null) remap(t, oldId, inserted)
                                if (identity != null && options.merge) identityIndex(t).getOrPut(identity) { mutableSetOf() }.add(inserted)
                            }
                            reader.endArray()
                        }
                    } finally {
                        compiledInsert?.close()
                    }
                    // Free this table's local identity cache once all of its rows have been processed.
                    localIdentities.remove(t)
                }
                // Publish the staged files while the rows are still in the transaction: if anything below fails, the
                // transaction is rolled back and the files created here are removed again.
                if (filesSelected) for ((staged, destination) in destinations) {
                    val path = destination.toPath()
                    if (!path.normalize().startsWith(filesRootPath) || destination.canonicalPath != destination.path)
                        throw java.io.IOException("Unsafe backup destination: ${destination.name}")
                    if (destination.exists()) {
                        if (!destination.isFile || !sameFile(destination, staged)) throw java.io.IOException("Backup file changed during restore")
                        continue
                    }
                    val parent = path.parent?.toFile() ?: throw IOException("Missing backup destination directory")
                    if (!parent.mkdirs() && !parent.isDirectory) throw java.io.IOException("Cannot restore backup directory")
                    if (destination.canonicalPath != destination.path) throw java.io.IOException("Unsafe backup destination: ${destination.name}")
                    // A hard link atomically installs complete staged bytes without replacing an existing
                    // file. The stage is in filesDir, so both paths are on the same filesystem.
                    try {
                        java.nio.file.Files.createLink(path, staged.toPath())
                        published += destination
                    } catch (e: java.nio.file.FileAlreadyExistsException) {
                        if (!destination.isFile || !sameFile(destination, staged)) throw java.io.IOException("Backup file changed during restore", e)
                    } catch (e: Exception) {
                        throw java.io.IOException("Cannot safely restore backup file: ${destination.name}", e)
                    }
                }
                // Do not reuse per-target bases. Restore only locally qualified positions; if the
                // older backup has none, an explicit unknown marker prevents guessing on next sync.
                sqlDb.execSQL("DELETE FROM folder_sync_bases WHERE targetId != ?", arrayOf(FolderRevisionCommit.LOCAL))
                for (id in restoredFolderIds) {
                    if (id in localFolderBases) continue
                    val values = ContentValues().apply {
                        put("targetId", FolderRevisionCommit.LOCAL)
                        put("folderId", id)
                        put("revisionJson", positions[id] ?: "unknown-after-restore")
                    }
                    sqlDb.insert("folder_sync_bases", SQLiteDatabase.CONFLICT_REPLACE, values)
                }
                // Backups of 1.0–1.4 carry online library categories: they become tabs, like on upgrade.
                app.yomu.core.database.YomuDatabase.categoriesToTabs(sqlDb)
                if (booksSelected) sqlDb.execSQL("INSERT INTO books_fts(books_fts) VALUES('rebuild')")
                sqlDb.setTransactionSuccessful()
                committed = true
            } catch (e: Throwable) {
                primaryError = e
                throw e
            } finally {
                try {
                    sqlDb.endTransaction()
                } catch (e: Throwable) {
                    commitFailure = e
                    committed = false
                }
                if (!committed) {
                    published.forEach { file -> runCatching { java.nio.file.Files.deleteIfExists(file.toPath()) } }
                }
                val primary = primaryError
                if (commitFailure != null && primary != null) {
                    primary.addSuppressed(commitFailure)
                }
            }
            commitFailure?.let { throw it }
            withContext(NonCancellable) {
                db.invalidationTracker.refreshVersionsAsync()
                // The data is not what the last sync left: the next sync only adds and applies deletion marks.
                val syncReset = restoreFollowUp { SyncManager.clearBase(context) }
                val savedSettings = manifest.settings.takeIf { BackupCategory.SETTINGS in options.categories }
                val settingsApplied = savedSettings?.let { restoreFollowUp { settings.importJson(it.jsonObject) } }
                RestoreResult(
                    selectedTables.size, rows, if (filesSelected) stagedFiles.size else 0, skipped, settingsApplied, syncReset,
                    pendingSettings = (savedSettings as? JsonObject)?.takeIf { settingsApplied == false }?.let(::PendingRestoreSettings),
                )
            }
        } finally {
            if (publicationAcquired) publication.unlock()
            staging.deleteRecursively()
        }
    }

    suspend fun retryRestoreFollowUp(result: RestoreResult): RestoreResult = publication.withLock {
        withContext(Dispatchers.IO + NonCancellable) {
            val syncReset = result.syncReset || restoreFollowUp { SyncManager.clearBase(context) }
            val settingsApplied = result.pendingSettings?.let { pending ->
                restoreFollowUp { settings.importJson(pending.values) }
            } ?: result.settingsApplied
            result.copy(
                syncReset = syncReset,
                settingsApplied = settingsApplied,
                pendingSettings = result.pendingSettings.takeIf { settingsApplied == false },
            )
        }
    }

    private inline fun restoreFollowUp(block: () -> Unit): Boolean = try {
        block()
        true
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        // The database is already committed. Return the outcome of this stage to the caller.
        false
    }

    /** Replacing a parent must not cascade-delete or silently retarget data outside the chosen categories. */
    private fun ensureExcludedReferencesSurvive(db: androidx.sqlite.db.SupportSQLiteDatabase, selected: Set<String>) {
        for ((child, references) in REFERENCES) {
            if (child in selected) continue
            for ((column, parent) in references) {
                if (parent !in selected) continue
                val linked = db.query(
                    "SELECT 1 FROM `$child` c JOIN `$parent` p ON c.`$column` = p.id LIMIT 1",
                ).use { it.moveToFirst() }
                if (linked) throw IOException("Replacing $parent would also change $child outside the selected categories")
            }
        }
    }

    private fun sameFile(a: File, b: File, checkCancelled: () -> Unit = {}): Boolean {
        if (a.length() != b.length()) return false
        return a.inputStream().use { left -> b.inputStream().use { right ->
            BookFileSync.digest(left, checkCancelled).sha256 == BookFileSync.digest(right, checkCancelled).sha256
        } }
    }

    fun suggestedName(): String = "yomu_" + SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date()) + ".yomubackup"

    /** Distinct naming scheme for automatic backups (includes seconds to prevent same-minute collisions). */
    fun autoSuggestedName(): String = "yomu_auto_" + SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date()) + ".yomubackup"

    /**
     * Writes a backup into the document [uri]. A backup without book files is built in the cache first and copied
     * whole, so the document never holds a half-written zip; with files (too big to stage twice) it is written
     * directly. Either way a failed or cancelled backup removes the document instead of leaving a broken file that
     * looks like a backup (and would push an older good one out of the automatic rotation).
     */
    suspend fun createTo(uri: Uri, includeFiles: Boolean) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val digest = MessageDigest.getInstance("SHA-256")
        fun output() = resolver.openOutputStream(uri)?.let { java.security.DigestOutputStream(it, digest) }
        try {
            if (includeFiles) {
                output()?.use { create(it, includeFiles = true) } ?: error("Cannot write the backup file")
            } else {
                val staged = File.createTempFile("backup-", ".zip", context.cacheDir)
                try {
                    staged.outputStream().use { create(it, includeFiles = false) }
                    withContext(NonCancellable) {
                        output()?.use { out -> staged.inputStream().use { it.copyTo(out) } } ?: error("Cannot write the backup file")
                    }
                } finally {
                    staged.delete()
                }
            }
            val expected = digest.digest().joinToString("") { "%02x".format(it) }
            if (preview(uri).fingerprint != expected) throw IOException("Backup verification failed")
        } catch (e: Throwable) {
            withContext(NonCancellable) { runCatching { DocumentsContract.deleteDocument(resolver, uri) } }
            throw e
        }
    }

    /**
     * Writes an automatic backup into the configured SAF folder and prunes ONLY confirmed automatic backups
     * created by the app (never manual or unknown archives). Serialized so timer and manual triggers never race.
     */
    suspend fun autoBackup() = autoBackupMutex.withLock {
        withContext(Dispatchers.IO) {
            val folderStr = settings.backupFolder.get().takeIf { it.isNotBlank() } ?: return@withContext
            val folder = Uri.parse(folderStr)
            try {
                val treeDoc = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
                val uri = DocumentsContract.createDocument(context.contentResolver, treeDoc, "application/zip", autoSuggestedName())
                    ?: error("Cannot create backup file")
                createTo(uri, includeFiles = false)
                val now = System.currentTimeMillis()
                settings.lastAutoBackupAt.set(now)
                settings.lastAutoBackupError.set("")
                val newDocId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
                val tracked = settings.autoBackupDocIds.get().toMutableSet()
                if (newDocId != null) {
                    tracked.add("$folderStr|$newDocId")
                    settings.autoBackupDocIds.set(tracked)
                }
                // Pruning failure must not turn a verified backup into a failed backup.
                runCatching {
                    val keep = settings.backupKeep.get().coerceAtLeast(1)
                    val trackedForFolder = tracked.mapNotNull { entry ->
                        val prefix = "$folderStr|"
                        if (entry.startsWith(prefix)) entry.removePrefix(prefix) else null
                    }.toSet()
                    val managed = app.yomu.data.library.SafTree.walk(context, folder, maxDepth = 0, includeDirs = false)
                        .mapNotNull { file ->
                            val docId = runCatching { DocumentsContract.getDocumentId(file.uri) }.getOrNull() ?: return@mapNotNull null
                            if (docId !in trackedForFolder) return@mapNotNull null
                            AutoBackupCandidate(docId = docId, name = file.name, lastModified = file.lastModified, uri = file.uri)
                        }
                    val toDelete = selectAutoBackupsToPrune(managed, createdDocId = newDocId, keep = keep)
                    toDelete.forEach { file ->
                        val targetUri = file.uri ?: return@forEach
                        if (runCatching { DocumentsContract.deleteDocument(context.contentResolver, targetUri) }.getOrDefault(false)) {
                            tracked.remove("$folderStr|${file.docId}")
                        }
                    }
                    settings.autoBackupDocIds.set(tracked)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                settings.lastAutoBackupError.set(e.message?.take(200) ?: e.javaClass.simpleName)
                throw e
            }
        }
    }

    internal data class AutoBackupCandidate(
        val docId: String,
        val name: String,
        val lastModified: Long,
        val uri: Uri? = null,
    )

    companion object {
        /**
         * Selects older auto-backup files to prune while strictly preserving [createdDocId] even when a SAF provider
         * reports lastModified == 0 or identical timestamps.
         */
        internal fun selectAutoBackupsToPrune(
            candidates: List<AutoBackupCandidate>,
            createdDocId: String?,
            keep: Int,
        ): List<AutoBackupCandidate> {
            val safeKeep = keep.coerceAtLeast(1)
            val createdPresent = createdDocId != null && candidates.any { it.docId == createdDocId }
            val others = candidates.filter { it.docId != createdDocId }
                .sortedWith(
                    compareByDescending<AutoBackupCandidate> { it.lastModified.takeIf { ts -> ts > 0L } ?: 0L }
                        .thenByDescending { it.name },
                )
            val keepOthers = (safeKeep - if (createdPresent) 1 else 0).coerceAtLeast(0)
            return others.drop(keepOthers)
        }

        /**
         * Reads a backup's manifest and file listing without touching the disk. A pure function so it can be tested
         * with any archive; [preview] only adds the IO dispatcher. The whole stream is read and hashed, so the returned
         * fingerprint names the exact archive the user was shown.
         */
        fun previewZip(input: InputStream): BackupPreview = previewZip(input, MAX_TOTAL_FILES_BYTES)

        internal fun previewZip(input: InputStream, maxFileBytes: Long, checkActive: () -> Unit = {}): BackupPreview {
            val digest = MessageDigest.getInstance("SHA-256")
            val source = java.security.DigestInputStream(input.buffered(), digest)
            var manifest: ParsedPreviewManifest? = null
            var files = 0
            var bookFiles = 0
            var coverFiles = 0
            var bytes = 0L
            var processedBytes = 0L
            var entries = 0
            ZipInputStream(source).use { zip ->
                val buffer = ByteArray(Files.BUFFER)
                while (true) {
                    checkActive()
                    val e = zip.nextEntry ?: break
                    if (++entries > MAX_ARCHIVE_ENTRIES) throw IOException("Backup has too many entries")
                    if (e.name == "backup.json") {
                        if (manifest != null || e.isDirectory) throw IOException("Duplicate or invalid backup.json")
                        manifest = readPreviewManifest(zip, checkActive)
                        continue
                    }
                    val listedFile = e.name.startsWith("files/") && !e.isDirectory
                    if (listedFile) {
                        if (++files > MAX_FILE_ENTRIES) throw IOException("Backup has too many files")
                        val rel = e.name.removePrefix("files/")
                        if (BOOK_FILE_PREFIXES.any { rel.startsWith(it) }) bookFiles++
                        else if (rel.startsWith("covers/")) coverFiles++
                    }
                    while (true) {
                        checkActive()
                        val n = zip.read(buffer)
                        if (n < 0) break
                        processedBytes += n
                        if (processedBytes > maxFileBytes) throw IOException("Backup files are too large")
                        if (listedFile) bytes += n
                    }
                }
                // A ZIP comment (or padding) after the last entry belongs to the same file.
                do {
                    checkActive()
                } while (source.read(buffer) >= 0)
            }
            val parsed = manifest ?: throw IOException("backup.json missing")
            return buildPreview(parsed, files, bookFiles, coverFiles, bytes, digest.digest().joinToString("") { "%02x".format(it) })
        }

        /**
         * The same preview through the ZIP central directory: a seekable backup is read without decompressing a single
         * entry, which is what makes a multi-gigabyte archive preview quickly. The bytes are hashed separately.
         */
        internal fun previewFile(file: File): BackupPreview = java.util.zip.ZipFile(file).use { zip ->
            var manifests = 0
            var files = 0
            var bookFiles = 0
            var coverFiles = 0
            var bytes = 0L
            var processedBytes = 0L
            var entries = 0
            for (entry in zip.entries()) {
                if (++entries > MAX_ARCHIVE_ENTRIES) throw IOException("Backup has too many entries")
                if (entry.name != "backup.json") {
                    val size = entry.size.coerceAtLeast(0)
                    if (size > MAX_TOTAL_FILES_BYTES - processedBytes) throw IOException("Backup files are too large")
                    processedBytes += size
                }
                if (entry.isDirectory) continue
                when {
                    entry.name == "backup.json" -> manifests++
                    entry.name.startsWith("files/") -> {
                        if (++files > MAX_FILE_ENTRIES) throw IOException("Backup has too many files")
                        val rel = entry.name.removePrefix("files/")
                        if (BOOK_FILE_PREFIXES.any { rel.startsWith(it) }) bookFiles++
                        else if (rel.startsWith("covers/")) coverFiles++
                        bytes += entry.size.coerceAtLeast(0)
                    }
                }
            }
            if (manifests == 0) throw IOException("backup.json missing")
            if (manifests > 1) throw IOException("Duplicate backup.json")
            val manifestEntry = zip.getEntry("backup.json")
            val parsed = zip.getInputStream(manifestEntry).use { readPreviewManifest(it) }
            buildPreview(parsed, files, bookFiles, coverFiles, bytes, sha256(file))
        }

        private class BoundedNonClosingOutputStream(
            private val target: OutputStream,
            private val limit: Long,
        ) : OutputStream() {
            private var written = 0L

            override fun write(b: Int) {
                if (written + 1 > limit) throw IOException("Backup metadata is too large")
                written++
                target.write(b)
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                if (len <= 0) return
                if (written + len > limit) throw IOException("Backup metadata is too large")
                written += len
                target.write(b, off, len)
            }

            override fun flush() = target.flush()

            override fun close() = target.flush()
        }

        private class BoundedNonClosingInputStream(
            private val source: InputStream,
            private val limit: Long,
            private val checkActive: () -> Unit,
        ) : InputStream() {
            private var readBytes = 0L

            override fun read(): Int {
                checkActive()
                val value = source.read()
                if (value >= 0) {
                    if (++readBytes > limit) throw IOException("Backup metadata is too large")
                }
                return value
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                checkActive()
                val n = source.read(b, off, len)
                if (n > 0) {
                    readBytes += n
                    if (readBytes > limit) throw IOException("Backup metadata is too large")
                }
                return n
            }

            override fun close() {
                // Keep the underlying ZipInputStream open for subsequent entries.
            }
        }

        private data class ParsedPreviewManifest(
            val format: String?,
            val version: Long?,
            val createdAt: Long,
            val hasSettings: Boolean,
            val declaredCategories: Map<BackupCategory, Int>?,
            val tableCounts: Map<String, Int>,
        )

        private fun readLongOrNull(reader: JsonReader): Long? = when (reader.peek()) {
            JsonToken.NUMBER, JsonToken.STRING -> reader.nextString().toLongOrNull()
            else -> {
                reader.skipValue()
                null
            }
        }

        /**
         * Streams backup.json without materializing the full JSON DOM tree, so large libraries (e.g. tens of thousands
         * of chapters) can be previewed and verified after backup creation without exhausting the Android heap.
         */
        private fun readPreviewManifest(input: InputStream, checkActive: () -> Unit = {}): ParsedPreviewManifest {
            val bounded = BoundedNonClosingInputStream(input, MAX_METADATA_BYTES, checkActive)
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val reader = JsonReader(InputStreamReader(BufferedInputStream(bounded, STREAM_BUFFER_BYTES), decoder))
            try {
                var format: String? = null
                var version: Long? = null
                var createdAt = 0L
                var hasSettings = false
                var declaredCategories: MutableMap<BackupCategory, Int>? = null
                val tableCounts = HashMap<String, Int>()
                val seenTopKeys = HashSet<String>()

                reader.beginObject()
                while (reader.hasNext()) {
                    checkActive()
                    val key = reader.nextName()
                    if (!seenTopKeys.add(key)) throw IOException("Invalid or ambiguous JSON; no data was applied")
                    when (key) {
                        "format" -> format = if (reader.peek() == JsonToken.STRING) reader.nextString() else {
                            reader.skipValue()
                            null
                        }
                        "version" -> version = readLongOrNull(reader)
                        "createdAt" -> createdAt = readLongOrNull(reader) ?: 0L
                        "settings" -> {
                            hasSettings = reader.peek() != JsonToken.NULL
                            reader.skipValue()
                        }
                        "categories" -> if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                            val parsed = LinkedHashMap<BackupCategory, Int>()
                            val seenCatKeys = HashSet<String>()
                            reader.beginObject()
                            while (reader.hasNext()) {
                                val catKey = reader.nextName()
                                if (!seenCatKeys.add(catKey)) throw IOException("Invalid or ambiguous JSON; no data was applied")
                                val count = readLongOrNull(reader)?.toInt() ?: 0
                                BackupCategory.entries.firstOrNull { it.name == catKey }?.let { parsed[it] = count }
                            }
                            reader.endObject()
                            declaredCategories = parsed
                        } else {
                            reader.skipValue()
                        }
                        "tables" -> if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                            val seenTables = HashSet<String>()
                            reader.beginObject()
                            while (reader.hasNext()) {
                                val tableName = reader.nextName()
                                if (!seenTables.add(tableName)) throw IOException("Invalid or ambiguous JSON; no data was applied")
                                if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                                    reader.beginArray()
                                    var count = 0
                                    while (reader.hasNext()) {
                                        if ((count and 0xFF) == 0) checkActive()
                                        reader.skipValue()
                                        count++
                                    }
                                    reader.endArray()
                                    tableCounts[tableName] = count
                                } else {
                                    reader.skipValue()
                                }
                            }
                            reader.endObject()
                        } else {
                            reader.skipValue()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                if (reader.peek() != JsonToken.END_DOCUMENT) {
                    throw IOException("Invalid or ambiguous JSON; no data was applied")
                }
                return ParsedPreviewManifest(
                    format = format,
                    version = version,
                    createdAt = createdAt,
                    hasSettings = hasSettings,
                    declaredCategories = declaredCategories,
                    tableCounts = tableCounts,
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IOException) {
                throw e
            } catch (e: IllegalStateException) {
                throw IOException("Invalid or ambiguous JSON; no data was applied", e)
            } catch (e: NumberFormatException) {
                throw IOException("Invalid or ambiguous JSON; no data was applied", e)
            } catch (e: CharacterCodingException) {
                throw IOException("Invalid or ambiguous JSON; no data was applied", e)
            }
        }

        private data class StagedRestoreManifest(
            val format: String?,
            val version: Long?,
            val filesDir: String?,
            val settings: JsonElement?,
            val folderPositionRevisions: List<String>,
            val invalidFolderPositions: Boolean,
            val invalidFolderPositionItem: Boolean,
            val tablesPresent: Set<String>,
            val invalidTables: Set<String>,
            val tableFiles: Map<String, File>,
            val ambiguousIds: Map<String, Set<Long>>,
            val restoredFolderIds: List<String>,
            val folderIncomingIds: Map<String, Long?>,
            val hasUnidentifiedBook: Boolean,
        )

        private fun readJsonElementStrict(reader: JsonReader, depth: Int = 0): JsonElement {
            if (depth > 128) throw IOException("Invalid or ambiguous JSON; no data was applied")
            return when (reader.peek()) {
                JsonToken.BEGIN_OBJECT -> readJsonObjectStrict(reader, depth + 1)
                JsonToken.BEGIN_ARRAY -> {
                    reader.beginArray()
                    val list = ArrayList<JsonElement>()
                    while (reader.hasNext()) {
                        list += readJsonElementStrict(reader, depth + 1)
                    }
                    reader.endArray()
                    JsonArray(list)
                }
                JsonToken.STRING -> JsonPrimitive(reader.nextString())
                JsonToken.NUMBER -> {
                    val raw = reader.nextString()
                    raw.toLongOrNull()?.let(::JsonPrimitive)
                        ?: raw.toDoubleOrNull()?.let(::JsonPrimitive)
                        ?: throw IOException("Invalid or ambiguous JSON; no data was applied")
                }
                JsonToken.BOOLEAN -> JsonPrimitive(reader.nextBoolean())
                JsonToken.NULL -> {
                    reader.nextNull()
                    JsonNull
                }
                else -> throw IOException("Invalid or ambiguous JSON; no data was applied")
            }
        }

        private fun readJsonObjectStrict(reader: JsonReader, depth: Int = 0): JsonObject {
            if (depth > 128) throw IOException("Invalid or ambiguous JSON; no data was applied")
            reader.beginObject()
            val map = LinkedHashMap<String, JsonElement>()
            while (reader.hasNext()) {
                val name = reader.nextName()
                if (name in map) throw IOException("Invalid or ambiguous JSON; no data was applied")
                map[name] = readJsonElementStrict(reader, depth + 1)
            }
            reader.endObject()
            return JsonObject(map)
        }

        private fun copyJsonValueStrict(reader: JsonReader, writer: JsonWriter, depth: Int) {
            if (depth > 128) throw IOException("Invalid or ambiguous JSON; no data was applied")
            when (reader.peek()) {
                JsonToken.BEGIN_OBJECT -> {
                    reader.beginObject()
                    writer.beginObject()
                    val seen = HashSet<String>()
                    while (reader.hasNext()) {
                        val name = reader.nextName()
                        if (!seen.add(name)) throw IOException("Invalid or ambiguous JSON; no data was applied")
                        writer.name(name)
                        copyJsonValueStrict(reader, writer, depth + 1)
                    }
                    reader.endObject()
                    writer.endObject()
                }
                JsonToken.BEGIN_ARRAY -> {
                    reader.beginArray()
                    writer.beginArray()
                    while (reader.hasNext()) {
                        copyJsonValueStrict(reader, writer, depth + 1)
                    }
                    reader.endArray()
                    writer.endArray()
                }
                JsonToken.STRING -> writer.value(reader.nextString())
                JsonToken.NUMBER -> {
                    val raw = reader.nextString()
                    val l = raw.toLongOrNull()
                    if (l != null) {
                        writer.value(l)
                    } else {
                        val d = raw.toDoubleOrNull() ?: throw IOException("Invalid or ambiguous JSON; no data was applied")
                        if (d.isFinite()) writer.value(d) else writer.nullValue()
                    }
                }
                JsonToken.BOOLEAN -> writer.value(reader.nextBoolean())
                JsonToken.NULL -> {
                    reader.nextNull()
                    writer.nullValue()
                }
                else -> throw IOException("Invalid or ambiguous JSON; no data was applied")
            }
        }

        private class StagedRowMeta {
            var id: Long? = null
            var format: String? = null
            var fileHash: String? = null
            var exportedDigest: String? = null

            fun reset() {
                id = null
                format = null
                fileHash = null
                exportedDigest = null
            }
        }

        private fun copyRowObjectStrict(
            reader: JsonReader,
            writer: JsonWriter,
            seenKeys: HashSet<String>,
            isBooks: Boolean,
            meta: StagedRowMeta,
        ) {
            seenKeys.clear()
            meta.reset()
            reader.beginObject()
            writer.beginObject()
            while (reader.hasNext()) {
                val name = reader.nextName()
                if (!seenKeys.add(name)) throw IOException("Invalid or ambiguous JSON; no data was applied")
                writer.name(name)
                if (name == "id") {
                    when (reader.peek()) {
                        JsonToken.NUMBER -> {
                            val raw = reader.nextString()
                            val l = raw.toLongOrNull()
                            if (l != null) {
                                meta.id = l
                                writer.value(l)
                            } else {
                                val d = raw.toDoubleOrNull() ?: throw IOException("Invalid or ambiguous JSON; no data was applied")
                                if (d.isFinite()) writer.value(d) else writer.nullValue()
                            }
                        }
                        JsonToken.STRING -> {
                            val s = reader.nextString()
                            meta.id = s.toLongOrNull()
                            writer.value(s)
                        }
                        else -> copyJsonValueStrict(reader, writer, 1)
                    }
                } else if (isBooks && (name == "format" || name == "fileHash" || name == BOOK_DIGEST)) {
                    if (reader.peek() == JsonToken.STRING) {
                        val s = reader.nextString()
                        when (name) {
                            "format" -> meta.format = s
                            "fileHash" -> meta.fileHash = s
                            BOOK_DIGEST -> meta.exportedDigest = s
                        }
                        writer.value(s)
                    } else {
                        copyJsonValueStrict(reader, writer, 1)
                    }
                } else {
                    copyJsonValueStrict(reader, writer, 1)
                }
            }
            reader.endObject()
            writer.endObject()
        }

        /**
         * Streams backup.json during restore, copying each needed table's rows directly from [JsonReader] to a
         * per-table JSON array file in [staging] with zero intermediate [JsonObject] allocations.
         */
        private fun stageRestoreManifest(
            input: InputStream,
            staging: File,
            selectedTables: Set<String>,
            booksSelected: Boolean,
            neededTables: Set<String>,
            checkActive: () -> Unit,
        ): StagedRestoreManifest {
            val bounded = BoundedNonClosingInputStream(input, MAX_METADATA_BYTES, checkActive)
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val reader = JsonReader(InputStreamReader(BufferedInputStream(bounded, STREAM_BUFFER_BYTES), decoder))
            try {
                var format: String? = null
                var version: Long? = null
                var filesDir: String? = null
                var settings: JsonElement? = null
                val folderPositionRevisions = ArrayList<String>()
                var invalidFolderPositions = false
                var invalidFolderPositionItem = false
                val tablesPresent = HashSet<String>()
                val invalidTables = HashSet<String>()
                val tableFiles = HashMap<String, File>()
                val ambiguousIds = HashMap<String, Set<Long>>()
                val restoredFolderIds = ArrayList<String>()
                val folderIncomingIds = HashMap<String, Long?>()
                var hasUnidentifiedBook = false
                val seenTopKeys = HashSet<String>()

                reader.beginObject()
                while (reader.hasNext()) {
                    checkActive()
                    val key = reader.nextName()
                    if (!seenTopKeys.add(key)) throw IOException("Invalid or ambiguous JSON; no data was applied")
                    when (key) {
                        "format" -> format = if (reader.peek() == JsonToken.STRING) reader.nextString() else {
                            reader.skipValue()
                            null
                        }
                        "version" -> version = readLongOrNull(reader)
                        "filesDir" -> filesDir = if (reader.peek() == JsonToken.STRING) reader.nextString() else {
                            reader.skipValue()
                            null
                        }
                        "settings" -> settings = readJsonElementStrict(reader)
                        "folderPositionRevisions" -> if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                checkActive()
                                if (reader.peek() == JsonToken.STRING) {
                                    folderPositionRevisions += reader.nextString()
                                } else {
                                    invalidFolderPositionItem = true
                                    reader.skipValue()
                                }
                            }
                            reader.endArray()
                        } else {
                            invalidFolderPositions = true
                            reader.skipValue()
                        }
                        "tables" -> if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                            val seenTables = HashSet<String>()
                            reader.beginObject()
                            while (reader.hasNext()) {
                                checkActive()
                                val tableName = reader.nextName()
                                if (!seenTables.add(tableName)) throw IOException("Invalid or ambiguous JSON; no data was applied")
                                tablesPresent += tableName
                                if (reader.peek() != JsonToken.BEGIN_ARRAY) {
                                    invalidTables += tableName
                                    reader.skipValue()
                                    continue
                                }
                                reader.beginArray()
                                if (tableName !in neededTables) {
                                    var skippedCount = 0
                                    while (reader.hasNext()) {
                                        if ((skippedCount and 0xFF) == 0) checkActive()
                                        reader.skipValue()
                                        skippedCount++
                                    }
                                    reader.endArray()
                                    continue
                                }
                                val tableFile = java.nio.file.Files.createTempFile(staging.toPath(), "table-", ".json").toFile()
                                val seenRowIds = if (tableName in selectedTables) HashSet<Long>() else null
                                val dupRowIds = if (tableName in selectedTables) HashSet<Long>() else null
                                val isBooks = tableName == "books"
                                val seenRowKeys = HashSet<String>(32)
                                val rowMeta = StagedRowMeta()
                                JsonWriter(BufferedWriter(OutputStreamWriter(tableFile.outputStream(), Charsets.UTF_8), STREAM_BUFFER_BYTES)).use { writer ->
                                    writer.beginArray()
                                    var rowIndex = 0
                                    while (reader.hasNext()) {
                                        if ((rowIndex and 0xFF) == 0) checkActive()
                                        copyRowObjectStrict(reader, writer, seenRowKeys, isBooks, rowMeta)
                                        if (seenRowIds != null && dupRowIds != null) {
                                            val rowId = rowMeta.id
                                            if (rowId != null && !seenRowIds.add(rowId)) dupRowIds += rowId
                                        }
                                        if (isBooks) {
                                            val fmt = rowMeta.format
                                            val hash = rowMeta.fileHash
                                            val stable = (fmt == "FOLDER" && hash != null && FolderManifestCodec.validId(hash)) ||
                                                isAudioCollection(hash)
                                            if (!stable && rowMeta.exportedDigest == null) hasUnidentifiedBook = true
                                            if (booksSelected && fmt == "FOLDER" && hash != null && FolderManifestCodec.validId(hash)) {
                                                restoredFolderIds += hash
                                                folderIncomingIds[hash] = rowMeta.id
                                            }
                                        }
                                        rowIndex++
                                    }
                                    writer.endArray()
                                }
                                reader.endArray()
                                tableFiles[tableName] = tableFile
                                if (dupRowIds != null && dupRowIds.isNotEmpty()) ambiguousIds[tableName] = dupRowIds
                            }
                            reader.endObject()
                        } else {
                            reader.skipValue()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                if (reader.peek() != JsonToken.END_DOCUMENT) {
                    throw IOException("Invalid or ambiguous JSON; no data was applied")
                }
                return StagedRestoreManifest(
                    format = format,
                    version = version,
                    filesDir = filesDir,
                    settings = settings,
                    folderPositionRevisions = folderPositionRevisions,
                    invalidFolderPositions = invalidFolderPositions,
                    invalidFolderPositionItem = invalidFolderPositionItem,
                    tablesPresent = tablesPresent,
                    invalidTables = invalidTables,
                    tableFiles = tableFiles,
                    ambiguousIds = ambiguousIds,
                    restoredFolderIds = restoredFolderIds,
                    folderIncomingIds = folderIncomingIds,
                    hasUnidentifiedBook = hasUnidentifiedBook,
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IOException) {
                throw e
            } catch (e: IllegalStateException) {
                throw IOException("Invalid or ambiguous JSON; no data was applied", e)
            } catch (e: NumberFormatException) {
                throw IOException("Invalid or ambiguous JSON; no data was applied", e)
            } catch (e: CharacterCodingException) {
                throw IOException("Invalid or ambiguous JSON; no data was applied", e)
            }
        }

        private fun backupVersion(format: String?, version: Long?): Int {
            if (format != FORMAT) throw IOException("Not a Yomu backup")
            val v = version ?: 0L
            if (v !in 1L..VERSION.toLong()) {
                throw IOException(
                    if (v > VERSION) "This backup was made by a newer version of Yomu" else "This backup has an unknown format",
                )
            }
            return v.toInt()
        }

        private fun buildPreview(
            manifest: ParsedPreviewManifest,
            files: Int,
            bookFiles: Int,
            coverFiles: Int,
            bytes: Long,
            fingerprint: String,
        ): BackupPreview {
            val version = backupVersion(manifest.format, manifest.version)
            fun count(name: String) = manifest.tableCounts[name] ?: 0
            val categories = if (manifest.declaredCategories != null) {
                val parsed = manifest.declaredCategories.toMutableMap()
                // Older v2 archives hardcoded FILES = 0 in manifest; always reflect actual book/audio files in ZIP (A5).
                parsed[BackupCategory.FILES] = bookFiles
                parsed
            } else {
                // An older archive has no manifest: derive the same categories from its tables, so the dialog is the same.
                BackupCategory.entries.associateWith { category ->
                    when (category) {
                        BackupCategory.SETTINGS -> if (manifest.hasSettings) 1 else 0
                        BackupCategory.FILES -> bookFiles
                        else -> TABLES.filter { categoryOf(it) == category }.sumOf { count(it) }
                    }
                }
            }
            return BackupPreview(
                createdAt = manifest.createdAt,
                version = version,
                books = count("books"),
                highlights = count("highlights"),
                notes = count("notes"),
                bookmarks = count("bookmarks"),
                words = count("words"),
                files = files,
                bookFiles = bookFiles,
                coverFiles = coverFiles,
                bytes = bytes,
                hasSettings = manifest.hasSettings,
                categories = categories,
                sources = count("sources"),
                fingerprint = fingerprint,
            )
        }

        private fun sha256(file: File): String = file.inputStream().use { input ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }

        const val FORMAT = "yomu-backup"

        /** Version 2 adds the category manifest and the merge/replace choice; version 1 archives still restore. */
        const val VERSION = 2

        private const val BOOK_DIGEST = "contentSha256"
        private val BOOK_DIGEST_PATTERN = Regex("[0-9a-f]{64}")
        private val BOOK_FILE_PREFIXES = listOf("books/", "synced-books/", "downloads/books/", "audiobooks/")
        private val BOOK_REFERENCING_CATEGORIES = setOf(
            BackupCategory.BOOKS, BackupCategory.ANNOTATIONS, BackupCategory.WORDS,
            BackupCategory.CATALOG, BackupCategory.SESSIONS, BackupCategory.GLOSSARY,
        )
        private const val STREAM_BUFFER_BYTES = 64 * 1024
        private const val MAX_METADATA_BYTES = 128L * 1024 * 1024
        private const val MAX_FILE_ENTRIES = 100_000
        private const val MAX_ARCHIVE_ENTRIES = 200_000
        private const val MAX_TOTAL_FILES_BYTES = 16L * 1024 * 1024 * 1024

        /** A pre-view copies a picked document to a temp file up to this size; larger archives are streamed. */
        private const val PREVIEW_COPY_LIMIT = 512L * 1024 * 1024

        /** Tables of a category; files and settings travel outside the table dump. */
        fun categoryOf(table: String): BackupCategory = when (table) {
            "books", "authors", "book_authors", "series", "collections", "book_collections", "tags", "book_tags",
            "reading_progress", "chapter_progress", "rating_tiers", "work_ratings",
            -> BackupCategory.BOOKS
            "bookmarks", "highlights", "notes" -> BackupCategory.ANNOTATIONS
            "words" -> BackupCategory.WORDS
            "glossary_entries" -> BackupCategory.GLOSSARY
            "sources", "catalog_items", "chapters", "catalog_collections", "extension_repos", "lookup_history",
            "tracks", "audio_subscriptions", "remote_book_bindings",
            "rec_tag_preferences", "rec_hidden_works", "rec_source_selection", "rec_manual_editions", "rec_tier_weights",
            -> BackupCategory.CATALOG
            "reading_sessions" -> BackupCategory.SESSIONS
            else -> BackupCategory.BOOKS
        }

        /** Columns that identify a row across independently created libraries; null = the table has no stable key. */
        private val IDENTITY = mapOf(
            "books" to listOf("fileHash", "uri"),
            "authors" to listOf("name"),
            "series" to listOf("name"),
            "tags" to listOf("name"),
            "collections" to listOf("kind", "name"),
            "catalog_items" to listOf("sourceId", "url"),
            "words" to listOf("normalized", "lang"),
            "chapters" to listOf("itemId", "url"),
            "bookmarks" to listOf("bookId", "createdAt"),
            "highlights" to listOf("bookId", "chapter", "createdAt", "text"),
            "notes" to listOf("bookId", "createdAt"),
            "glossary_entries" to listOf("bookId", "normalized", "kind"),
            "audio_subscriptions" to listOf("feedUrl"),
            "remote_book_bindings" to listOf("sourceId", "remoteItemId"),
            "rating_tiers" to listOf("name"),
            "work_ratings" to listOf("workKey"),
            "rec_tag_preferences" to listOf("tagKey"),
            "rec_hidden_works" to listOf("workIdentity"),
            "rec_source_selection" to listOf("sourceId"),
            "rec_manual_editions" to listOf("workIdentity"),
            "rec_tier_weights" to listOf("tierId"),
        )

        /** Columns that hold a primary key of another table. */
        private val REFERENCES = mapOf(
            "books" to mapOf("seriesId" to "series"),
            "book_authors" to mapOf("bookId" to "books", "authorId" to "authors"),
            "book_collections" to mapOf("bookId" to "books", "collectionId" to "collections"),
            "book_tags" to mapOf("bookId" to "books", "tagId" to "tags"),
            "catalog_collections" to mapOf("itemId" to "catalog_items", "collectionId" to "collections"),
            "reading_progress" to mapOf("bookId" to "books"),
            "chapter_progress" to mapOf("bookId" to "books"),
            "bookmarks" to mapOf("bookId" to "books"),
            "highlights" to mapOf("bookId" to "books"),
            "notes" to mapOf("bookId" to "books", "highlightId" to "highlights"),
            "words" to mapOf("bookId" to "books"),
            "glossary_entries" to mapOf("bookId" to "books"),
            "reading_sessions" to mapOf("bookId" to "books", "catalogItemId" to "catalog_items"),
            "chapters" to mapOf("itemId" to "catalog_items"),
            "tracks" to mapOf("itemId" to "catalog_items", "bookId" to "books"),
            "downloads" to mapOf("chapterId" to "chapters", "itemId" to "catalog_items", "sourceId" to "sources"),
            "audio_subscriptions" to mapOf("bookId" to "books"),
            "remote_book_bindings" to mapOf("bookId" to "books"),
            "work_ratings" to mapOf("tierId" to "rating_tiers", "bookId" to "books", "catalogItemId" to "catalog_items"),
            "rec_tier_weights" to mapOf("tierId" to "rating_tiers"),
        )

        val TABLES = listOf(
            "books", "authors", "book_authors", "series", "collections", "book_collections", "tags", "book_tags",
            "reading_progress", "chapter_progress", "bookmarks", "highlights", "notes", "words", "glossary_entries",
            "sources", "catalog_items", "chapters", "catalog_collections", "reading_sessions", "extension_repos",
            "lookup_history", "tracks", "audio_subscriptions", "remote_book_bindings",
            "rating_tiers", "work_ratings",
            "rec_tag_preferences", "rec_hidden_works", "rec_source_selection", "rec_manual_editions", "rec_tier_weights",
        )
    }
}

/** Only update local paths. Preserve titles, remote URLs and unknown fields from newer backups. */
internal fun relocateAudioManifest(staged: File, oldRoot: String, newRoot: String) {
    val limit = AudiobookStore.MAX_MANIFEST_BYTES
    val codec = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    val text = staged.inputStream().use { it.readBounded(limit).decodeToString(throwOnInvalidSequence = true) }
    val root = codec.parseToJsonElement(text).jsonObject
    codec.decodeFromString<AudiobookManifest>(text)
    val tracks = root.getValue("tracks") as JsonArray
    val updated = JsonArray(tracks.map { element ->
        JsonObject(element.jsonObject.mapValues { (key, value) ->
            if (key != "file" && key != "uri") return@mapValues value
            val path = value.jsonPrimitive.content
            val prefix = listOf("", "file://", "file:").firstOrNull { path.startsWith(it + oldRoot + "/") }
                ?: return@mapValues value
            JsonPrimitive(prefix + newRoot + path.removePrefix(prefix + oldRoot))
        })
    })
    if (updated == tracks) return
    val bytes = JsonObject(root + ("tracks" to updated)).toString().encodeToByteArray()
    if (bytes.size > limit) throw IOException("Relocated audiobook manifest is too large")
    publishFile(staged) { it.writeBytes(bytes) }
}
