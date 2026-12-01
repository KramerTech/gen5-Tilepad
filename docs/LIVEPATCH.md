# Tilepad 2.0: system changes through LivePatch (spike)

Tilepad 1.3 changes the head unit by writing `/system` directly and keeping its own backups and
journals. NEMESIS 1.17 added LivePatch (`09-LivePatch.md` in the NEMESIS repository): a package
declares `[patch.N]`, `[file.N]` and `[prop.N]` sections, NEMESIS builds the patched copies on
`/data` and mounts them over the stock files at boot, and nothing under `/system` is rewritten.
Several packages can patch one file in a chain, and real conflicts are refused at install.

Packages that use LivePatch (ccNC for Gen5W, `wireless.projection`, the `projection.*` packages,
`adb.tcp` and others) and Tilepad 1.3 can't work together. Tilepad hashes the mounted copy, so its
gates fail (issues #59 and #61). Its writes go underneath another package's mount. And a LivePatch
package installed after Tilepad builds on Tilepad's patched file as if it were stock. 1.3.9 is the
last release built for NEMESIS 1.16. It only reports a LivePatch mount. Tilepad 2.0 moves every
system change onto LivePatch and requires NEMESIS 1.17.

## What Tilepad changes under /system today

| Change | Files | When | In 2.0 |
|---|---|---|---|
| Tilepad and Tweaks as system apps | `/system/app/Tilepad.apk`, `TilepadTweaks.apk` | postinstall | `[file.N]` (new files) in the main package |
| Startup Pop-Up (consent) | `/system/priv-app/SystemUI.odex` | toggle | `[patch.N]` `engine=dex` |
| Navigation Handle, Right-Hand Pop-Over | `/system/app/RightScreenHome.odex` | toggle | `[patch.N]` `engine=dex` |
| Swap Track Buttons | `/system/usr/keylayout/daudio_*_base.kl` | toggle | `[patch.N]` `engine=exec`, wildcard target |
| Wi-Fi client | `/system/etc/permissions/android.hardware.wifi.xml` | toggle (Wi-Fi tile) | `[file.N]` (new file) |

Everything else Tilepad changes isn't in `/system` and stays as it is: DST and Charge-Away
(settings and services), Disable OTA Client (`pm disable`), the heaters and climate (vehicle
calls), and `persist.wifi.state`. NEMESIS 1.17.2 also has its own **Block OTA updates**, which
overlaps Disable OTA Client.

## Toggles become small packages

LivePatch output may depend only on its input and the arguments in `NEMESIS.data`, and it takes
effect at the next boot. A tweak the user switches on and off can't be one section of the main
package, so each one becomes its own small package. Tilepad builds it on the car and hands it to
NEMESIS:

- `tilepad.consent`, `tilepad.rightpanel` (Navigation Handle, plus Pop-Over when that's on, since
  Pop-Over already implies the handle), `tilepad.tracks` and `tilepad.wifi-client`, each with
  `depends=tilepad`.
- Switching a tweak on queues its package (`nemesis queue add --move <zip>`; a running NEMESIS
  job can't call `nemesis install`). Switching it off queues its uninstall. NEMESIS counts down one
  restart for the whole queue, which matches how file tweaks already wait for a restart.
- A conflict is refused per tweak with NEMESIS's own reason (`Conflicts with ccnc.gen5w:
  ...canShowSSOsd`). Tweaks shows that reason under the tweak.

What goes away: `PatchManager`'s backups, journals and write-ahead recovery, `remove.sh`'s file
restoration, and the firmware-update handling added in 1.3.9. LivePatch checks each target against
the stock it was built from at every boot. After a firmware update the target stays stock and a
repair job is queued, so #60 can't happen. Safe mode also boots fully stock if Android fails to
come up.

## Patches that port across firmware

A `dex` pack is written against one build and ported on the car. Porter (`NEMESIS Source/porter`)
maps the reference build's class and member names onto the build it finds and rewrites resource
IDs. If that holds for Tilepad's methods, one pack per patch could replace the per-release recipes
(14 images today, with V012, V014 and V014.011 each needing their own obfuscated names). Where a
method's body differs, the pack carries an override for that build, which takes the place of a
`NAMES` entry in `firmware_patches.py`. Tilepad's edits are small: consent's `start()` calls the
agreement method instead of `T(0)`, the nav method takes two branches, and the OSD methods return
early.

The track swap stays an `exec` tool. It has to be a mksh script with toolbox only, since the unit
has no `sed`, `awk` or `busybox`, and it must exit 10 when the layout is already swapped.

## Gates

- Vehicle, projection and EV Settings gates hash the stock file under any mount
  (`nemesis livepatch stock <target> <dest>`, root). Other packages' method patches to these files
  (ccNC's volume strip in `automotive-service.odex`) don't touch the interfaces Tilepad calls.
  `nemesis livepatch status` goes into the compatibility and support logs, so it's clear what else
  is mounted.
- Precondition runs in the app without root, so the root runtime writes the stock hashes into the
  world-readable status directory (`/data/nemesis/backup/tilepad/status`).

## Moving from 1.3

- 2.0's `NEMESIS.data` declares `version=1.3`. NEMESIS 1.16 reads up to 1.2 and refuses a newer
  descriptor even with the risk accepted, so a 1.16 unit can't install 2.0 by any route, Package
  Manager included. Those units stay on 1.3.9.
- LivePatch takes the real `/system` file as stock, so 1.3's patched bytes have to come out first.
  2.0's preinstall runs 1.3's restore with the runtime it bundles (as the USB uninstall does), then
  removes the `/system/app` APK copies, and postinstall queues the tweak packages for whatever was
  on. If the restore fails, the install stops before anything is mounted.

## Testing

- **Host:** build packs for consent, right panel and nav from V015 with `tools/porter.sh pack`, then
  port them to every image in the compatibility corpus. Compare the result with 1.3's recipes'
  patched methods (`tools/compat/patch_check.sh` already does the comparison). This answers the
  porting question before anything runs on a car.
- **Emulator:** NEMESIS 1.17.2 (`provision.sh` would install it and `nemesis livepatch wrapper`
  every launch, since `/system` resets; outputs on `/data` persist). That covers the plumbing:
  queueing, toggling, the restart countdown, the conflict reasons, migration from 1.3.9, the track
  `exec` tool and the Wi-Fi `[file.N]`. The emulator's framework is the SDK's, so it can't dexopt the
  car's SystemUI or RightScreenHome. The dex packs need a car.
- **Car:** .23 on NEMESIS 1.17.x, with ccNC installed alongside for the chain and conflict cases.

## Open questions

1. One package per tweak (above), or one generated `tilepad.system` package reinstalled with the
   enabled sections at each change. Per tweak gives per-tweak conflict reasons and a clean list in
   NEMESIS Manager. One package means less bookkeeping.
2. When NEMESIS refuses a tweak package for a conflict, should Tweaks offer anything beyond showing
   the reason?
3. Should 2.0 keep Disable OTA Client now that NEMESIS has Block OTA updates?

## Progress

- **NEMESIS requirement (done).** 2.0's descriptor is format 1.2 with
  `depends=…,usb-handler@>=1.17.2`. NEMESIS rewrites the core package `usb-handler` with its own
  version at every start, so this asks for NEMESIS 1.17.2. NEMESIS 1.16.7 refuses an unmet depends
  before it removes the installed version (exit 22, tested on the emulator, 1.3.10 left in place).
  The USB install and update scripts check the same version first (`refuse_if_old_nemesis`), and
  `build_usb_bundles.py` fails if the two disagree. Package Manager from 1.3.10 reads a release's
  depends before offering it, and offers the newest release the head unit can install
  (docs/TWEAKS.md). Older Package Managers only offer the latest release, and NEMESIS refuses it.
  versionCode 200 leaves room for 1.x maintenance releases, which the release workflow publishes
  without making them GitHub's latest.
- **Porter on a PC.** It builds from NEMESIS's source (`git archive origin/main "NEMESIS Source/porter"
  "NEMESIS Source/tools"` in `~/workspace/hmg_nemesis`), with `JAVA_LIBS` set to a folder holding
  Maven Central's smali, baksmali, dexlib2 and util 2.5.2, antlr-runtime 3.5.2 and stringtemplate
  3.2.1, `ANDROID_JAR` set to an SDK platform's `android.jar`, and the SDK's `d8` on `PATH`. Its
  selftest passes. Next: the host porting experiment under Testing.
