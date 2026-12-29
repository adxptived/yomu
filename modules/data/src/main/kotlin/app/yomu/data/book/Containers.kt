package app.yomu.data.book

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.OutputStream
import androidx.documentfile.provider.DocumentFile
import app.yomu.core.common.AppError
import app.yomu.core.common.Files
import app.yomu.data.backup.FolderSnapshot
import app.yomu.data.format.FormatDetector
import app.yomu.data.format.NaturalOrder
import app.yomu.data.importing.ImportBudget
import app.yomu.data.importing.ImportLimits
import app.yomu.data.importing.collectBounded
import app.yomu.data.importing.copyToBudgeted
import app.yomu.data.importing.readBounded
import app.yomu.domain.model.BookFormat
import com.github.junrar.Archive
import com.github.junrar.exception.RarException
import com.github.junrar.rarfile.FileHeader
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarFile
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.IOException

/** Read only access to the files of a book: a ZIP based EPUB/CBZ, a RAR or 7z archive, or a folder. */
interface ResourceContainer : Closeable {
    val entries: List<String>
    fun open(path: String): InputStream?
    fun read(path: String): ByteArray? = open(path)?.use { it.readBounded(MAX_CONTAINER_ENTRY_BYTES) }
    fun copyTo(path: String, output: OutputStream, budget: ImportBudget): Boolean {
        val input = open(path) ?: return false
        input.use { it.copyToBudgeted(output, budget) }
        return true
    }
    fun exists(path: String): Boolean = path in entrySet
    val entrySet: Set<String>
    fun size(path: String): Long = -1
}

class ZipContainer private constructor(private val zip: ZipFile, private val extra: Closeable?) : ResourceContainer {
    private val map: Map<String, ZipArchiveEntry> = buildMap {
        for (e in zip.entries) {
            if (e.isDirectory) continue
            val normalized = e.name.replace('\\', '/')
            var key = normalized
            var dup = 1
            while (containsKey(key)) {
                val dot = normalized.lastIndexOf('.')
                key = if (dot > normalized.lastIndexOf('/')) {
                    "${normalized.substring(0, dot)}_$dup${normalized.substring(dot)}"
                } else {
                    "${normalized}_$dup"
                }
                dup++
            }
            put(key, e)
        }
    }
    private val lowerMap: Map<String, ZipArchiveEntry> = map.mapKeys { it.key.lowercase() }
    override val entries: List<String> = map.keys.toList()
    override val entrySet: Set<String> = map.keys

    private fun entry(path: String) = map[path] ?: map[path.removePrefix("/")] ?: lowerMap[path.lowercase().removePrefix("/")]

    override fun open(path: String): InputStream? = entry(path)?.let { zip.getInputStream(it) }
    override fun exists(path: String): Boolean = entry(path) != null
    override fun size(path: String): Long = entry(path)?.size ?: -1

    override fun close() {
        runCatching { zip.close() }
        runCatching { extra?.close() }
    }

    companion object {
        fun open(file: File): ZipContainer = ZipContainer(ZipFile.builder().setFile(file).get(), null)

        fun open(pfd: ParcelFileDescriptor): ZipContainer {
            val stream = FileInputStream(pfd.fileDescriptor)
            return try {
                val zip = ZipFile.builder().setSeekableByteChannel(stream.channel).get()
                ZipContainer(zip) { stream.close(); pfd.close() }
            } catch (t: Throwable) {
                runCatching { stream.close() }
                runCatching { pfd.close() }
                throw t
            }
        }
    }
}

class RarContainer(file: File, private val deleteOnClose: Boolean) : ResourceContainer {
    private val file = file
    private val archive = Archive(file)
    private val headers: Map<String, FileHeader> = archive.fileHeaders.filter { !it.isDirectory }.associateBy { it.fileName.replace('\\', '/') }
    override val entries: List<String> = headers.keys.toList()
    override val entrySet: Set<String> = headers.keys

    override fun open(path: String): InputStream? = read(path)?.let(::ByteArrayInputStream)

    override fun read(path: String): ByteArray? {
        val h = headers[path] ?: return null
        if (h.fullUnpackSize > MAX_CONTAINER_ENTRY_BYTES) {
            throw AppError.ImportTooLarge(AppError.ImportTooLarge.Kind.BYTES, MAX_CONTAINER_ENTRY_BYTES)
        }
        return try {
            synchronized(archive) { collectBounded(MAX_CONTAINER_ENTRY_BYTES) { archive.extractFile(h, it) } }
        } catch (error: RarException) {
            throw (error.cause as? AppError.ImportTooLarge ?: error)
        }
    }

