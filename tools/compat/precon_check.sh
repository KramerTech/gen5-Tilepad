#!/bin/sh
# tools/compat/precon_check.sh [<image dir>…]: runs PreconditioningCheck, the on-car check that
# admits Battery Preconditioning on firmware no profile names, over captured /system folders
# (default: every image in the compatibility archive's cache, after corpus.py sync). Each should
# print VERIFIED; anything else is what a car on that image would see. Exits 1 unless all verify.
set -eu
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
OUT=$ROOT/build/precon-check
rm -rf "$OUT" && mkdir -p "$OUT"
javac -nowarn --release 8 -d "$OUT" "$ROOT/tweaks-core/src/main/java/com/tilepad/tweakcore/DexIndex.java" \
    "$ROOT/app/src/main/java/com/tilepad/PreconditioningCheck.java" "$ROOT/tools/compat/PreconCheck.java" 2>&1 | grep -v '^warning' || true
if [ $# -eq 0 ]; then set -- "$HOME"/workspace/gen5-tilepad-compat-logs/.cache/*/; fi
java -cp "$OUT" com.tilepad.PreconCheck "$@"
