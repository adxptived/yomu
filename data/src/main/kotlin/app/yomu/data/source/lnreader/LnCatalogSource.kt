package app.yomu.data.source.lnreader

import app.yomu.source.CatalogSource
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.SourceIds

/** Catalog facade for installed LNReader plugins; plugin execution remains lazy until a call is made. */
class LnCatalogSource(private val plugins: LnPluginManager) : CatalogSource {
    override val id: Long = SourceIds.generate("LNReader JS", "multi")
    override val name: String = "LN (JS)"
    override val lang: String = "multi"
    override val content: SourceContent = SourceContent.NOVEL
    override val supportsLatest: Boolean = false

    override suspend fun getPopular(page: Int): ItemsPage = ItemsPage(emptyList(), false)
    override suspend fun getLatest(page: Int): ItemsPage = ItemsPage(emptyList(), false)
    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage = ItemsPage(emptyList(), false)
    override suspend fun getDetails(item: SItem): SItem = item.copy(type = SourceContent.NOVEL)
    override suspend fun getChapters(item: SItem): List<SChapter> = emptyList()
}
