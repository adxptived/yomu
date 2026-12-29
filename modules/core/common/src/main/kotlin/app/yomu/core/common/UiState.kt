package app.yomu.core.common

/** Four canonical states every screen renders: loading, data, empty and error. */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Data<T>(val value: T) : UiState<T>
    data object Empty : UiState<Nothing>
    data class Error(val error: AppError) : UiState<Nothing>
}

fun <T> List<T>.toUiState(): UiState<List<T>> = if (isEmpty()) UiState.Empty else UiState.Data(this)

/** Structured origin metadata attached to an [AppError] so the user sees what failed, where and why. */
data class ErrorDiagnosticContext(
    val sourceName: String? = null,
    val stage: String? = null,
    val url: String? = null,
    val host: String? = null,
    val httpCode: Int? = null,
    val durationMs: Long? = null,
    val extensionPkg: String? = null,
) {
    fun mergeWith(fallback: ErrorDiagnosticContext?): ErrorDiagnosticContext {
        if (fallback == null) return this
        return ErrorDiagnosticContext(
            sourceName = sourceName ?: fallback.sourceName,
            stage = stage ?: fallback.stage,
            url = url ?: fallback.url,
            host = host ?: fallback.host,
            httpCode = httpCode ?: fallback.httpCode,
            durationMs = durationMs ?: fallback.durationMs,
            extensionPkg = extensionPkg ?: fallback.extensionPkg,
        )
    }

    val effectiveHost: String?
        get() = host?.takeIf { it.isNotBlank() } ?: extractHost(url)
}

/** Wrapper exception that attaches [diagnostic] context without obscuring the underlying cause. */
class DiagnosticException(
    val diagnostic: ErrorDiagnosticContext,
    cause: Throwable,
) : Exception(cause.message, cause)

/** Errors that the UI knows how to describe with a localized message. */
sealed class AppError(message: String? = null, cause: Throwable? = null) : Exception(message, cause) {
    /** Optional diagnostic metadata attached by catalog/network/reader layers. */
    @Volatile
    var diagnostic: ErrorDiagnosticContext? = null

    fun withDiagnostic(ctx: ErrorDiagnosticContext): AppError {
        diagnostic = diagnostic?.mergeWith(ctx) ?: ctx
        return this
    }

    class NoNetwork(cause: Throwable? = null) : AppError("No network", cause)

    /** The device is online, but DNS could not resolve [host] (ISP block, DoH failure, or dead domain). */
    class DnsFailure(val host: String? = null, cause: Throwable? = null) :
        AppError(if (host.isNullOrBlank()) "DNS resolution failed" else "DNS resolution failed for $host", cause)

    /** The device is online, but TCP connection to [host] was refused or reset (DPI block or server down). */
    class ConnectionBlocked(val host: String? = null, cause: Throwable? = null) :
        AppError(if (host.isNullOrBlank()) "Connection refused or reset" else "Connection refused by $host", cause)

    /** TLS/SSL handshake or certificate verification failed (MITM/DPI interception, expired cert, wrong clock). */
    class SslError(val host: String? = null, cause: Throwable? = null) :
        AppError(if (host.isNullOrBlank()) "SSL/TLS handshake failed" else "SSL/TLS error for $host", cause)

    class Http(
        val code: Int,
        message: String? = null,
        val url: String? = null,
        val retryAfterSec: Int? = null,
    ) : AppError(message ?: "HTTP $code")

    class NeedsWebView(val url: String) : AppError("Verification required: $url")
    class CorruptedFile(message: String? = null, cause: Throwable? = null) : AppError(message, cause)

    /** A backup file was replaced after its preview, so the restore would apply a different archive than shown. */
    class BackupChanged : AppError("The backup changed after the preview")

    /**
     * A file inside an archive, or the archive itself, exceeds what one import may unpack. The limit is counted from
     * the bytes actually read, not from a size an archive header or a provider declares.
     */
    class ImportTooLarge(val kind: Kind, val limit: Long) : AppError("Import limit: ${kind.name} $limit") {
        enum class Kind { BYTES, ENTRIES }
    }
    class UnsupportedFormat(val format: String) : AppError("Unsupported format: $format")
    class NoPermission(message: String? = null) : AppError(message)

    /**
     * A secret (a translation key, sync credentials, the app-lock PIN hash) could not be written or read with the
     * Android Keystore. The message names the state only: a secret value never reaches an error, a log or a snapshot.
     */
    class SecretStorage(val reason: Reason, cause: Throwable? = null) : AppError("Secret storage: ${reason.name}", cause) {
        enum class Reason { KEY_UNAVAILABLE, KEY_LOST }
    }

    /** A chapter whose offline copy needs to be downloaded again. */
    class OfflineChapter(val chapterId: Long, val entryId: Long, val missing: Boolean) :
        AppError(if (missing) "Offline chapter file is missing" else "Offline chapter file is damaged")

