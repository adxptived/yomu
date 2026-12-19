package app.yomu.domain.export

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.Reader

class ImportLimitExceeded(val bytes: Int) : IOException("Import exceeds $bytes bytes")
class InvalidCsv(message: String) : IOException(message)

/** Finish slow provider I/O before acquiring the Room writer. Call from an I/O dispatcher. */
suspend fun <T> withCsvImport(cacheDir: File, open: () -> InputStream?, consume: suspend (Reader) -> T): T {
    val staged = File.createTempFile("csv-", ".tmp", cacheDir)
    try {
        ImportInput(open() ?: throw IOException("Cannot open CSV")).use { input ->
            staged.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                }
            }
        }
        currentCoroutineContext().ensureActive()
        return staged.reader().use { consume(it) }
    } finally {
        staged.delete()
    }
}

/** Count bytes read from the provider even when it cannot report a size. */
class ImportInput(input: InputStream, private val limit: Int = 16 * 1024 * 1024) : FilterInputStream(input) {
    private var remaining = limit

    init { require(limit in 1 until Int.MAX_VALUE) }

    private fun account(count: Int) {
        remaining -= count
        if (remaining < 0) throw ImportLimitExceeded(limit)
    }

    override fun read(): Int = super.read().also { if (it >= 0) account(1) }

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int =
        super.read(bytes, offset, minOf(length, remaining + 1)).also { if (it > 0) account(it) }

    override fun skip(n: Long): Long = super.skip(minOf(n, remaining.toLong() + 1)).also { account(it.toInt()) }
}
