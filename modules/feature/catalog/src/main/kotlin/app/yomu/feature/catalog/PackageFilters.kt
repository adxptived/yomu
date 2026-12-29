package app.yomu.feature.catalog

import app.yomu.data.source.AvailableExtension

internal data class PackageFilters(
    val languages: Set<String>,
    val grouped: Boolean,
    val provider: String? = null,
    val compatibleOnly: Boolean = false,
    val safeOnly: Boolean = false,
) {
    fun select(
        all: List<AvailableExtension>,
        installed: Set<String>,
        query: String,
        showNsfw: Boolean,
    ): List<ExtensionGroup> {
        val term = query.trim()
        val matches = all.asSequence()
            .filter { it.pkg !in installed && (provider == null || it.storeUrl == provider) }
            .filter { !it.isNsfw || (showNsfw && !safeOnly) }
            .filter { !compatibleOnly || it.isSupported }
            .filter { item ->
                if (term.isEmpty()) {
                    item.lang in languages || item.sources.any { it.lang in languages }
                } else {
                    item.name.contains(term, true) || item.pkg.contains(term, true) ||
                        item.storeName.contains(term, true) || item.storeUrl.publicAddress().contains(term, true) ||
                        item.sources.any { it.name.contains(term, true) || it.baseUrl.publicAddress().contains(term, true) }
                }
            }
            .distinctBy { it.pkg to it.storeUrl }
            .groupBy { if (grouped) it.lang else "" }
            .map { (language, packages) -> ExtensionGroup(language, packages.sortedBy { it.name.lowercase() }) }
        if (matches.size < 2) return matches
        return matches.sortedWith(compareBy<ExtensionGroup> { it.lang !in languages }
            .thenBy(ExtensionsViewModel.languageOrder()) { it.lang })
    }

    private fun String.publicAddress() = substringBefore('?').substringBefore('#').substringAfterLast('@')
}
