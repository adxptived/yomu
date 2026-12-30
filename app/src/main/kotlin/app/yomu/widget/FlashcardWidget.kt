package app.yomu.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import app.yomu.AppLockController
import app.yomu.R
import app.yomu.core.datastore.AppSettings
import app.yomu.domain.model.Word
import app.yomu.domain.repository.WordRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import timber.log.Timber
import java.time.LocalDate

/**
 * The "Vocabulary & SRS" home-screen widget: shows due flashcard count, a featured word with
 * inline reveal/hide translation and next-word buttons, plus a 1-tap Review launcher.
 */
class FlashcardWidget : BaseYomuWidgetProvider() {
    override val scope: CoroutineScope get() = FlashcardWidgets.scope
    override fun startObserving(appContext: Context) = FlashcardWidgets.start(appContext)
    override fun stopObserving() = FlashcardWidgets.stop()
    override suspend fun refreshNow(appContext: Context) = FlashcardWidgets.refresh(appContext)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            FlashcardWidgets.ACTION_TOGGLE_REVEAL -> {
                refreshAsync(context) { FlashcardWidgets.toggleReveal(context.applicationContext) }
                return
            }
            FlashcardWidgets.ACTION_NEXT_WORD -> {
                refreshAsync(context) { FlashcardWidgets.nextWord(context.applicationContext) }
                return
            }
        }
        super.onReceive(context, intent)
    }
}

object FlashcardWidgets : KoinComponent {
    const val ACTION_TOGGLE_REVEAL = "app.yomu.widget.ACTION_TOGGLE_REVEAL"
    const val ACTION_NEXT_WORD = "app.yomu.widget.ACTION_NEXT_WORD"
    private const val PREFS = "flashcard_widget"
    private const val KEY_OFFSET = "offset"
    private const val KEY_REVEALED = "revealed"
    private const val DEBOUNCE_MS = 1_500L
    private const val REQUESTS_PER_WIDGET = 6
    private const val COMPACT_WIDTH_DP = 210

    private data class Interaction(val offset: Int, val revealed: Boolean)

    private data class State(
        val word: Word?,
        val totalWords: Int,
        val dueCount: Int,
        val interaction: Interaction,
        val hidden: Boolean,
        val theme: WidgetTheme,
    )

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val interactionFlow = MutableStateFlow(Interaction(0, false))

