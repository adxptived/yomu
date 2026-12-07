package app.yomu.data.backup

import app.yomu.domain.backup.KotatsuBackupEntry
import app.yomu.domain.backup.KotatsuBackupFile
import app.yomu.domain.backup.KotatsuBackupReport
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Bounded archive codec for library state; application settings and credentials are never read. */
class KotatsuBackupCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun read(input: InputStream): KotatsuBackupFile = ZipInputStream(input.buffered()).use { zip ->
        var payload: ByteArray? = null
        val sections = LinkedHashMap<String, String>()
        var remaining = MAX_BYTES
        var entries = 0
        while (true) {
            val entry = zip.nextEntry ?: break
            require(++entries <= MAX_ENTRIES) { "Too many archive entries" }
            val path = entry.name.replace('\\', '/')
            require(path.split('/').none { it == ".." } && !path.startsWith('/')) { "Unsafe backup entry" }
            val filename = path.substringAfterLast('/')
            if (!entry.isDirectory && filename in UNIFIED_NAMES) {
                require(payload == null) { "Duplicate backup metadata" }
                val bytes = readBoundedEntry(zip, remaining)
                remaining -= bytes.size
                payload = bytes
            } else if (!entry.isDirectory && filename in SECTION_NAMES) {
                require(filename !in sections) { "Duplicate backup section: $filename" }
                val bytes = readBoundedEntry(zip, remaining)
                remaining -= bytes.size
                sections[filename] = bytes.decodeToString()
            } else {
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = zip.read(buffer, 0, minOf(buffer.size, remaining + 1))
                    if (count < 0) break
                    remaining -= count
                    require(remaining >= 0) { "Backup is too large" }
                }
            }
            require(remaining >= 0) { "Backup is too large" }
            zip.closeEntry()
        }
        payload?.let { return@use json.decodeFromString<KotatsuBackupFile>(it.decodeToString()) }
        require(sections.isNotEmpty()) { "Backup data is missing" }
        parseMultiEntry(sections)
    }

    private fun readBoundedEntry(zip: ZipInputStream, remaining: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val maxRead = minOf(buffer.size, remaining - total + 1)
            val count = zip.read(buffer, 0, maxRead)
            if (count < 0) break
            total += count
            require(total <= remaining) { "Backup is too large" }
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }

    private fun parseMultiEntry(sections: Map<String, String>): KotatsuBackupFile {
        val categoryMap = LinkedHashMap<Long, String>()
        val categories = parseArray(sections["categories"]).mapNotNull { el ->
            when (el) {
                is JsonPrimitive -> el.contentOrNull?.takeIf { it.isNotBlank() }
                is JsonObject -> {
                    val title = el.str("title") ?: el.str("name")
                    val cid = el.lng("category_id") ?: el.lng("id")
                    if (cid != null && !title.isNullOrBlank()) categoryMap[cid] = title
                    title?.takeIf { it.isNotBlank() }
                }
                else -> null
            }
        }.distinct()

        val scrobblingsByMangaId = HashMap<Long, ScrobbleMeta>()
        parseArray(sections["scrobblings"]).forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val mangaId = obj.lng("manga_id") ?: return@forEach
            val service = obj.int("scrobbler") ?: obj.int("trackerService") ?: return@forEach
            val targetId = obj.lng("target_id") ?: obj.lng("trackerId") ?: return@forEach
            scrobblingsByMangaId.putIfAbsent(mangaId, ScrobbleMeta(service, targetId, obj.str("status")))
        }

        val favRaw = sections["favourites"] ?: sections["favorites"]
        val favorites = parseEntries(favRaw, categoryMap, scrobblingsByMangaId)
        val history = parseEntries(sections["history"], categoryMap, scrobblingsByMangaId)
        val bookmarks = parseEntries(sections["bookmarks"], categoryMap, scrobblingsByMangaId)

        return KotatsuBackupFile(
            version = 1,
            favorites = favorites,
            history = history,
            bookmarks = bookmarks,
            categories = categories,
        )
    }

    private fun parseEntries(
        raw: String?,
        categoryMap: Map<Long, String>,
        scrobblingsByMangaId: Map<Long, ScrobbleMeta>,
    ): List<KotatsuBackupEntry> = parseArray(raw).mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val manga = obj["manga"] as? JsonObject
        val url = (manga?.str("url") ?: obj.str("url")).orEmpty().trim()
        val title = (manga?.str("title") ?: obj.str("title")).orEmpty()
        if (url.isBlank() && title.isBlank()) return@mapNotNull null
        val mangaId = manga?.lng("id") ?: obj.lng("manga_id")
        val scrobble = mangaId?.let { scrobblingsByMangaId[it] }
        val categoryId = obj.lng("category_id")
        val category = obj.str("category") ?: categoryId?.let { categoryMap[it] }
        KotatsuBackupEntry(
            url = url,
            title = title,
            source = (manga?.str("source") ?: obj.str("source")).orEmpty(),
            category = category,
            status = obj.str("status") ?: scrobble?.status,
            chapter = obj.flt("chapter") ?: obj.flt("number") ?: 0f,
            historyAt = obj.lng("updated_at") ?: obj.lng("historyAt") ?: obj.lng("created_at") ?: 0L,
            bookmark = obj.str("bookmark") ?: obj.str("chapter_name") ?: obj.lng("page")?.let { "Page ${it + 1}" },
            trackerId = obj.lng("trackerId") ?: obj.lng("target_id") ?: scrobble?.targetId,
            trackerService = obj.int("trackerService") ?: obj.int("scrobbler") ?: scrobble?.service,
        )
    }

    private fun parseArray(raw: String?): JsonArray {
        if (raw.isNullOrBlank()) return JsonArray(emptyList())
        return json.parseToJsonElement(raw).jsonArray
    }

    private fun JsonObject.str(key: String): String? =
        (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: (get(key) as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.lng(key: String): Long? = (get(key) as? JsonPrimitive)?.longOrNull
    private fun JsonObject.int(key: String): Int? = (get(key) as? JsonPrimitive)?.intOrNull
    private fun JsonObject.flt(key: String): Float? = (get(key) as? JsonPrimitive)?.floatOrNull

    private class ScrobbleMeta(val service: Int, val targetId: Long, val status: String?)

    fun write(file: KotatsuBackupFile, output: OutputStream) {
        val bytes = json.encodeToString(file).encodeToByteArray()
        require(bytes.size <= MAX_BYTES) { "Backup is too large" }
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(bytes)
            zip.closeEntry()
        }
    }

    fun mergeCategories(existing: Set<String>, incoming: List<String>): List<String> =
        (existing + incoming).filter(String::isNotBlank).distinct()

    /** Merges library state without overwriting local progress/bookmarks/categories. */
    fun merge(existing: KotatsuBackupFile, incoming: KotatsuBackupFile): KotatsuBackupFile {
        fun entries(old: List<KotatsuBackupEntry>, added: List<KotatsuBackupEntry>) =
            (old + added.filter { candidate -> old.none { it.url == candidate.url && candidate.url.isNotBlank() } })
                .filter { it.url.isNotBlank() }
        return existing.copy(
            version = maxOf(existing.version, incoming.version),
            favorites = entries(existing.favorites, incoming.favorites),
            history = entries(existing.history, incoming.history),
            bookmarks = entries(existing.bookmarks, incoming.bookmarks),
            categories = mergeCategories(existing.categories.toSet(), incoming.categories),
        )
    }

    fun report(file: KotatsuBackupFile, compatibleUrls: Set<String>): KotatsuBackupReport {
        val skipped = (file.favorites + file.history + file.bookmarks)
            .filter { it.url !in compatibleUrls }
            .map { "${it.title}: ${it.url}" }
            .distinct()
        return KotatsuBackupReport(
            importedFavorites = file.favorites.count { it.url in compatibleUrls },
            importedHistory = file.history.count { it.url in compatibleUrls },
            importedBookmarks = file.bookmarks.count { it.url in compatibleUrls },
            skipped = skipped,
        )
    }

    companion object {
        private const val MAX_BYTES = 16 * 1024 * 1024
        private const val MAX_ENTRIES = 64
        private val UNIFIED_NAMES = setOf("backup.json", "data.json", "kotatsu.json")
        private val SECTION_NAMES = setOf("categories", "favourites", "favorites", "history", "bookmarks", "scrobblings")
    }
}
