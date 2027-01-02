package app.yomu.data.backup

import app.yomu.source.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID

private val JSON_TYPE = "application/json".toMediaType()
private val BINARY = "application/octet-stream".toMediaType()
private val parser = Json { ignoreUnknownKeys = true }

/** Dropbox's App Folder root is implicit in the OAuth app type. Updates compare the exact Dropbox revision. */
class DropboxSyncBackend(
    rawClient: OkHttpClient,
    private val accessToken: suspend () -> String,
    accountId: String,
    private val api: String = "https://api.dropboxapi.com/2",
    private val contentApi: String = "https://content.dropboxapi.com/2",
    private val chunkBytes: Int = DEFAULT_CHUNK_BYTES,
) : SyncBackend {
    private val client: OkHttpClient = rawClient.newBuilder()
        .cookieJar(CookieJar.NO_COOKIES)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
    override val id = "dropbox-app-folder:$accountId"
    private val path = "/${SyncManager.FILE_NAME}"

    override suspend fun read(): SyncFile? = withContext(Dispatchers.IO) {
        val argument = buildJsonObject { put("path", path) }
        client.newCall(
            request("$contentApi/files/download", accessToken())
                .header("Dropbox-API-Arg", argument.toString())
                .post(ByteArray(0).toRequestBody()).build(),
        ).await().use { response ->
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
            put(
                "mode",
                if (previous == null) {
                    buildJsonObject { put(".tag", "add") }
                } else {
                    buildJsonObject {
                        put(".tag", "update")
                        put("update", previous.tag ?: throw SyncConflictException())
                    }
                },
            )
        }
        val token = accessToken()
        if (bytes.size <= chunkBytes) {
            client.newCall(
                request("$contentApi/files/upload", token)
                    .header("Dropbox-API-Arg", commit.toString())
                    .post(bytes.toRequestBody(BINARY)).build(),
            ).await().use { response ->
                if (response.code == 409 && response.dropboxError().startsWith("path/conflict/")) throw SyncConflictException()
                response.requireOk("Dropbox upload")
            }
        } else {
            uploadChunked(token, bytes, commit)
        }
    }

    private suspend fun uploadChunked(token: String, bytes: ByteArray, commit: JsonObject) {
        require(chunkBytes > 0) { "Invalid Dropbox chunk size" }
        val startArg = buildJsonObject { put("close", false) }.toString()
        val sessionId = client.newCall(
            request("$contentApi/files/upload_session/start", token)
                .header("Dropbox-API-Arg", startArg)
                .post(ByteArray(0).toRequestBody(BINARY)).build(),
        ).await().use { response ->
            response.requireOk("Dropbox upload session")
            objectOf(readSyncBytes(response.body.byteStream(), 64 * 1024).decodeToString()).string("session_id")
                ?: throw IOException("Dropbox did not return an upload session id")
        }

        var offset = 0
        while (offset + chunkBytes < bytes.size) {
            val appendArg = buildJsonObject {
                put("cursor", buildJsonObject { put("session_id", sessionId); put("offset", offset.toLong()) })
                put("close", false)
            }.toString()
            client.newCall(
                request("$contentApi/files/upload_session/append_v2", token)
                    .header("Dropbox-API-Arg", appendArg)
                    .post(bytes.toRequestBody(BINARY, offset, chunkBytes)).build(),
            ).await().use { response ->
                response.requireOk("Dropbox upload chunk")
            }
            offset += chunkBytes
        }

        val finishArg = buildJsonObject {
            put("cursor", buildJsonObject { put("session_id", sessionId); put("offset", offset.toLong()) })
            put("commit", commit)
        }.toString()
        client.newCall(
            request("$contentApi/files/upload_session/finish", token)
                .header("Dropbox-API-Arg", finishArg)
                .post(bytes.toRequestBody(BINARY, offset, bytes.size - offset)).build(),
        ).await().use { response ->
            if (response.code == 409 && response.dropboxError().startsWith("path/conflict/")) throw SyncConflictException()
            response.requireOk("Dropbox upload finish")
        }
    }

    override suspend fun check() = withContext(Dispatchers.IO) {
        val list = buildJsonObject { put("path", ""); put("limit", 1) }
        client.newCall(
            request("$api/files/list_folder", accessToken()).post(list.toString().toRequestBody(JSON_TYPE)).build(),
        ).await().use { it.requireOk("Dropbox App Folder") }
    }

    private fun Response.dropboxError(): String =
        runCatching { objectOf(peekBody(16_384).string()).string("error_summary").orEmpty() }.getOrDefault("")

    private companion object {
        const val DEFAULT_CHUNK_BYTES = 4 * 1024 * 1024
    }
}

