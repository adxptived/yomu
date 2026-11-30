package app.yomu.core.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * The cipher behind the settings secrets: a value written by an older version stays readable, a Keystore that is not
 * ready is retried instead of remembered as "no key", and a value under a key that is gone is reported as lost rather
 * than as an empty setting.
 */
class SecretCipherTest {
    private fun key(): SecretKey = KeyGenerator.getInstance("AES").apply { init(128) }.generateKey()

    @Test
    fun `a value round-trips through the keystore key`() {
        val cipher = SecretCipher("test-round-trip", key())
        val encoded = cipher.encode("sk-live-123")

        assertNotNull(encoded)
        assertTrue(SecretCipher.isEncoded(encoded!!))
        assertFalse(encoded.contains("sk-live-123"))
        assertEquals("sk-live-123", cipher.decode(encoded))
        assertEquals(SecretDecode.Opened("sk-live-123"), cipher.decodeDetailed(encoded))
    }

    @Test
    fun `a plaintext value of an older version stays readable`() {
        val cipher = SecretCipher("test-legacy", key())

        assertEquals("sk-legacy", cipher.decode("sk-legacy"))
        assertEquals(SecretDecode.Opened("sk-legacy"), cipher.decodeDetailed("sk-legacy"))
    }

    @Test
    fun `a closed keystore fails the write and is retried later`() {
        var key: SecretKey? = null
        val cipher = SecretCipher("test-retry", keyProvider = { key })

        // The first save happens before the Keystore is ready: no value, and no remembered "no key".
        assertNull(cipher.encode("sk-live"))
        key = key()

        val encoded = cipher.encode("sk-live")
        assertNotNull(encoded)
        assertEquals("sk-live", cipher.decode(encoded!!))
    }

    @Test
    fun `a closed keystore is unavailable, not a lost value`() {
        val encoded = SecretCipher("test-unavailable", key()).encode("sk-live")!!
        val closed = SecretCipher("test-unavailable", keyProvider = { null })

        assertEquals(SecretDecode.Unavailable, closed.decodeDetailed(encoded))
        assertNull(closed.decode(encoded))
    }

    @Test
    fun `a value under another key is lost`() {
        val encoded = SecretCipher("test-lost", key()).encode("sk-live")!!
        val other = SecretCipher("test-lost", key())

        assertEquals(SecretDecode.Lost, other.decodeDetailed(encoded))
        assertNull(other.decode(encoded))
    }

    @Test
    fun `a key is created once for concurrent writes`() {
        var calls = 0
        val cipher = SecretCipher("test-concurrent", keyProvider = { calls++; key() })

        // Two saves at the first start (a sync wizard writes several secrets): they must share one key, otherwise the
        // value of one is encrypted with a key the Keystore has already replaced.
        val encoded = (1..16)
            .map { i -> java.util.concurrent.CompletableFuture.supplyAsync { cipher.encode("value-$i")!! } }
            .map { it.get() }

        assertEquals(1, calls)
        encoded.forEachIndexed { index, value -> assertEquals("value-${index + 1}", cipher.decode(value)) }
    }

    @Test
    fun `a damaged value is lost instead of crashing`() {
        val cipher = SecretCipher("test-damaged", key())

        assertEquals(SecretDecode.Lost, cipher.decodeDetailed(SecretCipher.PREFIX + "not-base64"))
        assertEquals(SecretDecode.Lost, cipher.decodeDetailed(SecretCipher.PREFIX))
    }
}