    override fun size(path: String): Long = headers[path]?.fullUnpackSize ?: -1

    override fun copyTo(path: String, output: OutputStream, budget: ImportBudget): Boolean {
        val header = headers[path] ?: return false
        val counted = object : OutputStream() {
            override fun write(value: Int) {
                budget.count(1)
                output.write(value)
            }

            override fun write(buffer: ByteArray, offset: Int, length: Int) {
                budget.count(length)
                output.write(buffer, offset, length)
            }
        }
        try {
            synchronized(archive) { archive.extractFile(header, counted) }
        } catch (error: RarException) {
            throw (error.cause as? AppError.ImportTooLarge ?: error)
        }
        return true
    }

    override fun close() {
        runCatching { archive.close() }
        if (deleteOnClose) file.delete()
    }
}

class SevenZContainer private constructor(private val sevenZ: SevenZFile, private val extra: Closeable?) : ResourceContainer {
    private val map: Map<String, SevenZArchiveEntry> = sevenZ.entries.filter { !it.isDirectory }.associateBy { it.name.replace('\\', '/') }
    override val entries: List<String> = map.keys.toList()
    override val entrySet: Set<String> = map.keys

    override fun open(path: String): InputStream? = read(path)?.let(::ByteArrayInputStream)

    override fun read(path: String): ByteArray? {
        val e = map[path] ?: return null
        if (e.size > MAX_CONTAINER_ENTRY_BYTES) {
            throw AppError.ImportTooLarge(AppError.ImportTooLarge.Kind.BYTES, MAX_CONTAINER_ENTRY_BYTES)
        }
        return synchronized(sevenZ) { sevenZ.getInputStream(e).use { it.readBounded(MAX_CONTAINER_ENTRY_BYTES) } }
    }

    override fun size(path: String): Long = map[path]?.size ?: -1

    override fun copyTo(path: String, output: OutputStream, budget: ImportBudget): Boolean {
        val entry = map[path] ?: return false
        synchronized(sevenZ) { sevenZ.getInputStream(entry).use { it.copyToBudgeted(output, budget) } }
        return true
    }

    override fun close() {
        synchronized(sevenZ) {
            runCatching { sevenZ.close() }
            runCatching { extra?.close() }
        }
    }

    companion object {
        fun open(pfd: ParcelFileDescriptor): SevenZContainer {
            val stream = FileInputStream(pfd.fileDescriptor)
            return try {
                SevenZContainer(SevenZFile.builder().setSeekableByteChannel(stream.channel).get()) { stream.close(); pfd.close() }
            } catch (t: Throwable) {
                runCatching { stream.close() }
                runCatching { pfd.close() }
                throw t
            }
        }

        fun open(file: File): SevenZContainer = SevenZContainer(SevenZFile.builder().setFile(file).get(), null)
    }
}

/** A TAR comic archive (`.cbt`, `.tar`). */
class TarContainer private constructor(private val tar: TarFile, private val extra: Closeable?) : ResourceContainer {
    private val map: Map<String, TarArchiveEntry> = tar.entries.filter { !it.isDirectory }.associateBy { it.name.removePrefix("./") }
    override val entries: List<String> = map.keys.toList()
    override val entrySet: Set<String> = map.keys

    override fun open(path: String): InputStream? = read(path)?.let(::ByteArrayInputStream)

    override fun read(path: String): ByteArray? {
        val e = map[path] ?: return null
        if (e.size > MAX_CONTAINER_ENTRY_BYTES) {
            throw AppError.ImportTooLarge(AppError.ImportTooLarge.Kind.BYTES, MAX_CONTAINER_ENTRY_BYTES)
        }
        return synchronized(tar) { tar.getInputStream(e).use { it.readBounded(MAX_CONTAINER_ENTRY_BYTES) } }
    }

    override fun size(path: String): Long = map[path]?.size ?: -1

    override fun copyTo(path: String, output: OutputStream, budget: ImportBudget): Boolean {
        val entry = map[path] ?: return false
        synchronized(tar) { tar.getInputStream(entry).use { it.copyToBudgeted(output, budget) } }
        return true
    }

    override fun close() {
        synchronized(tar) {
            runCatching { tar.close() }
            runCatching { extra?.close() }
        }
    }

