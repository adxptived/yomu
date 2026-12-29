package app.yomu.data.importing

import app.yomu.core.common.AppError
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * What one import may unpack. The numbers count the bytes actually read, not the sizes declared by an archive header
 * or a provider: a crafted ZIP can announce a small entry and expand to gigabytes, and a provider may not report a size
 * at all.
 */
data class ImportLimits(
    val maxTotalBytes: Long = 4L * 1024 * 1024 * 1024,
    val maxEntryBytes: Long = 512L * 1024 * 1024,
    val maxEntries: Int = 200_000,
)

/** Counts the bytes of every entry and the entries themselves against [limits]. */
class ImportBudget(val limits: ImportLimits = ImportLimits()) {
    private var entryLimit = limits.maxEntryBytes
    private var entryBytes = 0L
    private var totalBytes = 0L
    private var entries = 0

    /** Starts the next entry; an archive with more entries than allowed fails before its bytes are read. */
    fun nextEntry(maxBytes: Long = limits.maxEntryBytes) {
        entryLimit = minOf(maxBytes, limits.maxEntryBytes)
        entryBytes = 0
        if (++entries > limits.maxEntries) {
            throw AppError.ImportTooLarge(AppError.ImportTooLarge.Kind.ENTRIES, limits.maxEntries.toLong())
        }
    }

    fun count(bytes: Int) {
        if (bytes <= 0) return
        entryBytes += bytes
        totalBytes += bytes
        if (entryBytes > entryLimit) throw tooLarge(entryLimit)
        if (totalBytes > limits.maxTotalBytes) throw tooLarge(limits.maxTotalBytes)
    }

    private fun tooLarge(limit: Long) = AppError.ImportTooLarge(AppError.ImportTooLarge.Kind.BYTES, limit)
}

/** Copies [this] into [output] while [budget] watches the bytes actually written. */
fun InputStream.copyToBudgeted(output: OutputStream, budget: ImportBudget, bufferSize: Int = 64 * 1024): Long {
    val buffer = ByteArray(bufferSize)
    var copied = 0L
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        if (n == 0) continue
        budget.count(n)
        output.write(buffer, 0, n)
        copied += n
    }
    return copied
}

/** Reads at most [maxBytes] into memory; a larger stream fails with [AppError.ImportTooLarge] instead of an OOM. */
fun InputStream.readBounded(maxBytes: Long): ByteArray {
    return collectBounded(maxBytes) { output -> copyTo(output, 64 * 1024) }
}

/** Buffers output from a push-based decoder and checks each write before allocating space for it. */
internal fun collectBounded(maxBytes: Long, writeTo: (OutputStream) -> Unit): ByteArray {
    val out = object : ByteArrayOutputStream() {
        private fun checkSize(length: Int) {
            if (size().toLong() + length > maxBytes) {
                throw AppError.ImportTooLarge(AppError.ImportTooLarge.Kind.BYTES, maxBytes)
            }
        }

        override fun write(value: Int) {
            checkSize(1)
            super.write(value)
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            checkSize(length)
            super.write(buffer, offset, length)
        }
    }
    writeTo(out)
    return out.toByteArray()
}
