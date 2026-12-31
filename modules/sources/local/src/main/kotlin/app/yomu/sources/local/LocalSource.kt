package app.yomu.sources.local

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import app.yomu.source.CatalogSource
import app.yomu.source.ConfigurableSource
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.Page
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.SourceException
import app.yomu.source.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Titles stored on the device, Mihon style: `<root>/<Title>/<Chapter folder or archive>`.
 * Optional `cover.jpg` and `details.json` (title, author, artist, description, genre, status) inside a title folder.
 *
 * Uses a single `DocumentsContract` query per folder so sorting and listing never trigger per-entry binder calls.
 */
class LocalSource(private val context: Context) : CatalogSource, ConfigurableSource {
    override val id: Long = ID
    override val name = "Local"
    override val lang = "all"
    override val content = SourceContent.MANGA
    override val supportsLatest = true
    override val configKeys = listOf(KEY_FOLDER)

    private var root: Uri? = null
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private data class DocEntry(
        val uri: Uri,
        val documentId: String,
        val name: String,
        val isDirectory: Boolean,
        val lastModified: Long,
    )

    override fun configure(values: Map<String, String>) {
        root = values[KEY_FOLDER]?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }

    val isConfigured: Boolean get() = root != null

    private fun requireRoot(): Uri = root ?: throw SourceException("Local folder is not selected")

    private fun localFile(uri: Uri): File? = uri.path?.let { path ->
        // On Windows the file URI path includes a slash before the drive letter.
        File(if (File.separatorChar == '\\') path.removePrefix("/") else path)
    }

