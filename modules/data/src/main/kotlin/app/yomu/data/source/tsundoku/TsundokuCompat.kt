package app.yomu.data.source.tsundoku

import android.content.pm.PackageInfo
import app.yomu.data.source.ExtensionCrashGuard
import app.yomu.source.CatalogSource
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.SourceIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Metadata parsed from a Tsundoku novel APK extension manifest. */
data class TsundokuManifest(
    val pkg: String,
    val classNames: List<String>,
    val isNsfw: Boolean,
    val libVersion: Double?,
)

/**
 * Reflection-safe compatibility bridge for Tsundoku APK novel extensions.
 * Allows Yomu to discover and adapt Tsundoku novel APKs into [CatalogSource] with [SourceContent.NOVEL],
 * isolated behind [ExtensionCrashGuard].
 */
object TsundokuCompat {
    const val FEATURE_EXTENSION = "tsundoku.extension"
    const val META_CLASS = "tsundoku.extension.class"
    const val META_NSFW = "tsundoku.extension.nsfw"
    const val META_LIB_VERSION = "tsundoku.extension.lib.version"

    /** Detects whether [pkgInfo] declares a Tsundoku novel extension and parses its entry classes. */
    fun parseManifest(pkgInfo: PackageInfo): TsundokuManifest? {
        val meta = pkgInfo.applicationInfo?.metaData ?: return null
        val rawClasses = meta.getString(META_CLASS)?.trim().orEmpty()
        val hasFeature = pkgInfo.reqFeatures?.any { it.name == FEATURE_EXTENSION } == true
        if (rawClasses.isEmpty() && !hasFeature) return null
        val pkg = pkgInfo.packageName ?: return null
        val classes = rawClasses.split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { if (it.startsWith(".")) "$pkg$it" else it }
        if (classes.isEmpty()) return null
        val isNsfw = meta.getInt(META_NSFW, 0) == 1 || meta.getBoolean(META_NSFW, false)
        val libVersion = meta.getString(META_LIB_VERSION)?.toDoubleOrNull()
        return TsundokuManifest(pkg, classes, isNsfw, libVersion)
    }

    /** Wraps an instantiated Tsundoku source object (via reflection) as a Yomu [CatalogSource]. */
    fun adapt(
        extensionPkg: String,
        instance: Any,
        crashGuard: ExtensionCrashGuard = ExtensionCrashGuard.shared,
    ): CatalogSource = TsundokuSourceAdapter(extensionPkg, instance, crashGuard)
}

/**
 * Adapts a dynamically loaded Tsundoku novel extension instance to Yomu's [CatalogSource].
 * Every reflective call runs inside [ExtensionCrashGuard.guard] so broken APKs are quarantined cleanly.
 */
