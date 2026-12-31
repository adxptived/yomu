package app.yomu.data.source.lnreader

import app.yomu.source.CatalogSource
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.SBookLink
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.SourceIds
import kotlinx.coroutines.runBlocking

/** A source owns one plugin ID so links never resolve against a different plugin after an update. */
internal class LnCatalogSource(
    manifest: LnPluginManifest,
    private val runtime: LnPluginRuntime,
) : CatalogSource {
    val pluginId: String = manifest.id
    override val id: Long = ID_PREFIX or (SourceIds.generate(manifest.id, "ln-js") and ID_MASK)
    override val name: String = manifest.name
    override val lang: String = normalizeLanguageCode(manifest.language)
    override val content: SourceContent = manifest.sourceContent()
    override val homeUrl: String? = manifest.site.takeIf { it.isNotBlank() }
    override val supportsLatest: Boolean = content == SourceContent.NOVEL

    override fun getFilterList(): FilterList = runCatching {
        runBlocking { kotlinx.coroutines.withTimeoutOrNull(5_000L) { runtime.filterList() } } ?: FilterList()
    }.getOrDefault(FilterList())

    override suspend fun getPopular(page: Int): ItemsPage = runtime.popular(page)
    override suspend fun getLatest(page: Int): ItemsPage =
        if (supportsLatest) runtime.latest(page) else ItemsPage(emptyList(), false)

    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage =
        if (query.isBlank()) {
            runtime.popular(page, filters = filters, showLatest = false)
        } else {
            runtime.search(query, page)
        }

    override suspend fun getDetails(item: SItem): SItem = runtime.details(item).first
    override suspend fun getChapters(item: SItem): List<SChapter> = runtime.details(item).second
    override suspend fun getDetailsAndChapters(item: SItem): Pair<SItem, List<SChapter>> = runtime.details(item)
    override suspend fun getContent(chapter: SChapter): String = runtime.content(chapter)
    override suspend fun getDownloadLinks(book: SItem): List<SBookLink> =
        book.links.ifEmpty { runtime.details(book).first.links }

    companion object {
        private const val ID_PREFIX = 0x4C4E000000000000L
        private const val ID_MASK = 0x0000FFFFFFFFFFFFL

        /**
         * Normalizes LNReader plugin `lang` values (which mix BCP-47 codes like `"en"` with full native/English
         * names like `"English"`, `"Русский"`, `"中文, 汉语, 漢語"`) into ISO 639-1 codes so Yomu's language
         * filters in the Sources tab always match installed LNReader plugins.
         */
        internal fun normalizeLanguageCode(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return "multi"
            val lower = trimmed.lowercase()
            if (lower.matches(Regex("[a-z]{2,3}(-[a-z0-9]{2,4})?"))) return lower.substringBefore('-')
            return when {
                lower.startsWith("english") -> "en"
                lower.startsWith("russian") || lower.contains("русск") -> "ru"
                lower.startsWith("spanish") || lower.contains("español") || lower.contains("espanol") -> "es"
                lower.startsWith("french") || lower.contains("français") || lower.contains("francais") -> "fr"
                lower.startsWith("german") || lower.contains("deutsch") -> "de"
                lower.startsWith("portuguese") || lower.contains("português") || lower.contains("portugues") -> "pt"
                lower.startsWith("chinese") || lower.contains("中文") || lower.contains("汉语") || lower.contains("漢語") -> "zh"
                lower.startsWith("japanese") || lower.contains("日本語") -> "ja"
                lower.startsWith("korean") || lower.contains("한국어") || lower.contains("조선말") -> "ko"
                lower.startsWith("indonesian") || lower.contains("bahasa indonesia") -> "id"
                lower.startsWith("vietnamese") || lower.contains("tiếng việt") -> "vi"
                lower.startsWith("arabic") || lower.contains("العربية") -> "ar"
                lower.startsWith("turkish") || lower.contains("türkçe") -> "tr"
                lower.startsWith("polish") || lower.contains("polski") -> "pl"
                lower.startsWith("italian") || lower.contains("italiano") -> "it"
                lower.startsWith("thai") || lower.contains("ไทย") -> "th"
                lower.startsWith("ukrainian") || lower.contains("українськ") -> "uk"
                lower.startsWith("universal") || lower.startsWith("multi") || lower.startsWith("all") -> "multi"
                else -> "multi"
            }
        }
    }
}
