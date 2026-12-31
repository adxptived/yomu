package app.yomu.data.translation

import app.yomu.source.boundedText
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import app.yomu.core.common.AppError
import app.yomu.core.common.runCatchingApp
import app.yomu.core.datastore.AppSettings
import app.yomu.domain.translation.CommonLanguages
import app.yomu.domain.translation.TranslationEngine
import app.yomu.domain.translation.TranslationException
import app.yomu.source.await
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}

// Cancelling the coroutine only stops its wait. The SDK task can still be using the client.
internal fun <T> Task<T>.closeOnCompletion(close: () -> Unit): Task<T> =
    addOnCompleteListener({ it.run() }) { close() }

private inline fun <T> sdkTask(noinline close: () -> Unit, start: () -> Task<T>): Task<T> {
    val task = try {
        start()
    } catch (error: Exception) {
        close()
        throw error
    }
    return task.closeOnCompletion(close)
}

private val JsonType = "application/json; charset=utf-8".toMediaType()
private val Parser = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }

internal suspend fun OkHttpClient.call(request: Request): String {
    val response: Response = try {
        newCall(request).await()
    } catch (e: IOException) {
        throw TranslationException(e.message ?: "Network error", TranslationException.Kind.NO_NETWORK, e)
    }
    response.use {
        val body = it.body.boundedText()
        val retryAfter = it.header("Retry-After")?.trim()?.toLongOrNull()
        when {
            it.code == 429 -> throw TranslationException("Too many requests", TranslationException.Kind.RATE_LIMITED, retryAfterSeconds = retryAfter)
            it.code == 456 || it.code == 402 -> throw TranslationException("Translation quota exceeded (${it.code})", TranslationException.Kind.QUOTA_EXCEEDED)
            it.code == 401 || it.code == 403 -> throw TranslationException("Access denied (${it.code}). Check the API key.", TranslationException.Kind.NOT_CONFIGURED)
            !it.isSuccessful -> throw TranslationException("Server error ${it.code}: ${body.take(200)}", TranslationException.Kind.SERVER, retryAfterSeconds = retryAfter)
        }
        return body
    }
}

/** Offline translation with ML Kit on-device models. */
class MlKitEngine(private val context: Context) : TranslationEngine {
    override val id = "mlkit"
    override val displayName = "ML Kit (offline)"
    override val isOffline = true
    private val modelDownloads = ModelDownloads()
    private val modelManager by lazy { RemoteModelManager.getInstance() }
    private val languageIdentifier by lazy { LanguageIdentification.getClient() }
    @Volatile
    private var cachedModels: Pair<Long, Set<String>>? = null

    private class CachedTranslator(
        val client: com.google.mlkit.nl.translate.Translator,
        var inFlight: Int = 0,
        var evicted: Boolean = false,
    )

