package app.yomu.source

import okhttp3.ResponseBody
import java.io.IOException

/** Cap decoded HTTP payloads even when chunked or transparently decompressed.
 * Delegate text decoding to OkHttp so BOM and Content-Type charset handling stay intact.
 */
fun ResponseBody.boundedText(maxBytes: Long = 16L * 1024 * 1024): String = use { body ->
    require(maxBytes in 1L..Int.MAX_VALUE.toLong())
    if (body.contentLength() > maxBytes || body.source().request(maxBytes + 1)) {
        throw IOException("Response exceeds $maxBytes bytes")
    }
    body.string()
}
