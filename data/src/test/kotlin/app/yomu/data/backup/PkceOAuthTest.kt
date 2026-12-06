package app.yomu.data.backup

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PkceOAuthTest {
    @Test fun `requests use unique state and verifier`() {
        val a = PkceOAuth.create()
        val b = PkceOAuth.create()
        assertNotEquals(a.state, b.state)
        assertNotEquals(a.verifier, b.verifier)
        assertTrue(PkceOAuth.verifyState(a.state, a.state))
        assertFalse(PkceOAuth.verifyState(a.state, b.state))
    }
}
