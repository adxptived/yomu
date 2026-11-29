package app.yomu

import app.yomu.core.datastore.SecretState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R1: a PIN hash that cannot be read must not switch the app lock off. "No PIN stored" is the only state that means
 * the lock is not configured; every other one keeps the lock screen, which offers a retry or a data-preserving reset.
 */
class AppLockRulesTest {
    @Test
    fun `an unreadable pin keeps the app locked`() {
        assertTrue(shouldLock(appLock = true, pin = SecretState.Available("pbkdf2-hash")))
        assertTrue(shouldLock(appLock = true, pin = SecretState.Unavailable))
        assertTrue(shouldLock(appLock = true, pin = SecretState.Lost))
    }

    @Test
    fun `no stored pin means the lock is not configured`() {
        assertFalse(shouldLock(appLock = true, pin = SecretState.Empty))
    }

    @Test
    fun `the lock switch still decides`() {
        assertFalse(shouldLock(appLock = false, pin = SecretState.Available("pbkdf2-hash")))
        assertFalse(shouldLock(appLock = false, pin = SecretState.Unavailable))
    }
}
