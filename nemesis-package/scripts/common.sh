# Shared by the hooks and the service. Toolbox only (no grep/awk/busybox on KitKat).
export PATH=/sbin:/vendor/bin:/system/sbin:/system/bin:/system/xbin
export LD_LIBRARY_PATH=/vendor/lib:/system/lib
umask 022
HERE=/data/nemesis/apps/tilepad
NEMESIS=/system/xbin/nemesis
# The signed Tilepad APK. The longstar daemon uses it as its dex container
# (CLASSPATH under app_process). NEMESIS installs both APKs from the descriptor.
DEX=$HERE/app/Tilepad.apk
# dalvik-cache entry app_process may create for that dex (named after its path).
DEXCACHE=/data/dalvik-cache/data@nemesis@apps@tilepad@app@Tilepad.apk@classes.dex
# Where Tilepad 1.3 copied the launcher and the standalone Tweaks settings APK. Tilepad 2 installs
# both as ordinary apps (install_apps) and removes those copies (remove_old_system_files).
SYSAPK=/system/app/Tilepad.apk
TWEAKSDEX=$HERE/app/Tweaks.apk
TWEAKS_SYSAPK=/system/app/TilepadTweaks.apk
TWEAKS_STATE=/data/nemesis/backup/tilepad-tweaks
# Everything else (staging, verification copies, rollback backup) lives here.
# NEMESIS's root shell has SETUID/SETGID but no DAC override on the car.
# /data/local/tmp is shell-owned 0771, so uid 0 cannot create a staging directory
# there. Use NEMESIS's writable backup parent; keep failed rollback copies durable.
WORK=/data/nemesis/backup/tilepad-install
# NEMESIS extracts an incoming package here before running the old package's
# uninstall hooks, so its presence during preuninstall means "update".
STAGE=/data/local/tmp/nemesis/stage/tilepad
APP_PACKAGE=com.tilepad
# Tilepad's records of what it changed outside its package, so they survive updates and a real
# uninstall can undo them (and then removes this directory).
BACKUP=/data/nemesis/backup/tilepad
# What the runtime publishes for the apps (Platform.LIVE); $BACKUP is root-only.
LIVE=/data/nemesis/tilepad
# Exists while ADB over TCP is on because the ADB tile turned it on (bin/adb-tile.sh).
ADB_MARK=$BACKUP/adb.on
# Tilepad 1.3's record of turning on its Wi-Fi client, which postinstall hands to Enable Wireless Features.
OLD_WIFI_RECORD=$BACKUP/wifi-client
WIFI_XML=/system/etc/permissions/android.hardware.wifi.xml
# The feature file Tilepad 1.3 wrote; only a file that still matches it is removed.
wifi_client_xml() {
    echo '<permissions>'
    echo '    <feature name="android.hardware.wifi" />'
    echo '</permissions>'
}

log() { echo "$(date '+%Y-%m-%d %H:%M:%S') tilepad $*"; }

android_up() { [ "$(getprop sys.boot_completed)" = 1 ]; }

# Hyundai's on-screen toast, for hooks run from NEMESIS Manager's Package Store, where nobody
# reads the log. am needs the framework environment, which hooks may start without.
toast() {
    android_up || return 0
    if [ -z "$BOOTCLASSPATH" ] && [ -r /init.environ.rc ]; then
        while read CMD NAME VALUE; do
            [ "$CMD" = export ] && export "$NAME=$VALUE"
        done < /init.environ.rc
    fi
    am broadcast -a com.hkmc.intent.action.TOAST -e com.hkmc.intent.extra.TOAST_MESSAGE "$1" \
        --ez com.hkmc.intent.extra.TOAST_POPUPSHOWING true >/dev/null 2>&1
    return 0
}

# 0 if two files have identical contents. The head unit's toolbox cmp has no -s; it prints
# differences to stdout and exits 1 (2 on errors), so silence it and use the exit status.
same_file() { cmp "$1" "$2" >/dev/null 2>&1; }

# Size in bytes of a file, from toolbox `ls -l` (perms owner group size date time name).
file_size() {
    set -- $(ls -l "$1" 2>/dev/null)
    case "$4" in ''|*[!0-9]*) echo 0 ;; *) echo "$4" ;; esac
}

# Free bytes on /system from toolbox df ("Filesystem Size Used Free Blksize",
# sizes like 312.4M). Prints nothing if the output cannot be parsed.
system_free() {
    df /system 2>/dev/null | while read FS SIZE USED FREE BLK; do
        [ "$FS" = /system ] || continue
        case "$FREE" in
            *K) MUL=1024 ;; *M) MUL=1048576 ;; *G) MUL=1073741824 ;; *) continue ;;
        esac
        NUM=${FREE%?}
        INT=${NUM%%.*}
        FRAC=0
        [ "$NUM" != "$INT" ] && FRAC=${NUM#*.}
        FRAC=${FRAC%${FRAC#?}}
        case "$INT$FRAC" in ''|*[!0-9]*) continue ;; esac
        echo $(( INT * MUL + FRAC * MUL / 10 ))
    done
}

# 0 if the last /system entry in /proc/mounts is mounted read-only.
system_is_ro() {
    RO=1
    while read DEV MNT FS OPTS REST; do
        [ "$MNT" = /system ] || continue
        case "$OPTS" in ro|ro,*) RO=0 ;; *) RO=1 ;; esac
    done < /proc/mounts
    return $RO
}

