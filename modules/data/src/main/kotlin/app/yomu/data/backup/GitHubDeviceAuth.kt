package app.yomu.data.backup

import app.yomu.source.boundedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class GitHubDeviceCode(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_uri") val verificationUri: String,
    @SerialName("expires_in") val expiresInSeconds: Long,
    @SerialName("interval") val intervalSeconds: Long = 5,
) {
    override fun toString() = "GitHubDeviceCode([redacted])"
}

/** GitHub OAuth device flow. A client id is a build property, never an embedded client secret. */
class GitHubDeviceAuth(private val client: OkHttpClient, private val endpoint: String = "https://github.com/login") {
    @Serializable
    private data class TokenResponse(@SerialName("access_token") val accessToken: String? = null, val error: String? = null)

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun requestDeviceCode(clientId: String): GitHubDeviceCode {
        require(clientId.isNotBlank()) { "GitHub OAuth is not configured" }
        val form = FormBody.Builder().add("client_id", clientId).add("scope", "repo").build()
        return json.decodeFromString<GitHubDeviceCode>(post("device/code", form)).also {
            check(it.deviceCode.isNotBlank() && it.userCode.isNotBlank() && it.expiresInSeconds in 1..3600 && it.intervalSeconds in 1..3600) {
                "Invalid GitHub device-code response"
            }
        }
    }

    suspend fun pollToken(clientId: String, device: GitHubDeviceCode): String {
        require(device.expiresInSeconds in 1..3600 && device.intervalSeconds in 1..3600)
        return withTimeoutOrNull(device.expiresInSeconds * 1000) { awaitToken(clientId, device) }
            ?: error("GitHub device code expired")
    }

    private suspend fun awaitToken(clientId: String, device: GitHubDeviceCode): String {
        var interval = device.intervalSeconds
        val form = FormBody.Builder().add("client_id", clientId).add("device_code", device.deviceCode)
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code").build()
        while (true) {
            delay(interval * 1000)
            val reply = json.decodeFromString<TokenResponse>(post("oauth/access_token", form))
            reply.accessToken?.takeIf { it.isNotBlank() }?.let { return it }
            when (reply.error) {
                "authorization_pending" -> Unit
                "slow_down" -> interval += 5
                "expired_token" -> error("GitHub device code expired")
                "access_denied" -> error("GitHub device authorization was declined")
                else -> error("GitHub device authorization failed")
            }
        }
    }

    private suspend fun post(path: String, body: FormBody): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$endpoint/$path").header("Accept", "application/json").post(body).build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "GitHub authorization request failed (HTTP ${response.code})" }
            response.body.boundedText()
        }
    }
}
