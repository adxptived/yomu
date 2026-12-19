"""Check an isolated English Yomu debug build on an emulator, without clearing data."""
import argparse
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "app.yomu.reader.audit19debug"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("serial", help="emulator-NNNN from adb devices")
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    if not re.fullmatch(r"emulator-\d+", args.serial):
        parser.error("Select an Android emulator")

    def adb(*command):
        return subprocess.check_output(["adb", "-s", args.serial, *command], timeout=60)

    def shell(*command):
        return adb("shell", *command).decode().strip()

    if shell("getprop", "ro.kernel.qemu") != "1":
        parser.error("Android emulator required")
    args.output.mkdir(exist_ok=True, parents=True)
    shell("am", "start", "-n", PACKAGE + "/app.yomu.MainActivity")

    def snapshot(name):
        if PACKAGE + "/" not in shell("dumpsys window | grep mCurrentFocus"):
            raise RuntimeError("QA app lost focus")
        (args.output / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))
        print(name, flush=True)

    def find(*labels, tab=False):
        deadline = time.monotonic() + 45
        while time.monotonic() < deadline:
            time.sleep(1)
            try:
                xml = shell(
                    'f=$(mktemp /data/local/tmp/yomu-ui.XXXXXX) || exit 1; '
                    'trap \'rm -f "$f"\' EXIT; '
                    'uiautomator dump "$f" >/dev/null && cat "$f"'
                )
            except subprocess.CalledProcessError as error:
                if error.returncode != 137:
                    raise
                continue
            if "</hierarchy>" not in xml:
                continue
            root = ET.fromstring(xml[xml.index("<hierarchy"):xml.index("</hierarchy>") + len("</hierarchy>")])
            for node in reversed(list(root.iter("node"))):
                if node.get("package") != PACKAGE:
                    continue
                label = node.get("text", "")
                if tab:
                    label = label.removesuffix(", new")
                if label not in labels and node.get("content-desc") not in labels:
                    continue
                # Compose exposes selected tabs as selected but not clickable.
                if tab and node.get("clickable") != "true" and node.get("selected") != "true":
                    continue
                return node
        snapshot("missing-control")
        raise RuntimeError(f"Missing control: {labels}")

    def tap(node):
        left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
        if PACKAGE + "/" not in shell("dumpsys window | grep mCurrentFocus"):
            raise RuntimeError("QA app lost focus")
        shell("input", "tap", str((left + right) // 2), str((top + bottom) // 2))

    first = find("Next", "Library")
    if first.get("text") == "Next":
        goal = find("Learn a language")
        snapshot("01-goals")
        tap(goal)
        tap(find("Next"))
        find("Choose folder")
        snapshot("02-import")
        tap(find("Next"))
        find("Translate into")
        snapshot("03-language")
        tap(find("Back"))
        find("Choose folder")
        tap(find("Next"))
        tap(find("Get started"))

    for index, label in enumerate(["Library", "Activity", "Catalog", "Words", "Settings", "Library"], 4):
        current = find(label, tab=True)
        if current.get("selected") != "true":
            tap(current)
            time.sleep(2)
            current = find(label, tab=True)
        snapshot(f"{index:02d}-{label}")
        if current.get("selected") != "true":
            raise RuntimeError(f"Tab not selected: {label}")


if __name__ == "__main__":
    main()
