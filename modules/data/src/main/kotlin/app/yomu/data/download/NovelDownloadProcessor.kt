package app.yomu.data.download

import app.yomu.core.common.AppError
import app.yomu.core.common.runCatchingApp
import app.yomu.data.book.EpubBuilder
import app.yomu.data.book.EpubMeta
import app.yomu.data.book.Xhtml
import app.yomu.data.catalog.ImageSniffer
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ChapterInfo
import app.yomu.source.await
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import timber.log.Timber
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest

/**
 * Validates, sanitizes, downloads embedded illustrations for offline novel chapters,
 * and compiles downloaded novel chapters into a self-contained EPUB 3 archive.
 */
object NovelDownloadProcessor {
    private const val MIN_TEXT_CHARS = 20
    private const val MAX_IMAGES_PER_CHAPTER = 40
    private const val MAX_IMAGE_BYTES = 16L * 1024 * 1024

    /**
     * Ensures [html] is real chapter content rather than an anti-bot challenge or empty stub.
     * Throws [AppError.NeedsWebView] for Cloudflare/CAPTCHA pages so the queue offers a Solve action.
     */
    fun validate(html: String, chapterUrl: String) {
        if (BookFormatSniffer.looksLikeChallengeHtml(html)) {
            throw AppError.NeedsWebView(chapterUrl)
        }
        val doc = Jsoup.parseBodyFragment(html)
        val textLen = doc.body().text().trim().length
        val hasImages = doc.select("img").isNotEmpty()
        if (textLen < MIN_TEXT_CHARS && !hasImages) {
            throw UnexpectedContentException("Chapter content is empty or too short ($textLen chars)")
        }
    }

    /** Removes scripts, styles, forms, iframes and tracking elements while preserving prose and images. */
    fun cleanHtml(html: String): String {
        val doc = Jsoup.parseBodyFragment(html)
        doc.select("script, style, iframe, noscript, form, button, input, nav, .ads, .advertisement").remove()
        doc.select("*").forEach { el ->
            el.attributes().asList().forEach { attr ->
                if (attr.key.startsWith("on", ignoreCase = true)) el.removeAttr(attr.key)
            }
        }
        Xhtml.configure(doc)
        return doc.body().html()
    }

