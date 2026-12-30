package app.yomu.data.source.lnreader

import app.yomu.data.source.normalizeImageUrl
import app.yomu.source.ItemsPage
import app.yomu.source.MIME_AUDIO_FEED
import app.yomu.source.MIME_AUDIO_STREAM
import app.yomu.source.SBookLink
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Data adapter for an already loaded JS plugin (LNReader novels and Yomu JS book/audio plugins). */
internal class LnPluginRuntime(
    private val baseUrl: String = "",
    private val content: SourceContent = SourceContent.NOVEL,
    private val call: suspend (function: String, args: List<String>) -> String,
) {
    suspend fun search(query: String, page: Int): ItemsPage = novels(call("searchNovels", listOf(query, page.toString())))

    suspend fun popular(page: Int): ItemsPage = novels(call("popularNovels", listOf(page.toString())))

    private fun novels(raw: String): ItemsPage {
        val entries = json.decodeFromString<List<Novel>>(raw)
        return ItemsPage(entries.mapNotNull { it.item(baseUrl, content) }, entries.isNotEmpty())
    }

    suspend fun details(item: SItem): Pair<SItem, List<SChapter>> {
        val result = json.decodeFromString<Novel>(call("parseNovel", listOf(item.url)))
        val details = result.item(item.url, baseUrl, content) ?: item
        return details.copy(initialized = true) to result.chapters.mapIndexedNotNull { index, chapter ->
            if (chapter.path.isBlank()) null else SChapter(chapter.path, chapter.name, number = (index + 1).toFloat())
        }
    }

    suspend fun content(chapter: SChapter): String = json.decodeFromString<String>(call("parseChapter", listOf(chapter.url)))

    @Serializable
    private data class BookLinkDto(
        val url: String = "",
        val mimeType: String = "application/epub+zip",
        val title: String? = null,
        val size: Long? = null,
    )

    @Serializable
    private data class Novel(
        val path: String = "",
        val name: String = "",
        val cover: String? = null,
        val author: String? = null,
        val summary: String? = null,
        val genres: kotlinx.serialization.json.JsonElement? = null,
        val genre: kotlinx.serialization.json.JsonElement? = null,
        val language: String? = null,
        val chapters: List<Chapter> = emptyList(),
        val links: List<BookLinkDto> = emptyList(),
        val audioFeed: String? = null,
        val audioStream: String? = null,
    ) {
        private fun parseGenres(el: kotlinx.serialization.json.JsonElement?): List<String> = when (el) {
            is kotlinx.serialization.json.JsonArray -> el.mapNotNull {
                (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim()?.takeIf { s -> s.isNotEmpty() }
            }
            is kotlinx.serialization.json.JsonPrimitive -> el.content.split(',', ';', '|')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            else -> emptyList()
        }

        fun item(url: String, baseUrl: String, sourceContent: SourceContent): SItem? {
            if (url.isBlank() || name.isBlank()) return null
            val resolvedLinks = buildList {
                links.forEach { dto ->
                    val resolved = normalizeImageUrl(dto.url, baseUrl) ?: dto.url.trim()
                    if (resolved.startsWith("http://") || resolved.startsWith("https://")) {
                        add(SBookLink(resolved, dto.mimeType.ifBlank { "application/epub+zip" }, dto.title, dto.size))
                    }
                }
                audioFeed?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }?.let { feed ->
                    add(SBookLink(feed, MIME_AUDIO_FEED))
                }
                audioStream?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }?.let { stream ->
                    add(SBookLink(stream, MIME_AUDIO_STREAM))
                }
            }
            val parsedGenres = parseGenres(genres).ifEmpty { parseGenres(genre) }
            return SItem(
                url = url,
                title = name,
                author = author,
                description = summary,
                genres = parsedGenres,
                thumbnailUrl = normalizeImageUrl(cover, baseUrl),
                type = sourceContent,
                language = language,
                links = resolvedLinks,
            )
        }

        fun item(baseUrl: String, sourceContent: SourceContent): SItem? = item(path, baseUrl, sourceContent)
    }

    @Serializable
    private data class Chapter(val path: String = "", val name: String = "")

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
