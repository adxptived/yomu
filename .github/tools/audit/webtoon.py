"""Generate the audit CBZ, then measure pairs on an isolated foreground Yomu build.

python .github/tools/audit/webtoon.py fixture build/audit
python .github/tools/audit/webtoon.py library build/audit/library
Open YomuGrid.cbz in Webtoon, at 1x with no padding, chrome hidden, double-tap enabled.
python .github/tools/audit/webtoon.py measure build/audit --adb PATH --serial SERIAL

Requires Pillow and numpy. Inspect saved frames for false chrome, drift and chapter jumps.
Use YomuShort.cbz for long presses across three images and compare page IDs on export.
"""
import argparse
import io
import json
import subprocess
import time
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw


def grid(page, height):
    image = Image.new("RGB", (1080, height), ("#f8eddb", "#ddf1fa", "#e8f6db")[page % 3])
    draw = ImageDraw.Draw(image)
    for x in range(60, 1080, 120):
        draw.line((x, 0, x, height), fill="black", width=5)
    for y in range(60, height, 120):
        draw.line((0, y, 1080, y), fill="black", width=5)
        if y % 360 == 60:
            draw.ellipse((240, y - 52, 344, y + 52), fill="white", outline="black", width=4)
            draw.text((292, y), f"{page}/{y}", fill="black", anchor="mm", font_size=24)
    return image


def pitch(image):
    gray = np.asarray(image.convert("L"))
    height, width = gray.shape
    stripes = gray[height // 5:4 * height // 5, :] < 100
    lines = np.flatnonzero(stripes.mean(axis=0) > .7)
    centers = [np.mean(group) for group in np.split(lines, np.flatnonzero(np.diff(lines) > 1) + 1) if group.size]
    return float(np.median(np.diff(centers))) if len(centers) >= 3 else None


def comic(path, height):
    with zipfile.ZipFile(path, "w") as archive:
        for page in range(1, 10):
            with archive.open(f"{page:02}.png", "w") as stream:
                grid(page, height).save(stream, format="PNG")


def fixture(out):
    comic(out / "YomuGrid.cbz", 2800)
    comic(out / "YomuShort.cbz", 750)
    for factor in (1, 1.5, 2.5):
        frame = grid(3, 2800).resize((int(1080 * factor), int(2800 * factor))).crop((0, 0, 1080, 2400))
        assert abs(pitch(frame) - 120 * factor) < 1


def library(out):
    # Different content prevents file deduplication from shrinking the measured collection.
    for index in range(1, 1000):
        title = f"Yomu sample {index:04d}"
        (out / f"{title}.txt").write_text(
            title + "\n\n" + "\n".join(f"Book {index}, paragraph {p}." for p in range(100)),
            encoding="utf8",
        )
    comic(out / "YomuGrid.cbz", 2800)


def measure(args):
    def adb(*cmd):
        return subprocess.check_output([args.adb, "-s", args.serial, *cmd], timeout=20)

    def check():
        focus = adb("shell", "dumpsys window | grep mCurrentFocus").decode()
        if not any("app.yomu.reader." + suffix + "/" in focus for suffix in ("audit19debug", "audit19r8")):
            raise SystemExit("Isolated audit build must be foreground")

    def capture(name):
        check()
        raw = adb("exec-out", "screencap", "-p")
        image = Image.open(io.BytesIO(raw))
        (args.out / f"{name}.png").write_bytes(raw)
        return image

    initial = capture("initial")
    width, height = initial.size
    base = pitch(initial)
    if base is None or abs(base - width / 9) > 4:
        raise SystemExit("Open grid at 1x with zero side padding")
    y = height // 2
    for mode in ("rest", "fling"):
        for index in range(args.count):
            x = int(width * (.5, .15, .5, .85)[index % 4])
            start, stop = int(.74 * height), int(.26 * height)
            if index % 4 >= 2:
                start, stop = stop, start
            swipe = f"input swipe {width//2} {start} {width//2} {stop} 235; sleep .04; "
            pair = f"input tap {x} {y}; sleep .085; input tap {x} {y}"
            for step, scale in (("zoom", args.scale), ("reset", 1)):
                check()
                adb("shell", (swipe if mode == "fling" and step == "zoom" else "") + pair)
                time.sleep(.95)
                name = f"{mode}-{index:02}-{step}"
                measured = pitch(capture(name))
                ok = measured is not None and abs(measured - base * scale) < 5
                row = dict(frame=name, x=x, y=y, expected=base * scale, pitch=measured, passed=ok)
                with (args.out / "pitch.jsonl").open("a", encoding="utf8") as report:
                    print(json.dumps(row), file=report)
                print(row, flush=True)
                if not ok:
                    raise SystemExit("Unexpected scale, stopped before the next gesture")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["fixture", "library", "measure"])
    parser.add_argument("out", type=Path)
    parser.add_argument("--serial")
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--count", type=int, default=20)
    parser.add_argument("--scale", type=float, default=1.5)
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    if args.action == "fixture":
        fixture(args.out)
    elif args.action == "library":
        library(args.out)
    elif args.serial and args.count > 0:
        measure(args)
    else:
        parser.error("provide --serial and a positive --count")