class TsundokuSourceAdapter(
    private val extensionPkg: String,
    private val delegate: Any,
    private val crashGuard: ExtensionCrashGuard = ExtensionCrashGuard.shared,
) : CatalogSource {
    private val cls: Class<*> = delegate.javaClass

    override val id: Long = readLong("getId") ?: SourceIds.generate("$extensionPkg:${cls.name}", "tsundoku")
    override val name: String = readString("getName") ?: cls.simpleName.ifBlank { extensionPkg }
    override val lang: String = readString("getLang") ?: "en"
    override val homeUrl: String? = readString("getBaseUrl")
    override val content: SourceContent = SourceContent.NOVEL
    override val supportsLatest: Boolean = readBoolean("getSupportsLatest") ?: true

    override suspend fun getPopular(page: Int): ItemsPage = withContext(Dispatchers.IO) {
        crashGuard.guard(extensionPkg) {
            val raw = invoke("fetchPopularNovels", page) ?: invoke("popularNovels", page)
            toItemsPage(raw)
        }
    }

    override suspend fun getLatest(page: Int): ItemsPage = withContext(Dispatchers.IO) {
        crashGuard.guard(extensionPkg) {
            val raw = invoke("fetchLatestNovels", page) ?: invoke("latestNovels", page) ?: invoke("fetchPopularNovels", page)
            toItemsPage(raw)
        }
    }

    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage = withContext(Dispatchers.IO) {
        crashGuard.guard(extensionPkg) {
            val raw = invoke("fetchSearchNovels", page, query) ?: invoke("searchNovels", query, page)
            toItemsPage(raw)
        }
    }

    override suspend fun getDetails(item: SItem): SItem = withContext(Dispatchers.IO) {
        crashGuard.guard(extensionPkg) {
            val raw = invoke("fetchNovelDetails", item.url) ?: invoke("parseNovel", item.url)
            if (raw == null) item else mapItem(raw, fallbackUrl = item.url, fallbackTitle = item.title)
        }
    }

    override suspend fun getChapters(item: SItem): List<SChapter> = withContext(Dispatchers.IO) {
        crashGuard.guard(extensionPkg) {
            val raw = invoke("fetchChapterList", item.url) ?: invoke("getChapters", item.url)
            toList(raw).mapIndexedNotNull { idx, entry -> mapChapter(entry, idx) }
        }
    }

    override suspend fun getContent(chapter: SChapter): String = withContext(Dispatchers.IO) {
        crashGuard.guard(extensionPkg) {
            val raw = invoke("fetchChapterContent", chapter.url)
                ?: invoke("parseChapter", chapter.url)
                ?: invoke("getChapterText", chapter.url)
            (raw as? String)?.takeIf { it.isNotBlank() }
                ?: throw IOException("Tsundoku extension $name returned empty chapter content")
        }
    }

    private fun toItemsPage(raw: Any?): ItemsPage {
        if (raw == null) return ItemsPage(emptyList(), hasNextPage = false)
        if (raw is List<*>) {
            val items = raw.mapNotNull { it?.let { obj -> mapItem(obj) } }
            return ItemsPage(items, hasNextPage = items.isNotEmpty())
        }
        val items = toList(readField(raw, "novels", "items", "mangas", "list")).map { mapItem(it) }
        val hasNext = readBoolean(raw, "getHasNextPage", "hasNextPage", "hasNext") ?: items.isNotEmpty()
        return ItemsPage(items, hasNextPage = hasNext)
    }

    private fun mapItem(obj: Any, fallbackUrl: String = "", fallbackTitle: String = ""): SItem {
        val url = readString(obj, "getUrl", "url", "getPath", "path") ?: fallbackUrl
        val title = readString(obj, "getTitle", "title", "getName", "name") ?: fallbackTitle
        val cover = readString(obj, "getCoverUrl", "coverUrl", "getThumbnailUrl", "thumbnailUrl", "getCover", "cover")
        val author = readString(obj, "getAuthor", "author")
        val desc = readString(obj, "getDescription", "description", "getSummary", "summary")
        val genresRaw = readField(obj, "genres", "tags")
        val genres = when (genresRaw) {
            is List<*> -> genresRaw.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
            is String -> genresRaw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            else -> emptyList()
        }
        return SItem(
            url = url,
            title = title,
            thumbnailUrl = cover,
            author = author,
            description = desc,
            genres = genres,
            type = SourceContent.NOVEL,
        )
    }

    private fun mapChapter(obj: Any, index: Int): SChapter? {
        val url = readString(obj, "getUrl", "url", "getPath", "path") ?: return null
        val name = readString(obj, "getName", "name", "getTitle", "title") ?: "Chapter ${index + 1}"
        val num = readFloat(obj, "getChapterNumber", "chapterNumber", "getNumber", "number") ?: (index + 1).toFloat()
        val date = readLong(obj, "getDateUpload", "dateUpload", "getReleaseTime", "releaseTime") ?: 0L
        return SChapter(url = url, name = name, number = num, dateUpload = date)
    }

    private fun toList(raw: Any?): List<Any> = (raw as? Iterable<*>)?.filterNotNull().orEmpty()

    private fun invoke(methodName: String, vararg args: Any): Any? {
        val method = cls.methods.firstOrNull { m ->
            m.name == methodName && m.parameterTypes.size == args.size
        } ?: return null
        return method.invoke(delegate, *args)
    }

    private fun readField(target: Any, vararg names: String): Any? {
        val c = target.javaClass
        for (n in names) {
            val getter = "get" + n.replaceFirstChar { it.uppercaseChar() }
            c.methods.firstOrNull { (it.name == n || it.name == getter) && it.parameterCount == 0 }?.let {
                return runCatching { it.invoke(target) }.getOrNull()
            }
            runCatching { c.getField(n).get(target) }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun readString(vararg names: String): String? = readString(delegate, *names)
    private fun readString(target: Any, vararg names: String): String? = readField(target, *names)?.toString()?.takeIf { it.isNotBlank() }
    private fun readLong(vararg names: String): Long? = readLong(delegate, *names)
    private fun readLong(target: Any, vararg names: String): Long? = (readField(target, *names) as? Number)?.toLong()
    private fun readFloat(target: Any, vararg names: String): Float? = (readField(target, *names) as? Number)?.toFloat()
    private fun readBoolean(vararg names: String): Boolean? = readBoolean(delegate, *names)
    private fun readBoolean(target: Any, vararg names: String): Boolean? = readField(target, *names) as? Boolean
}
