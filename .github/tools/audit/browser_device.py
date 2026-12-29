"""CPH2645, isolated QA only. Start at the fixture's Catalog page or use suite from the wizard."""
import argparse
import os
import re
import subprocess
import time
from pathlib import Path

PACKAGE = "app.yomu.reader.audit19r8"
ADB = Path(os.environ["ANDROID_SDK_ROOT"]) / "platform-tools/adb.exe"
TRACE = "/data/misc/perfetto-traces/yomu19.pftrace"


def adb(*args):
    return subprocess.check_output([ADB, *args], timeout=90)


def shell(cmd):
    return adb("shell", cmd).decode().strip()


def guard():
    for _ in range(3):
        if PACKAGE + "/" in shell("dumpsys window | grep mCurrentFocus"):
            return
        time.sleep(0.25)
    raise RuntimeError("QA window lost focus")


def gesture(command, delay=0):
    guard()
    shell("input " + command)
    time.sleep(delay)


def scroll(out):
    config = f"""
    # Drain to disk periodically. A single 64 MiB ring lost the first 23 s on CPH2645.
    buffers: {{ size_kb: 32768 fill_policy: RING_BUFFER }}
    write_into_file: true
    file_write_period_ms: 2000
    max_file_size_bytes: 268435456
    duration_ms: 65000
    data_sources: {{ config {{ name: "android.surfaceflinger.frametimeline" }} }}
    data_sources: {{ config {{ name: "linux.process_stats" process_stats_config {{ scan_all_processes_on_start: true }} }} }}
    data_sources: {{ config {{ name: "linux.ftrace" ftrace_config {{
      atrace_categories: "gfx" atrace_categories: "view" atrace_categories: "input"
      atrace_apps: "{PACKAGE}" ftrace_events: "sched/sched_switch"
    }} }} }}
    """
    guard()
    shell(f"dumpsys gfxinfo {PACKAGE} reset")
    subprocess.run([ADB, "shell", "perfetto", "--background-wait", "--txt", "-c", "-", "-o", TRACE],
                   input=config.encode(), check=True, timeout=15)
    start = time.monotonic()
    count = 0
    while time.monotonic() - start < 60:
        y1, y2 = (1700, 600) if count % 10 < 5 else (600, 1700)
        gesture(f"swipe 540 {y1} 540 {y2} 670")
        count += 1
    print(count, "swipes", flush=True)
    (out / "frames.txt").write_text(shell(f"dumpsys gfxinfo {PACKAGE} framestats"))
    time.sleep(6)
    adb("pull", TRACE, str(out / "scroll.pftrace"))
    (out / "swipes.txt").write_text(str(count))


def save_memory(out, label):
    (out / f"{label}.txt").write_text(shell(f"dumpsys meminfo {PACKAGE}"))


def toolbar(out):
    """Check the unobstructed gaps around the controls against the fixture's yellow header."""
    from io import BytesIO
    from PIL import Image

    guard()
    image = Image.open(BytesIO(adb("exec-out", "screencap", "-p"))).convert("RGB")
    guard()
    if image.size != (1080, 2376):
        raise RuntimeError("Expected the CPH2645 portrait display")
    image.save(out / "toolbar.png")
    # One strip between the status bar and controls, one below the controls.
    for y in (125, 269):
        colors = [image.getpixel((x, y)) for x in range(30, 790)]
        visible = sum(r > 225 and 165 < g < 230 and b < 105 for r, g, b in colors)
        print(y, visible, "of", len(colors), "pixels show the header")
        if visible < len(colors) * 0.9:
            raise RuntimeError("The floating toolbar obscures the fixture")


def cycles(out, from_wizard=False):
    pid = int(shell("pidof " + PACKAGE))
    # The device's log ring may wrap between opening the catalog and coming back.
    with (out / "browser.log").open("wb") as stream:
        logger = subprocess.Popen([ADB, "logcat", f"--pid={pid}", "-s", "YomuBrowser:D"], stdout=stream)
        try:
            if from_wizard:
                gesture("tap 530 605", 2)
                toolbar(out)
            run_cycles(out, pid)
        finally:
            logger.terminate()
            logger.wait(timeout=10)


