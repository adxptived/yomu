package app.yomu.data.backup

import android.content.Context
import app.yomu.domain.backup.SyncReplica
import app.yomu.domain.backup.SyncReplicaMerge
import app.yomu.domain.backup.SyncReplicaRecord
import java.io.File
import kotlinx.serialization.json.Json

/** Per-device metadata replica stored separately from the legacy shared sync file. */
class SyncReplicaStore(context: Context, private val deviceId: String = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "local") {
    private val file = File(context.filesDir, "replicas/replica_${deviceId.replace(Regex("[^A-Za-z0-9._-]"), "_")}.jsonl")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun read(): SyncReplica = if (!file.isFile) SyncReplica(deviceId) else SyncReplica(deviceId, file.readLines().mapNotNull { line -> runCatching { json.decodeFromString<SyncReplicaRecord>(line) }.getOrNull() })

    fun write(records: List<SyncReplicaRecord>) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.new")
        temp.writeText(records.sortedBy { it.key }.joinToString("\n") { json.encodeToString(it) } + if (records.isNotEmpty()) "\n" else "")
        check(temp.renameTo(file)) { "Could not publish replica" }
    }

    fun merge(remote: List<SyncReplica>): List<SyncReplicaRecord> = SyncReplicaMerge.merge(remote + read())
}
