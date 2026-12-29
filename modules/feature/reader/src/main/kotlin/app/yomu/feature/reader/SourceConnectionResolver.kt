package app.yomu.feature.reader

import android.content.Context
import app.yomu.core.network.DataSaver
import app.yomu.data.book.PageSource
import app.yomu.data.book.PageSources
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.download.ChapterDownloadFiles
import app.yomu.domain.model.ChapterInfo
import app.yomu.domain.model.ContentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The reader's source-connection facade: one place decides how an online chapter is reached, what its content can
 * render and how much may be preloaded. These are the decisions that used to be repeated at every online open site in
 * [ReaderViewModel]; this class only reorganises them, it adds no source and no new dependency (the context and the
 * catalog are already injected into the ViewModel).
 */
class SourceConnectionResolver(
    private val context: Context,
    private val catalog: CatalogRepository,
) {
    enum class Route { DOWNLOADED, SOURCE }
    enum class WindowMode { TEXT, PAGES }

    fun routeOf(chapter: ChapterInfo): Route =
        if (chapter.downloaded || chapter.localPath != null) Route.DOWNLOADED else Route.SOURCE

    /** An indexed offline copy is opened locally or reported as needing a new download. */
    suspend fun openPages(chapter: ChapterInfo): PageSource {
        if (routeOf(chapter) == Route.DOWNLOADED) {
            val file = chapter.localPath?.let(::File)
            val local = withContext(Dispatchers.IO) {
                if (chapter.downloaded && file != null && (file.isDirectory || (file.isFile && file.length() > 0L))) {
                    runCatching { PageSources.openOfflineChapter(context, chapter.id, file) }.getOrNull()
                } else null
            }
            if (local != null) return local
            catalog.rejectOfflineChapter(chapter, file?.exists() != true)
        }
        val (source, pages) = catalog.pages(chapter.id)
        val localArchiveUri = pages.singleOrNull()?.imageUrl
            ?.takeIf { it.startsWith(app.yomu.sources.local.LocalSource.LOCAL_ARCHIVE_PREFIX) }
            ?.removePrefix(app.yomu.sources.local.LocalSource.LOCAL_ARCHIVE_PREFIX)
        if (localArchiveUri != null) {
            return withContext(Dispatchers.IO) {
                PageSources.openLocalArchive(context, chapter.id, android.net.Uri.parse(localArchiveUri), chapter.name)
            }
        }
        return withContext(Dispatchers.IO) {
            catalog.onlinePages(source, pages, "ch_${chapter.id}")
        }
    }

    /** Which kind of window an online title opens: bounded text document or bounded manga pages. */
    fun windowMode(type: ContentType): WindowMode = if (isTextContent(type)) WindowMode.TEXT else WindowMode.PAGES

    companion object {
        /** Novels, books and audiobooks are laid out as text; everything else is drawn as pages. */
        fun isTextContent(type: ContentType): Boolean =
            type == ContentType.NOVEL || type == ContentType.BOOK || type == ContentType.AUDIO

        fun showImageCanvas(type: ContentType): Boolean = !isTextContent(type)

        /** Data saver caps preloading of network chapters only; local books are already on the device. */
        fun preloadLimit(dataSaverActive: Boolean, online: Boolean): Int? {
            if (!online || !dataSaverActive) return null
            return when (DataSaver.preloadPolicy) {
                app.yomu.core.network.DataSaverPreloadPolicy.STANDARD -> null
                app.yomu.core.network.DataSaverPreloadPolicy.ONE_PAGE -> DataSaver.PRELOAD_PAGES
                app.yomu.core.network.DataSaverPreloadPolicy.OFF -> 0
            }
        }

        /** True when the content already on screen can be swapped into the new window without a loading state. */
        fun isWindowed(mode: WindowMode, textOpen: Boolean, pagesOpen: Boolean): Boolean =
            (mode == WindowMode.TEXT && textOpen) || (mode == WindowMode.PAGES && pagesOpen)
    }
}
