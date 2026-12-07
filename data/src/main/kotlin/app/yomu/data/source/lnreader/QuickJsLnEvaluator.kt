package app.yomu.data.source.lnreader

import com.whl.quickjs.android.QuickJSLoader
import com.whl.quickjs.wrapper.JSCallFunction
import com.whl.quickjs.wrapper.QuickJSContext
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Native QuickJS adapter backed by `quickjs-android-wrapper` (`JS_ExecutePendingJob` enabled).
 * Loads native JNI lazily on execution/validation (so JVM unit tests never load native libs),
 * runs on [LnJsHost]'s single thread with memory/stack bounds, isolated capabilities
 * ([LnHttpBridge], [LnDomBridge]), CommonJS exports, plugin settings, and ES6 async Promises.
 */
class QuickJsLnEvaluator(
    private val bridge: LnHttpBridge? = null,
    private val domBridge: LnDomBridge = LnDomBridge(),
    private val hostScriptProvider: () -> String = { FALLBACK_HOST_SCRIPT },
) {
    suspend operator fun invoke(
        script: String,
        call: String,
        args: List<String>,
        settings: Map<String, String> = emptyMap(),
    ): String {
        require(call.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*"))) { "Invalid JS function name" }
        ensureLoaded()
        val encodedArgs = JsonArray(args.map(::JsonPrimitive)).toString()
        val encodedSettings = JsonObject(settings.mapValues { JsonPrimitive(it.value) }).toString()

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
                        runBlocking { native.fetchText(url, opts) }
                    },
                )
                global.setProperty(
                    "__nativeFetch",
                    JSCallFunction { fnArgs ->
                        val url = fnArgs.getOrNull(0)?.toString().orEmpty()
                        val opts = fnArgs.getOrNull(1)?.toString().orEmpty()
                        runBlocking { native.fetchApi(url, opts) }
                    },
                )
            }
            global.setProperty(
                "__nativeDom",
                JSCallFunction { fnArgs ->
                    domBridge.handle(fnArgs.getOrNull(0)?.toString().orEmpty())
                },
            )

            val host = hostScriptProvider()
            if (host.isNotBlank()) ctx.evaluate(host, "lnreader-host.js")
            ctx.evaluate(script, "plugin.js")

            ctx.evaluate(
                "__yomu_invoke(${JsonPrimitive(call)}, ${JsonPrimitive(encodedArgs)}, ${JsonPrimitive(encodedSettings)});",
                "invoke.js",
            )
            var ticks = 0
            while (ctx.evaluate("globalThis.__yomu_done === true ? '1' : '0'", "poll.js")?.toString() != "1") {
                if (++ticks >= MAX_MICROTASK_TICKS) {
                    error("LN plugin promise did not settle for $call")
                }
            }
            val jsError = ctx.evaluate("globalThis.__yomu_error", "error.js") as? String
            if (!jsError.isNullOrBlank()) error(jsError)
            (ctx.evaluate("globalThis.__yomu_result", "result.js") as? String) ?: "null"
        }
    }

    private companion object {
        const val MAX_MICROTASK_TICKS = 64
        const val MEMORY_LIMIT_BYTES = 32 * 1024 * 1024
        const val STACK_LIMIT_BYTES = 1 * 1024 * 1024
        val loaded = AtomicBoolean(false)

        fun ensureLoaded() {
            if (loaded.compareAndSet(false, true)) QuickJSLoader.init()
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
