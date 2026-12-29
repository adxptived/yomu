package app.yomu.data.translation

import android.content.Context
import app.yomu.domain.translation.TranslationPrivacy

/** Device-local consent; system backup rules exclude SharedPreferences and Yomu backups only export AppSettings. */
class TranslationConsentStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("translation-consent-local", Context.MODE_PRIVATE)

    fun privacy(providerId: String, endpoints: List<String>): TranslationPrivacy? {
        val values = prefs.getStringSet("approved:$providerId", null) ?: return null
        if (values.filterNot { it in FLAGS }.toSet() != endpoints.toSet()) return null
        return TranslationPrivacy(redactLinks = LINKS in values, redactNumbers = NUMBERS in values)
    }

    fun approve(providerId: String, endpoints: List<String>, privacy: TranslationPrivacy) {
        val values = endpoints.toMutableSet()
        if (privacy.redactLinks) values += LINKS
        if (privacy.redactNumbers) values += NUMBERS
        prefs.edit().putStringSet("approved:$providerId", values).apply()
    }

    internal fun allowsEndpoint(providerId: String, endpoint: String): Boolean =
        prefs.getStringSet("approved:$providerId", null)?.contains(endpoint) == true

    fun revoke(providerId: String) {
        prefs.edit().remove("approved:$providerId").apply()
    }

    fun approvedProviders(): Set<String> = prefs.all.keys.filter { it.startsWith("approved:") }
        .mapTo(linkedSetOf()) { it.removePrefix("approved:") }

    companion object {
        private const val LINKS = "redact_links"
        private const val NUMBERS = "redact_numbers"
        private val FLAGS = setOf(LINKS, NUMBERS)
    }
}