/** Microsoft Graph's App Folder. Large updates use an upload session with aligned 320 KiB ranges. */
class OneDriveSyncBackend(
    client: OkHttpClient,
    private val accessToken: suspend () -> String,
    accountId: String,
    private val graph: String = "https://graph.microsoft.com/v1.0",
    private val simpleLimit: Int = SIMPLE_LIMIT,
    private val chunkBytes: Int = CHUNK_BYTES,
    private val allowLocalhostTransfer: Boolean = false,
) : SyncBackend {
    override val id = "onedrive-app-folder:$accountId"
    private val client = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    private val isolatedClient = this.client.newBuilder().cookieJar(CookieJar.NO_COOKIES).build()
    private val folder = "$graph/me/drive/special/approot"
    private val item = "$folder:/${SyncManager.FILE_NAME}"

    override suspend fun read(): SyncFile? = withContext(Dispatchers.IO) {
        val token = accessToken()
        val info = client.newCall(request(item, token).get().build()).await().use { response ->
            if (response.code == 404) return@withContext null
            response.requireOk("OneDrive metadata")
            objectOf(readSyncBytes(response.body.byteStream(), 64 * 1024).decodeToString())
        }
        val tag = info.string("eTag") ?: throw IOException("OneDrive did not return a version")
        val download = trustedCapability(info.string("@microsoft.graph.downloadUrl"))
        isolatedClient.newCall(Request.Builder().url(download).get().build()).await().use { response ->
            response.requireOk("OneDrive download")
            SyncFile(readSyncBytes(response.body.byteStream(), MAX_SYNC_FILE_BYTES), tag)
        }
    }

    override suspend fun write(bytes: ByteArray, previous: SyncFile?) = withContext(Dispatchers.IO) {
        checkSize(bytes)
        val token = accessToken()
        // A create requests conflict detection explicitly instead of the Graph default (replace).
        if (bytes.size <= simpleLimit && previous != null) {
            client.newCall(
                request("$item:/content", token)
                    .header("If-Match", previous.tag ?: throw SyncConflictException())
                    .put(bytes.toRequestBody(BINARY)).build(),
            ).await().use { it.requireOk("OneDrive upload") }
        } else {
            uploadSession(token, bytes, previous)
        }
    }

    private suspend fun uploadSession(token: String, bytes: ByteArray, previous: SyncFile?) {
        require(bytes.isNotEmpty()) { "Cannot upload an empty sync document" }
        val body = buildJsonObject {
            put("item", buildJsonObject { put("@microsoft.graph.conflictBehavior", if (previous == null) "fail" else "replace") })
        }
        val create = request("$item:/createUploadSession", token).apply {
            if (previous != null) header("If-Match", previous.tag ?: throw SyncConflictException())
        }.post(body.toString().toRequestBody(JSON_TYPE)).build()
        val uploadUrl = client.newCall(create).await().use { response ->
            response.requireOk("OneDrive upload session")
            trustedCapability(objectOf(readSyncBytes(response.body.byteStream(), 64 * 1024).decodeToString()).string("uploadUrl"))
        }
        for (start in bytes.indices step chunkBytes) {
            val end = minOf(start + chunkBytes, bytes.size)
            val push = Request.Builder().url(uploadUrl)
                .header("Content-Range", "bytes $start-${end - 1}/${bytes.size}")
                .put(bytes.toRequestBody(BINARY, start, end - start)).build()
            isolatedClient.newCall(push).await().use { response ->
                response.requireOk("OneDrive upload chunk")
                if ((end == bytes.size) == (response.code == 202)) throw IOException("OneDrive returned an unexpected upload state")
            }
        }
    }

    override suspend fun check() = withContext(Dispatchers.IO) {
        client.newCall(request(folder, accessToken()).get().build()).await().use { it.requireOk("OneDrive App Folder") }
    }

    private fun trustedCapability(value: String?) = value?.toHttpUrlOrNull()?.takeIf { url ->
        val localAllowed = allowLocalhostTransfer && (url.host == "localhost" || url.host == "127.0.0.1")
        val trustedHost = listOf("1drv.com", "onedrive.com", "sharepoint.com").any {
            url.host == it || url.host.endsWith(".$it")
        }
        url.username.isEmpty() && url.password.isEmpty() && (localAllowed || (url.isHttps && trustedHost))
    } ?: throw IOException("OneDrive returned an invalid transfer address")

    private companion object {
        const val SIMPLE_LIMIT = 4 * 1024 * 1024
        const val CHUNK_BYTES = 10 * 320 * 1024
    }
}

