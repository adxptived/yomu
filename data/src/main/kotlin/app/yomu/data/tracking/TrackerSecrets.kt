package app.yomu.data.tracking

import app.yomu.core.common.SecretCipher
import javax.crypto.SecretKey

/**
 * Encrypts tracking tokens and client secrets with a key that never leaves the Android Keystore.
 *
 * A token stored by an older version stays readable until the next save re-encrypts it.
 */
internal class TrackerSecrets(key: SecretKey? = null) : SecretCipher("yomu_tracker_secrets", key)