    private val translatorCache = object : LinkedHashMap<Pair<String, String>, CachedTranslator>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, String>, CachedTranslator>?): Boolean {
            if (size > 2) {
                val entry = eldest?.value
                if (entry != null) {
                    entry.evicted = true
                    if (entry.inFlight <= 0) runCatching { entry.client.close() }
                }
                return true
            }
            return false
        }
    }

    private fun code(lang: String): String = TranslateLanguage.fromLanguageTag(lang)
        ?: throw TranslationException("Language $lang is not supported offline", TranslationException.Kind.UNSUPPORTED_LANGUAGE)

    /** Tri-state result of checking offline model readiness so inventory errors are never mistaken for "ready" (C1). */
    sealed interface ModelCheckResult {
        data object Ready : ModelCheckResult
        data class Missing(val languages: List<String>) : ModelCheckResult
        data class CheckFailed(val cause: Throwable) : ModelCheckResult
    }

    /** Distinguishes "ready", "models missing", and "inventory check failed" while preserving cancellation. */
    suspend fun checkModels(from: String?, to: String, sampleText: String = ""): ModelCheckResult {
        val target = runCatching { code(to) }.getOrNull() ?: return ModelCheckResult.Missing(listOf(to))
        val sourceTag = from ?: sampleText.takeIf { it.isNotBlank() }?.let { detectLanguage(it) }
        val source = sourceTag?.let { runCatching { code(it) }.getOrNull() }
        val downloaded = try {
            downloadedModels()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            return ModelCheckResult.CheckFailed(error)
        }
        val missing = listOfNotNull(source, target).distinct().filter { it != TranslateLanguage.ENGLISH && it !in downloaded }
        return if (missing.isEmpty()) ModelCheckResult.Ready else ModelCheckResult.Missing(missing)
    }

    /** Returns language codes that must be downloaded before translating from [from] (or detected [sampleText]) to [to]. */
    suspend fun missingModels(from: String?, to: String, sampleText: String = ""): List<String> =
        when (val result = checkModels(from, to, sampleText)) {
            is ModelCheckResult.Ready -> emptyList()
            is ModelCheckResult.Missing -> result.languages
            is ModelCheckResult.CheckFailed -> throw result.cause
        }

    override suspend fun translate(text: String, from: String?, to: String): String {
        val source =
            code(from ?: detectLanguage(text) ?: throw TranslationException("Cannot detect language", TranslationException.Kind.UNSUPPORTED_LANGUAGE))
        val target = code(to)
        if (source == target) return text
        val downloaded = downloadedModels()
        val missing = listOf(source, target).filter { it != TranslateLanguage.ENGLISH && it !in downloaded }
        if (missing.isNotEmpty()) throw TranslationException("Offline model missing: ${missing.joinToString()}", TranslationException.Kind.MODEL_MISSING)
        val entry = synchronized(translatorCache) {
            translatorCache.getOrPut(source to target) {
                CachedTranslator(
                    Translation.getClient(
                        TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build(),
                    ),
                )
            }.also { it.inFlight++ }
        }
        val task = entry.client.translate(text)
        task.addOnCompleteListener({ it.run() }) {
            synchronized(translatorCache) {
                entry.inFlight--
                if (entry.evicted && entry.inFlight <= 0) runCatching { entry.client.close() }
            }
        }
        return task.awaitTask()
    }

    override suspend fun detectLanguage(text: String): String? = try {
        languageIdentifier.identifyLanguage(text.take(500)).awaitTask().takeIf { it != "und" }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    override suspend fun supportedLanguages(): List<String> = TranslateLanguage.getAllLanguages().toList()

    suspend fun downloadedModels(forceRefresh: Boolean = false): Set<String> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cachedModels?.takeIf { now - it.first < 30_000L }?.let { return it.second }
        }
        return try {
            modelManager.getDownloadedModels(TranslateRemoteModel::class.java).awaitTask().map { it.language }.toSet().also {
                cachedModels = now to it
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Timber.e(error, "Offline model inventory failed (ML Kit code %s)", (error as? MlKitException)?.errorCode)
            throw TranslationException("Could not check installed offline models", TranslationException.Kind.MODEL_CHECK_FAILED, error)
        }
    }

    suspend fun download(lang: String, wifiOnly: Boolean) {
        val language = code(lang)
        if (language == TranslateLanguage.ENGLISH) return
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val network = connectivity?.activeNetwork?.let(connectivity::getNetworkCapabilities)
        if (network?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true) throw AppError.NoNetwork()
        // A VPN may hide Wi-Fi from the app. Let ML Kit enforce the download condition in that case.
        val wifiPossible = network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || network.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        if (wifiOnly && !wifiPossible) throw ModelDownloadWifiRequired()
        val conditions = DownloadConditions.Builder().apply { if (wifiOnly) requireWifi() }.build()
        runCatching {
            modelDownloads.getOrStart(language, wifiOnly) {
                modelManager.download(TranslateRemoteModel.Builder(language).build(), conditions)
            }.awaitTask()
        }.onSuccess {
            cachedModels = null
        }.onFailure { error ->
            if (error is MlKitException) Timber.e(error, "Offline model download failed for %s (ML Kit code %d)", language, error.errorCode)
        }.getOrThrow()
    }

    suspend fun delete(lang: String) {
        modelManager.deleteDownloadedModel(TranslateRemoteModel.Builder(code(lang)).build()).awaitTask()
        cachedModels = null
        synchronized(translatorCache) {
            translatorCache.values.forEach { entry ->
                entry.evicted = true
                if (entry.inFlight <= 0) runCatching { entry.client.close() }
            }
            translatorCache.clear()
        }
    }

    /** Exact on-disk size in bytes of an installed ML Kit language pack, or null if not found. */
    fun modelSizeBytes(lang: String): Long? {
        val code = runCatching { code(lang) }.getOrNull() ?: return null
        if (code == TranslateLanguage.ENGLISH) return 0L
        val root = java.io.File(context.noBackupFilesDir, "com.google.mlkit.translate.models")
        if (!root.isDirectory) return null
        val candidates = listOf(
            java.io.File(root, if (code < "en") "${code}_en" else "en_$code"),
            java.io.File(root, "${code}_en"),
            java.io.File(root, "en_$code"),
        ).distinctBy { it.name }
        val dir = candidates.firstOrNull { it.isDirectory } ?: return null
        val total = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return total.takeIf { it > 0L }
    }

    companion object {
        /** Approximate size of one ML Kit language pack. */
        const val MODEL_SIZE_MB = 30
    }
}

