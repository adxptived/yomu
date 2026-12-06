package app.yomu.data.backup

import android.net.Uri
import app.yomu.core.common.AppError
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SecretPref
import app.yomu.core.datastore.SecretState
import app.yomu.source.await
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** The two application-folder providers. Configuration is passed by the app at build time. */
enum class AppFolderProvider(val label: String, val redirectHost: String, val auth: String, val token: String, val scope: String) {
    DROPBOX("Dropbox", "dropbox-auth", "https://www.dropbox.com/oauth2/authorize", "https://api.dropboxapi.com/oauth2/token",
        "files.content.read files.content.write files.metadata.read"),
    ONEDRIVE("OneDrive", "onedrive-auth", "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize",
        "https://login.microsoftonline.com/consumers/oauth2/v2.0/token", "offline_access Files.ReadWrite.AppFolder");

    val redirect: String get() = "yomu://$redirectHost"
}

data class AppFolderOAuthConfig(val dropbox: String = "", val oneDrive: String = "") {
    fun id(provider: AppFolderProvider): String = if (provider == AppFolderProvider.DROPBOX) dropbox else oneDrive
}

/** PKCE sign-in with a single-use local challenge and an atomic encrypted refresh-token record. */
class AppFolderOAuth(
    private val settings: AppSettings,
    private val client: () -> OkHttpClient,
    private val config: AppFolderOAuthConfig,
) {
    @Serializable
    private class Session(val refresh: String, val binding: String)

    @Serializable
    private class Tokens(val access_token: String, val refresh_token: String? = null, val expires_in: Long = 3600)

    private class Attempt(val request: PkceRequest, val createdAt: Long)
    private class Access(val value: String, val binding: String, val expiresAt: Long)
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val pending = mutableMapOf<AppFolderProvider, Attempt>()
    private val access = mutableMapOf<AppFolderProvider, Access>()

    fun available() = AppFolderProvider.entries.filter { config.id(it).isNotBlank() }

    fun provider(uri: Uri): AppFolderProvider? = available().firstOrNull {
        uri.scheme == "yomu" && uri.encodedAuthority == it.redirectHost && uri.path.isNullOrEmpty()
    }

    fun secret(provider: AppFolderProvider): SecretPref = if (provider == AppFolderProvider.DROPBOX) settings.dropboxRefreshToken else settings.onedriveRefreshToken

    suspend fun start(provider: AppFolderProvider): String = lock.withLock {
        val id = config.id(provider).also { require(it.isNotBlank()) }
        val pkce = PkceOAuth.create()
        pending[provider] = Attempt(pkce, android.os.SystemClock.elapsedRealtime())
        provider.auth.toHttpUrl().newBuilder()
            .addQueryParameter("client_id", id)
            .addQueryParameter("redirect_uri", provider.redirect)
            .addQueryParameter("response_type", "code")
            .addQueryParameter("scope", provider.scope)
            .addQueryParameter("state", pkce.state)
            .addQueryParameter("code_challenge", pkce.challenge)
            .addQueryParameter("code_challenge_method", "S256")
            .apply { if (provider == AppFolderProvider.DROPBOX) addQueryParameter("token_access_type", "offline") }
            .build().toString()
    }

    suspend fun finish(uri: Uri) = lock.withLock {
        val provider = provider(uri) ?: throw IOException("Unknown cloud sign-in callback")
        val attempt = pending[provider] ?: throw IOException("Start sign-in again from Yomu")
        val state = uri.getQueryParameters("state").singleOrNull().orEmpty()
        if (!PkceOAuth.verifyState(attempt.request.state, state)) throw IOException("Cloud sign-in state did not match")
        pending.remove(provider)
        val code = uri.getQueryParameters("code").singleOrNull()?.takeIf(String::isNotBlank)
        if (code == null || android.os.SystemClock.elapsedRealtime() - attempt.createdAt > SESSION_MS) {
            throw IOException("Cloud sign-in was declined or expired")
        }
        val tokens = exchange(provider, FormBody.Builder().add("grant_type", "authorization_code").add("code", code)
            .add("redirect_uri", provider.redirect).add("code_verifier", attempt.request.verifier))
        val refresh = tokens.refresh_token?.takeIf(String::isNotBlank) ?: throw IOException("Cloud sign-in did not provide offline access")
        val binding = java.util.UUID.randomUUID().toString()
        secret(provider).set(json.encodeToString(Session(refresh, binding)))
        saveAccess(provider, binding, tokens)
    }

    suspend fun backend(provider: AppFolderProvider): SyncBackend {
        val session = session(provider)
        val token = suspend { accessToken(provider, session.binding) }
        return when (provider) {
            AppFolderProvider.DROPBOX -> DropboxSyncBackend(client(), token, session.binding)
            AppFolderProvider.ONEDRIVE -> OneDriveSyncBackend(client(), token, session.binding)
        }
    }

    private suspend fun session(provider: AppFolderProvider): Session {
        if (provider !in available()) throw IOException("Cloud provider is not configured in this build")
        val raw = when (val state = secret(provider).readSecret()) {
            is SecretState.Available -> state.value
            SecretState.Unavailable -> throw AppError.SecretStorage(AppError.SecretStorage.Reason.KEY_UNAVAILABLE)
            else -> throw SyncHttpException(401, "Cloud sign-in is required")
        }
        return json.decodeFromString<Session>(raw)
    }

    private suspend fun accessToken(provider: AppFolderProvider, binding: String): String = lock.withLock {
        val current = session(provider)
        if (current.binding != binding) throw IOException("Cloud account changed during sync")
        val now = android.os.SystemClock.elapsedRealtime()
        access[provider]?.takeIf { it.binding == binding && it.expiresAt > now + 60_000 }?.let { return@withLock it.value }
        val tokens = exchange(provider, FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", current.refresh))
        tokens.refresh_token?.takeIf(String::isNotBlank)?.let { rotated ->
            secret(provider).set(json.encodeToString(Session(rotated, current.binding)))
        }
        saveAccess(provider, binding, tokens)
        tokens.access_token
    }

    private fun saveAccess(provider: AppFolderProvider, binding: String, tokens: Tokens) {
        val until = android.os.SystemClock.elapsedRealtime() + tokens.expires_in.coerceIn(0, 86_400) * 1000
        access[provider] = Access(tokens.access_token, binding, until)
    }

    private suspend fun exchange(provider: AppFolderProvider, body: FormBody.Builder): Tokens {
        val request = Request.Builder().url(provider.token)
            .post(body.add("client_id", config.id(provider)).build()).build()
        val noRedirect = client().newBuilder().followRedirects(false).followSslRedirects(false).build()
        noRedirect.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw SyncHttpException(response.code, "Cloud authorization failed (HTTP ${response.code})")
            val reply = json.decodeFromString<Tokens>(readSyncBytes(response.body.byteStream(), 64 * 1024).decodeToString())
            if (reply.access_token.isBlank()) throw IOException("Cloud authorization returned no access token")
            return reply
        }
    }

    private companion object { const val SESSION_MS = 10 * 60 * 1000L }
}
