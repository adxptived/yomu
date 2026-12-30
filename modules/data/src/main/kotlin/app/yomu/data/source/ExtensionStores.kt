package app.yomu.data.source

import app.yomu.compat.tachiyomi.TachiyomiCompat
import app.yomu.data.importing.readBounded
import app.yomu.source.SourceContent
import app.yomu.source.await
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InputStream
import java.net.URLDecoder
import java.util.zip.GZIPInputStream

// Protobuf JSON encodes enum names, while binary indexes and older JSON use numbers.
internal object WarningCode : KSerializer<Int> {
    override val descriptor = PrimitiveSerialDescriptor("ContentWarningCode", PrimitiveKind.INT)
    override fun serialize(encoder: Encoder, value: Int) = encoder.encodeInt(value)
    override fun deserialize(decoder: Decoder): Int {
        if (decoder !is JsonDecoder) return decoder.decodeInt()
        return when (val value = decoder.decodeJsonElement().jsonPrimitive.content) {
            "CONTENT_WARNING_SAFE" -> 1
            "CONTENT_WARNING_MIXED" -> 2
            "CONTENT_WARNING_NSFW" -> 3
            else -> value.toIntOrNull() ?: 3
        }
    }
}

enum class ContentWarning { SAFE, MIXED, NSFW }

/** An extension repository ("store"): its index location, display name and the key its extensions are signed with. */
data class StoreInfo(
    val url: String,
    val indexUrl: String,
    val name: String,
    val badge: String,
    val signingKey: String?,
    val website: String?,
    val isLegacy: Boolean,
    val extensionListUrl: String?,
)

data class AvailableSource(val id: Long, val name: String, val lang: String, val baseUrl: String)

/** An extension offered by a store. */
data class AvailableExtension(
    val storeUrl: String,
    val storeName: String,
    val name: String,
    val pkg: String,
    val apkUrl: String,
    val iconUrl: String?,
    val lang: String,
    val versionCode: Long,
    val versionName: String,
    val libVersion: Double?,
    val contentWarning: ContentWarning,
    val sources: List<AvailableSource>,
    val content: SourceContent = SourceContent.MANGA,
) {
    /** Tachiyomi/Mihon extensions declare lib 1.x; Yomu's own extensions use the Yomu API instead. */
    val isSupported: Boolean get() = libVersion == null || TachiyomiCompat.isLibVersionSupported(libVersion)
    val isNsfw: Boolean get() = contentWarning == ContentWarning.NSFW
    val languages: Set<String> get() = sources.map { it.lang }.toSet().ifEmpty { setOf(lang) }
}

/**
 * Reads extension stores in the formats used by Mihon/Tachiyomi repositories:
 * - legacy `index.min.json` (+ `repo.json` with name and signing key next to it),
 * - `repo.json` pointing to an `index_v2`,
 * - index v2: protobuf (optionally gzip) or JSON `NetworkExtensionStore`, with the list embedded or at a separate URL.
 */
