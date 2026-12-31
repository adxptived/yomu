package app.yomu.data.backup

import android.content.Context
import app.yomu.core.database.BookEntity
import app.yomu.core.database.BookmarkEntity
import app.yomu.core.database.HighlightEntity
import app.yomu.core.database.NoteEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.data.repository.DataJson
import app.yomu.data.repository.toJson
import app.yomu.domain.model.Locator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

@Serializable
enum class TrashKind {
    BOOK,
    HIGHLIGHT,
    NOTE,
    BOOKMARK,
}

@Serializable
data class TrashItem(
    val id: String,
    val kind: TrashKind,
    val title: String,
    val subtitle: String? = null,
    val deletedAt: Long,
    val bookId: Long? = null,
    val uri: String? = null,
    val format: String? = null,
    val authorsText: String? = null,
    val fileSize: Long = 0L,
    val progress: Float = 0f,
    val locatorJson: String? = null,
    val text: String? = null,
    val note: String? = null,
    val color: String? = null,
    val style: String? = null,
    val tags: String? = null,
)

/**
 * Persistent recycle bin (`filesDir/trash/items.json`) for deleted books (metadata + progress when the file still exists),
 * highlights, notes, and bookmarks. Keeps up to 60 items for 30 days with automatic pruning.
 */
class TrashStore internal constructor(context: Context, dispatcher: kotlinx.coroutines.CoroutineDispatcher) {
    constructor(context: Context) : this(context, kotlinx.coroutines.Dispatchers.IO)

