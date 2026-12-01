package app.yomu.data.book.docx

import app.yomu.data.book.ResourceContainer
import app.yomu.data.importing.ImportBudget
import app.yomu.data.importing.ImportLimits
import app.yomu.data.importing.collectBounded
import app.yomu.data.importing.copyToBudgeted

internal data class DocxLimits(
    val maxXmlBytes: Long = 16L * 1024 * 1024,
    val maxImageBytes: Long = 64L * 1024 * 1024,
    val maxTotalBytes: Long = 256L * 1024 * 1024,
)

/** One budget for the parts a DOCX reader actually opens, including relationships and embedded images. */
internal class DocxResources(private val container: ResourceContainer, private val limits: DocxLimits) {
    private val budget =
        ImportBudget(ImportLimits(maxTotalBytes = limits.maxTotalBytes, maxEntryBytes = Long.MAX_VALUE))

    fun xml(path: String): ByteArray? = read(path, limits.maxXmlBytes)

    fun image(path: String): ByteArray? = read(path, limits.maxImageBytes)

    private fun read(path: String, maxBytes: Long): ByteArray? = container.open(path)?.use { input ->
        budget.nextEntry()
        collectBounded(maxBytes) { output -> input.copyToBudgeted(output, budget) }
    }
}
