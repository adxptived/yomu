package eu.kanade.tachiyomi.source

/**
 * Marker interface for Tsundoku / Tachiyomi `source-api 1.6` novel APK extensions.
 * Binary-compatible Apache-2.0 contract; extensions may either implement [NovelSource]
 * or override [Source.isNovelSource] and [Source.fetchPageText].
 */
@Suppress("unused")
interface NovelSource : Source {
    override val isNovelSource: Boolean
        get() = true
}
