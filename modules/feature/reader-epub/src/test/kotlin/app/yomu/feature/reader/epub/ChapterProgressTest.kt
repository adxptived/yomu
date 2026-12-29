package app.yomu.feature.reader.epub

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChapterProgressTest {
    @Test
    fun repeatedLookupsReadWeightsOnlyOnceAndPreserveBoundaryOwnership() {
        var reads = 0
        val index = ChapterProgress(3) { reads++; listOf(0L, 2L, 1L)[it] }
        repeat(100) {
            assertEquals(0.5f, index.totalProgression(1, 0.5f))
            assertEquals(0 to 1f, index.locate(0.25f))
            assertEquals(1 to 0.5f, index.locate(0.5f))
            assertEquals(2 to 1f, index.locate(1f))
        }
        assertEquals(3, reads)
    }

    @Test
    fun emptyAndOversizedWeightsAreSafe() {
        val empty = ChapterProgress(0) { error("Unexpected chapter") }
        assertEquals(0f, empty.totalProgression(0, 1f))
        assertEquals(0 to 0f, empty.locate(1f))
        val thirds = ChapterProgress(3) { 1L }
        assertEquals(0 to 1f, thirds.locate(thirds.totalProgression(1, 0f)))
        val huge = ChapterProgress(2) { Long.MAX_VALUE }
        assertEquals(0.5f, huge.totalProgression(1, 0f))
    }
}
