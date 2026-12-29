# Tilepad 2.0: system changes through LivePatch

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
system change onto LivePatch and requires NEMESIS 1.17.3. This was a spike; it is now built, and
the sections below say how. docs/TWEAKS.md describes the behaviour.

## What Tilepad 1.3 changed under /system, and 2.0's way

| Change | Files | When | In 2.0 |
|---|---|---|---|
| Tilepad and Tweaks as system apps | `/system/app/Tilepad.apk`, `TilepadTweaks.apk` | postinstall | ordinary apps, `pm install -r` (not `[file.N]`: below) |
| Startup Pop-Up (consent) | `/system/priv-app/SystemUI.odex` | toggle | `[patch.N]` `engine=dex` |
| Navigation Handle, Right-Hand Pop-Over | `/system/app/RightScreenHome.odex` | toggle | `[patch.N]` `engine=dex` |
| Swap Track Buttons | `/system/usr/keylayout/daudio_*_base.kl` | toggle | `[patch.N]` `engine=exec`, one per loaded layout |
| Wi-Fi client | `/system/etc/permissions/android.hardware.wifi.xml` | Wi-Fi tile | NEMESIS's Enable Wireless Features (`wireless.projection`), which Tilepad carries and queues |

Everything else Tilepad changes isn't in `/system` and stays as it is: DST and Charge-Away
(settings and services), Disable OTA Client (`pm disable`), the heaters and climate (vehicle
calls), and `persist.wifi.state`. NEMESIS 1.17.2 also has its own **Block OTA updates**, which
overlaps Disable OTA Client.

## Toggles become small packages

LivePatch output may depend only on its input and the arguments in `NEMESIS.data`, and it takes
effect at the next boot. A tweak the user switches on and off can't be one section of the main
package, so each one becomes its own small package. Tilepad builds it on the car and hands it to
NEMESIS:

- `tilepad.consent`, `tilepad.nav`, `tilepad.popover` and `tilepad.tracks`, each with
  `depends=tilepad,usb-handler@>=1.17.3` and a `tilepad-source` hash of what it was built from
  (`LivePatchTweaks`). Navigation Handle and Pop-Over are separate packages that LivePatch chains on
  RightScreenHome (they change different methods), so each gets its own conflict reason; Tweaks
  still turns the handle on with the pop-over.
- Switching a tweak on queues its package (`nemesis queue add --move <zip>`; a running NEMESIS
  job can't call `nemesis install`). Switching it off queues its uninstall. NEMESIS counts down one
  restart for the whole queue, which matches how file tweaks already wait for a restart.
- Tilepad leaves recovery to NEMESIS. While a repair or restore job exists, even a failed or
  interrupted one, Tilepad skips that package during startup and updates. Resolve the job in
  NEMESIS Manager before switching the tweak. Deleting a repair can queue an uninstall.
- Each track swap patch declares an empty `input=` because the script reads only its supplied key
  layout. NEMESIS 1.18 can reuse unchanged outputs during repairs. The declaration is part of
  the track package's source hash so existing installations pick it up on the next update.
- A refusal is per tweak, with NEMESIS's own reason (`Conflicts with ccnc.gen5w: ...canShowSSOsd`,
  the last line of the failed job's output). Tweaks shows it as the tweak's compatibility issue,
  and switching the tweak on again retries.
- The Wi-Fi client is Enable Wireless Features' (`wireless.projection` 2.0.5: the same feature file
  as a `[file.N]`, `persist.wifi.state=3` as a `[prop.N]`). Tilepad carries the store's copy and
  queues it (TECHNICAL.md, Wi-Fi client) instead of shipping its own: a `tilepad.wifi` with the same
  `[file.N]` made NEMESIS refuse Enable Wireless Features ("android.hardware.wifi.xml: Tilepad:
  Wi-Fi Client already replaces it"), and with it wireless CarPlay, which depends on it. It isn't a
  `depends`, so Tilepad still installs beside the projection packages that refuse it.

What went away: `PatchManager`'s backups, journals and write-ahead recovery (it stays in
`tools/tweaks/` as the PC reference for the recipes), `remove.sh`'s file restoration, and the
firmware-update handling added in 1.3.9. LivePatch checks each target against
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