@OptIn(ExperimentalSerializationApi::class)
class ExtensionStores(private val client: () -> OkHttpClient) {
    private val json =
        Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false; coerceInputValues = true }
    private val protoBuf = ProtoBuf

    /**
     * Normalizes what the user typed: "Add to Mihon/Tachiyomi" links, GitHub repo pages, folders and bare hosts become
     * an index URL; a scheme pasted over another one ("https://https://…") and stray spaces are dropped.
     */
    fun normalize(input: String): String {
        var u = input.trim()
        // tachiyomi://add-repo?url=… and mihon://extension-store?url=… carry the address in a parameter
        Regex("""^(?:tachiyomi|mihon)://[^?]*\?(?:.*&)?url=([^&#]+)""", RegexOption.IGNORE_CASE).find(u)?.let { m ->
            u = runCatching { URLDecoder.decode(m.groupValues[1], "UTF-8") }.getOrDefault(m.groupValues[1])
        }
        u = u.replace(Regex("""\s+"""), "").removeSuffix("/")
        Regex("""^(?:https?://)+(https?://)""", RegexOption.IGNORE_CASE).find(u)?.let { m -> u = m.groupValues[1] + u.substring(m.range.last + 1) }
        Regex("""^(https?)://""", RegexOption.IGNORE_CASE).find(u)?.let { m -> u = m.groupValues[1].lowercase() + u.substring(m.groupValues[1].length) }
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u.removePrefix("//")
        // https://github.com/owner/repo/tree/branch -> raw files of that branch
        Regex("""^https://github\.com/([^/]+)/([^/]+)/(?:tree|blob)/([^/]+)/?(.*)$""").find(u)?.let { m ->
            val (owner, repo, branch, rest) = m.destructured
            u = "https://raw.githubusercontent.com/$owner/$repo/$branch" + if (rest.isNotEmpty()) "/$rest" else ""
        }
        val last = u.substringAfterLast('/')
        if (u.startsWith("http://")) {
            // A loopback index is a local development store; anything else over plain HTTP can be replaced in transit.
            val host = runCatching { java.net.URI(u).host }.getOrNull()
            val loopback = host == "localhost" || host == "127.0.0.1" || host == "::1" || host?.startsWith("127.") == true
            if (!loopback) throw IOException("Extension stores must use https://: a plain-HTTP index can be replaced on the way")
        }
        return if (last.contains('.') && !u.substringAfter("://").substringBefore('/').endsWith(last)) u else "$u/index.min.json"
    }

    private val resolvedIndexV2 = java.util.concurrent.ConcurrentHashMap<String, String>()

    suspend fun fetch(url: String): Pair<StoreInfo, List<AvailableExtension>> {
        val target = resolvedIndexV2[url] ?: url
        return try {
            resolve(url, target, depth = 0)
        } catch (e: IOException) {
            if (target != url) {
                resolvedIndexV2.remove(url)
                resolve(url, url, depth = 0)
            } else {
                throw e
            }
        }
    }

    private suspend fun resolve(original: String, indexUrl: String, depth: Int): Pair<StoreInfo, List<AvailableExtension>> {
        if (depth > 3) throw IOException("Too many redirects in store index")
        val bytes = try {
            get(indexUrl)
        } catch (missing: MissingIndex) {
            if (!indexUrl.endsWith("/index.min.json")) throw missing
            return resolve(original, indexUrl.removeSuffix("index.min.json") + "index.json", depth + 1)
        }
        val first = bytes.firstOrNull { !it.toInt().toChar().isWhitespace() }?.toInt()?.toChar()
        return when (first) {
            '[' -> {
                val list = json.decodeFromString<List<LegacyExtension>>(bytes.decodeToString())
                val base = indexUrl.substringBeforeLast('/')
                val meta = runCatching { json.decodeFromString<LegacyRepo>(get("$base/repo.json").decodeToString()) }.getOrNull()
                if (meta?.indexV2 != null && depth == 0) {
                    runCatching {
                        return resolve(original, meta.indexV2, depth + 1).also { resolvedIndexV2[original] = meta.indexV2 }
                    }
                }
                val store = StoreInfo(
                    url = original, indexUrl = indexUrl,
                    name = meta?.meta?.name ?: hostOf(indexUrl), badge = meta?.meta?.shortName ?: meta?.meta?.name ?: hostOf(indexUrl),
                    signingKey = meta?.meta?.signingKeyFingerprint?.lowercase(), website = meta?.meta?.website,
                    isLegacy = true, extensionListUrl = null,
                )
                store to list.filter { it.pkg.isNotBlank() }.map { it.toAvailable(store, base) }
            }
            '{' -> {
                val text = bytes.decodeToString()
                val legacy = runCatching { json.decodeFromString<LegacyRepo>(text) }.getOrNull()
                if (legacy != null) {
                    if (legacy.indexV2 != null) return resolve(original, legacy.indexV2, depth + 1)
                    // repo.json of a legacy store: the list is next to it
                    val base = indexUrl.substringBeforeLast('/')
                    return resolve(original, "$base/index.min.json", depth + 1)
                }
                fromNetworkStore(original, indexUrl, json.decodeFromString<NetworkStore>(text))
            }
            else -> fromNetworkStore(original, indexUrl, protoBuf.decodeFromByteArray(NetworkStore.serializer(), bytes))
        }
    }

    private suspend fun fromNetworkStore(original: String, indexUrl: String, s: NetworkStore): Pair<StoreInfo, List<AvailableExtension>> {
        val store = StoreInfo(
            url = original, indexUrl = indexUrl, name = s.name.ifBlank { hostOf(indexUrl) }, badge = s.badgeLabel.ifBlank { s.name },
            signingKey = s.signingKey.lowercase().ifBlank { null }, website = s.contact?.website, isLegacy = false,
            extensionListUrl = s.extensionListUrl,
        )
        val list = s.extensionList ?: s.extensionListUrl?.let { listUrl ->
            val bytes = get(listUrl)
            if (bytes.firstOrNull()?.toInt()?.toChar() == '{') {
                json.decodeFromString<NetworkStore.ExtensionList>(bytes.decodeToString())
            } else {
                protoBuf.decodeFromByteArray(NetworkStore.ExtensionList.serializer(), bytes)
            }
        }
        return store to list?.extensions.orEmpty().map { it.toAvailable(store) }
    }

    private class MissingIndex(url: String) : IOException("HTTP 404 for $url")

    private suspend fun get(url: String): ByteArray {
        val response = client().newCall(Request.Builder().url(url).header("Accept", "*/*").build()).await()
        return response.use { r ->
            if (r.code == 404) throw MissingIndex(url)
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} for $url")
            r.body.byteStream().use(::readStoreBytes)
        }
    }

    private fun hostOf(url: String) = url.substringAfter("://").substringBefore('/')

    companion object {
        /**
         * Store indexes are remote input. Keep both the compressed response and a gzip expansion bounded so a
         * malicious repository cannot make an index fetch allocate until the process is killed.
         */
        const val MAX_STORE_BYTES: Long = 32L * 1024 * 1024

        internal fun parseSourceContent(raw: String?): SourceContent = when (raw?.trim()?.uppercase()) {
            "BOOK", "BOOKS" -> SourceContent.BOOK
            "AUDIO", "AUDIOBOOK", "AUDIOBOOKS" -> SourceContent.AUDIO
            "NOVEL", "NOVELS" -> SourceContent.NOVEL
            else -> SourceContent.MANGA
        }
    }

    // region network models (same wire format as Mihon's extension stores)

    @Serializable
    data class LegacyRepo(@SerialName("index_v2") val indexV2: String? = null, val meta: Meta) {
        @Serializable
        data class Meta(val name: String, val shortName: String? = null, val website: String? = null, val signingKeyFingerprint: String? = null)
    }

    @Serializable
    data class LegacyExtension(
        val name: String = "",
        val pkg: String = "",
        val apk: String = "",
        val lang: String = "all",
        val code: Long = 0,
        val version: String = "",
        val nsfw: Int = 0,
        val content: String? = null,
        val sources: List<LegacySource>? = null,
    ) {
        fun toAvailable(store: StoreInfo, base: String): AvailableExtension {
            val rawApkUrl = if (apk.startsWith("http://") || apk.startsWith("https://")) apk else "$base/apk/$apk"
            val parsedContent = parseSourceContent(content)
            val isYomuNative = pkg.startsWith("app.yomu.extension") || name.startsWith("Yomu: ") || !content.isNullOrBlank()
            return AvailableExtension(
                storeUrl = store.url, storeName = store.name,
                name = name.removePrefix("Tachiyomi: ").removePrefix("Yomu: "),
                pkg = pkg,
                apkUrl = rawApkUrl,
                iconUrl = "$base/icon/$pkg.png",
                lang = lang, versionCode = code, versionName = version,
                libVersion = if (isYomuNative) null else version.substringBeforeLast('.').toDoubleOrNull(),
                contentWarning = if (nsfw == 1) ContentWarning.NSFW else ContentWarning.SAFE,
                sources = sources.orEmpty().map { AvailableSource(it.id.toLongOrNull() ?: 0, it.name.ifBlank { name }, it.lang.ifBlank { lang }, it.baseUrl) },
                content = parsedContent,
            )
        }
    }

    @Serializable
    data class LegacySource(val name: String = "", val lang: String = "", val id: String = "", val baseUrl: String = "")

    @Serializable
    data class NetworkStore(
        @ProtoNumber(1) val name: String = "",
        @ProtoNumber(2) val badgeLabel: String = "",
        @ProtoNumber(3) val signingKey: String = "",
        @ProtoNumber(4) val contact: Contact? = null,
        @ProtoNumber(101) val extensionList: ExtensionList? = null,
        @ProtoNumber(102) val extensionListUrl: String? = null,
    ) {
        @Serializable
        data class Contact(@ProtoNumber(1) val website: String = "", @ProtoNumber(2) val discord: String? = null)

        @Serializable
        data class ExtensionList(@ProtoNumber(1) val extensions: List<Extension> = emptyList())

        @Serializable
        data class Extension(
            @ProtoNumber(1) val name: String = "",
            @ProtoNumber(2) val packageName: String = "",
            @ProtoNumber(3) val resources: Resources = Resources(),
            @ProtoNumber(4) val extensionLib: String = "",
            @ProtoNumber(5) val versionCode: Long = 0,
            @ProtoNumber(6) val versionName: String = "",
            @ProtoNumber(7) @Serializable(with = WarningCode::class) val contentWarning: Int = 0,
            @ProtoNumber(8) val sources: List<Source> = emptyList(),
        ) {
            fun toAvailable(store: StoreInfo): AvailableExtension {
                val langs = sources.map { it.language }.toSet()
                return AvailableExtension(
                    storeUrl = store.url, storeName = store.name, name = name, pkg = packageName,
                    apkUrl = resources.apkUrl, iconUrl = resources.iconUrl.ifBlank { null },
                    lang = if (langs.size == 1) langs.first() else "all",
                    versionCode = versionCode, versionName = versionName, libVersion = extensionLib.toDoubleOrNull(),
                    contentWarning = when (contentWarning) { 2 -> ContentWarning.MIXED; 3 -> ContentWarning.NSFW; else -> ContentWarning.SAFE },
                    sources = sources.map { AvailableSource(it.id, it.name, it.language, it.homeUrl) },
                )
            }
        }

        @Serializable
        data class Resources(@ProtoNumber(1) val apkUrl: String = "", @ProtoNumber(2) val iconUrl: String = "")

        @Serializable
        data class Source(
            @ProtoNumber(1) val id: Long = 0,
            @ProtoNumber(2) val name: String = "",
            @ProtoNumber(3) val language: String = "",
            @ProtoNumber(4) val homeUrl: String = "",
            @ProtoNumber(5) val mirrorUrls: List<String> = emptyList(),
            @ProtoNumber(7) val message: String? = null,
        )
    }
    // endregion
}

/** Reads one extension-store response, accepting the optional gzip encoding without an unbounded readBytes(). */
internal fun readStoreBytes(input: InputStream, maxBytes: Long = ExtensionStores.MAX_STORE_BYTES): ByteArray {
    val bytes = input.readBounded(maxBytes)
    return if (bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
        GZIPInputStream(bytes.inputStream()).use { it.readBounded(maxBytes) }
    } else {
        bytes
    }
}
