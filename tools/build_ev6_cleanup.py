#!/usr/bin/env python3
"""Build the one-time cleanup USB for CVEV USA 260507. Shares no firmware files."""
import argparse
from pathlib import Path
import subprocess
import tempfile
import zipfile


ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--d8-jar", type=Path, required=True, help="Android build-tools lib/d8.jar")
    args = parser.parse_args()
    target = ROOT / "dist/Tilepad-cleanup-CVEV-USA-260507-usb.zip"
    target.parent.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target.parent) as temp:
        base = Path(temp)
        classes = base / "classes"
        classes.mkdir()
        subprocess.run(["javac", "--release", "8", "-d", str(classes),
                        str(ROOT / "usb/tilepad/Ev6Cleanup.java"),
                        str(ROOT / "tweaks-core/src/main/java/com/tilepad/tweakcore/Files.java")],
                       check=True)
        helper = base / "ev6-cleanup.jar"
        subprocess.run(["java", "-cp", str(args.d8_jar.resolve()), "com.android.tools.r8.D8",
                        "--min-api", "19", "--output", str(helper),
                        *[str(f) for f in sorted(classes.rglob("*.class"))]], check=True)
        archive_path = base / target.name
        with zipfile.ZipFile(archive_path, "w", zipfile.ZIP_DEFLATED) as archive:
            archive.writestr("NEMESIS.data", "[nemesis]\nversion=1.0\ntype=execute\npath=tilepad/ev6-cleanup.sh\n")
            for name, source in (
                ("common.sh", "nemesis-package/scripts/common.sh"),
                ("lib.sh", "usb/tilepad/lib.sh"),
                ("ev6-cleanup.sh", "usb/tilepad/ev6-cleanup.sh"),
            ):
                archive.writestr(f"tilepad/{name}", (ROOT / source).read_bytes().replace(b"\r\n", b"\n"))
            archive.write(helper, "tilepad/ev6-cleanup.jar")
        archive_path.replace(target)
    print(target)


if __name__ == "__main__":
    main()
