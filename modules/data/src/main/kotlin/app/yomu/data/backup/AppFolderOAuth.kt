package app.yomu.data.backup

import android.net.Uri
import app.yomu.core.common.AppError
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.Pref
import app.yomu.core.datastore.SecretPref
import app.yomu.core.datastore.SecretState
import app.yomu.source.await
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID

/** Application-folder cloud providers. Configuration is passed by the app at build time. */
enum class AppFolderProvider(
    val label: String,
    val redirectHost: String,
    val auth: String,
    val token: String,
    val scope: String,
) {
    DROPBOX(
        "Dropbox",
        "dropbox-auth",
        "https://www.dropbox.com/oauth2/authorize",
        "https://api.dropboxapi.com/oauth2/token",
        "files.content.read files.content.write files.metadata.read account_info.read",
    ),
    ONEDRIVE(
        "OneDrive",
        "onedrive-auth",
        "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize",
        "https://login.microsoftonline.com/consumers/oauth2/v2.0/token",
        "offline_access Files.ReadWrite.AppFolder User.Read",
    ),
    GOOGLE_DRIVE(
        "Google Drive",
        "gdrive-auth",
        "https://accounts.google.com/o/oauth2/v2/auth",
        "https://oauth2.googleapis.com/token",
        "https://www.googleapis.com/auth/drive.appdata",
    );

    val redirect: String get() = "yomu://$redirectHost"
}

data class AppFolderOAuthConfig(
    val dropbox: String = "",
    val oneDrive: String = "",
    val googleDrive: String = "",
) {
    fun id(provider: AppFolderProvider): String = when (provider) {
        AppFolderProvider.DROPBOX -> dropbox
        AppFolderProvider.ONEDRIVE -> oneDrive
        AppFolderProvider.GOOGLE_DRIVE -> googleDrive
    }
}

@Serializable
data class CloudAccountProfile(
    val displayName: String = "",
    val email: String = "",
    val accountId: String = "",
    val updatedAt: Long = 0L,
)

enum class CloudAccountState { SIGNED_OUT, CONNECTED, REVOKED, KEYSTORE_LOCKED, UNAVAILABLE }

data class CloudAccountStatus(
    val provider: AppFolderProvider,
    val state: CloudAccountState,
    val profile: CloudAccountProfile? = null,
)

