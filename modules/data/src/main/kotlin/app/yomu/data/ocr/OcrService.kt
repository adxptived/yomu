package app.yomu.data.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import app.yomu.core.database.OcrCacheEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.data.translation.awaitTask
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A recognised text block in image pixel coordinates. */
@Serializable
data class OcrBlock(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun contains(x: Int, y: Int, slop: Int = 12) = x in (left - slop)..(right + slop) && y in (top - slop)..(bottom + slop)
}

/** On-device OCR with ML Kit (Latin, Japanese, Chinese and Korean scripts). Results are cached per page key. */
class OcrService(private val db: YomuDatabase) {
    private val recognizers = HashMap<String, TextRecognizer>()
    private val inFlight = java.util.concurrent.atomic.AtomicInteger(0)
    private val serializer = ListSerializer(OcrBlock.serializer())

    private fun recognizer(lang: String): TextRecognizer = synchronized(recognizers) {
        val script = when (lang) {
            "ja" -> "ja"
            "zh" -> "zh"
            "ko" -> "ko"
            else -> "latin"
        }
        recognizers.getOrPut(script) {
            when (script) {
                "ja" -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
                "zh" -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
                "ko" -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
                else -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            }
        }
    }

    suspend fun recognize(bitmap: Bitmap, lang: String, cacheKey: String? = null, recycleAfter: Boolean = false): List<OcrBlock> {
        val key = cacheKey?.let { "$it|$lang|v3" }
        key?.let { k ->
            val cached = db.ocrCache().get(k)
            if (cached != null) {
                // A corrupted row must not disable OCR of that page forever: drop it and recognize again.
                val decoded = runCatching { Json.decodeFromString(serializer, cached.blocksJson) }.getOrNull()
                if (decoded != null) {
                    if (recycleAfter && !bitmap.isRecycled) bitmap.recycle()
                    return decoded
                }
                db.ocrCache().remove(k)
            }
        }
        inFlight.incrementAndGet()
        val rawBlocks = try {
            val primary = if (bitmap.height > bitmap.width * 2.4f && bitmap.height > TILE_HEIGHT) {
                recognizeTiled(bitmap, lang)
            } else {
                recognizeSingle(bitmap, lang, yOffset = 0)
            }
            if (primary.isEmpty() && lang != "latin") {
                if (bitmap.height > bitmap.width * 2.4f && bitmap.height > TILE_HEIGHT) {
                    recognizeTiled(bitmap, "latin")
                } else {
                    recognizeSingle(bitmap, "latin", yOffset = 0)
                }
            } else {
                primary
            }
        } finally {
            inFlight.decrementAndGet()
            if (recycleAfter && !bitmap.isRecycled) bitmap.recycle()
        }
        val blocks = clusterAndSort(rawBlocks, lang)
        key?.let {
            db.ocrCache().put(OcrCacheEntity(it, Json.encodeToString(serializer, blocks), System.currentTimeMillis()))
            trim()
        }
        return blocks
    }

    private suspend fun recognizeSingle(bitmap: Bitmap, lang: String, yOffset: Int): List<OcrBlock> {
        val result = recognizer(lang).process(InputImage.fromBitmap(bitmap, 0)).awaitTask()
        return result.textBlocks.mapNotNull { b ->
            val r: Rect = b.boundingBox ?: return@mapNotNull null
            val isCjkBlock = (lang == "ja" || lang == "zh") && containsCjk(b.text)
            val text = if (isCjkBlock) b.text.replace("\n", "") else b.text.replace('\n', ' ')
            OcrBlock(text.trim(), r.left, r.top + yOffset, r.right, r.bottom + yOffset)
        }.filter { isUsefulBlock(it.text) }
    }

