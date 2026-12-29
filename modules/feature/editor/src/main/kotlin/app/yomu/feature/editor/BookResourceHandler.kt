package app.yomu.feature.editor

import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.File
import java.net.URLEncoder

/** A file of the book that the editor's WebView may load, with the type it is served as. */
internal data class BookResource(val file: File, val mime: String)

/**
 * Resolves [path] inside [root] for the editor's WebView. A path that resolves outside [root] (a `..` segment, an
 * absolute path, a symlink) or whose type is not part of a book is refused. Pure, so the policy is testable without a
 * WebView.
 */
internal fun resolveBookResource(root: File, path: String): BookResource? {
    if (path.isEmpty() || path.endsWith("/")) return null
    val rootPath = root.canonicalFile.toPath()
    val canonical = runCatching { File(root, path).canonicalFile }.getOrNull() ?: return null
    if (!canonical.toPath().startsWith(rootPath) || !canonical.isFile) return null
    val mime = bookMime(canonical.name) ?: return null
    return BookResource(canonical, mime)
}

/** The content type of a book resource; null when a book should not contain such a file. */
internal fun bookMime(name: String): String? = when (name.substringAfterLast('.', "").lowercase()) {
    "xhtml", "html", "htm" -> "application/xhtml+xml"
    "xml", "ncx", "opf" -> "application/xml"
    "css" -> "text/css"
    "js" -> "application/javascript"
    "svg" -> "image/svg+xml"
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "avif" -> "image/avif"
    "bmp" -> "image/bmp"
    "woff" -> "font/woff"
    "woff2" -> "font/woff2"
    "ttf" -> "font/ttf"
    "otf" -> "font/otf"
    "txt" -> "text/plain"
    "json" -> "application/json"
    else -> null
}

/**
 * Serves the working copy of a book under one https origin (`https://appassets.androidplatform.net/book/`).
 *
 * The page, its stylesheets, images and fonts are files of the working copy. Only files below [root] are served, and
 * only the types a book may contain. The WebView itself has file and content access switched off, so this handler is
 * the only way a page can read the editor's files.
 */
internal class BookResourceHandler(private val root: File) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val resource = resolveBookResource(root, path) ?: return null
        val charset = if (resource.mime.startsWith("text/") || resource.mime.contains("xml") || resource.mime.contains("svg")) "UTF-8" else null
        return try {
            WebResourceResponse(resource.mime, charset, resource.file.inputStream())
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val DOMAIN = "appassets.androidplatform.net"
        const val PREFIX = "/book/"

        fun loader(root: File): WebViewAssetLoader =
            WebViewAssetLoader.Builder().setDomain(DOMAIN).addPathHandler(PREFIX, BookResourceHandler(root)).build()

        /** The https address of [relative] inside the book, encoded segment by segment. */
        fun url(relative: String): String {
            val path = relative.split('/').filter { it.isNotEmpty() }
                .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            return "https://$DOMAIN$PREFIX$path"
        }
    }
}
