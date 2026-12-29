#!/system/bin/sh
# NEMESIS installs the APKs before this hook. Once they're registered, remove Tilepad 1.3's own
# copies from /system/app. Each file tweak that is on needs its own package (tilepad.<tweak>), built from
# this release's files: queued to NEMESIS, which installs them after this job and asks for one restart.
# A car moving from Tilepad 1.3 with its Wi-Fi client on gets Enable Wireless Features instead (below).
. /data/nemesis/apps/tilepad/scripts/common.sh
. /data/nemesis/apps/tilepad/scripts/remove.sh
fail() { log "postinstall: FAILED: $*"; exit 1; }
[ -f "$DEX" ] && [ -f "$TWEAKSDEX" ] || fail "bundle must contain Tilepad.apk and Tweaks.apk"
# Neither failure fails the install: the longstar service installs the apps when it next starts,
# and 1.3's copies only matter until then.
APPS_IN=0
if install_apps; then
    APPS_IN=1
    remove_old_system_files || log "postinstall: WARN: Tilepad 1.3's own APK copies are still in /system/app"
else
    log "postinstall: WARN: the apps aren't installed yet; Tilepad installs them when it next starts"
fi
# A failure leaves the packages as they were, and Tilepad queues them again at its next start, so it
# doesn't fail the install.
if [ -d "$TWEAKS_STATE" ]; then
    if sh "$HERE/bin/tweaks.sh" reconcile; then
        log "postinstall: checked tweak packages against settings"
    else
        log "postinstall: WARN: tweak packages not queued; Tilepad tries again at its next start"
    fi
fi
# Tilepad 1.3's Wi-Fi tile wrote the client feature file into /system itself. Enable Wireless
# Features (Tilepad's copy, WirelessFeatures) takes it over: queued, then 1.3's file goes, so
# LivePatch builds the feature file as a new one before the restart. (Once its copy is built over
# 1.3's file, that file has to stay: LivePatch skips an output whose stock file changed.) When it
# can't go on (a package it can't live with), 1.3's file stays and Wi-Fi works as before. While it's
# only queued, 1.3's record stays: Tilepad's next start queues it again if a restart cut it short.
if [ -f "$OLD_WIFI_RECORD" ]; then
    ADDED=0
    while IFS='=' read KEY VALUE; do [ "$KEY" = added_xml ] && ADDED=$VALUE; done < "$OLD_WIFI_RECORD"
    if WIRELESS=$(sh "$HERE/bin/tweaks.sh" wireless install 2>&1); then
        log "postinstall: Tilepad 1.3's Wi-Fi client: Enable Wireless Features $WIRELESS"
        wifi_client_xml > "$BACKUP/expected-wifi.xml"
        if [ "$WIRELESS" = queued ] && [ "$ADDED" = 1 ] && in_stock "$WIFI_XML" && same_file "$WIFI_XML" "$BACKUP/expected-wifi.xml"; then
            remove_stock_files "$WIFI_XML" || log "postinstall: WARN: Tilepad 1.3's $WIFI_XML is still in /system"
        fi
        rm -f "$BACKUP/expected-wifi.xml"
        [ "$WIRELESS" = queued ] || rm -f "$OLD_WIFI_RECORD"
    else
        log "postinstall: WARN: Tilepad 1.3's Wi-Fi client stays as it was: ${WIRELESS#Tweaks: }"
        rm -f "$OLD_WIFI_RECORD"
    fi
fi
# install_apps has already said why when they couldn't be installed.
[ "$APPS_IN" = 1 ] && toast "Tilepad and Tweaks installed."
exit 0