# Make /system writable only if it is read-only now, and remember to put it back.
REMOUNTED=0
system_rw() {
    if system_is_ro; then
        "$NEMESIS" remount rw || return 1
        REMOUNTED=1
    fi
    return 0
}
system_restore() {
    if [ "$REMOUNTED" = 1 ]; then
        "$NEMESIS" remount ro || log "WARN: could not remount /system ro"
        REMOUNTED=0
    fi
}

# 0 if $1 is a file in /system itself, not only something LivePatch shows over it
# (`nemesis livepatch stock` exits 2 when the stock /system has no such file).
in_stock() {
    "$NEMESIS" livepatch stock "$1" "$WORK.stock" >/dev/null 2>&1
    IN_STOCK=$?
    rm -f "$WORK.stock"
    [ "$IN_STOCK" = 0 ]
}
# Runs Tilepad's root command from the dex in $1 (TweaksCommand <args>): the installed APK, a staged
# one during an install, or one on a USB drive.
tweaks_runtime() {
    RUNTIME=$1; shift
    (
        if [ -z "$BOOTCLASSPATH" ] && [ -r /init.environ.rc ]; then
            while read CMD NAME VALUE; do
                [ "$CMD" = export ] && export "$NAME=$VALUE"
            done < /init.environ.rc
        fi
        export CLASSPATH="$RUNTIME"
        exec app_process /system/bin --nice-name=tilepad-tweaks-command com.tilepad.tweakcore.TweaksCommand "$@"
    )
}
# The dalvik-cache entry app_process makes for a dex at $1 (named after its path).
dex_cache() {
    CACHE=; OLDIFS=$IFS; IFS=/
    for PART in ${1#/}; do CACHE="$CACHE${CACHE:+@}$PART"; done
    IFS=$OLDIFS
    echo "/data/dalvik-cache/$CACHE@classes.dex"
}
# Android's framework environment (BOOTCLASSPATH) for am and pm, which hooks may start without.
android_env() {
    if [ -z "$BOOTCLASSPATH" ] && [ -r /init.environ.rc ]; then
        while read CMD NAME VALUE; do
            [ "$CMD" = export ] && export "$NAME=$VALUE"
        done < /init.environ.rc
    fi
}
# Tilepad and Tweaks are ordinary apps, installed with pm, not files in /system: a LivePatch package
# that adds a file to /system/app turns that folder into a symlink overlay, which Android 4.4 then
# resolves the other apps' code through (RightScreenHome would load its stock odex). `pm install -r`
# keeps their data across updates, and over Tilepad 1.3's /system/app copies it's an update of a
# system app, which keeps it too.
APPS="$APP_PACKAGE:$DEX com.tilepad.tweaks:$TWEAKSDEX"
# 0 if package $1 is installed from a file identical to $2.
app_current() {
    WHERE=$(pm path "$1" 2>/dev/null)
    WHERE=${WHERE#package:}
    [ -n "$WHERE" ] && same_file "$2" "$WHERE"
}
# Where Android has package $1 (its codePath), even one pm path doesn't list.
app_code_path() {
    dumpsys package "$1" 2>/dev/null | while read LINE; do
        case "$LINE" in codePath=*) echo "${LINE#codePath=}"; break ;; esac
    done
}
# Forks and builds from source keep the package names but are signed with another key, and Android
# won't install ours over them. Removes the other build of package $1: 0 if it's gone, so ours can
# go on. One in /system stays Android's until the next boot (APPS_FOREIGN=reboot), and one only a
# LivePatch package shows there can't be removed (APPS_FOREIGN=stuck). Needs remove.sh.
remove_foreign_app() {
    CODE=$(app_code_path "$1")
    log "apps: $1 on the car (${CODE:-path unknown}) is another build, signed with a different key; removing it"
    case "$CODE" in
        /system/*)
            stop_app
            for F in "$CODE" "${CODE%.apk}.odex"; do
                [ -f "$F" ] && in_stock "$F" && { remove_stock_files "$F" || { APPS_FOREIGN=stuck; return 1; }; }
            done
            if [ -f "$CODE" ]; then
                log "apps: FAILED: $CODE is shown by a LivePatch package and can't be removed"
                APPS_FOREIGN=stuck
            else
                [ "$APPS_FOREIGN" = stuck ] || APPS_FOREIGN=reboot
            fi
            return 1 ;;
    esac
    GONE=$(pm uninstall "$1" 2>&1)
    case "$GONE" in
        *Success*) log "apps: uninstalled the other build of $1"; return 0 ;;
        *) log "apps: FAILED to uninstall the other build of $1: $GONE"; APPS_FOREIGN=stuck; return 1 ;;
    esac
}
# pm install -r of APK $1. While sys.boot_completed is 1, this head unit's pm rejects a signer that
# isn't on the OEM allowlist with INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES, even for a package
# that was never installed, so it's cleared for this call only, as NEMESIS's own installer does
# (05-Packages.md). With it cleared, that error means a real different signer.
pm_install() {
    BOOTED=$(getprop sys.boot_completed)
    setprop sys.boot_completed 0
    pm install -r "$1" 2>&1
    setprop sys.boot_completed "${BOOTED:-1}"
}
# Checks the APKs that NEMESIS installed. If Android was down during install, try the missing
# APKs once Android is up. When they can't be installed, says why on screen.
install_apps() {
    android_up || { log "apps: Android isn't up; Tilepad installs its apps when it next starts"; return 1; }
    android_env
    APPS_OK=0 APPS_FOREIGN=
    for APP in $APPS; do
        NAME=${APP%%:*} APK=${APP#*:}
        app_current "$NAME" "$APK" && continue
        OUT=$(pm_install "$APK")
        # Twice: an update of another build's /system copy is uninstalled first, then the copy.
        for TRY in 1 2; do
            case "$OUT" in
                *INCONSISTENT_CERTIFICATES*|*UPDATE_INCOMPATIBLE*)
                    # Firmware can return this error for a first install, too.
                    [ -n "$(app_code_path "$NAME")" ] || break
                    remove_foreign_app "$NAME" && OUT=$(pm_install "$APK") ;;
            esac
        done
        case "$OUT" in
            *Success*) log "apps: installed $NAME" ;;
            *) log "apps: FAILED to install $NAME: $OUT"; APPS_OK=1 ;;
        esac
    done
    if [ "$APPS_OK" != 0 ]; then
        case "$APPS_FOREIGN" in
            reboot) toast "Tilepad removed another build of Tilepad, signed by someone else. Restart the head unit to finish installing Tilepad." ;;
            stuck) toast "Another build of Tilepad, signed by someone else, is on this car and Tilepad couldn't remove it. Uninstall it, restart the head unit and install Tilepad again." ;;
            *) toast "Tilepad couldn't install its apps. Restart the head unit; if Tilepad still won't open, NEMESIS's log says why." ;;
        esac
    fi
    return $APPS_OK
}
# Removes both apps and their data (a real uninstall).
uninstall_apps() {
    android_up || { log "apps: Android isn't up; $APP_PACKAGE and com.tilepad.tweaks stay installed"; return 1; }
    android_env
    APPS_LEFT=0
    for APP in $APPS; do
        NAME=${APP%%:*}
        case "$(pm path "$NAME" 2>/dev/null)" in
            package:/system/*) continue ;;  # 1.3's copy: remove_old_system_files removes it
            package:*) ;;
            *) continue ;;
        esac
        OUT=$(pm uninstall "$NAME" 2>&1)
        case "$OUT" in
            *Success*) log "apps: uninstalled $NAME" ;;
            *) log "apps: couldn't uninstall $NAME: $OUT"; APPS_LEFT=1 ;;
        esac
    done
    return "$APPS_LEFT"
}
# 0 if NEMESIS lists package id $1.
pkg_registered() {
    "$NEMESIS" pkg-list 2>/dev/null | {
        while IFS='|' read ID REST; do
            [ "$ID" = "$1" ] && exit 0
        done
        exit 1
    }
}

# Tilepad replaces the original Launchpad (its TUNE-hold service and preconditioning backend),
# so it refuses to install next to it. Prints one line per trace still on the car; prints nothing if it is gone.
LAUNCHPAD_ID=paytondev.launchpad
launchpad_traces() {
    pkg_registered "$LAUNCHPAD_ID" && echo "NEMESIS package $LAUNCHPAD_ID"
    [ -d "/data/nemesis/apps/$LAUNCHPAD_ID" ] && echo "/data/nemesis/apps/$LAUNCHPAD_ID"
    [ -f /system/app/Launchpad.apk ] && echo /system/app/Launchpad.apk
    if android_up; then
        case "$(pm path com.paytondev.launchpad 2>/dev/null)" in
            package:*) echo "Android app com.paytondev.launchpad" ;;
        esac
    fi
    return 0
}

# HMG-API (github.com/VysseCodes/HMG-API) and its mods change the same kinds of things Tilepad
# does: its adb mod holds ADB over TCP off, which the ADB tile turns on, and its hooks and mods
# change system and projection apps. So the two refuse each other (depends=!hmgapi). HMG-API
# can be installed without NEMESIS too; its own marker is /data/hmgapi/installed.txt. Prints one
# line per trace still on the car; prints nothing if it is gone.
HMGAPI_ID=hmgapi
hmgapi_traces() {
    pkg_registered "$HMGAPI_ID" && echo "NEMESIS package $HMGAPI_ID"
    [ -f /data/hmgapi/installed.txt ] && echo /data/hmgapi/installed.txt
    [ -f /system/bin/hmgapid ] && echo /system/bin/hmgapid
    return 0
}

stop_app() {
    android_up && am force-stop "$APP_PACKAGE" >/dev/null 2>&1
    android_up && am force-stop com.tilepad.tweaks >/dev/null 2>&1
    return 0
}
