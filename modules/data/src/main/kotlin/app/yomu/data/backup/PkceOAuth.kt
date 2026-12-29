package app.yomu.data.backup

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Shared PKCE/state material for App Folder cloud providers. */
data class PkceRequest(val state: String, val verifier: String, val challenge: String)

object PkceOAuth {
    fun create(): PkceRequest {
        val random = ByteArray(32).also(SecureRandom()::nextBytes)
        val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(random)
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
        )
        val state = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(24).also(SecureRandom()::nextBytes))
        return PkceRequest(state, verifier, challenge)
    }

    fun verifyState(expected: String, actual: String): Boolean =
        MessageDigest.isEqual(expected.toByteArray(), actual.toByteArray())
}
