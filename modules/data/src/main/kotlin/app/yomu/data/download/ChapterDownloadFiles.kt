package app.yomu.data.download

import app.yomu.data.catalog.ImageSniffer
import app.yomu.data.format.FormatDetector
import app.yomu.data.importing.readBounded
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

    fun novelHtmlFile(file: File): File? = when {
        file.isDirectory -> File(file, "index.html").takeIf { it.isFile }
        file.isFile && file.extension.lowercase() in htmlExtensions -> file
        else -> null
    }

    fun readHtml(file: File): String? = runCatching {
        val target = novelHtmlFile(file) ?: return null
        target.readText().takeIf {
            val text = it.trimStart('\uFEFF').trim()
            text.startsWith("<") && text.contains("<html", ignoreCase = true) && text.endsWith("</html>", ignoreCase = true)
        }
    }.getOrNull()

    private const val MANIFEST_NAME = ".yomu-manifest"
    /** Minimum structurally valid size for PNG (8 sig + 25 IHDR + 12 IEND = 45 bytes) / JPEG / WebP. */
    private const val MIN_PNG_BYTES = 45L
    private const val MIN_IMAGE_BYTES = 36L
    private const val MAX_IMAGE_BYTES = 32L * 1024 * 1024

    /** Sibling hidden manifest file so the chapter folder itself stays pure image files. */
    fun manifestFileFor(dir: File): File = File(dir.parentFile, ".${dir.name}.yomu-manifest")

    /** Writes a manifest of expected page names, sizes and CRC32 checksums atomically for a Yomu-downloaded chapter folder (B1). */
    fun writeFolderManifest(dir: File, pageFiles: List<File>) {
        if (!dir.isDirectory) return
        val images = pageFiles.filter { it.isFile && FormatDetector.isImage(it.name) }.sortedBy { it.name }
        val lines = buildString {
            append("pages=").append(images.size).append('\n')
            images.forEach { f ->
                append(f.name).append('\t').append(f.length()).append('\t').append(crc32(f)).append('\n')
            }
        }
        val target = manifestFileFor(dir)
        val tmp = File(target.parentFile, "${target.name}.${System.nanoTime()}.tmp")
        runCatching {
            tmp.writeText(lines)
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        }.onFailure { tmp.delete() }
    }

    private fun crc32(file: File): Long {
        val crc = java.util.zip.CRC32()
        val buf = ByteArray(8192)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                crc.update(buf, 0, n)
            }
        }
        return crc.value
    }

    internal fun isImage(file: File): Boolean = file.isFile && FormatDetector.isImage(file.name) &&
        runCatching { ImageSniffer.extension(ImageSniffer.head(file)) != null }.getOrDefault(false)

    private data class ManifestEntry(val size: Long, val crc32: Long?)

    private fun validFolder(file: File, expectedPages: Int?): Boolean {
        val pages = file.listFiles { f -> FormatDetector.isImage(f.name) } ?: return false
        if (pages.isEmpty()) return false
        if (expectedPages != null && pages.size != expectedPages) return false
        // B1: If Yomu wrote a manifest for this chapter folder, verify every expected page, byte length and CRC32.
        // A corrupt/truncated manifest file fails validation rather than silently falling back to legacy mode.
        val manifest = manifestFileFor(file).takeIf { it.isFile } ?: File(file, MANIFEST_NAME).takeIf { it.isFile }
        if (manifest != null) {
            val expected = parseManifest(manifest) ?: return false
            if (pages.size != expected.size) return false
            val actualByName = pages.associateBy { it.name }
            if (expected.any { (name, entry) ->
                    val actual = actualByName[name] ?: return@any true
                    if (actual.length() != entry.size) return@any true
                    entry.crc32 != null && runCatching { crc32(actual) }.getOrNull() != entry.crc32
                }
            ) return false
        }
        return pages.all(::isImage)
    }

    private fun parseManifest(file: File): Map<String, ManifestEntry>? = runCatching {
        val lines = file.readLines()
        val count = lines.firstOrNull()?.removePrefix("pages=")?.toIntOrNull() ?: return@runCatching null
        val entries = lines.drop(1).mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size !in 2..3 || parts[0].isEmpty()) return@mapNotNull null
            val size = parts[1].toLongOrNull() ?: return@mapNotNull null
            val crc = if (parts.size == 3) (parts[2].toLongOrNull() ?: return@mapNotNull null) else null
            parts[0] to ManifestEntry(size, crc)
        }.toMap()
        if (entries.size != count) null else entries
    }.getOrNull()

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

    /** Deep offline verification ("ready for trip", B2): decodes image bounds for every page to catch truncated/corrupt payloads. */
    fun validDeep(type: ContentType, file: File, expectedPages: Int? = null): Boolean {
        if (!valid(type, file, expectedPages)) return false
        if (type == ContentType.NOVEL) return true
        return if (file.isDirectory) {
            val pages = file.listFiles { f -> FormatDetector.isImage(f.name) } ?: return false
            pages.all { f -> runCatching { f.inputStream().use(::decodesImage) }.getOrDefault(false) }
        } else {
            runCatching {
                ZipFile(file).use { zip ->
                    val pages = zip.entries().asSequence().filter { !it.isDirectory && FormatDetector.isImage(it.name) }.toList()
                    pages.all { page -> zip.getInputStream(page).use(::decodesImage) }
                }
            }.getOrDefault(false)
        }
    }

    private fun decodesImage(input: InputStream): Boolean {
        val bytes = runCatching { input.readBounded(MAX_IMAGE_BYTES) }.getOrNull() ?: return false
        if (bytes.size < MIN_IMAGE_BYTES) return false
        val ext = ImageSniffer.extension(bytes.copyOf(minOf(bytes.size, ImageSniffer.HEAD_SIZE))) ?: return false
        when (ext) {
            "png" -> {
                if (bytes.size < MIN_PNG_BYTES) return false
                val width = readIntBE(bytes, 16)
                val height = readIntBE(bytes, 20)
                if (width <= 0 || height <= 0) return false
                var hasIend = false
                for (i in maxOf(8, bytes.size - 32)..(bytes.size - 4)) {
                    if (bytes[i] == 0x49.toByte() && bytes[i + 1] == 0x45.toByte() &&
                        bytes[i + 2] == 0x4E.toByte() && bytes[i + 3] == 0x44.toByte()
                    ) {
                        hasIend = true
                        break
                    }
                }
                if (!hasIend) return false
            }
            "jpg" -> {
                // Verify JPEG ends with EOI marker (0xFF 0xD9) within trailing padding.
                var hasEoi = false
                for (i in maxOf(2, bytes.size - 16)..(bytes.size - 2)) {
                    if (bytes[i] == 0xFF.toByte() && bytes[i + 1] == 0xD9.toByte()) {
                        hasEoi = true
                        break
                    }
                }
                if (!hasEoi) return false
            }
            "webp" -> {
                if (bytes.size < 12) return false
                val riffSize = readIntLE(bytes, 4).toLong() and 0xFFFFFFFFL
                if (riffSize < 4L || bytes.size < riffSize + 8L) return false
            }
        }
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds) }
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            // Decode a bounded downsampled bitmap to catch corrupt pixel streams even when headers are intact.
            var sample = 1
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxDim / sample > 256) sample *= 2
            val decodeOpts = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
            }
            val bmp = runCatching { android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) }.getOrNull()
                ?: return false
            bmp.recycle()
            return true
        }
        // On Android (real BitmapFactory) outWidth <= 0 with mimeType set or invalid image means decode failure.
        // Only fall back to container-level checks above when running on JVM/Robolectric stubs (outWidth == 0 && outMimeType == null).
        return bounds.outWidth == 0 && bounds.outHeight == 0 && bounds.outMimeType == null
    }

    private fun readIntBE(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    private fun readIntLE(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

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
