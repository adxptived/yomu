package app.yomu.feature.editor

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.File

/**
 * Disk based undo/redo history for a working copy directory.
 *
 * Every change declares the files (relative to [root]) it is going to touch. Their previous state is copied
 * into `history/<id>/before` before the change runs. Undo first stores the current state into `after`
 * (so the step can be redone) and then restores `before`. Files that did not exist are recorded as absent
 * and deleted on restore. The history survives process death, so a draft can be resumed with its undo stack.
 */
class History(private val root: File, private val dir: File, private val limit: Int = MAX_STEPS, legacyDirty: Boolean = true) {
    data class Step(val id: Long, val label: String, val files: List<String>)

    private val steps = mutableListOf<Step>()
    private var position = 0 // number of applied steps
    private var nextId = 1L
    // Step IDs survive branching. After trimming, undo to zero restores the last evicted step.
    private var baseId = 0L
    private var savedId = 0L
    private val currentId: Long get() = steps.getOrNull(position - 1)?.id ?: baseId

    val canUndo: Boolean get() = position > 0
    val canRedo: Boolean get() = position < steps.size

    /** Undo/redo is back at the state that was last written to the book. */
    val isAtSavePoint: Boolean get() = currentId == savedId
    val undoLabel: String? get() = steps.getOrNull(position - 1)?.label
    val redoLabel: String? get() = steps.getOrNull(position)?.label
    val size: Int get() = steps.size

    init {
        load(legacyDirty)
    }

    /** Marks the current position as the one saved to the book, so undo/redo knows when nothing is unsaved. */
    fun markSaved() {
        savedId = currentId
        save()
    }

    /** Runs [block] as one undoable step. If it throws, the touched files are restored and nothing is recorded. */
    fun <T> change(label: String, files: Collection<String>, block: () -> T): T {
        // Reserve the id on disk before touching anything: a kill between snapshot and index write must not let
        // the next run reuse the same directory and delete a snapshot that an older step still refers to.
        val id = nextId++
        save()
        val declared = files.map { it.trimStart('/') }.distinct()
        val stepDir = File(dir, id.toString())
        stepDir.deleteRecursively()
        snapshot(stepDir, "before", declared)
        val existing = listFiles()
        val result = try {
            block()
        } catch (e: Throwable) {
            restore(stepDir, "before", declared)
            (listFiles() - existing).forEach { File(root, it).delete() }
            stepDir.deleteRecursively()
            throw e
        }
        // Files created by the change are recorded as "absent before" so that undo removes them.
        val created = (listFiles() - existing - declared.toSet()).sorted()
        if (created.isNotEmpty()) {
            val absent = File(stepDir, "before.absent")
            writeTextAtomic(absent, (absent.readLines().filter { it.isNotEmpty() } + created).joinToString("\n"))
        }
        val step = Step(id, label, declared + created)
        // A new change drops the redo tail.
        steps.subList(position, steps.size).toList().forEach { File(dir, it.id.toString()).deleteRecursively() }
        while (steps.size > position) steps.removeAt(steps.lastIndex)
        steps += step
        position = steps.size
        trim()
        save()
        return result
    }

    fun undo(): Step? {
        if (!canUndo) return null
        val step = steps[position - 1]
        val stepDir = File(dir, step.id.toString())
        snapshot(stepDir, "after", step.files)
        restore(stepDir, "before", step.files)
        position--
        save()
        return step
    }

    fun redo(): Step? {
        if (!canRedo) return null
        val step = steps[position]
        val stepDir = File(dir, step.id.toString())
        if (!File(stepDir, "after.absent").exists()) return null
        restore(stepDir, "after", step.files)
        position++
        save()
        return step
    }

    fun clear() {
        baseId = currentId
        dir.deleteRecursively()
        steps.clear()
        position = 0
        save()
    }

