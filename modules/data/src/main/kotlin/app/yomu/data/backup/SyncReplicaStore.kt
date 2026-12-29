package app.yomu.data.backup

import android.content.Context
import android.provider.Settings
import app.yomu.domain.backup.SyncReplica
import app.yomu.domain.backup.SyncReplicaMerge
import app.yomu.domain.backup.SyncReplicaRecord
import kotlinx.serialization.json.Json
import java.io.File

/** Per-device metadata replica stored separately from the legacy shared sync file. */
class SyncReplicaStore(
    context: Context,
    private val deviceId: String =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "local",
) {
    private val file = File(
        context.filesDir,
        "replicas/replica_${deviceId.replace(Regex("[^A-Za-z0-9._-]"), "_")}.jsonl",
    )
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun read(): SyncReplica = if (!file.isFile) {
        SyncReplica(deviceId)
    } else {
        SyncReplica(
            deviceId,
            file.readLines().mapNotNull { line ->
                runCatching { json.decodeFromString<SyncReplicaRecord>(line) }.getOrNull()
            },
        )
    }

    fun write(records: List<SyncReplicaRecord>) {
        file.parentFile?.mkdirs()
        val body = records.sortedBy { it.key }.joinToString("\n") { json.encodeToString(it) } +
            if (records.isNotEmpty()) "\n" else ""
        AtomicPublish.publish(file, body.encodeToByteArray())
    }

    fun merge(remote: List<SyncReplica>): List<SyncReplicaRecord> = SyncReplicaMerge.merge(remote + read())
}
