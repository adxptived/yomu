package app.yomu.core.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class AppErrorTest {
    @Test
    fun `extension JSON errors wrapped by the runtime are bad data`() {
        val wrapped = RuntimeException("kotlinx.serialization.json.JsonDecodingException: Unexpected JSON token at offset 2")
        assertTrue(AppError.from(wrapped) is AppError.BadData)
        assertTrue(AppError.from(IOException("Source failed", wrapped)) is AppError.BadData)
        assertTrue(AppError.from(IOException("Login required")) is AppError.Unknown)
    }

    @Test
    fun `http status in a message becomes an http error`() {
        val yomu = AppError.from(IOException("HTTP 404 for https://example.org/index.min.json"))
        assertTrue(yomu is AppError.Http)
        assertEquals(404, (yomu as AppError.Http).code)

        // Mihon/Tachiyomi extensions throw HttpException("HTTP error 403") for Cloudflare and blocked pages.
        val ext = AppError.from(IllegalStateException("HTTP error 403"))
        assertEquals(403, (ext as AppError.Http).code)
    }

    @Test
    fun `network failures are classified`() {
        assertTrue(AppError.from(SocketTimeoutException("timeout")) is AppError.Timeout)
        assertTrue(AppError.from(UnknownHostException("example.org")) is AppError.NoNetwork)
        assertTrue(AppError.from(IllegalStateException("HTTP/2 stream reset")) is AppError.Unknown)
    }

    @Test
    fun `technical details name the root cause`() {
        val e = AppError.from(RuntimeException("wrapper", NoSuchFieldException("headers\$delegate")))
        assertEquals("NoSuchFieldException: headers\$delegate", e.technicalDetails)
    }

    @Test
    fun `code built for another app version is an outdated source`() {
        assertTrue(AppError.from(NoSuchMethodError("okhttp3.Headers.get")) is AppError.Incompatible)
        assertTrue(AppError.from(ExceptionInInitializerError("static init")) is AppError.Incompatible)
        // Wrapped by a network interceptor or a source adapter.
        val wrapped = AppError.from(IOException(NoClassDefFoundError("eu/kanade/tachiyomi/Foo")))
        assertTrue(wrapped is AppError.Incompatible)
        assertEquals("NoClassDefFoundError: eu/kanade/tachiyomi/Foo", wrapped.technicalDetails)
        // Ordinary failures stay what they were.
        assertTrue(AppError.from(IOException("connection reset")) is AppError.Unknown)
    }

    @Test
    fun `a full storage is recognised even when wrapped`() {
        assertTrue(AppError.from(IOException("write failed: ENOSPC (No space left on device)")) is AppError.NoSpace)
        assertTrue(AppError.from(IllegalStateException("Page 2 failed", IOException("No space left on device"))) is AppError.NoSpace)
    }

    @Test
    fun `online dns, connection refused and ssl failures get specific diagnostic types`() {
        val prevOnline = AppError.isOnlineProvider
        try {
            AppError.isOnlineProvider = { true }
            val dns = AppError.from(UnknownHostException("Unable to resolve host \"api.mangadex.org\": No address associated with hostname"))
            assertTrue(dns is AppError.DnsFailure)
            assertEquals("api.mangadex.org", (dns as AppError.DnsFailure).host)

            val refused = AppError.from(java.net.ConnectException("Failed to connect to ranobelib.me/1.2.3.4:443"))
            assertTrue(refused is AppError.ConnectionBlocked)

            val ssl = AppError.from(javax.net.ssl.SSLHandshakeException("Chain validation failed for https://example.org/ch"))
            assertTrue(ssl is AppError.SslError)
            assertEquals("example.org", (ssl as AppError.SslError).host)

            val sslJavaClass = AppError.from(javax.net.ssl.SSLHandshakeException("java.security.cert.CertPathValidatorException: Trust anchor not found"))
            assertTrue(sslJavaClass is AppError.SslError)
            assertEquals(null, (sslJavaClass as AppError.SslError).host)
        } finally {
            AppError.isOnlineProvider = prevOnline
        }
    }

    @Test
    fun `diagnostic exception preserves source context without hiding underlying error`() {
        val ctx = ErrorDiagnosticContext(
            sourceName = "RanobeLib",
            stage = "pages",
            url = "https://api.lib.social/api/manga/1/chapters",
            durationMs = 1_450L,
        )
        val wrapped = DiagnosticException(ctx, IOException("HTTP 503 for https://api.lib.social/api/manga/1/chapters"))
        val mapped = AppError.from(wrapped)
        assertTrue(mapped is AppError.Http)
        assertEquals(503, (mapped as AppError.Http).code)
        assertEquals("RanobeLib", mapped.diagnostic?.sourceName)
        assertEquals("pages", mapped.diagnostic?.stage)
        assertEquals("api.lib.social", mapped.diagnostic?.effectiveHost)
        assertEquals(1_450L, mapped.diagnostic?.durationMs)
    }
}
