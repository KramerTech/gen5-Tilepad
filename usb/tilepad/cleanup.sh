#!/system/bin/sh
# NEMESIS type=execute: finishes moving a car from Tilepad 1 to Tilepad 2 when an update left
# something of Tilepad 1.3 behind, then says what is still left. It changes only what Tilepad 1.3
# wrote into /system itself: the files its tweaks patched go back to their originals while they are
# still exactly what 1.3 wrote (Migration), and its own APK copies and interrupted writes go once
# Tilepad 2's apps are installed. A file another package's LivePatch copy is built over is never
# touched (LivePatch would drop that copy at the next boot); it's reported instead. Safe to run again.
. "${0%/*}/lib.sh"
. "$LIBDIR/remove.sh"

# Tilepad 1 is still the installed version: this isn't a move to 2 yet.
if pkg_installed; then
    HAVE=$(while IFS='=' read -r K V; do [ "$K" = package-version ] && echo "$V"; done < "$HERE/NEMESIS.data")
    case "$HAVE" in
        1.*|'')
            say "FAIL: Tilepad ${HAVE:-of an unknown version} is installed. This cleans up after a move to Tilepad 2."
            say "Update to Tilepad 2 first (Tilepad-update-usb.zip or Package Manager), or remove Tilepad 1 with its own uninstall bundle. Nothing was changed."
            finish 1 ;;
    esac
    say "Tilepad $HAVE is installed"
else
    say "Tilepad isn't installed as a NEMESIS package"
fi

# The runtime on this drive (the same release's), so this works without the package too.
runtime() {
    if [ -z "$BOOTCLASSPATH" ] && [ -r /init.environ.rc ]; then
        while read CMD NAME VALUE; do
            [ "$CMD" = export ] && export "$NAME=$VALUE"
        done < /init.environ.rc
    fi
    CLASSPATH="$RUNTIME" app_process /system/bin com.tilepad.tweakcore.TweaksCommand "$@"
}
RUNTIME=$LIBDIR/recovery/Tilepad.apk
case "$RUNTIME" in /*) ;; *) RUNTIME=$PWD/$RUNTIME ;; esac

# 1. The files 1.3's tweaks patched, from its backups. A folder another package adds a file to is a
#    read-only overlay, so the overlays step aside meanwhile.
CLEANUP_FAILED=0
if [ -d "$TWEAKS_STATE/files" ]; then
    say "Tilepad 1.3's patched files:"
    if run "$NEMESIS" remount rw --bypass-livepatch; then
        MIGRATION=$(runtime migrate 2>&1) || CLEANUP_FAILED=1
        # A here-document, not printf: the head unit's shell has no printf (#87).
        while IFS= read -r LINE; do [ -z "$LINE" ] || say "  $LINE"; done <<EOF
$MIGRATION
EOF
    else
        CLEANUP_FAILED=1
    fi
    run "$NEMESIS" remount ro || CLEANUP_FAILED=1
else
    say "ok: no Tilepad 1.3 backups found"
fi

# 2. 1.3's own APK copies and interrupted writes, once Tilepad 2's apps don't need them.
android_env
CURRENT=1
for APP in $APPS; do app_current "${APP%%:*}" "${APP#*:}" || CURRENT=0; done
if [ "$CURRENT" = 1 ]; then
    run remove_old_system_files || say "FAIL: Tilepad 1.3's files are still in /system; its reason is above"
elif pkg_installed; then
    say "Tilepad 2's apps aren't installed yet, so Tilepad 1.3's APK copies stay for now. Restart the head unit, then run this again."
else
    say "Tilepad 2 isn't installed, so Tilepad 1.3's APK copies stay. Install Tilepad 2 (Tilepad-update-usb.zip), then run this again if anything is still reported."
fi

# 3. What's left, for an issue report if anything is.
for F in "$SYSAPK" "$TWEAKS_SYSAPK"; do
    [ -f "$F" ] && in_stock "$F" && { say "LEFT: $F"; CLEANUP_FAILED=1; }
done
for J in $("$NEMESIS" queue list 2>/dev/null | while read SEQ STATE ACTION ID REST; do
    case "$STATE:$ID" in failed:tilepad.*|interrupted:tilepad.*) echo "$ID:$STATE" ;; esac
done); do
    say "NOTE: NEMESIS's queue holds a ${J#*:} job for ${J%%:*}. Tilepad queues it again at its next start; switch that tweak off and on in Tweaks if it stays."
done
# The runtime ran from the drive: drop the dex cache Dalvik made for it (named after its path).
CACHE=; OLDIFS=$IFS; IFS=/
for PART in ${RUNTIME#/}; do CACHE="$CACHE${CACHE:+@}$PART"; done
IFS=$OLDIFS
rm -f "/data/dalvik-cache/$CACHE@classes.dex"
if [ "$CLEANUP_FAILED" = 1 ]; then
    say "Something of Tilepad 1.3 is still on the head unit. Open an issue on GitHub with this log (tilepad-cleanup.log)."
    finish 1
fi
say "ok: nothing of Tilepad 1.3 is left in /system"
finish 0
