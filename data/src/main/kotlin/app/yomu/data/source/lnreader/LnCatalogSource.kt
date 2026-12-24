package app.yomu.data.source.lnreader

import app.yomu.source.CatalogSource
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.SBookLink
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.SourceIds

/** A source owns one plugin ID so links never resolve against a different plugin after an update. */
internal class LnCatalogSource(
    manifest: LnPluginManifest,
    private val runtime: LnPluginRuntime,
) : CatalogSource {
    val pluginId: String = manifest.id
    override val id: Long = ID_PREFIX or (SourceIds.generate(manifest.id, "ln-js") and ID_MASK)
    override val name: String = manifest.name
    override val lang: String = manifest.language.ifBlank { "multi" }
    override val content: SourceContent = manifest.sourceContent()
    override val homeUrl: String? = manifest.site.takeIf { it.isNotBlank() }
    override val supportsLatest: Boolean = false

    override suspend fun getPopular(page: Int): ItemsPage = runtime.popular(page)
    override suspend fun getLatest(page: Int): ItemsPage = ItemsPage(emptyList(), false)
    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage = runtime.search(query, page)
    override suspend fun getDetails(item: SItem): SItem = runtime.details(item).first
    override suspend fun getChapters(item: SItem): List<SChapter> = runtime.details(item).second
    override suspend fun getDetailsAndChapters(item: SItem): Pair<SItem, List<SChapter>> = runtime.details(item)
    override suspend fun getContent(chapter: SChapter): String = runtime.content(chapter)
    override suspend fun getDownloadLinks(book: SItem): List<SBookLink> =
        book.links.ifEmpty { runtime.details(book).first.links }

    private companion object {
        const val ID_PREFIX = 0x4C4E000000000000L
        const val ID_MASK = 0x0000FFFFFFFFFFFFL
    }
}
