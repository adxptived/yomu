package app.yomu.core.common

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * What was found behind a stored secret.
 *
 * A plain getter cannot tell "not set" from "cannot be opened", and the two need different actions: a Keystore that is
 * closed right now only needs a retry, while a key that is gone means the value has to be entered again.
 */
sealed interface SecretDecode {
    /** The value, either decrypted or a plaintext value written by an older version. */
    data class Opened(val value: String) : SecretDecode

    /** The Android Keystore cannot be used right now (not unlocked yet, the provider is not ready): retry later. */
    data object Unavailable : SecretDecode

    /** The Keystore answers, but no key opens these bytes: the key is gone and the value cannot be recovered. */
    data object Lost : SecretDecode
}

/**
 * AES-GCM encryption with a key that never leaves the Android Keystore.
 *
 * Every value is prefixed with [PREFIX]; plaintext values written by older versions are returned as is, so a getter
 * never loses data. When the Keystore is unavailable, [encode] returns null so the caller can fail the write.
 *
 * A key that could not be created is not remembered: the next call tries the Keystore again, so a device that was
 * still starting when the first value was written does not keep the app in the "no key" state until a restart.
 */
open class SecretCipher(
    private val alias: String,
    private val key: SecretKey? = null,
    private val keyProvider: () -> SecretKey? = { createKey(alias) },
) {
    @Volatile
    private var resolved: SecretKey? = null

    /** The injected key, else the previously resolved one, else a fresh attempt at the Keystore. */
    private fun keyOrNull(): SecretKey? {
        key?.let { return it }
        resolved?.let { return it }
        // Key creation is serialised: two saves at the first start must not generate two keys and encrypt the values
        // of one with a key the Keystore no longer holds.
        synchronized(this) {
            resolved?.let { return it }
            val created = runCatching { keyProvider() }.getOrNull() ?: return null
            resolved = created
            return created
        }
    }

    open fun encode(value: String): String? {
        val k = keyOrNull() ?: return null
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, k)
            val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            PREFIX + Base64.getEncoder().encodeToString(cipher.iv + encrypted)
        }.getOrNull()
    }

    open fun decode(raw: String): String? = when (val result = decodeDetailed(raw)) {
        is SecretDecode.Opened -> result.value
        else -> null
    }

    /** [decode] with the reason a value could not be opened. */
    open fun decodeDetailed(raw: String): SecretDecode {
        if (!isEncoded(raw)) return SecretDecode.Opened(raw)
        val k = keyOrNull() ?: return SecretDecode.Unavailable
        return runCatching {
            val bytes = Base64.getDecoder().decode(raw.removePrefix(PREFIX))
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, bytes.copyOfRange(0, IV_BYTES)))
            cipher.doFinal(bytes.copyOfRange(IV_BYTES, bytes.size)).toString(Charsets.UTF_8)
        }.fold(
            onSuccess = { SecretDecode.Opened(it) },
            // The Keystore itself may answer with "authenticate first" instead of "wrong key": that is a retry, not a
            // value that is gone, and it must not lead the user to the destructive reset.
            onFailure = { if (it.looksTemporarilyUnavailable()) SecretDecode.Unavailable else SecretDecode.Lost },
        )
    }

    private fun Throwable.looksTemporarilyUnavailable(): Boolean =
        generateSequence(this) { it.cause }.take(8).any {
            val name = it.javaClass.name
            name == "android.security.keystore.UserNotAuthenticatedException" || name == "android.security.keystore.KeyStoreConnectException"
        }

    companion object {
        const val PREFIX = "enc:v1:"
        private const val PROVIDER = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12

        fun isEncoded(value: String): Boolean = value.startsWith(PREFIX)

        private fun createKey(alias: String): SecretKey? = runCatching {
            val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
            (store.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey ?: KeyGenerator
                .getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
                .apply {
                    init(
                        KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .build(),
                    )
                }
                .generateKey()
        }.getOrNull()
    }
}
