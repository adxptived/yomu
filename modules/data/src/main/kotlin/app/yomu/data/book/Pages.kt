package app.yomu.data.book

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.net.Uri
import app.yomu.data.backup.BookFileSync
import app.yomu.domain.model.Book
import app.yomu.domain.model.BookFormat
import app.yomu.domain.reader.ImageSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Concurrent reader sessions can share a cache directory, but never a file being written. */
private inline fun File.publishPage(write: (File) -> Unit) {
    parentFile?.mkdirs()
    val tmp = File.createTempFile("page-", ".tmp", parentFile)
    try {
        write(tmp)
        if (tmp.length() == 0L) throw IOException("Empty page: $name")
        if (!tmp.renameTo(this) && !(isFile && length() > 0)) throw IOException("Cannot save cached page: $name")
    } finally {
        tmp.delete()
    }
}

/** Page data captured by a stable-folder reading session. */
data class FolderPageProof(val path: String, val sha256: String, val size: Long)

/** Pages of an image based publication. Pages are materialised as files so that large images can be subsampled. */
interface PageSource : Closeable {
    val count: Int
    fun name(index: Int): String
    suspend fun file(index: Int): File
    /** A preview may read local pages and cached network pages without fetching. */
    suspend fun previewFile(index: Int): File? = null
    /** Non-suspending fast path returning an already-cached local page file for frame-0 rendering. */
    fun peekFile(index: Int): File? = null
    /** Non-suspending fast path returning an already-known image size for frame-0 sizing without double decode. */
    fun peekSize(index: Int): ImageSize? = null
    /** Evicts only a derived/cached copy of page [index] on retry; never deletes a user or downloaded source file. */
    fun invalidate(index: Int) = Unit

    /**
     * Pixel size of page [index] when it can be read without fetching the page; null when the page is not available
     * yet. The manga reader needs it to split only the wide scans and never a portrait page.
     */
    suspend fun size(index: Int): ImageSize? = null
}

/** Image bounds from a header, without decoding the pixels (accounting for EXIF rotation when readable). */
private fun bounds(input: java.io.InputStream): ImageSize? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeStream(input, null, options)
    return if (options.outWidth > 0 && options.outHeight > 0) ImageSize(options.outWidth, options.outHeight) else null
}

fun readImageSizeWithExif(file: File): ImageSize? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    val orientation = runCatching {
        androidx.exifinterface.media.ExifInterface(file.path)
            .getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL)
    val swapped = orientation == androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 ||
        orientation == androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 ||
        orientation == androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSPOSE ||
        orientation == androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSVERSE
    return if (swapped) ImageSize(options.outHeight, options.outWidth) else ImageSize(options.outWidth, options.outHeight)
}

class ArchivePageSource(
    private val container: ResourceContainer,
    private val pages: List<String>,
    private val cacheDir: File,
    private val folderProofs: List<FolderPageProof>? = null,
) : PageSource {
    // Plain folders without sync proofs can serve their files directly without copying into cacheDir.
    private val directDir: DirContainer? = if (folderProofs == null) container as? DirContainer else null
    // ZipFile uses positional FileChannel reads (thread-safe); RAR/7z/TAR/SAF containers serialize reads.
    private val concurrentContainer: Boolean = container is ZipContainer || container is DirContainer
    private val containerLock = Mutex()
    private val pageLocks = Array(64) { Mutex() }
    private val sizes = java.util.concurrent.ConcurrentHashMap<Int, ImageSize>()
    override val count: Int get() = pages.size
    override fun name(index: Int): String = pages[index]
    override suspend fun previewFile(index: Int): File = file(index)

    private fun pageFile(index: Int): File {
        val name = pages[index]
        val ext = name.substringAfterLast('.', "img").lowercase().take(5)
        return File(cacheDir, "%05d.%s".format(index, ext))
    }

    override fun peekFile(index: Int): File? {
        if (index !in pages.indices) return null
        directDir?.let { dir ->
            return dir.directFile(pages[index])?.takeIf { it.isFile && it.length() > 0 }
        }
        return pageFile(index).takeIf { it.isFile && it.length() > 0 }
    }

    override fun peekSize(index: Int): ImageSize? = sizes[index]

    override fun invalidate(index: Int) {
        if (index !in pages.indices) return
        sizes.remove(index)
        // Never delete the original file in a direct folder or downloaded chapter directory.
        if (directDir == null) {
            runCatching { pageFile(index).delete() }
        }
    }

    /**
     * Reads the image header straight from the archive, so the split decision does not have to unpack every page.
     * For solid/sequential RAR/7z archives (where reading already decompresses the whole entry), persists the
     * unpacked bytes to [cacheDir] so the subsequent [file] call is an instant cache hit.
     */
    override suspend fun size(index: Int): ImageSize? = withContext(Dispatchers.IO) {
        sizes[index]?.let { return@withContext it }
        val existing = peekFile(index)
        if (existing != null) {
            return@withContext readImageSizeWithExif(existing)?.also { sizes[index] = it }
        }
        val measured = if (container is RarContainer || container is SevenZContainer || container is TarContainer) {
            runCatching { readImageSizeWithExif(file(index)) }.getOrNull()
        } else if (concurrentContainer) {
            runCatching { container.open(pages[index])?.use { input -> bounds(input) } }.getOrNull()
        } else {
            containerLock.withLock {
                runCatching { container.open(pages[index])?.use { input -> bounds(input) } }.getOrNull()
            }
        }
        if (measured != null) sizes[index] = measured
        measured
    }

    override suspend fun file(index: Int): File = withContext(Dispatchers.IO) {
        val name = pages[index]
        directDir?.let { dir ->
            return@withContext dir.directFile(name)?.takeIf { it.isFile } ?: error("Missing page $name")
        }
        val out = pageFile(index)
        if (out.isFile && out.length() > 0) return@withContext out
        pageLocks[index and (pageLocks.size - 1)].withLock {
            if (!(out.isFile && out.length() > 0)) {
                val extract: suspend () -> Unit = {
                    out.publishPage { tmp ->
                        (container.open(name) ?: error("Missing page $name")).use { input ->
                            tmp.outputStream().use { output ->
                                val proof = folderProofs?.get(index)
                                if (proof == null) input.copyTo(output, bufferSize = COPY_BUFFER_BYTES)
                                else BookFileSync.copyVerified(input, output, proof.sha256, proof.size)
                            }
                        }
                    }
                }
                if (concurrentContainer) extract() else containerLock.withLock { extract() }
            }
        }
        out
    }

    override fun close() = container.close()

    private companion object {
        const val COPY_BUFFER_BYTES = 64 * 1024
    }
}

