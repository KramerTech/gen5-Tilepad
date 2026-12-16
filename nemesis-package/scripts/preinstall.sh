#!/system/bin/sh
# NEMESIS preinstall (root, cwd = staging dir). Moves a car off Tilepad 1.3 (below). Refuses a fresh install while the original
# Launchpad or HMG-API is still on the car, so installing from NEMESIS Manager is covered too,
# not just the USB bundle. NEMESIS 1.16+ also refuses while either package is registered
# (depends=!paytondev.launchpad,!hmgapi); this hook catches what that check can't see
# (leftovers, HMG-API installed without NEMESIS) and older NEMESIS. NEMESIS has already removed the old Tilepad by the time it runs
# this hook during an update, so refusing then would leave neither app; updates only warn
# (the USB update script refuses before NEMESIS starts).
. ./scripts/common.sh

refuse() {  # <name> <traces>
    [ -z "$2" ] && return 0
    if pkg_registered tilepad; then
        log "preinstall: WARN: $1 is still installed ($2); updating anyway"
        return 0
    fi
    log "preinstall: FAILED: uninstall $1 first, then reboot. Found: $2"
    echo "Uninstall $1 first, then reboot." >&2
    exit 1
}
refuse "the original Launchpad (paytondev.launchpad)" "$(launchpad_traces)"
refuse "HMG-API (hmgapi)" "$(hmgapi_traces)"
# Moving from Tilepad 1.3, which NEMESIS has removed by now: LivePatch takes what is in /system as
# stock, so the files 1.3's tweaks patched go back to their originals first, with this package's
# runtime. The settings stay; postinstall installs the apps over 1.3's copies, removes those
# copies, and queues a package for each file tweak that was on. Best effort: refusing here would
# leave no Tilepad at all, so whatever can't be undone is logged and the backup kept.
if [ -d "$TWEAKS_STATE/files" ]; then
    RUNTIME=$PWD/app/Tilepad.apk
    MIGRATION=$(tweaks_runtime "$RUNTIME" migrate 2>&1)
    [ "$?" = 0 ] || log "preinstall: WARN: Tilepad 1.3 restoration is incomplete; recovery backups stay available"
    # A here-document, not printf: the head unit's shell has no printf (#87).
    while IFS= read -r LINE; do log "preinstall: from 1.3: $LINE"; done <<EOF
$MIGRATION
EOF
    rm -f "$(dex_cache "$RUNTIME")"
fi
exit 0
