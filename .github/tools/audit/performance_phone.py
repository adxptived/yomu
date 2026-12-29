"""Paired audit APK runs on d00a9292. Requires a prepared 1,000-book library."""
import argparse
import hashlib
import json
import re
import subprocess
import time
from pathlib import Path

SERIAL = "d00a9292"
PACKAGE = "app.yomu.reader.audit19r8"
RUNNER = "app.yomu.benchmark/androidx.test.runner.AndroidJUnitRunner"
MEDIA = "/storage/emulated/0/Android/media/app.yomu.benchmark"
SCALES = ("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
METHODS = ("coldStartup", "warmStartup", "firstCatalog", "warmCatalog", "tabSwitches", "libraryScroll")
EXTRA = ("profiledStartup", "profiledCatalog", "wizardReturns", "webtoonScroll", "readerSheet")


def adb(*args):
    return subprocess.check_output(["adb", "-s", SERIAL, *args], text=True, encoding="utf8", errors="replace").strip()


def snapshot(folder, label):
    for service in ("battery", "display", "webviewupdate", "thermalservice", "meminfo " + PACKAGE):
        if service.startswith("meminfo") and not adb("shell", f"pidof {PACKAGE} || true"):
            continue
        result = adb("shell", "dumpsys", *service.split())
        (folder / f"{label}-{service.split()[0]}.txt").write_text(result, encoding="utf8")


def outputs():
    listing = adb("shell", f"cd {MEDIA} && for f in *.json *.perfetto-trace; do "
                  'if [ -f "$f" ]; then stat -c "%n %s %y" "$f"; fi; done')
    return {line.split(" ", 1)[0]: line for line in listing.splitlines()
            if re.match(r"[\w.-]+\.(?:json|perfetto-trace) ", line)}


def measure(folder, method):
    folder.mkdir()
    snapshot(folder, "before")
    adb("shell", "mkdir", "-p", MEDIA)
    before = outputs()
    test = "app.yomu.benchmark.ReaderBenchmark#" + method
    log = adb("shell", "am", "instrument", "-w", "-e", "class", test,
              "-e", "additionalTestOutputDir", MEDIA, "-e", "androidx.benchmark.output.enable", "true", RUNNER)
    (folder / "instrumentation.log").write_text(log, encoding="utf8")
    artifacts = {name for name, stamp in outputs().items() if stamp != before.get(name)}
    traces = {name for name in artifacts if name.startswith("ReaderBenchmark_" + method + "_")}
    for name in sorted(traces | {n for n in artifacts if n.endswith(".json")}):
        adb("pull", MEDIA + "/" + name, str(folder / name))
    snapshot(folder, "after")
    if "OK (1 test)" not in log or not traces:
        raise RuntimeError(f"Missing successful measurement or fresh trace in {folder}")
    if not any(test.split("#")[-1] in row.get("name", "")
               for path in folder.glob("*.json")
               for row in json.loads(path.read_text(encoding="utf8")).get("benchmarks", [])):
        raise RuntimeError(f"No AndroidX JSON in {folder}. Check benchmark output settings.")


def stress(folder):
    # Keep this separate from Macrobenchmark. Only the low-volume ART events are traced.
    folder.mkdir()
    serial = int(time.time())
    trace = f"/data/misc/perfetto-traces/yomu-memory-{serial}.pftrace"
    config = """
    buffers: { size_kb: 16384 fill_policy: RING_BUFFER }
    duration_ms: 920000
    data_sources: { config { name: "linux.process_stats" process_stats_config {
      scan_all_processes_on_start: true proc_stats_poll_ms: 5000
    } } }
    data_sources: { config { name: "linux.ftrace" ftrace_config {
      atrace_categories: "dalvik"
    } } }
    """

    def guard():
        if PACKAGE + "/" not in adb("shell", "dumpsys window | grep mCurrentFocus"):
            raise RuntimeError("Lost foreground audit window")

    def launch():
        adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/app.yomu.MainActivity")
        time.sleep(5)
        guard()

    launch()
    snapshot(folder, "start")
    adb("shell", "dumpsys", "gfxinfo", PACKAGE, "reset")
    subprocess.run(["adb", "-s", SERIAL, "shell", "perfetto", "--background-wait", "--txt", "-c", "-", "-o", trace],
                   input=config.encode(), check=True, timeout=20)
    start = time.monotonic()
    count = 0
    while time.monotonic() - start < 900:
        guard()
        y1, y2 = (1660, 600) if count % 30 < 15 else (600, 1660)
        adb("shell", "input", "swipe", "540", str(y1), "540", str(y2), "550")
        count += 1
    snapshot(folder, "end")
    (folder / "gfxinfo.txt").write_text(adb("shell", "dumpsys", "gfxinfo", PACKAGE), encoding="utf8")
    guard()
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(5)
    launch()
    snapshot(folder, "return")
    time.sleep(max(0, 925 - (time.monotonic() - start)))
    adb("pull", trace, str(folder / "memory.perfetto-trace"))
    (folder / "swipes.txt").write_text(str(count))


def set_scale(key, value):
    if value == "null":
        adb("shell", "settings", "delete", "global", key)
    else:
        adb("shell", "settings", "put", "global", key, value)
    if adb("shell", "settings", "get", "global", key) != value:
        raise RuntimeError(f"Cannot set {key}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--base", type=Path, default=Path("build/audit/base.apk"))
    parser.add_argument("--candidate", type=Path, default=Path("app/build/outputs/apk/planQa/app-arm64-v8a-planQa.apk"))
    parser.add_argument("--suite", type=Path, default=Path("modules/benchmark/build/outputs/apk/planQa/benchmark-planQa.apk"))
    parser.add_argument("--methods", nargs="+", choices=METHODS + EXTRA, default=METHODS)
    parser.add_argument("--scales", nargs="+", choices=("1.0", "0.5"), default=["1.0", "0.5"])
    parser.add_argument("--stress", action="store_true", help="15 minutes of library scrolling per APK after the first pair of scroll tests")
    parser.add_argument("--pairs", type=int, choices=range(1, 11), default=3)
    args = parser.parse_args()
    if args.stress and "libraryScroll" not in args.methods:
        parser.error("--stress requires libraryScroll")
    apks = {"base": args.base, "candidate": args.candidate, "suite": args.suite}
    hashes = {k: hashlib.sha256(path.read_bytes()).hexdigest() for k, path in apks.items()}
    if hashes["candidate"] == hashes["base"]:
        parser.error("Identical APKs")
    args.output.mkdir(parents=True, exist_ok=False)
    (args.output / "sha256.json").write_text(json.dumps(hashes, indent=2))
    if not adb("shell", "pm", "path", PACKAGE).startswith("package:"):
        parser.error("Prepare the audit library first. See modules/benchmark/README.md")
    adb("forward", "tcp:8022", "tcp:8022")
    subprocess.run(["ssh", "-o", "BatchMode=yes", "phone-usb", "screen-off"], check=True)
    previous = {k: adb("shell", "settings", "get", "global", k) for k in SCALES}
    (args.output / "original-settings.json").write_text(json.dumps(previous, indent=2))
    try:
        adb("install", "-r", str(args.suite))
        for scale in args.scales:
            for key in SCALES:
                set_scale(key, scale)
            for pair in range(args.pairs):
                order = ("base", "candidate") if pair % 2 == 0 else ("candidate", "base")
                for variant in order:
                    folder = args.output / f"{scale}x-{pair+1}-{variant}"
                    folder.mkdir()
                    adb("install", "-r", str(apks[variant]))
                    for method in args.methods:
                        print(folder, method, flush=True)
                        time.sleep(5)
                        measure(folder / method, method)
                        if args.stress and method == "libraryScroll" and pair == 0 and scale == args.scales[0]:
                            stress(folder / "stress")
    finally:
        failed = []
        for key, value in previous.items():
            try:
                set_scale(key, value)
            except (RuntimeError, subprocess.CalledProcessError):
                failed.append(key)
        if failed:
            raise RuntimeError(f"Restore {failed} from original-settings.json")


if __name__ == "__main__":
    main()