/** PKCE sign-in with persisted single-use local challenge, atomic encrypted refresh-token rotation and profile state. */
class AppFolderOAuth(
    private val settings: AppSettings,
    private val client: () -> OkHttpClient,
    private val config: AppFolderOAuthConfig,
) {
    @Serializable
    private class Session(val refresh: String, val binding: String)

    @Serializable
    private class StoredAttempt(val verifier: String, val state: String, val createdAtWallMs: Long)

    @Serializable
    private class Tokens(val access_token: String, val refresh_token: String? = null, val expires_in: Long = 3600)

    private class Attempt(val request: PkceRequest, val createdAtWallMs: Long)
    private class Access(val value: String, val binding: String, val expiresAtWallMs: Long)

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val pending = mutableMapOf<AppFolderProvider, Attempt>()
    private val access = mutableMapOf<AppFolderProvider, Access>()

    fun available() = AppFolderProvider.entries.filter { config.id(it).isNotBlank() }

    fun provider(uri: Uri): AppFolderProvider? = available().firstOrNull {
        uri.scheme == "yomu" && uri.encodedAuthority == it.redirectHost && uri.path.isNullOrEmpty()
    }

    fun secret(provider: AppFolderProvider): SecretPref = when (provider) {
        AppFolderProvider.DROPBOX -> settings.dropboxRefreshToken
        AppFolderProvider.ONEDRIVE -> settings.onedriveRefreshToken
        AppFolderProvider.GOOGLE_DRIVE -> settings.gdriveRefreshToken
    }

    private fun pendingSecret(provider: AppFolderProvider): SecretPref = when (provider) {
        AppFolderProvider.DROPBOX -> settings.dropboxPendingAuth
        AppFolderProvider.ONEDRIVE -> settings.onedrivePendingAuth
        AppFolderProvider.GOOGLE_DRIVE -> settings.gdrivePendingAuth
    }

    private fun accountPref(provider: AppFolderProvider): Pref<String, String> = when (provider) {
        AppFolderProvider.DROPBOX -> settings.dropboxAccountJson
        AppFolderProvider.ONEDRIVE -> settings.onedriveAccountJson
        AppFolderProvider.GOOGLE_DRIVE -> settings.gdriveAccountJson
    }

    private fun revokedPref(provider: AppFolderProvider): Pref<Boolean, Boolean> = when (provider) {
        AppFolderProvider.DROPBOX -> settings.dropboxRevoked
        AppFolderProvider.ONEDRIVE -> settings.onedriveRevoked
        AppFolderProvider.GOOGLE_DRIVE -> settings.gdriveRevoked
    }

    fun observeStatus(provider: AppFolderProvider): Flow<CloudAccountStatus> =
        combine(
            secret(provider).secretState,
            revokedPref(provider).flow,
            accountPref(provider).flow,
        ) { tokenState, revoked, rawProfile ->
            val state = when {
                provider !in available() -> CloudAccountState.UNAVAILABLE
                tokenState == SecretState.Unavailable -> CloudAccountState.KEYSTORE_LOCKED
                revoked -> CloudAccountState.REVOKED
                tokenState is SecretState.Available -> CloudAccountState.CONNECTED
                else -> CloudAccountState.SIGNED_OUT
            }
            val profile = rawProfile.takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString<CloudAccountProfile>(it) }.getOrNull() }
            CloudAccountStatus(provider = provider, state = state, profile = profile)
        }

    suspend fun start(provider: AppFolderProvider): String = lock.withLock {
        val id = config.id(provider).also { require(it.isNotBlank()) }
        val pkce = PkceOAuth.create()
        val now = System.currentTimeMillis()
        pending[provider] = Attempt(pkce, now)
        pendingSecret(provider).set(json.encodeToString(StoredAttempt(pkce.verifier, pkce.state, now)))
        provider.auth.toHttpUrl().newBuilder()
            .addQueryParameter("client_id", id)
            .addQueryParameter("redirect_uri", provider.redirect)
            .addQueryParameter("response_type", "code")
            .addQueryParameter("scope", provider.scope)
            .addQueryParameter("state", pkce.state)
            .addQueryParameter("code_challenge", pkce.challenge)
            .addQueryParameter("code_challenge_method", "S256")
            .apply {
                when (provider) {
                    AppFolderProvider.DROPBOX -> addQueryParameter("token_access_type", "offline")
                    AppFolderProvider.GOOGLE_DRIVE -> {
                        addQueryParameter("access_type", "offline")
                        addQueryParameter("prompt", "consent")
                    }
                    AppFolderProvider.ONEDRIVE -> Unit
                }
            }
            .build().toString()
    }

    suspend fun finish(uri: Uri) = lock.withLock {
        val provider = provider(uri) ?: throw IOException("Unknown cloud sign-in callback")
        val attempt = loadPendingAttempt(provider) ?: throw IOException("Start sign-in again from Yomu")
        val state = uri.getQueryParameters("state").singleOrNull().orEmpty()
        if (!PkceOAuth.verifyState(attempt.request.state, state)) throw IOException("Cloud sign-in state did not match")
        pending.remove(provider)
        pendingSecret(provider).set("")
        val code = uri.getQueryParameters("code").singleOrNull()?.takeIf(String::isNotBlank)
        val elapsed = System.currentTimeMillis() - attempt.createdAtWallMs
        if (code == null || elapsed > SESSION_MS || elapsed < -CLOCK_SKEW_MS) {
            throw IOException("Cloud sign-in was declined or expired")
        }
        val tokens = exchange(
            provider,
            FormBody.Builder().add("grant_type", "authorization_code").add("code", code)
                .add("redirect_uri", provider.redirect).add("code_verifier", attempt.request.verifier),
        )
        val refresh = tokens.refresh_token?.takeIf(String::isNotBlank)
            ?: throw IOException("Cloud sign-in did not provide offline access")
        val binding = UUID.randomUUID().toString()
        secret(provider).set(json.encodeToString(Session(refresh, binding)))
        revokedPref(provider).set(false)
        accountPref(provider).set("")
        saveAccess(provider, binding, tokens)
    }

    private suspend fun loadPendingAttempt(provider: AppFolderProvider): Attempt? {
        pending[provider]?.let { return it }
        val secretState = pendingSecret(provider).readSecret()
        val raw = (secretState as? SecretState.Available)?.value ?: return null
        val stored = runCatching { json.decodeFromString<StoredAttempt>(raw) }.getOrNull() ?: return null
        return Attempt(PkceRequest(state = stored.state, verifier = stored.verifier, challenge = ""), stored.createdAtWallMs)
    }

    suspend fun refreshProfile(provider: AppFolderProvider): CloudAccountProfile? {
        val session = session(provider)
        val token = accessToken(provider, session.binding)
        val url = when (provider) {
            AppFolderProvider.DROPBOX -> "https://api.dropboxapi.com/2/users/get_current_account"
            AppFolderProvider.ONEDRIVE -> "https://graph.microsoft.com/v1.0/me"
            AppFolderProvider.GOOGLE_DRIVE -> "https://www.googleapis.com/drive/v3/about?fields=user(displayName,emailAddress,permissionId)"
        }
        val request = Request.Builder().url(url).header("Authorization", "Bearer $token").let { builder ->
            if (provider == AppFolderProvider.DROPBOX) builder.post(ByteArray(0).toRequestBody(null)) else builder.get()
        }.build()
        val noRedirect = client().newBuilder().followRedirects(false).followSslRedirects(false).build()
        noRedirect.newCall(request).await().use { response ->
            if (response.code == 401) {
                revokedPref(provider).set(true)
                access.remove(provider)
                throw SyncHttpException(401, "Cloud authorization expired or revoked — sign in again")
            }
            if (!response.isSuccessful) {
                throw SyncHttpException(response.code, "Could not load cloud profile (HTTP ${response.code})")
            }
            val raw = readSyncBytes(response.body.byteStream(), 64 * 1024).decodeToString()
            val obj = json.parseToJsonElement(raw).jsonObject
            val profile = when (provider) {
                AppFolderProvider.DROPBOX -> {
                    val nameObj = obj["name"] as? JsonObject
                    CloudAccountProfile(
                        displayName = nameObj.str("display_name").orEmpty(),
                        email = obj.str("email").orEmpty(),
                        accountId = obj.str("account_id").orEmpty(),
                        updatedAt = System.currentTimeMillis(),
                    )
                }
                AppFolderProvider.ONEDRIVE -> CloudAccountProfile(
                    displayName = obj.str("displayName").orEmpty(),
                    email = obj.str("mail") ?: obj.str("userPrincipalName").orEmpty(),
                    accountId = obj.str("id").orEmpty(),
                    updatedAt = System.currentTimeMillis(),
                )
                AppFolderProvider.GOOGLE_DRIVE -> {
                    val userObj = obj["user"] as? JsonObject
                    CloudAccountProfile(
                        displayName = userObj.str("displayName").orEmpty(),
                        email = userObj.str("emailAddress").orEmpty(),
                        accountId = userObj.str("permissionId").orEmpty(),
                        updatedAt = System.currentTimeMillis(),
                    )
                }
            }
            accountPref(provider).set(json.encodeToString(profile))
            return profile
        }
    }

    suspend fun signOut(provider: AppFolderProvider) = lock.withLock {
        pending.remove(provider)
        access.remove(provider)
        secret(provider).set("")
        pendingSecret(provider).set("")
        accountPref(provider).set("")
        revokedPref(provider).set(false)
    }

    suspend fun backend(provider: AppFolderProvider): SyncBackend {
        val session = session(provider)
        val token = suspend { accessToken(provider, session.binding) }
        val delegate = when (provider) {
            AppFolderProvider.DROPBOX -> DropboxSyncBackend(client(), token, session.binding)
            AppFolderProvider.ONEDRIVE -> OneDriveSyncBackend(client(), token, session.binding)
            AppFolderProvider.GOOGLE_DRIVE -> GoogleDriveSyncBackend(client(), token, session.binding)
        }
        return object : SyncBackend {
            override val id: String get() = delegate.id
            override suspend fun read(): SyncFile? = withUnauthorizedRetry(provider, session.binding) { delegate.read() }
            override suspend fun write(bytes: ByteArray, previous: SyncFile?) =
                withUnauthorizedRetry(provider, session.binding) { delegate.write(bytes, previous) }
            override suspend fun check() = withUnauthorizedRetry(provider, session.binding) { delegate.check() }
        }
    }

    private suspend fun <T> withUnauthorizedRetry(
        provider: AppFolderProvider,
        binding: String,
        block: suspend () -> T,
    ): T {
        return try {
            block()
        } catch (e: SyncHttpException) {
            if (e.status != 401) throw e
            val hadCached = invalidateAccess(provider, binding)
            if (!hadCached) throw e
            // Cached token may have been revoked or expired early: force one refresh and retry once.
            block()
        }
    }

    private suspend fun invalidateAccess(provider: AppFolderProvider, binding: String): Boolean = lock.withLock {
        val current = access[provider]
        if (current != null && current.binding == binding) {
            access.remove(provider)
            true
        } else {
            false
        }
    }

    private suspend fun session(provider: AppFolderProvider): Session {
        if (provider !in available()) throw IOException("Cloud provider is not configured in this build")
        if (revokedPref(provider).get()) throw SyncHttpException(401, "Cloud authorization expired or revoked — sign in again")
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
        val now = System.currentTimeMillis()
        access[provider]?.takeIf { it.binding == binding && it.expiresAtWallMs > now + 60_000 }?.let { return@withLock it.value }
        val tokens = try {
            exchange(provider, FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", current.refresh))
        } catch (e: SyncHttpException) {
            val isInvalidGrant = e.body.contains("invalid_grant", ignoreCase = true) ||
                e.body.contains("revoked", ignoreCase = true)
            val revoked = e.status == 401 || (e.status == 400 && isInvalidGrant)
            if (revoked) {
                revokedPref(provider).set(true)
                access.remove(provider)
                throw SyncHttpException(401, "Cloud authorization expired or revoked — sign in again", e.body)
            }
            throw e
        }
        tokens.refresh_token?.takeIf(String::isNotBlank)?.let { rotated ->
            secret(provider).set(json.encodeToString(Session(rotated, current.binding)))
        }
        revokedPref(provider).set(false)
        saveAccess(provider, binding, tokens)
        tokens.access_token
    }

    private fun saveAccess(provider: AppFolderProvider, binding: String, tokens: Tokens) {
        val until = System.currentTimeMillis() + tokens.expires_in.coerceIn(0, 86_400) * 1000
        access[provider] = Access(tokens.access_token, binding, until)
    }

    private suspend fun exchange(provider: AppFolderProvider, body: FormBody.Builder): Tokens {
        val request = Request.Builder().url(provider.token)
            .post(body.add("client_id", config.id(provider)).build()).build()
        val noRedirect = client().newBuilder().followRedirects(false).followSslRedirects(false).build()
        noRedirect.newCall(request).await().use { response ->
            val raw = runCatching { readSyncBytes(response.body.byteStream(), 64 * 1024).decodeToString() }.getOrDefault("")
            if (!response.isSuccessful) {
                throw SyncHttpException(response.code, "Cloud authorization failed (HTTP ${response.code})", raw)
            }
            val reply = json.decodeFromString<Tokens>(raw)
            if (reply.access_token.isBlank()) throw IOException("Cloud authorization returned no access token")
            return reply
        }
    }

    private fun JsonObject?.str(key: String): String? = this?.get(key)?.jsonPrimitive?.contentOrNull

    private companion object {
        const val SESSION_MS = 10 * 60 * 1000L
        const val CLOCK_SKEW_MS = 60_000L
    }
}
