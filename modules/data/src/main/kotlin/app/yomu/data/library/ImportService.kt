package app.yomu.data.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.withTransaction
import app.yomu.core.common.AppError
import app.yomu.core.common.Files
import app.yomu.core.database.BookEntity
import app.yomu.core.datastore.AppSettings
import app.yomu.data.audio.AudiobookStore
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.backup.FolderEntry
import app.yomu.data.backup.FolderManifestCodec
import app.yomu.data.backup.FolderRevisionCommit
import app.yomu.data.backup.BookFileSync
import app.yomu.data.backup.Digest
import app.yomu.data.backup.FolderSnapshot
import app.yomu.data.book.Containers
import app.yomu.data.format.FormatDetector
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.data.repository.authorsToText
import app.yomu.data.repository.findByHash
import app.yomu.data.repository.findByUri
import app.yomu.data.repository.setFileUri
import app.yomu.data.repository.sortTitle
import app.yomu.data.repository.urisInFolder
import app.yomu.domain.model.AudioFiles
import app.yomu.domain.model.AudiobookManifest
import app.yomu.domain.model.Book
import app.yomu.domain.model.BookFormat
import app.yomu.domain.library.ScanFolderResult
import app.yomu.domain.model.ReadingStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

sealed interface ImportOutcome {
    val name: String
    data class Added(override val name: String, val bookId: Long) : ImportOutcome
    data class Duplicate(override val name: String, val bookId: Long) : ImportOutcome
    data class Failed(override val name: String, val error: Throwable) : ImportOutcome
}

data class ImportProgress(val done: Int, val total: Int, val current: String?) {
    val running: Boolean get() = done < total
}

/** Tree depth is bounded by SafTree. Avoid rescanning every page for each chapter. */
internal fun leafImageFolders(paths: Set<String>): List<String> {
    val parents = hashSetOf<String>()
    for (path in paths) {
        var slash = path.indexOf('/')
        while (slash >= 0) {
            parents.add(path.substring(0, slash))
            slash = path.indexOf('/', slash + 1)
        }
    }
    return paths.filterNot { it in parents }
}

