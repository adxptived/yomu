package app.yomu.domain.backup

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SyncReplicaMergeTest {
    @Test fun `latest record wins deterministically`() {
        val result = SyncReplicaMerge.merge(listOf(
            SyncReplica("a", listOf(SyncReplicaRecord("book", "old", 1, "a"))),
            SyncReplica("b", listOf(SyncReplicaRecord("book", "new", 2, "b"))),
        ))
        assertEquals("new", result.single().value)
    }
}
