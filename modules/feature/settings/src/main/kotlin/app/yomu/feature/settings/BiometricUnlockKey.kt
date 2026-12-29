package app.yomu.feature.settings

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** A separate Android Keystore key which needs a strong biometric for each unlock operation. */
internal object BiometricUnlockKey {
    private const val PROVIDER = "AndroidKeyStore"
    private const val ALIAS = "yomu.biometric-unlock.v1"

    private fun keyStore() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    fun newCipher(): Cipher {
        val key = keyStore().getKey(ALIAS, null) as? SecretKey ?: generateKey()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
    }

    private fun generateKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            spec.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        }
        // On API 26–29, authentication is required per use by default.
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(spec.build())
            generateKey()
        }
    }

    fun remove() {
        keyStore().deleteEntry(ALIAS)
    }
}
