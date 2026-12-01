#!/bin/sh
# tools/livepatch/build_porter.sh <out dir>
# Builds NEMESIS's porter (the LivePatch dex engine) for this PC from the NEMESIS repository, plus
# Tilepad's two helpers in its package (porter/Dis.java, porter/Ov.java). Writes <out dir>/classpath.
#   NEMESIS_REPO  a clone of xwtk/hmg_nemesis (default ~/workspace/hmg_nemesis); porter comes from origin/main
#   JAVA_LIBS     smali, baksmali, dexlib2, smali-util 2.5.2, antlr3-runtime 3.5.2, stringtemplate 3.2.1
#                 and jcommander 1.64 jars under those names (default ~/.local/share/porter-libs)
set -eu
OUT=$(mkdir -p "$1" && cd "$1" && pwd)
HERE=$(cd "$(dirname "$0")" && pwd)
REPO=${NEMESIS_REPO:-$HOME/workspace/hmg_nemesis}
J=${JAVA_LIBS:-$HOME/.local/share/porter-libs}
rm -rf "$OUT/src" && mkdir -p "$OUT/src" "$OUT/cls"
(cd "$REPO" && git archive origin/main "NEMESIS Source/porter") | tar -x -C "$OUT/src"
P="$OUT/src/NEMESIS Source/porter"
CP="$J/smali.jar:$J/baksmali.jar:$J/dexlib2.jar:$J/smali-util.jar:$J/antlr3-runtime.jar:$J/stringtemplate.jar:$J/jcommander.jar:$P/lib/guava-27.1-android.jar:$P/lib/failureaccess-1.0.1.jar"
javac --release 8 -nowarn -Xlint:-options -d "$OUT/cls" -cp "$CP" "$P"/src/porter/*.java "$HERE"/porter/*.java
echo "$OUT/cls:$CP" > "$OUT/classpath"
java -cp "$(cat "$OUT/classpath")" porter.Main selftest
