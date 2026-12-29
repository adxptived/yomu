package app.yomu.domain.translation

data class TranslationPrivacy(val redactLinks: Boolean = true, val redactNumbers: Boolean = false)

/** Exact information shown before sending text to a remote translation provider. */
data class CloudConsentRequest(
    val providerId: String,
    val providerLabel: String,
    val endpoints: List<String>,
    val sourceLang: String?,
    val targetLang: String,
    val segmentCount: Int,
    val characterCount: Int,
    val redactedSample: String,
    private val alternativeSamples: Map<TranslationPrivacy, String> = emptyMap(),
) {
    fun sample(privacy: TranslationPrivacy): String = alternativeSamples[privacy] ?: redactedSample
}

class CloudConsentRequired(val request: CloudConsentRequest) :
    TranslationException("Cloud translation consent is required", Kind.CONSENT_REQUIRED)
