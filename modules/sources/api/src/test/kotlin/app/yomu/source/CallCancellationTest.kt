package app.yomu.source

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import java.io.IOException
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CallCancellationTest {
    @Test
    fun boundedTextAcceptsExactLimitAndRejectsOversizedStreams() {
        val exact = Buffer().writeUtf8("test").asResponseBody(contentLength = -1L)
        org.junit.jupiter.api.Assertions.assertEquals("test", exact.boundedText(4))
        for (length in listOf(-1L, 5L, 2L)) {
            val body = Buffer().writeUtf8("tests").asResponseBody(contentLength = length)
            org.junit.jupiter.api.Assertions.assertThrows(IOException::class.java) { body.boundedText(4) }
        }
    }

    @Test
    fun responseArrivingAfterCancellationIsClosed() = runBlocking {
        val request = Request.Builder().url("https://example.org/").build()
        lateinit var callback: Callback
        val call = object : Call by OkHttpClient().newCall(request) {
            override fun enqueue(responseCallback: Callback) { callback = responseCallback }
        }
        var closed = false
        val body = object : ForwardingSource(Buffer()) {
            override fun close() { closed = true }
        }.buffer().asResponseBody()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { call.await().close() }
        job.cancel()
        callback.onResponse(call, Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body).build())
        job.join()
        assertTrue(call.isCanceled())
        assertTrue(closed)
    }
}