class PdfPageSource(private val pdf: PdfSource, private val width: Int, private val cacheDir: File, private val crop: RectF? = null) : PageSource {
    private val renderLock = Mutex()
    private val sizes = java.util.concurrent.ConcurrentHashMap<Int, ImageSize>()
    override val count: Int get() = pdf.pageCount
    override fun name(index: Int): String = "${index + 1}"
    override fun peekFile(index: Int): File? =
        if (index in 0 until count) File(cacheDir, "p%05d_%d.jpg".format(index, width)).takeIf { it.isFile && it.length() > 0 } else null

    override fun peekSize(index: Int): ImageSize? = sizes[index]

    override fun invalidate(index: Int) {
        if (index in 0 until count) {
            runCatching { File(cacheDir, "p%05d_%d.jpg".format(index, width)).delete() }
        }
    }

    /** The page's aspect ratio at the width it is rendered with; pdfium knows it without rendering. */
    override suspend fun size(index: Int): ImageSize? = sizes[index] ?: runCatching {
        val (w, h) = pdf.pageSize(index)
        ImageSize(width, (h.toFloat() / w.coerceAtLeast(1) * width).toInt().coerceAtLeast(1))
    }.getOrNull()?.also { sizes[index] = it }

    override suspend fun file(index: Int): File = withContext(Dispatchers.IO) {
        val out = File(cacheDir, "p%05d_%d.jpg".format(index, width))
        if (out.exists() && out.length() > 0) return@withContext out
        renderLock.withLock {
            if (out.isFile && out.length() > 0) return@withContext out
            out.publishPage { tmp ->
                val bmp = pdf.render(index, width, crop)
                try {
                    tmp.outputStream().use {
                        if (!bmp.compress(Bitmap.CompressFormat.JPEG, 90, it)) throw IOException("Cannot encode PDF page $index")
                    }
                } finally {
                    bmp.recycle()
                }
            }
        }
        out
    }

    override fun close() = pdf.close()
}

object PageSources {
    private const val MAX_CACHE_BYTES = 250L * 1024 * 1024
    private const val MIN_KEEP_DIRS = 6
    private const val PRUNE_COOLDOWN_MS = 15_000L

    private val pruneScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pruning = AtomicBoolean(false)
    private val lastPruneMs = AtomicLong(0L)

    private fun dirSize(dir: File): Long =
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    internal fun pruneCacheRoot(parent: File, keepDir: File) {
        val siblings = parent.listFiles()?.filter { it != keepDir && it.isDirectory }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
        var totalBytes = if (keepDir.isDirectory) dirSize(keepDir) else 0L
        siblings.forEachIndexed { idx, other ->
            val sz = dirSize(other)
            if (idx >= MIN_KEEP_DIRS && totalBytes + sz > MAX_CACHE_BYTES) {
                other.deleteRecursively()
            } else {
                totalBytes += sz
            }
        }
    }

