package app.yomu.benchmark

import android.os.Bundle
import android.os.SystemClock
import android.os.Trace
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** Attach to an ongoing SAF import without restarting the process or clearing the fixture. */
@RunWith(AndroidJUnit4::class)
class ImportScrollTest {
    @Test fun scrollDuringImport() {
        val pkg = "app.yomu.reader.audit19r8"
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val progress = Pattern.compile("(?:Importing|Импорт) (\\d+) (?:of|из) 1000:.*", Pattern.DOTALL)
        val config = Configurator.getInstance()
        val previous = config.waitForIdleTimeout
        val start = SystemClock.elapsedRealtime()
        fun count(): Int? {
            check(device.currentPackageName == pkg) { "Lost audit window" }
            val text = try {
                device.findObject(By.text(progress).pkg(pkg))?.text
            } catch (_: StaleObjectException) {
                null
            } ?: return null
            val match = progress.matcher(text)
            return if (match.matches()) match.group(1).toInt() else null
        }
        try {
            config.waitForIdleTimeout = 0
            check(device.displayWidth == 1080 && device.displayHeight == 2340)
            for (target in listOf(300, 450, 600)) {
                var actual = 0
                while (actual < target) {
                    check(SystemClock.elapsedRealtime() - start < 180_000) { "Import progress timeout" }
                    SystemClock.sleep(200)
                    actual = count() ?: continue
                }
                check(actual < target + 50) { "Missed window at $target, observed $actual" }
                val begin = SystemClock.elapsedRealtime() - start
                device.executeShellCommand("dumpsys gfxinfo $pkg reset")
                Trace.beginSection("Yomu.import.$target")
                try {
                    repeat(10) { i ->
                        check(device.currentPackageName == pkg)
                        val y = if (i < 5) 1590 else 590
                        val to = 2180 - y
                        device.executeShellCommand("input swipe 540 $y 540 $to 340")
                        SystemClock.sleep(300)
                    }
                    SystemClock.sleep(700)
                } finally {
                    Trace.endSection()
                }
                val stats = device.executeShellCommand("dumpsys gfxinfo $pkg")
                val end = checkNotNull(count()) { "Import finished during sample" }
                val label = "target=$target actual=$actual end=$end startMs=$begin"
                val summary = stats.lineSequence().filter {
                    it.contains("Janky frames:") || it.contains("Total frames rendered:") ||
                        it.contains("percentile:")
                }.joinToString("\n")
                check(summary.isNotEmpty())
                InstrumentationRegistry.getInstrumentation().sendStatus(
                    2, Bundle().apply { putString("stream", label + "\n" + summary + "\n") },
                )
            }
        } finally {
            config.waitForIdleTimeout = previous
        }
    }
}