    /** The document no longer exists at its stored location (deleted, moved, or storage unmounted). */
    class FileMissing(val path: String? = null) : AppError("File not found: $path")
    class NoSpace : AppError("No space left")
    class NotConfigured(val what: String) : AppError("Not configured: $what")

    /** The site answered, but with data the source could not parse (the site changed or the source is outdated). */
    class BadData(cause: Throwable) : AppError(cause.message, cause)

    /** The site did not answer in time. */
    class Timeout(cause: Throwable) : AppError(cause.message, cause)

    /** The code of a source does not fit this app version (an outdated or broken extension: missing classes or methods). */
    class Incompatible(cause: Throwable) : AppError(cause.message, cause)

    /** A link could not become an audiobook; [reason] says why (each has its own explanation). */
    class AudioLink(val reason: Reason, cause: Throwable? = null) : AppError(reason.name, cause) {
        enum class Reason { NO_LINK, NOTEBOOKLM, YOUTUBE_BLOCKED, UNSUPPORTED }
    }

    class Unknown(cause: Throwable) : AppError(cause.message, cause)

    /** Technical description for the "Details" section of error screens (class and message of the root cause). */
    val technicalDetails: String?
        get() {
            val root = generateSequence(cause ?: this) { it.cause }.take(8).last()
            val text = listOfNotNull(root.javaClass.simpleName.ifBlank { null }, root.message?.takeIf { it.isNotBlank() }).joinToString(": ")
            return text.ifBlank { null }
        }

    companion object {
        /** Hook for exception types that core:common cannot see (e.g. source-api exceptions); set by the app. */
        @Volatile
        var mapper: ((Throwable) -> AppError?)? = null

        /** Hook reporting whether the device currently has an active internet connection; wired by YomuApp. */
        @Volatile
        var isOnlineProvider: () -> Boolean = { false }

        /** Hook returning a concise human-readable network/DoH/DataSaver status for error diagnostics; wired by YomuApp. */
        @Volatile
        var networkSummaryProvider: (() -> String)? = null

        fun from(t: Throwable): AppError {
            var collectedCtx: ErrorDiagnosticContext? = null
            var unwrapped: Throwable = t
            var hops = 0
            while (unwrapped is DiagnosticException && hops < 6) {
                collectedCtx = collectedCtx?.mergeWith(unwrapped.diagnostic) ?: unwrapped.diagnostic
                unwrapped = unwrapped.cause ?: break
                hops++
            }
            // Also inspect deeper causes in case a wrapper (e.g. SourceException) wrapped a DiagnosticException.
            if (collectedCtx == null) {
                generateSequence(unwrapped) { it.cause }.take(6)
                    .firstOrNull { it is DiagnosticException }
                    ?.let { collectedCtx = (it as DiagnosticException).diagnostic }
            }
            val mapped = when (unwrapped) {
                is AppError -> unwrapped
                else -> mapper?.invoke(unwrapped) ?: fallback(unwrapped)
            }
            if (collectedCtx != null) mapped.withDiagnostic(collectedCtx)
            enrichImplicitDiagnostic(mapped)
            return mapped
        }

        private fun enrichImplicitDiagnostic(error: AppError) {
            when (error) {
                is Http -> {
                    val u = error.url ?: extractUrl(error.message)
                    val h = extractHost(u)
                    if (u != null || h != null) {
                        error.withDiagnostic(ErrorDiagnosticContext(url = u, host = h, httpCode = error.code))
                    } else if (error.diagnostic?.httpCode == null) {
                        error.withDiagnostic(ErrorDiagnosticContext(httpCode = error.code))
                    }
                }
                is NeedsWebView -> {
                    error.withDiagnostic(ErrorDiagnosticContext(url = error.url, host = extractHost(error.url)))
                }
                is DnsFailure -> {
                    error.host?.let { error.withDiagnostic(ErrorDiagnosticContext(host = it)) }
                }
                is ConnectionBlocked -> {
                    error.host?.let { error.withDiagnostic(ErrorDiagnosticContext(host = it)) }
                }
                is SslError -> {
                    error.host?.let { error.withDiagnostic(ErrorDiagnosticContext(host = it)) }
                }
                else -> Unit
            }
        }

        /** "HTTP 404 for …" (Yomu), "HTTP error 403" (Mihon/Tachiyomi extensions' HttpException). */
        private val HTTP_MESSAGE = Regex("""^HTTP(?: error)? (\d{3})\b""", RegexOption.IGNORE_CASE)

        private fun fallback(t: Throwable): AppError {
            // Wrapped by network interceptors or source adapters (IOException(NoSuchMethodError), …).
            generateSequence(t) { it.cause }.take(8).firstOrNull { it is LinkageError }?.let { return Incompatible(it) }
            if (generateSequence(t) { it.cause }.take(8).any { it.isBadData() }) return BadData(t)
            val code = t.message?.let { HTTP_MESSAGE.find(it.trim()) }?.groupValues?.get(1)?.toIntOrNull()
            if (code != null && code >= 400) return Http(code, t.message, url = extractUrl(t.message))
            if (generateSequence(t) { it.cause }.take(8).any(::isNoSpace)) return NoSpace()
            generateSequence(t) { it.cause }.take(6).firstOrNull { it is javax.net.ssl.SSLException || it is java.security.cert.CertPathValidatorException }?.let {
                return SslError(extractHostFromThrowable(t), it)
            }
            return fallbackByType(t)
        }

        private fun fallbackByType(t: Throwable): AppError {
            val online = runCatching { isOnlineProvider() }.getOrDefault(false)
            return when (t) {
                is java.net.SocketTimeoutException -> Timeout(t)
                is java.net.UnknownHostException -> if (online) DnsFailure(extractHostFromThrowable(t), t) else NoNetwork(t)
                is java.net.ConnectException -> if (online) ConnectionBlocked(extractHostFromThrowable(t), t) else NoNetwork(t)
                is javax.net.ssl.SSLException -> SslError(extractHostFromThrowable(t), t)
                is java.util.zip.ZipException -> CorruptedFile(t.message, t)
                is SecurityException -> NoPermission(t.message)
                is java.io.FileNotFoundException -> FileMissing(t.message)
                is java.nio.file.NoSuchFileException -> FileMissing(t.file)
                is java.io.IOException -> Unknown(t)
                else -> Unknown(t)
            }
        }
    }
}

