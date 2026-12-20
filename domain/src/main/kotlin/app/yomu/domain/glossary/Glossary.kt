package app.yomu.domain.glossary

import app.yomu.domain.model.Locator
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.decodeFromString
import java.text.Normalizer
import java.util.Locale

/** What a glossary entry describes. Unknown names from older exports fall back to [TERM]. */
enum class GlossaryKind {
    CHARACTER, TERM, PLACE, HONORIFIC;

    companion object {
        fun from(name: String?): GlossaryKind = entries.firstOrNull { it.name == name?.trim()?.uppercase(Locale.ROOT) } ?: TERM
    }
}

/**
 * A character/term/place note. The id is its stable identity inside one installation; [bookId] and [locator] say
 * where it applies and are both optional (a note may describe a work as a whole). Matching uses [GlossaryIndex.keysOf],
 * never the display spelling, so a renamed or re-cased entry is still the same note.
 */
data class GlossaryEntry(
    val id: Long = 0,
    val bookId: Long? = null,
    val locator: Locator? = null,
    val term: String,
    val aliases: List<String> = emptyList(),
    val kind: GlossaryKind = GlossaryKind.TERM,
    val note: String? = null,
    val translation: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** Stored form: strings only, so an unknown kind cannot discard the rest of an imported entry. */
@Serializable
data class GlossaryEntryData(
    val id: Long = 0,
    val bookId: Long? = null,
    val locatorJson: String? = null,
    val term: String = "",
    val aliases: List<String> = emptyList(),
    val kind: String = "TERM",
    val note: String? = null,
    val translation: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/**
 * Pure logic for glossary identity, matching and backup round trips. No Android or Room dependency: the data layer
 * maps [GlossaryEntry] to its entity and calls [merge] when importing a backup.
 */
object GlossaryIndex {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Case- and accent-insensitive, with whitespace and punctuation at the edges removed. */
    fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
        val plain = decomposed.replace(Regex("\\p{M}"), "")
        return plain.lowercase(Locale.ROOT).replace(Regex("[\\s\\u00A0]+"), " ").trim()
    }

    /** The names by which an entry can be found: its term plus every alias, normalised. */
    fun keysOf(term: String, aliases: List<String>): Set<String> = buildSet {
        add(normalize(term))
        aliases.forEach { add(normalize(it)) }
    }.filter { it.isNotEmpty() }.toSet()

    fun keys(entry: GlossaryEntry): Set<String> = keysOf(entry.term, entry.aliases)

    /**
     * Cleans aliases entered in the editor without changing their display spelling. Empty aliases, aliases that
     * duplicate the term, and aliases that differ only by case/accents/whitespace are removed while preserving the
     * order of the first occurrence. Keeping this rule in the domain prevents the Compose editor and import paths
     * from slowly accumulating duplicate lookup keys.
     */
    fun editorAliases(term: String, aliases: Iterable<String>): List<String> {
        val termKey = normalize(term)
        val seen = LinkedHashSet<String>()
        return aliases.map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter {
                val key = normalize(it)
                key.isNotEmpty() && key != termKey && seen.add(key)
            }
    }

    /** Normalizes the values produced by the glossary editor while preserving identity and timestamps. */
    fun sanitizeEditorEntry(entry: GlossaryEntry): GlossaryEntry {
        val term = entry.term.trim()
        return entry.copy(
            term = term,
            aliases = editorAliases(term, entry.aliases),
            note = entry.note?.trim()?.ifBlank { null },
            translation = entry.translation?.trim()?.ifBlank { null },
        )
    }

    /** Two entries are the same note when they belong to the same book and share any normalised name. */
    fun sameIdentity(a: GlossaryEntry, b: GlossaryEntry): Boolean {
        if (a.bookId != b.bookId) return false
        val ka = keys(a)
        val kb = keys(b)
        if (ka.isEmpty() && kb.isEmpty()) return true
        return ka.any { it in kb }
    }

    fun matches(entry: GlossaryEntry, query: String): Boolean {
        val q = normalize(query)
        if (q.isEmpty()) return true
        return keys(entry).any { it.contains(q) } ||
            entry.translation?.contains(query, ignoreCase = true) == true ||
            entry.note?.contains(query, ignoreCase = true) == true
    }

    data class MergeResult(
        val entries: List<GlossaryEntry>,
        val added: Int = 0,
        val merged: Int = 0,
        val skipped: Int = 0,
    ) {
        val total: Int get() = entries.size
    }

    /**
     * Merge imported entries into the local ones without duplicates. [replace] starts from an empty list (the
     * explicit "replace" backup choice); otherwise the local row wins ties and keeps its id, so identities stay
     * stable. A newer incoming entry updates the note but inherits the local id.
     */
    fun merge(local: List<GlossaryEntry>, incoming: List<GlossaryEntry>, replace: Boolean = false): MergeResult {
        val result = ArrayList<GlossaryEntry>()
        if (!replace) result.addAll(local)
        var added = 0
        var merged = 0
        var skipped = 0
        // Merges retain all prior aliases, so the earliest matching row stays indexed.
        val byKey = HashMap<Pair<Long?, String>, Int>()
        fun indexKeys(entry: GlossaryEntry, index: Int) {
            keys(entry).ifEmpty { setOf("") }.forEach { key ->
                byKey.merge(entry.bookId to key, index, ::minOf)
            }
        }
        result.forEachIndexed { index, entry -> indexKeys(entry, index) }
        incoming.forEach { entry ->
            val index = keys(entry).ifEmpty { setOf("") }.mapNotNull { byKey[entry.bookId to it] }.minOrNull() ?: -1
            if (index < 0) {
                indexKeys(entry, result.size)
                result += entry
                added++
            } else {
                val existing = result[index]
                if (entry.updatedAt > existing.updatedAt) {
                    // Keep the local identity AND its aliases: dropping them would lose the keys that make later
                    // imports recognise the same note (the local aliases are not invalidated by a newer note).
                    // A renamed term is kept as an alias too, so the old lookup key keeps matching imports that
                    // still use it (e.g. local "Elena" updated by "Léna" must still recognise a later "Elena").
                    val carriedAliases = (listOf(existing.term) + existing.aliases + entry.aliases)
                        .distinctBy { normalize(it) }
                    result[index] = entry.copy(
                        id = existing.id,
                        aliases = carriedAliases,
                        createdAt = existing.createdAt.takeIf { it != 0L } ?: entry.createdAt,
                    )
                    indexKeys(entry, index)
                    merged++
                } else {
                    result[index] = existing.copy(
                        aliases = (existing.aliases + entry.aliases).distinct(),
                        note = existing.note ?: entry.note,
                        translation = existing.translation ?: entry.translation,
                    )
                    // Only aliases survive this branch. A rejected rename must not
                    // become a key for a subsequent, unrelated import row.
                    entry.aliases.forEach { alias ->
                        val key = normalize(alias)
                        if (key.isNotEmpty()) byKey.merge(entry.bookId to key, index, ::minOf)
                    }
                    skipped++
                }
            }
        }
        return MergeResult(result, added, merged, skipped)
    }

    fun export(entries: List<GlossaryEntry>): String =
        json.encodeToString(ListSerializer(GlossaryEntryData.serializer()), entries.map { it.toData() })

    fun import(text: String): List<GlossaryEntry> {
        val array = runCatching { json.parseToJsonElement(text) as? JsonArray }.getOrNull() ?: return emptyList()
        return array.mapNotNull { element ->
            runCatching { json.decodeFromJsonElement(GlossaryEntryData.serializer(), element) }.getOrNull()?.toDomain()
        }
    }

    /** Exports glossary entries as CSV (`','`) or TSV (`'\t'`) using RFC-4180 quoting. */
    fun exportDelimited(entries: List<GlossaryEntry>, separator: Char = ','): String = buildString {
        val sep = separator.toString()
        append(listOf("term", "translation", "kind", "aliases", "note").joinToString(sep))
        entries.forEach { entry ->
            append('\n')
            val cells = listOf(
                entry.term,
                entry.translation.orEmpty(),
                entry.kind.name,
                entry.aliases.joinToString("; "),
                entry.note.orEmpty(),
            )
            append(cells.joinToString(sep) { escapeDelimited(it, separator) })
        }
    }

    /** Imports CSV or TSV glossary entries, detecting delimiter and optional header row. */
    data class Parsed(val entries: List<GlossaryEntry>, val rejected: Int = 0, val singleColumn: Boolean = false)

    fun parseImport(text: String): Parsed {
        val raw = text.removePrefix("\uFEFF").trimStart()
        if (!raw.startsWith("[") && !raw.startsWith("{")) return parseTable(raw)
        val array = json.parseToJsonElement(raw) as? JsonArray ?: return Parsed(emptyList(), 1)
        val entries = array.mapNotNull { element ->
            runCatching { json.decodeFromJsonElement(GlossaryEntryData.serializer(), element).toDomain() }
                .getOrNull()?.takeIf { it.term.isNotBlank() }
        }
        return Parsed(entries, array.size - entries.size)
    }

    fun importDelimited(text: String): List<GlossaryEntry> = parseTable(text).entries

    private fun parseTable(text: String): Parsed {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Parsed(emptyList())
        val separator = detectSeparator(trimmed)
        val rows = parseDelimited(trimmed, separator).filter { row -> row.any { it.isNotBlank() } }
        if (rows.isEmpty()) return Parsed(emptyList())
        val firstLower = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        val hasHeader = "term" in firstLower
        val columns = if (hasHeader) {
            firstLower.withIndex().associate { (i, name) -> name to i }
        } else {
            mapOf("term" to 0, "translation" to 1, "kind" to 2, "aliases" to 3, "note" to 4)
        }
        val dataRows = if (hasHeader) rows.drop(1) else rows
        val termIdx = columns["term"] ?: 0
        val entries = dataRows.mapNotNull { cells ->
            val term = cells.getOrNull(termIdx)?.trim().orEmpty()
            if (term.isEmpty()) return@mapNotNull null
            val translation = columns["translation"]?.let { cells.getOrNull(it) }?.trim()?.ifEmpty { null }
            val kindRaw = columns["kind"]?.let { cells.getOrNull(it) }?.trim().orEmpty()
            val aliasesRaw = columns["aliases"]?.let { cells.getOrNull(it) }?.trim().orEmpty()
            val note = columns["note"]?.let { cells.getOrNull(it) }?.trim()?.ifEmpty { null }
            GlossaryEntry(
                term = term,
                translation = translation,
                kind = if (kindRaw.isEmpty()) GlossaryKind.TERM else GlossaryKind.from(kindRaw),
                aliases = aliasesRaw.split(';', '|').map { it.trim() }.filter { it.isNotEmpty() },
                note = note,
            )
        }
        return Parsed(entries, dataRows.size - entries.size, rows.all { it.size == 1 })
    }

    /** Imports JSON, CSV, or TSV glossary text based on content structure. */
    fun importAny(text: String): List<GlossaryEntry> {
        val lead = text.trimStart()
        return if (lead.startsWith("[") || lead.startsWith("{")) import(text) else importDelimited(text)
    }

    private fun escapeDelimited(value: String, separator: Char): String {
        val needsQuote = value.any { it == separator || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuote) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    private fun detectSeparator(text: String): Char {
        var inQuotes = false
        for (ch in text) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                !inQuotes && ch == '\t' -> return '\t'
                !inQuotes && ch == ',' -> return ','
                !inQuotes && (ch == '\n' || ch == '\r') -> break
            }
        }
        return ','
    }

    private fun parseDelimited(text: String, separator: Char): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val currentRow = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    separator -> {
                        currentRow += cell.toString()
                        cell.setLength(0)
                    }
                    '\r', '\n' -> {
                        if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                        currentRow += cell.toString()
                        cell.setLength(0)
                        rows += currentRow.toList()
                        currentRow.clear()
                    }
                    else -> cell.append(ch)
                }
            }
            i++
        }
        require(!inQuotes) { "Unclosed quoted field" }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow += cell.toString()
            rows += currentRow.toList()
        }
        return rows
    }

    private fun GlossaryEntry.toData() = GlossaryEntryData(
        id = id,
        bookId = bookId,
        locatorJson = locator?.let { json.encodeToString(Locator.serializer(), it) },
        term = term,
        aliases = aliases,
        kind = kind.name,
        note = note,
        translation = translation,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun GlossaryEntryData.toDomain() = GlossaryEntry(
        id = id,
        bookId = bookId,
        locator = locatorJson?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString<Locator>(it) }.getOrNull() },
        term = term,
        aliases = aliases.filter { it.isNotBlank() },
        kind = GlossaryKind.from(kind),
        note = note,
        translation = translation,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}