    private var clearedDuringLoad = false
    private val removedDuringLoad = mutableSetOf<String>()
    private val file = File(context.filesDir, "trash/items.json")
    private val lock = Any()
    private val inFlightRestores = HashSet<String>()
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val ioDispatcher = dispatcher.limitedParallelism(1)
    private val ioScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + ioDispatcher + app.yomu.core.common.AntiCrash.backgroundHandler,
    )
    private val savePending = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var loadedFromDisk = false
    private val _items = MutableStateFlow<List<TrashItem>>(emptyList())
    val items: StateFlow<List<TrashItem>> = _items.asStateFlow()

    init {
        ioScope.launch {
            val loaded = readFromDisk()
            val needsFlush = synchronized(lock) {
                val existing = _items.value
                val changed = existing.isNotEmpty() || clearedDuringLoad || removedDuringLoad.isNotEmpty()
                if (!clearedDuringLoad) {
                    val seen = existing.mapTo(removedDuringLoad) { it.id }
                    _items.value = (existing + loaded.filterNot { it.id in seen }).take(MAX_ITEMS)
                }
                removedDuringLoad.clear()
                loadedFromDisk = true
                changed
            }
            if (needsFlush) scheduleSave()
        }
    }

    fun recordBook(entity: BookEntity, locator: Locator?) {
        val now = System.currentTimeMillis()
        add(
            TrashItem(
                id = "book_${entity.id}_$now",
                kind = TrashKind.BOOK,
                title = entity.title,
                subtitle = entity.authorsText.takeIf { it.isNotBlank() },
                deletedAt = now,
                bookId = entity.id,
                uri = entity.uri,
                format = entity.format,
                authorsText = entity.authorsText,
                fileSize = entity.fileSize,
                progress = entity.progress,
                locatorJson = locator?.toJson(),
            ),
        )
    }

    fun recordHighlight(entity: HighlightEntity) {
        val now = System.currentTimeMillis()
        add(
            TrashItem(
                id = "hl_${entity.id}_$now",
                kind = TrashKind.HIGHLIGHT,
                title = entity.text.take(80),
                subtitle = entity.note?.take(80),
                deletedAt = now,
                bookId = entity.bookId,
                locatorJson = entity.locatorJson,
                text = entity.text,
                note = entity.note,
                color = entity.color,
                style = entity.style,
                tags = entity.tags,
            ),
        )
    }

    fun recordNote(entity: NoteEntity) {
        val now = System.currentTimeMillis()
        add(
            TrashItem(
                id = "note_${entity.id}_$now",
                kind = TrashKind.NOTE,
                title = entity.text.take(80),
                deletedAt = now,
                bookId = entity.bookId,
                locatorJson = entity.locatorJson,
                text = entity.text,
                tags = entity.tags,
            ),
        )
    }

    fun recordBookmark(entity: BookmarkEntity) {
        val now = System.currentTimeMillis()
        add(
            TrashItem(
                id = "bm_${entity.id}_$now",
                kind = TrashKind.BOOKMARK,
                title = entity.title?.takeIf { it.isNotBlank() } ?: "Bookmark",
                deletedAt = now,
                bookId = entity.bookId,
                locatorJson = entity.locatorJson,
            ),
        )
    }

    suspend fun restore(id: String, db: YomuDatabase): Boolean = withContext(Dispatchers.IO) {
        val item = synchronized(lock) {
            if (!inFlightRestores.add(id)) return@withContext false
            _items.value.firstOrNull { it.id == id }
        } ?: run {
            synchronized(lock) { inFlightRestores.remove(id) }
            return@withContext false
        }
        try {
            val now = System.currentTimeMillis()
            val ok = runCatching {
                when (item.kind) {
                    TrashKind.BOOK -> {
                        val uri = item.uri ?: return@runCatching false
                        if (uri.startsWith("file://")) {
                            val path = android.net.Uri.parse(uri).path ?: return@runCatching false
                            if (!File(path).exists()) return@runCatching false
                        }
                        val existing = db.books().byUri(uri)
                    val restoredId = existing?.id ?: db.books().insert(
                        BookEntity(
                            title = item.title,
                            sortTitle = item.title.lowercase(),
                            authorsText = item.authorsText.orEmpty(),
                            seriesName = null,
                            seriesId = null,
                            seriesIndex = null,
                            language = null,
                            description = null,
                            publisher = null,
                            format = item.format ?: "EPUB",
                            uri = uri,
                            isLinked = !uri.startsWith("file://"),
                            fileSize = item.fileSize,
                            fileHash = null,
                            coverPath = null,
                            status = if (item.progress > 0f) "READING" else "NEW",
                            isManga = false,
                            addedAt = now,
                            lastReadAt = if (item.progress > 0f) now else null,
                            progress = item.progress,
                            readerSettingsJson = null,
                        ),
                    )
                    if (restoredId > 0L && item.locatorJson != null) {
                        db.progress().upsert(
                            app.yomu.core.database.ReadingProgressEntity(
                                bookId = restoredId,
                                locatorJson = item.locatorJson,
                                progress = item.progress,
                                updatedAt = now,
                            ),
                        )
                    }
                    restoredId > 0L
                }
                TrashKind.HIGHLIGHT -> {
                    val bid = item.bookId ?: return@runCatching false
                    if (db.books().get(bid) == null) return@runCatching false
                    db.annotations().insertHighlight(
                        HighlightEntity(
                            bookId = bid,
                            locatorJson = item.locatorJson ?: return@runCatching false,
                            text = item.text.orEmpty(),
                            color = item.color ?: "YELLOW",
                            style = item.style ?: "HIGHLIGHT",
                            tags = item.tags.orEmpty(),
                            note = item.note,
                            createdAt = now,
                            updatedAt = now,
                            chapter = 0,
                            isQuote = false,
                            isFavorite = false,
                        ),
                    )
                    true
                }
                TrashKind.NOTE -> {
                    val bid = item.bookId ?: return@runCatching false
                    if (db.books().get(bid) == null) return@runCatching false
                    db.annotations().insertNote(
                        NoteEntity(
                            bookId = bid,
                            highlightId = null,
                            locatorJson = item.locatorJson,
                            text = item.text.orEmpty(),
                            tags = item.tags.orEmpty(),
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    true
                }
                TrashKind.BOOKMARK -> {
                    val bid = item.bookId ?: return@runCatching false
                    if (db.books().get(bid) == null) return@runCatching false
                    db.annotations().insertBookmark(
                        BookmarkEntity(
                            bookId = bid,
                            locatorJson = item.locatorJson ?: return@runCatching false,
                            title = item.title,
                            progress = item.progress,
                            createdAt = now,
                        ),
                    )
                    true
                }
            }
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(false)
            if (ok) remove(id)
            ok
        } finally {
            synchronized(lock) { inFlightRestores.remove(id) }
        }
    }

    fun remove(id: String) {
        synchronized(lock) {
            if (!loadedFromDisk) removedDuringLoad.add(id)
            _items.value = _items.value.filterNot { it.id == id }
        }
        scheduleSave()
    }

    fun clear() {
        synchronized(lock) {
            if (!loadedFromDisk) clearedDuringLoad = true
            _items.value = emptyList()
        }
        scheduleSave()
    }

    private fun add(item: TrashItem) {
        synchronized(lock) {
            val cutoff = System.currentTimeMillis() - RETENTION_MS
            _items.value = (listOf(item) + _items.value.filter { it.deletedAt >= cutoff }).take(MAX_ITEMS)
        }
        scheduleSave()
    }

    private fun readFromDisk(): List<TrashItem> {
        if (!file.isFile) return emptyList()
        val cutoff = System.currentTimeMillis() - RETENTION_MS
        return runCatching {
            DataJson.decodeFromString(ListSerializer(TrashItem.serializer()), file.readText())
                .filter { it.deletedAt >= cutoff }
                .take(MAX_ITEMS)
        }.getOrDefault(emptyList())
    }

    private fun scheduleSave() {
        if (!loadedFromDisk) return // init merge will flush once disk state is loaded
        if (!savePending.compareAndSet(false, true)) return
        ioScope.launch {
            savePending.set(false)
            val snapshot = synchronized(lock) { _items.value }
            runCatching {
                app.yomu.data.importing.publishFile(file) { tmp ->
                    tmp.writeText(DataJson.encodeToString(ListSerializer(TrashItem.serializer()), snapshot))
                }
            }
        }
    }

    companion object {
        private const val MAX_ITEMS = 60
        private const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000L
    }
}
