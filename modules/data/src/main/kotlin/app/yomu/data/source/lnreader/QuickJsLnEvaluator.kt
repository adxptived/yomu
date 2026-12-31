package app.yomu.data.source.lnreader

import app.yomu.source.WebViewRequiredException
import com.whl.quickjs.android.QuickJSLoader
import com.whl.quickjs.wrapper.JSCallFunction
import com.whl.quickjs.wrapper.QuickJSContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.Charset
import java.util.concurrent.atomic.AtomicReference

/**
 * Native QuickJS adapter backed by `quickjs-android-wrapper` (`JS_ExecutePendingJob` enabled).
 * Loads native JNI lazily on execution/validation (so JVM unit tests never load native libs),
 * runs on a worker managed by [LnJsHost] with memory/stack bounds, isolated capabilities
 * ([LnHttpBridge], [LnDomBridge], optional [LnPageRenderer]), bundled MIT/BSD/ISC libraries
 * (`lnreader-libs.js`), CommonJS exports, 3-namespace storage, and ES6 async Promises.
 */
class QuickJsLnEvaluator(
    private val bridge: LnHttpBridge? = null,
    private val domBridge: LnDomBridge = LnDomBridge(),
    private val webViewRenderer: (suspend (url: String, optionsJson: String) -> String)? = null,
    private val libsScriptProvider: () -> String = { "" },
    private val hostScriptProvider: () -> String = { FALLBACK_HOST_SCRIPT },
) {
    /** Storage mutation callback: (namespace: "db"|"state"|"web", op: "set"|"delete"|"clear", key, valueJson). */
    typealias StorageMutator = (namespace: String, op: String, key: String, value: JsonElement?) -> Unit

    suspend operator fun invoke(
        script: String,
        call: String,
        args: List<String>,
        settings: Map<String, String> = emptyMap(),
        stateStorage: Map<String, String> = emptyMap(),
        webStorage: Map<String, String> = emptyMap(),
        onStorageMutate: StorageMutator? = null,
    ): String {
        require(call.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*"))) { "Invalid JS function name" }
        ensureLoaded()
        val encodedArgs = JsonArray(args.map(::JsonPrimitive)).toString()
        val encodedSettings = JsonObject(settings.mapValues { JsonPrimitive(it.value) }).toString()
        val encodedState = JsonObject(stateStorage.mapValues { parseOrString(it.value) }).toString()
        val encodedWeb = JsonObject(webStorage.mapValues { parseOrString(it.value) }).toString()
        val deferredWebViewException = AtomicReference<WebViewRequiredException?>(null)

        return QuickJSContext.create().use { ctx ->
            ctx.setMemoryLimit(MEMORY_LIMIT_BYTES)
            ctx.setMaxStackSize(STACK_LIMIT_BYTES)
            if (call == "__yomu_validate") {
                ctx.compile(script, "plugin.js")
                return@use "true"
            }

            val global = ctx.globalObject
            bridge?.let { native ->
                global.setProperty(
                    "__nativeFetchText",
                    JSCallFunction { fnArgs ->
                        val url = fnArgs.getOrNull(0)?.toString().orEmpty()
                        val opts = fnArgs.getOrNull(1)?.toString().orEmpty()
                        try {
                            runBlocking { native.fetchText(url, opts) }
                        } catch (cf: WebViewRequiredException) {
                            deferredWebViewException.set(cf)
                            throw cf
                        }
                    },
                )
                global.setProperty(
                    "__nativeFetch",
                    JSCallFunction { fnArgs ->
                        val url = fnArgs.getOrNull(0)?.toString().orEmpty()
                        val opts = fnArgs.getOrNull(1)?.toString().orEmpty()
                        try {
                            runBlocking { native.fetchApi(url, opts) }
                        } catch (cf: WebViewRequiredException) {
                            deferredWebViewException.set(cf)
                            throw cf
                        }
                    },
                )
            }
            webViewRenderer?.let { renderer ->
                global.setProperty(
                    "__nativeFetchViaWebview",
                    JSCallFunction { fnArgs ->
                        val url = fnArgs.getOrNull(0)?.toString().orEmpty()
                        val opts = fnArgs.getOrNull(1)?.toString().orEmpty()
                        try {
                            runBlocking { renderer(url, opts) }
                        } catch (cf: WebViewRequiredException) {
                            deferredWebViewException.set(cf)
                            throw cf
                        }
                    },
                )
            }
            global.setProperty(
                "__nativeDom",
                JSCallFunction { fnArgs ->
                    domBridge.handle(fnArgs.getOrNull(0)?.toString().orEmpty())
                },
            )
            global.setProperty(
                "__nativeEncode",
                JSCallFunction { fnArgs ->
                    val text = fnArgs.getOrNull(0)?.toString().orEmpty()
                    val charsetName = fnArgs.getOrNull(1)?.toString().orEmpty().ifBlank { "UTF-8" }
                    encodeCharset(text, charsetName)
                },
            )
            global.setProperty(
                "__nativeDecode",
                JSCallFunction { fnArgs ->
                    val text = fnArgs.getOrNull(0)?.toString().orEmpty()
                    val charsetName = fnArgs.getOrNull(1)?.toString().orEmpty().ifBlank { "UTF-8" }
                    decodeCharset(text, charsetName)
                },
            )
            val caller = kotlinx.coroutines.currentCoroutineContext()
            var storageFailure: Exception? = null
            if (onStorageMutate != null) {
                global.setProperty(
                    "__nativeStorageOp",
                    JSCallFunction { fnArgs ->
                        val raw = fnArgs.getOrNull(0)?.toString().orEmpty()
                        runCatching {
                            val obj = json.parseToJsonElement(raw) as? JsonObject ?: return@runCatching
                            val ns = obj["ns"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            val op = obj["op"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            val key = obj["key"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            caller.ensureActive()
                            if (storageFailure == null) onStorageMutate(ns, op, key, obj["value"])
                        }.onFailure { storageFailure = it as? Exception ?: throw it }
                        "ok"
                    },
                )
            }

            var libsLoaded = false
            global.setProperty(
                "__nativeLoadLibs",
                JSCallFunction {
                    if (!libsLoaded) {
                        libsLoaded = true
                        val libs = libsScriptProvider()
                        if (libs.isNotBlank()) ctx.evaluate(libs, "lnreader-libs.js")
                    }
                    "ok"
                },
            )
            val host = hostScriptProvider()
            if (host.isNotBlank()) ctx.evaluate(host, "lnreader-host.js")
            ctx.evaluate(
                "if (typeof __yomu_initStorage === 'function') __yomu_initStorage(${JsonPrimitive(encodedSettings)}, ${JsonPrimitive(encodedState)}, ${JsonPrimitive(encodedWeb)});",
                "storage.js",
            )
            ctx.evaluate(script, "plugin.js")

            ctx.evaluate(
                "__yomu_invoke(${JsonPrimitive(call)}, ${JsonPrimitive(encodedArgs)});",
                "invoke.js",
            )
            var ticks = 0
            while (ctx.evaluate("globalThis.__yomu_done === true ? '1' : '0'", "poll.js")?.toString() != "1") {
                if (++ticks >= MAX_MICROTASK_TICKS) {
                    deferredWebViewException.get()?.let { throw it }
                    error("LN plugin promise did not settle for $call")
                }
            }
            deferredWebViewException.get()?.let { throw it }
            storageFailure?.let { throw it }
            val jsErrorMeta = global.getProperty("__yomu_error_meta") as? String
            val jsError = global.getProperty("__yomu_error") as? String
            if (!jsErrorMeta.isNullOrBlank()) {
                val meta = runCatching { json.parseToJsonElement(jsErrorMeta) as? JsonObject }.getOrNull()
                if (meta != null) {
                    val code = meta["code"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val status = meta["status"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
                    val url = meta["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val message = meta["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (code.equals("CLOUDFLARE", ignoreCase = true) ||
                        ((status == 403 || status == 503) && message.contains("cloudflare", ignoreCase = true))
                    ) {
                        throw WebViewRequiredException(url.ifBlank { "https://localhost/" })
                    }
                    if (status >= 400) {
                        throw app.yomu.source.HttpStatusException(status, url)
                    }
                    if (message.isNotBlank()) {
                        throw app.yomu.source.SourceException(message)
                    }
                }
            }
            if (!jsError.isNullOrBlank()) error(jsError)
            (global.getProperty("__yomu_result") as? String) ?: "null"
        }
    }

    private fun parseOrString(raw: String): JsonElement =
        runCatching { json.parseToJsonElement(raw) }.getOrElse { JsonPrimitive(raw) }

    companion object {
        private const val MAX_MICROTASK_TICKS = 4096
        private const val MEMORY_LIMIT_BYTES = 64 * 1024 * 1024
        private const val STACK_LIMIT_BYTES = 2 * 1024 * 1024
        private val json = Json { ignoreUnknownKeys = true }

        @Volatile
        private var loaded = false

        @Synchronized
        fun ensureLoaded() {
            if (!loaded) {
                QuickJSLoader.init()
                loaded = true
            }
        }

        internal fun encodeCharset(text: String, charsetName: String): String {
            val cs = runCatching { Charset.forName(charsetName) }.getOrDefault(Charsets.UTF_8)
            return URLEncoder.encode(text, cs.name()).replace("+", "%20")
        }

        internal fun decodeCharset(text: String, charsetName: String): String {
            val cs = runCatching { Charset.forName(charsetName) }.getOrDefault(Charsets.UTF_8)
            return runCatching { URLDecoder.decode(text, cs.name()) }.getOrDefault(text)
        }

        const val FALLBACK_HOST_SCRIPT = """
            (function() {
              globalThis.module = globalThis.module || { exports: {} };
              globalThis.exports = globalThis.module.exports;
              globalThis.require = function(n) { throw new Error('Module not permitted: ' + n); };
              globalThis.__yomu_invoke = function(m, a) {
                var target = (module && module.exports && (module.exports.default || module.exports)) || globalThis;
                var fn = (target && typeof target[m] === 'function') ? target[m] : globalThis[m];
                var r = fn.apply(target, JSON.parse(a || '[]'));
                globalThis.__yomu_done = true;
                globalThis.__yomu_error = null;
                globalThis.__yomu_result = JSON.stringify(r === undefined ? null : r);
              };
            })();
        """
    }
}
