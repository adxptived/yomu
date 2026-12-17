package app.yomu.data.source.lnreader

import app.yomu.data.source.normalizeImageUrl
import app.yomu.source.ItemsPage
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Data adapter for an already loaded plugin. Execution is supplied by the host, not the catalog. */
internal class LnPluginRuntime(
    private val baseUrl: String = "",
    private val call: suspend (function: String, args: List<String>) -> String,
) {
    suspend fun search(query: String, page: Int): ItemsPage = novels(call("searchNovels", listOf(query, page.toString())))

    suspend fun popular(page: Int): ItemsPage = novels(call("popularNovels", listOf(page.toString())))

    private fun novels(raw: String): ItemsPage {
        val entries = json.decodeFromString<List<Novel>>(raw)
        return ItemsPage(entries.mapNotNull { it.item(baseUrl) }, entries.isNotEmpty())
    }

    suspend fun details(item: SItem): Pair<SItem, List<SChapter>> {
        val result = json.decodeFromString<Novel>(call("parseNovel", listOf(item.url)))
        val details = result.item(item.url, baseUrl) ?: item
        return details.copy(initialized = true) to result.chapters.mapIndexedNotNull { index, chapter ->
            if (chapter.path.isBlank()) null else SChapter(chapter.path, chapter.name, number = (index + 1).toFloat())
        }
    }

    suspend fun content(chapter: SChapter): String = json.decodeFromString<String>(call("parseChapter", listOf(chapter.url)))

    @Serializable
    private data class Novel(
        val path: String = "",
        val name: String = "",
        val cover: String? = null,
        val author: String? = null,
        val summary: String? = null,
        val chapters: List<Chapter> = emptyList(),
    ) {
        fun item(url: String, baseUrl: String): SItem? = if (url.isBlank() || name.isBlank()) null else SItem(
            url = url,
            title = name,
            author = author,
            description = summary,
            thumbnailUrl = normalizeImageUrl(cover, baseUrl),
            type = SourceContent.NOVEL,
        )

        fun item(baseUrl: String): SItem? = item(path, baseUrl)
    }

    @Serializable
    private data class Chapter(val path: String = "", val name: String = "")

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
