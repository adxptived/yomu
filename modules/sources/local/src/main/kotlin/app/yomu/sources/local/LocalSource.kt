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

    /** Lists direct children of [dirUri] with name, type and mtime in one ContentResolver query. */
    private fun listChildren(dirUri: Uri): List<DocEntry> {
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
        // Fallback for non-tree URIs (e.g. file:// in tests).
        val df = DocumentFile.fromTreeUri(context, dirUri) ?: DocumentFile.fromSingleUri(context, dirUri) ?: return emptyList()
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
                listChildren(sub.uri).filter { !it.isDirectory && isImage(it.name) }.minByOrNull { it.name }
            }
        return SItem(url = dir.uri.toString(), title = dir.name, thumbnailUrl = cover?.uri?.toString(), type = SourceContent.MANGA)
    }

    override suspend fun getPopular(page: Int): ItemsPage = withContext(Dispatchers.IO) {
        ItemsPage(titles().sortedBy { it.name.lowercase() }.map(::toItem), false)
    }

    override suspend fun getLatest(page: Int): ItemsPage = withContext(Dispatchers.IO) {
        ItemsPage(titles().sortedByDescending { it.lastModified }.map(::toItem), false)
    }

    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage = withContext(Dispatchers.IO) {
        ItemsPage(titles().filter { it.name.contains(query, ignoreCase = true) }.map(::toItem), false)
    }

    @Serializable
    private data class Details(
        val title: String? = null,
        val author: String? = null,
        val artist: String? = null,
        val description: String? = null,
        val genre: List<String> = emptyList(),
        val status: Int? = null,
    )

    override suspend fun getDetails(item: SItem): SItem = withContext(Dispatchers.IO) {
        val dirUri = Uri.parse(item.url)
        val detailsFile = listChildren(dirUri).firstOrNull { !it.isDirectory && it.name.equals("details.json", true) }
        val details = detailsFile?.let { f ->
            runCatching { context.contentResolver.openInputStream(f.uri)!!.use { json.decodeFromString(Details.serializer(), it.readBytes().decodeToString()) } }.getOrNull()
        }
        item.copy(
            title = details?.title ?: item.title,
            author = details?.author,
            artist = details?.artist,
            description = details?.description,
            genres = details?.genre.orEmpty(),
            status = details?.status ?: Status.UNKNOWN,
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
            .sortedByDescending { it.number }
    }

    override suspend fun getPages(chapter: SChapter): List<Page> = withContext(Dispatchers.IO) {
        val uri = Uri.parse(chapter.url)
        val isDir = when (uri.scheme) {
            "file" -> uri.path?.let { java.io.File(it).isDirectory } == true
            else -> runCatching {
                context.contentResolver.getType(uri) == DocumentsContract.Document.MIME_TYPE_DIR
            }.getOrElse {
                DocumentFile.fromTreeUri(context, uri)?.isDirectory == true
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
