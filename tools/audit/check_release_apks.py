"""Verify the signed APK set before it leaves the build runner."""
import os
from pathlib import Path
import re
import subprocess
import sys
from zipfile import ZipFile


# ELF class and e_machine, little endian.
ABIS = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40), "x86_64": (2, 62)}


def libraries(apk, abi):
    bits, machine = ABIS[abi]
    names = set()
    with ZipFile(apk) as archive:
        for path in archive.namelist():
            if not path.startswith("lib/") or not path.endswith(".so"):
                continue
            with archive.open(path) as stream:
                header = stream.read(20)
            if (not path.startswith(f"lib/{abi}/") or header[:6] != b"\x7fELF" + bytes([bits, 1])
                    or int.from_bytes(header[18:20], "little") != machine):
                raise ValueError(f"{apk}: unexpected architecture for {path}")
            names.add(Path(path).name)
    if not names:
        raise ValueError(f"{apk}: no native libraries")
    return names


def check(folder, tag):
    expected = {folder / f"yomu-{tag}-{abi}.apk": abi for abi in ABIS}
    mismatch = set(folder.glob("*.apk")) ^ expected.keys()
    if mismatch:
        raise ValueError(f"Missing or unexpected APKs: {mismatch}")
    versions = Path(os.environ["ANDROID_HOME"]) / "build-tools"
    tools = max((p for p in versions.iterdir() if re.fullmatch(r"\d+\.\d+\.\d+", p.name)),
                key=lambda p: tuple(map(int, p.name.split("."))))
    certs = set()
    native = {}
    for apk, abi in expected.items():
        signer = tools / ("apksigner.bat" if os.name == "nt" else "apksigner")
        info = subprocess.check_output([signer, "verify", "--print-certs", apk], text=True)
        # Build Tools 37 uses "V2 Signer:" where older versions print "Signer #1".
        hashes = set(re.findall(r"^.*Signer(?: #\d+)?:? certificate SHA-256 digest: ([0-9a-fA-F]{64})$",
                                info, re.MULTILINE))
        if len(hashes) != 1:
            raise ValueError(f"{apk}: expected one signing certificate")
        certs.update(hashes)
        manifest = subprocess.check_output([tools / "aapt", "dump", "badging", apk], encoding="utf-8")
        if ("sdkVersion:'26'" not in manifest.splitlines() or
                not manifest.startswith("package: name='app.yomu.reader' ") or
                f"versionName='{tag.removeprefix('v')}'" not in manifest.splitlines()[0]):
            raise ValueError(f"{apk}: unexpected package, version or minimum API")
        native[abi] = libraries(apk, abi)
        print(f"{apk}: {len(native[abi])} native libraries")
    if len(certs) != 1:
        raise ValueError("Signing certificates differ")
    for abi, names in native.items():
        diff = names ^ native["arm64-v8a"]
        if diff:
            raise ValueError(f"{abi}: native library mismatch vs ARM64: {diff}")
    if "GITHUB_OUTPUT" in os.environ:
        with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as out:
            print(f"cert={certs.pop()}", file=out)


if __name__ == "__main__":
    check(Path(sys.argv[1]), sys.argv[2])
