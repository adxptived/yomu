package app.yomu.data.source.lnreader

import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.SItem
import app.yomu.source.Status
import app.yomu.source.WebViewRequiredException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LnV3EngineTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun filterMapperRoundTripsAllLnReaderV3FilterTypes() {
        val raw = json.parseToJsonElement(
            """
            {
              "sort": {
                "type": "Picker",
                "label": "Sort By",
                "value": "popular",
                "options": [
                  { "label": "Popular", "value": "popular" },
                  { "label": "Latest", "value": "latest" }
                ]
              },
              "completed": {
                "type": "Switch",
                "label": "Completed Only",
                "value": false
              },
              "genres": {
                "type": "XCheckbox",
                "label": "Genres",
                "value": { "include": ["fantasy"], "exclude": ["harem"] },
                "options": [
                  { "label": "Fantasy", "value": "fantasy" },
                  { "label": "Action", "value": "action" },
                  { "label": "Harem", "value": "harem" }
                ]
              },
              "tags": {
                "type": "Checkbox",
                "label": "Tags",
                "value": ["system"],
                "options": [
                  { "label": "System", "value": "system" },
                  { "label": "Isekai", "value": "isekai" }
                ]
              },
              "author": {
                "type": "Text",
                "label": "Author",
                "value": ""
              }
            }
            """.trimIndent(),
        ).jsonObject

        val specs = LnFilterMapper.parseSpecs(raw)
        assertEquals(5, specs.size)

        val filterList = LnFilterMapper.toFilterList(specs)
        val sort = filterList.list[0] as Filter.Select
        assertEquals(0, sort.state)
        sort.state = 1 // Latest

        val completed = filterList.list[1] as Filter.CheckBox
        assertFalse(completed.state)
        completed.state = true

        val genres = filterList.list[2] as Filter.Group
        val actionTri = genres.filters[1] as Filter.TriState
        actionTri.state = Filter.TriState.INCLUDE

        val author = filterList.list[4] as Filter.Text
        author.state = "SingShong"

        val out = LnFilterMapper.toLnFiltersJson(specs, filterList)
        assertEquals("latest", out["sort"]!!.jsonObject["value"]!!.jsonPrimitive.content)
        assertEquals("true", out["completed"]!!.jsonObject["value"]!!.jsonPrimitive.content)
        assertEquals("SingShong", out["author"]!!.jsonObject["value"]!!.jsonPrimitive.content)
        val included = out["genres"]!!.jsonObject["value"]!!.jsonObject["include"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("fantasy", "action"), included)
    }

    @Test
    fun runtimeHandlesLatestFiltersPaginatedChaptersAndIncrementalCache() = runBlocking {
        var pageCalls = 0
        var totalPages = 2
        val calls = mutableListOf<Pair<String, List<String>>>()
        val runtime = LnPluginRuntime(baseUrl = "https://novel.example") { fn, args ->
            calls += fn to args
            when (fn) {
                "__yomu_meta" -> """{"filters":{"order":{"type":"Picker","label":"Order","value":"pop","options":[{"label":"Pop","value":"pop"},{"label":"New","value":"new"}]}}}"""
                "popularNovels" -> """[{"path":"/n/1","name":"ORV","status":"Completed"}]"""
                "parseNovel" -> """{"name":"ORV","status":"Completed","artist":"Sleepy-C","totalPages":$totalPages,"chapters":[{"path":"/c/1","name":"Ch 1","releaseTime":"2026-01-10","chapterNumber":1}]}"""
                "parsePage" -> {
                    pageCalls++
                    val p = args[1].toInt()
                    """{"chapters":[{"path":"/c/$p","name":"Ch $p","releaseTime":"2026-01-1$p"}]}"""
                }
                else -> error("Unexpected $fn")
            }
        }

        val source = LnCatalogSource(LnPluginManifest("ln.orv", "ORV Source"), runtime)
        assertTrue(source.supportsLatest)

        val filters = source.getFilterList()
        assertEquals(1, filters.size)
        (filters.list[0] as Filter.Select).state = 1

        val latest = source.getLatest(1)
        assertEquals("ORV", latest.items.single().title)
        assertEquals(Status.COMPLETED, latest.items.single().status)

        // Blank search with active filters routes to popularNovels with serialized filters.
        source.search("", filters, 1)
        assertTrue(calls.last().second[1].contains("\"new\""))

        // Paginated chapter list: page 1 came from parseNovel, page 2 fetched via parsePage.
        val (details, ch1) = source.getDetailsAndChapters(SItem(url = "/n/1", title = "ORV"))
        assertEquals("Sleepy-C", details.artist)
        assertEquals(2, ch1.size)
        assertEquals(1, pageCalls)
        assertTrue(ch1[0].dateUpload > 0L)

        // Second call hits 30s details dedupe / 7-day cache without re-fetching parsePage.
        val (_, chCached) = source.getDetailsAndChapters(SItem(url = "/n/1", title = "ORV"))
        assertEquals(2, chCached.size)
        assertEquals(1, pageCalls)

        // Force-refresh after totalPages grows from 2 -> 3 fetches only page 3 incrementally.
        totalPages = 3
        val (_, chGrown) = runtime.details(SItem(url = "/n/1", title = "ORV"), forceRefresh = false).let {
            // Simulate dedupe TTL expiry by calling with a fresh runtime clock or testing forceRefresh
            runtime.details(SItem(url = "/n/1", title = "ORV"), forceRefresh = true)
        }
        assertEquals(3, chGrown.size)
        assertTrue(pageCalls >= 2)
    }

    @Test
    fun cfCookieFilterForwardsOnlyCloudflareCookiesAndHidesSessionCookies() {
        val raw = "session_id=secret123; cf_clearance=ok_token; auth=xyz; __cf_bm=bm_token; cf_chl_2=1"
        assertEquals("cf_clearance=ok_token; __cf_bm=bm_token; cf_chl_2=1", LnHttpBridge.extractCloudflareCookies(raw))
        assertEquals("", LnHttpBridge.extractCloudflareCookies("session_id=secret123; auth=xyz"))
    }

    @Test
    fun httpBridgeDetectsCloudflareChallengeAndThrowsWebViewRequired() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("Server", "cloudflare")
                .addHeader("cf-mitigated", "challenge")
                .setBody("<html><title>Just a moment...</title><body>cf-browser-verification</body></html>"),
        )
        server.start()
        try {
            val bridge = LnHttpBridge(OkHttpClient(), delayMs = 0L)
            val url = server.url("/novel").toString().replace("127.0.0.1", "localhost")
            try {
                bridge.fetchText(url)
                fail("Expected WebViewRequiredException")
            } catch (e: WebViewRequiredException) {
                assertTrue(e.url.contains("/novel"))
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun charsetEncodeDecodeSupportsLegacyCharSetsAndCfTitleCheck() {
        val encoded = QuickJsLnEvaluator.encodeCharset("测试", "GBK")
        assertEquals("%B2%E2%CA%D4", encoded)
        assertEquals("测试", QuickJsLnEvaluator.decodeCharset(encoded, "GBK"))
        assertTrue(LnPageRenderer.isCloudflareTitle("Just a moment..."))
        assertFalse(LnPageRenderer.isCloudflareTitle("Omniscient Reader's Viewpoint"))
        assertEquals("en", LnCatalogSource.normalizeLanguageCode("English"))
        assertEquals("ru", LnCatalogSource.normalizeLanguageCode("Русский"))
        assertEquals("zh", LnCatalogSource.normalizeLanguageCode("中文, 汉语, 漢語"))
        assertEquals("ko", LnCatalogSource.normalizeLanguageCode("조선말, 한국어"))
        assertEquals("es", LnCatalogSource.normalizeLanguageCode("Español"))
        assertEquals("en", LnCatalogSource.normalizeLanguageCode("en-US"))
    }
}
