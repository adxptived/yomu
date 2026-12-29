package app.yomu.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.yomu.core.common.AppError
import app.yomu.core.common.SecretCipher
import app.yomu.core.common.SecretDecode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/** What is stored for a [SecretPref]. */
sealed interface SecretState {
    /** Nothing stored, or the user cleared the value: no key is needed to clear or to save the first value. */
    data object Empty : SecretState

    data class Available(val value: String) : SecretState

    /** An encrypted value is stored, but the Keystore cannot be used right now: a later retry may still open it. */
    data object Unavailable : SecretState

    /** An encrypted value is stored and its key is gone: the value cannot be recovered, only entered again. */
    data object Lost : SecretState
}

/**
 * A setting stored encrypted with the Android Keystore key.
 *
 * Unlike a plain [Pref], a write never falls back to plaintext: the value is encrypted before DataStore is touched,
 * and when the cipher cannot encrypt, [set] throws [AppError.SecretStorage] and the previous value stays. An empty
 * value is a deliberate reset and needs no key, so a broken secret can always be cleared.
 */
class SecretPref internal constructor(
    private val dataStore: DataStore<Preferences>,
    key: Preferences.Key<String>,
    private val cipher: SecretCipher,
) : Pref<String, String>(
    dataStore,
    key,
    "",
    { raw -> (cipher.decodeDetailed(raw) as? SecretDecode.Opened)?.value },
    { value -> cipher.encode(value) ?: throw AppError.SecretStorage(AppError.SecretStorage.Reason.KEY_UNAVAILABLE) },
) {
    /** The stored value with the state of the Keystore, for screens that must tell "not set" from "cannot be read". */
    val secretState: Flow<SecretState> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs -> prefs[key] }
        .distinctUntilChanged()
        .map { raw -> stateOf(raw) }
        .distinctUntilChanged()

    suspend fun readSecret(): SecretState = secretState.first()

    override suspend fun set(value: String) {
        if (value.isEmpty()) {
            dataStore.editOffMain { it.remove(key) }
            return
        }
        // Encrypt first: a failure leaves the previous value in DataStore untouched.
        val encoded = cipher.encode(value) ?: throw AppError.SecretStorage(AppError.SecretStorage.Reason.KEY_UNAVAILABLE)
        dataStore.editOffMain { it[key] = encoded }
    }

    override suspend fun update(transform: (String) -> String) = set(transform(get()))

    private fun stateOf(raw: String?): SecretState = when {
        raw.isNullOrEmpty() -> SecretState.Empty
        else -> when (val opened = cipher.decodeDetailed(raw)) {
            is SecretDecode.Opened -> if (opened.value.isEmpty()) SecretState.Empty else SecretState.Available(opened.value)
            SecretDecode.Unavailable -> SecretState.Unavailable
            SecretDecode.Lost -> SecretState.Lost
        }
    }
}
