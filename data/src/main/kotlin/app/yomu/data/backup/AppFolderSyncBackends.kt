package app.yomu.data.backup

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

private val JSON_TYPE = "application/json".toMediaType()
private val BINARY = "application/octet-stream".toMediaType()
private val parser = Json { ignoreUnknownKeys = true }

/** Dropbox's App Folder root is implicit in the OAuth app type. Updates compare the exact Dropbox revision. */
class DropboxSyncBackend(
    private val client: OkHttpClient,
    private val accessToken: suspend () -> String,
    accountId: String,
    private val api: String = "https://api.dropboxapi.com/2",
    private val contentApi: String = "https://content.dropboxapi.com/2",
) : SyncBackend {
    override val id = "dropbox-app-folder:$accountId"
    private val path = "/${SyncManager.FILE_NAME}"

    override suspend fun read(): SyncFile? = withContext(Dispatchers.IO) {
        val argument = buildJsonObject { put("path", path) }
        client.newCall(request("$contentApi/files/download", accessToken()).header("Dropbox-API-Arg", argument.toString())
            .post(ByteArray(0).toRequestBody()).build()).execute().use { response ->
            if (response.code == 409 && response.dropboxError().startsWith("path/not_found/")) return@withContext null
            response.requireOk("Dropbox download")
            val revision = response.header("Dropbox-API-Result")?.let(::objectOf)?.string("rev")
                ?: throw IOException("Dropbox did not return a revision")
            SyncFile(readSyncBytes(response.body.byteStream(), MAX_SYNC_FILE_BYTES), revision)
        }
    }

    override suspend fun write(bytes: ByteArray, previous: SyncFile?) = withContext(Dispatchers.IO) {
        checkSize(bytes)
        val commit = buildJsonObject {
            put("path", path)
            put("autorename", false)
            put("strict_conflict", true)
            put("mode", if (previous == null) buildJsonObject { put(".tag", "add") } else buildJsonObject {
                put(".tag", "update")
                put("update", previous.tag ?: throw SyncConflictException())
            })
        }
        client.newCall(request("$contentApi/files/upload", accessToken()).header("Dropbox-API-Arg", commit.toString())
            .post(bytes.toRequestBody(BINARY)).build()).execute().use { response ->
            if (response.code == 409 && response.dropboxError().startsWith("path/conflict/")) throw SyncConflictException()
            response.requireOk("Dropbox upload")
        }
    }

    override suspend fun check() = withContext(Dispatchers.IO) {
        val list = buildJsonObject { put("path", ""); put("limit", 1) }
        client.newCall(request("$api/files/list_folder", accessToken()).post(list.toString().toRequestBody(JSON_TYPE)).build())
            .execute().use { it.requireOk("Dropbox App Folder") }
    }

    private fun Response.dropboxError(): String = runCatching { objectOf(peekBody(16_384).string()).string("error_summary").orEmpty() }.getOrDefault("")
}

