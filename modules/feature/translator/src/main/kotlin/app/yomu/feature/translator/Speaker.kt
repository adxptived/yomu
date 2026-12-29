package app.yomu.feature.translator

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Small text-to-speech helper used by the translation sheet and the dictionary. */
class Speaker(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: Pair<String, String?>? = null
    private var epoch = 0

    private fun engine(): TextToSpeech = tts ?: run {
        val myEpoch = epoch
        TextToSpeech(appContext) { status -> onInitForEpoch(myEpoch, status) }.also { tts = it }
    }

    override fun onInit(status: Int) {
        onInitForEpoch(epoch, status)
    }

    private fun onInitForEpoch(callEpoch: Int, status: Int) {
        if (callEpoch != epoch || tts == null) return
        ready = status == TextToSpeech.SUCCESS
        val queued = pending
        pending = null
        if (ready && queued != null) speak(queued.first, queued.second)
    }

    fun speak(text: String, lang: String?) {
        val e = engine()
        if (!ready) {
            pending = text to lang
            return
        }
        if (!lang.isNullOrBlank()) {
            val locale = Locale.forLanguageTag(lang)
            if (e.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) e.language = locale
        }
        e.speak(text, TextToSpeech.QUEUE_FLUSH, null, "yomu-say")
    }

    fun stop() {
        pending = null
        tts?.stop()
    }

    fun shutdown() {
        epoch++
        pending = null
        ready = false
        tts?.shutdown()
        tts = null
    }
}

/** Localised language names for ISO codes. */
object Languages {
    fun name(code: String?): String {
        if (code.isNullOrBlank()) return ""
        val l = Locale.forLanguageTag(code)
        return l.getDisplayName(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) }.ifBlank { code }
    }
}
