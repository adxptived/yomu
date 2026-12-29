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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger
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

    private val rawClient: () -> OkHttpClient = client

    val online: List<TranslationEngine> = listOf(
        GoogleFreeEngine(guarded("google", client), googleBaseUrl),
        DeepLEngine(guarded("deepl", client), settings, deeplFreeBaseUrl, deeplProBaseUrl),
        LibreEngine(guarded("libre", client), settings),
        LlmEngine(guarded("llm", client), settings),
    )
    val engines: List<TranslationEngine> get() = listOf<TranslationEngine>(mlKit) + online

    suspend fun fetchLlmModels(): List<String> =
        (online.firstOrNull { it is LlmEngine } as? LlmEngine)?.fetchModels(rawClient()).orEmpty()

    suspend fun fetchDeepLUsage(): DeepLUsage? =
        (online.firstOrNull { it is DeepLEngine } as? DeepLEngine)?.fetchUsage(rawClient())

    suspend fun translateImageWithLlm(base64Jpeg: String, to: String? = null, from: String? = null): String {
        val llm = online.firstOrNull { it is LlmEngine } as? LlmEngine
            ?: throw TranslationException("LLM engine unavailable", TranslationException.Kind.NOT_CONFIGURED)
        if (!llm.isConfigured()) throw TranslationException("LLM endpoint is not configured", TranslationException.Kind.NOT_CONFIGURED)
        val target = to ?: targetLanguage()
        val endpoints = endpoints(llm.id)
        if (consentStore.privacy(llm.id, endpoints) == null) {
            throw buildConsentRequired(llm, endpoints, "[Manga image]", from, target, null)
        }
        if (!monitor.isOnline) throw TranslationException("No network", TranslationException.Kind.NO_NETWORK)
        return llm.translateImageBase64(base64Jpeg, target, from)
    }

    private val rateMutex = Mutex()
    private var lastOnlineCall = 0L
    private val memCacheLock = Any()
    private val memCache = object : LinkedHashMap<String, String>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 512
    }

    private fun memGet(key: String): String? = synchronized(memCacheLock) { memCache[key] }
    private fun memPut(key: String, value: String) = synchronized(memCacheLock) { memCache[key] = value }

    private suspend fun getCached(key: String): String? {
        memGet(key)?.let { return it }
        val hit = db.translationCache().get(key)?.result ?: return null
        memPut(key, hit)
        return hit
    }

    private suspend fun putCached(key: String, engineId: String, input: String, translated: String, now: Long = System.currentTimeMillis()) {
        memPut(key, translated)
        db.translationCache().put(TranslationCacheEntity(key, engineId, input.take(2000), translated, now))
    }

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
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.startsWith("127.") || host.endsWith(".local") || host.endsWith(".lan")) {
            return true
        }
        // Allow private RFC1918 LAN addresses for self-hosted Ollama / LM Studio / LibreTranslate on home Wi-Fi.
        if (host.startsWith("192.168.") || host.startsWith("10.")) return true
        if (host.startsWith("172.")) {
            val second = host.removePrefix("172.").substringBefore('.').toIntOrNull()
            if (second != null && second in 16..31) return true
        }
        return false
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
            if (engine.isOffline) {
                when (val check = mlKit.checkModels(source, target, clean)) {
                    is MlKitEngine.ModelCheckResult.Ready -> return
                    is MlKitEngine.ModelCheckResult.Missing -> continue
                    is MlKitEngine.ModelCheckResult.CheckFailed -> {
                        // In OFFLINE_ONLY surface the inventory error rather than falsely reporting "ready" (C1).
                        if (chain.size == 1) throw check.cause
                        continue
                    }
                }
            }
            if (!engine.isConfigured()) continue
            val endpoints = runCatching { endpoints(engine.id) }.getOrNull() ?: continue
            if (consentStore.privacy(engine.id, endpoints) != null) return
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
    suspend fun translate(
        text: String,
        from: String? = null,
        to: String? = null,
        engineId: String? = null,
        shield: TextShield? = null,
        context: List<String> = emptyList(),
        bypassCache: Boolean = false,
    ): TranslationResult {
        val clean = text.trim()
        val target = to ?: targetLanguage()
        val source = from ?: settings.sourceLang.get().ifBlank { null }
        if (clean.isEmpty()) return TranslationResult(text, text, source, target, "none")
        val chain: List<TranslationEngine> = resolveChain(engineId)
        val useCache = !bypassCache && settings.translationCache.get()
        val cleanContext = context.map { it.trim() }.filter { it.isNotEmpty() }
        val contextSig = cleanContext.takeIf { it.isNotEmpty() }?.joinToString("\n")
        var lastError: Throwable? = null
        for (engine in chain) {
            if (useCache && engine.isOffline && shield == null && contextSig == null) {
                getCached(cacheKey(engine.id, source, target, clean))?.let {
                    return TranslationResult(clean, it, source, target, engine.id, fromCache = true)
                }
            }
            if (!engine.isOffline && !engine.isConfigured()) {
                if (lastError == null) lastError = TranslationException("Translation engine is not configured", TranslationException.Kind.NOT_CONFIGURED)
                continue
            }
            val endpoints = if (engine.isOffline) {
                emptyList()
            } else {
                try {
                    endpoints(engine.id)
                } catch (e: TranslationException) {
                    if (lastError == null) lastError = e
                    continue
                }
            }
            val approved = if (engine.isOffline) null else consentStore.privacy(engine.id, endpoints)
            val fullShield = if (engine.isOffline) shield else shieldFor(shield, approved ?: TranslationPrivacy())
            val activeShield = if (engine.usesNativeGlossary) fullShield?.privacyOnly() else fullShield
            val glossaryTerms = if (engine.usesNativeGlossary) fullShield?.glossaryPairs.orEmpty() else emptyList()
            val shielded = activeShield?.protect(clean)
            val input = shielded?.maskedText ?: clean
            val baseFp = fullShield?.fingerprint()?.let { it + endpoints.joinToString("|") }
            val fingerprint = if (contextSig != null) "${baseFp.orEmpty()}|ctx:$contextSig" else baseFp
            val key = cacheKey(engine.id, source, target, input, fingerprint)
            if (useCache) getCached(key)?.let {
                val restored = if (activeShield != null && shielded != null) activeShield.restore(it, shielded) else it
                return TranslationResult(clean, restored, source, target, engine.id, fromCache = true)
            }
            if (!engine.isOffline && approved == null) {
                throw buildConsentRequired(engine, endpoints, clean, source, target, shield)
            }
            if (!engine.isOffline && !monitor.isOnline) {
                if (lastError == null) lastError = TranslationException("No network", TranslationException.Kind.NO_NETWORK)
                continue
            }
            try {
                val translated = translateChunked(engine, input, source, target, glossaryTerms, cleanContext)
                val restored = if (activeShield != null && shielded != null) {
                    if (!engine.usesNativeGlossary && !activeShield.markersIntact(translated, shielded) && activeShield.glossaryPairs.isNotEmpty()) {
                        // Engine corrupted glossary tokens: retry with privacy-only shielding so no QZ0ZQ leaks.
                        val fallbackShield = activeShield.privacyOnly()
                        val fallbackShielded = fallbackShield.protect(clean)
                        val fallbackRaw = translateChunked(engine, fallbackShielded.maskedText, source, target, emptyList(), cleanContext)
                        fallbackShield.restore(fallbackRaw, fallbackShielded)
                    } else {
                        activeShield.restore(translated, shielded)
                    }
                } else {
                    translated
                }
                if (settings.translationCache.get()) putCached(key, engine.id, input, translated)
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
     * Translates a list of paragraphs in batches across online engines (DeepL, Google, LibreTranslate, LLM)
     * so chapters, bilingual pages and manga bubbles minimize requests and keep context.
     * Cached items are resolved locally first without hitting the network.
     */
    suspend fun translateBatch(
        texts: List<String>,
        from: String? = null,
        to: String? = null,
        engineId: String? = null,
        shield: TextShield? = null,
        context: List<String> = emptyList(),
        onProgress: (suspend (Int, Int) -> Unit)? = null,
    ): List<TranslationResult> {
        if (texts.isEmpty()) return emptyList()
        if (texts.size == 1) {
            val single = translate(texts[0], from, to, engineId, shield)
            onProgress?.invoke(1, 1)
            return listOf(single)
        }
        val target = to ?: targetLanguage()
        val source = from ?: settings.sourceLang.get().ifBlank { null }
        val chain = resolveChain(engineId)
        val useCache = settings.translationCache.get()
        val first = chain.firstOrNull()
        val primary = when {
            first == null -> null
            !first.isOffline -> first
            first is MlKitEngine && chain.size > 1 &&
                mlKit.checkModels(source, target, texts.firstOrNull { it.isNotBlank() }.orEmpty()) !is MlKitEngine.ModelCheckResult.Ready ->
                chain.firstOrNull { !it.isOffline }
            else -> null
        }
        if (primary == null) {
            if (first is MlKitEngine) {
                return translateBatchOffline(texts, source, target, shield, useCache, onProgress)
            }
            return texts.mapIndexed { idx, t ->
                translate(t, source, target, engineId, shield).also { onProgress?.invoke(idx + 1, texts.size) }
            }
        }
        if (!primary.isConfigured()) {
            return texts.map { translate(it, source, target, engineId, shield) }
        }
        val endpoints = runCatching { endpoints(primary.id) }.getOrNull()
            ?: return texts.map { translate(it, source, target, engineId, shield) }
        val approved = consentStore.privacy(primary.id, endpoints)
        if (approved == null) {
            val firstNonBlank = texts.firstOrNull { it.isNotBlank() }?.trim() ?: ""
            throw buildConsentRequired(primary, endpoints, firstNonBlank, source, target, shield)
        }
        if (!monitor.isOnline) {
            return texts.map { translate(it, source, target, engineId, shield) }
        }
        val fullShield = shieldFor(shield, approved)
        val activeShield = if (primary.usesNativeGlossary) fullShield.privacyOnly() else fullShield
        val glossaryTerms = if (primary.usesNativeGlossary) fullShield.glossaryPairs else emptyList()
        val fingerprint = fullShield.fingerprint() + endpoints.joinToString("|")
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
            val hit = if (useCache) getCached(key) else null
            if (hit != null) {
                results[i] = TranslationResult(clean, activeShield.restore(hit, shielded), source, target, primary.id, fromCache = true)
            } else if (input.length > CHUNK) {
                results[i] = translate(clean, source, target, engineId, shield)
            } else {
                misses += Pending(i, clean, input, key, shielded)
            }
        }
        val maxItems = when (primary) {
            is DeepLEngine -> MAX_BATCH_ITEMS
            is LlmEngine -> 12
            else -> 15
        }
        val maxChars = when (primary) {
            is LlmEngine -> 2800
            else -> CHUNK
        }
        // Deduplicate identical inputs within the chapter so repeated headers/lines are translated once.
        val groupedMisses = LinkedHashMap<String, MutableList<Pending>>()
        for (m in misses) {
            groupedMisses.getOrPut(m.input) { mutableListOf() }.add(m)
        }
        val uniqueMisses = groupedMisses.values.map { it.first() }
        var completed = texts.size - misses.size
        onProgress?.invoke(completed, texts.size)
        var offset = 0
        val rollingContext = context.toMutableList()
        while (offset < uniqueMisses.size) {
            val batch = mutableListOf<Pending>()
            var chars = 0
            while (offset < uniqueMisses.size && batch.size < maxItems) {
                val item = uniqueMisses[offset]
                if (batch.isNotEmpty() && chars + item.input.length > maxChars) break
                batch += item
                chars += item.input.length
                offset++
            }
            val translated = withRetry(primary) {
                primary.translateBatchWithContext(batch.map { it.input }, source, target, rollingContext.takeLast(3), glossaryTerms)
            }
            val now = System.currentTimeMillis()
            batch.forEachIndexed { j, rep ->
                val raw = translated[j]
                if (useCache) {
                    putCached(rep.key, primary.id, rep.input, raw, now)
                }
                val duplicates = groupedMisses[rep.input].orEmpty()
                for (pending in duplicates) {
                    val restored = activeShield.restore(raw, pending.shielded)
                    results[pending.index] = TranslationResult(
                        pending.clean,
                        restored,
                        source,
                        target,
                        primary.id,
                    )
                }
                completed += duplicates.size
                rollingContext += rep.clean
            }
            onProgress?.invoke(completed, texts.size)
        }
        return results.mapIndexed { i, r -> r ?: TranslationResult(texts[i], texts[i], source, target, primary.id) }
    }

    /**
     * Bounded-parallel offline ML Kit batching: resolves settings & language once, deduplicates identical
     * paragraphs, and translates cache misses across up to 4 concurrent native ML Kit workers.
     */
    private suspend fun translateBatchOffline(
        texts: List<String>,
        source: String?,
        target: String,
        shield: TextShield?,
        useCache: Boolean,
        onProgress: (suspend (Int, Int) -> Unit)?,
    ): List<TranslationResult> {
        val sample = texts.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val effectiveSource = source ?: runCatching { mlKit.detectLanguage(sample) }.getOrNull()
        val fingerprint = shield?.fingerprint()
        val results = arrayOfNulls<TranslationResult>(texts.size)
        data class OfflinePending(val index: Int, val clean: String, val input: String, val key: String, val shielded: app.yomu.domain.translation.ShieldedText?)
        val grouped = LinkedHashMap<String, MutableList<OfflinePending>>()
        var cachedCount = 0
        for (i in texts.indices) {
            val clean = texts[i].trim()
            if (clean.isEmpty()) {
                results[i] = TranslationResult(texts[i], texts[i], effectiveSource, target, "none")
                cachedCount++
                continue
            }
            val shielded = shield?.protect(clean)
            val input = shielded?.maskedText ?: clean
            val key = cacheKey(mlKit.id, effectiveSource, target, input, fingerprint)
            val hit = if (useCache) getCached(key) else null
            if (hit != null) {
                val restored = if (shield != null && shielded != null) shield.restore(hit, shielded) else hit
                results[i] = TranslationResult(clean, restored, effectiveSource, target, mlKit.id, fromCache = true)
                cachedCount++
            } else {
                grouped.getOrPut(input) { mutableListOf() }.add(OfflinePending(i, clean, input, key, shielded))
            }
        }
        val completed = AtomicInteger(cachedCount)
        onProgress?.invoke(cachedCount, texts.size)
        if (grouped.isNotEmpty()) {
            val semaphore = Semaphore(4)
            val progressMutex = Mutex()
            coroutineScope {
                grouped.values.map { group ->
                    async(Dispatchers.Default) {
                        semaphore.withPermit {
                            val rep = group.first()
                            val raw = translateChunked(mlKit, rep.input, effectiveSource, target)
                            if (useCache) {
                                putCached(rep.key, mlKit.id, rep.input, raw)
                            }
                            for (p in group) {
                                val restored = if (shield != null && p.shielded != null) shield.restore(raw, p.shielded) else raw
                                results[p.index] = TranslationResult(p.clean, restored, effectiveSource, target, mlKit.id)
                            }
                            val doneNow = completed.addAndGet(group.size)
                            if (onProgress != null) {
                                progressMutex.withLock { onProgress(doneNow, texts.size) }
                            }
                        }
                    }
                }.awaitAll()
            }
        }
        return results.mapIndexed { i, r -> r ?: TranslationResult(texts[i], texts[i], effectiveSource, target, mlKit.id) }
    }

    private suspend fun translateChunked(
        engine: TranslationEngine,
        text: String,
        from: String?,
        to: String,
        glossaryTerms: List<Pair<String, String>> = emptyList(),
        context: List<String> = emptyList(),
    ): String {
        val chunks = if (text.length <= CHUNK) listOf(text) else chunk(text)
        val parts = ArrayList<String>(chunks.size)
        for (part in chunks) {
            parts += withRetry(engine) {
                if ((engine.usesNativeGlossary && glossaryTerms.isNotEmpty()) || context.isNotEmpty()) {
                    engine.translateBatchWithContext(listOf(part), from, to, context, glossaryTerms).first()
                } else {
                    engine.translate(part, from, to)
                }
            }
        }
        return parts.joinToString("\n\n")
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
                val backoffMs = e.retryAfterSeconds?.coerceIn(1L, 15L)?.times(1000L) ?: (800L shl attempt)
                delay(backoffMs)
                attempt++
            }
        }
    }

    private fun chunk(text: String): List<String> {
        val paragraphs = text.split(Regex("\\n{2,}")).map { it.trim() }.filter { it.isNotEmpty() }
        if (paragraphs.isEmpty()) return listOf(text)
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        fun flush() {
            if (sb.isNotEmpty()) {
                out += sb.toString()
                sb.clear()
            }
        }
        for (para in paragraphs) {
            if (para.length > CHUNK) {
                flush()
                TextTools.sentences(para).forEach { s ->
                    if (sb.length + s.length + 1 > CHUNK && sb.isNotEmpty()) flush()
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(s)
                }
                flush()
            } else {
                if (sb.length + para.length + 2 > CHUNK && sb.isNotEmpty()) flush()
                if (sb.isNotEmpty()) sb.append("\n\n")
                sb.append(para)
            }
        }
        flush()
        return out
    }

    /** Quick connectivity check for Settings: translates a short greeting and returns (latencyMs, translatedText). */
    suspend fun testConnection(engineId: String): Pair<Long, String> {
        val eng = engine(engineId)
        val start = System.currentTimeMillis()
        val sample = "Hello, world!"
        val target = targetLanguage().takeUnless { it.equals("en", ignoreCase = true) } ?: "ru"
        val res = translate(sample, from = "en", to = target, engineId = eng.id)
        return (System.currentTimeMillis() - start) to res.translated
    }

    suspend fun clearCache() {
        synchronized(memCacheLock) { memCache.clear() }
        db.translationCache().clear()
    }
    suspend fun clearOcrCache() = db.ocrCache().clear()
    fun observeCacheSize() = db.translationCache().observeCount()

    companion object {
        const val CHUNK = 3500
        const val MAX_BATCH_ITEMS = 50
        const val MIN_INTERVAL_MS = 150L

        fun cacheKey(engine: String, from: String?, to: String, text: String, shieldFingerprint: String? = null): String {
            val prefix = if (shieldFingerprint == null) engine else "shield:$shieldFingerprint:$engine"
            val md = MessageDigest.getInstance("SHA-1").digest("$prefix|${from ?: "auto"}|$to|$text".toByteArray())
            return md.joinToString("") { "%02x".format(it) }
        }
    }
}
