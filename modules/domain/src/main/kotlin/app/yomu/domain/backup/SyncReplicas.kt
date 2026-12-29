package app.yomu.domain.backup

import kotlinx.serialization.Serializable

@Serializable
data class SyncReplicaRecord(val key: String, val value: String, val updatedAt: Long, val deviceId: String)

@Serializable
data class SyncReplica(val deviceId: String, val records: List<SyncReplicaRecord> = emptyList())

/** Last-writer-wins merge by logical key; ties are deterministic by device id. */
object SyncReplicaMerge {
    fun merge(replicas: List<SyncReplica>): List<SyncReplicaRecord> = replicas.flatMap { it.records }
        .groupBy { it.key }
        .values
        .mapNotNull { records -> records.maxWithOrNull(compareBy<SyncReplicaRecord> { it.updatedAt }.thenBy { it.deviceId }) }
        .sortedBy { it.key }
}
