package app.yomu.data.translation

import app.yomu.core.database.TranslationCacheEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkMonitor
import app.yomu.domain.text.TextTools
import app.yomu.domain.translation.CloudConsentRequest
import app.yomu.domain.translation.CloudConsentRequired
import app.yomu.domain.translation.TranslationEngine
import app.yomu.domain.translation.TranslationPrivacy
import app.yomu.domain.translation.TranslationException
import app.yomu.domain.translation.TranslationMode
import app.yomu.domain.translation.TranslationResult
import app.yomu.domain.translation.TextShield
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

/** Chooses engines according to the user mode, caches results and rate limits online calls. */
class TranslationService(
    private val settings: AppSettings,
    private val db: YomuDatabase,
    private val monitor: NetworkMonitor,
    client: () -> OkHttpClient,
    val mlKit: MlKitEngine,
    private val consentStore: TranslationConsentStore,
    private val googleBaseUrl: String = GoogleFreeEngine.DEFAULT_URL,
    private val deeplFreeBaseUrl: String = DeepLEngine.FREE_URL,
    private val deeplProBaseUrl: String = DeepLEngine.PRO_URL,
) {
    private fun guarded(provider: String, client: () -> OkHttpClient): () -> OkHttpClient {
        var cachedBase: OkHttpClient? = null
        var cachedGuarded: OkHttpClient? = null
        return {
            val base = client()
            if (cachedBase === base && cachedGuarded != null) {
                cachedGuarded!!
            } else {
                base.newBuilder().followRedirects(false).followSslRedirects(false).addNetworkInterceptor { chain ->
                    val url = chain.request().url
                    val endpoint = url.newBuilder().query(null).fragment(null).build().toString()
                    if (!consentStore.allowsEndpoint(provider, endpoint)) throw IOException("Cloud translation endpoint is not approved")
                    chain.proceed(chain.request())
                }.build().also {
                    cachedBase = base
                    cachedGuarded = it
                }
            }
        }
    }

    val online: List<TranslationEngine> = listOf(
        GoogleFreeEngine(guarded("google", client), googleBaseUrl),
        DeepLEngine(guarded("deepl", client), settings, deeplFreeBaseUrl, deeplProBaseUrl),
        LibreEngine(guarded("libre", client), settings),
        LlmEngine(guarded("llm", client), settings),
    )
    val engines: List<TranslationEngine> get() = listOf<TranslationEngine>(mlKit) + online

    private val rateMutex = Mutex()
    private var lastOnlineCall = 0L

    fun engine(id: String): TranslationEngine = engines.firstOrNull { it.id == id } ?: online.first()

    suspend fun targetLanguage(): String = settings.targetLang.get().ifBlank { Locale.getDefault().language.ifBlank { "en" } }

    suspend fun detect(text: String): String? = mlKit.detectLanguage(text)

    private suspend fun endpoints(engineId: String): List<String> {
        val raw = when (engineId) {
            "google" -> "${googleBaseUrl.trimEnd('/')}/translate_a/single"
            "deepl" -> if (settings.deeplKey.get().trim().endsWith(":fx")) {
                "${deeplFreeBaseUrl.trimEnd('/')}/v2/translate"
            } else "${deeplProBaseUrl.trimEnd('/')}/v2/translate"
            "libre" -> settings.libreUrl.get().trim().trimEnd('/') + "/translate"
            "llm" -> settings.llmUrl.get().trim().trimEnd('/') + "/chat/completions"
            else -> return emptyList()
        }
        val url = raw.toHttpUrlOrNull()?.takeIf {
            it.username.isEmpty() && it.password.isEmpty() && isAllowedEndpointUrl(it)
        } ?: throw TranslationException("Invalid cloud translation endpoint", TranslationException.Kind.NOT_CONFIGURED)
        return listOf(url.newBuilder().query(null).fragment(null).build().toString())
    }

    private fun isAllowedEndpointUrl(url: okhttp3.HttpUrl): Boolean {
        if (url.isHttps) return true
        val host = url.host.lowercase(Locale.ROOT)
        return host == "localhost" || host == "127.0.0.1" || host == "::1" || host.startsWith("127.") || host.endsWith(".local")
    }

    suspend fun approve(request: CloudConsentRequest, privacy: TranslationPrivacy) {
        val current = endpoints(request.providerId)
        if (current.isNotEmpty() && request.endpoints == current) consentStore.approve(request.providerId, current, privacy)
    }

    fun revoke(providerId: String) = consentStore.revoke(providerId)

    private fun shieldFor(shield: TextShield?, privacy: TranslationPrivacy): TextShield =
        shield?.withPrivacy(privacy) ?: TextShield(emptyList(), privacy = privacy)

    /** Verifies cloud consent before launching long background translations without hitting remote endpoints. */
    suspend fun preflightConsent(
        text: String,
        from: String? = null,
        to: String? = null,
        engineId: String? = null,
        shield: TextShield? = null,
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val target = to ?: targetLanguage()
        val source = from ?: settings.sourceLang.get().ifBlank { null }
        val chain = resolveChain(engineId)
        for (engine in chain) {
            if (engine.isOffline) return
            val endpoints = endpoints(engine.id)
            if (consentStore.privacy(engine.id, endpoints) != null) return
            if (!engine.isConfigured()) continue
            throw buildConsentRequired(engine, endpoints, clean, source, target, shield)
        }
    }

    private suspend fun resolveChain(engineId: String?): List<TranslationEngine> = if (engineId != null) {
        listOf(engine(engineId))
    } else {
        val onlineEngine = engine(settings.onlineEngine.get())
        when (settings.translationMode.get()) {
            TranslationMode.OFFLINE_ONLY -> listOf(mlKit)
            TranslationMode.ONLINE_ONLY -> listOf(onlineEngine)
            TranslationMode.OFFLINE_FIRST -> listOf(mlKit, onlineEngine)
        }
    }

    private fun buildConsentRequired(
        engine: TranslationEngine,
        endpoints: List<String>,
        clean: String,
        source: String?,
        target: String,
        shield: TextShield?,
    ): CloudConsentRequired {
        val defaultPrivacy = TranslationPrivacy()
        val sampleInput = shieldFor(shield, defaultPrivacy).protect(clean).maskedText
        val alternativeSamples = listOf(
            defaultPrivacy.copy(redactNumbers = true),
            defaultPrivacy.copy(redactLinks = false),
            TranslationPrivacy(redactLinks = false, redactNumbers = true),
        ).associateWith { choice -> shieldFor(shield, choice).protect(clean).maskedText.take(240) }
        return CloudConsentRequired(
            CloudConsentRequest(
                engine.id,
                engine.displayName,
                endpoints,
                source,
                target,
                chunk(sampleInput).size,
                clean.length,
                sampleInput.take(240),
                alternativeSamples,
            ),
        )
    }

    /** Translates [text]. When [engineId] is given that engine is used directly, otherwise the configured mode decides. */
    suspend fun translate(text: String, from: String? = null, to: String? = null, engineId: String? = null, shield: TextShield? = null): TranslationResult {
        val clean = text.trim()
        val target = to ?: targetLanguage()
        val source = from ?: settings.sourceLang.get().ifBlank { null }
        if (clean.isEmpty()) return TranslationResult(text, text, source, target, "none")
        val chain: List<TranslationEngine> = resolveChain(engineId)
        val useCache = settings.translationCache.get()
        var lastError: Throwable? = null
        for (engine in chain) {
            if (useCache && engine.isOffline && shield == null) {
                db.translationCache().get(cacheKey(engine.id, source, target, clean))?.let {
                    return TranslationResult(clean, it.result, source, target, engine.id, fromCache = true)
                }
            }
            val endpoints = if (engine.isOffline) emptyList() else endpoints(engine.id)
            val approved = if (engine.isOffline) null else consentStore.privacy(engine.id, endpoints)
            val activeShield = if (engine.isOffline) shield else shieldFor(shield, approved ?: TranslationPrivacy())
            val shielded = activeShield?.protect(clean)
            val input = shielded?.maskedText ?: clean
            val fingerprint = activeShield?.fingerprint()?.let { it + endpoints.joinToString("|") }
            val key = cacheKey(engine.id, source, target, input, fingerprint)
            if (useCache) db.translationCache().get(key)?.let {
                val restored = if (activeShield != null && shielded != null) activeShield.restore(it.result, shielded) else it.result
                return TranslationResult(clean, restored, source, target, engine.id, fromCache = true)
            }
            if (!engine.isOffline && approved == null) {
                if (!engine.isConfigured()) {
                    if (lastError == null) lastError = TranslationException("Translation engine is not configured", TranslationException.Kind.NOT_CONFIGURED)
                    continue
                }
                throw buildConsentRequired(engine, endpoints, clean, source, target, shield)
            }
            if (!engine.isOffline && !monitor.isOnline) {
                if (lastError == null) lastError = TranslationException("No network", TranslationException.Kind.NO_NETWORK)
                continue
            }
            try {
                val translated = translateChunked(engine, input, source, target)
                if (useCache) db.translationCache().put(TranslationCacheEntity(key, engine.id, input.take(2000), translated, System.currentTimeMillis()))
                val restored = if (activeShield != null && shielded != null) activeShield.restore(translated, shielded) else translated
                return TranslationResult(clean, restored, source, target, engine.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: TranslationException) {
                lastError = e
            } catch (e: Exception) {
                lastError = TranslationException(e.message ?: e.javaClass.simpleName, TranslationException.Kind.SERVER, e)
            }
        }
        throw lastError ?: TranslationException("Translation failed", TranslationException.Kind.SERVER)
    }

    /**
     * Translates a list of paragraphs in batches so multi-text APIs (such as DeepL) send 1 request per batch
     * instead of 1 request per paragraph. Cached items are resolved locally first without hitting the network.
     */
    suspend fun translateBatch(
        texts: List<String>,
        from: String? = null,
        to: String? = null,
        engineId: String? = null,
        shield: TextShield? = null,
    ): List<TranslationResult> {
        if (texts.isEmpty()) return emptyList()
        if (texts.size == 1) return listOf(translate(texts[0], from, to, engineId, shield))
        val target = to ?: targetLanguage()
        val source = from ?: settings.sourceLang.get().ifBlank { null }
        val chain = resolveChain(engineId)
        val useCache = settings.translationCache.get()
        // For engines that don't support native batching (or mixed multi-engine fallback), use batch only on DeepL.
        val primary = chain.firstOrNull()
        if (primary !is DeepLEngine) {
            return texts.map { translate(it, source, target, engineId, shield) }
        }
        val endpoints = endpoints(primary.id)
        val approved = consentStore.privacy(primary.id, endpoints)
        if (approved == null) {
            if (!primary.isConfigured()) {
                return texts.map { translate(it, source, target, engineId, shield) }
            }
            val firstNonBlank = texts.firstOrNull { it.isNotBlank() }?.trim() ?: ""
            throw buildConsentRequired(primary, endpoints, firstNonBlank, source, target, shield)
        }
        if (!monitor.isOnline) {
            return texts.map { translate(it, source, target, engineId, shield) }
        }
        val activeShield = shieldFor(shield, approved)
        val fingerprint = activeShield.fingerprint() + endpoints.joinToString("|")
        val results = arrayOfNulls<TranslationResult>(texts.size)
        data class Pending(val index: Int, val clean: String, val input: String, val key: String, val shielded: app.yomu.domain.translation.ShieldedText)
        val misses = mutableListOf<Pending>()
        for (i in texts.indices) {
            val clean = texts[i].trim()
            if (clean.isEmpty()) {
                results[i] = TranslationResult(texts[i], texts[i], source, target, "none")
                continue
            }
            val shielded = activeShield.protect(clean)
            val input = shielded.maskedText
            val key = cacheKey(primary.id, source, target, input, fingerprint)
            val hit = if (useCache) db.translationCache().get(key) else null
            if (hit != null) {
                results[i] = TranslationResult(clean, activeShield.restore(hit.result, shielded), source, target, primary.id, fromCache = true)
            } else if (input.length > CHUNK) {
                results[i] = translate(clean, source, target, engineId, shield)
            } else {
                misses += Pending(i, clean, input, key, shielded)
            }
        }
        var offset = 0
        while (offset < misses.size) {
            val batch = mutableListOf<Pending>()
            var chars = 0
            while (offset < misses.size && batch.size < MAX_BATCH_ITEMS) {
                val item = misses[offset]
                if (batch.isNotEmpty() && chars + item.input.length > CHUNK) break
                batch += item
                chars += item.input.length
                offset++
            }
            val translated = withRetry(primary) { primary.translateBatch(batch.map { it.input }, source, target) }
            val now = System.currentTimeMillis()
            batch.forEachIndexed { j, pending ->
                val raw = translated[j]
                if (useCache) {
                    db.translationCache().put(TranslationCacheEntity(pending.key, primary.id, pending.input.take(2000), raw, now))
                }
                results[pending.index] = TranslationResult(
                    pending.clean,
                    activeShield.restore(raw, pending.shielded),
                    source,
                    target,
                    primary.id,
                )
            }
        }
        return results.mapIndexed { i, r -> r ?: TranslationResult(texts[i], texts[i], source, target, primary.id) }
    }

    private suspend fun translateChunked(engine: TranslationEngine, text: String, from: String?, to: String): String {
        val chunks = if (text.length <= CHUNK) listOf(text) else chunk(text)
        val parts = ArrayList<String>(chunks.size)
        for (part in chunks) parts += withRetry(engine) { engine.translate(part, from, to) }
        return parts.joinToString(" ")
    }

    private suspend fun <T> withRetry(engine: TranslationEngine, block: suspend () -> T): T {
        var attempt = 0
        while (true) {
            if (!engine.isOffline) {
                rateMutex.withLock {
                    val wait = MIN_INTERVAL_MS - (System.currentTimeMillis() - lastOnlineCall)
                    if (wait > 0) delay(wait)
                    lastOnlineCall = System.currentTimeMillis()
                }
            }
            try {
                return block()
            } catch (e: TranslationException) {
                val retryable = e.kind == TranslationException.Kind.RATE_LIMITED || e.kind == TranslationException.Kind.SERVER
                if (!retryable || attempt >= 2) throw e
                delay(800L shl attempt)
                attempt++
            }
        }
    }

    private fun chunk(text: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        TextTools.sentences(text).forEach { s ->
            if (sb.length + s.length > CHUNK && sb.isNotEmpty()) {
                out += sb.toString()
                sb.clear()
            }
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(s)
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }

    suspend fun clearCache() = db.translationCache().clear()
    fun observeCacheSize() = db.translationCache().observeCount()

    companion object {
        const val CHUNK = 3500
        const val MAX_BATCH_ITEMS = 50
        const val MIN_INTERVAL_MS = 250L

        fun cacheKey(engine: String, from: String?, to: String, text: String, shieldFingerprint: String? = null): String {
            val prefix = if (shieldFingerprint == null) engine else "shield:$shieldFingerprint:$engine"
            val md = MessageDigest.getInstance("SHA-1").digest("$prefix|${from ?: "auto"}|$to|$text".toByteArray())
            return md.joinToString("") { "%02x".format(it) }
        }
    }
}