    /** Slices tall webtoon strips into overlapping horizontal tiles so small dialogue stays legible. */
    private suspend fun recognizeTiled(bitmap: Bitmap, lang: String): List<OcrBlock> {
        val all = mutableListOf<OcrBlock>()
        var y = 0
        while (y < bitmap.height) {
            val h = min(TILE_HEIGHT, bitmap.height - y)
            if (h < 32) break
            val tile = Bitmap.createBitmap(bitmap, 0, y, bitmap.width, h)
            val found = try {
                recognizeSingle(tile, lang, yOffset = y)
            } finally {
                if (tile !== bitmap && !tile.isRecycled) tile.recycle()
            }
            for (cand in found) {
                val duplicate = all.any { existing -> overlapRatio(existing, cand) > 0.45f }
                if (!duplicate) all += cand
            }
            if (y + h >= bitmap.height) break
            y += TILE_HEIGHT - TILE_OVERLAP
        }
        return all
    }

    /** Keeps the cache bounded by age and count instead of growing with every page ever viewed. */
    private suspend fun trim() {
        if (writes.incrementAndGet() % TRIM_EVERY != 0) return
        val now = System.currentTimeMillis()
        db.ocrCache().deleteBefore(now - MAX_AGE_MS)
        db.ocrCache().trimTo(MAX_ENTRIES)
    }

    private val writes = java.util.concurrent.atomic.AtomicInteger(0)

    fun close() = synchronized(recognizers) {
        if (inFlight.get() > 0) return
        recognizers.values.forEach { runCatching { it.close() } }
        recognizers.clear()
    }

