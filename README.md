# Tilepad

Tilepad is a launcher for the gen5W head unit, the Android 4.4 infotainment system in Hyundai and
Kia cars such as the IONIQ 5 and EV6. It gives you a grid of app shortcuts and status tiles. The
tiles control Wi-Fi and ADB, start and stop battery preconditioning by hand, and open a bundled set
of system tweaks. Tilepad is installed through [NEMESIS](https://github.com/xwtk/hmg_nemesis), and
its preconditioning is built on [Launchpad](https://github.com/paytondevs/gen5w-preconditioning)'s
backend. It is developed and tested on an IONIQ 5 (NEEV23 US).

Countless hours have gone into developing, testing, supporting, and enhancing Tilepad. If it has
improved your drives, please consider [making a small donation on Ko-fi](https://ko-fi.com/kramertech)
to support my work.

Tilepad 2 needs NEMESIS 1.17.3 or later. Nothing it does writes the head unit's system files: the
tweaks that change one are small NEMESIS LivePatch packages, which show a patched copy over the
original and can be removed at any time. On older NEMESIS, Tilepad 1.3 keeps working, and Package
Manager and the USB bundles only offer Tilepad 2 once NEMESIS is new enough.

![Tilepad on an IONIQ 5 head unit: the ADB, Wi-Fi, Tweaks and Settings and Battery Preconditioning status tiles (preconditioning waiting, with the battery at 63°F and a 70° target), Nemesis Manager, Reboot Head Unit and Open Charge Port Door, the steering wheel and seat heat tiles, and Battery Watchdog and Dashcam shortcuts](docs/images/launcher.png)

To open Tilepad, hold the steering wheel's **★** (custom) button for about a second. Hold it again
to close Tilepad. A short press of ★ still does whatever Hyundai's Button settings assign to it.
While you hold ★, Tilepad asks the car to skip that action, so it doesn't open over Tilepad when
you let go. If the car doesn't take that request, Tilepad opens a moment after you let go instead,
just after the car's own action.
On a car without ★, such as the Sonata, hold its programmable custom button instead (the Sonata's
is the one set to HOME); the same goes for its action.

## Features

- **Wi-Fi status**, on head units that have a Wi-Fi module. The tile shows the network, the IP
  address and the signal strength. Tap it to turn Wi-Fi on or off and to pick a network.
- **Manual battery preconditioning**, on cars that support it. One tap starts it and one tap stops
  it.
- **Bundled Tweaks app**, opened from the permanent **Tweaks and Settings** tile beside
  **Precondition**. It has twelve tweaks, and they all start off:
  - **Automatic Daylight Saving Time** keeps the head unit's daylight saving switch in step with
    your region.
  - **Skip Startup Safety Brief** goes straight past the confirmation screen when the head unit
    starts.
  - **Automatic Heaters** turns on the heaters you choose when you turn the car on in the cold.
    The steering wheel and each seat level (Low, Medium, High) have their own threshold, and the
    passenger seat waits for a buckled passenger, at the level the temperature then calls for.
  - **Automatic Ventilation** does the same for ventilated seats in warm weather, with its own
    Low, Medium and High threshold for each seat.
  - **Swap Steering-Wheel Track Buttons** makes the up button select the next track and the down
    button the previous one.
  - **Hide Right-Hand Nav Handle** hides the handle at the right edge of most screens, and also
    keeps Split Screen off.
  - **Disable Right-Hand Pop-Over** stops the brief media and information panels that pop up over
    the right side of the screen.
  - **Maintain Climate Sync** moves the passenger and driver temperatures together.
  - **Automatic Driver Only** selects Driver Only when the car starts, then Sync once the
    passenger buckles up.
  - **Auto-Open Phone Projection** opens Android Auto or CarPlay as soon as it is available.
  - **Charge-Away** switches Scheduled Charging off when you are away from Home and back on when
    you are at Home, and keeps your off-peak settings. It only shows on cars you can plug in.
  - **Disable OTA Client** stops the head unit from checking for and downloading its own updates.
- **Package Manager**, in Tweaks and Settings. It updates Tilepad over Wi-Fi, and it installs and
  updates other NEMESIS packages straight from their GitHub releases.
- **Support**, in Tweaks and Settings. It saves a log to a USB drive so you can report a problem.
- **Pages from other packages**, in Tweaks and Settings. A NEMESIS package can describe its own
  settings page in a file, and Tilepad draws it with its own controls
  ([how](docs/TWEAKS.md#pages-from-other-packages)).
- **ADB toggle**. It turns ADB over Wi-Fi on and off. While ADB is on, any computer on the network
  can connect without approving a key. Turning ADB on also turns Wi-Fi on, which means wireless
  CarPlay and Android Auto are off.
- **Nemesis Manager** shortcut.
- **Reboot Head Unit**, which asks you to confirm first.
- **Open Charge Port Door**, on EVs, while the car is in Park.
- **Seat and steering wheel heat and vent buttons** that work like the car's own warmer buttons,
  for whichever of those the car has.
- **Shortcuts** to any screen, including Hyundai and system screens that have no icon. An app
  whose APK has no icon of its own shows its NEMESIS package's icon, as NEMESIS Manager does.
- **Rearrange, rename and remove** tiles with a long press. Any tile can go in any free square.
  Tilepad's own tiles can be hidden the same way, and **System Tiles** in Tweaks and Settings
  shows them again.

Some tiles only appear if the car has the hardware for them. On a gas car there is no Precondition
tile, and on a head unit without a Wi-Fi module there is no Wi-Fi tile. Preconditioning works on
the US, Canadian and Korean IONIQ 5 and EV6 and on the US IONIQ 6, on the firmware versions it has
been checked against. On other firmware, Tilepad checks the car's own software for the exact
requests it sends, by name and number, and works the same way when they all match. If it can't
confirm how that software reports the battery's status, the tile says **Configure**, and tapping
it explains what's unconfirmed and asks once before turning preconditioning on. If the requests
themselves don't match, the tile won't send commands.

## Tiles

| Tile | Shows | Tap |
| --- | --- | --- |
| **Wi-Fi** *(only on units with a Wi-Fi module)* | Signal bars, the status (Connected, No network or Off), the network name, the IP address and the link speed. | Opens Android's Wi-Fi settings, where you turn Wi-Fi on or off and pick a network (see below). A long press shows the Wi-Fi MAC address, which you need to reserve a static IP on your router. |
| **Battery Preconditioning** *(EVs only)* | The battery's temperature (its coldest cell) in the car's own °F or °C, blue while preconditioning runs, with that target under it and, once the car is heating the battery, a bar toward it. During a session, an estimate of how long until the target appears beside the temperature once the battery has warmed about 2 °C (*ETA Pending* until then). The status pill shows the state (Off, Waiting, Not needed when the battery is already warm, and so on), or *Heating* in green while the car's own indicator is on. The bottom line says what a tap does. Without a battery reading, the state shows in large type instead. | See below. |
| **Tweaks and Settings** | An On/Off pill, which is on when any tweak is enabled, and a count of the tweaks that are on and off. | Opens the bundled `Tweaks.apk`. Each tweak has a checkbox and a detailed explanation, and Support and Package Manager come after the tweaks. |
| **ADB** | An On/Off pill, with the port number while ADB is on and *Port closed* while it is off. | Asks you to confirm, then turns ADB over Wi-Fi on or off (see below). |
| **Nemesis Manager** | | Opens NEMESIS Manager. The tile is dimmed if NEMESIS Manager isn't installed. |
| **Reboot Head Unit** | | Asks you to confirm, then restarts the head unit by running `nemesis root -c reboot`. |
| **Open Charge Port Door** *(EVs only)* | Dimmed unless the car is in Park. | Opens the charge port door. |
| **Driver Seat Heat**, **Passenger Seat Heat**, **Steering Wheel Heat**, **Driver Seat Vent**, **Passenger Seat Vent** *(only what the car has)* | The car's own warmer icon for the level it reports: a seat with 1, 2, 3 or OFF, or the wheel, orange while it heats. Dimmed while the car doesn't report it. | Like the car's buttons: from off to High, then Medium, Low and off again. The wheel turns on or off. |
| **Support Tilepad** | A coffee cup. | Shows a QR code for [Ko-fi](https://ko-fi.com/kramertech), if you'd like to support Tilepad. It can be hidden like any other system tile. |

**Preconditioning with one button.** What a tap does depends on the tile's state:
- When it is Off, a tap sends Start and opens a progress popup. The popup shows *Waiting for BMS*,
  which usually takes 60 to 120 seconds, and changes to ✓ *Preconditioning active* once the car
  reports that preconditioning is on. If you closed the popup before then, it opens again on its
  own.
- When it is Waiting, a tap reopens the popup, which has a **Cancel request** button. A stray tap
  won't cancel the request.
- When it is Active, a tap turns preconditioning off. The popup shows *Turning off*, then *Off*.
- In any other state (Unavailable, Error, the car not reporting READY, and so on), a tap opens a
  popup with the car's reason.

The tile only shows Active when the car's own indicator says so, never just because enough time
has passed. The request keeps going after you close Tilepad.

**Hotspot mode and client mode.** The head unit has one Wi-Fi radio, and it runs in one of two
modes. In hotspot mode, your phone connects to the head unit for wireless CarPlay and Android
Auto. In client mode, the head unit connects to a Wi-Fi network, such as your home network or
your phone's hotspot. Turning Wi-Fi on switches the radio to client mode, and turning it off
switches it back to the hotspot. The radio can't be in both modes at once, so wireless CarPlay and
Android Auto may not connect while Wi-Fi is on.

The first time you tap the Wi-Fi tile, it may read *Hotspot only* and offer to set Wi-Fi up. That
installs NEMESIS's own **Enable Wireless Features** package, which Tilepad brings with it, so you
don't need anything else. It takes one reboot, and you only do it once. If another wireless
projection package on the car can't be installed alongside Enable Wireless Features, the tile says
which one. If you set Wi-Fi up with Tilepad 1.3, updating to Tilepad 2 moves that over to Enable
Wireless Features, and Wi-Fi keeps working.

**ADB over Wi-Fi.** The ADB tile turns ADB over Wi-Fi on and off. Tapping it while ADB is off asks
you to confirm, because turning ADB on has serious consequences:

> ⚠️ While ADB is on, **any computer that can reach the head unit can connect and get a
> root-capable shell**, with no key to approve. This head unit's adbd doesn't check keys over
> Wi-Fi. That includes computers reaching it through the telematics modem's cellular connection,
> not just your own Wi-Fi network. Only turn ADB on while you need it, and turn it off when you're
> done.

> ⚠️ **Wireless CarPlay and Android Auto don't work while Wi-Fi is on.** The head unit has one
> Wi-Fi radio. It either joins a network or runs the hotspot your phone uses for wireless CarPlay,
> never both. While ADB is on, Tilepad turns the hotspot off and Wi-Fi on, and it does so again at
> every boot.

- Turning ADB **on** makes the head unit listen for ADB on port 5555, now and after every reboot,
  until you turn it off. Connect from your computer with `adb connect <head-unit-ip>:5555`.
- ADB needs the head unit on the same network as your computer. So while ADB is on, Tilepad turns
  on Wi-Fi and joins your saved network, right away and again at every boot. If the Wi-Fi tile
  reads *Hotspot only*, tap it and set Wi-Fi up first.
- Turning ADB **off** stops the head unit from listening. It leaves Wi-Fi as it is.
- The head unit serves **one computer at a time**. While one computer is connected, another
  computer's `adb connect` hangs and shows `offline` or `unauthorized` until the first one
  disconnects with `adb disconnect`.
- The ADB tile needs NEMESIS, which provides root. Without NEMESIS the tile says so and does
  nothing.
- An **update** keeps ADB in whatever state you left it. **Uninstalling** Tilepad turns ADB off if
  the tile turned it on.

**Arranging tiles.**
- Tilepad's own tiles start on the left of page one: Wi-Fi, ADB and Nemesis Manager on the top
  row, and Tweaks and Settings, Precondition and Reboot Head Unit below them. A tile for a feature
  your car doesn't have is left out.
- Long-press any tile to rearrange. Tiles wiggle while you're in edit mode, and any tile drags to
  any square, with or without tiles before it. Dropping a tile on another swaps them.
- In edit mode, every empty square shows **Add shortcut**, and there's always one more page after
  your last one, all empty squares. Tap one to pick from a searchable list of every screen on the
  head unit, including Hyundai and system screens that have no icon. The new shortcut goes in that
  square.
- To carry a tile to another page, hold it at the edge of the screen. The page turns after a
  moment, then again each second you keep holding. A page left with no tiles disappears right away,
  and the pages after it move back.
- In edit mode, each shortcut gets a ✎ button on its top-left corner to rename it and a − button on
  its top-right corner to remove it. Tilepad's own tiles get a − button to hide them; **System
  Tiles** in Tweaks and Settings brings them back. Tweaks and Settings can't be hidden.
- To leave edit mode, tap **Done**, tap the space between squares, or press Back.
- If you rename a shortcut to an empty name, its original name comes back.

Search and rename use Tilepad's own built-in keyboard, so no Android keyboard app (IME) is needed.
Long-press ⌫ to clear what you typed. The TUNE knob also works: turn it to move the highlight and
press it to open the highlighted tile.

## Install (from USB, with no computer needed in the car)

You need NEMESIS 1.17.3 or later (NEMESIS Manager → Settings shows the version). Update NEMESIS
first if it's older; the installer says so and changes nothing otherwise.

1. **Uninstall Launchpad first** with its `Launchpad-uninstall-usb.zip`, then reboot. Tilepad
   replaces Launchpad, and it uses the same preconditioning backend and the same hold-to-open
   service. Tilepad refuses to install, whether from USB or from NEMESIS Manager, while any trace
   of Launchpad is left on the head unit, and its log says what it found. When it refuses, nothing
   on the head unit is changed.

   Tilepad also can't be installed alongside [HMG-API](https://github.com/VysseCodes/HMG-API),
   because both change the same system apps and settings. For example, HMG-API's ADB mod keeps ADB
   over Wi-Fi turned off. Uninstall HMG-API first. NEMESIS refuses to install either one while the
   other is installed.
2. Download **`Tilepad-install-usb.zip`** from the [latest release](https://github.com/KramerTech/gen5-Tilepad/releases/latest)
   and extract it so that its *contents* sit at the root of a FAT32 or exFAT drive. Nothing else
   from NEMESIS should be on the drive:
   ```text
   USB/
   ├── NEMESIS.data
   ├── packages/tilepad.zip      (don't unzip this)
   └── tilepad/{common,lib,install}.sh
   ```
3. In the car, with the car parked and the head unit fully booted, plug the drive into a USB data
   port and tap **Yes** on the NEMESIS prompt. Wait for the result dialog.
4. Reboot the head unit with the pinhole button and remove the drive. Then hold ★ on the steering
   wheel to open Tilepad.

The installer writes `tilepad-install.log` to the drive. If the install is refused or fails, that
log says why.

## Update

Updates keep your tiles, your tweak settings and the ADB state. There are three ways to update:

- **Package Manager, over Wi-Fi.** This needs Tilepad 1.2.0 or later. Older versions don't have
  Package Manager, so update them by USB or ADB instead. Connect the head unit to Wi-Fi (a phone
  hotspot works), open **Tweaks and Settings** → **Package Manager** and tap **Check for
  Updates**. If there is an update, tick it and tap **Install**. A full-screen window shows the
  download and the install, and the head unit restarts on its own when the installation is
  complete, so only do this while parked. Package Manager only uses Wi-Fi, never the car's
  built-in modem, and it only installs releases signed with Tilepad's key.
- **USB.** This works from any version. Use `Tilepad-update-usb.zip` exactly like the install
  above, then restart the head unit.
- **ADB.** Run `adb push tilepad.zip /data/local/tmp/`, then
  `adb shell /system/xbin/nemesis install --update /data/local/tmp/tilepad.zip`. Restart the head
  unit when the install has finished.

**Updating from Tilepad 1.3.** Tilepad 1.3 changed system files itself, and put its two apps in
the system apps folder. Updating to Tilepad 2 puts each of those files back as the firmware shipped
it, installs the apps as ordinary apps (your tiles and settings carry over), then hands NEMESIS a
package for each tweak that was on. NEMESIS installs them right after Tilepad
and restarts the head unit once. A file Tilepad 1.3 can't safely put back (one a firmware update or
another mod has changed since) is left as it is, and the support log lists it. If you set Wi-Fi
up with Tilepad 1.3, NEMESIS's Enable Wireless Features takes that over in the same restart, and
Wi-Fi keeps working. If the update's log says something of Tilepad 1.3 is still there, see
*Moving from Tilepad 1 to Tilepad 2* under Troubleshooting.

**Other NEMESIS packages.** Package Manager can also install and update other NEMESIS packages
straight from their developers' GitHub releases, including packages that aren't in the NEMESIS
Package Store. Under **Configure Other Software**, link a package to the GitHub repository it
comes from. If the package is already on the car, it is only linked. If it isn't, it gets
installed. After that, **Check for Updates** covers it along with Tilepad. Package Manager only
manages Tilepad and the packages you've linked, so a package you installed from NEMESIS Manager and
didn't link keeps updating through NEMESIS Manager. The bin icon beside a linked package asks
whether to uninstall it or only unlink it. Only link repositories you trust, because their releases
install with root access.

## Uninstall

Use `Tilepad-uninstall-usb.zip` the same way as the install, then restart the head unit. The
uninstaller first removes the tweaks' own NEMESIS packages (`tilepad.consent`, `tilepad.nav` and so
on), so the original system files are in view again from the restart. Then it removes Tilepad and
its saved settings, including the Charge-Away Home location. If Tilepad turned ADB on, the
uninstaller turns it off, and anything Tilepad 1.3 changed itself goes back as well. Enable Wireless
Features stays installed; uninstall it from NEMESIS Manager if you don't want Wi-Fi or wireless
projection. If
something can't be undone, the uninstaller stops before removing Tilepad, and
`tilepad-uninstall.log` on the drive says why.

NEMESIS Manager won't uninstall Tilepad while any of the `tilepad.*` packages is installed, since
they depend on it. Uninstall those first there, or use the USB uninstaller, which does it for you.

## Release files

| Release file | Use |
| --- | --- |
| `Tilepad-install-usb.zip` | A first install |
| `Tilepad-update-usb.zip` | Updating an existing install, keeping your tiles |
| `Tilepad-uninstall-usb.zip` | Removing Tilepad |
| `Tilepad-cleanup-usb.zip` | Finishing the move from Tilepad 1 to Tilepad 2 if something of Tilepad 1 was left behind (see Troubleshooting) |
| `tilepad.zip` | The NEMESIS package itself, for `nemesis install` over ADB. Don't extract it onto a drive |
| `tilepad.zip.sig` | The package's signature, which Check for Updates verifies before installing |
| `Tilepad.apk`, `Tweaks.apk` | The signed apps, for reference |
| `SHA256SUMS` | Checksums of the files above |

## Supported cars

Tilepad can work on any gen5W head unit. If something shows an error on your car, or a tweak is
unavailable, submit a compatibility report (see below) so that support can be added.

On firmware Tilepad hasn't seen, the tweaks and vehicle tiles check the car's own software first:
every request they send must be there under its usual name, and they work as usual when it all
matches. The file tweaks (startup brief, Navigation Handle, Pop-Over, Track Swap) adapt themselves
to each build the same way. Where the names can't confirm everything (Climate Sync and Driver Only
on a car whose climate system hasn't been checked, or Charge-Away with an EV Settings app that
hasn't), turning the tweak on asks first, with **Continue Anyway**. If a request isn't there, the
tweak stays unavailable and a compatibility report helps add it.

The firmware images checked by hand, and so listed by their exact files, are USA Hyundai `V012.010.240822`, `V014.010.250818`,
`V014.011.251120`, `V015.012.260507` and `V016.010.260903`, Canadian Hyundai `V015.011.260206`, USA Kia
`V015.012.260507` and `V016.010.260903`, Canadian Kia `V015.011.260206`, USA Hyundai `V015.012.260507 DN8`, USA Kia
`V015.012.260507 KIA` (the `KIA.USA` image shared by the Niro EV and Sorento), and USA Hyundai
`V015.012.260507 CE` and `V016.010.260903 CE` (the IONIQ 6's images), and USA Hyundai
`V016.010.260903 HYUNDAI` (the Palisade's). These cover the IONIQ 5, IONIQ 6, EV6, Sonata, Palisade,
Niro EV and Sorento, for example.
Heaters that a trim doesn't have are skipped, and so are seats that aren't ventilated. How each tweak works, and what it changes, is
explained in [docs/TWEAKS.md](docs/TWEAKS.md).

**Submitting a compatibility report.** Open **Tweaks and Settings**, select an unavailable tweak,
plug in a USB drive and tap **Capture Compatibility Log to USB**. Then attach the
`tilepad-compat-….zip` from the drive to a
[compatibility issue](https://github.com/KramerTech/gen5-Tilepad/issues/new?template=compatibility.md).
The log holds the head unit's software version, file hashes, the firmware code the tweaks rely on,
and numeric vehicle-equipment and battery readings. It also holds everything a support log does
(below), so a tweak that NEMESIS refused can be looked into from the same file. It doesn't hold your
location, your Charge-Away Home, or media, call, contact, radio and driver-profile messages.

**Reporting a problem.** If a tweak doesn't take effect, or something happens that shouldn't, save
a log while the problem is still showing, or as soon as you notice it and before you turn the car
off. Plug in a USB drive, open **Tweaks and Settings** → **Support** and tap **Save Log to USB**.
Attach the `tilepad-log-….zip` from the drive to a
[problem report](https://github.com/KramerTech/gen5-Tilepad/issues/new?template=problem.md) and
say what you expected and what you saw instead. Besides the firmware details, this log (and the
compatibility log, which is the same log under a different name) covers the last few minutes: what was on screen, which apps opened, the messages from the
right-hand panel and the startup screen, Tilepad's service log, and NEMESIS's state for each
tweak's package (installed, queued or refused, and what LivePatch shows). Media, call, contact, radio and driver-profile messages are left out.

## Troubleshooting

- **Moving from Tilepad 1 to Tilepad 2 left something behind.** Updating to Tilepad 2 puts back
  every system file Tilepad 1.3 changed and removes Tilepad 1.3's own copies of its apps. If a
  file couldn't be handled during the update (another NEMESIS package had its folder in use, or
  the update was cut short), the update's log or Tweaks → Support's log says so, and NEMESIS
  packages that change the same files may refuse to install until it's fixed. Use
  **`Tilepad-cleanup-usb.zip`** from the [latest release](https://github.com/KramerTech/gen5-Tilepad/releases/latest)
  the same way as the USB install, with the car parked and after the head unit has restarted once
  since the update. It finishes the move, writes `tilepad-cleanup.log` to the drive, and changes
  nothing on a head unit still running Tilepad 1. It only touches what Tilepad 1.3 wrote itself,
  never a file another NEMESIS package has a copy of, so it's safe to run again. Restart the head
  unit afterwards. If its log still lists something as `LEFT`, open an issue with that log.
  Removing Tilepad completely with `Tilepad-uninstall-usb.zip` also puts everything back.
- **Holding ★ does nothing.** Open NEMESIS Manager → Services and check that `tilepad/longstar`
  is running.
- **Tilepad won't open after installing.** If you previously installed a fork signed with a different
  key, uninstall the fork before installing the official release. If the install fails or you still
  can't open Tilepad, include the log from NEMESIS Manager → Logs → Copy to USB in your report.
- **A tweak you changed hasn't taken effect.** Switching one of the tweaks that change system files
  (Skip Startup Safety Brief, the track buttons, the nav handle and the pop-over) hands NEMESIS a
  small package to install or remove. NEMESIS does that in the background, usually within a minute,
  and then offers to restart the head unit; the change takes effect from that restart. The line
  under the tweak's checkbox says while NEMESIS is working on it, and when a change is still waiting
  for a restart.
- **A tweak is unavailable.** Select the tweak to see why. If NEMESIS refused its package, the reason
  is NEMESIS's own: usually another NEMESIS package already changes the same code, or the patch
  doesn't fit your firmware's build. Turn the tweak off and on again to retry. For a firmware that
  isn't supported yet, submit a compatibility report as described above. Other packages' LivePatch
  changes (ccNC for Gen5W's, for example) don't stop the other tweaks, which check the firmware's
  own files underneath.
- **Tweaks shows an error after a firmware update with Tilepad 1.3.8 or earlier.** Those versions
  can get stuck on an error about a changed file. Install the latest Tilepad from its USB update
  bundle (`Tilepad-update-usb.zip` on the
  [releases page](https://github.com/KramerTech/gen5-Tilepad/releases)) to clear it. With Tilepad 2,
  NEMESIS checks each patched file against the firmware at every start: after a firmware update it
  shows the new original and rebuilds the tweak's patch for it.
- **Check for Updates fails.** It needs Wi-Fi with internet access, and the head unit's clock has
  to be set before GitHub's certificate can be checked. The message in Package Manager says which
  one is the problem.
- **The install window says “Restart Needed”.** The updates were installed, but the head unit
  didn't restart on its own. Tap **Close**, then turn the car off and on again.
- **The install window says “Nothing Was Installed”.** Tap **Close**, then open Package Manager
  to see what went wrong with each package.
- **A USB install, update or uninstall fails.** Read the `tilepad-install.log`,
  `tilepad-update.log` or `tilepad-uninstall.log` that it wrote to the drive. NEMESIS's own log is
  under NEMESIS Manager → Logs → Copy to USB.
- **Anything else.** Save a support log by opening **Tweaks and Settings** → **Support** and
  tapping **Save Log to USB**, then open a
  [problem report](https://github.com/KramerTech/gen5-Tilepad/issues/new?template=problem.md), as
  described above.

## More

[docs/TECHNICAL.md](docs/TECHNICAL.md) explains how Tilepad works and how to build and release it.

Credits: [NEMESIS](https://github.com/xwtk/hmg_nemesis), Launchpad by paytondev,
[Ioniq5_CAN](https://github.com/tylerharvey/Ioniq5_CAN),
[gen5w-utils](https://github.com/Helloyunho/gen5w-utils).

## Contributing

Pull requests are welcome. Each one should be a single bug fix or feature that has been tested on
a car. Please attach a support log, include screenshots of anything that appears on screen, and
check that uninstalling Tilepad still puts the car back the way it was. The details, and the rules
the code follows, are in [CONTRIBUTING.md](CONTRIBUTING.md).

## License

Copyright © 2026 Sean Kramer. Tilepad is free software under the
[GNU General Public License v3.0](LICENSE). You can use it, change it, share it and sell it, as
long as anything you distribute that is built from it is also under GPLv3 and comes with its
source.

These parts aren't Tilepad's to license, and the license doesn't cover them:

- The preconditioning backend comes from [Launchpad](https://github.com/paytondevs/gen5w-preconditioning)
  by paytondev. Launchpad has no license, so paytondev keeps all rights to it. That covers
  `OemVehicleClient`, `PreconditioningController`, `PreconditioningProfile`,
  `PreconditioningService`, `PreconditioningSnapshot` and `VehiclePort` in
  `app/src/main/java/com/tilepad/`, and `PreconditioningControllerTest` and
  `PreconditioningProfileTest` in `app/src/test/java/com/tilepad/`.
- The patch recipes in `tools/tweaks/recipes/` contain hashes, offsets and short runs of
  bytes from Hyundai's and Kia's own software, which belong to them. So do the LivePatch packs in
  `livepatch/*/pack/`: they hold fingerprints of Hyundai's app code (class and method names and
  hashes), Tilepad's edits in Hyundai's code, and, for a few firmware builds, whole Hyundai methods
  as Tilepad changes them.
- Code based on [Cabinwright tweaks](https://github.com/cabinwright/tweaks) keeps its MIT license,
  which is in `nemesis-package/notices/Cabinwright-MIT.txt`.
- Tilepad's package includes NEMESIS's Enable Wireless Features package, unchanged from the
  NEMESIS store (`third_party/wireless.projection/`, and `wireless/` in the package). It's under
  the GNU Affero General Public License v3.0, whose text is beside it, and its source is
  [its repository](https://github.com/xwtk/wireless.projection); the source of its one compiled
  file is copied beside it too.
