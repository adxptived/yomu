package app.yomu.domain.translation

enum class TranslationMode { OFFLINE_ONLY, ONLINE_ONLY, OFFLINE_FIRST }

/** A translation backend. Implementations: ML Kit (offline), Google, DeepL, LibreTranslate, LLM endpoint. */
interface TranslationEngine {
    val id: String
    val displayName: String
    val isOffline: Boolean

    /** True when the engine accepts glossary pairs natively (e.g. via LLM prompt) instead of token shielding. */
    val usesNativeGlossary: Boolean get() = false

    /** [from] null means auto-detect. */
    suspend fun translate(text: String, from: String?, to: String): String

    /** Translates a batch of paragraphs; engines that support native multi-text requests override this. */
    suspend fun translateBatch(texts: List<String>, from: String?, to: String): List<String> =
        texts.map { translate(it, from, to) }

    /** Translates a batch with optional preceding context and native glossary pairs. */
    suspend fun translateBatchWithContext(
        texts: List<String>,
        from: String?,
        to: String,
        context: List<String> = emptyList(),
        glossaryTerms: List<Pair<String, String>> = emptyList(),
    ): List<String> = translateBatch(texts, from, to)

    suspend fun detectLanguage(text: String): String?
    suspend fun supportedLanguages(): List<String>

    /** False when the engine needs configuration (API key, address) that is missing. */
    suspend fun isConfigured(): Boolean = true
}

data class TranslationResult(
    val source: String,
    val translated: String,
    val from: String?,
    val to: String,
    val engineId: String,
    val fromCache: Boolean = false,
)

open class TranslationException(
    message: String,
    val kind: Kind,
    cause: Throwable? = null,
    val retryAfterSeconds: Long? = null,
) : Exception(message, cause) {
    enum class Kind { NO_NETWORK, NOT_CONFIGURED, MODEL_MISSING, MODEL_CHECK_FAILED, RATE_LIMITED, QUOTA_EXCEEDED, SERVER, UNSUPPORTED_LANGUAGE, CONSENT_REQUIRED }
}

/** Languages offered in pickers (ISO 639-1). Engines may support more. */
val CommonLanguages = listOf(
    "en", "ru", "uk", "be", "de", "fr", "es", "it", "pt", "pl", "cs", "nl", "sv", "fi", "tr", "ar", "he",
    "hi", "ja", "zh", "ko", "vi", "id", "th", "el", "hu", "ro", "bg", "kk",
)
