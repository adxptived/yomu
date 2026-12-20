package app.yomu.feature.catalog

import app.yomu.core.common.runCatchingApp
import app.yomu.core.common.AppScope
import app.yomu.core.common.ScreenErrors
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.ExtensionUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A selected batch belongs to the process, independently of the extensions screen. */
class ExtensionUpdates(private val extensions: ExtensionManager, private val scope: AppScope) {
    internal val queue = UpdateQueue()
    internal val installing get() = extensions.installing
    internal val updates get() = extensions.updates

    fun start(selected: List<ExtensionUpdate>) = scope.launch(Dispatchers.Main.immediate + ScreenErrors) {
        val packages = selected.associateBy { it.installed.pkg }
        queue.execute(selected.map { QueueEntry(it.installed.pkg, it.installed.name) }) { pkg ->
            val target = packages.getValue(pkg).available
            check(extensions.updates.value.any { it.available == target })
            extensions.install(target)
        }
    }
}

internal enum class UpdatePhase { WAITING, INSTALLING, DONE, FAILED }
internal data class QueueEntry(val pkg: String, val name: String, val phase: UpdatePhase = UpdatePhase.WAITING)

/** Called from the main dispatcher. Only waiting packages may be removed during a batch. */
internal class UpdateQueue {
    private val entries = MutableStateFlow<List<QueueEntry>>(emptyList())
    val state = entries.asStateFlow()

    fun cancel(pkg: String) {
        entries.value = entries.value.filterNot { it.pkg == pkg && it.phase == UpdatePhase.WAITING }
    }

    suspend fun execute(batch: List<QueueEntry>, install: suspend (String) -> Unit) {
        if (entries.value.any { it.phase == UpdatePhase.INSTALLING } || batch.isEmpty()) return
        entries.value = batch.distinctBy { it.pkg }
        try {
            while (true) {
                val item = entries.value.firstOrNull { it.phase == UpdatePhase.WAITING } ?: break
                mark(item.pkg, UpdatePhase.INSTALLING)
                val result = runCatchingApp { install(item.pkg) }
                mark(item.pkg, if (result.isSuccess) UpdatePhase.DONE else UpdatePhase.FAILED)
            }
        } finally {
            entries.value = entries.value.filter { it.phase == UpdatePhase.DONE || it.phase == UpdatePhase.FAILED }
        }
    }

    private fun mark(pkg: String, phase: UpdatePhase) {
        entries.value = entries.value.map { if (it.pkg == pkg) it.copy(phase = phase) else it }
    }
}