- Vehicle, projection and EV Settings gates hash the stock file under any LivePatch output
  (`Platform.stockHash`: `nemesis livepatch stock <target> <dest>`, root). Other packages' method
  patches to these files (ccNC's volume strip in `automotive-service.odex`) don't touch the
  interfaces Tilepad calls. `nemesis livepatch status` goes into the compatibility and support logs,
  so it's clear what else is mounted.
- An output is either a mount of its own or "farmed": in a folder where a package adds a file,
  NEMESIS serves the whole folder from an overlay of symlinks, and `/proc/mounts` shows only the
  folder. In an app folder that breaks Android 4.4, which resolves apps' code through the symlinks:
  with Tilepad's APKs added to `/system/app` as `[file.N]`, RightScreenHome mapped
  `livepatch/stock/system/app/RightScreenHome.odex` (the odex next to its stock APK, not the patched
  output the overlay links), so the handle came back; and Tilepad and Tweaks crashed ("unable to open
  DEX file") until a uid 1000 process created their dex cache under the resolved
  `data@nemesis@livepatch@out@…` name, which their own uids can't. Every odex-less app there that
  isn't uid 1000 broke the same way after a reboot, NEMESIS Manager (`NEMESIS.apk`, uid 10208)
  included: its cache name became `data@nemesis@livepatch@stock@…`. So the apps are installed with pm
  instead, and the builder refuses a `[file.N]` in an app folder. Any other package that adds a file
  to `/system/app` or `/system/priv-app` causes the same for every app there; that belongs upstream. So `nemesis livepatch status` decides what is replaced
  (`Platform.replaced`), and a tweak is in effect when its package is installed and each target is
  mounted or farmed.
- Precondition runs in the app without root, so the root runtime writes the vehicle files' stock
  hashes for each boot into `/data/nemesis/tilepad/status/stock.properties`, and the app
  uses them (`StockHashes`).

## Moving from 1.3

- 2.0's `NEMESIS.data` declares `version=1.3`. NEMESIS 1.16 reads up to 1.2 and refuses a newer
  descriptor even with the risk accepted, so a 1.16 unit can't install 2.0 by any route, Package
  Manager included. Those units stay on 1.3.9.
- LivePatch takes the real `/system` file as stock, so 1.3's patched bytes have to come out first.
  NEMESIS removes the old version before the new one's preinstall, so that preinstall can't refuse
  without leaving no Tilepad. It runs `TweaksCommand migrate` from the staged APK (`Migration`),
  which needs no recipes: a file still exactly what 1.3 wrote goes back to its backup, an original
  one loses its backup (read through `livepatch stock` when an output is shown over it), and
  anything else is left with its backup kept and reported. Then it removes 1.3's own APK copies
  (only what is really in `/system`), and postinstall queues the tweak packages for whatever was on.

## Testing

As planned (what was done is under Progress):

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

## Decisions

1. One package per tweak, for per-tweak conflict reasons and a clean list in NEMESIS Manager.
2. A refusal shows NEMESIS's reason as the tweak's compatibility issue; switching the tweak on again
   retries. Nothing more for now.
3. Disable OTA Client stays: it isn't a `/system` change, and NEMESIS's Block OTA updates is
   opt-in in NEMESIS's own settings.

## Progress

- **NEMESIS requirement (done).** 2.0's descriptor is format 1.2 with
  `depends=…,usb-handler@>=1.17.3`. NEMESIS rewrites the core package `usb-handler` with its own
  version at every start, so this asks for NEMESIS 1.17.3. NEMESIS 1.16.7 refuses an unmet depends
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
  3.2.1. `tools/livepatch/build_porter.sh` does this, with Tilepad's two helpers added to porter's
  package (`Dis`, a dex as porter's smali; `Ov`, overrides). Its selftest passes.
- **One pack ports to every archived image (the host experiment).** `tools/livepatch/corpus_port.py`
  makes one dex pack from Tilepad 1's V015 recipes. It patches the captured V015 ODEX files as
  Tilepad 1 does and deodexes them with porter. Then it ports the pack with porter's `device()` (the
  code the head unit runs) to all 14 archived images, 28 app builds. Each result is disassembled and
  compared with that image's own Tilepad 1 result:
  - With no help, 22 of 28 port, and all 22 are identical to Tilepad 1's result apart from debug
    line numbers. Porter refuses the other six with "target body differs from stock". These are the
    builds where `firmware_patches.py` needed per-release `NAMES`: V012 (both apps), the nav method
    on V014.010 and V014.011, and the consent class on the DN8 and KIA.USA V015 images.
  - Four overrides cover them, one per distinct stock body (V014.010, V014.011 and V012 share the nav
    one). `Ov` makes each from that build's Tilepad 1 result, in the pack's names. A patch that
    returns at a method's entry gets only that return, without the dead stock body after it.
  - 27 of 28 then port exactly. The 28th is V012's consent. Porter's name map for V012 shifts its
    consent classes (V015's `G` is V012's `F`, and V012's `G` has no counterpart), so the override's
    live code would build the wrong class. The pipeline catches this, leaves that override out, and
    porter refuses the build instead of mis-porting it. Startup Pop-Up stays unavailable on V012 until
    porter's name learning handles it (upstream) or 2.0 gets another way for that one build.
  - Lesson: porter's reference check only checks that an override's references exist. So every
    override must be proven on the build it came from before it ships, and `corpus_port.py` does that.
    Merged edits (no override) are checked by porter itself.
  - Per tweak, as 2.0 ships them (`corpus_port.py` builds one pack per tweak): consent ports to 13 of
    14 images (V012 refused, as above), and Navigation Handle and Pop-Over port to all 14. Navigation
    Handle changes one method of RightScreenHome and Pop-Over three others, so LivePatch can chain
    the two on one file.
  - Fingerprint packs (`--fp`, descriptor 1.3, which NEMESIS reads from 1.17.2, the release 2.0
    already requires) port exactly as plain packs do. They carry no stock code: each stock class's
    names and body hashes (`fp/`), the patch's own changed lines (`delta/`, 268 bytes for consent,
    300 for the handle, 5.5 KB for Pop-Over), resource names (`ref/<app>.res`) and the overrides.
    About 1.3 MB per pack, mostly fingerprints. Two overrides are whole OEM method bodies: the DN8
    and KIA.USA consent `start()` (10 KB) and the V012/V014 nav method (3.7 KB). That is more
    Hyundai code than 1.x's recipes carry. The README's license section names the packs
    (`livepatch/*/pack/`) as Hyundai's, alongside the recipes.
  - One resource ID is involved (`handleShow`'s `0x7f040006`). The logs carry no APKs, so every
    build ported with V015's APK. A resource ID that moved on another build would need its APK.
- **Track swap tool.** `livepatch/tracks/bin/swap-tracks.sh <in> <out>` is the `exec` tool for
  Swap Steering Wheel Track Buttons, written for the unit's mksh with toolbox only. On the emulator's
  mksh it wrote byte-identical output to Tilepad 1's `PatchManager.transform` for both real layouts
  tried (the IONIQ 5's and the Kia V016 EV6's), the unit tests' sample, and a layout with tabs,
  comments and no final newline. It refused the same inputs Tilepad 1 refuses (a key missing,
  duplicated, or only one swapped), and exits 10 for a layout already swapped, so LivePatch passes
  it through. Its package targets the layout the car loaded (`KeyLayoutFile` in `dumpsys input`),
  written into its `NEMESIS.data` on the car, rather than all 105 `daudio_*_base.kl` files.
- **Tweak packages on the car.** The first four packages were built on the PC and queued on .23
  (NEMESIS 1.17.3, V015.012) after 1.3.11 put SystemUI, RightScreenHome and the layouts back to
  stock: porter matched both apps as the identical build (0 conflicts, 0 differing references),
  pop-over chained onto nav's RightScreenHome, and after the restart SystemUI and the split-screen
  app ran without errors, `sys.boot.confirm_screen` was `true` and the loaded layout had 34/35
  swapped.
- **Tilepad 2.0 on the car (done).** The app side as described above. Installed over 1.3.11 on .23
  with the four file tweaks on: preinstall removed 1.3's APK copies, postinstall queued the four
  packages built on the car, NEMESIS installed them from its cache and restarted the head unit on
  its own. (That build put the APKs in `/system/app` as `[file.N]`, the farm above; the next
  build installs them with pm. Updated over it on .23: both apps moved to `/data/app` with their
  data, `/system/app` was a plain folder again after the restart, RightScreenHome's odex was a
  mount of its own, and NEMESIS Manager, Tilepad and Tweaks all started.) A 2.0 update
  then dropped the remaining 1.3 backups (original under the outputs) and queued nothing.
  Switching Pop-Over off and on through `tweaks.sh` queued its uninstall and its rebuild, with the
  status line while it waited. `tweaks.sh status` passed every gate. `nemesis uninstall tilepad`
  was refused while the four depended on it (rc 4, each dependent named). (A `tilepad.wifi` package
  for the Wi-Fi client, since replaced by the Enable Wireless Features dependency, installed and
  mounted its feature file.) Not yet run on the car: a refusal (needs a conflicting package such as ccNC) and a
  full uninstall.
