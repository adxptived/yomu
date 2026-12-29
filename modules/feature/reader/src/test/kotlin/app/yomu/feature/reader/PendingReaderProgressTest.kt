package app.yomu.feature.reader

import app.yomu.domain.model.Locator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PendingReaderProgressTest {
    @Test
    fun retryRespectsReopenAndPrivacy() = kotlinx.coroutines.runBlocking {
        val book = 71001L
        val first = ReaderWrites.next(book)
        var attempts = 0
        ReaderWrites.commit(book, first, { true }) {
            if (++attempts == 1) throw java.io.IOException()
        }
        assertEquals(2, attempts)
        val old = ReaderWrites.next(book)
        val fresh = ReaderWrites.next(book)
        ReaderWrites.commit(book, fresh, { true }) { attempts++ }
        ReaderWrites.commit(book, old, { true }) { error("Stale write") }
        assertEquals(3, attempts)
        var allowed = true
        ReaderWrites.commit(book, ReaderWrites.next(book), { allowed }) {
            check(allowed)
            allowed = false
            throw java.io.IOException()
        }
        assertFalse(allowed)
    }

    @Test
    fun privateIntervalInvalidatesQueuedAndClaimedPositions() {
        val progress = PendingReaderProgress()
        progress.setIncognito(false)
        val public = Locator(chapter = 1)
        assertTrue(progress.schedule(public))
        val claimed = checkNotNull(progress.take())
        assertTrue(progress.schedule(public))

        progress.setIncognito(true)
        assertFalse(progress.schedule(Locator(chapter = 2)))
        progress.setIncognito(false)

        assertFalse(progress.isCurrent(claimed.generation))
        assertNull(progress.take())
        val next = Locator(chapter = 3)
        assertTrue(progress.schedule(next))
        val ready = checkNotNull(progress.take())
        assertTrue(progress.isCurrent(ready.generation))
        assertEquals(next, ready.locator)
        assertNull(progress.take())
    }

    @Test
    fun onlineWriteCapturedBeforePrivateIntervalExpiresAfterIt() {
        val progress = PendingReaderProgress()
        assertNull(progress.activeGeneration())
        progress.setIncognito(false)
        val previous = checkNotNull(progress.activeGeneration())

        progress.setIncognito(true)
        assertNull(progress.activeGeneration())
        progress.setIncognito(false)

        assertFalse(progress.isCurrent(previous))
        assertTrue(progress.isCurrent(checkNotNull(progress.activeGeneration())))
    }
}
