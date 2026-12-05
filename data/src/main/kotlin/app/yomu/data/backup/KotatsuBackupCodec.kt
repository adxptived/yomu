package app.yomu.data.backup

import app.yomu.domain.backup.KotatsuBackupFile
import app.yomu.domain.backup.KotatsuBackupReport
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json

/** Bounded archive codec for library state; application settings and credentials are never read. */
class KotatsuBackupCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun read(input: InputStream): KotatsuBackupFile = ZipInputStream(input.buffered()).use { zip ->
        var payload: ByteArray? = null
        var remaining = MAX_BYTES
        var entries = 0
        while (true) {
            val entry = zip.nextEntry ?: break
            require(++entries <= MAX_ENTRIES) { "Too many archive entries" }
            val path = entry.name.replace('\\', '/')
            require(path.split('/').none { it == ".." } && !path.startsWith('/')) { "Unsafe backup entry" }
            val filename = path.substringAfterLast('/')
            val wanted = !entry.isDirectory && filename in setOf("backup.json", "data.json", "kotatsu.json")
            if (wanted) {
                require(payload == null) { "Duplicate backup metadata" }
                payload = zip.readNBytes(remaining + 1)
                remaining -= payload.size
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
        val metadata = requireNotNull(payload) { "Backup data is missing" }
        json.decodeFromString<KotatsuBackupFile>(metadata.decodeToString())
    }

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
        fun entries(old: List<app.yomu.domain.backup.KotatsuBackupEntry>, added: List<app.yomu.domain.backup.KotatsuBackupEntry>) =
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
    }
}