    fun cacheDirFor(context: Context, key: String): File = File(context.cacheDir, "pages/$key").also { dir ->
        dir.mkdirs()
        val now = System.currentTimeMillis()
        dir.setLastModified(now)
        // Run size-bounded LRU eviction asynchronously so opening a book or chapter never stalls on walkTopDown().
        val parent = dir.parentFile ?: return@also
        if (now - lastPruneMs.get() >= PRUNE_COOLDOWN_MS && pruning.compareAndSet(false, true)) {
            lastPruneMs.set(now)
            pruneScope.launch {
                try {
                    pruneCacheRoot(parent, dir)
                } finally {
                    pruning.set(false)
                }
            }
        }
    }

    fun openOfflineChapter(context: Context, chapterId: Long, file: File): PageSource {
        val key = "offline_${chapterId}_${file.path.hashCode()}_${file.lastModified()}_${file.length()}"
        val cache = cacheDirFor(context, key)
        val container = if (file.isDirectory) DirContainer(file) else ZipContainer.open(file)
        try {
            val pages = Containers.imageEntries(container)
            if (pages.isEmpty()) throw java.io.IOException("Offline chapter contains no pages")
            return ArchivePageSource(container, pages, cache)
        } catch (e: Exception) {
            container.close()
            throw e
        }
    }

    /** Opens a local archive chapter (CBZ/ZIP/CBR/RAR/CB7/7Z/CBT/TAR) from a SAF or file URI via [Containers.open]. */
    fun openLocalArchive(context: Context, chapterId: Long, uri: Uri, nameHint: String = ""): PageSource {
        val ext = (nameHint.ifBlank { uri.lastPathSegment.orEmpty() })
            .substringBefore('?')
            .substringAfterLast('.', "")
            .lowercase()
        val format = when (ext) {
            "cbr", "rar" -> BookFormat.CBR
            "cb7", "7z" -> BookFormat.CB7
            "cbt", "tar" -> BookFormat.CBT
            else -> BookFormat.CBZ
        }
        val key = "local_archive_${chapterId}_${uri.toString().hashCode()}"
        val cache = cacheDirFor(context, key)
        val container = Containers.open(context, uri, format)
        try {
            val pages = Containers.imageEntries(container)
            if (pages.isEmpty()) throw java.io.IOException("Archive chapter contains no pages")
            return ArchivePageSource(container, pages, cache)
        } catch (e: Exception) {
            container.close()
            throw e
        }
    }

    /** Opens any image based publication (comic archives, folders, image EPUBs and PDF rendered as images). */
    fun open(context: Context, book: Book, readingUri: Uri, pdfWidth: Int = 1600, folderProofs: List<FolderPageProof>? = null): PageSource {
        val cacheKey = "book_${book.id}_${book.fileSize}"
        val dir = cacheDirFor(context, cacheKey)
        return when (book.format) {
            BookFormat.PDF -> PdfPageSource(PdfSource.open(context, readingUri), pdfWidth, dir)
            BookFormat.CBZ, BookFormat.CBR, BookFormat.CB7, BookFormat.CBT, BookFormat.FOLDER -> {
                val c = Containers.open(context, readingUri, book.format)
                try {
                    val entries = Containers.imageEntries(c)
                    if (folderProofs != null && (book.format != BookFormat.FOLDER || entries != folderProofs.map { it.path })) {
                        throw java.io.IOException("Image folder changed while opening; synchronize before reading")
                    }
                    // Direct DirContainer reads live files without copying into cacheDir; only SAF or verified folders use cacheDir.
                    if (book.format == BookFormat.FOLDER && (c !is DirContainer || folderProofs != null)) {
                        val stamp = buildString {
                            append(entries.size)
                            entries.forEach { entry -> append('|').append(entry).append(':').append(c.size(entry)) }
                        }
                        val stampFile = File(dir, ".folder_stamp")
                        if (!stampFile.isFile || runCatching { stampFile.readText() }.getOrNull() != stamp) {
                            dir.listFiles()?.forEach { it.deleteRecursively() }
                            dir.mkdirs()
                            runCatching { stampFile.writeText(stamp) }
                        }
                    }
                    ArchivePageSource(c, entries, dir, folderProofs)
                } catch (t: Throwable) {
                    runCatching { c.close() }
                    throw t
                }
            }
            else -> {
                val c = Containers.open(context, readingUri, BookFormat.EPUB)
                try {
                    val pkg = EpubParser.parse(c, needCover = false)
                    ArchivePageSource(c, EpubParser.imagesInSpineOrder(c, pkg), dir)
                } catch (t: Throwable) {
                    runCatching { c.close() }
                    throw t
                }
            }
        }
    }
}