    private fun listFiles(): Set<String> =
        root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).path.replace('\\', '/') }.toSet()

    fun sizeOnDisk(): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun trim() {
        // The byte limit applies from the first step: a single "whole book" operation can add a snapshot of every
        // file, and waiting for MIN_STEPS such operations means gigabytes of history on a phone.
        while (steps.size > 1 && sizeOnDisk() > MAX_BYTES) {
            val first = steps.removeAt(0)
            File(dir, first.id.toString()).deleteRecursively()
            position = (position - 1).coerceAtLeast(0)
            baseId = first.id
        }
        while (steps.size > limit) {
            val first = steps.removeAt(0)
            File(dir, first.id.toString()).deleteRecursively()
            position = (position - 1).coerceAtLeast(0)
            baseId = first.id
        }
    }

    private fun snapshot(stepDir: File, kind: String, files: List<String>) {
        val target = File(stepDir, kind)
        target.deleteRecursively()
        val absent = mutableListOf<String>()
        files.forEach { path ->
            val src = File(root, path)
            if (src.isFile) src.copyTo(File(target, path), overwrite = true) else absent += path
        }
        stepDir.mkdirs()
        writeTextAtomic(File(stepDir, "$kind.absent"), absent.joinToString("\n"))
    }

    private fun restore(stepDir: File, kind: String, files: List<String>) {
        val absent = File(stepDir, "$kind.absent").readLines().filter { it.isNotEmpty() }.toSet()
        val source = File(stepDir, kind)
        // Verify the entire snapshot before replacing even the first working file.
        check(files.all { it in absent || File(source, it).isFile }) { "Incomplete editor snapshot" }
        files.forEach { path ->
            val dst = File(root, path)
            if (path in absent) {
                check(!dst.exists() || dst.delete()) { "Cannot restore absent file" }
            } else {
                publishEditorFile(dst) { tmp ->
                    File(source, path).inputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
                }
            }
        }
    }

    private fun save() {
        dir.mkdirs()
        val json = buildJsonObject {
            put("position", position)
            put("baseId", baseId)
            put("savedId", savedId)
            put("nextId", nextId)
            put(
                "steps",
                JsonArray(
                    steps.map { s ->
                        buildJsonObject {
                            put("id", s.id)
                            put("label", s.label)
                            put("files", JsonArray(s.files.map { JsonPrimitive(it) }))
                        }
                    },
                ),
            )
        }
        writeTextAtomic(File(dir, INDEX), json.toString())
    }

    private fun load(legacyDirty: Boolean) {
        val file = File(dir, INDEX)
        if (!file.exists()) return
        runCatching {
            val obj = Json.parseToJsonElement(file.readText()).jsonObject
            steps.clear()
            obj["steps"]?.jsonArray?.forEach { e ->
                val o = e.jsonObject
                val id = o.getValue("id").jsonPrimitive.long
                val label = o.getValue("label").jsonPrimitive.content
                val files = o.getValue("files").jsonArray.map { it.jsonPrimitive.content }
                steps += Step(id, label, files)
            }
            // Duplicated or non-increasing ids would make undo delete another step's snapshot.
            val ids = steps.map { it.id }
            if (ids != ids.sorted() || ids.toSet().size != ids.size) throw IllegalStateException("Invalid history index")
            position = (runCatching { obj["position"]?.jsonPrimitive?.int }.getOrNull() ?: steps.size).coerceIn(0, steps.size)
            nextId = maxOf(obj["nextId"]?.jsonPrimitive?.long ?: 1L, (steps.maxOfOrNull { it.id } ?: 0L) + 1)
            baseId = obj["baseId"]?.jsonPrimitive?.long ?: 0L
            savedId = obj["savedId"]?.jsonPrimitive?.long ?: if (legacyDirty) -1L else currentId
            // Missing snapshots break the chain. Keep only steps reachable from the saved cursor.
            val start = (0 until position).lastOrNull { !File(dir, steps[it].id.toString()).isDirectory }?.plus(1) ?: 0
            val end = (position until steps.size).firstOrNull { !File(dir, steps[it].id.toString()).isDirectory } ?: steps.size
            if (start > 0 || end < steps.size) {
                savedId = -1L
                if (start > 0) baseId = steps[start - 1].id
                steps.subList(end, steps.size).clear()
                steps.subList(0, start).clear()
                position -= start
            }
        }.onFailure {
            steps.clear()
            position = 0
            savedId = -1L
        }
    }

    companion object {
        const val MAX_STEPS = 100
        const val MAX_BYTES = 150L * 1024 * 1024
        private const val INDEX = "index.json"
    }
}