inline fun <T> runCatchingApp(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(AppError.from(e))
}

private val URL_REGEX = Regex("""https?://[^\s"'<>)]+""", RegexOption.IGNORE_CASE)
private val DNS_HOST_REGEX = Regex("""(?:Unable to resolve host|host)\s+"?([a-zA-Z0-9.-]+\.[a-zA-Z]{2,})"?""", RegexOption.IGNORE_CASE)
private val BARE_HOST_REGEX = Regex("""^[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}$""")

private fun extractUrl(message: String?): String? =
    message?.let { URL_REGEX.find(it)?.value?.trimEnd('.', ',', ';', ')') }

internal fun extractHost(url: String?): String? {
    val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val afterScheme = if ("://" in raw) raw.substringAfter("://") else raw
    val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':').trim().lowercase()
    return host.takeIf { it.isNotEmpty() && '.' in it }
}

private fun extractHostFromThrowable(t: Throwable): String? {
    for (cur in generateSequence(t) { it.cause }.take(6)) {
        val msg = cur.message?.trim() ?: continue
        extractUrl(msg)?.let { extractHost(it) }?.let { return it }
        DNS_HOST_REGEX.find(msg)?.groupValues?.getOrNull(1)?.lowercase()?.let { return it }
        val token = msg.substringBefore(':').trim().trim('"')
        if (BARE_HOST_REGEX.matches(token) && !looksLikeJavaClass(token)) return token.lowercase()
    }
    return null
}

private fun looksLikeJavaClass(token: String): Boolean {
    val lower = token.lowercase()
    if (lower.endsWith("exception") || lower.endsWith("error") || lower.endsWith("throwable")) return true
    if (lower.startsWith("java.") || lower.startsWith("javax.") || lower.startsWith("android.") ||
        lower.startsWith("androidx.") || lower.startsWith("kotlin.") || lower.startsWith("kotlinx.") ||
        lower.startsWith("okhttp3.") || lower.startsWith("okio.") || lower.startsWith("com.android.")
    ) return true
    // Java class names have a capitalized final segment (e.g., FooBar), real hostnames do not.
    val lastSeg = token.substringAfterLast('.')
    return lastSeg.firstOrNull()?.isUpperCase() == true
}

/** A write failed because the storage is full: file systems report ENOSPC, SQLite a "disk is full" error. */
private fun isNoSpace(t: Throwable): Boolean {
    val m = t.message.orEmpty()
    return "ENOSPC" in m || "No space left on device" in m || t.isA("android.database.sqlite.SQLiteFullException")
}

/** Whether this throwable is an instance of the class [name], checked by name (the library may not be on the classpath). */
private fun Throwable.isA(name: String): Boolean =
    generateSequence<Class<*>>(javaClass) { it.superclass }.any { it.name == name }

// Some extension runtimes keep only the decoder class name in the wrapper message.
private fun Throwable.isBadData(): Boolean =
    isA("kotlinx.serialization.SerializationException") || isA("org.json.JSONException") ||
        isA("com.google.gson.JsonParseException") || message?.contains("JsonDecodingException:") == true ||
        message?.startsWith("Unexpected JSON token") == true
