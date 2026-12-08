# Shared by the USB install/update/uninstall/cleanup scripts. NEMESIS runs them as
# `/system/bin/sh <USB>/tilepad/<action>.sh` (root, cwd = USB root).
# common.sh is a copy of nemesis-package/scripts/common.sh added by the bundle builder.
LIBDIR=${0%/*}
. "$LIBDIR/common.sh"
USBROOT=${LIBDIR%/*}
PKG_ID=tilepad
PKGZIP=$USBROOT/packages/$PKG_ID.zip
ACTION=${0##*/}
ACTION=${ACTION%.sh}
LOG=$USBROOT/tilepad-$ACTION.log

say() {
    LINE="$(date '+%Y-%m-%d %H:%M:%S') $*"
    echo "$LINE"
    echo "$LINE" >> "$LOG"
}

# Run a command, appending its output (including NEMESIS hook output) to the log.
run() {
    say "\$ $*"
    "$@" >> "$LOG" 2>&1
    RC=$?
    say "  -> exit $RC"
    return $RC
}

pkg_installed() { pkg_registered "$PKG_ID"; }

# The NEMESIS Tilepad 2 needs (LivePatch): NEMESIS.data's depends on usb-handler, whose
# package-version NEMESIS rewrites with its own at every start. The bundle builder checks they match.
NEMESIS_MIN=1.17.3
nemesis_version() {
    while IFS='=' read -r K V; do
        [ "$K" = package-version ] && { echo "$V"; return; }
    done < /data/nemesis/apps/usb-handler/NEMESIS.data
}
# Whether dotted version $1 is $2 or later.
version_at_least() {
    A=$1 B=$2
    while [ -n "$A$B" ]; do
        a=${A%%.*} b=${B%%.*}
        if [ "$A" = "$a" ]; then A=; else A=${A#*.}; fi
        if [ "$B" = "$b" ]; then B=; else B=${B#*.}; fi
        [ "${a:-0}" -gt "${b:-0}" ] && return 0
        [ "${a:-0}" -lt "${b:-0}" ] && return 1
    done
    return 0
}
# Stop before changing anything on a NEMESIS without the LivePatch Tilepad 2 needs. NEMESIS
# would refuse the package too (its depends), but this says why in plain words.
refuse_if_old_nemesis() {
    HAVE=$(nemesis_version 2>/dev/null)
    [ -n "$HAVE" ] && version_at_least "$HAVE" "$NEMESIS_MIN" && return 0
    say "FAIL: this Tilepad needs NEMESIS $NEMESIS_MIN or later, and this head unit has NEMESIS ${HAVE:-of an unknown version}."
    say "Update NEMESIS first, then run this again. Nothing was changed. Tilepad 1.3 keeps working on the NEMESIS you have."
    finish 1
}

# Stop before changing anything if Launchpad is still on the car (see launchpad_traces).
refuse_if_launchpad() {
    TRACES=$(launchpad_traces)
    [ -z "$TRACES" ] && return 0
    say "FAIL: the original Launchpad (paytondev.launchpad) is still installed:"
    echo "$TRACES" | while read T; do say "  - $T"; done
    say "Uninstall it first (Launchpad-uninstall-usb.zip, or NEMESIS Manager > Packages), reboot, then run this again. Nothing was changed."
    finish 1
}

# Stop before changing anything if HMG-API is on the car (see hmgapi_traces).
refuse_if_hmgapi() {
    TRACES=$(hmgapi_traces)
    [ -z "$TRACES" ] && return 0
    say "FAIL: HMG-API (hmgapi) is installed, and Tilepad can't be installed alongside it:"
    echo "$TRACES" | while read T; do say "  - $T"; done
    say "Uninstall HMG-API first (NEMESIS Manager > Packages, or HMG-API's own uninstaller), reboot, then run this again. Nothing was changed."
    finish 1
}

# remove.sh's last resort for a file still in /system after a plain remount: a folder another
# package adds a file to through LivePatch is a read-only overlay. NEMESIS takes the overlays down
# until `remount ro`, then rebuilds them from the real folders. Only these USB scripts do this.
remove_under_overlays() {
    "$NEMESIS" remount rw --bypass-livepatch || return 1
    for F; do rm -f "$F"; done
    sync
    "$NEMESIS" remount ro
}
OVERLAY_REMOVE=remove_under_overlays

longstar_state() {
    "$NEMESIS" service status "$PKG_ID/longstar" 2>/dev/null | {
        IFS='|' read QNAME MODE STATE PID
        echo "$STATE"
    }
}

# The tweak packages installed now (tilepad.<tweak>), which depend on Tilepad.
tweak_packages() {
    "$NEMESIS" pkg-list 2>/dev/null | while IFS='|' read ID REST; do
        case "$ID" in tilepad.*) echo "$ID" ;; esac
    done
}
# Package registered, both apps installed from this package's APKs, longstar running.
verify_installed() {
    OK=0
    if pkg_installed; then say "ok: package $PKG_ID registered"
    else say "FAIL: package $PKG_ID not registered"; OK=1; fi
    android_env
    for APP in $APPS; do
        if app_current "${APP%%:*}" "${APP#*:}"; then say "ok: ${APP%%:*} installed"
        else say "FAIL: ${APP%%:*} isn't installed from this package"; OK=1; fi
    done
    N=0
    STATE=$(longstar_state)
    while [ "$STATE" != running ] && [ $N -lt 10 ]; do
        sleep 1
        N=$((N + 1))
        STATE=$(longstar_state)
    done
    if [ "$STATE" = running ]; then say "ok: service $PKG_ID/longstar running"
    else say "FAIL: service $PKG_ID/longstar is '${STATE:-unknown}'"; OK=1; fi
    # Not failures, but worth the cleanup bundle once the head unit has restarted.
    [ -d "$TWEAKS_STATE/files" ] && say "NOTE: some files Tilepad 1.3 patched couldn't be put back yet. After the restart, run Tilepad-cleanup-usb.zip."
    for F in "$SYSAPK" "$TWEAKS_SYSAPK"; do
        [ -f "$F" ] && in_stock "$F" && say "NOTE: Tilepad 1.3's $F is still in /system. After the restart, run Tilepad-cleanup-usb.zip."
    done
    return $OK
}

finish() {
    if [ "$1" = 0 ]; then
        say "SUCCESS. Reboot the head unit (pinhole button) to finish, then remove the USB drive."
    else
        say "FAILED. Keep this log ($LOG); NEMESIS's own log is /data/nemesis/nemesis.log (Manager > Logs > Copy to USB)."
    fi
    say "----"
    exit "$1"
}

say "==== Tilepad $ACTION (USB: $USBROOT, Android up: $(getprop sys.boot_completed))"
