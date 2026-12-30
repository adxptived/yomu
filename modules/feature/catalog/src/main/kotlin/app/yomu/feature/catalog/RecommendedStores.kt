package app.yomu.feature.catalog

/**
 * Well-known extension repositories offered in the Repositories tab, so the user does not have to look them up.
 * Use the published JSON index directly to avoid a missing legacy index request. Adding one still goes
 * through the usual preview (name, size, signing key) and confirmation.
 */
internal enum class RecommendedStoreKind { APK, LNREADER }

internal data class RecommendedStore(
    val name: String,
    val url: String,
    val description: Int,
    val website: String,
    val kind: RecommendedStoreKind = RecommendedStoreKind.APK,
)

internal fun RecommendedStore.repoLinkKind(): RepoLinkKind = when (kind) {
    RecommendedStoreKind.APK -> RepoLinkKind.TACHIYOMI
    RecommendedStoreKind.LNREADER -> RepoLinkKind.LNREADER
}

internal val RECOMMENDED_STORES = listOf(
    RecommendedStore("Keiyoushi", "https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.json", R.string.ext_rec_keiyoushi, "https://github.com/keiyoushi/extensions"),
    RecommendedStore("LNReader", "https://raw.githubusercontent.com/LNReader/lnreader-plugins/plugins/v3.0.0/.dist/plugins.min.json", R.string.ext_rec_lnreader, "https://github.com/LNReader/lnreader-plugins", RecommendedStoreKind.LNREADER),
    RecommendedStore("Yūzōnō", "https://raw.githubusercontent.com/zosetsu-repo/tachi-repo/repo/index.json", R.string.ext_rec_yuzono, "https://github.com/zosetsu-repo/tachi-repo"),
    RecommendedStore("Kavita", "https://raw.githubusercontent.com/Kareadita/tach-extension/repo/index.json", R.string.ext_rec_kavita, "https://github.com/Kareadita/tach-extension"),
    RecommendedStore("Suwayomi", "https://raw.githubusercontent.com/suwayomi/tachiyomi-extension/repo/index.json", R.string.ext_rec_suwayomi, "https://github.com/Suwayomi/tachiyomi-extension"),
)

/** Whether [storeUrl] (raw, github.com or jsDelivr address, with or without a trailing part) is the same repository as [rec]. */
internal fun RecommendedStore.matches(storeUrl: String): Boolean {
    val path = url.removePrefix("https://raw.githubusercontent.com/")
    val parts = path.split('/')
    val key = if (parts.size >= 2) "${parts[0]}/${parts[1]}".lowercase() else path.lowercase()
    val s = storeUrl.lowercase().replace("@", "/")
    return Regex("(^|/)${Regex.escape(key)}(/|$)").containsMatchIn(s)
}

/**
 * Human-readable repository label for [url]: prefers [customName], then a matching entry in [RECOMMENDED_STORES],
 * then `owner/repo` for GitHub / raw.githubusercontent.com URLs, and finally the host name.
 */
internal fun repoDisplayName(url: String, customName: String? = null): String {
    if (!customName.isNullOrBlank()) return customName
    RECOMMENDED_STORES.firstOrNull { it.matches(url) }?.let { return it.name }
    val withoutScheme = url.trim().substringAfter("://", url.trim())
    val authority = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    val host = authority.substringAfterLast('@').substringBefore(':').lowercase()
    if (host == "raw.githubusercontent.com" || host == "github.com") {
        val segments = withoutScheme.substringAfter('/', "").substringBefore('?').substringBefore('#')
            .split('/').filter { it.isNotBlank() }
        if (segments.size >= 2) return "${segments[0]}/${segments[1]}"
    }
    return host.ifBlank { url.trim() }
}
