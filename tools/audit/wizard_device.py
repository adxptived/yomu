"""CPH2645, English, 408 dpi. Supply reviewed PNG references from the same QA build.

Start at Library or Catalog > Sources. Reference directory must contain
library.png, import.png, sources.png and wizard.png. Use a separate output directory.
"""
import argparse
from io import BytesIO
from pathlib import Path
import time

from PIL import Image, ImageChops, ImageStat
import browser_device as phone


def check(refs, output, screen, cycle):
    phone.guard()
    image = Image.open(BytesIO(phone.adb("exec-out", "screencap", "-p"))).convert("RGB")
    phone.guard()
    reference = Image.open(refs / f"{screen}.png").convert("RGB")
    if image.size != (1080, 2376) or reference.size != image.size:
        raise RuntimeError("Unexpected screen size")
    # Ignore system bars, keyboard and the cursor in the URL field.
    region = {"import": (0, 1350, 1050, 2320), "wizard": (0, 112, 1040, 310)}.get(
        screen, (0, 112, 1040, 530)
    )
    crop = image.crop(region)
    delta = ImageStat.Stat(ImageChops.difference(reference.crop(region), crop)).mean
    crop.save(output / f"{cycle:02}-{screen}.png")
    if sum(delta) / 3 > 4:
        raise RuntimeError(f"Unexpected {screen} screen at cycle {cycle}")


def run(args):
    if args.debug:
        phone.PACKAGE = "app.yomu.reader.audit19debug"
    args.output.mkdir(parents=True, exist_ok=True)
    for i in range(20):
        check(args.refs, args.output, args.entry, i)
        if args.entry == "library":
            phone.gesture("tap 984 187", .6)
            phone.gesture("tap 634 338", .7)
            check(args.refs, args.output, "import", i)
            point = "329 2137"
        else:
            point = "214 475"
        delay = (0, .05, .1, .25)[i % 4]
        sep = f"; sleep {delay}; " if delay else "; "
        phone.guard()
        phone.shell(sep.join([f"input tap {point}"] * (1 + i % 3)))
        time.sleep(.72)
        check(args.refs, args.output, "wizard", i)
        if i % 4 == 0:
            phone.gesture("tap 300 420", .5)
        ime = "mInputShown=true" in phone.shell("dumpsys input_method | grep mInputShown")
        if i % 2 and ime:
            phone.gesture("keyevent BACK", .5)
        phone.gesture("keyevent BACK" if i % 2 else "tap 74 198", .6)
        print(i, "taps", 1 + i % 3, "delay", delay, "keyboard", ime, flush=True)
    check(args.refs, args.output, args.entry, 20)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("entry", choices=("library", "sources"))
    parser.add_argument("refs", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--debug", action="store_true")
    run(parser.parse_args())