internal class ModelDownloads {
    private val inFlight = mutableMapOf<Pair<String, Boolean>, Task<Void>>()

    fun getOrStart(language: String, wifiOnly: Boolean, start: () -> Task<Void>): Task<Void> = synchronized(inFlight) {
        val key = language to wifiOnly
        inFlight[key]?.let { return@synchronized it }
        val task = start()
        inFlight[key] = task
        task.addOnCompleteListener({ it.run() }) {
            synchronized(inFlight) { inFlight.remove(key) }
        }
        task
    }
}

class ModelDownloadWifiRequired : IOException("Wi-Fi is required to download the offline language pack")

/** Free Google endpoint used by many open source readers (no key, rate limited). */
class GoogleFreeEngine(private val client: () -> OkHttpClient, private val baseUrl: String = DEFAULT_URL) : TranslationEngine {
    override val id = "google"
    override val displayName = "Google Translate"
    override val isOffline = false

    override suspend fun translate(text: String, from: String?, to: String): String = request(text, from, to).first

    override suspend fun translateBatch(texts: List<String>, from: String?, to: String): List<String> {
        if (texts.size <= 1) return texts.map { translate(it, from, to) }
        val joined = texts.joinToString("\n$BATCH_SEP\n")
        val translated = request(joined, from, to).first
        val parts = translated.split(BATCH_SPLIT_REGEX).map { it.trim() }
        return if (parts.size == texts.size) parts else texts.map { translate(it, from, to) }
    }

    private suspend fun request(text: String, from: String?, to: String): Pair<String, String?> {
        val body = FormBody.Builder().add("q", text).build()
        val url = "${baseUrl.trimEnd('/')}/translate_a/single?client=gtx&sl=${from ?: "auto"}&tl=$to&dt=t&ie=UTF-8&oe=UTF-8"
        val json = Parser.parseToJsonElement(client().call(Request.Builder().url(url).post(body).build())).jsonArray
        val translated = json[0].jsonArray.joinToString("") { seg -> seg.jsonArray.getOrNull(0)?.jsonPrimitive?.contentOrNull.orEmpty() }
        val detected = json.getOrNull(2)?.let { (it as? JsonPrimitive)?.contentOrNull }
        return translated to detected
    }

    override suspend fun detectLanguage(text: String): String? = runCatching { request(text.take(300), null, "en").second }.getOrNull()
    override suspend fun supportedLanguages(): List<String> = CommonLanguages

    companion object {
        const val DEFAULT_URL = "https://translate.googleapis.com"
        private const val BATCH_SEP = "␞␞␞"
        private val BATCH_SPLIT_REGEX = Regex("\\s*␞\\s*␞\\s*␞\\s*")
    }
}

data class DeepLUsage(val characterCount: Long, val characterLimit: Long)

