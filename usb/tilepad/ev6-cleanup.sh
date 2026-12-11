#!/system/bin/sh
# Restore the two known Tilepad 1.x edits on CVEV USA 260507 without the old backups.
. "${0%/*}/lib.sh"

refuse_if_old_nemesis
if [ "$(getprop ro.build.product)" != CVEV.USA.0000.V015.012.260507 ] ||
   [ "$(getprop ro.product.device)" != wp_daudioplus_cvev_us ]; then
    say "This repair is for CVEV.USA.0000.V015.012.260507 only. No system files were changed."
    finish 1
fi
if ! android_up; then
    say "Wait until the head unit has finished starting, then try again."
    finish 1
fi

unpatched_targets() {
    TARGETS=$("$NEMESIS" livepatch status) || return 1
    case "$TARGETS" in wrapper=*) ;; *) return 1 ;; esac
    while read TARGET REST; do
        case "$TARGET" in
            /system/priv-app/SystemUI.odex|/system/app/RightScreenHome.odex) return 1 ;;
        esac
    done <<EOF
$TARGETS
EOF
    while read DEV TARGET REST; do
        case "$TARGET" in
            /system/priv-app/SystemUI.odex|/system/app/RightScreenHome.odex) return 1 ;;
        esac
    done < /proc/mounts
    return 0
}

android_env
RUNTIME=$LIBDIR/ev6-cleanup.jar
case "$RUNTIME" in /*) ;; *) RUNTIME=$PWD/$RUNTIME ;; esac
repair() {
    CLASSPATH="$RUNTIME" app_process /system/bin com.tilepad.recovery.Ev6Cleanup "$1" /system
}
tidy() {
    system_restore
    rm -f "$(dex_cache "$RUNTIME")"
}

if ! unpatched_targets; then
    say "Could not confirm that both system files are free of LivePatch. Remove any package patching SystemUI or RightScreenHome, including ccNC for Gen5W, and reboot before trying again."
    finish 1
fi
trap tidy EXIT
trap 'exit 1' HUP INT TERM
run repair check || finish 1
# Nemesis can start the USB job with /system already writable. Only undo a remount we made.
system_rw || finish 1
if unpatched_targets; then
    run repair apply
    RESULT=$?
else
    say "LivePatch targets changed during the check. No system files were changed."
    RESULT=1
fi
if [ "$REMOUNTED" = 1 ]; then
    if run "$NEMESIS" remount ro && system_is_ro; then
        REMOUNTED=0
    else
        say "Could not confirm that /system returned to read-only. Restart the head unit."
        RESULT=1
    fi
fi
finish "$RESULT"
