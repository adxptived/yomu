package app.yomu.data.source.lnreader

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.yomu.source.FilterList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
class LnQuickJsDeviceTest {
    private val pluginId = "device.test." + java.util.UUID.randomUUID().toString().replace("-", "")
    private lateinit var server: MockWebServer
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setup() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun cleanup() {
        server.shutdown()
        File(context.filesDir, "lnplugins/$pluginId").deleteRecursively()
    }

    @Test
    fun storageIsReadyAtModuleLoadAndPersistsAcrossContexts() = runBlocking {
        val hostScript = context.assets.open("lnreader-host.js").bufferedReader().use { it.readText() }
        val evaluator = QuickJsLnEvaluator(hostScriptProvider = { hostScript })
        val manager = LnPluginManager(context) { true }
        val code = """
            const {storage, localStorage, sessionStorage} = require('@libs/storage');
            const mode = storage.get('mode');
            module.exports = {
              save() { localStorage.set('x', 42); sessionStorage.set('s', 'ok'); },
              read() { return [mode, localStorage.get('x'), sessionStorage.get('s')]; }
            };
        """.trimIndent()
        val plugin = manager.install(LnPluginManifest(id = pluginId, name = "Storage", version = "1"), code)
        manager.saveSettings(pluginId, mapOf("mode" to "dark"))
        suspend fun call(method: String) = evaluator(
            code, method, emptyList(), manager.settings(pluginId), manager.stateStorage(pluginId), manager.webStorage(pluginId),
        ) { ns, op, key, value -> manager.mutateStorage(plugin, ns, op, key, value) }
        call("save")
        assertEquals("""["dark",42,"ok"]""", call("read"))
    }

    private fun localhostUrl(path: String): String =
        server.url(path).toString().replace("127.0.0.1", "localhost")

    @Test
    fun realQuickJsExecutesAsyncCheerioCommonJsPluginEndToEnd() = runBlocking {
        val base = localhostUrl("").removeSuffix("/")
        val pluginCode = """
            const cheerio = require('cheerio');
            class DevicePlugin {
              async popularNovels(page) {
                const html = await fetchText('$base/popular?page=' + page);
                const $ = cheerio.load(html);
                const out = [];
                $('.novel').each((i, el) => {
                  const a = $(el).find('a');
                  out.push({ path: a.attr('href'), name: a.text() });
                });
                return out;
              }
              async searchNovels(query, page) {
                const res = await fetchApi('$base/api/search?q=' + encodeURIComponent(query) + '&p=' + page);
                return await res.json();
              }
              async parseNovel(path) {
                const html = await fetchText('$base' + path);
                const $ = cheerio.load(html);
                const prefix = storage.get('prefix') || '';
                const chapters = [];
                $('.chapter').each((i, el) => {
                  const link = $(el).find('a');
                  chapters.push({ path: link.attr('href'), name: prefix + link.text() });
                });
                return { path: path, name: $('h1').text(), summary: $('.summary').text(), chapters: chapters };
              }
              async parseChapter(path) {
                const html = await fetchText('$base' + path);
                const $ = cheerio.load(html);
                $('script, .ads').remove();
                return $('.content').html();
              }
              async probeSandbox() {
                try {
                  require('fs');
                  return 'ALLOWED';
                } catch (e) {
                  return 'BLOCKED:' + e.message;
                }
              }
            }
            module.exports = { default: new DevicePlugin() };
        """.trimIndent()
        val sha256 = MessageDigest.getInstance("SHA-256").digest(pluginCode.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/plugins.min.json" -> MockResponse().setBody(
                    """[{"id":"$pluginId","name":"Device Test Novel","version":"1.0","lang":"en","url":"/plugin.js","site":"$base","sha256":"$sha256"}]""",
                )
                "/plugin.js" -> MockResponse().setBody(pluginCode)
                "/popular?page=1" -> MockResponse().setBody(
                    """<div class="novel"><a href="/book/1">Dragon Tale</a></div>""",
                )
                "/api/search?q=ember&p=1" -> MockResponse().setBody(
                    """[{"path":"/book/2","name":"Ember Crown"}]""",
                )
                "/book/1" -> MockResponse().setBody(
                    """<h1>Dragon Tale</h1><div class="summary">Epic fantasy.</div><div class="chapter"><a href="/ch/1">Opening</a></div>""",
                )
                "/ch/1" -> MockResponse().setBody(
                    """<div class="content"><script>evil()</script><div class="ads">Buy!</div><p>Chapter text.</p></div>""",
                )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val hostScript = context.assets.open("lnreader-host.js").bufferedReader().use { it.readText() }
        val httpBridge = LnHttpBridge({ OkHttpClient() }, delayMsProvider = { 0L })
        val domBridge = LnDomBridge()
        val evaluator = QuickJsLnEvaluator(httpBridge, domBridge) { hostScript }
        val host = LnJsHost(evaluate = { s, c, a, cfg, _ -> evaluator(s, c, a, cfg) })
        val manager = LnPluginManager(context, validator = { script -> host.validate(script) }, httpBridge = httpBridge)

        val manifests = manager.fetchRepositoryIndex(localhostUrl("/plugins.min.json"))
        val installed = manager.installFromUrl(manifests.single())
        manager.saveSettings(installed.manifest.id, mapOf("prefix" to "[EN] "))

        val runtime = LnPluginRuntime { fn, args ->
            host.call(manager.code(installed.manifest.id), fn, args, manager.settings(installed.manifest.id))
        }
        val source = LnCatalogSource(installed.manifest, runtime)

        val popular = source.getPopular(1)
        assertEquals("Dragon Tale", popular.items.single().title)

        val search = source.search("ember", FilterList(), 1)
        assertEquals("Ember Crown", search.items.single().title)

        val (details, chapters) = source.getDetailsAndChapters(popular.items.single())
        assertEquals("Dragon Tale", details.title)
        assertEquals("Epic fantasy.", details.description)
        assertEquals("[EN] Opening", chapters.single().name)

        val chapterHtml = source.getContent(chapters.single())
        assertFalse(chapterHtml.contains("evil()"))
        assertFalse(chapterHtml.contains("Buy!"))
        assertTrue(chapterHtml.contains("Chapter text."))

        // Sandbox refuses node built-in 'fs'.
        val probe = host.call(manager.code(installed.manifest.id), "probeSandbox", emptyList(), emptyMap())
        assertTrue(probe.contains("BLOCKED:"))
    }
}
