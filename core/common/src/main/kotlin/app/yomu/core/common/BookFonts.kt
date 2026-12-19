package app.yomu.core.common

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

object BookFonts {
    private val files = MutableStateFlow<List<File>>(emptyList())
    val list = files.asStateFlow()
    private val mutex = Mutex()

    private suspend fun <T> change(context: Context, operation: (File) -> T): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            val directory = File(context.filesDir, "fonts")
            val result = operation(directory)
            files.value = directory.listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") }
                .sortedBy { it.name.lowercase() }
            result
        }
    }

    suspend fun refresh(context: Context) = change(context) { Unit }

    suspend fun import(context: Context, uri: Uri): String = change(context) { directory ->
        val name = Files.sanitize(Files.displayName(context, uri) ?: "font.ttf")
        require(name.substringAfterLast('.', "").lowercase() in setOf("ttf", "otf", "woff", "woff2"))
        directory.mkdirs()
        val temp = File.createTempFile(".font", ".part", directory)
        try {
            Files.copy(context, uri, temp)
            require(temp.length() >= 1024)
            check(temp.renameTo(File(directory, name)))
            name
        } finally {
            temp.delete()
        }
    }

    suspend fun remove(context: Context, name: String) = change(context) { directory ->
        require(name == File(name).name && name != "." && name != "..")
        val file = File(directory, name)
        if (file.isFile) check(file.delete())
    }
}
