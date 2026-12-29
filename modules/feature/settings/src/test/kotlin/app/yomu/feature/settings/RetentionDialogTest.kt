package app.yomu.feature.settings

import app.yomu.data.download.RetentionPreview
import app.yomu.domain.download.RetentionPlan
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RetentionDialogTest {
    private val plan = RetentionPreview(RetentionPlan(listOf(1L), emptyMap(), 1L, 1L), emptyList(), emptyMap())

    @Test
    fun `repeated confirm cannot apply twice and dismissal survives completion`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val dialog = RetentionDialog({ plan }) { calls++; gate.await(); 1 }
        dialog.load()
        val first = async(start = CoroutineStart.UNDISPATCHED) { dialog.applyPlan() }
        assertNull(dialog.applyPlan())
        dialog.dismiss()
        gate.complete(Unit)
        assertEquals(1, first.await())
        assertEquals(1, calls)
        assertNull(dialog.preview.value)
        dialog.load()
        assertEquals(plan, dialog.preview.value)
    }
}