    companion object {
        fun open(pfd: ParcelFileDescriptor): TarContainer {
            val stream = FileInputStream(pfd.fileDescriptor)
            return try {
                TarContainer(TarFile(stream.channel)) { stream.close(); pfd.close() }
            } catch (t: Throwable) {
                runCatching { stream.close() }
                runCatching { pfd.close() }
                throw t
            }
        }

        fun open(file: File): TarContainer = TarContainer(TarFile(file), null)
    }
}

/** A plain directory on the file system. */
class DirContainer(private val root: File) : ResourceContainer {
    private val rootPath = root.canonicalPath
    override val entries: List<String> = root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).path.replace('\\', '/') }.toList()
    override val entrySet: Set<String> = entries.toSet()

    /** A path from a book's markup may contain "..": never read outside the book's own folder. */
    private fun resolve(path: String): File? = File(root, path).canonicalFile
        .takeIf { it.path.startsWith(rootPath + File.separator) && it.isFile }

    /** Direct on-disk file for zero-copy reading when no verified cache copy is required. */
    fun directFile(path: String): File? = resolve(path)

    override fun open(path: String): InputStream? = resolve(path)?.inputStream()
    override fun exists(path: String): Boolean = resolve(path) != null
    override fun size(path: String): Long = resolve(path)?.length() ?: -1
    override fun close() = Unit
}

/** A folder picked through the Storage Access Framework (recursive, images only by default). */
class DocumentTreeContainer(private val context: Context, treeUri: Uri) : ResourceContainer {
    // Reuse the same strict traversal as file sync. In particular, a URI can select a
    // document *inside* a tree: fromTreeUri alone would open the tree root instead and
    // silently give reading positions a different page order from the sync manifest.
    private val files = FolderSnapshot.enumerate(context, treeUri).associate { it.path to it.uri }

    override val entries: List<String> = files.keys.toList()
    override val entrySet: Set<String> = files.keys
    override fun open(path: String): InputStream? = files[path]?.let { context.contentResolver.openInputStream(it) }
    override fun close() = Unit
}

/**
 * A [java.io.FileNotFoundException] means either that the document is gone or (for SAF links) that access was lost.
 * Tell them apart so the UI can offer the right fix (re-download/relink vs. grant access again).
 */
fun missingOrDenied(context: Context, uri: Uri, e: Exception): AppError {
    if (uri.scheme == "file" || uri.scheme == null) return AppError.FileMissing(uri.path)
    val uriStr = uri.toString()
    val exists = runCatching {
        DocumentFile.fromSingleUri(context, uri)?.exists() == true ||
            DocumentFile.fromTreeUri(context, uri)?.exists() == true
    }.getOrDefault(false)
    val granted = context.contentResolver.persistedUriPermissions.any {
        it.isReadPermission && (it.uri == uri || uriStr.startsWith(it.uri.toString()))
    }
    return if (granted && !exists) AppError.FileMissing(uriStr) else AppError.NoPermission(e.message)
}

object Containers {
    /** Opens [uri] as a container. RAR archives from content URIs are copied to the cache because junrar needs a file. */
    fun open(context: Context, uri: Uri, format: BookFormat): ResourceContainer {
        try {
            if (format == BookFormat.FOLDER) {
                return if (uri.scheme == "file") DirContainer(File(uri.path!!)) else DocumentTreeContainer(context, uri)
            }
            val file = if (uri.scheme == "file" || uri.scheme == null) File(uri.path!!) else null
            // Commons Compress reports a missing file as NoSuchFileException, which would look like a corrupted one.
            if (file != null && !file.exists()) throw AppError.FileMissing(file.path)
            return when (format) {
                BookFormat.CBR -> if (file != null) {
                    checkRarSupported(file)
                    RarContainer(file, deleteOnClose = false)
                } else {
                    openRarDocument(context, uri)
                }
                BookFormat.CB7 -> if (file != null) SevenZContainer.open(file) else SevenZContainer.open(pfd(context, uri))
                BookFormat.CBT -> if (file != null) TarContainer.open(file) else TarContainer.open(pfd(context, uri))
                else -> if (file != null) ZipContainer.open(file) else ZipContainer.open(pfd(context, uri))
            }
        } catch (e: AppError) {
            throw e
        } catch (e: com.github.junrar.exception.UnsupportedRarV5Exception) {
            throw AppError.CorruptedFile("RAR5 archives are not supported", e)
        } catch (e: com.github.junrar.exception.UnsupportedRarEncryptedException) {
            throw AppError.CorruptedFile("Encrypted RAR archives are not supported", e)
        } catch (e: org.apache.commons.compress.PasswordRequiredException) {
            throw AppError.CorruptedFile("Encrypted 7z archives are not supported", e)
        } catch (e: SecurityException) {
            throw AppError.NoPermission(e.message)
        } catch (e: java.io.FileNotFoundException) {
            throw missingOrDenied(context, uri, e)
        } catch (e: java.nio.file.NoSuchFileException) {
            throw missingOrDenied(context, uri, e)
        } catch (e: Exception) {
            throw AppError.CorruptedFile(e.message, e)
        }
    }

