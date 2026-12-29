package app.yomu.benchmark

import android.content.Intent
import android.os.SystemClock
import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

private const val APP = "app.yomu.reader.audit19r8"
private const val LIBRARY = "Library|Библиотека"
private const val CATALOG = "Catalog|Каталог"
private const val SETTINGS = "Settings|Настройки"
private const val ADD = "Link / OPDS|Ссылка / OPDS"
private const val OPDS = "OPDS / Book Catalog|OPDS / Каталог книг"

@RunWith(AndroidJUnit4::class)
class ReaderBenchmark {
    @get:Rule val benchmark = MacrobenchmarkRule()

    @Test fun coldStartup() = startup(StartupMode.COLD)

    @Test fun warmStartup() = startup(StartupMode.WARM)

    @Test fun profiledStartup() = startup(StartupMode.COLD, profile = true)

    private fun compilation(profile: Boolean): CompilationMode = if (profile) {
        CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require, warmupIterations = 0)
    } else {
        CompilationMode.None()
    }

    private fun startup(mode: StartupMode, profile: Boolean = false) = benchmark.measureRepeated(
        packageName = APP,
        metrics = listOf(StartupTimingMetric(), FrameTimingMetric()),
        compilationMode = compilation(profile),
        startupMode = mode,
        iterations = 10,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
        // Wait for a populated collection label and allow the first content frame to be reported.
        node("(?:All|Все)\\s*\\([0-9 ,\\u00a0\\u202f]+\\)")
        device.waitForIdle(1_000)
    }

    private fun journey(
        setup: MacrobenchmarkScope.() -> Unit,
        measure: MacrobenchmarkScope.() -> Unit,
    ) = benchmark.measureRepeated(
        packageName = APP,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.None(),
        iterations = 1,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            node(LIBRARY)
            setup()
        },
        measureBlock = measure,
    )

    @Test fun wizardReturns() = journey({
        tab(CATALOG)
        if (!device.hasObject(By.text(Pattern.compile(ADD)))) {
            node("Sources|Источники").click()
        }
        node(ADD)
    }) {
        repeat(30) {
            node(ADD).click()
            node(OPDS)
            device.pressBack()
            check(device.wait(Until.gone(By.text(Pattern.compile(OPDS))), 3_000))
            node(ADD)
        }
    }

    @Test fun dockOriginal() = dockMotion(true)

    @Test fun dockAnimated() = dockMotion(false)

    private fun dockMotion(baseline: Boolean) = benchmark.measureRepeated(
        packageName = APP,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.None(),
        iterations = 10,
        setupBlock = {
            killProcess()
            startActivityAndWait(Intent(Intent.ACTION_MAIN).apply {
                setClassName(APP, "app.yomu.MainActivity")
                addCategory(Intent.CATEGORY_LAUNCHER)
                putExtra("dockBaseline", baseline)
            })
            node(LIBRARY)
            tab(CATALOG)
            tab(SETTINGS)
            tab(LIBRARY)
        },
    ) {
        tab(CATALOG)
        tab(SETTINGS)
        tab(LIBRARY)
    }

    @Test fun firstCatalog() = catalogJourney(false)

    @Test fun warmCatalog() = catalogJourney(true)

    @Test fun profiledCatalog() = catalogJourney(warm = false, profile = true)

    private fun catalogJourney(warm: Boolean, profile: Boolean = false) {
        val config = Configurator.getInstance()
        val previous = config.waitForIdleTimeout
        try {
            config.waitForIdleTimeout = 0
            benchmark.measureRepeated(
                packageName = APP,
                metrics = listOf(FrameTimingMetric()),
                compilationMode = compilation(profile),
                iterations = 10,
                setupBlock = {
                    killProcess()
                    startActivityAndWait()
                    tab(LIBRARY)
                    if (warm) {
                        tab(CATALOG)
                        tab(LIBRARY)
                    }
                },
            ) {
                if (warm) repeat(4) { tab(CATALOG); tab(LIBRARY) } else tab(CATALOG)
            }
        } finally {
            config.waitForIdleTimeout = previous
        }
    }

    @Test fun tabSwitches() {
        // Live catalog updates can consume the entire lookup deadline in one idle wait.
        val config = Configurator.getInstance()
        val previous = config.waitForIdleTimeout
        try {
            config.waitForIdleTimeout = 0
            journey({ tab(LIBRARY) }) {
                repeat(10) {
                    tab(CATALOG)
                    tab(SETTINGS)
                    tab(LIBRARY)
                }
            }
        } finally {
            config.waitForIdleTimeout = previous
        }
    }

    @Test fun libraryScroll() = journey({
        tab(LIBRARY)
        val all = node("(?:All|Все)\\s*\\([0-9 ,\\u00a0\\u202f]+\\)")
        val online = device.findObject(By.text(Pattern.compile("(?:Online|Онлайн)\\s*\\([0-9]+\\)")))
        val localCount = all.text.filter(Char::isDigit).toInt() -
            (online?.text?.filter(Char::isDigit)?.toIntOrNull() ?: 0)
        check(localCount == 1_000) { "Expected 1000 local books, found $localCount" }
    }) {
        repeat(30) { swipe(up = it < 15) }
    }

    @Test fun webtoonScroll() = journey({ openGrid() }) {
        val deadline = SystemClock.elapsedRealtime() + 60_000
        var i = 0
        while (SystemClock.elapsedRealtime() < deadline) {
            check(device.currentPackageName == APP)
            swipe(up = i++ % 4 < 2)
        }
        check(device.currentPackageName == APP)
        check(!device.hasObject(By.text(Pattern.compile(LIBRARY))))
    }

    @Test fun readerSheet() = journey({ openGrid() }) {
        repeat(10) {
            check(device.currentPackageName == APP)
            if (!device.hasObject(By.desc(Pattern.compile(SETTINGS)))) {
                device.click(device.displayWidth / 2, device.displayHeight / 2)
            }
            node(SETTINGS).click()
            node("Reading mode|Режим чтения")
            device.pressBack()
            device.waitForIdle(500)
        }
    }

    private fun MacrobenchmarkScope.openGrid() {
        tab(LIBRARY)
        // The grid may be below the fold in the 1,000-book fixture.
        node("Search|Поиск").click()
        checkNotNull(device.wait(Until.findObject(By.clazz("android.widget.EditText").pkg(APP)), 5_000))
            .text = "YomuGrid"
        node("YomuGrid(?:\\.cbz)?").click()
        // Library taps can open the details screen or go straight to the reader.
        val read = By.text(Pattern.compile("Read|Читать|Continue|Продолжить")).pkg(APP)
        device.wait(Until.findObject(read), 2_000)?.click()
        check(device.wait(Until.gone(By.text(Pattern.compile(LIBRARY))), 5_000))
        device.waitForIdle(1_000)
    }

    private fun MacrobenchmarkScope.swipe(up: Boolean) {
        val x = device.displayWidth / 2
        val start = device.displayHeight * (if (up) 3 else 1) / 4
        check(device.swipe(x, start, x, device.displayHeight - start, 48))
    }

    private fun MacrobenchmarkScope.tab(label: String) {
        val pattern = Pattern.compile("(?:$label)(?:, .*)?")
        // The selected Compose tab is exposed as selected and non-clickable.
        val bottom = device.displayHeight * 85 / 100
        // Library also has a heading with the tab's label. During the transition the
        // accessibility tree can publish the heading before updating the tab state.
        val destination = when (label) {
            LIBRARY -> By.text(Pattern.compile("(?:All|Все)(?: \\([0-9 ,\\u00a0\\u202f]+\\))?")).pkg(APP)
            SETTINGS -> By.text(Pattern.compile("Appearance|Оформление")).pkg(APP)
            else -> By.text(Pattern.compile("Sources|Источники")).pkg(APP)
        }
        if (device.hasObject(destination) && device.hasObject(By.text(pattern).pkg(APP).selected(true))) return
        val textSelector = By.text(pattern).pkg(APP)
        val descSelector = By.desc(pattern).pkg(APP)
        val deadline = SystemClock.elapsedRealtime() + 10_000
        var center: android.graphics.Point? = null
        while (center == null && SystemClock.elapsedRealtime() < deadline) {
            try {
                center = (device.findObjects(textSelector) + device.findObjects(descSelector))
                    .mapNotNull { runCatching { it.visibleCenter }.getOrNull() }
                    .filter { it.y > bottom }
                    .maxByOrNull { it.y }
            } catch (_: StaleObjectException) {
                // Compose replaced the tab while publishing its label. Resolve again before tapping.
            }
            if (center == null) SystemClock.sleep(50)
        }
        val point = checkNotNull(center) { "Missing bottom tab $label (pkg=${device.currentPackageName})" }
        check(device.currentPackageName == APP && device.click(point.x, point.y))
        check(device.wait(Until.hasObject(destination), 8_000)) { "Missing destination for $label at $point" }
        // Selection changes before the navigation capsule reaches its final width.
        SystemClock.sleep(400)
    }

    private fun MacrobenchmarkScope.node(label: String): UiObject2 {
        val pattern = Pattern.compile(label)
        return device.findObject(By.desc(pattern))
            ?: device.wait(Until.findObject(By.text(pattern)), 3_000)
            ?: device.findObject(By.desc(pattern))
            ?: error("Missing $label in $APP")
    }
}
