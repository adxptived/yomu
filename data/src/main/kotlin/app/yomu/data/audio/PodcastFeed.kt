package app.yomu.data.audio

import app.yomu.domain.audio.EpisodeIdentity
import app.yomu.domain.model.AudioFiles
import app.yomu.domain.model.AudioOrigin
import app.yomu.domain.model.AudioTrack
import app.yomu.domain.model.AudiobookManifest
import app.yomu.domain.model.ChapterMarks
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.SAXParserFactory

/**
 * RSS and Atom feeds with audio enclosures (podcasts, LibriVox and Internet Archive book feeds) as an audiobook.
 * Episodes are put in listening order: a feed listing the newest first is reversed.
 */
object PodcastFeed {
    /** Soft default cap for small callers; streaming feeds accept up to [MAX_STREAM_FEED_BYTES]. */
    const val MAX_FEED_BYTES = 4L * 1024 * 1024

    /** Streaming parser safety limit so large 3000+ episode feeds parse completely without truncation. */
    const val MAX_STREAM_FEED_BYTES = 32L * 1024 * 1024

    private val RFC_NO_DOW = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm:ss Z", Locale.US)
    private val RFC_WITH_DOW = DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss Z", Locale.US)
    private val ZONE_OFFSETS = mapOf(
        "UTC" to "+0000",
        "GMT" to "+0000",
        "UT" to "+0000",
        "Z" to "+0000",
        "EST" to "-0500",
        "EDT" to "-0400",
        "CST" to "-0600",
        "CDT" to "-0500",
        "MST" to "-0700",
        "MDT" to "-0600",
        "PST" to "-0800",
        "PDT" to "-0700",
    )

    fun looksLikeFeed(head: String): Boolean {
        val start = head.trimStart().take(2048).lowercase()
        return start.startsWith("<?xml") && ("<rss" in start || "<feed" in start) || start.startsWith("<rss") || start.startsWith("<feed")
    }

    fun parse(xml: String, feedUrl: String, origin: AudioOrigin = AudioOrigin.PODCAST): AudiobookManifest? =
        parse(xml.byteInputStream(Charsets.UTF_8), feedUrl, origin, MAX_STREAM_FEED_BYTES)

    /**
     * Streams an RSS/Atom feed from [input] using SAX without buffering the whole XML in RAM.
     * Truncated or malformed feeds fail parsing and return `null` instead of returning a partial episode list.
     */
    fun parse(
        input: InputStream,
        feedUrl: String,
        origin: AudioOrigin = AudioOrigin.PODCAST,
        maxBytes: Long = MAX_STREAM_FEED_BYTES,
    ): AudiobookManifest? {
        val base = feedUrl.toHttpUrlOrNull()
        val handler = FeedSaxHandler(base)
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val limited = BoundedInputStream(input, maxBytes)
        val ok = runCatching {
            factory.newSAXParser().parse(limited, handler)
            true
        }.getOrElse { false }
        if (!ok || !handler.sawRootContainer || handler.dated.isEmpty()) return null
        val dated = handler.dated
        val first = dated.first().first
        val last = dated.last().first
        // A feed listing the newest first is reversed; a feed without dates keeps its own order.
        val ordered = if (first > 0 && last > 0 && first > last) dated.reversed() else dated
        return AudiobookManifest(
            title = handler.channelTitle ?: feedUrl,
            authors = listOfNotNull(handler.channelAuthor),
            description = handler.channelDescription?.let { Jsoup.parse(it).text().takeIf(String::isNotBlank) },
            language = handler.channelLanguage?.substringBefore('-')?.lowercase(),
            coverUrl = handler.channelCover,
            origin = origin,
            sourceUrl = feedUrl,
            tracks = ordered.map { it.second },
        )
    }

    /** "3906", "65:06" or "1:05:06" to milliseconds. */
    internal fun duration(text: String): Long? = text.trim().toLongOrNull()?.let { it * 1000 } ?: ChapterMarks.parseTime(text.trim())

