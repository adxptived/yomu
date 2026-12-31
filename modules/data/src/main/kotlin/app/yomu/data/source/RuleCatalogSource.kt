package app.yomu.data.source

import app.yomu.source.FilterList
import app.yomu.source.HttpSource
import app.yomu.source.ItemsPage
import app.yomu.source.Page
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.Status
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Headers
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLEncoder

/**
 * Declarative JSON/CSS rule schema (`yomu-source-v1`) so users can define lightweight custom manga or novel sources
 * without building or installing an Android APK. Inherits the shared OkHttp client (DoH, WebView cookies, DataSaver).
 */
@Serializable
data class SourceRuleSpec(
    val schema: String = SCHEMA_V1,
    val id: String,
    val name: String,
    val lang: String = "en",
    val content: String = "MANGA",
    val baseUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val popular: ListingRule,
    val latest: ListingRule? = null,
    val search: ListingRule? = null,
    val details: DetailsRule? = null,
    val chapters: ChaptersRule? = null,
    val pages: PagesRule? = null,
    val novelContent: ContentRule? = null,
) {
    @Serializable
    data class ListingRule(
        val url: String,
        val list: String,
        val title: String,
        val link: String,
        val cover: String? = null,
        val next: String? = null,
    )

    @Serializable
    data class DetailsRule(
        val title: String? = null,
        val author: String? = null,
        val artist: String? = null,
        val description: String? = null,
        val genres: String? = null,
        val cover: String? = null,
        val status: String? = null,
    )

    @Serializable
    data class ChaptersRule(
        val list: String,
        val name: String = "@text",
        val link: String = "@href",
        val reverse: Boolean = false,
    )

    @Serializable
    data class PagesRule(
        val list: String,
        val image: String = "@data-src|src",
    )

    @Serializable
    data class ContentRule(
        val selector: String,
        val remove: String? = null,
    )

    companion object {
        const val SCHEMA_V1 = "yomu-source-v1"
        const val MAX_RULE_BYTES = 64 * 1024
        private val ruleJson = Json { ignoreUnknownKeys = true; isLenient = true }

        fun parse(raw: String): SourceRuleSpec {
            require(raw.toByteArray(Charsets.UTF_8).size <= MAX_RULE_BYTES) { "Rule file exceeds 64 KiB" }
            val spec = ruleJson.decodeFromString(serializer(), raw)
            require(spec.schema == SCHEMA_V1) { "Unsupported rule schema: ${spec.schema}" }
            require(spec.id.isNotBlank() && spec.name.isNotBlank()) { "Rule must have id and name" }
            require(spec.baseUrl.startsWith("https://") || spec.baseUrl.startsWith("http://")) {
                "Rule baseUrl must be http(s)"
            }
            return spec
        }
    }
}

/**
 * Runtime [HttpSource] backed by a [SourceRuleSpec].
 */
class RuleCatalogSource(val spec: SourceRuleSpec) : HttpSource() {
    override val id: Long = app.yomu.source.SourceIds.generate("rule:${spec.id}", "all")
    override val name: String = spec.name
    override val lang: String = spec.lang
    override val baseUrl: String = spec.baseUrl.trimEnd('/')
    override val content: SourceContent = runCatching {
        SourceContent.valueOf(spec.content.uppercase())
    }.getOrDefault(SourceContent.MANGA)
    override val supportsLatest: Boolean = spec.latest != null
    override val supportsSearch: Boolean = spec.search != null

    override fun headersBuilder(): Headers.Builder = super.headersBuilder().apply {
        spec.headers.forEach { (k, v) -> set(k, v) }
    }

    override fun imageHeaders(): Map<String, String> = spec.headers

    override suspend fun getPopular(page: Int): ItemsPage = fetchListing(spec.popular, page, null)

    override suspend fun getLatest(page: Int): ItemsPage =
        fetchListing(spec.latest ?: spec.popular, page, null)

    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage {
        val searchRule = spec.search ?: return ItemsPage(emptyList(), false)
        return fetchListing(searchRule, page, query)
    }

    private suspend fun fetchListing(rule: SourceRuleSpec.ListingRule, page: Int, query: String?): ItemsPage {
        val safePage = page.coerceAtLeast(1)
        val path = rule.url
            .replace("{page}", safePage.toString())
            .replace("{query}", URLEncoder.encode(query.orEmpty(), "UTF-8"))
        val url = resolveUrl(path)
        val doc = Jsoup.parse(getText(url), url)
        val elements = doc.select(rule.list)
        val items = elements.mapNotNull { el ->
            val link = extract(el, rule.link)?.let { resolveUrl(it, url) }?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = extract(el, rule.title)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val cover = rule.cover?.let { extract(el, it) }?.let { resolveUrl(it, url) }
            SItem(url = link, title = title, thumbnailUrl = cover, type = content, language = lang)
        }
        val hasNext = rule.next?.let { doc.select(it).isNotEmpty() } ?: false
        return ItemsPage(items, hasNext)
    }

    override suspend fun getDetails(item: SItem): SItem {
        val rule = spec.details ?: return item.copy(initialized = true)
        val url = resolveUrl(item.url)
        val doc = Jsoup.parse(getText(url), url)
        return parseDetails(doc, rule, item)
    }

