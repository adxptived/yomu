package app.yomu.feature.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import app.yomu.core.common.AppError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Manages user-selected reader background images: size-capped import, downsampling, scope isolation
 * (per-book vs global) and cleanup of stale managed files.
 */
object ReaderBackgroundStorage {
    const val MAX_INPUT_BYTES: Long = 16L * 1024 * 1024
    const val MAX_DIMENSION: Int = 2048
    private const val DIR_NAME = "reader-bg"

    fun scopeKey(bookId: Long, entryId: Long?, perBook: Boolean): String = when {
        perBook && entryId != null && entryId > 0L -> "entry_${entryId}"
        perBook && bookId > 0L -> "book_${bookId}"
        else -> "global"
    }

    suspend fun importImage(
        context: Context,
        source: Uri,
        scopeKey: String,
        previousUri: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        val temp = File(dir, "${scopeKey}_import.tmp")
        try {
            val stream = context.contentResolver.openInputStream(source)
                ?: throw AppError.CorruptedFile("Unable to open image stream")
            stream.use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_INPUT_BYTES) {
                            throw AppError.ImportTooLarge(AppError.ImportTooLarge.Kind.BYTES, MAX_INPUT_BYTES)
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw AppError.UnsupportedFormat("Image")
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION)
            }
            val decoded = BitmapFactory.decodeFile(temp.absolutePath, decodeOpts)
                ?: throw AppError.CorruptedFile("Could not decode background image")
            val scaled = scaleDownIfNeeded(decoded, MAX_DIMENSION)

            val target = File(dir, "${scopeKey}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()

            deleteScopeFilesExcluding(dir, scopeKey, target.name)
            if (previousUri != null && previousUri != target.toURI().toString()) {
                deleteManagedFile(context, previousUri)
            }
            target.toURI().toString()
        } finally {
            temp.delete()
        }
    }

    fun deleteManagedFile(context: Context, uriString: String?) {
        if (uriString.isNullOrBlank()) return
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
        val path = parsed.path ?: return
        val dir = File(context.filesDir, DIR_NAME).canonicalFile
        val file = File(path).canonicalFile
        if (file.path.startsWith(dir.path + File.separator) && file.isFile) {
            file.delete()
        }
    }

    fun deleteForBook(context: Context, bookId: Long) {
        if (bookId <= 0L) return
        val dir = File(context.filesDir, DIR_NAME)
        deleteScopeFilesExcluding(dir, "book_${bookId}", keepName = null)
    }

    internal fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        while (width / inSampleSize > maxDim * 2 || height / inSampleSize > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    internal fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim || largest <= 0) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val w = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    /** Software 2-pass blur on a downscaled copy for API 26-30 where Modifier.blur is unavailable. */
    fun blurBitmap(source: Bitmap, radius: Int): Bitmap {
        val r = radius.coerceIn(1, 24)
        val working = scaleDownIfNeeded(source, 320)
        val argb = working.copy(Bitmap.Config.ARGB_8888, true)
        if (working !== source && working !== argb) working.recycle()
        val w = argb.width
        val h = argb.height
        val pixels = IntArray(w * h)
        val scratch = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)
        boxBlurHorizontal(pixels, scratch, w, h, r)
        boxBlurVertical(scratch, pixels, w, h, r)
        argb.setPixels(pixels, 0, w, 0, 0, w, h)
        return argb
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -r..r) {
                val p = src[row + k.coerceIn(0, w - 1)]
                rSum += (p shr 16) and 0xFF
                gSum += (p shr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outX = max(0, x - r)
                val inX = min(w - 1, x + r + 1)
                val outP = src[row + outX]
                val inP = src[row + inX]
                rSum += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                gSum += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                bSum += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -r..r) {
                val p = src[k.coerceIn(0, h - 1) * w + x]
                rSum += (p shr 16) and 0xFF
                gSum += (p shr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outY = max(0, y - r)
                val inY = min(h - 1, y + r + 1)
                val outP = src[outY * w + x]
                val inP = src[inY * w + x]
                rSum += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                gSum += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                bSum += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }

    private fun deleteScopeFilesExcluding(dir: File, scopeKey: String, keepName: String?) {
        if (!dir.isDirectory) return
        val prefix = "${scopeKey}_"
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith(prefix) && file.name != keepName && !file.name.endsWith(".tmp")) {
                file.delete()
            }
        }
    }
}
