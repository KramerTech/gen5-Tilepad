#!/system/bin/sh
# NEMESIS type=execute: update the Tilepad package in place (installs it if missing). From
# Tilepad 1.3, the new preinstall puts back the files 1.3's tweaks patched (Migration), and
# postinstall queues a LivePatch package for each file tweak that is on, and Enable Wireless
# Features when 1.3's Wi-Fi client was on.
. "${0%/*}/lib.sh"

[ -f "$PKGZIP" ] || { say "FAIL: missing $PKGZIP"; finish 1; }
refuse_if_old_nemesis
refuse_if_launchpad
refuse_if_hmgapi
if pkg_installed; then
    run "$NEMESIS" install --update "$PKGZIP" || finish 1
else
    say "$PKG_ID not installed; installing"
    run "$NEMESIS" install "$PKGZIP" || finish 1
fi
# The tweak packages postinstall queued: finished before the restart this asks for.
run "$NEMESIS" queue run
verify_installed
RC=$?
finish $RC
