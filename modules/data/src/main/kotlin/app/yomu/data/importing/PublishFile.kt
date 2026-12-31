package app.yomu.data.importing

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Finish writing beside the destination before replacing it. Never unlink the previous copy first. */
internal inline fun publishFile(target: File, write: (File) -> Unit) {
    val parent = target.absoluteFile.parentFile ?: throw IOException("Missing destination directory")
    if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) throw IOException("Cannot create destination directory")
    val tmp = File.createTempFile(".yomu-", ".tmp", parent)
    try {
        write(tmp)
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        tmp.delete()
    }
}
