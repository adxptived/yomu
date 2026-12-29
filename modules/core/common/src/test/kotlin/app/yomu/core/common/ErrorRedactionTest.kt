package app.yomu.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Secrets never reach the local error journal, whatever a request or an answer put into a message. */
class ErrorRedactionTest {
    private fun redacted(text: String) = ErrorRedaction.redact(text)

    @Test
    fun `an authorization header is masked with its scheme`() {
        val text = "Request{Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.secret.payload}"
        val out = redacted(text)
        assertFalse(out.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertTrue(out.contains("Authorization: [redacted]"))
    }

    @Test
    fun `basic credentials are masked`() {
        val out = redacted("Authorization: Basic dXNlcjpwYXNzd29yZA==")
        assertFalse(out.contains("dXNlcjpwYXNzd29yZA"))
        assertTrue(out.contains("[redacted]"))
    }

    @Test
    fun `cookies are masked`() {
        val out = redacted("Cookie: session=abc123; token=xyz\nSet-Cookie: auth=zzz")
        assertFalse(out.contains("abc123") || out.contains("xyz") || out.contains("zzz"))
        assertTrue(out.contains("Cookie: [redacted]"))
        assertTrue(out.contains("Set-Cookie: [redacted]"))
    }

    @Test
    fun `query credentials are masked and the rest of the address stays`() {
        val out = redacted("GET https://example.org/opds?page=2&token=supersecret&api_key=k3y")
        assertFalse(out.contains("supersecret"))
        assertFalse(out.contains("k3y"))
        assertTrue(out.contains("page=2"))
        assertTrue(out.contains("token=[redacted]"))
        assertTrue(out.contains("api_key=[redacted]"))
    }

    @Test
    fun `form and JSON credentials are masked`() {
        val out = redacted("""{"username":"reader","password":"hunter2"} access_token=abc.def&refresh_token=zzz""")
        assertFalse(out.contains("hunter2"))
        assertFalse(out.contains("abc.def"))
        assertFalse(out.contains("zzz"))
        assertTrue(out.contains("\"password\":\"[redacted]\""))
        assertTrue(out.contains("access_token=[redacted]"))
    }

    @Test
    fun `a bearer token without a header is masked`() {
        val out = redacted("token was sent as bearer abcdef0123456789")
        assertFalse(out.contains("abcdef0123456789"))
        assertTrue(out.contains("bearer [redacted]"))
    }

    @Test
    fun `a user name and a password in an address are masked`() {
        val out = redacted("WebDAV: could not reach https://reader:hunter2@dav.example.org/yomu?page=2")
        assertFalse(out.contains("hunter2") || out.contains("reader:"))
        assertTrue(out.contains("https://[redacted]@dav.example.org/yomu"))
        assertTrue(out.contains("page=2"))
    }

    @Test
    fun `ordinary text is left alone`() {
        val text = "Update check of Solo Leveling failed: HTTP 503 after 2 attempts"
        assertEquals(text, redacted(text))
    }

    @Test
    fun `an empty message stays empty`() {
        assertEquals("", redacted(""))
    }

    @Test
    fun `local file paths and content uris are masked`() {
        val text = "Failed to open /storage/emulated/0/Books/SecretNovel.epub and content://com.android.externalstorage/tree/primary%3ABooks/doc"
        val out = redacted(text)
        assertFalse(out.contains("SecretNovel"))
        assertFalse(out.contains("externalstorage"))
        assertTrue(out.contains("[redacted-path]"))
    }

    @Test
    fun `nested exception causes and shareable report field removal work`() {
        val nested = IllegalStateException(
            "Load failed for file:///data/user/0/app.yomu.reader/files/books/MyPrivateBook.epub",
            RuntimeException("Cookie: session=topsecret999"),
        )
        val stack = buildString {
            appendLine("Yomu 3.0.7 / Android 16 (API 36) / Xiaomi Mi 9T Pro")
            appendLine(nested.message)
            appendLine(nested.cause?.message)
        }
        val stripped = ErrorRedaction.formatShareableReport(stack, includeDeviceModel = false, includeAndroidVersion = false)
        assertFalse(stripped.contains("MyPrivateBook"))
        assertFalse(stripped.contains("topsecret999"))
        assertFalse(stripped.contains("Mi 9T Pro"))
        assertFalse(stripped.contains("Android 16"))
        assertTrue(stripped.contains("[device omitted]"))
        assertTrue(stripped.contains("[android omitted]"))
    }
}
