package app.yomu.feature.reader

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import app.yomu.domain.reader.TtsRule
import app.yomu.domain.reader.TtsRules
import app.yomu.domain.reader.TtsVoiceSlots
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Text-to-speech queue for the reader. Sentences are queued with their index as utterance id so the
 * reader can highlight the sentence being spoken. Long sentences are split to the engine's input limit and
 * every rejected `speak` call is accounted for, so the reader is never left in a "playing" state that is not real.
 */
class ReaderTts(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ready = false
    private var queue: List<String> = emptyList()
    private var index = 0
    private var voiceSample = false
    private var compiledRules: List<TtsRules.CompiledRule> = emptyList()
    private var pendingStart: (() -> Unit)? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing

    private val _voices = MutableStateFlow<List<Voice>>(emptyList())

    /** Voices of the current language; empty until the engine has started (see [prepareVoices]). */
    val voices: StateFlow<List<Voice>> = _voices

    /** Invalidates callbacks of a queue the user has already paused, stopped or replaced. */
    private var generation = 0

    /** Chunks accepted by the engine and not finished or failed yet. */
    private var pending = 0
    private var nextToQueue = 0
    private var consecutiveErrors = 0
    private var initEpoch = 0
    private var cachedEngineVoices: List<Voice>? = null
    /** Character offset of the word currently being spoken inside [queue][index], for live mid-sentence tuning. */
    private var spokenCharOffset = 0
    private var activeSentenceOffset = 0

    private val initWaitersLock = Any()
    private val initWaiters = mutableListOf<(Boolean) -> Unit>()

    var onSentence: ((Int) -> Unit)? = null
    var onQueueFinished: (() -> Unit)? = null
    var onError: (() -> Unit)? = null

    var speed = 1f
    var pitch = 1f
    var voiceName: String? = null
    var languageVoices: Map<String, List<String>> = emptyMap()
    var language: String? = null
        set(value) {
            field = value
            if (ready) _voices.value = queryVoices()
        }

    private fun createEngine() {
        if (tts != null) return
        val epoch = ++initEpoch
        tts = TextToSpeech(appContext) { status -> onInit(epoch, status == TextToSpeech.SUCCESS) }
    }

    private fun onInit(epoch: Int, success: Boolean) {
        main.post {
            if (epoch != initEpoch || tts == null) return@post
            try {
                if (success) {
                    tts?.setOnUtteranceProgressListener(listener)
                    ready = true
                    cachedEngineVoices = runCatching { tts?.voices.orEmpty().toList() }.getOrNull()
                    _voices.value = queryVoices()
                    pendingStart?.let { runCatching(it) }
                } else {
                    ready = false
                    // A paused or stopped start must not speak; a failed engine is dropped so a later attempt can retry.
                    tts?.shutdown()
                    tts = null
                    cachedEngineVoices = null
                    _playing.value = false
                    onError?.invoke()
                }
            } finally {
                pendingStart = null
                drainInitWaiters(success)
            }
        }
    }

    private fun drainInitWaiters(result: Boolean) {
        val waiters = synchronized(initWaitersLock) {
            initWaiters.toList().also { initWaiters.clear() }
        }
        waiters.forEach { waiter -> runCatching { waiter(result) } }
    }

    /** Starts the engine and runs [onReady] once it is available (immediately when it already is). */
    private fun engine(onReady: () -> Unit) {
        if (tts != null && ready) {
            onReady()
            return
        }
        pendingStart = onReady
        createEngine()
    }

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            val id = parse(utteranceId) ?: return
            main.post {
                if (id.generation != generation) return@post
                consecutiveErrors = 0
                if (index != id.index) {
                    spokenCharOffset = 0
                    activeSentenceOffset = 0
                }
                index = id.index
                if (!voiceSample) onSentence?.invoke(id.index)
            }
        }

        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
            val id = parse(utteranceId) ?: return
            main.post {
                if (id.generation != generation || id.index != index) return@post
                spokenCharOffset = (activeSentenceOffset + start).coerceAtLeast(0)
            }
        }

        override fun onDone(utteranceId: String?) {
            val id = parse(utteranceId) ?: return
            main.post {
                if (id.generation != generation) return@post
                index = id.index
                pending = (pending - 1).coerceAtLeast(0)
                if (_playing.value && !voiceSample && nextToQueue < queue.size) {
                    fillWindow(generation)
                }
                if (pending == 0 && _playing.value && (voiceSample || nextToQueue >= queue.size)) {
                    if (voiceSample) stop() else onQueueFinished?.invoke()
                }
            }
        }

        @Suppress("OVERRIDE_DEPRECATION") // abstract in UtteranceProgressListener; its default onError(String, Int) delegates here
        override fun onError(utteranceId: String?) {
            val id = parse(utteranceId) ?: return
            main.post {
                if (id.generation != generation) return@post
                pending = (pending - 1).coerceAtLeast(0)
                consecutiveErrors++
                val tooManyErrors = consecutiveErrors >= MAX_CONSECUTIVE_ERRORS
                if (tooManyErrors) {
                    _playing.value = false
                    onError?.invoke()
                    return@post
                }
                if (!_playing.value || id.generation != generation) return@post
                if (!voiceSample && nextToQueue < queue.size) {
                    fillWindow(generation)
                }
                if (pending == 0) {
                    _playing.value = false
                    onError?.invoke()
                }
            }
        }

        override fun onStop(utteranceId: String?, interrupted: Boolean) = Unit
    }

    private suspend fun ensureEngineReady(): Boolean {
        if (tts != null && ready) return true
        return suspendCancellableCoroutine { cont ->
            val waiter: (Boolean) -> Unit = { success -> if (cont.isActive) cont.resume(success) }
            synchronized(initWaitersLock) {
                if (tts != null && ready) {
                    if (cont.isActive) cont.resume(true)
                    return@suspendCancellableCoroutine
                }
                initWaiters += waiter
            }
            cont.invokeOnCancellation {
                synchronized(initWaitersLock) { initWaiters.remove(waiter) }
            }
            createEngine()
        }
    }

    /**
     * Starts the engine for the voice picker: a book screen shows the list before anything is played. The voices
     * arrive through [voices] (and the returned list), also when they were not available yet.
     */
    suspend fun prepareVoices(): List<Voice> = if (ensureEngineReady()) queryVoices() else emptyList()

    /** Starts the engine if needed and returns all installed voices across all languages. */
    suspend fun prepareAllVoices(): List<Voice> {
        if (!ensureEngineReady()) return emptyList()
        return runCatching {
            tts?.voices.orEmpty().sortedWith(compareBy({ it.locale.language }, { it.name }))
        }.getOrDefault(emptyList())
    }

    fun voicesForLanguage(lang: String?): List<Voice> = runCatching {
        val normalized = lang?.let { Locale.forLanguageTag(it).language }?.takeIf(String::isNotBlank)
        tts?.voices.orEmpty()
            .filter { normalized == null || it.locale.language == normalized }
            .sortedBy { it.name }
    }.getOrDefault(emptyList())

    fun resolveEffectiveVoice(available: Collection<Voice> = tts?.voices.orEmpty()): String? =
        TtsVoiceSlots.resolveVoice(languageVoices, language, available.mapTo(HashSet()) { it.name }, voiceName)

    private fun queryVoices(): List<Voice> = voicesForLanguage(language)

    /** Speaks a short sample with the current speed, pitch and voice, without reader navigation callbacks. */
    fun speakSample(text: String) {
        stop()
        voiceSample = true
        queue = listOf(text)
        index = 0
        generation++
        _playing.value = true
        engine { speakFrom(0) }
    }

    fun setRules(rules: List<TtsRule>) {
        compiledRules = TtsRules.compileAll(rules)
    }

    /** Speaks [sentences] starting at [from]. */
    fun play(sentences: List<String>, from: Int = 0) {
        voiceSample = false
        queue = sentences
        index = from.coerceIn(0, (sentences.size - 1).coerceAtLeast(0))
        spokenCharOffset = 0
        activeSentenceOffset = 0
        generation++
        _playing.value = true
        engine { speakFrom(index) }
    }

    private fun speakFrom(start: Int, charOffsetInFirst: Int = 0) {
        val e = tts ?: run {
            // No engine: do not leave the reader in a "playing" state.
            _playing.value = false
            onError?.invoke()
            return
        }
        e.stop()
        e.setSpeechRate(speed)
        e.setPitch(pitch)
        language?.let { l ->
            val loc = Locale.forLanguageTag(l)
            if (e.isLanguageAvailable(loc) >= TextToSpeech.LANG_AVAILABLE) e.language = loc
        }
        val voicesList = cachedEngineVoices ?: runCatching { e.voices.orEmpty().toList() }.getOrDefault(emptyList()).also {
            cachedEngineVoices = it
        }
        val chosenVoice = resolveEffectiveVoice(voicesList)
        chosenVoice?.let { v -> voicesList.firstOrNull { it.name == v }?.let { e.voice = it } }
        if (queue.isEmpty()) {
            _playing.value = false
            main.post { onQueueFinished?.invoke() }
            return
        }
        val gen = generation
        pending = 0
        consecutiveErrors = 0
        nextToQueue = start.coerceIn(0, queue.size)
        val rejected = fillWindow(gen, charOffsetInFirst)
        // Nothing was accepted: no callback will come, so the reader must be told right here.
        if (pending == 0 && nextToQueue >= queue.size) {
            _playing.value = false
            if (rejected) onError?.invoke()
            else if (voiceSample) stop()
            else main.post { if (generation == gen) onQueueFinished?.invoke() }
        }
    }

    private fun fillWindow(gen: Int, charOffsetInFirst: Int = 0): Boolean {
        val e = tts ?: return false
        val limit = TextToSpeech.getMaxSpeechInputLength()
        var queuedSentences = 0
        var rejected = false
        var firstOffset = charOffsetInFirst
        while (nextToQueue < queue.size && queuedSentences < QUEUE_WINDOW) {
            val i = nextToQueue++
            val prepared = TtsRules.applyCompiled(queue[i], compiledRules)
            if (prepared.skipped || prepared.text.isBlank()) {
                firstOffset = 0
                continue
            }
            val effectiveText = if (firstOffset > 0 && firstOffset < prepared.text.length) {
                val safeStart = snapToWordStart(prepared.text, firstOffset)
                activeSentenceOffset = safeStart
                firstOffset = 0
                prepared.text.substring(safeStart)
            } else {
                firstOffset = 0
                prepared.text
            }
            var acceptedAny = false
            chunks(effectiveText, limit).forEachIndexed { part, text ->
                if (e.speak(text, TextToSpeech.QUEUE_ADD, Bundle(), utteranceId(gen, i, part)) == TextToSpeech.SUCCESS) {
                    pending++
                    acceptedAny = true
                } else {
                    rejected = true
                }
            }
            if (acceptedAny) queuedSentences++
        }
        return rejected
    }

    internal fun snapToWordStart(text: String, offset: Int): Int {
        var pos = offset.coerceIn(0, text.length)
        while (pos > 0 && !text[pos - 1].isWhitespace()) pos--
        return pos
    }

    fun seekSentence(delta: Int) {
        if (voiceSample || queue.isEmpty()) return
        val next = (index + delta).coerceIn(queue.indices)
        if (next == index) return
        index = next
        spokenCharOffset = 0
        activeSentenceOffset = 0
        if (_playing.value) restartCurrent(fromWord = false) else onSentence?.invoke(next)
    }

    fun pause() {
        generation++
        pendingStart = null
        pending = 0
        _playing.value = false
        tts?.stop()
    }

    fun resume() {
        if (queue.isEmpty()) return
        generation++
        _playing.value = true
        val resumeOffset = spokenCharOffset
        engine { speakFrom(index, charOffsetInFirst = resumeOffset) }
    }

    /** Re-applies speed/pitch/voice to the rest of the queue, resuming mid-sentence from the last spoken word. */
    fun restartCurrent(fromWord: Boolean = true) {
        if (!_playing.value) return
        generation++
        val offset = if (fromWord) spokenCharOffset else 0
        if (!fromWord) {
            spokenCharOffset = 0
            activeSentenceOffset = 0
        }
        engine { speakFrom(index, charOffsetInFirst = offset) }
    }

    fun stop() {
        generation++
        voiceSample = false
        pendingStart = null
        pending = 0
        spokenCharOffset = 0
        activeSentenceOffset = 0
        _playing.value = false
        queue = emptyList()
        tts?.stop()
    }

    fun shutdown() {
        generation++
        initEpoch++
        voiceSample = false
        pendingStart = null
        pending = 0
        nextToQueue = 0
        consecutiveErrors = 0
        queue = emptyList()
        _playing.value = false
        tts?.stop()
        tts?.shutdown()
        tts = null
        cachedEngineVoices = null
        ready = false
        _voices.value = emptyList()
        drainInitWaiters(false)
    }

    private companion object {
        const val QUEUE_WINDOW = 8
        const val MAX_CONSECUTIVE_ERRORS = 5
    }

    private class Utterance(val generation: Int, val index: Int)

    private fun utteranceId(generation: Int, index: Int, part: Int) = "$generation|$index|$part"

    private fun parse(id: String?): Utterance? {
        if (id.isNullOrBlank()) return null
        val parts = id.split('|')
        if (parts.size != 3) return null
        return Utterance(parts[0].toIntOrNull() ?: return null, parts[1].toIntOrNull() ?: return null)
    }

    /** Splits [text] into pieces the engine accepts, preferring a word boundary. */
    private fun chunks(text: String, limit: Int): List<String> {
        if (limit <= 0 || text.length <= limit) return listOf(text)
        val out = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            var end = minOf(start + limit, text.length)
            if (end < text.length) {
                val space = text.lastIndexOf(' ', end - 1)
                if (space > start + limit / 2) end = space + 1
            }
            out += text.substring(start, end)
            start = end
        }
        return out
    }
}
