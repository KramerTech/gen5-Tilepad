# Sourced after common.sh. remove_tilepad <restore command...> undoes everything Tilepad changed
# outside its package and its LivePatch packages: DST, the OTA client and any file Tilepad 1.3
# patched itself (the restore command), the ADB tile's change, a star block left by a
# stopped longstar daemon, both apps (uninstall_apps), and Tilepad 1.3's own copies of the APKs and
# what its interrupted installs and writes left behind. The tweak packages (tilepad.*) depend on Tilepad, so NEMESIS has
# uninstalled them first.
# Used by preuninstall on a real uninstall, and by the USB uninstall when the package is missing.
# A failed restore returns 1 with nothing else changed, keeping the recovery runtime and backups.

# The longstar daemon was stopped in the middle of a star hold: allow the car's own star action
# again (IModeManager.enableKeyAction for the held key, as the daemon's release does). Runs on an
# update too. `service call` exits 0 even when the call throws: only a reply without an exception
# (Parcel(00000000 ...)) means it took.
release_star_block() {
    [ -f "$BACKUP/star.blocked" ] || return 0
    # The file holds "<enableKeyAction code> <key type>": the code differs between releases (V012's is
    # 0x2c, the others' 0x2d) and the type between the star (5) and a custom key (3).
    STAR_CODE=; STAR_TYPE=
    read STAR_CODE STAR_TYPE < "$BACKUP/star.blocked"
    case "$STAR_CODE:$STAR_TYPE" in
        *[!0-9:]*|:*|*:) log "star block: unreadable mark ($STAR_CODE $STAR_TYPE); nothing called" ;;
        *)
            STAR_REPLY=$(service call com.hkmc.micom.mode "$STAR_CODE" i32 "$STAR_TYPE" 2>&1)
            case "$STAR_REPLY" in
                *"Parcel(00000000"*) log "star block: the car's star action is allowed again" ;;
                *) log "star block: couldn't allow the car's star action again: $STAR_REPLY" ;;
            esac ;;
    esac
    rm -f "$BACKUP/star.blocked"
}


remove_tilepad() {
    # The daemon is stopped whatever happens next, a refused restore included.
    release_star_block
    # Restore owned system patches, DST and the OTA client before deleting the only recovery runtime.
    if [ -d "$TWEAKS_STATE" ]; then
        "$@" || {
            log "remove: FAILED: tweak restoration refused; keeping recovery files and APKs"
            return 1
        }
    fi

    # ADB tile: a real uninstall turns ADB over TCP off if the tile turned it on, as the tile's own
    # off does (bin/adb-tile.sh). ADB that something else turned on is left alone.
    if [ -f "$ADB_MARK" ]; then
        log "remove: turning ADB over TCP off (the ADB tile had it on)"
        setprop persist.service.adb.tcp.enable 0
        setprop service.adb.tcp.port -1
        setprop ctl.stop adbd
        rm -f "$ADB_MARK"
    fi

    rm -rf "$BACKUP" "$LIVE"

    # Install staging and rollback copies (postinstall refuses to run again while a failed
    # rollback's copies are there), and the dex cache the restore command may have recreated.
    rm -rf "$WORK"
    rm -f "$DEXCACHE"

    uninstall_apps || return 1
    remove_old_system_files || return 1
    # The runtime verified the original files, and APK cleanup succeeded.
    if [ -d "$TWEAKS_STATE" ]; then
        rm -rf "$TWEAKS_STATE" || return 1
        log "remove: tweaks restored; removed $TWEAKS_STATE"
    fi
}
# Tilepad 1.3 copied both APKs into /system/app itself, and an interrupted install or tweak write could
# leave `<file>.tilepad-new` next to its target. Removes only what is really in /system (in_stock),
# not what a LivePatch package shows there. Returns 1 if one is left.
remove_old_system_files() {
    LEFT=
    for F in "$SYSAPK" "$TWEAKS_SYSAPK" "$SYSAPK.tilepad-new" "$TWEAKS_SYSAPK.tilepad-new" \
        /system/priv-app/SystemUI.odex.tilepad-new /system/app/RightScreenHome.odex.tilepad-new \
        /system/usr/keylayout/*.tilepad-new; do
        [ -f "$F" ] && in_stock "$F" && LEFT="$LEFT $F"
    done
    [ -n "$LEFT" ] || { log "remove: no Tilepad 1.3 files left in /system"; return 0; }
    stop_app
    remove_stock_files $LEFT
}
# Removes files that are really in /system. Returns 1 if one is left.
remove_stock_files() {
    if ! system_rw; then
        log "remove: FAILED: nemesis remount rw failed; $* left in place"
        return 1
    fi
    for F; do rm -f "$F"; done
    sync
    system_restore
    # A folder another package adds a file to through LivePatch is a read-only overlay, which a plain
    # remount leaves read-only for a descriptor 1.2+ package's hooks. Only the USB scripts step the
    # overlays aside for that (remove_under_overlays, usb/tilepad/lib.sh): NEMESIS Manager asks
    # before installing a package that can, so the package itself doesn't.
    STILL=
    for F; do in_stock "$F" && STILL="$STILL $F"; done
    [ -n "$STILL" ] && [ -n "$OVERLAY_REMOVE" ] && "$OVERLAY_REMOVE" $STILL
    for F; do
        in_stock "$F" && { log "remove: FAILED: could not remove $F (Tilepad-cleanup-usb.zip can)"; return 1; }
    done
    log "remove: removed $*"
    return 0
}
