package app.yomu.data.download

import app.yomu.data.catalog.ImageSniffer
import app.yomu.data.format.FormatDetector
import app.yomu.domain.model.ContentType
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/** Files in the offline index must contain readable chapter data independently of their path. */
object ChapterDownloadFiles {
    private val htmlExtensions = setOf("html", "htm", "xhtml")

    fun valid(type: ContentType, file: File, expectedPages: Int? = null): Boolean = when {
        type == ContentType.NOVEL -> readHtml(file) != null
        file.isDirectory -> validFolder(file, expectedPages)
        file.isFile && file.extension.lowercase() == "cbz" -> validArchive(file, expectedPages)
        else -> false
    }

    fun readHtml(file: File): String? = runCatching {
        if (!file.isFile || file.extension.lowercase() !in htmlExtensions) return null
        file.readText().takeIf {
            val text = it.trimStart('\uFEFF').trim()
            text.startsWith("<") && text.contains("<html", ignoreCase = true) && text.endsWith("</html>", ignoreCase = true)
        }
    }.getOrNull()

    internal fun isImage(file: File): Boolean = file.isFile && FormatDetector.isImage(file.name) &&
        runCatching { ImageSniffer.extension(ImageSniffer.head(file)) != null }.getOrDefault(false)

    private fun validFolder(file: File, expectedPages: Int?): Boolean {
        val pages = file.listFiles { f -> FormatDetector.isImage(f.name) } ?: return false
        return pages.isNotEmpty() && (expectedPages == null || pages.size == expectedPages) && pages.all(::isImage)
    }

    private fun validArchive(file: File, expectedPages: Int?): Boolean = runCatching {
        ZipFile(file).use { zip ->
            val pages = zip.entries().asSequence()
                .filter { !it.isDirectory && FormatDetector.isImage(it.name) }
                .toList()
            pages.isNotEmpty() && (expectedPages == null || pages.size == expectedPages) &&
                pages.map { it.name }.toSet().size == pages.size &&
                pages.all { page -> page.size > 0 && zip.getInputStream(page).use(::hasImageHeader) }
        }
    }.getOrDefault(false)

    private fun hasImageHeader(input: InputStream): Boolean {
        val head = ByteArray(ImageSniffer.HEAD_SIZE)
        var n = 0
        while (n < head.size) {
            val read = input.read(head, n, head.size - n)
            if (read < 0) break
            n += read
        }
        return ImageSniffer.extension(head.copyOf(n)) != null
    }
}
