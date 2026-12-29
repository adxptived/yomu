"""Attach to an audit import already running on the Mi 9T Pro."""
import argparse
import subprocess
import time
from pathlib import Path

from performance_phone import PACKAGE, RUNNER, SERIAL, adb


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    args = parser.parse_args()
    args.folder.mkdir(parents=True, exist_ok=False)
    adb("forward", "tcp:8022", "tcp:8022")
    subprocess.run(["ssh", "-o", "BatchMode=yes", "phone-usb", "screen-off"], check=True)
    if PACKAGE + "/" not in adb("shell", "dumpsys window | grep mCurrentFocus"):
        parser.error("Open the audit library first")
    stamp = int(time.time())
    trace = f"/data/misc/perfetto-traces/yomu-import-{stamp}.pftrace"
    config = """
    buffers: { size_kb: 32768 fill_policy: RING_BUFFER }
    write_into_file: true
    file_write_period_ms: 1500
    max_file_size_bytes: 268435456
    duration_ms: 195000
    data_sources: { config { name: "android.surfaceflinger.frametimeline" } }
    data_sources: { config { name: "linux.process_stats" process_stats_config { scan_all_processes_on_start: true } } }
    data_sources: { config { name: "linux.ftrace" ftrace_config {
      atrace_categories: "view" atrace_categories: "gfx" atrace_categories: "dalvik"
      atrace_apps: "app.yomu.reader.audit19r8" atrace_apps: "app.yomu.benchmark"
    } } }
    """
    subprocess.run(["adb", "-s", SERIAL, "shell", "perfetto", "--background-wait", "--txt", "-c", "-", "-o", trace],
                   input=config.encode(), check=True, timeout=20)
    start = time.monotonic()
    try:
        output = adb("shell", "am", "instrument", "-w", "-e", "class",
                     "app.yomu.benchmark.ImportScrollTest#scrollDuringImport", RUNNER)
        (args.folder / "import.log").write_text(output, encoding="utf8")
        if "OK (1 test)" not in output or "target=600" not in output:
            raise RuntimeError("Incomplete import run. Inspect import.log")
    finally:
        time.sleep(max(0, 198 - (time.monotonic() - start)))
        adb("pull", trace, str(args.folder / f"import-{stamp}.perfetto-trace"))


if __name__ == "__main__":
    main()
