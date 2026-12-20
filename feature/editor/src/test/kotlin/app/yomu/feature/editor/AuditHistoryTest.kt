package app.yomu.feature.editor

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class AuditHistoryTest {
    @TempDir
    lateinit var tmp: File
    private lateinit var root: File
    private lateinit var dir: File

    @BeforeEach
    fun setUp() {
        root = File(tmp, "work").apply { mkdirs() }
        dir = File(tmp, "history")
        File(root, "a.txt").writeText("one")
    }

    private fun read(name: String) = File(root, name).takeIf { it.exists() }?.readText()


    private fun History.edit(text: String) = change(text, listOf("a.txt")) { File(root, "a.txt").writeText(text) }

    @Test fun branch() {
        val h = History(root, dir)
        h.edit("published")
        h.markSaved()
        h.undo()
        h.edit("another branch")
        h.undo()
        h.redo()
        assertEquals("another branch", read("a.txt"))
        assertFalse(h.isAtSavePoint)
    }

    @Test fun trim() {
        val h = History(root, dir, 1)
        h.edit("not saved")
        h.edit("second")
        h.undo()
        assertEquals("not saved", read("a.txt"))
        assertFalse(h.isAtSavePoint)
    }

    @Test fun reopen() {
        History(root, dir).edit("unsaved draft")
        val h = History(root, dir)
        h.undo()
        h.redo()
        assertEquals("unsaved draft", read("a.txt"))
        assertFalse(h.isAtSavePoint)
    }

    @Test fun savePointSurvivesReopenAndTrim() {
        val h = History(root, dir, 1)
        h.edit("saved")
        h.markSaved()
        h.edit("unsaved")
        val restored = History(root, dir, 1)
        restored.undo()
        assertTrue(restored.isAtSavePoint)
        restored.redo()
        assertFalse(restored.isAtSavePoint)
    }

    @Test fun legacyDraftUsesDirtyFlag() {
        History(root, dir).edit("draft")
        val index = File(dir, "index.json")
        index.writeText(index.readText().replace("\"savedId\":0,", ""))
        assertFalse(History(root, dir, legacyDirty = true).isAtSavePoint)
        assertTrue(History(root, dir, legacyDirty = false).isAtSavePoint)
    }
}
