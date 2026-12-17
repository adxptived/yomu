package app.yomu.feature.settings

import app.yomu.data.download.RetentionPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Confirms only the displayed plan. Calls are confined to the settings view model's main dispatcher. */
internal class RetentionDialog(
    private val fetch: suspend () -> RetentionPreview,
    private val delete: suspend (List<Long>) -> Int,
) {
    private val current = MutableStateFlow<RetentionPreview?>(null)
    val preview = current.asStateFlow()
    private var busy = false
    private var dismissed = false

    suspend fun load() {
        if (busy) return
        busy = true
        dismissed = false
        try {
            val plan = fetch()
            if (!dismissed) current.value = plan
        } finally {
            busy = false
        }
    }

    suspend fun applyPlan(): Int? {
        if (busy) return null
        val plan = current.value?.takeUnless { it.isEmpty } ?: return null
        busy = true
        try {
            val deleted = delete(plan.plan.delete)
            current.value = null
            if (!dismissed) {
                val updated = fetch()
                if (!dismissed) current.value = updated
            }
            return deleted
        } finally {
            busy = false
        }
    }

    fun dismiss() {
        dismissed = true
        current.value = null
    }
}
