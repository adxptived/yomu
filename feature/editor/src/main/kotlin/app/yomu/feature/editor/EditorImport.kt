package app.yomu.feature.editor

import app.yomu.data.book.ResourceContainer
import app.yomu.data.importing.ImportBudget
import java.io.ByteArrayOutputStream
import java.io.File

internal fun ResourceContainer.copyEditorResource(path: String, destination: File, budget: ImportBudget): Boolean {
    budget.nextEntry()
    destination.parentFile?.mkdirs()
    var copied = false
    try {
        copied = destination.outputStream().use { copyTo(path, it, budget) }
        return copied
    } finally {
        if (!copied) destination.delete()
    }
}

internal fun ResourceContainer.readComicInfoXml(path: String, budget: ImportBudget): String? {
    budget.nextEntry(maxBytes = 16L * 1024 * 1024)
    val bytes = ByteArrayOutputStream()
    return if (copyTo(path, bytes, budget)) bytes.toString(Charsets.UTF_8.name()) else null
}
