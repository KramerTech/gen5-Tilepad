#!/system/bin/sh
# NEMESIS type=execute: first-time install of the Tilepad package (key-hold service, and the
# Tilepad and Tweaks apps).
. "${0%/*}/lib.sh"

[ -f "$PKGZIP" ] || { say "FAIL: missing $PKGZIP"; finish 1; }
refuse_if_old_nemesis
refuse_if_launchpad
refuse_if_hmgapi
if pkg_installed; then
    say "FAIL: $PKG_ID is already installed. Use the update bundle instead."
    finish 1
fi
run "$NEMESIS" install "$PKGZIP" || finish 1
# The tweak packages postinstall queued: finished before the restart this asks for.
run "$NEMESIS" queue run
verify_installed
RC=$?
finish $RC
