package app.yomu.feature.reader

import app.yomu.domain.model.Locator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PendingReaderProgressTest {
    @Test
    fun novelCacheRespectsPrivacyChangesAndRejectsErrorPages(@org.junit.jupiter.api.io.TempDir dir: java.io.File) {
        val file = dir.resolve("image")
        val progress = PendingReaderProgress()
        val image = "GIF89a".toByteArray()
        progress.setIncognito(false)
        loadNovelImage(file, progress) { "<html>".toByteArray() }
        assertFalse(file.exists())
        loadNovelImage(file, progress) {
            progress.setIncognito(true)
            progress.setIncognito(false)
            image
        }
        assertFalse(file.exists())
        file.writeText("bad cache")
        loadNovelImage(file, progress) { image }
        assertTrue(image.contentEquals(loadNovelImage(file, progress) { error("cache miss") }))
        progress.setIncognito(true)
        assertNull(loadNovelImage(file, progress) { null })
    }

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

    @Test
    fun failedAllRetriesRequeuesWithoutOverwritingNewerOrLeakingIncognito() = kotlinx.coroutines.runBlocking {
        val book = 71002L
        val progress = PendingReaderProgress(book)
        progress.setIncognito(false)
        val p1 = Locator(chapter = 4, progression = 0.5f, totalProgression = 0.5f)
        assertTrue(progress.schedule(p1))
        val firstWrite = checkNotNull(progress.take())

        // Simulate disk full on all 3 attempts.
        var attempts = 0
        var failed = false
        try {
            ReaderWrites.commit(book, firstWrite.version, { progress.isCurrent(firstWrite.generation) }) {
                attempts++
                throw java.io.IOException("ENOSPC")
            }
        } catch (_: java.io.IOException) {
            failed = true
            assertTrue(progress.requeueOnFailure(firstWrite))
        }
        assertTrue(failed)
        assertEquals(3, attempts)

        // Once disk space is freed, the requeued write is still present and commits cleanly.
        val retried = checkNotNull(progress.take())
        assertEquals(p1, retried.locator)
        var committedLocator: Locator? = null
        ReaderWrites.commit(book, retried.version, { progress.isCurrent(retried.generation) }) {
            committedLocator = retried.locator
        }
        assertEquals(p1, committedLocator)

        // A stale requeue must NOT overwrite a newer scheduled position.
        val p2 = Locator(chapter = 5, progression = 0.2f, totalProgression = 0.6f)
        assertTrue(progress.schedule(p2))
        val w2 = checkNotNull(progress.take())
        val p3 = Locator(chapter = 6, progression = 0.8f, totalProgression = 0.9f)
        assertTrue(progress.schedule(p3))
        assertFalse(progress.requeueOnFailure(w2))
        assertEquals(p3, checkNotNull(progress.take()).locator)

        // Toggling incognito prevents requeueing any write captured before the toggle.
        assertTrue(progress.schedule(p2))
        val preIncognito = checkNotNull(progress.take())
        progress.setIncognito(true)
        assertFalse(progress.requeueOnFailure(preIncognito))
        progress.setIncognito(false)
        assertFalse(progress.requeueOnFailure(preIncognito))
        assertNull(progress.take())
    }
}
