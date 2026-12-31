package app.yomu.data.source.audiobookshelf

import app.yomu.domain.model.AudioChapter
import app.yomu.domain.model.AudioOrigin
import app.yomu.domain.model.AudioTrack
import app.yomu.domain.model.AudiobookManifest
import app.yomu.source.CatalogSource
import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.MIME_AUDIO_STREAM
import app.yomu.source.SBookLink
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.SourceIds
import app.yomu.source.Status
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

/**
 * Self-hosted Audiobookshelf server exposed as a native Yomu audio source.
 * Supports library filtering, search, direct audio file streaming/downloading, and cover auth headers.
 */
class AudiobookshelfSource(
    override val name: String,
    serverUrl: String,
    token: String,
    private val defaultLibraryId: String? = null,
    storedId: Long? = null,
    client: () -> OkHttpClient,
    refreshToken: String? = null,
    onTokensRefreshed: (suspend (accessToken: String, refreshToken: String?) -> Unit)? = null,
) : CatalogSource {
    val api: AudiobookshelfClient = AudiobookshelfClient(serverUrl, token, client, refreshToken, onTokensRefreshed)
    val baseUrl: String get() = api.baseUrl

    override val id: Long = storedId ?: SourceIds.generate("audiobookshelf:${normalizeUrl(serverUrl)}", "all")
    override val lang: String = "all"
    override val content: SourceContent = SourceContent.AUDIO
    override val supportsLatest: Boolean = true
    override val homeUrl: String get() = api.baseUrl

    @Volatile
    private var cachedLibraries: List<AbsLibrary> = emptyList()

    private suspend fun resolveLibraryId(filters: FilterList = FilterList()): String? {
        val libs = cachedLibraries.ifEmpty {
            api.libraries().also { cachedLibraries = it }
        }
        val selected = filters.filterIsInstance<Filter.Select>().firstOrNull()?.let { f ->
            f.keys.getOrNull(f.state)?.takeIf { it.isNotBlank() }
        }
        return selected ?: defaultLibraryId?.takeIf { id -> libs.any { it.id == id } } ?: libs.firstOrNull()?.id
    }

    override fun getFilterList(): FilterList {
        val libs = cachedLibraries
        if (libs.size <= 1) return FilterList()
        val defaultIdx = defaultLibraryId?.let { id -> libs.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
        return FilterList(
            Filter.Select(
                name = "Library",
                values = libs.map { it.name },
                state = defaultIdx,
                keys = libs.map { it.id },
            ),
        )
    }

    override suspend fun getPopular(page: Int): ItemsPage {
        val libId = resolveLibraryId() ?: return ItemsPage(emptyList(), false)
        val res = api.libraryItems(libId, page = page, sort = "media.metadata.title", desc = false)
        return ItemsPage(res.items.map(::toSItem), res.hasNext)
    }

    override suspend fun getLatest(page: Int): ItemsPage {
        val libId = resolveLibraryId() ?: return ItemsPage(emptyList(), false)
        val res = api.libraryItems(libId, page = page, sort = "addedAt", desc = true)
        return ItemsPage(res.items.map(::toSItem), res.hasNext)
    }

    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage {
        val libId = resolveLibraryId(filters) ?: return ItemsPage(emptyList(), false)
        val q = query.trim()
        if (q.isEmpty()) {
            val res = api.libraryItems(libId, page = page, sort = "addedAt", desc = true)
            return ItemsPage(res.items.map(::toSItem), res.hasNext)
        }
        if (page > 1) return ItemsPage(emptyList(), false)
        val hits = api.search(libId, q)
        return ItemsPage(hits.map(::toSItem), false)
    }

    override suspend fun getDetails(item: SItem): SItem {
        val itemId = extractItemId(item) ?: return item.copy(initialized = true)
        val details = api.itemDetails(itemId)
        val links = buildList {
            if (details.audioFiles.isNotEmpty()) {
                val totalBytes = details.audioFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }.takeIf { it > 0L }
                add(SBookLink(streamUrl(itemId), MIME_AUDIO_STREAM, details.item.title, totalBytes))
            }
            details.audioFiles.forEach { f ->
                add(SBookLink(api.fileUrl(itemId, f.ino), f.mimeType, f.filename, f.sizeBytes.takeIf { it > 0 }))
            }
            if (details.ebookIno != null && details.ebookMime != null) {
                add(SBookLink(api.fileUrl(itemId, details.ebookIno), details.ebookMime, "Ebook"))
            }
        }
        return toSItem(details.item).copy(
            links = links,
            initialized = true,
        )
    }

    /**
     * Builds a full multi-track [AudiobookManifest] for streaming [itemId] from this Audiobookshelf server,
     * preserving track durations and mapping server chapters onto each track.
     */
    suspend fun buildStreamManifest(
        itemId: String,
        fallbackTitle: String,
        fallbackAuthor: String? = null,
        fallbackCoverUrl: String? = null,
        fallbackDescription: String? = null,
    ): AudiobookManifest {
        val details = api.itemDetails(itemId)
        var trackStartMs = 0L
        val tracks = details.audioFiles.mapIndexed { idx, file ->
            val durationMs = (file.durationSec * 1000.0).toLong().coerceAtLeast(0L)
            val trackEndMs = trackStartMs + durationMs
            val trackChapters = if (durationMs > 0L) {
                details.chapters.mapNotNull { ch ->
                    val chStartMs = (ch.startSec * 1000.0).toLong().coerceAtLeast(0L)
                    if (chStartMs in trackStartMs until trackEndMs) {
                        AudioChapter(ch.title, chStartMs - trackStartMs)
                    } else {
                        null
                    }
                }
            } else {
                emptyList()
            }
            val track = AudioTrack(
                title = file.filename.substringBeforeLast('.').ifBlank { "Track ${idx + 1}" },
                uri = api.fileUrl(itemId, file.ino),
                durationMs = durationMs,
                chapters = trackChapters,
            )
            trackStartMs = trackEndMs
            track
        }
        return AudiobookManifest(
            title = details.item.title.ifBlank { fallbackTitle },
            authors = listOfNotNull(details.item.author ?: fallbackAuthor),
            description = details.item.description ?: fallbackDescription,
            language = details.item.language,
            coverUrl = api.coverUrl(itemId).ifBlank { fallbackCoverUrl.orEmpty() }.ifBlank { null },
            origin = AudioOrigin.CATALOG,
            sourceUrl = streamUrl(itemId),
            tracks = tracks,
        )
    }

    fun streamUrl(itemId: String): String = "${api.baseUrl}/item/$itemId"

    override suspend fun getDownloadLinks(book: SItem): List<SBookLink> =
        book.links.ifEmpty { getDetails(book).links }

    override fun imageHeaders(): Map<String, String> = api.authHeaders()

    fun downloadHeaders(): Map<String, String> = api.authHeaders()

    private fun toSItem(item: AbsLibraryItem): SItem {
        val durationLabel = formatDuration(item.durationSec)
        val desc = listOfNotNull(
            item.narrator?.let { "Narrated by $it" },
            durationLabel?.let { "⏱ $it" },
            item.description,
        ).joinToString("\n\n").ifBlank { null }
        return SItem(
            url = "${api.baseUrl}/item/${item.id}",
            title = item.title,
            author = item.author,
            description = desc,
            genres = item.genres,
            status = Status.COMPLETED,
            thumbnailUrl = api.coverUrl(item.id),
            type = SourceContent.AUDIO,
            language = item.language,
            memo = """{"absItemId":"${item.id}"}""",
        )
    }

    companion object {
        fun normalizeUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            val parsed = trimmed.toHttpUrlOrNull() ?: return trimmed
            return parsed.newBuilder().fragment(null).build().toString().trimEnd('/')
        }

        fun extractItemId(item: SItem): String? {
            item.memo?.let { memo ->
                Regex(""""absItemId"\s*:\s*"([^"]+)"""").find(memo)?.groupValues?.get(1)?.let { return it }
            }
            return item.url.substringAfterLast("/item/", "").substringBefore('?').takeIf { it.isNotBlank() }
        }

        private fun formatDuration(seconds: Double): String? {
            val total = seconds.toLong()
            if (total <= 0) return null
            if (total < 60) return "${total}s"
            val hours = total / 3600
            val minutes = (total % 3600) / 60
            return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
        }
    }
}
