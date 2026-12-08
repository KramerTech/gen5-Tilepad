#!/system/bin/sh
# Standalone USB recovery if the NEMESIS package is missing: DST, the OTA client, and any file
# Tilepad 1.3 patched itself (Migration), with the runtime on this drive.
BASE=${0%/*}
if [ -z "$BOOTCLASSPATH" ] && [ -r /init.environ.rc ]; then
    while read CMD NAME VALUE; do
        [ "$CMD" = export ] && export "$NAME=$VALUE"
    done < /init.environ.rc
fi
export CLASSPATH="$BASE/recovery/Tilepad.apk"
exec app_process /system/bin com.tilepad.tweakcore.TweaksCommand restore
