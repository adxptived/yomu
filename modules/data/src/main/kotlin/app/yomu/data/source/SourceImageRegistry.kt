package app.yomu.data.source

import app.yomu.core.network.HostHeaders
import app.yomu.data.source.tachiyomi.TachiyomiSource
import app.yomu.source.CatalogSource
import app.yomu.source.HttpSource
import app.yomu.sources.mangadex.MangaDexSource
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Per-host client routing and header registration for catalog cover requests.
 *
 * Extension sources often fetch covers through custom OkHttp clients (Cloudflare cookies, site interceptors,
 * custom headers). Registering both base hosts and seen thumbnail hosts ensures Coil uses the matching client
 * and headers even on cold restarts before a source is browsed.
 */
object SourceImageRegistry {
    private val clientsByHost = ConcurrentHashMap<String, () -> Call.Factory?>()

    /** Invoked when a new extension client host is registered so cover loaders can clear pre-ready failures and retry. */
    @Volatile var onUpdated: (() -> Unit)? = null

    fun register(url: String?, source: CatalogSource) {
        registerUrl(url, source)
    }

    fun registerUrl(url: String?, source: CatalogSource) {
        val host = hostOf(url)
        if (host.isEmpty()) return
        registerHost(host, source, originUrl = url)
    }

    fun unregisterUrl(url: String?) {
        HostHeaders.unregisterOrigin(url)
    }

    fun registerBaseUrls(sources: Iterable<CatalogSource>) {
        sources.forEach { source ->
            val candidates = buildList {
                source.homeUrl?.let(::add)
                (source as? HttpSource)?.baseUrl?.let(::add)
            }
            candidates.forEach { registerUrl(it, source) }
            val hasMangaDexHost = source is MangaDexSource || candidates.any { hostOf(it) == MANGADEX_WEB_HOST }
            if (hasMangaDexHost) {
                registerHost(MANGADEX_UPLOADS_HOST, source)
            }
        }
    }

    fun clientFor(host: String): Call.Factory? {
        val normalized = host.trim().lowercase()
        if (normalized.isEmpty()) return null
        return clientsByHost[normalized]?.invoke()
    }

    private fun registerHost(host: String, source: CatalogSource, originUrl: String? = null) {
        var addedClient = false
        if (source is TachiyomiSource) {
            addedClient = clientsByHost.put(host) { source.client } == null
        }
        val headers = runCatching { source.imageHeaders() }.getOrNull().orEmpty()
        if (headers.isNotEmpty()) {
            val origin = originUrl ?: source.homeUrl ?: (source as? HttpSource)?.baseUrl
            if (origin != null) {
                HostHeaders.registerOrigin(origin, headers)
            }
            HostHeaders.register(host, headers)
        }
        if (addedClient) {
            onUpdated?.invoke()
        }
    }

    private fun hostOf(url: String?): String {
        val raw = url?.trim()?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) } ?: return ""
        return raw.toHttpUrlOrNull()?.host?.lowercase()
            ?: raw.substringAfter("://", "")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .substringBefore(':')
                .trim()
                .lowercase()
    }

    private const val MANGADEX_WEB_HOST = "mangadex.org"
    private const val MANGADEX_UPLOADS_HOST = "uploads.mangadex.org"
}

internal fun normalizeImageUrl(raw: String?, baseUrl: String?): String? {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val cleanBase = baseUrl?.trim()?.trimEnd('/')
        ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
    return when {
        trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        trimmed.startsWith("//") -> "https:$trimmed"
        trimmed.startsWith("/") -> if (cleanBase != null) "$cleanBase$trimmed" else trimmed
        "://" !in trimmed && !trimmed.startsWith("data:", ignoreCase = true) ->
            if (cleanBase != null) "$cleanBase/$trimmed" else trimmed
        else -> trimmed
    }
}