    private fun checkRarSupported(file: File) {
        val header = ByteArray(8)
        val n = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(0)
        // RAR5 signature: 52 61 72 21 1A 07 01 00
        if (n >= 8 && header[0] == 0x52.toByte() && header[1] == 0x61.toByte() && header[2] == 0x72.toByte() &&
            header[3] == 0x21.toByte() && header[4] == 0x1A.toByte() && header[5] == 0x07.toByte() &&
            header[6] == 0x01.toByte() && header[7] == 0x00.toByte()
        ) {
            throw AppError.CorruptedFile("RAR5 archives are not supported")
        }
    }

    internal fun openRarDocument(context: Context, uri: Uri, maxStagedBytes: Long = ImportLimits().maxTotalBytes): RarContainer {
        val dir = File(context.cacheDir, "rar")
        if (!dir.mkdirs() && !dir.isDirectory) throw IOException("Cannot create RAR staging directory")
        val docFile = runCatching { DocumentFile.fromSingleUri(context, uri) }.getOrNull()
        val metaSize = docFile?.length()?.takeIf { it > 0 } ?: -1L
        val metaMtime = docFile?.lastModified()?.takeIf { it > 0 } ?: 0L
        if (metaSize > 0L && metaSize <= maxStagedBytes) {
            val key = java.security.MessageDigest.getInstance("SHA-1")
                .digest("${uri}|$metaSize|$metaMtime".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            val cached = File(dir, "cached-$key.rar")
            if (cached.isFile && cached.length() == metaSize) {
                cached.setLastModified(System.currentTimeMillis())
                checkRarSupported(cached)
                return RarContainer(cached, deleteOnClose = false)
            }
            val tmp = File.createTempFile("comic-", ".rar.tmp", dir)
            try {
                val budget = ImportBudget(ImportLimits(maxTotalBytes = maxStagedBytes, maxEntryBytes = maxStagedBytes))
                budget.nextEntry()
                Files.open(context, uri).use { input ->
                    tmp.outputStream().use { output -> input.copyToBudgeted(output, budget) }
                }
                checkRarSupported(tmp)
                if (!tmp.renameTo(cached)) {
                    return RarContainer(tmp, deleteOnClose = true)
                }
                // Keep at most 3 cached SAF RAR files to avoid bloating cacheDir.
                dir.listFiles()?.filter { it.name.startsWith("cached-") && it != cached }
                    ?.sortedByDescending { it.lastModified() }?.drop(2)?.forEach { it.delete() }
                return RarContainer(cached, deleteOnClose = false)
            } catch (error: Throwable) {
                tmp.delete()
                throw error
            }
        }
        val temp = File.createTempFile("comic-", ".rar", dir)
        try {
            val budget = ImportBudget(ImportLimits(maxTotalBytes = maxStagedBytes, maxEntryBytes = maxStagedBytes))
            budget.nextEntry()
            Files.open(context, uri).use { input ->
                temp.outputStream().use { output -> input.copyToBudgeted(output, budget) }
            }
            checkRarSupported(temp)
            return RarContainer(temp, deleteOnClose = true)
        } catch (error: Throwable) {
            temp.delete()
            throw error
        }
    }

    fun pfd(context: Context, uri: Uri): ParcelFileDescriptor =
        context.contentResolver.openFileDescriptor(uri, "r") ?: throw AppError.NoPermission(uri.toString())

    /** Image entries in natural order (used by comics), skipping hidden/macOS metadata paths at any depth. */
    fun imageEntries(container: ResourceContainer): List<String> =
        container.entries.filter { path ->
            FormatDetector.isImage(path) &&
                path.replace('\\', '/').split('/').none { seg -> seg == "__MACOSX" || seg.startsWith('.') }
        }.sortedWith(NaturalOrder)
}

/** An entry of a RAR/7z/EPUB container is materialized in memory by its library; a larger one is refused. */
private const val MAX_CONTAINER_ENTRY_BYTES = 512L * 1024 * 1024
