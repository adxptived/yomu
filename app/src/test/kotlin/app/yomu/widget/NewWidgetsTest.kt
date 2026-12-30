package app.yomu.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Looper
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import app.yomu.AppLockController
import app.yomu.R
import app.yomu.core.datastore.AppSettings
import app.yomu.domain.model.SrsState
import app.yomu.domain.model.Word
import app.yomu.domain.repository.WordRepository
import app.yomu.yomuModules
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class NewWidgetsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val settings: AppSettings get() = GlobalContext.get().get()

    @Before
    fun setUp() {
        if (GlobalContext.getOrNull() != null) stopKoin()
        startKoin {
            androidContext(context)
            modules(yomuModules)
        }
    }

    @After
    fun tearDown() {
        FlashcardWidgets.stop()
        QuickActionsWidgets.stop()
        stopKoin()
    }

    @Test
    fun pickWordPrioritizesDueWords() {
        val now = 1_000_000L
        val future = Word(id = 1, term = "future", translation = "будущее", srs = SrsState(dueAt = now + 50_000))
        val due = Word(id = 2, term = "due", translation = "пора", srs = SrsState(dueAt = now - 1_000))

        val picked = FlashcardWidgets.pickWord(listOf(future, due), now = now, dayOfEpoch = 0, offset = 0)
        assertEquals("due", picked?.term)
    }

    @Test
    fun flashcardWidgetRevealsAndHidesTranslation() = runBlocking {
        val words = GlobalContext.get().get<WordRepository>()
        words.save(
            Word(
                term = "komorebi",
                translation = "sunlight through leaves",
                srs = SrsState(dueAt = 0L),
            ),
        )
        val manager = AppWidgetManager.getInstance(context)
        val widgetId = shadowOf(manager).createWidget(FlashcardWidget::class.java, R.layout.widget_flashcard)
        GlobalContext.get().get<AppLockController>().unlock()
        settings.incognito.set(false)

        FlashcardWidgets.refresh(context)
        shadowOf(Looper.getMainLooper()).idle()
        val hiddenTranslation = shadowOf(manager).getViewFor(widgetId)
        assertEquals("komorebi", hiddenTranslation.findViewById<TextView>(R.id.widget_fc_term).text.toString())
        assertEquals(
            context.getString(R.string.widget_flashcard_tap_reveal),
            hiddenTranslation.findViewById<TextView>(R.id.widget_fc_translation).text.toString(),
        )

        FlashcardWidgets.toggleReveal(context)
        FlashcardWidgets.refresh(context)
        shadowOf(Looper.getMainLooper()).idle()
        val revealed = shadowOf(manager).getViewFor(widgetId)
        assertEquals(
            "sunlight through leaves",
            revealed.findViewById<TextView>(R.id.widget_fc_translation).text.toString(),
        )
        FlashcardWidgets.toggleReveal(context)
        FlashcardWidgets.refresh(context)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            context.getString(R.string.widget_flashcard_tap_reveal),
            shadowOf(manager).getViewFor(widgetId).findViewById<TextView>(R.id.widget_fc_translation).text.toString(),
        )
    }

    @Test
    fun quickActionsWidgetRendersAllFourTiles() = runBlocking {
        val manager = AppWidgetManager.getInstance(context)
        val widgetId = shadowOf(manager).createWidget(QuickActionsWidget::class.java, R.layout.widget_hub)
        GlobalContext.get().get<AppLockController>().unlock()

        QuickActionsWidgets.refresh(context)
        shadowOf(Looper.getMainLooper()).idle()
        val view = shadowOf(manager).getViewFor(widgetId)
        assertNotNull(view.findViewById(R.id.widget_hub_continue))
        assertNotNull(view.findViewById(R.id.widget_hub_search))
        assertNotNull(view.findViewById(R.id.widget_hub_updates))
        assertNotNull(view.findViewById(R.id.widget_hub_stats))
    }

    @Test
    fun widgetGraphicsRenderValidBitmaps() {
        val theme = WidgetThemes.resolve(context, "DARK", "YOMU", 0xFF8F7FD6, amoledEnabled = true, dynamicColor = false)
        assertTrue(theme.amoled)
        assertEquals(android.graphics.Color.BLACK, theme.background)

        val bar = WidgetGraphics.progressBar(context, 0.65f, theme)
        assertTrue(bar.width > 0 && bar.height > 0)

        val ring = WidgetGraphics.goalRing(context, 0.8f, theme)
        assertTrue(ring.width > 0 && ring.height > 0)

        val chart = WidgetGraphics.weeklyChart(
            context = context,
            dayFractions = listOf(0.2f, 0.5f, 0.9f, 0f, 0.4f, 0.7f, 1f),
            dayLabels = listOf("M", "T", "W", "T", "F", "S", "S"),
            todayIndex = 6,
            goalFraction = 0.6f,
            theme = theme,
        )
        assertTrue(chart.width > 0 && chart.height > 0)
    }
}