/**
 * Google Drive hidden `appDataFolder` via pure REST API v3 (no Google Play Services required).
 * Uses Drive's file `version` for optimistic concurrency detection before writes, and switches
 * to a resumable upload session when the payload exceeds [simpleLimit].
 */
class GoogleDriveSyncBackend(
    rawClient: OkHttpClient,
    private val accessToken: suspend () -> String,
    accountId: String,
    private val api: String = "https://www.googleapis.com/drive/v3",
    private val uploadApi: String = "https://www.googleapis.com/upload/drive/v3",
    private val simpleLimit: Int = SIMPLE_LIMIT,
    private val chunkBytes: Int = CHUNK_BYTES,
    private val allowLocalhostTransfer: Boolean = false,
) : SyncBackend {
    override val id = "gdrive-app-folder:$accountId"
    private val client: OkHttpClient = rawClient.newBuilder()
        .cookieJar(CookieJar.NO_COOKIES)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private data class DriveFileMeta(val fileId: String, val version: String) {
        val tag: String get() = "$fileId|$version"
    }

    private suspend fun findFile(token: String): DriveFileMeta? {
        val url = "$api/files".toHttpUrl().newBuilder()
            .addQueryParameter("spaces", "appDataFolder")
            .addQueryParameter("q", "name='${SyncManager.FILE_NAME}' and trashed=false")
            .addQueryParameter("fields", "files(id,version)")
            .addQueryParameter("pageSize", "2")
            .build()
        client.newCall(request(url.toString(), token).get().build()).await().use { response ->
            response.requireOk("Google Drive list")
            val body = objectOf(readSyncBytes(response.body.byteStream(), 64 * 1024).decodeToString())
            val files = body["files"]?.jsonArray ?: JsonArray(emptyList())
            if (files.isEmpty()) return null
            if (files.size > 1) throw IOException("More than one ${SyncManager.FILE_NAME} exists in Google Drive App Folder")
            val first = files[0].jsonObject
            val fileId = first.string("id")?.takeIf(String::isNotBlank)
                ?: throw IOException("Google Drive did not return a file id")
            val version = first.string("version")?.takeIf(String::isNotBlank)
                ?: throw IOException("Google Drive did not return a file version")
            return DriveFileMeta(fileId, version)
        }
    }

    override suspend fun read(): SyncFile? = withContext(Dispatchers.IO) {
        val token = accessToken()
        val meta = findFile(token) ?: return@withContext null
        val url = "$api/files/${meta.fileId}".toHttpUrl().newBuilder()
            .addQueryParameter("alt", "media")
            .build()
        client.newCall(request(url.toString(), token).get().build()).await().use { response ->
            if (response.code == 404) return@withContext null
            response.requireOk("Google Drive download")
            SyncFile(readSyncBytes(response.body.byteStream(), MAX_SYNC_FILE_BYTES), meta.tag)
        }
    }

    override suspend fun write(bytes: ByteArray, previous: SyncFile?) = withContext(Dispatchers.IO) {
        checkSize(bytes)
        val token = accessToken()
        val current = findFile(token)
        if (previous == null) {
            if (current != null) throw SyncConflictException()
            if (bytes.size <= simpleLimit) {
                createMultipart(token, bytes)
            } else {
                uploadResumable(token, fileId = null, bytes = bytes)
            }
        } else {
            val expectedTag = previous.tag ?: throw SyncConflictException()
            if (current == null || current.tag != expectedTag) throw SyncConflictException()
            if (bytes.size <= simpleLimit) {
                updateSimple(token, current.fileId, bytes)
            } else {
                uploadResumable(token, fileId = current.fileId, bytes = bytes)
            }
        }
    }

    private suspend fun createMultipart(token: String, bytes: ByteArray) {
        val boundary = "yomu_${UUID.randomUUID().toString().replace("-", "")}"
        val metadata = buildJsonObject {
            put("name", SyncManager.FILE_NAME)
            put("parents", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("appDataFolder")) })
        }.toString()
        val payload = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray())
            write(metadata.toByteArray())
            write("\r\n--$boundary\r\nContent-Type: application/json\r\n\r\n".toByteArray())
            write(bytes)
            write("\r\n--$boundary--".toByteArray())
        }.toByteArray()
        val url = "$uploadApi/files".toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("fields", "id,version")
            .build()
        val mediaType = "multipart/related; boundary=$boundary".toMediaType()
        client.newCall(request(url.toString(), token).post(payload.toRequestBody(mediaType)).build()).await().use { response ->
            response.requireOk("Google Drive create")
        }
    }

    private suspend fun updateSimple(token: String, fileId: String, bytes: ByteArray) {
        val url = "$uploadApi/files/$fileId".toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "media")
            .addQueryParameter("fields", "id,version")
            .build()
        client.newCall(request(url.toString(), token).patch(bytes.toRequestBody(JSON_TYPE)).build()).await().use { response ->
            response.requireOk("Google Drive upload")
        }
    }

    private suspend fun uploadResumable(token: String, fileId: String?, bytes: ByteArray) {
        require(bytes.isNotEmpty()) { "Cannot upload an empty sync document" }
        require(chunkBytes > 0) { "Invalid Google Drive chunk size" }
        val initUrl = (if (fileId == null) "$uploadApi/files" else "$uploadApi/files/$fileId").toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "resumable")
            .addQueryParameter("fields", "id,version")
            .build()
        val initBuilder = request(initUrl.toString(), token)
            .header("X-Upload-Content-Type", "application/json")
            .header("X-Upload-Content-Length", bytes.size.toString())
        val initReq = if (fileId == null) {
            val metadata = buildJsonObject {
                put("name", SyncManager.FILE_NAME)
                put("parents", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("appDataFolder")) })
            }.toString()
            initBuilder.post(metadata.toRequestBody(JSON_TYPE)).build()
        } else {
            initBuilder.patch("{}".toRequestBody(JSON_TYPE)).build()
        }
        val sessionUrl = client.newCall(initReq).await().use { response ->
            response.requireOk("Google Drive upload session")
            trustedUploadLocation(response.header("Location"))
        }
        for (start in bytes.indices step chunkBytes) {
            val end = minOf(start + chunkBytes, bytes.size)
            val isFinal = end == bytes.size
            val chunkReq = Request.Builder().url(sessionUrl)
                .header("Content-Range", "bytes $start-${end - 1}/${bytes.size}")
                .put(bytes.toRequestBody(JSON_TYPE, start, end - start))
                .build()
            client.newCall(chunkReq).await().use { response ->
                if (!isFinal && response.code == 308) return@use
                response.requireOk("Google Drive upload chunk")
                if (!isFinal) throw IOException("Google Drive returned an unexpected resumable upload state (HTTP ${response.code})")
            }
        }
    }

    override suspend fun check() = withContext(Dispatchers.IO) {
        val url = "$api/files".toHttpUrl().newBuilder()
            .addQueryParameter("spaces", "appDataFolder")
            .addQueryParameter("pageSize", "1")
            .addQueryParameter("fields", "files(id)")
            .build()
        client.newCall(request(url.toString(), accessToken()).get().build()).await().use {
            it.requireOk("Google Drive App Folder")
        }
    }

    private fun trustedUploadLocation(value: String?) = value?.toHttpUrlOrNull()?.takeIf { url ->
        val localAllowed = allowLocalhostTransfer && (url.host == "localhost" || url.host == "127.0.0.1")
        val trustedHost = url.host == "googleapis.com" || url.host.endsWith(".googleapis.com")
        url.username.isEmpty() && url.password.isEmpty() && (localAllowed || (url.isHttps && trustedHost))
    } ?: throw IOException("Google Drive returned an invalid upload address")

    private companion object {
        const val SIMPLE_LIMIT = 4 * 1024 * 1024
        const val CHUNK_BYTES = 4 * 1024 * 1024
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