/** Microsoft Graph's App Folder. Large updates use an upload session with aligned 320 KiB ranges. */
class OneDriveSyncBackend(
    client: OkHttpClient,
    private val accessToken: suspend () -> String,
    accountId: String,
    private val graph: String = "https://graph.microsoft.com/v1.0",
) : SyncBackend {
    override val id = "onedrive-app-folder:$accountId"
    private val client = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    private val isolatedClient = this.client.newBuilder().cookieJar(okhttp3.CookieJar.NO_COOKIES).build()
    private val folder = "$graph/me/drive/special/approot"
    private val item = "$folder:/${SyncManager.FILE_NAME}"

    override suspend fun read(): SyncFile? = withContext(Dispatchers.IO) {
        val token = accessToken()
        val info = client.newCall(request(item, token).get().build()).execute().use { response ->
            if (response.code == 404) return@withContext null
            response.requireOk("OneDrive metadata")
            objectOf(readSyncBytes(response.body.byteStream(), 64 * 1024).decodeToString())
        }
        val tag = info.string("eTag") ?: throw IOException("OneDrive did not return a version")
        val download = trustedCapability(info.string("@microsoft.graph.downloadUrl"))
        isolatedClient.newCall(Request.Builder().url(download).get().build()).execute().use { response ->
            response.requireOk("OneDrive download")
            SyncFile(readSyncBytes(response.body.byteStream(), MAX_SYNC_FILE_BYTES), tag)
        }
    }

    override suspend fun write(bytes: ByteArray, previous: SyncFile?) = withContext(Dispatchers.IO) {
        checkSize(bytes)
        val token = accessToken()
        // A create requests conflict detection explicitly instead of the Graph default (replace).
        if (bytes.size <= SIMPLE_LIMIT && previous != null) {
            client.newCall(request("$item:/content", token).header("If-Match", previous.tag ?: throw SyncConflictException())
                .put(bytes.toRequestBody(BINARY)).build()).execute().use { it.requireOk("OneDrive upload") }
        } else {
            uploadSession(token, bytes, previous)
        }
    }

    private fun uploadSession(token: String, bytes: ByteArray, previous: SyncFile?) {
        require(bytes.isNotEmpty()) { "Cannot upload an empty sync document" }
        val body = buildJsonObject {
            put("item", buildJsonObject { put("@microsoft.graph.conflictBehavior", if (previous == null) "fail" else "replace") })
        }
        val create = request("$item:/createUploadSession", token).apply {
            if (previous != null) header("If-Match", previous.tag ?: throw SyncConflictException())
        }.post(body.toString().toRequestBody(JSON_TYPE)).build()
        val uploadUrl = client.newCall(create).execute().use { response ->
            response.requireOk("OneDrive upload session")
            trustedCapability(objectOf(readSyncBytes(response.body.byteStream(), 64 * 1024).decodeToString()).string("uploadUrl"))
        }
        for (start in bytes.indices step CHUNK_BYTES) {
            val end = minOf(start + CHUNK_BYTES, bytes.size)
            val push = Request.Builder().url(uploadUrl)
                .header("Content-Range", "bytes $start-${end - 1}/${bytes.size}")
                .put(bytes.toRequestBody(BINARY, start, end - start)).build()
            isolatedClient.newCall(push).execute().use { response ->
                response.requireOk("OneDrive upload chunk")
                if ((end == bytes.size) == (response.code == 202)) throw IOException("OneDrive returned an unexpected upload state")
            }
        }
    }

    override suspend fun check() = withContext(Dispatchers.IO) {
        client.newCall(request(folder, accessToken()).get().build()).execute().use { it.requireOk("OneDrive App Folder") }
    }

    private fun trustedCapability(value: String?) = value?.toHttpUrlOrNull()?.takeIf { url ->
        url.isHttps && url.username.isEmpty() && url.password.isEmpty() &&
            listOf("1drv.com", "onedrive.com", "sharepoint.com").any { url.host == it || url.host.endsWith(".$it") }
    } ?: throw IOException("OneDrive returned an invalid transfer address")

    private companion object {
        const val SIMPLE_LIMIT = 4 * 1024 * 1024
        const val CHUNK_BYTES = 10 * 320 * 1024
    }
}

private fun request(url: String, token: String): Request.Builder {
    if (token.isBlank()) throw SyncHttpException(401, "Cloud sign-in is required")
    return Request.Builder().url(url).header("Authorization", "Bearer $token")
}

private fun checkSize(bytes: ByteArray) {
    if (bytes.size > MAX_SYNC_FILE_BYTES) throw IOException("Cloud sync file is too large")
}

private fun Response.requireOk(action: String) {
    if (code == 409 || code == 412) throw SyncConflictException()
    if (!isSuccessful) throw SyncHttpException(code, "$action failed (HTTP $code)")
}

private fun objectOf(raw: String): JsonObject = parser.parseToJsonElement(raw).jsonObject
private fun JsonObject.string(key: String): String? = get(key)?.jsonPrimitive?.contentOrNull
