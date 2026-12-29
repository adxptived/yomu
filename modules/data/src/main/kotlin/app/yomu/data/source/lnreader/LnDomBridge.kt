package app.yomu.data.source.lnreader

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Jsoup-backed DOM query bridge exposed to the isolated QuickJS host as Cheerio primitives.
 * Enforces bounded HTML input size and stateless execution with zero filesystem or network access.
 */
class LnDomBridge(private val maxHtmlBytes: Int = MAX_HTML_BYTES) {
    private val json = Json { ignoreUnknownKeys = true }
    private val cacheLock = Any()
    private val parsedCache = object : LinkedHashMap<String, Document>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Document>?): Boolean = size > 4
    }

    private fun parseCached(html: String, mutate: Boolean): Document {
        val cached = synchronized(cacheLock) { parsedCache[html] }
        if (cached != null) return if (mutate) cached.clone() else cached
        val doc = Jsoup.parse(html)
        synchronized(cacheLock) { parsedCache[html] = doc }
        return if (mutate) doc.clone() else doc
    }

    fun handle(requestJson: String): String {
        val obj = runCatching { json.parseToJsonElement(requestJson) as? JsonObject }.getOrNull() ?: return "{}"
        val op = obj.string("op") ?: return "{}"
        val html = obj["html"]?.jsonPrimitive?.contentOrNull.orEmpty()
        require(html.encodeToByteArray().size <= maxHtmlBytes) { "HTML input exceeds $maxHtmlBytes bytes" }
        val selector = obj["selector"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val isFullDoc = html.contains("<html", ignoreCase = true)
        val doc = parseCached(html, mutate = op == "remove")

        return when (op) {
            "select" -> selectResult(doc, selector).toString()
            "remove" -> {
                if (selector.isNotBlank()) doc.select(selector).remove()
                val resultHtml = if (isFullDoc) doc.outerHtml() else doc.body().html()
                buildJsonObject { put("html", resultHtml) }.toString()
            }
            "text" -> {
                val text = if (selector.isBlank()) doc.text() else doc.select(selector).text()
                buildJsonObject { put("text", text) }.toString()
            }
            "attr" -> {
                val attr = obj.string("attr").orEmpty()
                val value = if (selector.isBlank() || attr.isBlank()) "" else doc.select(selector).firstOrNull()?.attr(attr).orEmpty()
                buildJsonObject { put("value", value) }.toString()
            }
            else -> "{}"
        }
    }

    private fun selectResult(doc: Document, selector: String): JsonElement {
        if (selector.isBlank()) return JsonArray(emptyList())
        val matched = doc.select(selector)
        return buildJsonArray {
            matched.forEach { el -> addJsonObject { putElement(el) } }
        }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putElement(el: Element) {
        put("tag", el.tagName())
        put("text", el.text())
        put("html", el.html())
        put("outerHtml", el.outerHtml())
        putJsonObject("attrs") {
            el.attributes().forEach { attribute -> put(attribute.key, attribute.value) }
        }
    }

    private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

    companion object {
        const val MAX_HTML_BYTES = 4 * 1024 * 1024
    }
}
