package app.yomu.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MarkdownEditsTest {
    @Test
    fun `wrap surrounds selection and selects inner text`() {
        val initial = TextFieldValue("Hello world", TextRange(6, 11))
        val result = MarkdownEdits.wrap(initial, "**", "**", "bold")
        assertEquals("Hello **world**", result.text)
        assertEquals(TextRange(8, 13), result.selection)
    }

    @Test
    fun `wrap inserts placeholder when selection is empty`() {
        val initial = TextFieldValue("Hi ", TextRange(3))
        val result = MarkdownEdits.wrap(initial, "`", "`", "code")
        assertEquals("Hi `code`", result.text)
        assertEquals(TextRange(4, 8), result.selection)
    }

    @Test
    fun `prefixLine prepends marker to current line start`() {
        val initial = TextFieldValue("First\nSecond line", TextRange(10))
        val result = MarkdownEdits.prefixLine(initial, "## ")
        assertEquals("First\n## Second line", result.text)
        assertEquals(TextRange(13), result.selection)
    }

    @Test
    fun `wrap toggles off when selection is already wrapped`() {
        val initial = TextFieldValue("Hello **world**", TextRange(8, 13))
        val result = MarkdownEdits.wrap(initial, "**", "**", "bold")
        assertEquals("Hello world", result.text)
        assertEquals(TextRange(6, 11), result.selection)
    }

    @Test
    fun `setHeading replaces or clears heading level`() {
        val h1 = MarkdownEdits.setHeading(TextFieldValue("Title", TextRange(5)), 1)
        assertEquals("# Title", h1.text)
        val h2 = MarkdownEdits.setHeading(h1, 2)
        assertEquals("## Title", h2.text)
        val plain = MarkdownEdits.setHeading(h2, 0)
        assertEquals("Title", plain.text)
    }

    @Test
    fun `toggleTask flips nth task checkbox and ignores fenced code`() {
        val src = """
            ---
            title: Tasks
            ---
            ```md
            - [ ] Inside code
            ```
            - [x] First
            - [ ] Second
        """.trimIndent()
        val toggled = MarkdownEdits.toggleTask(src, 1)
        assertEquals(src.replace("- [ ] Second", "- [x] Second"), toggled)
        val untoggled = MarkdownEdits.toggleTask(toggled, 0)
        assertEquals(toggled.replace("- [x] First", "- [ ] First"), untoggled)
        // Out-of-bounds and negative indices are no-ops
        assertEquals(src, MarkdownEdits.toggleTask(src, -1))
        assertEquals(src, MarkdownEdits.toggleTask(src, 99))
    }

    @Test
    fun `toggleTask handles blockquote tasks and tilde fences`() {
        val src = """
            ~~~
            - [ ] Ignored in tilde fence
            ~~~
            > - [ ] Quoted task
        """.trimIndent()
        val toggled = MarkdownEdits.toggleTask(src, 0)
        assertEquals(src.replace("> - [ ] Quoted task", "> - [x] Quoted task"), toggled)
    }

    @Test
    fun `insertBlock inserts separated block at cursor`() {
        val initial = TextFieldValue("Intro", TextRange(5))
        val result = MarkdownEdits.insertBlock(initial, "---")
        assertEquals("Intro\n\n---\n", result.text)
        assertEquals(TextRange(result.text.length), result.selection)
    }
}
