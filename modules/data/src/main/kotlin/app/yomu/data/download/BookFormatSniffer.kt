package app.yomu.data.download

import app.yomu.data.format.FormatDetector
import java.io.File
import java.util.zip.ZipFile

/**
 * Inspects downloaded book file magic bytes and HTML challenge signatures when HTTP headers or URLs
 * omit a reliable file extension (common on OPDS catalogs, redirects, and Cloudflare-protected hosts).
 */
object BookFormatSniffer {
    private val CHALLENGE_MARKERS = listOf(
        "cf-browser-verification",
        "cf_chl_opt",
        "cf-turnstile",
        "challenges.cloudflare.com",
        "just a moment...",
        "checking your browser",
        "attention required! | cloudflare",
        "verify you are human",
        "ddos-guard",
        "g-recaptcha",
        "h-captcha",
    )

    /** True when [html] looks like a Cloudflare / Turnstile / CAPTCHA / anti-bot interstitial. */
    fun looksLikeChallengeHtml(html: String): Boolean {
        val sample = html.take(16_384).lowercase()
        if (sample.isBlank()) return false
        return CHALLENGE_MARKERS.any { it in sample }
    }

    /**
     * Detects a book file extension (including the leading dot, e.g. `.epub`) from [file]'s magic bytes,
     * or returns null when the format cannot be reliably identified.
     */
    fun detectExtension(file: File): String? {
        if (!file.isFile || file.length() < 4) return null
        val head = ByteArray(minOf(file.length(), 1024L).toInt())
        runCatching {
            file.inputStream().use { input ->
                var off = 0
                while (off < head.size) {
                    val n = input.read(head, off, head.size - off)
                    if (n <= 0) break
                    off += n
                }
            }
        }.onFailure { return null }

        // %PDF-
        if (head.size >= 5 && head[0] == 0x25.toByte() && head[1] == 0x50.toByte() &&
            head[2] == 0x44.toByte() && head[3] == 0x46.toByte() && head[4] == 0x2D.toByte()
        ) {
            return ".pdf"
        }
        // Rar!
        if (head.size >= 4 && head[0] == 0x52.toByte() && head[1] == 0x61.toByte() &&
            head[2] == 0x72.toByte() && head[3] == 0x21.toByte()
        ) {
            return ".cbr"
        }
        // 7z
        if (head.size >= 6 && head[0] == 0x37.toByte() && head[1] == 0x7A.toByte() &&
            head[2] == 0xBC.toByte() && head[3] == 0xAF.toByte() &&
            head[4] == 0x27.toByte() && head[5] == 0x1C.toByte()
        ) {
            return ".cb7"
        }
        // MOBI / PalmDOC: "BOOKMOBI" at offset 60
        if (head.size >= 68 && head.copyOfRange(60, 68).decodeToString() == "BOOKMOBI") {
            return ".mobi"
        }
        // ZIP container: distinguish EPUB, DOCX, CBZ
        if (head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() &&
            (head[2] == 0x03.toByte() || head[2] == 0x05.toByte())
        ) {
            return sniffZip(file)
        }
        // XML / FB2
        val textHead = head.decodeToString().trimStart('\uFEFF').trimStart()
        if (textHead.contains("<FictionBook", ignoreCase = true)) return ".fb2"
        return null
    }

    private fun sniffZip(file: File): String? = runCatching {
        ZipFile(file).use { zip ->
            val mimetype = zip.getEntry("mimetype")
            if (mimetype != null) {
                val content = zip.getInputStream(mimetype).use { app.yomu.data.book.EpubParser.readPrefix(it, 128).decodeToString().trim() }
                if (content.equals("application/epub+zip", ignoreCase = true)) return@use ".epub"
                if (content == "application/vnd.oasis.opendocument.text") return@use ".odt"
            }
            if (zip.getEntry("META-INF/container.xml") != null) return@use ".epub"
            if (zip.getEntry("word/document.xml") != null) return@use ".docx"
            var hasImages = false
            val entries = zip.entries()
            var checked = 0
            while (entries.hasMoreElements() && checked < 64) {
                val name = entries.nextElement().name
                checked++
                if (FormatDetector.isImage(name)) hasImages = true
            }
            when {
                hasImages -> ".cbz"
                else -> null
            }
        }
    }.getOrNull()
}
