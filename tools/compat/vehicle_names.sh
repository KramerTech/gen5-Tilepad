#!/bin/sh
# tools/compat/vehicle_names.sh [<image dir>…]: runs VehicleNames, the on-car check that admits the
# tweaks and vehicle tiles on firmware Firmware.java doesn't list, over captured /system folders
# (default: every image in the compatibility archive's cache). Each image should print "ok" with
# its seat and unit codes; a feature named on a line is one a car on that image couldn't use.
set -eu
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
OUT=$ROOT/build/vehicle-names
rm -rf "$OUT" && mkdir -p "$OUT"
CORE=$ROOT/tweaks-core/src/main/java/com/tilepad/tweakcore
javac -nowarn --release 8 -d "$OUT" "$CORE/DexIndex.java" "$CORE/VehicleNames.java" "$CORE/Firmware.java" "$CORE/Files.java" \
    "$ROOT/tools/compat/VehicleNamesCheck.java" 2>&1 | grep -v '^warning' || true
if [ $# -eq 0 ]; then set -- "$HOME"/workspace/gen5-tilepad-compat-logs/.cache/*/; fi
java -cp "$OUT" com.tilepad.tweakcore.VehicleNamesCheck "$@"
