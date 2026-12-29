"""Compare compiled project classes with class definitions in a non-minified debug APK."""
import argparse
from pathlib import Path
import re
import struct
from zipfile import ZipFile


def definitions(dex):
    # A reference in type_ids alone does not mean the class is actually packaged.
    if not dex.startswith(b"dex\n") or dex[4:7] > b"040":
        raise ValueError("Expected a standard DEX file through version 040")

    def uint(offset):
        return struct.unpack_from("<I", dex, offset)[0]

    strings, types = uint(60), uint(68)
    count, start = uint(96), uint(100)
    for index in range(count):
        class_id = uint(start + 32 * index)
        descriptor = uint(types + 4 * class_id)
        pos = uint(strings + 4 * descriptor)
        while dex[pos] & 0x80:  # Skip the ULEB128 UTF-16 length.
            pos += 1
        yield dex[pos + 1:dex.index(b"\0", pos + 1)]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[3]
    expected = set()
    for group in ("feature", "core", "data"):
        modules_dir = root / "modules"
        modules = [modules_dir / group] if group == "data" else (modules_dir / group).iterdir()
        for module in modules:
            classes = module / "build/intermediates/runtime_library_classes_dir/debug/bundleLibRuntimeToDirDebug"
            for path in (classes / "app/yomu").rglob("*.class"):
                name = path.relative_to(classes).with_suffix("").as_posix()
                expected.add(f"L{name};".encode())
    if b"Lapp/yomu/feature/catalog/BrowseModel;" not in expected:
        parser.error("Build the debug app in this checkout before checking its APK")
    with ZipFile(args.apk) as archive:
        missing = expected.copy()
        for name in archive.namelist():
            if re.fullmatch(r"classes\d*\.dex", name):
                missing.difference_update(definitions(archive.read(name)))
    print(f"Checked {len(expected)} project classes, missing {len(missing)}")
    for item in sorted(missing)[:30]:
        print(item.decode(errors="replace"))
    return int(bool(missing))


if __name__ == "__main__":
    raise SystemExit(main())