    override suspend fun getDetailsAndChapters(item: SItem): Pair<SItem, List<SChapter>> {
        val detailsRule = spec.details
        val chaptersRule = spec.chapters
        if (detailsRule == null && chaptersRule == null) return item.copy(initialized = true) to emptyList()
        val url = resolveUrl(item.url)
        val doc = Jsoup.parse(getText(url), url)
        val details = if (detailsRule != null) parseDetails(doc, detailsRule, item) else item.copy(initialized = true)
        val chapters = if (chaptersRule != null) parseChapters(doc, chaptersRule) else emptyList()
        return details to chapters
    }

    private fun parseDetails(doc: org.jsoup.nodes.Document, rule: SourceRuleSpec.DetailsRule, item: SItem): SItem {
        val statusText = rule.status?.let { doc.selectFirst(it)?.text()?.trim()?.lowercase() }.orEmpty()
        val status = when {
            "ongoing" in statusText || "онгоинг" in statusText -> Status.ONGOING
            "completed" in statusText || "заверш" in statusText -> Status.COMPLETED
            "hiatus" in statusText || "пауз" in statusText -> Status.HIATUS
            "cancelled" in statusText || "cancel" in statusText -> Status.CANCELLED
            else -> item.status
        }
        return item.copy(
            title = rule.title?.let { doc.selectFirst(it)?.text()?.trim() }?.takeIf { it.isNotBlank() } ?: item.title,
            author = rule.author?.let { doc.selectFirst(it)?.text()?.trim() }?.takeIf { it.isNotBlank() } ?: item.author,
            artist = rule.artist?.let { doc.selectFirst(it)?.text()?.trim() }?.takeIf { it.isNotBlank() } ?: item.artist,
            description = rule.description?.let { doc.selectFirst(it)?.text()?.trim() }?.takeIf { it.isNotBlank() } ?: item.description,
            genres = rule.genres?.let { doc.select(it).mapNotNull { g -> g.text().trim().takeIf(String::isNotEmpty) } }?.ifEmpty { item.genres } ?: item.genres,
            thumbnailUrl = rule.cover?.let { extract(doc, it) }?.let { resolveUrl(it, doc.location().ifBlank { baseUrl }) } ?: item.thumbnailUrl,
            status = status,
            initialized = true,
        )
    }

    override suspend fun getChapters(item: SItem): List<SChapter> {
        val rule = spec.chapters ?: return emptyList()
        val url = resolveUrl(item.url)
        val doc = Jsoup.parse(getText(url), url)
        return parseChapters(doc, rule)
    }

    private fun parseChapters(doc: org.jsoup.nodes.Document, rule: SourceRuleSpec.ChaptersRule): List<SChapter> {
        val pageBase = doc.location().ifBlank { baseUrl }
        val list = doc.select(rule.list).mapNotNull { el ->
            val link = extract(el, rule.link)?.let { resolveUrl(it, pageBase) }?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = extract(el, rule.name)?.takeIf { it.isNotBlank() } ?: link.substringAfterLast('/')
            SChapter(url = link, name = title)
        }
        return if (rule.reverse) list.asReversed() else list
    }

    override suspend fun getPages(chapter: SChapter): List<Page> {
        val rule = spec.pages ?: return emptyList()
        val url = resolveUrl(chapter.url)
        val doc = Jsoup.parse(getText(url), url)
        return doc.select(rule.list).mapNotNull { el ->
            extract(el, rule.image)?.let { resolveUrl(it, url) }?.takeIf { it.isNotBlank() }
        }.mapIndexed { idx, img -> Page(idx, imageUrl = img) }
    }

    override suspend fun getContent(chapter: SChapter): String {
        val rule = spec.novelContent ?: return ""
        val url = resolveUrl(chapter.url)
        val doc = Jsoup.parse(getText(url), url)
        val root = doc.selectFirst(rule.selector) ?: return ""
        if (!rule.remove.isNullOrBlank()) root.select(rule.remove).remove()
        return root.html()
    }

    private fun resolveUrl(raw: String, contextUrl: String = "$baseUrl/"): String {
        if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) return raw
        if (raw.startsWith("//")) return "https:$raw"
        return runCatching { URI(contextUrl).resolve(raw).toString() }.getOrDefault("$baseUrl/${raw.trimStart('/')}")
    }

    /**
     * Evaluates a compact selector expression:
     * - `"@text"` → element text
     * - `"@attr1|attr2"` → first non-blank attribute on element itself
     * - `".css@attr1|attr2"` → first matching child, then attribute (or text if no `@`)
     */
    private fun extract(root: Element, expr: String): String? {
        val parts = expr.split('@', limit = 2)
        val selector = parts[0].trim()
        val attrExpr = parts.getOrNull(1)?.trim()
        val target = if (selector.isEmpty()) root else root.selectFirst(selector) ?: return null
        if (attrExpr.isNullOrEmpty() || attrExpr.equals("text", ignoreCase = true)) {
            return target.text().trim().takeIf { it.isNotEmpty() }
        }
        return attrExpr.split('|')
            .map { it.trim() }
            .firstNotNullOfOrNull { attr -> target.attr(attr).trim().takeIf { it.isNotEmpty() } }
    }
}
