package app.yomu.data.settings

import android.content.Context
import app.yomu.core.common.AppError
import app.yomu.core.common.SecretCipher
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SecretState
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * R1: a secret in the settings is encrypted before DataStore is touched. A Keystore failure fails the save and keeps
 * the previous value; plaintext never reaches the file; the legacy plaintext is retried until the key is available.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SecretSettingsTest {
    private val context get() = RuntimeEnvironment.getApplication() as Context

    private fun key(): SecretKey = KeyGenerator.getInstance("AES").apply { init(128) }.generateKey()

    /** A stand-in for the Keystore cipher: [available] fails every write, [plaintext] writes as an old version did. */
    private class FakeCipher(
        val key: SecretKey,
        var available: Boolean = true,
        var plaintext: Boolean = false,
    ) : SecretCipher("settings-secrets-test", key) {
        override fun encode(value: String): String? = when {
            !available -> null
            plaintext -> value
            else -> super.encode(value)
        }
    }

    private suspend fun raw(settings: AppSettings, name: String): String? =
        settings.exportJson(includeSecrets = true)[name]?.jsonObject?.get("v")?.jsonPrimitive?.content

    @Test
    fun `a failed first save stores nothing`() = runBlocking {
        val cipher = FakeCipher(key(), available = false)
        val settings = AppSettings(context, cipher).apply { resetAll() }

        val error = runCatching { settings.deeplKey.set("sk-live") }.exceptionOrNull()

        assertTrue(error is AppError.SecretStorage)
        assertEquals(SecretState.Empty, settings.deeplKey.readSecret())
        assertEquals("", settings.deeplKey.get())
        assertFalse(settings.exportJson(includeSecrets = true).containsKey("deepl_key"))
        // The report names the state, never the value that failed to save.
        assertFalse(error!!.message.orEmpty().contains("sk-live"))
        settings.resetAll()
    }

    @Test
    fun `a failed replace keeps the previous secret`() = runBlocking {
        val cipher = FakeCipher(key())
        val settings = AppSettings(context, cipher).apply { resetAll() }
        settings.deeplKey.set("first")
        val stored = raw(settings, "deepl_key")
        assertTrue(stored != null && SecretCipher.isEncoded(stored) && !stored.contains("first"))

        cipher.available = false
        val error = runCatching { settings.deeplKey.set("second") }.exceptionOrNull()

        assertTrue(error is AppError.SecretStorage)
        assertEquals("first", settings.deeplKey.get())
        assertEquals(stored, raw(settings, "deepl_key"))
        settings.resetAll()
    }

    @Test
    fun `clearing a secret needs no key`() = runBlocking {
        val cipher = FakeCipher(key())
        val settings = AppSettings(context, cipher).apply { resetAll() }
        settings.deeplKey.set("first")

        cipher.available = false
        settings.deeplKey.set("")

        assertEquals(SecretState.Empty, settings.deeplKey.readSecret())
        assertFalse(settings.exportJson(includeSecrets = true).containsKey("deepl_key"))
        settings.resetAll()
    }

    @Test
    fun `a key that is gone is lost and can be entered again`() = runBlocking {
        AppSettings(context, FakeCipher(key())).apply { resetAll(); deeplKey.set("sk-live") }

        // Another key opens nothing: the setting is not silently empty, it is lost.
        val settings = AppSettings(context, FakeCipher(key()))
        assertEquals(SecretState.Lost, settings.deeplKey.readSecret())
        assertEquals("", settings.deeplKey.get())

        settings.deeplKey.set("sk-new")
        assertEquals(SecretState.Available("sk-new"), settings.deeplKey.readSecret())
        settings.resetAll()
    }

    @Test
    fun `a secret is absent from an export and ciphertext with secrets`() = runBlocking {
        val settings = AppSettings(context, FakeCipher(key())).apply { resetAll() }
        settings.deeplKey.set("sk-live")
        settings.githubToken.set("ghp-token")

        val exported = settings.exportJson()
        assertFalse(exported.containsKey("deepl_key"))
        assertFalse(exported.containsKey("github_token"))

        val withSecrets = settings.exportJson(includeSecrets = true)
        val stored = withSecrets["deepl_key"]?.jsonObject?.get("v")?.jsonPrimitive?.content
        assertNotNull(stored)
        assertTrue(SecretCipher.isEncoded(stored!!))
        assertNotEquals("sk-live", stored)
        settings.resetAll()
    }

    @Test
    fun `legacy plaintext secrets are encrypted once the keystore answers`() = runBlocking {
        // A value written by an older version: stored as plaintext.
        val legacy = FakeCipher(key(), plaintext = true)
        val old = AppSettings(context, legacy).apply { resetAll(); deeplKey.set("sk-legacy") }
        assertEquals("sk-legacy", raw(old, "deepl_key"))

        // The Keystore is not ready at startup: the value stays readable and plaintext, the next start retries.
        AppSettings(context, FakeCipher(legacy.key, available = false)).migrate()
        assertEquals("sk-legacy", raw(old, "deepl_key"))

        val working = AppSettings(context, FakeCipher(key()))
        working.migrate()
        val stored = raw(working, "deepl_key")
        assertTrue(stored != null && SecretCipher.isEncoded(stored))
        assertEquals("sk-legacy", working.deeplKey.get())
        assertEquals(SecretState.Available("sk-legacy"), working.deeplKey.readSecret())

        // A second start does not encrypt the ciphertext again.
        working.migrate()
        assertEquals(stored, raw(working, "deepl_key"))
        working.resetAll()
    }

    @Test
    fun `a closed keystore reports the stored value as unavailable, not empty`() = runBlocking {
        val key = key()
        AppSettings(context, FakeCipher(key)).apply { resetAll(); deeplKey.set("sk-live") }

        val closed = AppSettings(context, SecretCipher("settings-secrets-test", keyProvider = { null }))
        assertEquals(SecretState.Unavailable, closed.deeplKey.readSecret())
        assertEquals("", closed.deeplKey.get())

        // The value was not dropped: once the Keystore answers again it reads the same secret.
        val reopened = AppSettings(context, FakeCipher(key))
        assertEquals(SecretState.Available("sk-live"), reopened.deeplKey.readSecret())
        reopened.resetAll()
    }

    @Test
    fun `a pin hash is never stored as plaintext`() = runBlocking {
        val settings = AppSettings(context, FakeCipher(key(), available = false)).apply { resetAll() }

        assertTrue(runCatching { settings.pinHash.set("pbkdf2-hash") }.exceptionOrNull() is AppError.SecretStorage)

        assertNull(raw(settings, "pin_hash"))
        assertEquals(SecretState.Empty, settings.pinHash.readSecret())
        settings.resetAll()
    }
}
