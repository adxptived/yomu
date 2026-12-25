package app.yomu.feature.editor

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Writes [text] to a sibling temp file and renames it over [file], so a kill mid-write never leaves a torn file. */
internal fun writeTextAtomic(file: File, text: String) {
    file.parentFile?.mkdirs()
    val tmp = File(file.parentFile, file.name + ".tmp")
    tmp.writeText(text)
    try {
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } catch (e: Exception) {
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

/** Publishes complete bytes and keeps the original inode available until the library update commits. */
internal suspend fun replaceBookAtomically(staged: File, original: File, swap: File, commit: suspend () -> Unit) {
    val rollback = Files.createTempDirectory(original.toPath().parent, ".yomu-edit-").resolve(original.name)
    var keepRollback = false
    try {
        try {
            Files.createLink(rollback, original.toPath())
        } catch (_: Exception) {
            // Android SELinux (untrusted_app) blocks link(2) on app data files; fall back to a rollback copy.
            Files.copy(original.toPath(), rollback, StandardCopyOption.REPLACE_EXISTING)
        }
        staged.copyTo(swap, overwrite = true)
        Files.move(swap.toPath(), original.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        try {
            commit()
        } catch (failure: Throwable) {
            try {
                Files.move(rollback, original.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (rollbackFailure: Exception) {
                keepRollback = true
                failure.addSuppressed(rollbackFailure)
            }
            throw failure
        }
    } finally {
        swap.delete()
        if (!keepRollback) {
            rollback.toFile().delete()
            rollback.parent.toFile().delete()
        }
    }
}

/** Like [runCatching] but cancellation is not swallowed into a failed result. */
internal inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}
