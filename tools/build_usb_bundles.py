#!/usr/bin/env python3
"""Build the NEMESIS package and USB install/update/uninstall bundles; never installs or connects to a car."""
import argparse
import configparser
import hashlib
from pathlib import Path
import re
import shutil
import zipfile

ROOT = Path(__file__).resolve().parents[1]
PACKAGE_ID = "tilepad"
ACTIONS = ("install", "update", "uninstall", "cleanup")
# Enable Wireless Features, the Wi-Fi client Tilepad queues (WirelessFeatures.java): the NEMESIS
# store's release, unchanged, from third_party/ (AGPL-3.0; its README says where the source is).
# The package carries it under wireless/ with its license and the source of its one compiled file.
WIRELESS_ID = "wireless.projection"
WIRELESS_VERSION = "2.0.5"
WIRELESS_SHA256 = "1e79fbb2e687339dab769b209d54a07146bf00acd5e00ff3da8881cce6c42f2c"
WIRELESS_DIR = ROOT / "third_party" / WIRELESS_ID

def pack(source, destination):
    with zipfile.ZipFile(destination, "w", zipfile.ZIP_DEFLATED) as archive:
        for path in sorted(source.rglob("*")):
            if path.is_file():
                archive.write(path, path.relative_to(source).as_posix())

def require_signed(apk):
    with zipfile.ZipFile(apk) as archive:
        names = archive.namelist()
    if "classes.dex" not in names:
        raise SystemExit(f"{apk} has no classes.dex")
    if not any(n.startswith("META-INF/") and n.upper().endswith((".RSA", ".DSA", ".EC")) for n in names):
        raise SystemExit(f"{apk} is not signed; build it with tools/build_apk.sh (it goes into /system/app)")

def wireless_features(package):
    """Copies the pinned Enable Wireless Features into the package's wireless/, checked."""
    source = WIRELESS_DIR / f"{WIRELESS_ID}-{WIRELESS_VERSION}.zip"
    if hashlib.sha256(source.read_bytes()).hexdigest() != WIRELESS_SHA256:
        raise SystemExit(f"{source} doesn't match WIRELESS_SHA256")
    with zipfile.ZipFile(source) as archive:
        ini = configparser.ConfigParser(interpolation=None)
        ini.read_string(archive.read("NEMESIS.data").decode("utf-8"))
    meta = ini["nemesis"]
    if meta.get("id") != WIRELESS_ID or meta.get("package-version") != WIRELESS_VERSION:
        raise SystemExit(f"{source} isn't {WIRELESS_ID} {WIRELESS_VERSION}")
    bundled = re.search(r'BUNDLED = "wireless/" \+ ID \+ ".zip"', (ROOT / "tweaks-core/src/main/java/com/tilepad/tweakcore/WirelessFeatures.java").read_text())
    if not bundled:
        raise SystemExit("WirelessFeatures.BUNDLED must be wireless/<id>.zip, where the build puts it")
    target = package / "wireless"
    (target / "native").mkdir(parents=True)
    shutil.copy2(source, target / f"{WIRELESS_ID}.zip")
    for name in ("LICENSE", "README.md", "native/NemAp.java", "native/build.sh"):
        shutil.copy2(WIRELESS_DIR / name, target / name)

def check_descriptor(path):
    # NEMESIS refuses these at install time; fail the build instead.
    ini = configparser.ConfigParser(interpolation=None)
    ini.read(path, encoding="utf-8")
    meta = ini["nemesis"]
    dotted = re.compile(r"\d+(\.\d+)*")
    problems = []
    # The favicon NEMESIS shows for the shortcut and in its lists (meta.c): inside the package, a PNG or JPEG up to 256 KiB.
    icon = path.parent / meta.get("favicon", "")
    data = icon.read_bytes() if meta.get("favicon") and icon.is_file() else b""
    if not data.startswith(b"\x89PNG") or len(data) > 256 * 1024:
        problems.append("favicon must be a PNG of at most 256 KiB inside the package (tools/make_favicon.py)")
    if meta.get("version") != "1.3":
        problems.append("version must be 1.3 (the descriptor format: LivePatch with fingerprint packs; Tilepad's own goes in package-version)")
    # The tweak packages Tilepad builds on the car ask for the same NEMESIS (LivePatchTweaks.NEMESIS_MIN).
    core_min = re.search(r'NEMESIS_MIN = "([\d.]+)"', (ROOT / "tweaks-core/src/main/java/com/tilepad/tweakcore/LivePatchTweaks.java").read_text())
    # A LivePatch file added to an app folder turns it into a symlink overlay, which Android 4.4
    # resolves other apps' code through: the apps are installed with pm instead (common.sh install_apps).
    for section in ini.sections():
        target = ini[section].get("target", "")
        if section.startswith("file.") and re.match(r"/system/(priv-)?app/", target):
            problems.append(f"[{section}] must not add {target}: install apps with pm (install_apps)")
    # Tilepad 2 needs LivePatch. usb-handler carries NEMESIS's own version, so this depends is the
    # NEMESIS requirement, and the USB scripts check the same version before they change anything.
    need = re.search(r"(?:^|,)usb-handler@>=([\d.]+)(?:,|$)", meta.get("depends", ""))
    usb_min = re.search(r"^NEMESIS_MIN=([\d.]+)$", (ROOT / "usb/tilepad/lib.sh").read_text(), re.M)
    if not need:
        problems.append("depends must require usb-handler@>=<the NEMESIS version with the LivePatch Tilepad needs>")
    elif not usb_min or usb_min.group(1) != need.group(1):
        problems.append(f"usb/tilepad/lib.sh NEMESIS_MIN must be {need.group(1)}, as in depends")
    elif not core_min or core_min.group(1) != need.group(1):
        problems.append(f"LivePatchTweaks.NEMESIS_MIN must be {need.group(1)}, as in depends")
    if meta.get("id") != PACKAGE_ID:
        problems.append(f"id must be {PACKAGE_ID}")
    if not dotted.fullmatch(meta.get("package-version", "")):
        problems.append("package-version must be dotted numbers")
    if not 0 < len(meta.get("short-desc", "")) <= 64:
        problems.append("short-desc must be 1-64 characters")
    if len(meta.get("detailed-desc", "")) > 256:
        problems.append("detailed-desc must be at most 256 characters")
    for section in ini.sections():
        for key in ("path", "preinstall", "postinstall", "preuninstall", "postuninstall"):
            value = ini[section].get(key)
            if value and (".." in value.split("/") or not (path.parent / value).is_file()):
                problems.append(f"[{section}] {key}={value} is not a file in the package")
    if problems:
        raise SystemExit(f"{path}:\n  " + "\n  ".join(problems))