    internal fun date(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        val collapsed = text.trim().replace(Regex("\\s+"), " ")
        val normalized = normalizeZone(collapsed)
        val withoutDow = normalized.substringAfter(", ", normalized)
        val candidates = if (withoutDow != normalized) listOf(normalized, withoutDow) else listOf(normalized)
        val formatters = listOf(
            DateTimeFormatter.RFC_1123_DATE_TIME,
            DateTimeFormatter.ISO_OFFSET_DATE_TIME,
            RFC_WITH_DOW,
            RFC_NO_DOW,
        )
        for (candidate in candidates) {
            for (f in formatters) {
                val parsed = runCatching { ZonedDateTime.parse(candidate, f).toInstant().toEpochMilli() }.getOrNull()
                if (parsed != null) return parsed
            }
        }
        return null
    }

    private fun normalizeZone(raw: String): String {
        val lastSpace = raw.lastIndexOf(' ')
        if (lastSpace <= 0) return raw
        val zone = raw.substring(lastSpace + 1).uppercase(Locale.US)
        val offset = ZONE_OFFSETS[zone] ?: return raw
        return raw.substring(0, lastSpace + 1) + offset
    }

    private class BoundedInputStream(input: InputStream, private val limit: Long) : FilterInputStream(input) {
        private var read = 0L

