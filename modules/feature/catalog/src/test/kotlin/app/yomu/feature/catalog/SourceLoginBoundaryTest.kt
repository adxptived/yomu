package app.yomu.feature.catalog

import app.yomu.data.source.SourceConnectionProbe
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.concurrent.TimeUnit

class SourceLoginBoundaryTest {
    private val probe = SourceConnectionProbe { OkHttpClient() }

    private suspend fun checkRequest(server: MockWebServer, form: SourceConnectionState, authenticated: Boolean) {
        server.enqueue(MockResponse().setResponseCode(401))
        val next = SourceConnectionFlow.startCheck(form)
        val url = next.checkedAddress
        val login = next.loginFor(url)
        probe.probe(url, login?.username, login?.password)
        val request = checkNotNull(server.takeRequest(2, TimeUnit.SECONDS))
        assertEquals(authenticated, request.getHeader("Authorization") != null)
    }

    @Test
    fun onlyExplicitOpdsLoginReachesTheSelectedServer() = runBlocking {
        MockWebServer().use { first ->
            MockWebServer().use { second ->
                val url = first.url("/opds").toString()
                val other = second.url("/feed").toString()
                val form = SourceConnectionFlow.chooseMethod(SourceConnectionFlow.initial, ConnectionMethod.OPDS)
                val original = SourceConnectionFlow.editAddress(form, url)
                fun signIn(state: SourceConnectionState) = SourceConnectionFlow.editAddress(
                    SourceConnectionFlow.setLogin(state, true), username = "reader", password = "fixture",
                )
                val signed = signIn(original)
                checkRequest(first, signed, true)
                checkRequest(second, SourceConnectionFlow.editAddress(signed, other), false)
                checkRequest(second, SourceConnectionFlow.editAddress(signed, other.replace("localhost", "127.0.0.1")), false)
                for (method in listOf(ConnectionMethod.RSS, ConnectionMethod.AUDIO_LINK)) {
                    val changed = SourceConnectionFlow.chooseMethod(SourceConnectionFlow.back(signed), method)
                    checkRequest(first, signIn(changed), false)
                    checkRequest(second, SourceConnectionFlow.editAddress(changed, other), false)
                }
                val returned = SourceConnectionFlow.editAddress(SourceConnectionFlow.editAddress(signed, other), url)
                checkRequest(first, returned, false)
                checkRequest(first, signIn(returned), true)
            }
        }
    }
}