def copy_lf(source, destination):
    # Car-side scripts run under KitKat mksh; never ship CRLF.
    destination.write_bytes(source.read_bytes().replace(b"\r\n", b"\n"))

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, default=ROOT / "dist/Tilepad.apk",
                        help="Signed Tilepad APK (default: dist/Tilepad.apk from tools/build_apk.sh)")
    parser.add_argument("--tweaks-apk", type=Path, default=ROOT / "dist/Tweaks.apk")
    args = parser.parse_args()
    apk = args.apk.resolve()
    if not apk.is_file():
        raise SystemExit(f"Missing {apk}. Run tools/build_apk.sh first, or pass --apk.")
    require_signed(apk)
    tweaks_apk = args.tweaks_apk.resolve()
    if not tweaks_apk.is_file():
        raise SystemExit(f"Missing {tweaks_apk}. Build both APKs with tools/build_apk.sh.")
    require_signed(tweaks_apk)

    # Work only in this repository's generated build directory.
    stage = ROOT / "build/usb-bundles"
    if stage.exists():
        shutil.rmtree(stage)
    package = stage / "package"
    package.mkdir(parents=True)
    for path in sorted((ROOT / "nemesis-package").rglob("*")):
        if path.is_file():
            target = package / path.relative_to(ROOT / "nemesis-package")
            target.parent.mkdir(parents=True, exist_ok=True)
            if path.suffix == ".png":
                shutil.copy2(path, target)
            else:
                copy_lf(path, target)
    # Each file tweak's LivePatch files (packs, the track tool), which
    # Tilepad builds its tweak packages from on the car.
    for path in sorted((ROOT / "livepatch").rglob("*")):
        if path.is_file():
            target = package / "livepatch" / path.relative_to(ROOT / "livepatch")
            target.parent.mkdir(parents=True, exist_ok=True)
            if path.suffix == ".sh":
                copy_lf(path, target)
            else:
                shutil.copy2(path, target)
    (package / "app").mkdir()
    shutil.copy2(apk, package / "app/Tilepad.apk")
    shutil.copy2(tweaks_apk, package / "app/Tweaks.apk")
    wireless_features(package)
    check_descriptor(package / "NEMESIS.data")

    dist = ROOT / "dist"
    dist.mkdir(exist_ok=True)
    package_zip = dist / f"{PACKAGE_ID}.zip"
    pack(package, package_zip)

    for action in ACTIONS:
        usb = stage / action
        scripts = usb / "tilepad"
        scripts.mkdir(parents=True)
        copy_lf(ROOT / "nemesis-package/scripts/common.sh", scripts / "common.sh")
        copy_lf(ROOT / "usb/tilepad/lib.sh", scripts / "lib.sh")
        copy_lf(ROOT / f"usb/tilepad/{action}.sh", scripts / f"{action}.sh")
        if action in ("uninstall", "cleanup"):
            # Both work without the package (an update cut short): remove.sh and a runtime on the drive.
            if action == "uninstall":
                copy_lf(ROOT / "usb/tilepad/restore-tweaks.sh", scripts / "restore-tweaks.sh")
            copy_lf(ROOT / "nemesis-package/scripts/remove.sh", scripts / "remove.sh")
            recovery = scripts / "recovery"
            recovery.mkdir()
            shutil.copy2(apk, recovery / "Tilepad.apk")
        if action in ("install", "update"):
            (usb / "packages").mkdir()
            shutil.copy2(package_zip, usb / f"packages/{PACKAGE_ID}.zip")
        (usb / "NEMESIS.data").write_bytes(
            f"[nemesis]\nversion=1.0\ntype=execute\npath=tilepad/{action}.sh\n".encode())
        out = dist / f"Tilepad-{action}-usb.zip"
        pack(usb, out)
        print(out)
    print(package_zip)

if __name__ == "__main__":
    main()