    /** Lists direct children of [dirUri] with name, type and mtime in one ContentResolver query. */
    private fun listChildren(dirUri: Uri): List<DocEntry> {
        if (dirUri.scheme == "file") {
            val directory = localFile(dirUri) ?: return emptyList()
            return directory.listFiles().orEmpty().map { file ->
                DocEntry(Uri.parse(file.toURI().toASCIIString()), file.path, file.name, file.isDirectory, file.lastModified())
            }
        }
        val treeUri = root ?: dirUri
        val docId = runCatching {
            if (DocumentsContract.isDocumentUri(context, dirUri)) DocumentsContract.getDocumentId(dirUri)
            else DocumentsContract.getTreeDocumentId(dirUri)
        }.getOrNull()
        if (docId != null) {
            val childrenUri = runCatching { DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId) }.getOrNull()
            if (childrenUri != null) {
                val cols = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                )
                val queried = runCatching {
                    context.contentResolver.query(childrenUri, cols, null, null, null)?.use { c ->
                        val out = ArrayList<DocEntry>(c.count.coerceAtLeast(0))
                        while (c.moveToNext()) {
                            val id = c.getString(0) ?: continue
                            val name = c.getString(1) ?: continue
                            val mime = c.getString(2).orEmpty()
                            val modified = if (c.isNull(3)) 0L else c.getLong(3)
                            val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                            out += DocEntry(
                                uri = uri,
                                documentId = id,
                                name = name,
                                isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                                lastModified = modified,
                            )
                        }
                        out
                    }
                }.getOrNull()
                if (queried != null) return queried
            }
        }
        // fromTreeUri resolves the tree root even for a child document. Never list siblings as chapter pages.
        if (!DocumentsContract.isTreeUri(dirUri) || DocumentsContract.isDocumentUri(context, dirUri)) return emptyList()
        val df = DocumentFile.fromTreeUri(context, dirUri) ?: return emptyList()
        return df.listFiles().mapNotNull { f ->
            val n = f.name ?: return@mapNotNull null
            DocEntry(f.uri, f.uri.toString(), n, f.isDirectory, f.lastModified())
        }
    }

    private fun titles(): List<DocEntry> {
        val r = requireRoot()
        return listChildren(r).filter { it.isDirectory && !it.name.startsWith(".") }
    }

    private fun toItem(dir: DocEntry): SItem {
        val files = listChildren(dir.uri)
        val cover = files.firstOrNull { !it.isDirectory && it.name.substringBeforeLast('.').equals("cover", true) && isImage(it.name) }
            ?: files.firstOrNull { it.isDirectory }?.let { sub ->
                listChildren(sub.uri).filter { !it.isDirectory && isImage(it.name) }.minWithOrNull(compareBy(NaturalComparator) { it.name })
            }
        return SItem(url = dir.uri.toString(), title = dir.name, thumbnailUrl = cover?.uri?.toString(), type = SourceContent.MANGA)
    }

    override suspend fun getPopular(page: Int): ItemsPage = withContext(Dispatchers.IO) {
        if (page > 1) return@withContext ItemsPage(emptyList(), false)
        ItemsPage(titles().sortedBy { it.name.lowercase() }.map(::toItem), false)
    }

    override suspend fun getLatest(page: Int): ItemsPage = withContext(Dispatchers.IO) {
        if (page > 1) return@withContext ItemsPage(emptyList(), false)
        ItemsPage(titles().sortedByDescending { it.lastModified }.map(::toItem), false)
    }

    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage = withContext(Dispatchers.IO) {
        if (page > 1) return@withContext ItemsPage(emptyList(), false)
        val q = query.trim()
        ItemsPage(titles().filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }.map(::toItem), false)
    }

    @Serializable
    private data class Details(
        val title: String? = null,
        val author: String? = null,
        val artist: String? = null,
        val description: String? = null,
        val genre: List<String> = emptyList(),
        val status: kotlinx.serialization.json.JsonPrimitive? = null,
    )

    private fun parseDetailsStatus(p: kotlinx.serialization.json.JsonPrimitive?): Int {
        val raw = p?.content?.trim() ?: return Status.UNKNOWN
        raw.toIntOrNull()?.let { return it }
        return when (raw.lowercase()) {
            "ongoing", "онгоинг" -> Status.ONGOING
            "completed", "завершён", "завершен" -> Status.COMPLETED
            "hiatus", "пауза", "на паузе" -> Status.HIATUS
            "cancelled", "canceled", "брошен" -> Status.CANCELLED
            else -> Status.UNKNOWN
        }
    }

    override suspend fun getDetails(item: SItem): SItem = withContext(Dispatchers.IO) {
        val dirUri = Uri.parse(item.url)
        val detailsFile = listChildren(dirUri).firstOrNull { !it.isDirectory && it.name.equals("details.json", true) }
        val details = detailsFile?.let { f ->
            runCatching {
                val stream = if (f.uri.scheme == "file") localFile(f.uri)?.inputStream() else context.contentResolver.openInputStream(f.uri)
                stream?.bufferedReader()?.use { reader ->
                    val text = StringBuilder()
                    val buffer = CharArray(8192)
                    while (true) {
                        val n = reader.read(buffer)
                        if (n < 0) break
                        if (text.length + n > MAX_DETAILS_CHARS) return@use null
                        text.append(buffer, 0, n)
                    }
                    json.decodeFromString(Details.serializer(), text.toString())
                }
            }.getOrNull()
        }
        item.copy(
            title = details?.title ?: item.title,
            author = details?.author,
            artist = details?.artist,
            description = details?.description,
            genres = details?.genre.orEmpty(),
            status = parseDetailsStatus(details?.status),
            initialized = true,
        )
    }

    override suspend fun getChapters(item: SItem): List<SChapter> = withContext(Dispatchers.IO) {
        val dirUri = Uri.parse(item.url)
        listChildren(dirUri)
            .filter { f -> f.isDirectory || isArchive(f.name) }
            .map { f ->
                val name = if (f.isDirectory) f.name else f.name.substringBeforeLast('.')
                SChapter(url = f.uri.toString(), name = name, number = chapterNumber(name), dateUpload = f.lastModified)
            }
            .sortedWith(compareByDescending<SChapter> { it.number }.thenByDescending(NaturalComparator) { it.name })
    }

    override suspend fun getPages(chapter: SChapter): List<Page> = withContext(Dispatchers.IO) {
        val uri = Uri.parse(chapter.url)
        val isDir = when (uri.scheme) {
            "file" -> localFile(uri)?.isDirectory == true
            else -> runCatching {
                context.contentResolver.getType(uri)?.let { it == DocumentsContract.Document.MIME_TYPE_DIR }
                    ?: !isArchive(uri.lastPathSegment)
            }.getOrElse {
                !isArchive(uri.lastPathSegment)
            }
        }
        if (!isDir) {
            // Signal the reader to open this local image archive through Containers.open() (CBZ/ZIP/CBR/RAR/CB7/CBT).
            return@withContext listOf(Page(0, chapter.url, "$LOCAL_ARCHIVE_PREFIX${chapter.url}"))
        }
        listChildren(uri)
            .filter { !it.isDirectory && isImage(it.name) }
            .sortedWith(compareBy(NaturalComparator) { it.name })
            .mapIndexed { i, img -> Page(i, img.uri.toString(), img.uri.toString()) }
    }

    companion object {
        private const val MAX_DETAILS_CHARS = 1024 * 1024
        const val ID = 0L
        const val KEY_FOLDER = "folder"
        const val LOCAL_ARCHIVE_PREFIX = "yomu-local-archive:"
        private val images = setOf("jpg", "jpeg", "png", "webp", "gif", "avif", "bmp")
        // Only image archives are shown as manga chapters; EPUB/PDF are books imported via Library.
        private val archives = setOf("cbz", "zip", "cbr", "rar", "cb7", "7z", "cbt", "tar")

        fun isImage(name: String?) = name?.substringAfterLast('.', "")?.lowercase() in images
        fun isArchive(name: String?) = name?.substringAfterLast('.', "")?.lowercase() in archives

        fun chapterNumber(name: String): Float {
            val m = Regex("(?i)(?:ch(?:apter)?\\.?|глава|#)\\s*(\\d+(?:[.,]\\d+)?)").find(name) ?: Regex("(\\d+(?:[.,]\\d+)?)").findAll(name).lastOrNull()
            return m?.groupValues?.get(1)?.replace(',', '.')?.toFloatOrNull() ?: -1f
        }
    }
}

private object NaturalComparator : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        val ra = Regex("\\d+|\\D+").findAll(a.lowercase()).map { it.value }.toList()
        val rb = Regex("\\d+|\\D+").findAll(b.lowercase()).map { it.value }.toList()
        for (i in 0 until minOf(ra.size, rb.size)) {
            val x = ra[i]
            val y = rb[i]
            val c = if (x[0].isDigit() && y[0].isDigit()) (x.toBigIntegerOrNull() ?: 0.toBigInteger()).compareTo(y.toBigIntegerOrNull() ?: 0.toBigInteger()) else x.compareTo(y)
            if (c != 0) return c
        }
        return ra.size - rb.size
    }
}