def run_cycles(out, pid):
    save_memory(out, "warm")
    for i in range(20):
        if i:
            gesture("tap 530 605", 1.7)
        gesture("swipe 540 1550 540 850 650", 0.8)
        gesture("tap 130 355", 1.8)
        if "tcp:18731 tcp:18731" not in adb("reverse", "--list").decode():
            raise RuntimeError("Lost ADB reverse to browser_fixture.py")
        gesture("keyevent BACK", 1.7)
        guard()
        log = (out / "browser.log").read_text(encoding="utf8", errors="replace")
        instance = re.findall(r"id=(\d+) start ", log)[-1]
        events = [line for line in log.splitlines() if f"id={instance} " in line]
        (out / f"cycle-{i}.log").write_text("\n".join(events))
        if not any("finish " in e and "back=true" in e for e in events):
            raise RuntimeError("Chapter did not open")
        if "forward=true" not in events[-1]:
            raise RuntimeError("Back did not restore catalog")
        sizes = {re.search(r"x=.+? h=\d+", line)[0] for line in events if "layout " not in line}
        if len(sizes) != 1:
            raise RuntimeError(f"Viewport moved: {sizes}")
        # History flags may still describe the previous entry at onPageStarted.
        starts = [line for line in events if "start " in line]
        if len(starts) < 3:
            raise RuntimeError("Expected catalog, chapter and return")
        before = starts[-2]
        after = next(line for line in reversed(events) if "settled " in line and "forward=true" in line)
        positions = [int(re.search(r"scroll=(\d+)", line)[1]) for line in (before, after)]
        if positions[0] == 0 or abs(positions[1] - positions[0]) > 8 * 408 / 160:
            raise RuntimeError(f"Unexpected scroll restoration: {positions}")
        gesture("tap 86 197", 0.8)
        release = next((line for line in shell(f"logcat -d --pid={pid} -s YomuBrowser:D").splitlines()
                        if f"id={instance} release " in line), None)
        if release is None:
            raise RuntimeError("WebView not released")
        with (out / f"cycle-{i}.log").open("a") as stream:
            stream.write("\n" + release + "\n")
        print(i + 1, events[-1], flush=True)
    save_memory(out, "closed")
    time.sleep(20)
    save_memory(out, "settled")


def suite(out):
    """Start with a browser challenge from browser_fixture.py in the English wizard."""
    import xml.etree.ElementTree as ET

    if "tcp:18731 tcp:18731" not in adb("reverse", "--list").decode():
        raise RuntimeError("Missing ADB reverse to browser_fixture.py")
    if shell("getprop log.tag.YomuBrowser") != "DEBUG":
        raise RuntimeError("Enable debug tracing for YomuBrowser")
    guard()
    hierarchy = adb("shell", "-tt", "uiautomator dump /dev/tty").decode()
    root = ET.fromstring(hierarchy.split("</hierarchy>")[0] + "</hierarchy>")
    button = next(node for node in root.iter("node") if node.get("package") == PACKAGE
                  and node.get("text") == "Open in the browser")
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", button.get("bounds")))
    if not (x1 <= 530 <= x2 and y1 <= 605 <= y2):
        raise RuntimeError("Unexpected wizard layout")
    gesture("tap 530 605", 2)
    toolbar(out)
    scroll(out)
    gesture("tap 86 197", 1)
    cycles(out, from_wizard=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    modes = {"scroll": scroll, "cycles": cycles, "toolbar": toolbar, "suite": suite}
    parser.add_argument("mode", choices=modes)
    parser.add_argument("--debug", action="store_true")
    parser.add_argument("out", type=Path)
    args = parser.parse_args()
    if args.debug:
        PACKAGE = "app.yomu.reader.audit19debug"
    args.out.mkdir(exist_ok=True, parents=True)
    guard()
    modes[args.mode](args.out)
