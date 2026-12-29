"""Exercise the installed debug build or a fresh signed release on an English emulator."""
import argparse
import atexit
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("serial", help="emulator-NNNN from adb devices")
    parser.add_argument("output", type=Path)
    parser.add_argument("--release-apk", type=Path)
    parser.add_argument("--api", type=int)
    args = parser.parse_args()
    PACKAGE = "app.yomu.reader" if args.release_apk else "app.yomu.reader.audit19debug"
    if not re.fullmatch(r"emulator-\d+", args.serial):
        parser.error("Select an Android emulator")

    def adb(*command):
        return subprocess.check_output(["adb", "-s", args.serial, *command], timeout=60)

    def shell(*command):
        return adb("shell", *command).decode().strip()

    if shell("getprop", "ro.kernel.qemu") != "1":
        parser.error("Android emulator required")
    args.output.mkdir(exist_ok=True, parents=True)
    if args.release_apk:
        if shell("getprop", "ro.build.version.sdk") != str(args.api):
            parser.error("Unexpected emulator API")
        if "Success" not in adb("install", "-g", str(args.release_apk)).decode():
            raise RuntimeError("Release installation failed")
        subprocess.run(["adb", "-s", args.serial, "shell", "settings", "put", "secure",
                        "immersive_mode_confirmations", "confirmed"], check=False, timeout=15)
        subprocess.run(["adb", "-s", args.serial, "logcat", "-c"], check=False, timeout=30)

        @atexit.register
        def diagnostics():
            (args.output / "logcat.txt").write_bytes(adb("logcat", "-d", "-t", "5000"))
            (args.output / "last.png").write_bytes(adb("exec-out", "screencap", "-p"))
    shell("am", "start", "-W", "-S", "-n", PACKAGE + "/app.yomu.MainActivity")
    pid = shell("pidof", PACKAGE) if args.release_apk else None

    def snapshot(name):
        if PACKAGE + "/" not in shell("dumpsys window | grep mCurrentFocus"):
            raise RuntimeError("QA app lost focus")
        (args.output / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))
        print(name, flush=True)

    def find(*labels, tab=False, reader=False):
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
            if args.release_apk:
                (args.output / "last.xml").write_text(xml, encoding="utf-8")
            root = ET.fromstring(xml[xml.index("<hierarchy"):xml.index("</hierarchy>") + len("</hierarchy>")])
            if reader and any(node.get("selected") == "true" and node.get("text") == "Library"
                              for node in root.iter("node")):
                continue
            if reader and any(node.get("text") == "Viewing full screen" for node in root.iter("node")):
                got_it = next((n for n in root.iter("node") if n.get("text") == "Got it"), None)
                if got_it is not None:
                    left, top, right, bottom = map(int, re.findall(r"\d+", got_it.get("bounds")))
                    shell("input", "tap", str((left + right) // 2), str((top + bottom) // 2))
                    time.sleep(1)
                continue
            if reader and any(node.get("text") == "WebView is not available" for node in root.iter("node")):
                retry = next((n for n in root.iter("node") if n.get("text") == "Retry"), None)
                if retry is not None:
                    tap(retry)
                    time.sleep(3)
                continue
            for node in reversed(list(root.iter("node"))):
                if node.get("package") != PACKAGE:
                    continue
                label = node.get("text", "")
                if tab:
                    label = label.removesuffix(", new")
                if reader and "A quiet morning in the library." in label:
                    return node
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

    if args.release_apk:
        tap(find("Skip"))
    first = find("Library") if args.release_apk else find("Next", "Library")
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

    tabs = ["Library", "Catalog", "Settings", "Library"] if args.release_apk else [
        "Library", "Activity", "Catalog", "Words", "Settings", "Library",
    ]
    for index, label in enumerate(tabs, 4):
        current = find(label, tab=True)
        if current.get("selected") != "true":
            tap(current)
            time.sleep(2)
            current = find(label, tab=True)
        snapshot(f"{index:02d}-{label}")
        if current.get("selected") != "true":
            raise RuntimeError(f"Tab not selected: {label}")

    if args.release_apk:
        book = args.output / "YomuSmoke.txt"
        book.write_text("A quiet morning in the library.\n" * 40, encoding="utf-8")
        remote = f"/sdcard/Android/data/{PACKAGE}/files/{book.name}"
        subprocess.run(["adb", "-s", args.serial, "root"], check=False, timeout=15)
        subprocess.run(["adb", "-s", args.serial, "wait-for-device"], check=False, timeout=30)
        shell("mkdir", "-p", f"/sdcard/Android/data/{PACKAGE}/files")
        adb("push", str(book), remote)
        uid_match = re.search(r"(?:userId|appId)=(\d+)", shell("dumpsys", "package", PACKAGE))
        if uid_match:
            uid = uid_match.group(1)
            subprocess.run(
                ["adb", "-s", args.serial, "shell", "chown", "-R", f"{uid}:{uid}", f"/sdcard/Android/data/{PACKAGE}"],
                check=False, timeout=15,
            )
        print("pushed:", shell("ls", "-la", remote), flush=True)
        am_out = shell("am", "start", "-W", "-n", PACKAGE + "/app.yomu.YomuActivity",
                       "-a", "android.intent.action.VIEW", "-c", "android.intent.category.DEFAULT",
                       "-d", "file://" + remote, "-t", "text/plain")
        print("am-start:", am_out, flush=True)
        # The first-use diagram is shown only after text layout is ready.
        find("Tap zones. Tap anywhere to continue.", "Got it", reader=True)
        snapshot("08-reader")
        if not pid or shell("pidof", PACKAGE) != pid:
            raise RuntimeError("Release process restarted")
        atexit.unregister(diagnostics)


if __name__ == "__main__":
    main()
