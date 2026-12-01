package app.yomu.data.backup

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RestorePhase { PREPARING, CANCELLING, APPLYING }

/** Coordinates a single restore with the screen that started it. */
class RestoreControl {
    private val mutablePhase = MutableStateFlow(RestorePhase.PREPARING)
    val phase = mutablePhase.asStateFlow()

    fun cancel(): Boolean = mutablePhase.compareAndSet(RestorePhase.PREPARING, RestorePhase.CANCELLING)

    internal fun checkPreparing() {
        if (phase.value == RestorePhase.CANCELLING) throw CancellationException("Backup restore cancelled")
    }

    internal fun beginApplying() {
        if (!mutablePhase.compareAndSet(RestorePhase.PREPARING, RestorePhase.APPLYING)) {
            checkPreparing()
            error("Restore control is already in use")
        }
    }
}