        override fun read(): Int {
            val b = super.read()
            if (b >= 0 && ++read > limit) throw IOException("Feed exceeds $limit bytes")
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                read += n
                if (read > limit) throw IOException("Feed exceeds $limit bytes")
            }
            return n
        }
    }

    private class FeedSaxHandler(
        private val base: okhttp3.HttpUrl?,
    ) : DefaultHandler() {
        var sawRootContainer = false
        var channelTitle: String? = null
        var channelAuthor: String? = null
        var channelDescription: String? = null
        var channelLanguage: String? = null
        var channelCover: String? = null
        val dated = ArrayList<Pair<Long, AudioTrack>>()

        private var inRoot = false
        private var rootDepth = 0
        private var depth = 0
        private var inItem = false
        private var itemDepth = 0
        private var inChannelImage = false
        private var inChannelAuthor = false

        private var itemTitle: String? = null
        private var itemDuration: String? = null
        private var itemDescription: String? = null
        private var itemPubDate: String? = null
        private var itemGuid: String? = null
        private var itemEnclosure: String? = null

        private val text = StringBuilder()
        private var captureText = false

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
            depth++
            val tag = qName.lowercase(Locale.US)
            if (!inRoot && (tag == "channel" || tag == "feed")) {
                inRoot = true
                sawRootContainer = true
                rootDepth = depth
                return
            }
            if (!inRoot) return

            if (!inItem && depth == rootDepth + 1 && (tag == "item" || tag == "entry")) {
                inItem = true
                itemDepth = depth
                itemTitle = null
                itemDuration = null
                itemDescription = null
                itemPubDate = null
                itemGuid = null
                itemEnclosure = null
                return
            }

            if (inItem && depth == itemDepth + 1) {
                when (tag) {
                    "enclosure" -> {
                        if (itemEnclosure == null) {
                            val type = attributes.getValue("type").orEmpty()
                            val url = attributes.getValue("url").orEmpty().trim()
                            if (url.isNotEmpty() && (type.startsWith("audio", ignoreCase = true) || AudioFiles.isAudio(url))) {
                                itemEnclosure = url
                            }
                        }
                    }
                    "link" -> {
                        if (itemEnclosure == null && attributes.getValue("rel").equals("enclosure", ignoreCase = true)) {
                            val type = attributes.getValue("type").orEmpty()
                            val href = attributes.getValue("href").orEmpty().trim()
                            if (href.isNotEmpty() && (type.startsWith("audio", ignoreCase = true) || AudioFiles.isAudio(href))) {
                                itemEnclosure = href
                            }
                        }
                    }
                    "media:content" -> {
                        if (itemEnclosure == null) {
                            val type = attributes.getValue("type").orEmpty()
                            val url = attributes.getValue("url").orEmpty().trim()
                            if (url.isNotEmpty() && (type.startsWith("audio", ignoreCase = true) || AudioFiles.isAudio(url))) {
                                itemEnclosure = url
                            }
                        }
                    }
                    "title", "itunes:duration", "description", "pubdate", "published", "updated", "guid", "id" -> {
                        text.setLength(0)
                        captureText = true
                    }
                }
                return
            }

            if (!inItem) {
                if (depth == rootDepth + 1) {
                    when (tag) {
                        "itunes:image" -> {
                            if (channelCover == null) {
                                channelCover = attributes.getValue("href")?.trim()?.takeIf { it.isNotEmpty() }
                            }
                        }
                        "image" -> inChannelImage = true
                        "author" -> inChannelAuthor = true
                        "title", "itunes:author", "description", "subtitle", "language", "logo", "icon" -> {
                            text.setLength(0)
                            captureText = true
                        }
                    }
                } else if (depth == rootDepth + 2) {
                    if ((inChannelImage && tag == "url") || (inChannelAuthor && tag == "name")) {
                        text.setLength(0)
                        captureText = true
                    }
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (captureText && text.length < 64_000) {
                text.append(ch, start, length.coerceAtMost(64_000 - text.length))
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            val tag = qName.lowercase(Locale.US)
            val value = if (captureText) text.toString().trim().takeIf { it.isNotEmpty() } else null
            captureText = false
            text.setLength(0)

            if (inItem) {
                if (depth == itemDepth + 1) {
                    when (tag) {
                        "title" -> if (itemTitle == null) itemTitle = value
                        "itunes:duration" -> if (itemDuration == null) itemDuration = value
                        "description" -> if (itemDescription == null) itemDescription = value
                        "pubdate", "published", "updated" -> if (itemPubDate == null) itemPubDate = value
                        "guid", "id" -> if (itemGuid == null) itemGuid = value
                    }
                } else if (depth == itemDepth && (tag == "item" || tag == "entry")) {
                    finishItem()
                    inItem = false
                }
            } else if (inRoot) {
                if (depth == rootDepth + 2) {
                    if (inChannelImage && tag == "url" && channelCover == null) channelCover = value
                    if (inChannelAuthor && tag == "name" && channelAuthor == null) channelAuthor = value
                } else if (depth == rootDepth + 1) {
                    when (tag) {
                        "image" -> inChannelImage = false
                        "author" -> inChannelAuthor = false
                        "title" -> if (channelTitle == null) channelTitle = value
                        "itunes:author" -> if (channelAuthor == null) channelAuthor = value
                        "description", "subtitle" -> if (channelDescription == null) channelDescription = value
                        "language" -> if (channelLanguage == null) channelLanguage = value
                        "logo", "icon" -> if (channelCover == null) channelCover = value
                    }
                } else if (depth == rootDepth && (tag == "channel" || tag == "feed")) {
                    inRoot = false
                }
            }
            depth--
        }

        private fun finishItem() {
            val address = itemEnclosure ?: return
            val url = (base?.resolve(address) ?: address.toHttpUrlOrNull())?.toString() ?: return
            val title = itemTitle ?: url.substringAfterLast('/').substringBefore('?')
            val durationMs = itemDuration?.let(::duration) ?: 0L
            val chapters = ChapterMarks.parse(itemDescription?.let { Jsoup.parse(it).wholeText() }, durationMs)
            val publishedAt = date(itemPubDate) ?: 0L
            val guid = itemGuid ?: EpisodeIdentity.of(null, url, title, publishedAt)
            dated += publishedAt to AudioTrack(title, url, durationMs, chapters, guid = guid, publishedAt = publishedAt)
        }
    }
}