/** Imports documents into the library: format detection, de-duplication, copy or SAF link, metadata and covers. */
class ImportService(
    private val context: Context,
    private val books: BookRepositoryImpl,
    private val settings: AppSettings,
    private val covers: CoverStore,
    // Only folder and ZIP imports use it, never the network: tests may leave the default.
    private val audio: AudiobookStore =
        AudiobookStore(context, books, { okhttp3.OkHttpClient() }, YouTubeClient { okhttp3.OkHttpClient() }),
) {
    private val mutex = Mutex()
    // A pull-to-refresh can overlap the scheduled scan. Read known URIs and the shared skip
    // cache only after the preceding scan commits. import() itself takes the separate write lock.
    private val scanMutex = Mutex()
    private val _progress = MutableStateFlow(ImportProgress(0, 0, null))
    val progress: StateFlow<ImportProgress> = _progress.asStateFlow()

    private val booksDir: File get() = File(context.filesDir, "books").also { it.mkdirs() }

    suspend fun import(uris: List<Uri>, link: Boolean? = null, scanFolder: String? = null): List<ImportOutcome> =
        importBatch(uris, link, scanFolder, null)

    private suspend fun importBatch(
        uris: List<Uri>,
        link: Boolean?,
        scanFolder: String?,
        scannedNames: List<String>?,
    ): List<ImportOutcome> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val asLink = link ?: (settings.importMode.get() == "LINK")
            val out = mutableListOf<ImportOutcome>()
            _progress.value = ImportProgress(0, uris.size, null)
            try {
                // When the reader manually picks 2+ audio files at once, combine them into one multi-track audiobook
                // instead of cluttering the library with separate single-track entries.
                // SAF already returned names during the tree walk. A second provider query per book
                // also races renames between discovery and the format check.
                val names = scannedNames ?: if (scanFolder == null && uris.size >= 2) {
                    uris.map { uri ->
                        currentCoroutineContext().ensureActive()
                        Files.displayName(context, uri) ?: uri.lastPathSegment ?: "file"
                    }
                } else null
                if (scanFolder == null && names != null) {
                    if (names.all { AudioFiles.isAudio(it) }) {
                        val named = names.zip(uris)
                        val bookTitle = deriveMultiAudioTitle(named.map { it.first })
                        _progress.value = ImportProgress(0, uris.size, bookTitle)
                        val combined = try {
                            audio.addFiles(named, bookTitle)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.w(e, "Combining audio files failed for $bookTitle")
                            ImportOutcome.Failed(bookTitle, e)
                        }
                        out += combined
                        return@withContext out
                    }
                }
                uris.forEachIndexed { i, uri ->
                    currentCoroutineContext().ensureActive()
                    val name = names?.get(i) ?: Files.displayName(context, uri) ?: uri.lastPathSegment ?: "file"
                    _progress.value = ImportProgress(i, uris.size, name)
                    out += try {
                        importOne(uri, name, asLink, scanFolder, null)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.w(e, "Import failed for $name")
                        ImportOutcome.Failed(name, e)
                    }
                }
            } finally {
                _progress.value = ImportProgress(out.size, out.size, null)
            }
            out
        }
    }

    /** Imports an image folder (comic) picked as a tree or found by the scanner. */
    suspend fun importFolder(uri: Uri, name: String, scanFolder: String? = null): ImportOutcome = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                if (isAudioFolder(uri)) return@runCatching audio.addFolder(uri, name, linked = uri.scheme != "file", scanFolder = scanFolder)
                // Keep existing imports unchanged when file sync is off. When enabled, a new
                // folder receives a stable identity and a baseline before it can be read.
                if (!settings.syncBookFiles.get()) importOne(uri, name, true, scanFolder, BookFormat.FOLDER)
                else {
                    val existing = books.findByUri(uri.toString())
                    if (existing != null) ImportOutcome.Duplicate(name, existing)
                    else {
                        val id = "folder:${java.util.UUID.randomUUID()}"
                        val revision = FolderSnapshot.snapshot(context, uri, id, name)
                        importOne(uri, name, true, scanFolder, BookFormat.FOLDER, folderIdentity = id, initialFolderRevision = revision)
                    }
                }
            }.getOrElse { if (it is CancellationException) throw it else ImportOutcome.Failed(name, it) }
        }
    }

    /** Imports a file that already lives in app storage (downloads). */
    suspend fun importLocalFile(file: File, displayName: String = file.name): ImportOutcome = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching { importOne(Uri.fromFile(file), displayName, false, null, null, alreadyLocal = true) }
                .getOrElse { if (it is CancellationException) throw it else ImportOutcome.Failed(displayName, it) }
        }
    }

    /** Imports bytes verified against the identity assigned by the remote index. */
    internal suspend fun importSyncedFile(file: File, displayName: String, hash: String, digest: Digest): ImportOutcome = withContext(Dispatchers.IO) {
        mutex.withLock {
            importOne(Uri.fromFile(file), displayName, false, null, null, alreadyLocal = true, remoteFile = hash to digest)
        }
    }

    /** Imports a fully verified private image folder with its cross-device identity. */
    internal suspend fun importSyncedFolder(folder: File, id: String, displayName: String): ImportOutcome = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!folder.isDirectory || !FolderManifestCodec.validId(id))
                return@withLock ImportOutcome.Failed(displayName, java.io.IOException("Invalid synced folder"))
            runCatching {
                val uri = Uri.fromFile(folder)
                val revision = FolderSnapshot.snapshot(context, uri, id, displayName)
                importOne(uri, displayName, false, null, BookFormat.FOLDER, alreadyLocal = true, folderIdentity = id, initialFolderRevision = revision)
            }
                .getOrElse { if (it is CancellationException) throw it else ImportOutcome.Failed(displayName, it) }
        }
    }

    /**
     * A downloaded [file] turned out to be a copy of library book [bookId]. If that book lost its file (deleted,
     * moved, permission revoked), the book takes over [file] and the path is returned; otherwise [file] is deleted
     * and the existing path returned. Reading progress, notes and settings of the book are kept either way.
     */
    suspend fun adoptFileForDuplicate(bookId: Long, file: File): String? = withContext(Dispatchers.IO) {
        val existing = books.getBook(bookId) ?: return@withContext null
        val uri = Uri.parse(existing.uri)
        val alive = runCatching { Files.open(context, uri).use { it.read() >= 0 } }.getOrDefault(false)
        if (alive) {
            if (uri.scheme == "file" && File(uri.path.orEmpty()).canonicalPath == file.canonicalPath) return@withContext file.path
            file.delete()
            return@withContext uri.path ?: existing.uri
        }
        books.setFileUri(bookId, Uri.fromFile(file).toString(), isLinked = false)
        file.path
    }

    private suspend fun importOne(
        uri: Uri,
        name: String,
        link: Boolean,
        scanFolder: String?,
        forced: BookFormat?,
        alreadyLocal: Boolean = false,
        folderIdentity: String? = null,
        initialFolderRevision: FolderEntry? = null,
        remoteFile: Pair<String, Digest>? = null,
    ): ImportOutcome {
        val format = forced ?: run {
            val header = Files.open(context, uri).use { input ->
                val buf = ByteArray(FormatDetector.HEADER_SIZE)
                val n = input.read(buf).coerceAtLeast(0)
                buf.copyOf(n)
            }
            FormatDetector.detect(header, name)
        }
        if (format == BookFormat.UNKNOWN) throw AppError.UnsupportedFormat(FormatDetector.extension(name).ifEmpty { "?" })
        if (format == BookFormat.CBZ && forced == null) importAudioZip(uri, name, alreadyLocal)?.let { return it }
        books.findByUri(uri.toString())?.let { return ImportOutcome.Duplicate(name, it) }
        val digest = if (format == BookFormat.FOLDER) null else remoteFile?.second ?: digestFile(uri)
        val size = digest?.size ?: 0L
        val hash = when {
            digest == null -> (folderIdentity ?: "dir:$uri").also { key ->
                books.findByHash(key)?.let { return ImportOutcome.Duplicate(name, it) }
            }
            remoteFile != null -> remoteFile.first.also { key ->
                val existing = books.rawDb().books().byHash(key)
                if (existing != null) {
                    val local = digestIfAvailable(Uri.parse(existing.uri))
                    if (local != null && local.sha256 != digest.sha256) throw java.io.IOException("Different book bytes for the same sync identity")
                    return ImportOutcome.Duplicate(name, existing.id)
                }
            }
            else -> {
                books.findByHash(digest.collisionHash)?.let { return ImportOutcome.Duplicate(name, it) }
                val legacy = books.rawDb().books().byHash(digest.bookHash)
                if (legacy != null && digestIfAvailable(Uri.parse(legacy.uri))?.sha256 == digest.sha256) {
                    return ImportOutcome.Duplicate(name, legacy.id)
                }
                if (legacy == null) digest.bookHash else digest.collisionHash
            }
        }

        val storedUri: Uri
        val isLinked: Boolean
        if (alreadyLocal || format == BookFormat.FOLDER || link) {
            if (!alreadyLocal) takePermission(uri)
            storedUri = uri
            isLinked = !alreadyLocal
        } else {
            val dest = unique(File(booksDir, Files.sanitize(name)))
            var verified = false
            try {
                val coroutine = currentCoroutineContext()
                Files.open(context, uri).use { input ->
                    dest.outputStream().use { output ->
                        val buffer = ByteArray(Files.BUFFER)
                        while (true) {
                            coroutine.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                    }
                }
                val copied = digestFile(Uri.fromFile(dest))
                if (digest == null || copied.size != digest.size || copied.sha256 != digest.sha256) {
                    throw AppError.CorruptedFile("Book contents changed during import")
                }
                verified = true
            } catch (e: java.io.IOException) {
                if (e.message?.contains("ENOSPC") == true) throw AppError.NoSpace()
                throw e
            } finally {
                if (!verified) dest.delete()
            }
            storedUri = Uri.fromFile(dest)
            isLinked = false
        }
        val copiedFile = if (!isLinked && !alreadyLocal) storedUri.path?.let(::File) else null
        var committed = false
        try {
            currentCoroutineContext().ensureActive()
            val meta = try {
                MetadataExtractor.extract(context, storedUri, format, name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppError) {
                throw e
            } catch (e: Exception) {
                throw AppError.CorruptedFile(e.message, e)
            }
            currentCoroutineContext().ensureActive()
            val entity = BookEntity(
                title = meta.title,
                sortTitle = sortTitle(meta.title),
                authorsText = authorsToText(meta.authors),
                seriesName = meta.series,
                seriesId = null,
                seriesIndex = meta.seriesIndex,
                language = meta.language,
                description = meta.description,
                publisher = meta.publisher,
                format = format.name,
                uri = storedUri.toString(),
                isLinked = isLinked,
                fileSize = if (size > 0) size else 0,
                fileHash = hash,
                coverPath = null,
                status = ReadingStatus.NEW.name,
                isManga = format.isComic || meta.isManga,
                addedAt = System.currentTimeMillis(),
                lastReadAt = null,
                progress = 0f,
                readerSettingsJson = if (meta.rtl) RTL_SETTINGS else null,
                scanFolder = scanFolder,
                uploadDate = meta.uploadDate,
            )
            val id = if (initialFolderRevision == null) books.insert(entity, meta.authors, meta.subjects.take(5))
            else books.rawDb().withTransaction {
                val inserted = books.insert(entity, meta.authors, meta.subjects.take(5))
                FolderRevisionCommit.initializeLocal(books.rawDb(), inserted, initialFolderRevision)
                inserted
            }
            committed = true
            meta.cover?.let { books.setCover(id, it) }
            meta.converted?.let { converted ->
                runCatching { converted.builder.writeTo(BookFiles.convertedFile(context, id), java.util.zip.Deflater.BEST_SPEED) }.onFailure { Timber.w(it, "Conversion cache failed") }
            }
            return ImportOutcome.Added(name, id)
        } finally {
            // Cancelled or failed before the book was saved: no orphan copy stays in the library folder.
            if (!committed) copiedFile?.delete()
        }
    }

    /** Sets a fallback cover (e.g. from a catalog card) atomically only when the book has no valid local cover yet. */
    suspend fun setFallbackCoverIfMissing(bookId: Long, bytes: ByteArray): Boolean =
        books.setCoverIfMissing(bookId, bytes) != null

    private suspend fun digestFile(uri: Uri): Digest {
        val coroutine = currentCoroutineContext()
        return Files.open(context, uri).use { BookFileSync.digest(it, coroutine::ensureActive) }
    }

    private suspend fun digestIfAvailable(uri: Uri): Digest? = try {
        digestFile(uri)
    } catch (_: java.io.IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun takePermission(uri: Uri) {
        if (uri.scheme != "content") return
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    /** A folder is an audiobook when it holds audio files and no more images than those (a cover is fine). */
    private fun isAudioFolder(uri: Uri): Boolean {
        val tracks = runCatching { audio.listFolder(uri) }.getOrDefault(emptyList())
        if (tracks.isEmpty()) return false
        val images = runCatching { FolderSnapshot.enumerate(context, uri).size }.getOrDefault(0)
        return images <= tracks.size
    }

    /** A ZIP of audio files becomes a folder audiobook in app storage; null for any other ZIP (a comic). */
    private suspend fun importAudioZip(uri: Uri, name: String, alreadyLocal: Boolean): ImportOutcome? {
        val entries = runCatching { Containers.open(context, uri, BookFormat.CBZ).use { it.entries } }.getOrNull() ?: return null
        if (!AudiobookStore.isAudioZip(entries)) return null
        val local = uri.takeIf { it.scheme == "file" }?.path?.let(::File)
        val zip = local ?: File(context.cacheDir, "audiozip/${System.nanoTime()}.zip").also { Files.copy(context, uri, it) }
        try {
            return audio.addZip(zip, name)
        } finally {
            // A downloaded ZIP is not kept next to its unpacked tracks; a user's own file is never touched.
            if (local == null || alreadyLocal) zip.delete()
        }
    }

    private fun unique(file: File): File {
        if (!file.exists()) return file
        val base = file.nameWithoutExtension
        val ext = file.extension
        var i = 1
        while (true) {
            val f = File(file.parentFile, "$base ($i)" + if (ext.isNotEmpty()) ".$ext" else "")
            if (!f.exists()) return f
            i++
        }
    }

    /**
     * Scans one SAF tree and never throws for a folder that is temporarily away: a revoked grant or an unplugged card
     * comes back as [ScanFolderResult.unavailable] with the outcomes that were possible, so the caller can report it
     * instead of silently treating it as "nothing new".
     */
    suspend fun scanFolder(uri: Uri, name: String? = null): FolderScan {
        val label = name ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { uri.toString() }
        return try {
            val outcomes = scanTree(uri)
            FolderScan(
                ScanFolderResult(uri = uri.toString(), name = label, added = outcomes.count { it is ImportOutcome.Added }),
                outcomes,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            FolderScan(
                ScanFolderResult(
                    uri = uri.toString(),
                    name = label,
                    unavailable = true,
                    reason = e.message?.take(200) ?: e.javaClass.simpleName,
                ),
                emptyList(),
            )
        }
    }

    /** Scans a SAF folder tree: new documents are linked, folders with only images become comics. */
    suspend fun scanTree(treeUri: Uri): List<ImportOutcome> = scanMutex.withLock {
        scanTreeLocked(treeUri)
    }

    private suspend fun scanTreeLocked(treeUri: Uri): List<ImportOutcome> = withContext(Dispatchers.IO) {
        val files = SafTree.walk(context, treeUri, requireRoot = true) { ensureActive() }
        val directories = files.filter { it.isDirectory }.associateBy { it.path }
        val known = books.urisInFolder(treeUri.toString()).toSet()
        val skipCache = loadScanSkipCache()
        var skipCacheChanged = false
        // Folders with several audio files are audiobooks: their tracks are not separate books.
        val audioDirs = files.asSequence().filter { !it.isDirectory && AudioFiles.isAudio(it.name) }
            .groupingBy { it.path.substringBeforeLast('/', "") }.eachCount()
            .filter { (dir, tracks) -> dir.isNotEmpty() && tracks >= 2 }.keys
        val supported = files.filter { f ->
            if (f.isDirectory) return@filter false
            val ext = FormatDetector.extension(f.name)
            if (ext !in SUPPORTED_EXT) return@filter false
            val uriStr = f.uri.toString()
            if (uriStr in known) return@filter false
            if (AudioFiles.isAudio(f.name) && f.path.substringBeforeLast('/', "") in audioDirs) return@filter false
            // Skip previously seen duplicate/corrupt files whose size and mtime haven't changed.
            val stamp = "${f.size}:${f.lastModified}"
            skipCache[uriStr] != stamp
        }
        val out = mutableListOf<ImportOutcome>()
        if (supported.isNotEmpty()) {
            val outcomes = importBatch(
                supported.map { it.uri }, link = true, scanFolder = treeUri.toString(),
                scannedNames = supported.map { it.name },
            )
            out += outcomes
            outcomes.forEachIndexed { idx, outcome ->
                val f = supported.getOrNull(idx) ?: return@forEachIndexed
                if (outcome is ImportOutcome.Duplicate || outcome is ImportOutcome.Failed) {
                    skipCache[f.uri.toString()] = "${f.size}:${f.lastModified}"
                    skipCacheChanged = true
                }
            }
        }
        if (skipCacheChanged) saveScanSkipCache(skipCache)
        audioDirs.forEach { dirPath ->
            ensureActive()
            val dir = directories[dirPath] ?: return@forEach
            if (dir.uri.toString() in known) return@forEach
            out += mutex.withLock {
                runCatching { audio.addFolder(dir.uri, dir.name, linked = true, scanFolder = treeUri.toString()) }
                    .getOrElse { if (it is CancellationException) throw it else ImportOutcome.Failed(dir.name, it) }
            }
        }
        val imageDirs = files.asSequence().filter { !it.isDirectory && FormatDetector.isImage(it.name) }
            .groupingBy { it.path.substringBeforeLast('/', "") }.eachCount()
            .filter { (dir, imgs) -> dir in directories && dir.isNotEmpty() && imgs >= 3 && dir !in audioDirs }
        leafImageFolders(imageDirs.keys).forEach { dirPath ->
            ensureActive()
            val dir = directories.getValue(dirPath)
            if (dir.uri.toString() in known) return@forEach
            out += importFolder(dir.uri, dir.name, treeUri.toString())
        }
        out
    }

    private fun scanSkipCacheFile(): File = File(context.filesDir, "scan-skip-cache.tsv")

    private fun loadScanSkipCache(): MutableMap<String, String> {
        val file = scanSkipCacheFile()
        if (!file.isFile) return LinkedHashMap()
        val map = LinkedHashMap<String, String>()
        runCatching {
            file.forEachLine { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) map[line.substring(0, tab)] = line.substring(tab + 1)
            }
        }
        return map
    }

    private fun saveScanSkipCache(map: Map<String, String>) {
        runCatching {
            val trimmed = if (map.size > 4000) map.entries.toList().takeLast(4000) else map.entries.toList()
            val file = scanSkipCacheFile()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.bufferedWriter().use { w ->
                for ((k, v) in trimmed) {
                    w.write(k)
                    w.write('\t'.code)
                    w.write(v)
                    w.newLine()
                }
            }
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        val SUPPORTED_EXT = setOf(
            "epub", "pdf", "cbz", "cbr", "cb7", "cbt", "zip", "rar", "7z", "tar",
            "fb2", "fb2.zip", "txt", "md", "markdown", "mdown", "mkd",
            "html", "htm", "xhtml", "docx", "odt", "rtf", "mobi", "azw3", "azw", "prc",
        ) + AudioFiles.EXTENSIONS + AudiobookManifest.EXTENSION
        const val RTL_SETTINGS = "{\"manga\":{\"direction\":\"RTL\"}}"

        /** Derives an audiobook title from a set of picked audio filenames (common prefix or first filename). */
        internal fun deriveMultiAudioTitle(names: List<String>): String {
            val stems = names.map { it.substringBeforeLast('.').trim() }.filter { it.isNotEmpty() }
            if (stems.isEmpty()) return "Audiobook"
            val first = stems.first()
            var prefixLen = first.length
            for (s in stems.drop(1)) {
                prefixLen = minOf(prefixLen, s.length)
                var i = 0
                while (i < prefixLen && first[i].equals(s[i], ignoreCase = true)) i++
                prefixLen = i
            }
            val common = first.substring(0, prefixLen).trimEnd(' ', '-', '_', '.', '0', '1', '2', '3', '4', '5', '6', '7', '8', '9')
            return if (common.length >= 3) common else first
        }
    }
}

/** Resolves the file used by the readers: converted formats are cached as EPUB. */
object BookFiles {
    /** Bump when a converter's output changes; old conversions are rebuilt once. v2: a Word file is one document. */
    private const val CONVERTER_VERSION = 2

    fun convertedFile(context: Context, bookId: Long): File =
        File(context.filesDir, "converted/v$CONVERTER_VERSION/$bookId.epub")

    suspend fun readingUri(context: Context, book: Book): Uri = withContext(Dispatchers.IO) {
        val uri = Uri.parse(book.uri)
        when (book.format) {
            BookFormat.FB2, BookFormat.TXT, BookFormat.MD, BookFormat.HTML, BookFormat.DOCX, BookFormat.ODT, BookFormat.RTF, BookFormat.MOBI -> {
                val file = convertedFile(context, book.id)
                if (!file.exists()) {
                    // Conversions of older versions are obsolete: a Word document used to be cut into chapters.
                    File(context.filesDir, "converted").listFiles()
                        ?.filter { it.isFile && it.extension.equals("epub", ignoreCase = true) }
                        ?.forEach { it.delete() }
                    val name = Files.displayName(context, uri) ?: "book.${book.format.extensions.firstOrNull().orEmpty()}"
                    val converted = MetadataExtractor.convert(context, uri, book.format, name) ?: throw AppError.UnsupportedFormat(book.format.name)
                    converted.builder.writeTo(file, java.util.zip.Deflater.BEST_SPEED)
                }
                Uri.fromFile(file)
            }
            else -> uri
        }
    }

    /** Format of the document returned by [readingUri]. */
    fun readingFormat(book: Book): BookFormat = when (book.format) {
        BookFormat.FB2, BookFormat.TXT, BookFormat.MD, BookFormat.HTML, BookFormat.DOCX, BookFormat.ODT, BookFormat.RTF, BookFormat.MOBI -> BookFormat.EPUB
        else -> book.format
    }

    /** Drops conversions and rendered pages of a book whose file changed (a new version, an editor save). */
    fun invalidate(context: Context, bookId: Long) {
        convertedFile(context, bookId).delete()
        File(context.filesDir, "converted/$bookId.epub").delete()
        File(context.cacheDir, "book-html/$bookId.html").delete()
        File(context.cacheDir, "book-html/$bookId.stamp").delete()
        File(context.cacheDir, "pages/book_$bookId").deleteRecursively()
    }
}
