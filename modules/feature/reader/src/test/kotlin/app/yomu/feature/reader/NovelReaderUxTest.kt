package app.yomu.feature.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NovelReaderUxTest {
    @Before
    fun resetClock() {
        EyeReminderClock.resetForTest()
    }

    @Test
    fun eyeReminderClockAccumulatesAcrossHopsResetsAfterBreakAndSupportsSnooze() {
        var now = 1_000_000L
        EyeReminderClock.onReaderActive(now)
        assertFalse(EyeReminderClock.isDue(20, now))

        // 10 minutes reading
        now += 10 * 60_000L
        EyeReminderClock.tick(10 * 60_000L, now)
        assertFalse(EyeReminderClock.isDue(20, now))

        // Chapter hop after 2 min away (< 5 min reset threshold) keeps session time
        now += 2 * 60_000L
        EyeReminderClock.onReaderActive(now)
        now += 10 * 60_000L
        EyeReminderClock.tick(10 * 60_000L, now)
        assertTrue(EyeReminderClock.isDue(20, now))

        // Snooze suppresses for 5 min
        EyeReminderClock.snooze(5, now)
        assertFalse(EyeReminderClock.isDue(20, now + 4 * 60_000L))
        assertTrue(EyeReminderClock.isDue(20, now + 5 * 60_000L))

        // Rested clears timer
        EyeReminderClock.markRested(now + 5 * 60_000L)
        assertFalse(EyeReminderClock.isDue(20, now + 6 * 60_000L))

        // 6 min break away resets accumulated time
        val beforeBreak = now + 20 * 60_000L
        EyeReminderClock.tick(15 * 60_000L, beforeBreak)
        EyeReminderClock.onReaderActive(beforeBreak + 6 * 60_000L)
        assertEquals(60_000L, EyeReminderClock.tick(60_000L, beforeBreak + 7 * 60_000L))
    }
}