    internal fun widgetIds(context: Context): IntArray = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, FlashcardWidget::class.java))
    }.getOrDefault(IntArray(0))

    @OptIn(FlowPreview::class)
    @Synchronized
    fun start(context: Context) {
        if (job?.isActive == true || widgetIds(context).isEmpty()) return
        interactionFlow.value = readInteraction(context)
        job = scope.launch {
            observeState(context).debounce(DEBOUNCE_MS).distinctUntilChanged().collectLatest { state ->
                runCatching { render(context, state) }.onFailure { Timber.w(it, "Flashcard widget update failed") }
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
    }

    @Synchronized
    fun toggleReveal(context: Context) {
        val cur = readInteraction(context)
        val updated = cur.copy(revealed = !cur.revealed)
        writeInteraction(context, updated)
        interactionFlow.value = updated
    }

    @Synchronized
    fun nextWord(context: Context) {
        val cur = readInteraction(context)
        val updated = Interaction(offset = cur.offset + 1, revealed = false)
        writeInteraction(context, updated)
        interactionFlow.value = updated
    }

    suspend fun refresh(context: Context) {
        synchronized(this) { interactionFlow.value = readInteraction(context) }
        runCatching { render(context, observeState(context).first()) }
            .onFailure { Timber.w(it, "Flashcard widget update failed") }
    }

    private fun readInteraction(context: Context): Interaction {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Interaction(prefs.getInt(KEY_OFFSET, 0), prefs.getBoolean(KEY_REVEALED, false))
    }

    private fun writeInteraction(context: Context, state: Interaction) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_OFFSET, state.offset)
            .putBoolean(KEY_REVEALED, state.revealed)
            .apply()
    }

    internal fun pickWord(words: List<Word>, now: Long, dayOfEpoch: Long, offset: Int): Word? {
        val valid = words.filter { it.term.isNotBlank() }
        if (valid.isEmpty()) return null
        val due = valid.filter { it.srs.dueAt <= now }.sortedBy { it.srs.dueAt }
        val pool = due.ifEmpty { valid.sortedByDescending { it.createdAt } }
        val index = Math.floorMod(dayOfEpoch + offset.toLong(), pool.size.toLong()).toInt()
        return pool[index]
    }

    private fun observeState(context: Context): Flow<State> {
        val repo = get<WordRepository>()
        val settings = get<AppSettings>()
        val lock = get<AppLockController>()

        val core = combine(
            repo.observeWords(),
            interactionFlow,
            settings.incognito.flow,
            lock.locked,
        ) { words, interaction, incognito, locked ->
            if (incognito || locked != false) return@combine Quad(null, 0, 0, true to interaction)
            val now = System.currentTimeMillis()
            val dueCount = words.count { it.srs.dueAt <= now }
            val chosen = pickWord(words, now, LocalDate.now().toEpochDay(), interaction.offset)
            Quad(chosen, words.size, dueCount, false to interaction)
        }
        return combine(core, WidgetThemes.observe(context, settings)) { quad, theme ->
            State(
                word = quad.word,
                totalWords = quad.total,
                dueCount = quad.due,
                interaction = quad.flags.second,
                hidden = quad.flags.first,
                theme = theme,
            )
        }
    }

    private data class Quad(val word: Word?, val total: Int, val due: Int, val flags: Pair<Boolean, Interaction>)

    // A resize, the initial refresh and a reveal tap may finish out of order.
    @Synchronized
    private fun render(context: Context, state: State) {
        if (state.interaction != interactionFlow.value) return
        val ids = widgetIds(context)
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context)
        ids.forEach { id ->
            manager.updateAppWidget(
                id,
                sizedWidgetViews(manager.getAppWidgetOptions(id)) { width, _ ->
                    val compact = width != null && width < COMPACT_WIDTH_DP
                    views(context, state, id, compact)
                },
            )
        }
    }

    private fun views(context: Context, state: State, widgetId: Int, compact: Boolean): RemoteViews {
        val v = RemoteViews(context.packageName, if (compact) R.layout.widget_flashcard_compact else R.layout.widget_flashcard)
        val theme = state.theme
        v.applyCardBackground(R.id.widget_fc_root, theme)
        v.applyGlassCircle(R.id.widget_fc_icon, theme)
        v.tintIcon(R.id.widget_fc_icon, theme.accent)
        v.tintBackground(R.id.widget_fc_due, theme.accentSurface)
        v.setTextColor(R.id.widget_fc_due, theme.onAccentSurface)
        v.setTextColor(R.id.widget_fc_term, theme.onBackground)
        v.setTextColor(R.id.widget_fc_translation, theme.onBackgroundVariant)
        v.setTextColor(R.id.widget_fc_empty, theme.onBackgroundVariant)

        val openReview = WidgetIntents.openReview(context, widgetId * REQUESTS_PER_WIDGET)
        v.setOnClickPendingIntent(R.id.widget_fc_header, openReview)
        v.setOnClickPendingIntent(R.id.widget_fc_empty, openReview)

        if (!compact) {
            v.applyGlassTile(R.id.widget_fc_empty, theme)
            v.setTextColor(R.id.widget_fc_header_title, theme.onBackground)
            v.applyGlassTile(R.id.widget_fc_card, theme)
            v.applyGlassCircle(R.id.widget_fc_reveal, theme)
            v.tintIcon(R.id.widget_fc_reveal, theme.onBackground)
            v.applyGlassCircle(R.id.widget_fc_next, theme)
            v.tintIcon(R.id.widget_fc_next, theme.onBackground)
            v.setTextColor(R.id.widget_fc_book, theme.onBackgroundVariant)
            v.tintBackground(R.id.widget_fc_review_btn, theme.accentSurface)
            v.setTextColor(R.id.widget_fc_review_btn, theme.onAccentSurface)
            v.setOnClickPendingIntent(R.id.widget_fc_review_btn, openReview)
        } else {
            v.setOnClickPendingIntent(R.id.widget_fc_root, openReview)
        }

        val word = state.word
        if (word == null) {
            v.setViewVisibility(R.id.widget_fc_due, View.GONE)
            v.setViewVisibility(R.id.widget_fc_card, View.GONE)
            v.setViewVisibility(R.id.widget_fc_empty, View.VISIBLE)
            if (!compact) v.setViewVisibility(R.id.widget_fc_actions, View.GONE)
            v.setTextViewText(
                R.id.widget_fc_empty,
                context.getString(if (state.hidden) R.string.widget_privacy_hidden else R.string.widget_flashcard_empty),
            )
            return v
        }

        v.setViewVisibility(R.id.widget_fc_card, View.VISIBLE)
        v.setViewVisibility(R.id.widget_fc_empty, View.GONE)
        if (!compact) v.setViewVisibility(R.id.widget_fc_actions, View.VISIBLE)

        if (state.dueCount > 0 && theme.showBadges) {
            v.setViewVisibility(R.id.widget_fc_due, View.VISIBLE)
            val dueText = if (compact) {
                state.dueCount.toString()
            } else {
                context.getString(R.string.widget_flashcard_due, state.dueCount)
            }
            v.setTextViewText(R.id.widget_fc_due, dueText)
        } else {
            v.setViewVisibility(R.id.widget_fc_due, View.GONE)
        }

        v.setTextViewText(R.id.widget_fc_term, word.term)
        val answer = word.translation?.takeIf { it.isNotBlank() }
            ?: word.definition?.takeIf { it.isNotBlank() }
            ?: word.context?.takeIf { it.isNotBlank() }
            ?: ""

        if (state.interaction.revealed && answer.isNotBlank()) {
            v.setTextViewText(R.id.widget_fc_translation, answer)
            v.setTextColor(R.id.widget_fc_translation, theme.accent)
        } else if (answer.isNotBlank()) {
            v.setTextViewText(R.id.widget_fc_translation, context.getString(R.string.widget_flashcard_tap_reveal))
            v.setTextColor(R.id.widget_fc_translation, theme.onBackgroundVariant)
        } else {
            v.setTextViewText(R.id.widget_fc_translation, word.bookTitle.orEmpty())
        }

        val toggleReveal = PendingIntent.getBroadcast(
            context,
            widgetId * REQUESTS_PER_WIDGET + 1,
            Intent(context, FlashcardWidget::class.java).setAction(ACTION_TOGGLE_REVEAL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        v.setOnClickPendingIntent(R.id.widget_fc_card, toggleReveal)

        if (!compact) {
            v.setOnClickPendingIntent(R.id.widget_fc_reveal, toggleReveal)
            v.setImageViewResource(
                R.id.widget_fc_reveal,
                if (state.interaction.revealed) R.drawable.widget_ic_eye_off else R.drawable.widget_ic_eye,
            )
            v.setContentDescription(
                R.id.widget_fc_reveal,
                context.getString(if (state.interaction.revealed) R.string.widget_flashcard_hide else R.string.widget_flashcard_reveal),
            )
            val nextIntent = PendingIntent.getBroadcast(
                context,
                widgetId * REQUESTS_PER_WIDGET + 2,
                Intent(context, FlashcardWidget::class.java).setAction(ACTION_NEXT_WORD),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            v.setOnClickPendingIntent(R.id.widget_fc_next, nextIntent)
            v.setViewVisibility(R.id.widget_fc_next, if (state.totalWords > 1) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.widget_fc_book, word.bookTitle.orEmpty())
        }
        return v
    }
}
