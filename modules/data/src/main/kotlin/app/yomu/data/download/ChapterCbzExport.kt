package app.yomu.data.download

import app.yomu.core.common.Files
import java.io.File
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Packs the images of one downloaded chapter into a single CBZ: pages keep their numeric order and an optional
 * ComicInfo.xml travels with them, so the archive opens the same way in another reader.
 */
object ChapterCbzExport {
    /** Writes [pages] (sorted by file name) into [out]; returns how many pages were written. */
    fun write(pages: List<File>, out: OutputStream, comicInfo: String? = null): Int {
        require(pages.isNotEmpty()) { "No pages to export" }
        val ordered = pages.sortedBy { it.name }
        ZipOutputStream(out.buffered()).use { zip ->
            val buf = ByteArray(64 * 1024)
            ordered.forEach { page ->
                val size = page.length()
                val crc = CRC32()
                page.inputStream().use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        crc.update(buf, 0, n)
                    }
                }
                val entry = ZipEntry(page.name).apply {
                    method = ZipEntry.STORED
                    this.size = size
                    compressedSize = size
                    this.crc = crc.value
                }
                zip.putNextEntry(entry)
                page.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            if (!comicInfo.isNullOrBlank()) {
                val entry = ZipEntry("ComicInfo.xml").apply { method = ZipEntry.DEFLATED }
                zip.putNextEntry(entry)
                zip.write(comicInfo.toByteArray())
                zip.closeEntry()
            }
        }
        return ordered.size
    }

    /** A safe file name for the system "create document" dialog. */
    fun suggestedName(title: String): String {
        val base = Files.sanitize(title.trim().ifBlank { "chapter" }).removeSuffix(".cbz")
        return "$base.cbz"
    }
}
