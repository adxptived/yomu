package app.yomu.feature.catalog

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TitleTagsTest {
    @Test
    fun `normalization retains first spelling and order`() {
        val input = listOf("  ", " ", "  Winter\t Sea ", "winter sea", "Карта", "КАРТА", "Fantasy")
        assertEquals(listOf("Winter Sea", "Карта", "Fantasy"), normalizeTitleTags(input))
    }

    @Test
    fun `empty and one fitting tag do not overflow`() {
        assertEquals(TagPreview(emptyList(), false), tagPreview(0, 100, 4) { error("No tag to measure") })
        assertEquals(TagPreview(listOf(0..0), false), tagPreview(1, 100, 4) { 100 })
    }

    @Test
    fun `two exact rows fit but a third row is never composed`() {
        assertEquals(TagPreview(listOf(0..1, 2..3), false), tagPreview(4, 100, 4) { 48 })
        assertEquals(TagPreview(listOf(0..1, 2..3), true), tagPreview(120, 100, 4) { 48 })
    }

    @Test
    fun `a single ellipsized tag also offers the full list`() {
        assertEquals(TagPreview(listOf(0..0), true), tagPreview(1, 100, 4) { 101 })
        assertEquals(TagPreview(listOf(0..0, 1..1), true), tagPreview(2, 100, 4) { if (it == 0) 130 else 40 })
    }
}
