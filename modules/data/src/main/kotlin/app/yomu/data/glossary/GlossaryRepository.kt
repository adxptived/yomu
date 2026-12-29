package app.yomu.data.glossary

import androidx.room.withTransaction
import app.yomu.core.database.GlossaryEntryEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.domain.glossary.GlossaryEntry
import app.yomu.domain.glossary.GlossaryIndex
import app.yomu.domain.glossary.GlossaryKind
import app.yomu.domain.model.Locator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/** Room-backed glossary notes. All identity and merge rules live in [GlossaryIndex]. */
class GlossaryRepository(private val db: YomuDatabase) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observe(bookId: Long? = null): Flow<List<GlossaryEntry>> =
        db.glossary().observe(bookId).map { rows -> rows.map { it.toDomain() } }

    suspend fun all(): List<GlossaryEntry> = db.glossary().all().map { it.toDomain() }

    suspend fun get(id: Long): GlossaryEntry? = db.glossary().get(id)?.toDomain()

    /** Protection rules sorted newest-first with book-specific entries overriding global ones. */
    suspend fun shieldRules(bookId: Long? = null): List<app.yomu.domain.translation.ShieldTerm> {
        val rows = if (bookId == null) db.glossary().globalOnly() else db.glossary().forBookAndGlobal(bookId)
        val ordered = rows.sortedWith(
            compareByDescending<GlossaryEntryEntity> { it.bookId != null }
                .thenByDescending { it.updatedAt }
                .thenBy { it.id },
        )
        val seen = HashSet<String>()
        val terms = ArrayList<app.yomu.domain.translation.ShieldTerm>()
        ordered.map { it.toDomain() }.forEach { entry ->
            val target = entry.translation?.takeIf(String::isNotBlank) ?: return@forEach
            (listOf(entry.term) + entry.aliases).forEach { surface ->
                val normalized = GlossaryIndex.normalize(surface)
                if (normalized.isNotEmpty() && seen.add(normalized)) {
                    terms += app.yomu.domain.translation.ShieldTerm(surface, target, entry.kind)
                }
            }
        }
        return terms
    }

    /** Books that have at least one note, for the "filter by book" control. */
    suspend fun booksWithEntries(): List<Pair<Long, String>> {
        val titles = db.books().all().associate { it.id to it.title }
        return db.glossary().all().mapNotNull { row -> row.bookId?.let { id -> id to (titles[id] ?: "#$id") } }
            .distinctBy { it.first }.sortedBy { it.second.lowercase() }
    }

    /** All books, for choosing which book a new note belongs to. */
    suspend fun books(): List<Pair<Long, String>> =
        db.books().all().map { it.id to it.title }.sortedBy { it.second.lowercase() }

    suspend fun save(entry: GlossaryEntry): Long {
        val entity = entry.toEntity()
        return if (entry.id == 0L) db.glossary().insert(entity) else {
            db.glossary().update(entity)
            entry.id
        }
    }

    suspend fun delete(id: Long) = db.glossary().delete(id)

    suspend fun exportJson(): String = GlossaryIndex.export(all())

    /** Exports entries as CSV or TSV; when [bookId] is non-null only that book's entries are included. */
    suspend fun exportDelimited(bookId: Long? = null, separator: Char = ','): String {
        val source = if (bookId == null) all() else db.glossary().forBook(bookId).map { it.toDomain() }
        return GlossaryIndex.exportDelimited(source.sortedBy { it.term.lowercase() }, separator)
    }

    /**
     * Imports notes from an export string. Merge keeps local rows and their ids; replace clears the notes first.
     * Both paths deduplicate through [GlossaryIndex.merge].
     */
    suspend fun import(text: String, replace: Boolean = false): GlossaryIndex.MergeResult =
        applyImport(withContext(Dispatchers.Default) { GlossaryIndex.import(text) }, replace, scopedBookId = null)

    /** Imports JSON, CSV, or TSV notes, scoping entries without a book id to [bookId] when provided. */
    suspend fun importAny(text: String, bookId: Long? = null, replace: Boolean = false): GlossaryIndex.MergeResult {
        val parsed = withContext(Dispatchers.Default) { GlossaryIndex.parseImport(text) }
        require(!parsed.singleColumn && parsed.rejected == 0)
        return applyImport(parsed.entries, replace, scopedBookId = bookId)
    }

    class Preview internal constructor(
        val target: Long?,
        val replace: Boolean,
        val rejected: Int,
        val singleColumn: Boolean,
        val conflicts: Int,
        internal val result: GlossaryIndex.MergeResult,
        internal val previous: List<GlossaryEntry>,
    ) {
        val added: Int get() = result.added
        val merged: Int get() = result.merged
        val skipped: Int get() = result.skipped
        val removed: Int get() = if (replace) previous.size else 0
    }

    private suspend fun scopedRows(id: Long?) =
        if (id == null) all() else db.glossary().forBook(id).map { it.toDomain() }

    suspend fun preview(parsed: GlossaryIndex.Parsed, target: Long?, replace: Boolean): Preview = withContext(Dispatchers.Default) {
        require(parsed.entries.isNotEmpty() && parsed.entries.all { it.term.isNotBlank() })
        val previous = scopedRows(target)
        val conflicts = parsed.entries.count { target != null && it.bookId != null && it.bookId != target }
        val incoming = parsed.entries.map {
            val moving = target != null && it.bookId != null && it.bookId != target
            it.copy(id = 0, bookId = target ?: it.bookId, aliases = it.aliases.toList(), locator = if (moving) null else it.locator)
        }
        Preview(target, replace, parsed.rejected, parsed.singleColumn, conflicts,
            GlossaryIndex.merge(previous, incoming, replace), previous)
    }

    suspend fun confirm(preview: Preview): GlossaryIndex.MergeResult = db.withTransaction {
        val existing = scopedRows(preview.target)
        check(existing == preview.previous) { "Glossary changed during preview" }
        // The preview already resolved conflicts and merged aliases off the database thread.
        persist(preview.result, existing, preview.replace, preview.target)
    }

    private suspend fun applyImport(
        incoming: List<GlossaryEntry>,
        replace: Boolean,
        scopedBookId: Long?,
    ): GlossaryIndex.MergeResult {
        require(incoming.all { scopedBookId == null || it.bookId == null || it.bookId == scopedBookId })
        return confirm(preview(GlossaryIndex.Parsed(incoming), scopedBookId, replace))
    }

    private suspend fun persist(
        result: GlossaryIndex.MergeResult,
        existing: List<GlossaryEntry>,
        replace: Boolean,
        scopedBookId: Long?,
    ): GlossaryIndex.MergeResult {
        require(result.entries.isNotEmpty() && result.entries.all { it.term.isNotBlank() })
        result.entries.mapNotNull { it.bookId }.distinct().forEach { bookId ->
            check(db.books().get(bookId) != null) { "Target book is no longer available" }
        }
        val dao = db.glossary()
        if (replace) {
            if (scopedBookId == null) dao.clear() else dao.deleteForBook(scopedBookId)
        }
        val byId = existing.associateBy { it.id }
        for (batch in result.entries.chunked(250)) {
            val additions = batch.filter { it.id == 0L }.map { it.toEntity() }
            if (additions.isNotEmpty()) dao.insertAll(additions)
            for (entry in batch) {
                if (entry.id != 0L && byId[entry.id] != entry) dao.update(entry.toEntity())
            }
        }
        return result
    }

    private fun GlossaryEntryEntity.toDomain() = GlossaryEntry(
        id = id,
        bookId = bookId,
        locator = locatorJson?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString<Locator>(it) }.getOrNull() },
        term = term,
        aliases = runCatching { json.decodeFromJsonElement(ListSerializer(String.serializer()), json.parseToJsonElement(aliasesJson)) }
            .getOrDefault(emptyList()).filter { it.isNotBlank() },
        kind = GlossaryKind.from(kind),
        note = note,
        translation = translation,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun GlossaryEntry.toEntity() = GlossaryEntryEntity(
        id = id,
        bookId = bookId,
        locatorJson = locator?.let { json.encodeToString(Locator.serializer(), it) },
        term = term,
        normalized = GlossaryIndex.normalize(term),
        aliasesJson = json.encodeToString(ListSerializer(String.serializer()), aliases.filter { it.isNotBlank() }),
        kind = kind.name,
        note = note,
        translation = translation,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}