    /**
     * Downloads embedded `<img>` assets referenced by [cleanBodyHtml] into [imagesDir] and rewrites their `src`
     * attributes to relative `images/<file>` paths. Individual broken images are skipped rather than failing
     * the chapter. Returns the rewritten XHTML fragment and the number of saved images.
     */
    suspend fun downloadImages(
        cleanBodyHtml: String,
        imagesDir: File,
        baseUrl: String?,
        client: OkHttpClient,
        headers: Map<String, String> = emptyMap(),
    ): Pair<String, Int> {
        val doc = Jsoup.parseBodyFragment(cleanBodyHtml, baseUrl.orEmpty())
        val imgs = doc.select("img")
        if (imgs.isEmpty()) {
            Xhtml.configure(doc)
            return doc.body().html() to 0
        }
        var saved = 0
        val seen = HashMap<String, String>()
        for (img in imgs) {
            if (saved >= MAX_IMAGES_PER_CHAPTER) break
            val rawSrc = img.attr("src").ifBlank { img.attr("data-src") }.ifBlank { img.attr("data-lazy-src") }.trim()
            if (rawSrc.isBlank() || rawSrc.startsWith("data:", ignoreCase = true) || rawSrc.startsWith("images/")) continue
            val resolved = resolveUrl(rawSrc, baseUrl) ?: continue
            val existingLocal = seen[resolved]
            if (existingLocal != null) {
                img.attr("src", existingLocal)
                img.removeAttr("data-src")
                img.removeAttr("data-lazy-src")
                img.removeAttr("srcset")
                continue
            }
            val downloaded = runCatchingApp {
                val req = Request.Builder().url(resolved).apply {
                    headers.forEach { (k, v) -> header(k, v) }
                    if (headers.keys.none { it.equals("Referer", ignoreCase = true) } && !baseUrl.isNullOrBlank()) {
                        header("Referer", baseUrl)
                    }
                }.get().build()
                client.newCall(req).await().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bodyLen = resp.body.contentLength()
                    if (bodyLen > MAX_IMAGE_BYTES) return@use null
                    val bytes = readBoundedImage(resp.body.byteStream(), MAX_IMAGE_BYTES) ?: return@use null
                    if (bytes.isEmpty()) return@use null
                    val ext = ImageSniffer.extension(bytes.take(32).toByteArray()) ?: return@use null
                    if (!imagesDir.isDirectory) imagesDir.mkdirs()
                    val name = "img_%03d.%s".format(java.util.Locale.ROOT, saved, ext)
                    File(imagesDir, name).writeBytes(bytes)
                    "images/$name"
                }
            }.onFailure { Timber.w(it, "Skipping novel illustration: %s", resolved) }.getOrNull()

            if (downloaded != null) {
                seen[resolved] = downloaded
                img.attr("src", downloaded)
                img.removeAttr("data-src")
                img.removeAttr("data-lazy-src")
                img.removeAttr("srcset")
                saved++
            }
        }
        Xhtml.configure(doc)
        return doc.body().html() to saved
    }

    /**
     * Compiles downloaded novel [chapters] (in reading order) into an EPUB 3 file written to [out],
     * including cover image, metadata, table of contents, and any offline illustrations stored alongside chapters.
     * Returns the number of chapters written.
     */
    fun exportToEpub(
        entry: CatalogEntry,
        chapters: List<ChapterInfo>,
        out: OutputStream,
        coverBytes: ByteArray? = null,
        coverMediaType: String = "image/jpeg",
    ): Int {
        val builder = EpubBuilder(
            EpubMeta(
                title = entry.title.ifBlank { "Novel" },
                authors = listOfNotNull(entry.author?.takeIf { it.isNotBlank() }),
                description = entry.description?.takeIf { it.isNotBlank() },
                subjects = entry.genres,
            ),
        )
        if (coverBytes != null && coverBytes.isNotEmpty()) {
            val ext = when {
                coverMediaType.contains("png") -> "png"
                coverMediaType.contains("webp") -> "webp"
                else -> "jpg"
            }
            builder.coverHref = builder.addResource("cover.$ext", coverMediaType, coverBytes)
        }
        var written = 0
        val indexChapters = mutableListOf<Triple<String, ChapterInfo, Int>>()
        chapters.forEachIndexed { idx, chapter ->
            val path = chapter.localPath ?: return@forEachIndexed
            val base = File(path)
            val html = ChapterDownloadFiles.readHtml(base) ?: return@forEachIndexed
            val doc = Jsoup.parse(html)
            val chapterDir = if (base.isDirectory) base else base.parentFile
            if (chapterDir != null) {
                val images = File(chapterDir, "images").absoluteFile
                val embedded = mutableMapOf<String, String>()
                doc.select("img[src]").forEach { img ->
                    val src = img.attr("src").trim()
                    if (src.startsWith("images/")) {
                        val imgFile = File(chapterDir, src).absoluteFile
                        if (imgFile.parentFile != images || imgFile.canonicalFile != imgFile ||
                            !imgFile.isFile || imgFile.length() !in 1..MAX_IMAGE_BYTES
                        ) {
                            img.removeAttr("src")
                        } else {
                            val href = embedded.getOrPut(src) {
                                builder.addFileResource("ch${idx}_${imgFile.name}", mediaTypeForImage(imgFile.extension), imgFile)
                            }
                            img.attr("src", "../$href")
                        }
                    }
                }
            }
            Xhtml.configure(doc)
            val body = doc.body().html()
            val firstHeading = doc.body().children().firstOrNull()
                ?.takeIf { it.tagName() in setOf("h1", "h2", "h3") }
                ?.text()?.trim()
            val alreadyHasHeading = firstHeading != null && firstHeading.equals(chapter.name.trim(), ignoreCase = true)
            val content = if (alreadyHasHeading) body else "<h1>${Xhtml.escape(chapter.name)}</h1>\n$body"
            val href = builder.addChapter(chapter.name, content, alreadyXhtml = true)
            indexChapters += Triple(href, chapter, idx)
            written++
        }
        if (written > 0) {
            val indexJson = buildJsonObject {
                put("version", 1)
                put("sourceId", entry.sourceId)
                put("entryUrl", entry.url)
                put("title", entry.title)
                put(
                    "chapters",
                    buildJsonArray {
                        indexChapters.forEach { (href, ch, _) ->
                            add(
                                buildJsonObject {
                                    put("href", href)
                                    put("url", ch.url)
                                    put("name", ch.name)
                                    put("number", ch.number)
                                },
                            )
                        }
                    },
                )
            }.toString()
            builder.addResource("yomu-index.json", "application/json", indexJson.toByteArray(Charsets.UTF_8))
            builder.write(out)
        }
        return written
    }

    /**
     * Generates a collision-resistant chapter filename slug anchored on [chapterUrl] so inserting
     * extra chapters into the middle of an online novel never swaps cached chapter files.
     */
    fun stableChapterSlug(chapterUrl: String, fallbackId: Long = 0L): String {
        val key = chapterUrl.trim().ifEmpty { "id:$fallbackId" }
        val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return "ch_" + hash.take(8).joinToString("") { "%02x".format(it) }
    }

    private fun readBoundedImage(input: java.io.InputStream, maxBytes: Long): ByteArray? = input.use { stream ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) return@use null
            out.write(buf, 0, n)
        }
        out.toByteArray()
    }

    private fun resolveUrl(raw: String, baseUrl: String?): String? {
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw
        if (raw.startsWith("//")) return "https:$raw"
        val base = baseUrl?.toHttpUrlOrNull() ?: return null
        return base.resolve(raw)?.toString()
    }

    private fun mediaTypeForImage(ext: String): String = when (ext.lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        else -> "image/jpeg"
    }
}
