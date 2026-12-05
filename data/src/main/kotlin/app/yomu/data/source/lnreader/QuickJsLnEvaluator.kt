package app.yomu.data.source.lnreader

import app.cash.quickjs.QuickJs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** Minimal QuickJS adapter used by [LnJsHost]; the host still owns timeout and single-thread confinement. */
class QuickJsLnEvaluator {
    private val json = Json

    suspend operator fun invoke(script: String, call: String, args: List<String>): String {
        require(call.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*"))) { "Invalid JS function name" }
        val encoded = JsonArray(args.map(::JsonPrimitive)).toString()
        return QuickJs.create().use { engine ->
            engine.evaluate(script)
            val expression = "JSON.stringify(globalThis[$call]($encoded))"
            (engine.evaluate(expression) as? String) ?: "null"
        }
    }
}
