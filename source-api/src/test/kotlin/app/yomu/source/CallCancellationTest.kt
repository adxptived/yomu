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
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CallCancellationTest {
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