    companion object {
        private const val TRIM_EVERY = 50
        private const val MAX_AGE_MS = 90L * 24 * 60 * 60 * 1000
        private const val MAX_ENTRIES = 5_000
        private const val TILE_HEIGHT = 2200
        private const val TILE_OVERLAP = 180

        private fun isUsefulBlock(text: String): Boolean {
            if (text.isBlank()) return false
            // Drop single-punctuation noise artifacts from manga screen tones.
            if (text.length == 1 && !text[0].isLetterOrDigit()) return false
            return true
        }

        private fun overlapRatio(a: OcrBlock, b: OcrBlock): Float {
            val ix = max(0, min(a.right, b.right) - max(a.left, b.left))
            val iy = max(0, min(a.bottom, b.bottom) - max(a.top, b.top))
            val inter = ix.toFloat() * iy.toFloat()
            if (inter <= 0f) return 0f
            val minArea = min(
                max(1, (a.right - a.left) * (a.bottom - a.top)),
                max(1, (b.right - b.left) * (b.bottom - b.top)),
            ).toFloat()
            return inter / minArea
        }

        /** Returns true if [text] contains CJK ideographs, Hiragana or Katakana. */
        internal fun containsCjk(text: String): Boolean = text.any { ch ->
            val code = ch.code
            code in 0x3040..0x30FF || code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF || code in 0xF900..0xFAFF
        }

        private val LINE_HYPHEN = Regex("""([A-Za-z]{2,})-\s+([A-Za-z]{2,})""")
        private val STANDALONE_I = Regex("""\bi(['’](?:m|ll|ve|d))?\b""")
        private val SENTENCE_START = Regex("""(^|[.!?…]\s+|["«“]\s*)(\p{Ll})""")

        /**
         * Cleans manga OCR artifacts before translation: rejoins line-break hyphens ("NEGA- TIVES" -> "NEGATIVES")
         * and converts ALL-CAPS comic lettering to natural sentence case so translators do not treat dialogue
         * as acronyms or shouty fragments.
         */
        fun normalizeMangaText(raw: String): String {
            var s = raw.replace(Regex("""\s+"""), " ").trim()
            if (s.isEmpty()) return s
            // Rejoin hyphenated words split across comic lines.
            s = LINE_HYPHEN.replace(s, "$1$2")
            // Convert ALL-CAPS Latin lettering to sentence case.
            val letters = s.filter { it.isLetter() && it.code < 0x0250 }
            val upperCount = letters.count { it.isUpperCase() }
            if (letters.length >= 4 && upperCount.toFloat() / letters.length >= 0.78f) {
                s = s.lowercase(java.util.Locale.ROOT)
                s = SENTENCE_START.replace(s) { m -> m.groupValues[1] + m.groupValues[2].uppercase(java.util.Locale.ROOT) }
                s = STANDALONE_I.replace(s) { m -> "I" + m.groupValues[1] }
            }
            return s
        }

        /** Infers a valid ISO-639-1 translation source language from OCR blocks, or null for auto-detection. */
        fun inferSourceLanguage(texts: List<String>, ocrLang: String): String? {
            var kana = 0
            var hangul = 0
            var han = 0
            var latinOrOther = 0
            for (t in texts) {
                for (ch in t) {
                    val code = ch.code
                    when {
                        code in 0x3040..0x30FF -> kana++
                        code in 0xAC00..0xD7AF || code in 0x1100..0x11FF -> hangul++
                        code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF -> han++
                        ch.isLetter() -> latinOrOther++
                    }
                }
            }
            return when {
                kana > 0 -> "ja"
                hangul > 0 && hangul >= latinOrOther / 2 -> "ko"
                han > 0 && han >= latinOrOther / 2 -> if (ocrLang == "ja") "ja" else "zh"
                else -> null
            }
        }

        /** Groups closely adjacent text fragments belonging to the same speech bubble and sorts in reading order. */
        internal fun clusterAndSort(blocks: List<OcrBlock>, lang: String): List<OcrBlock> {
            if (blocks.size <= 1) return blocks
            val verticalCjk = (lang == "ja" || lang == "zh") && blocks.any { containsCjk(it.text) }
            val clusters = mutableListOf<MutableList<OcrBlock>>()
            for (b in blocks) {
                val target = clusters.firstOrNull { cluster -> cluster.any { nearSameBubble(it, b, verticalCjk) } }
                if (target != null) target += b else clusters += mutableListOf(b)
            }
            val merged = clusters.map { cluster ->
                if (cluster.size == 1) {
                    cluster.first()
                } else {
                    val ordered = if (verticalCjk) {
                        // Japanese/Chinese vertical columns read right-to-left, top-to-bottom.
                        cluster.sortedWith(compareByDescending<OcrBlock> { (it.left + it.right) / 2 }.thenBy { it.top })
                    } else {
                        cluster.sortedWith(compareBy<OcrBlock> { it.top }.thenBy { it.left })
                    }
                    val joiner = if (verticalCjk) "" else " "
                    OcrBlock(
                        text = ordered.joinToString(joiner) { it.text }.trim(),
                        left = ordered.minOf { it.left },
                        top = ordered.minOf { it.top },
                        right = ordered.maxOf { it.right },
                        bottom = ordered.maxOf { it.bottom },
                    )
                }
            }
            return if (verticalCjk) {
                merged.sortedWith(compareBy<OcrBlock> { it.top / 220 }.thenByDescending { it.right })
            } else {
                merged.sortedWith(compareBy<OcrBlock> { it.top / 220 }.thenBy { it.left })
            }
        }

        private fun nearSameBubble(a: OcrBlock, b: OcrBlock, verticalCjk: Boolean): Boolean {
            val aw = max(1, a.right - a.left)
            val ah = max(1, a.bottom - a.top)
            val bw = max(1, b.right - b.left)
            val bh = max(1, b.bottom - b.top)
            val hGap = max(0, max(a.left, b.left) - min(a.right, b.right))
            val vGap = max(0, max(a.top, b.top) - min(a.bottom, b.bottom))
            return if (verticalCjk) {
                val vOverlap = min(a.bottom, b.bottom) - max(a.top, b.top)
                vOverlap > min(ah, bh) * 0.25f && hGap <= max(aw, bw) * 0.85f
            } else {
                val hOverlap = min(a.right, b.right) - max(a.left, b.left)
                hOverlap > min(aw, bw) * 0.35f && vGap <= max(ah, bh) * 0.6f && abs((a.left + a.right) - (b.left + b.right)) < max(aw, bw)
            }
        }
    }
}