class DeepLEngine(
    private val client: () -> OkHttpClient,
    private val settings: AppSettings,
    private val freeBaseUrl: String = FREE_URL,
    private val proBaseUrl: String = PRO_URL,
) : TranslationEngine {
    override val id = "deepl"
    override val displayName = "DeepL"
    override val isOffline = false

    override suspend fun isConfigured(): Boolean = settings.deeplKey.get().isNotBlank()

    private fun target(lang: String) = when (lang.lowercase()) {
        "en" -> "EN-US"
        "pt" -> "PT-BR"
        "zh" -> "ZH"
        else -> lang.uppercase()
    }

    override suspend fun translate(text: String, from: String?, to: String): String =
        translateBatch(listOf(text), from, to).first()

    override suspend fun translateBatch(texts: List<String>, from: String?, to: String): List<String> =
        translateBatchWithContext(texts, from, to)

    override suspend fun translateBatchWithContext(
        texts: List<String>,
        from: String?,
        to: String,
        context: List<String>,
        glossaryTerms: List<Pair<String, String>>,
    ): List<String> {
        if (texts.isEmpty()) return emptyList()
        val key = settings.deeplKey.get().trim()
        if (key.isEmpty()) throw TranslationException("DeepL API key is not set", TranslationException.Kind.NOT_CONFIGURED)
        val host = (if (key.endsWith(":fx")) freeBaseUrl else proBaseUrl).trimEnd('/')
        val form = FormBody.Builder().apply {
            texts.forEach { add("text", it) }
            add("target_lang", target(to))
            from?.let { add("source_lang", it.uppercase()) }
            val ctx = context.filter { it.isNotBlank() }.takeLast(3).joinToString("\n").take(1000)
            if (ctx.isNotEmpty()) add("context", ctx)
        }.build()
        val req = Request.Builder().url("$host/v2/translate").header("Authorization", "DeepL-Auth-Key $key").post(form).build()
        val json = Parser.parseToJsonElement(client().call(req)).jsonObject
        val translations = json["translations"] as? JsonArray
            ?: throw TranslationException("Unexpected DeepL response: missing translations", TranslationException.Kind.SERVER)
        if (translations.size != texts.size) {
            throw TranslationException("Unexpected DeepL response count: ${translations.size} != ${texts.size}", TranslationException.Kind.SERVER)
        }
        return translations.map {
            (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
                ?: throw TranslationException("Unexpected DeepL response: missing translation text", TranslationException.Kind.SERVER)
        }
    }

    suspend fun fetchUsage(rawClient: OkHttpClient): DeepLUsage? = runCatchingApp {
        val key = settings.deeplKey.get().trim().ifEmpty { return@runCatchingApp null }
        val host = (if (key.endsWith(":fx")) freeBaseUrl else proBaseUrl).trimEnd('/')
        val req = Request.Builder().url("$host/v2/usage").header("Authorization", "DeepL-Auth-Key $key").build()
        val json = Parser.parseToJsonElement(rawClient.call(req)).jsonObject
        val used = json["character_count"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: return@runCatchingApp null
        val limit = json["character_limit"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: return@runCatchingApp null
        DeepLUsage(used, limit)
    }.getOrNull()

    override suspend fun detectLanguage(text: String): String? = null
    override suspend fun supportedLanguages(): List<String> = CommonLanguages

    companion object {
        const val FREE_URL = "https://api-free.deepl.com"
        const val PRO_URL = "https://api.deepl.com"
    }
}

class LibreEngine(private val client: () -> OkHttpClient, private val settings: AppSettings) : TranslationEngine {
    override val id = "libre"
    override val displayName = "LibreTranslate"
    override val isOffline = false

    override suspend fun isConfigured(): Boolean = settings.libreUrl.get().isNotBlank()

    private suspend fun base() = settings.libreUrl.get().trim().trimEnd('/').ifEmpty {
        throw TranslationException("LibreTranslate address is not set", TranslationException.Kind.NOT_CONFIGURED)
    }

    override suspend fun translate(text: String, from: String?, to: String): String {
        val body = buildJsonObject {
            put("q", text)
            put("source", from ?: "auto")
            put("target", to)
            put("format", "text")
            settings.libreKey.get().takeIf { it.isNotBlank() }?.let { put("api_key", it) }
        }
        val req = Request.Builder().url("${base()}/translate").post(body.toString().toRequestBody(JsonType)).build()
        return (Parser.parseToJsonElement(client().call(req)) as? JsonObject)?.get("translatedText")?.jsonPrimitive?.contentOrNull
            ?: throw TranslationException("Unexpected LibreTranslate response: missing translatedText", TranslationException.Kind.SERVER)
    }

    override suspend fun translateBatch(texts: List<String>, from: String?, to: String): List<String> {
        if (texts.size <= 1) return texts.map { translate(it, from, to) }
        val body = buildJsonObject {
            put("q", buildJsonArray { texts.forEach { add(JsonPrimitive(it)) } })
            put("source", from ?: "auto")
            put("target", to)
            put("format", "text")
            settings.libreKey.get().takeIf { it.isNotBlank() }?.let { put("api_key", it) }
        }
        val req = Request.Builder().url("${base()}/translate").post(body.toString().toRequestBody(JsonType)).build()
        val parsed = runCatching {
            val arr = (Parser.parseToJsonElement(client().call(req)) as? JsonObject)?.get("translatedText") as? JsonArray
            arr?.mapNotNull { it.jsonPrimitive.contentOrNull }?.takeIf { it.size == texts.size }
        }.getOrNull()
        return parsed ?: texts.map { translate(it, from, to) }
    }

    override suspend fun detectLanguage(text: String): String? = runCatchingApp {
        val body = buildJsonObject { put("q", text.take(300)) }
        val req = Request.Builder().url("${base()}/detect").post(body.toString().toRequestBody(JsonType)).build()
        Parser.parseToJsonElement(client().call(req)).jsonArray.firstOrNull()?.jsonObject?.get("language")?.jsonPrimitive?.content
    }.getOrNull()

    override suspend fun supportedLanguages(): List<String> = runCatchingApp {
        val json = Parser.parseToJsonElement(client().call(Request.Builder().url("${base()}/languages").build())).jsonArray
        json.mapNotNull { (it as? JsonObject)?.get("code")?.jsonPrimitive?.contentOrNull }
    }.getOrDefault(CommonLanguages)
}

/** Any OpenAI compatible chat completion endpoint (OpenAI, OpenRouter, local LLM servers). */
class LlmEngine(private val client: () -> OkHttpClient, private val settings: AppSettings) : TranslationEngine {
    override val id = "llm"
    override val displayName = "LLM (OpenAI compatible)"
    override val isOffline = false
    override val usesNativeGlossary = true

    override suspend fun isConfigured(): Boolean = settings.llmUrl.get().isNotBlank() && settings.llmModel.get().isNotBlank()

    private fun llmClient(): OkHttpClient = client().newBuilder()
        .readTimeout(90, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    override suspend fun translate(text: String, from: String?, to: String): String =
        translateBatchWithContext(listOf(text), from, to).first()

    override suspend fun translateBatch(texts: List<String>, from: String?, to: String): List<String> =
        translateBatchWithContext(texts, from, to)

    override suspend fun translateBatchWithContext(
        texts: List<String>,
        from: String?,
        to: String,
        context: List<String>,
        glossaryTerms: List<Pair<String, String>>,
    ): List<String> {
        if (texts.isEmpty()) return emptyList()
        val base = settings.llmUrl.get().trim().trimEnd('/')
        if (base.isEmpty()) throw TranslationException("LLM endpoint is not set", TranslationException.Kind.NOT_CONFIGURED)
        val model = settings.llmModel.get().trim()
        if (model.isEmpty()) throw TranslationException("LLM model is not set", TranslationException.Kind.NOT_CONFIGURED)

        val basePrompt = settings.llmPrompt.get().ifBlank { AppSettings.DEFAULT_LLM_PROMPT }
            .replace("{from}", from ?: "the detected language")
            .replace("{to}", to)

        val glossaryNote = glossaryTerms.take(60).takeIf { it.isNotEmpty() }?.let { pairs ->
            "\n\nGlossary (use these translations naturally, adapting grammar/inflection to the target language):\n" +
                pairs.joinToString("\n") { (s, t) -> "- $s -> $t" }
        }.orEmpty()

        val contextNote = context.filter { it.isNotBlank() }.takeLast(3).takeIf { it.isNotEmpty() }?.let { ctx ->
            "\n\nPreceding context (do NOT translate this, use only for consistency of names, gender and tone):\n" +
                ctx.joinToString("\n")
        }.orEmpty()

        if (texts.size == 1) {
            val single = texts.first()
            val (sys, usr) = if ("{text}" in basePrompt) {
                val systemPart = "You are a precise literary translator. Reply with the translation only, with no commentary or reasoning.$glossaryNote$contextNote"
                systemPart to basePrompt.replace("{text}", single)
            } else {
                "$basePrompt$glossaryNote$contextNote" to single
            }
            return listOf(cleanLlmOutput(chat(base, model, sys, usr)))
        }

        val numbered = texts.mapIndexed { idx, s -> "[[${idx + 1}]]\n$s" }.joinToString("\n\n")
        val sys = buildString {
            append(basePrompt.replace("{text}", "").trim())
            append("\n\nYou will receive ${texts.size} numbered blocks marked as [[1]], [[2]], ... ")
            append("Return ONLY the translated blocks using the EXACT same [[1]], [[2]], ... markers in the same order. Do not add explanations.")
            append(glossaryNote)
            append(contextNote)
        }
        val raw = cleanLlmOutput(chat(base, model, sys, numbered))
        val parsed = parseNumberedBlocks(raw, texts.size)
        return parsed ?: texts.map { translate(it, from, to) }
    }

    private suspend fun chat(base: String, model: String, systemPrompt: String, userContent: String): String {
        val body = buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            put("messages", buildJsonArray {
                add(buildJsonObject { put("role", "system"); put("content", systemPrompt) })
                add(buildJsonObject { put("role", "user"); put("content", userContent) })
            })
        }
        val req = Request.Builder().url("$base/chat/completions").post(body.toString().toRequestBody(JsonType)).apply {
            settings.llmKey.get().takeIf { it.isNotBlank() }?.let { header("Authorization", "Bearer $it") }
        }.build()
        val json = Parser.parseToJsonElement(llmClient().call(req)).jsonObject
        val choice = (json["choices"] as? JsonArray)?.firstOrNull()?.jsonObject
        return (choice?.get("message") as? JsonObject)?.get("content")?.jsonPrimitive?.content?.trim()
            ?: throw TranslationException("Unexpected LLM response", TranslationException.Kind.SERVER)
    }

    /** Optional Vision-LLM OCR + translation of a manga page or cropped region (base64 JPEG). */
    suspend fun translateImageBase64(base64Jpeg: String, to: String, from: String? = null): String {
        val base = settings.llmUrl.get().trim().trimEnd('/')
        if (base.isEmpty()) throw TranslationException("LLM endpoint is not set", TranslationException.Kind.NOT_CONFIGURED)
        val model = settings.llmModel.get().trim()
        if (model.isEmpty()) throw TranslationException("LLM model is not set", TranslationException.Kind.NOT_CONFIGURED)
        val instruction = "Read all speech bubbles and text in this comic/manga image (language: ${from ?: "auto"}) " +
            "and translate them naturally into $to. Reply with the translated lines only, separated by blank lines."
        val body = buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        add(buildJsonObject { put("type", "text"); put("text", instruction) })
                        add(buildJsonObject {
                            put("type", "image_url")
                            put("image_url", buildJsonObject { put("url", "data:image/jpeg;base64,$base64Jpeg") })
                        })
                    })
                })
            })
        }
        val req = Request.Builder().url("$base/chat/completions").post(body.toString().toRequestBody(JsonType)).apply {
            settings.llmKey.get().takeIf { it.isNotBlank() }?.let { header("Authorization", "Bearer $it") }
        }.build()
        val json = Parser.parseToJsonElement(llmClient().call(req)).jsonObject
        val choice = (json["choices"] as? JsonArray)?.firstOrNull()?.jsonObject
        val raw = (choice?.get("message") as? JsonObject)?.get("content")?.jsonPrimitive?.content?.trim()
            ?: throw TranslationException("Unexpected LLM response", TranslationException.Kind.SERVER)
        return cleanLlmOutput(raw)
    }

    /** Fetches available model IDs from `$base/models` (OpenAI, OpenRouter, Ollama, LM Studio). */
    suspend fun fetchModels(rawClient: OkHttpClient): List<String> = runCatchingApp {
        val base = settings.llmUrl.get().trim().trimEnd('/').ifEmpty { return@runCatchingApp emptyList() }
        val req = Request.Builder().url("$base/models").apply {
            settings.llmKey.get().takeIf { it.isNotBlank() }?.let { header("Authorization", "Bearer $it") }
        }.build()
        val json = Parser.parseToJsonElement(rawClient.call(req)).jsonObject
        (json["data"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull }
            .distinct()
            .sorted()
    }.getOrDefault(emptyList())

    override suspend fun detectLanguage(text: String): String? = null
    override suspend fun supportedLanguages(): List<String> = CommonLanguages

    companion object {
        private val THINK_TAG = Regex("<think>[\\s\\S]*?</think>\\s*", RegexOption.IGNORE_CASE)
        private val CODE_FENCE = Regex("^```[a-zA-Z0-9_-]*\\s*\\n([\\s\\S]*?)\\n```$")
        private val BLOCK_HEADER = Regex("\\[\\[(\\d+)]]\\s*")

        internal fun cleanLlmOutput(raw: String): String {
            var s = THINK_TAG.replace(raw, "").trim()
            CODE_FENCE.matchEntire(s)?.let { s = it.groupValues[1].trim() }
            return s
        }

        internal fun parseNumberedBlocks(raw: String, expected: Int): List<String>? {
            val matches = BLOCK_HEADER.findAll(raw).toList()
            if (matches.size != expected) return null
            val out = ArrayList<String>(expected)
            for (i in matches.indices) {
                val num = matches[i].groupValues[1].toIntOrNull() ?: return null
                if (num != i + 1) return null
                val start = matches[i].range.last + 1
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else raw.length
                out += raw.substring(start, end).trim()
            }
            return out
        }
    }
}
