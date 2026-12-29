"""Run both dock variants on the same installed audit19r8 APK, restoring display settings."""
import argparse
import json
import re
import subprocess
import time
from pathlib import Path


def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, encoding="utf-8", errors="replace")


def setting(group, key, value):
    if value == "null":
        adb("shell", "settings", "delete", group, key)
    else:
        adb("shell", "settings", "put", group, key, value)


def measure(folder, hz, name):
    test = "app.yomu.benchmark.ReaderBenchmark#dock" + name
    path = folder / f"{hz}-{name}"
    path.mkdir(parents=True, exist_ok=True)
    with (path / "instrumentation.log").open("w", encoding="utf-8") as log:
        process = subprocess.Popen(["adb", "shell", "am", "instrument", "-w", "-e", "class", test,
                                    "app.yomu.benchmark/androidx.test.runner.AndroidJUnitRunner"],
                                   stdout=log, stderr=subprocess.STDOUT)
        rates = []
        while process.poll() is None:
            time.sleep(3)
            match = re.search(r'Built-in Screen.*?renderFrameRate ([\d.]+)', adb("shell", "dumpsys", "display"))
            if match:
                rates.append(round(float(match.group(1))))
    result = (path / "instrumentation.log").read_text(encoding="utf-8", errors="replace")
    if "OK (1 test)" not in result:
        raise RuntimeError(result[-2000:])
    remote = "/sdcard/Android/media/app.yomu.benchmark/app.yomu.benchmark-benchmarkData.json"
    data = json.loads(adb("shell", "cat", remote))
    (path / "metrics.json").write_text(json.dumps(data, indent=2), encoding="utf-8")
    bench = next(b for b in data["benchmarks"] if b["name"] == "dock" + name)
    metrics = bench["sampledMetrics"]["frameOverrunMs"]
    frames = [f for run in metrics["runs"] for f in run]
    if len(metrics["runs"]) != 10 or not frames:
        raise RuntimeError("Expected ten non-empty measurement passes")
    report = dict(variant=name, targetHz=hz, observedHz=rates, frames=len(frames),
                  p95=metrics["P95"], p99=metrics["P99"],
                  overBudgetPct=100 * sum(f > 0 for f in frames) / len(frames))
    (path / "summary.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(report, flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--hz", type=int, nargs="+", default=[60, 120])
    args = parser.parse_args()
    keys = [("system", "peak_refresh_rate"), ("system", "min_refresh_rate"),
            ("global", "animator_duration_scale")]
    previous = {(g, k): adb("shell", "settings", "get", g, k).strip() for g, k in keys}
    try:
        setting(*keys[2], "1.0")
        for hz in args.hz:
            setting(*keys[0], str(float(hz)))
            setting(*keys[1], str(float(hz)))
            for variant in ("Original", "Animated"):
                measure(args.folder, hz, variant)
    finally:
        for key in reversed(keys):
            setting(*key, previous[key])


if __name__ == "__main__":
    main()
