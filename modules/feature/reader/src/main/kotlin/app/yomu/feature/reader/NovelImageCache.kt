package app.yomu.feature.reader

import app.yomu.data.catalog.ImageSniffer
import app.yomu.data.importing.readBounded
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal const val NOVEL_IMAGE_LIMIT = 10L * 1024 * 1024

internal fun loadNovelImage(file: File, privacy: PendingReaderProgress, fetch: () -> ByteArray?): ByteArray? {
    val generation = privacy.activeGeneration()
    if (generation != null && file.isFile && file.length() in 1..NOVEL_IMAGE_LIMIT) {
        val cached = runCatching { file.inputStream().use { it.readBounded(NOVEL_IMAGE_LIMIT) } }.getOrNull()
        if (cached != null && ImageSniffer.extension(cached) != null) return cached
    }
    val bytes = fetch() ?: return null
    if (generation != null && privacy.isCurrent(generation) && ImageSniffer.extension(bytes) != null) {
        // A cache failure must not prevent rendering the downloaded image.
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File.createTempFile("img", ".tmp", file.parentFile)
            try {
                tmp.writeBytes(bytes)
                if (privacy.isCurrent(generation)) {
                    Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                }
            } finally {
                tmp.delete()
            }
        }
    }
    return bytes
}
