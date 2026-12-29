# Yomu on-device benchmarks

The module is included only with `-PyomuAudit`. The runner targets
`app.yomu.reader.audit19r8` on a physical Android 10+ phone. Use Android 12+
for FrameTimeline. Run on an unlocked portrait device with a single connected
ADB target. Keep the screen on.

```powershell
./gradlew -PyomuAudit :app:assemblePlanQa :benchmark:assemblePlanQa
python .github/tools/audit/webtoon.py library build/audit/library
adb push build/audit/library /sdcard/Documents/YomuAuditBooks
```

Install the matching ABI APK under `app/build/outputs/apk/planQa/` and the
instrumentation APK under `modules/benchmark/build/outputs/apk/planQa/` with `adb install -r`.
Use a new destination directory for the fixture. Generation requires Pillow
and numpy. Import the folder through SAF into an empty audit library. Wait for
scanning to finish. The folder has 999 different TXT books and YomuGrid.cbz.

Complete onboarding, disable automatic reopening of the last book, use
English or Russian and leave Library as the
startup tab. Use the All collection, display counts and show YomuGrid in
the first viewport. For reader tests configure direct opening, Webtoon,
no auto-scroll and the Settings reader button. Dismiss first-run tips.
For wizardReturns keep the Link / OPDS shortcut visible in Catalog → Sources.

Run individual methods to preserve the prepared library between measurements.
For example, with the previously installed APKs:

```powershell
adb shell am instrument -w -e class 'app.yomu.benchmark.ReaderBenchmark#coldStartup' app.yomu.benchmark/androidx.test.runner.AndroidJUnitRunner
```

| Method | Workload |
|---|---|
| coldStartup, warmStartup | Ten starts each, waiting for Library |
| wizardReturns | Open and return from the source wizard 30 times |
| tabSwitches | Ten rounds through Catalog, Settings and Library |
| libraryScroll | 15 swipes forward and 15 back |
| webtoonScroll | 60 seconds of alternating swipes |
| readerSheet | Open and close reader settings ten times |

Collect the JSON and Perfetto traces at the paths reported by AndroidX
before reinstalling. Record the build revision, display rate, animation scale,
temperature, data set and app settings. Repeat each workload at 0.5× and 1× on
the baseline and candidate. Compare like-for-like runs. Inspect the traces for
input latency and missed deadlines. Verify the intended screens and changes
of selection in a separate visual pass.
