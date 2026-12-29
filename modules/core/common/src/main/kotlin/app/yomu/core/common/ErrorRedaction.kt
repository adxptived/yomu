package app.yomu.core.common

/**
 * Removes secrets from anything written to the local error journal.
 *
 * A crash report may contain a request, a stack trace with a URL, a source's answer or a form body. Credentials do not
 * belong in a file that a user may later share, so the same masking is applied to messages and traces before they are
 * written — not only on export.
 *
 * Over-redaction is deliberate: a value after `token=` is replaced even when it happened to be harmless.
 */
object ErrorRedaction {
    private val header = Regex("(?i)\\b(authorization|proxy-authorization|cookie|set-cookie)\\s*:\\s*[^\\r\\n]+")
    private val scheme = Regex("(?i)\\b(bearer|basic)\\s+[A-Za-z0-9+/=_.~-]{8,}")
    // A WebDAV or OPDS address may carry a user name and a password before the host.
    private val urlUserInfo = Regex("(?i)\\b([a-z][a-z0-9+.-]*://)[^/\\s@?#]+@")
    private val urlParam = Regex(
        "(?i)([?&;])((?:access_token|refresh_token|id_token|token|api_key|apikey|api-key|key|password|passwd|secret|client_secret|sig|signature|auth|session|sessionid|code)=)[^&#\\s\"']+",
    )
    private val formField = Regex(
        "(?i)\\b(access_token|refresh_token|id_token|token|api_key|apikey|api-key|password|passwd|secret|client_secret|session|sessionid)=([^&\\s\"']+)",
    )
    // Response bodies are logged too; only the whole key is masked, so "cacheKey" or "countryCode" stay readable.
    private val jsonField = Regex(
        "(?i)\"(access_token|refresh_token|id_token|token|password|passwd|secret|client_secret|api_key|apikey|auth|session|sessionid)\"\\s*:\\s*\"[^\"]*\"",
    )
    // Local file paths and content URIs may contain book titles or personal folder names (§4.6).
    private val localPath = Regex(
        "(?i)(?:file:///|content://|/storage/emulated/\\d+/|/sdcard/|/data/(?:user/\\d+|data)/)[^\\s\"'\\)\\]]+",
    )

    fun redact(text: String): String {
        if (text.isEmpty()) return text
        var out = header.replace(text) { "${it.groupValues[1]}: [redacted]" }
        out = scheme.replace(out) { "${it.groupValues[1]} [redacted]" }
        out = urlUserInfo.replace(out) { "${it.groupValues[1]}[redacted]@" }
        out = urlParam.replace(out) { "${it.groupValues[1]}${it.groupValues[2]}[redacted]" }
        out = jsonField.replace(out) { "\"${it.groupValues[1]}\":\"[redacted]\"" }
        out = formField.replace(out) { "${it.groupValues[1]}=[redacted]" }
        out = localPath.replace(out) { "[redacted-path]" }
        return out
    }

    /** Formats a shareable/copyable diagnostic report with optional removable device metadata (§4.6). */
    fun formatShareableReport(
        rawLog: String,
        includeDeviceModel: Boolean = true,
        includeAndroidVersion: Boolean = true,
    ): String {
        val redacted = redact(rawLog)
        if (includeDeviceModel && includeAndroidVersion) return redacted
        val lines = redacted.lines()
        if (lines.isEmpty()) return redacted
        val first = lines.first()
        val parts = first.split(" / ").toMutableList()
        if (parts.size >= 3) {
            if (!includeDeviceModel) parts[2] = "[device omitted]"
            if (!includeAndroidVersion) parts[1] = "[android omitted]"
        }
        return (listOf(parts.joinToString(" / ")) + lines.drop(1)).joinToString("\n")
    }
}
