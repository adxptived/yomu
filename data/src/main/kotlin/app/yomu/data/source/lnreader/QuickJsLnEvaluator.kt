package app.yomu.data.source.lnreader

import app.cash.quickjs.QuickJs
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

fun interface LnNativeFetch { fun call(url: String): String }

/** Native adapter. A coroutine deadline alone cannot interrupt blocking JavaScript in this QuickJS build. */
class QuickJsLnEvaluator(private val bridge: LnHttpBridge? = null) {

    suspend operator fun invoke(script: String, call: String, args: List<String>): String {
        require(call.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*"))) { "Invalid JS function name" }
        val encoded = JsonArray(args.map(::JsonPrimitive)).toString()
        return QuickJs.create().use { engine ->
            bridge?.let { native ->
                engine.set("__nativeFetchText", LnNativeFetch::class.java, LnNativeFetch { url -> runBlocking { native.fetchText(url) } })
                engine.set("__nativeFetch", LnNativeFetch::class.java, LnNativeFetch { url -> runBlocking { native.fetchApi(url) } })
            }
            if (call == "__yomu_validate") {
                engine.compile(script, "plugin.js")
                return@use "true"
            }
            if (bridge != null) engine.evaluate(
                "globalThis.fetchText = url => __nativeFetchText.call(url);" +
                    "globalThis.fetchApi = url => __nativeFetch.call(url);",
            )
            engine.evaluate(script)
            val expression = "JSON.stringify(globalThis[${JsonPrimitive(call)}]($encoded))"
            (engine.evaluate(expression) as? String) ?: "null"
        }
    }
}
