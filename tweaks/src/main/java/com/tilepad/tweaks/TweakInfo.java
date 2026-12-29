package com.tilepad.tweaks;

final class TweakInfo {
    final String id, title, summary, help;
    final boolean options, restart;
    // The line under the checkbox: on/off, and for file tweaks the wait for a head-unit restart.
    // Tweaks with settings keep their own runtime status instead. A tweak's runtime status, if
    // any, is shown under this line.
    private String on, off, onPending, offPending;
    /** Left-pane label when it differs from the checkbox title. */
    String rail;
    /** A second checkbox shown with this one (the nav handle under the pop-over); it has no left-pane entry. */
    TweakInfo companion;
    TweakInfo(String id, String title, String summary, boolean options, boolean restart, String help) {
        this.id = id; this.title = title; this.summary = summary; this.options = options; this.restart = restart; this.help = help;
    }
    private TweakInfo states(String on, String off, String onPending, String offPending) {
        this.on = on; this.off = off; this.onPending = onPending; this.offPending = offPending; return this;
    }
    private TweakInfo with(String label, TweakInfo second) { rail = label; companion = second; return this; }
    String railTitle() { return rail != null ? rail : title; }
    /** The current state in a sentence or two, or null for tweaks with settings, which show their runtime status. */
    String state(boolean enabled, boolean pending) {
        if (off == null) return null;
        if (enabled) return pending && onPending != null ? onPending : on;
        return pending && offPending != null ? offPending : off;
    }

    private static final TweakInfo NAV = new TweakInfo("nav", "Hide Right-Hand Nav Handle", "Hides the nav handle at the right edge of most screens and keeps **Split Screen** off.", false, true,
            "The nav handle is the semicircle on the right edge of the screen that shows in most apps. Tapping it opens **Split Screen**: a panel over the right third of the screen that stays on top of every app, showing navigation, media, a clock or whichever page you picked in its settings. The right-hand pop-over is part of the same panel. Hiding the handle stops it from appearing at all, rather than closing it each time it shows up.\n\n"
            + "The handle is also the only way to close **Split Screen**, so hiding it turns **Split Screen** off completely. Tilepad turns it off after every startup and whenever a driver logs in, since each driver keeps their own setting, so the panel can't get stuck open with nothing to close it. Without the handle, use the car's physical buttons to get to navigation.\n\n"
            + "The handle is always hidden while the right-hand pop-over is disabled. With the pop-over allowed, you can hide the handle on its own. Each is its own small NEMESIS package that changes a different part of the same app, so changing one doesn't undo the other. Turning either on or off takes effect after the head unit restarts. If NEMESIS can't apply it to your firmware, or another package already changes the same code, this tweak shows NEMESIS's reason.").states(
            "The nav handle (the semicircle on the right edge that opens **Split Screen**) is globally hidden, and **Split Screen** is kept off.",
            "The nav handle, the semicircle on the right side of the screen that opens **Split Screen**, shows in most apps.",
            "The nav handle will be hidden and **Split Screen** turned off after the next head-unit restart. Until then, the handle still shows.",
            "The nav handle comes back after the next head-unit restart. Until then, it stays hidden and **Split Screen** stays off.");

    /** Automatic Heaters' and Automatic Ventilation's pages: under the title, what each does and the passenger rule. */
    static final String HEAT_SUMMARY = "Starts the selected heaters when the outdoor temp is at or below the threshold.";
    static final String PASSENGER_HEAT = "Passenger heaters only turn on once the passenger seatbelt is buckled. They stay off if you're driving alone.";
    static final String VENT_SUMMARY = "Starts the selected ventilation when the outdoor temp is at or above the threshold.";
    static final String PASSENGER_VENTILATION = "Passenger ventilation only turns on once the passenger seatbelt is buckled. It stays off if you're driving alone.";

    /** Charge-Away's line while it's on with no Home saved yet. */
    static final String CHARGE_AWAY_NO_HOME = "Set your current location as Home to begin. Until then, your current **Scheduled Charging** settings will be left untouched.";

    /** Every tweak, for lookups by id. */
    static final TweakInfo[] ALL = {
        new TweakInfo("dst", "Automatic Daylight Saving Time", "Keeps the head unit’s daylight-saving switch in step with your region.", true, false,
            "Turns Hyundai's own daylight-saving setting on and off for you. The time zone you picked in Hyundai's Date/Time settings stays as it is. This only adds or removes the seasonal hour, and keeps the factory daylight-saving checkbox in step.\n\n"
            + "Choose US/Canada, Europe or No daylight saving in the middle pane. US/Canada changes on the second Sunday in March and the first Sunday in November. Europe changes on the last Sundays of March and October at 01:00 UTC. The time zone alone can't tell where you live, so Arizona, Hawaii and other places without daylight saving need No daylight saving. These dates are built in and won't update themselves if the law changes.\n\n"
            + "Works offline as long as the clock is right. It checks when the head unit starts, when the clock, time zone or date changes, when the screen wakes, and at the next scheduled change. It doesn't check every minute. While it's on, it overrides daylight-saving changes you make by hand. Turning it off puts the previous setting back, if Tilepad's change is still in place. If it can't read the clock or the car's settings, this tweak's entry says so instead of guessing."),
        new TweakInfo("consent", "Skip Startup Safety Brief", "Goes straight past the confirmation screen at head-unit startup.", false, true,
            "Stops the safety brief from appearing when the head unit starts. Tilepad tells the system the brief was accepted, the same way pressing **Confirm** does, so everything else starts normally. It doesn't wait for the screen to appear and tap **Confirm** for you.\n\n"
            + "Only startup changes. The same screen is also the driver picker, so it still shows when you switch drivers, enter a driver profile's password, or after a software update. At startup the current driver stays selected, and a profile with a password isn't asked for it then.\n\n"
            + "Tilepad hands NEMESIS a small package that patches the system app as it starts. The file itself is never changed, and turning the tweak off removes the package. Turning it on or off takes effect after the head unit fully restarts, which NEMESIS offers to do once the package is in place. Turning the car off and on may leave the head unit running, so the change may not apply until it actually restarts.\n\n"
            + "This only skips the reminder. It doesn't change driving restrictions, driver-assistance systems or any vehicle safety features. If another NEMESIS package already changes the same code, NEMESIS refuses and this tweak shows its reason.").states(
            "The safety brief is skipped, so the head unit goes straight to the home screen when it starts.",
            "The safety brief shows every time the head unit starts, and you need to press **Confirm** to dismiss it.",
            "This takes effect after the next head-unit restart. Until then, the safety brief still shows.",
            "This turns off after the next head-unit restart. Until then, the safety brief is still skipped."),
        new TweakInfo("heaters", "Automatic Heaters", "When you turn the car on in the cold, switches on only the heaters you select.", true, false,
            "Each time you turn the car on, Tilepad reads the outside temperature. For each seat it turns on the strongest level whose threshold the temperature is at or below, checking High, then Medium, then Low, and skipping any level you've switched off. The steering wheel has one threshold of its own. Only turn on heaters your car has.\n\n"
            + "The passenger seat only heats when someone is sitting there. If it's cold enough for one of its levels when the car is turned on, Tilepad waits for the front passenger's seat belt to be buckled, reads the temperature again then, and heats the seat at the level that reading calls for, whether that's right away or later in the drive. If nobody buckles up before the car is turned off, the seat stays off. The car doesn't report seat weight to the head unit, so the seat belt is the only sign of a passenger.\n\n"
            + "A seat's levels stay at least one degree apart: High is always colder than Medium, and Medium colder than Low. Moving one pushes the others along. On a seat that's also ventilated, its heat stays at least one degree below its ventilation: moving a heat level up to the seat's ventilation pushes the ventilation up with it. Thresholds are whole degrees in °F or °C, and switching units rounds each one and keeps them apart. The °F/°C switch is the car's own unit setting (General Settings › Units), so changing it here also changes the climate screen and the instrument cluster, and a change there shows here. If the car doesn't report a valid outside temperature within two minutes of being turned on, nothing is heated that drive.\n\n"
            + "A heater that's switched on is outlined in blue. One Tilepad started this drive is orange, with the outside temperature it read and the threshold it met. Changes apply the next time you turn the car on. Tilepad turns each heater on once per drive and never fights your changes afterwards. Turning this tweak off stops it for future drives and leaves the heaters as they are. The car still has to allow heating for a heater to come on."),
        new TweakInfo("ventilation", "Automatic Ventilation", "When you turn the car on in warm weather, switches on the ventilation of the seats you select.", true, false,
            "Each time you turn the car on, Tilepad reads the outside temperature. For each seat it turns on the strongest ventilation level whose threshold the temperature is at or above, checking High, then Medium, then Low, and skipping any level you've switched off. Only seats fitted with ventilation are cooled. The steering wheel isn't affected.\n\n"
            + "The passenger seat is only ventilated when someone is sitting there. If it's warm enough for one of its levels when the car is turned on, Tilepad waits for the front passenger's seat belt to be buckled, reads the temperature again then, and ventilates the seat at the level that reading calls for, whether that's right away or later in the drive. If nobody buckles up before the car is turned off, the seat stays off. The car doesn't report seat weight to the head unit, so the seat belt is the only sign of a passenger.\n\n"
            + "A seat's levels stay at least one degree apart: High is always warmer than Medium, and Medium warmer than Low. Moving one pushes the others along. On a seat that's also heated, its ventilation stays at least one degree above its heat: moving a ventilation level down to the seat's heat pushes the heat down with it. Thresholds are whole degrees in °F or °C, and switching units rounds each one and keeps them apart. The °F/°C switch is the car's own unit setting (General Settings › Units), so changing it here also changes the climate screen and the instrument cluster, and a change there shows here. If the car doesn't report a valid outside temperature within two minutes of being turned on, nothing changes that drive.\n\n"
            + "This tweak and Automatic Heaters each work with or without the other. A seat is never both heated and ventilated: if Automatic Heaters is on and one of that seat's heat levels is met, heating wins for that seat.\n\n"
            + "A level that's switched on is outlined in blue. One Tilepad started this drive is orange, with the outside temperature it read and the threshold it met. Changes apply the next time you turn the car on. Tilepad requests each seat's ventilation once per drive and never fights your changes afterwards. Turning this tweak off stops it for future drives and leaves the seats as they are."),
        new TweakInfo("tracks", "Swap Steering-Wheel Track Buttons", "Up selects the next track; down selects the previous track.", false, true,
            "Swaps the steering-wheel track buttons so up goes to the next track and down goes back. Where the radio uses these buttons to step through stations, they're swapped the same way. The knob and other buttons are unchanged.\n\n"
            + "Only the two track-button entries in the key layout file the car loads change, and they're the same on every model. Nothing runs in the background. The car only reads key layouts when it starts, so restart the head unit after turning this on or off.\n\n"
            + "The original layout file is never changed: NEMESIS shows a swapped copy over it, and turning this off removes the copy. If the layout file isn't what Tilepad expects, NEMESIS refuses and this tweak shows why.").states(
            "The steering-wheel track buttons are swapped: up skips to the next track, and down goes back.",
            "The steering-wheel track buttons work Hyundai's default way: up goes back a track, and down skips ahead.",
            "The buttons will be swapped after the next head-unit restart. Until then, they still work the default way.",
            "The buttons go back to Hyundai's default after the next head-unit restart. Until then, they stay swapped."),
        new TweakInfo("popover", "Disable Right-Hand Pop-Over", "Stops transient media and information panels covering your screen.", false, true,
            "Stops the panel that slides in on the right side of the screen, for example when the track changes. This includes the media and information pop-over and the notices that physical buttons force onto it. It's blocked before it shows, not closed after it covers your screen.\n\n"
            + "The pop-over is part of Hyundai's **Split Screen**, the right-hand panel the nav handle opens. Disabling the pop-over also hides the nav handle, which turns **Split Screen** off completely, as described below.\n\n"
            + "The car's Display settings have a Media change notifications option, but it still lets button presses show notices. This tweak blocks those too, and leaves your Display setting as it was for when you turn the tweak off.\n\n"
            + "This blocks everything that uses that right-hand panel, not just track changes. It doesn't affect the HUD, media playback, full-screen navigation or the reversing camera.\n\n"
            + "Restart the head unit after turning it on or off. The original file is never changed, and turning this off keeps your nav handle choice. If another NEMESIS package already changes this panel, NEMESIS refuses and this tweak shows its reason.\n\n"
            + NAV.help).states(
            "Media and information pop-overs are blocked, so they no longer cover the right side of the screen.",
            "Media and information pop-overs appear on the right side of the screen, for example when the track changes.",
            "Pop-overs will be blocked after the next head-unit restart. Until then, they still appear.",
            "Pop-overs come back after the next head-unit restart. Until then, they stay blocked.")
            .with("Right-Hand Pop-Over Settings", NAV),
        NAV,
        new TweakInfo("sync", "Maintain Climate Sync", "Locks the passenger temperature to yours, so the two sides never differ.", false, false,
            "Keeps the driver and passenger temperatures together. When the passenger temperature is changed, with the passenger buttons or the climate screen, the driver temperature is moved to the same setting and **Sync** is turned straight back on. Either side's buttons then adjust the whole cabin. If the driver temperature is changed while the driver side is still catching up, the driver's new setting wins and the passenger side follows it.\n\n"
            + "Turning **Sync** off yourself in the climate settings pauses the lock, so you can set the two sides apart when you want to. The lock resumes when **Sync** is pressed again or the car is next turned on.\n\n"
            + "The passenger buttons are handled by the climate controller itself, not the head unit, so Tilepad follows each press rather than replacing it: you may see the two temperatures differ for a moment and **Sync** blink off and on. The driver temperature is moved one step at a time, the same as pressing its own buttons.\n\n"
            + "Driver Only is left alone, so this works alongside Automatic Driver Only. Takes effect immediately; no restart is needed. Turning the tweak off leaves the climate as it is.").states(
            "The passenger and driver temperatures are locked together, and **Sync** stays on. Turning **Sync** off in the climate settings pauses the lock until **Sync** is pressed again or the car is next turned on.",
            "The passenger and driver temperatures can be set separately, as usual.",
            null,
            null),
        new TweakInfo("driveronly", "Automatic Driver Only", "Starts every drive with the **Driver Only** climate toggled enabled as long as there is no passenger present.", false, false,
            "Not recommended if you often have back-seat passengers: only the front passenger seat belt is watched, so with passengers only in the back the climate stays in Driver Only.\n\n"
            + "Each time the car is turned on, Tilepad switches the climate to **Driver Only**. Then Tilepad watches the passenger seat belt, checking once a second, and switches to **Sync** the first time the belt is buckled. The switch only goes one way: unbuckling doesn't return to **Driver Only** until the car is next turned on.\n\n"
            + "Drives follow the car itself, not the head unit, so a short stop counts as a new drive. If the climate is off, the change is made when you turn it on. Each step happens once per drive, so your own changes afterwards stay as you set them. The car's seat occupancy sensor isn't available to the head unit, so a passenger is only detected by the seat belt.\n\n"
            + "Takes effect immediately; no restart is needed. Turning the tweak off stops the automatic changes and leaves the climate as it is.").states(
            "The **Driver Only** climate setting will be selected by default each time the car turns on, unless or until the front-passenger seatbelt is buckled.",
            "The climate starts each drive in whatever mode it was last left in.",
            null,
            null),
        new TweakInfo("projection", "Auto-Open Phone Projection", "Opens Android Auto or CarPlay when it becomes available.", false, false,
            "When Android Auto or Apple CarPlay becomes available, opens it the same way the car's own connection pop-over does. Tilepad watches the connection itself, so this works even with Disable Right-Hand Pop-Over turned on.\n\n"
            + "It opens once per connection, including a phone that's already connected when you turn this on. If you leave Android Auto or CarPlay, Tilepad doesn't keep bringing it back. A new connection opens it again, and so does turning the car on while the phone is still connected. If it's already on screen, it's left alone. If a camera view is showing, Tilepad waits for it to close.\n\n"
            + "While this is on, Tilepad listens for connection changes and checks the connection every two seconds. It doesn't pair phones, turn on Wi-Fi, change projection settings or get around the car's own launch restrictions. Wired and wireless connections work the same way. Works only with supported firmware. Turning this off stops it opening automatically and leaves the current screen alone.").states(
            "Android Auto or CarPlay opens automatically when a connection becomes available.",
            "**Phone Projection** opens only when you or the stock system choose it.", null, null),
        new TweakInfo("chargeaway", "Charge-Away", "Turns off charging schedules away from Home, for a full charge at public chargers or while traveling.", true, false,
            "Turns off **Scheduled Charging** when you're away from Home and turns it back on when you return. This lets you get a full charge at public chargers or while traveling, even if you normally limit charging to off-peak hours at home.\n\n"
            + "Set Home while parked there, using the button in the middle pane. You can update or clear it later. Turning this tweak off keeps your saved Home.\n\n"
            + "While on, Tilepad checks the car's GPS every ten seconds. More than 1.5 miles (2.4 km) from Home, it turns **Scheduled Charging** off. Within 1 mile (1.6 km), it turns **Scheduled Charging** back on. In between, nothing changes, so **Scheduled Charging** doesn't flip back and forth near the edge. If the GPS fix is missing, old or imprecise, Tilepad waits for a better one.\n\n"
            + "Only the **Scheduled Charging** on/off switch changes. Your charging times, **Charge ONLY during Off-peak** choice and departure settings stay as you set them in **EV Settings**, so set those up there first.\n\n"
            + "While this is on, turning **Scheduled Charging** on or off by hand is corrected at the next check. To manage it yourself, turn this tweak off, and your current **Scheduled Charging** settings will be left untouched. If the car doesn't confirm a change after three tries, Tilepad stops asking until something changes.\n\n"
            + "Works only with the exact EV Settings app of a supported firmware.").states(
            "**Scheduled Charging** turns off more than 1.5 miles from Home and back on within 1 mile.",
            "Your current **Scheduled Charging** settings will be left untouched.", null, null),
        new TweakInfo("ota", "Disable OTA Client", "Stops the head unit's OTA client from checking for or downloading updates.", false, false,
            "Disables the head unit's OTA update client. While disabled, it cannot check for new updates, download them or show its update prompts. Takes effect immediately; no restart is needed.\n\n"
            + "Turning this tweak off or uninstalling Tilepad turns the client back on, even if it was already disabled when you turned this on. Updating Tilepad keeps it disabled.\n\n"
            + "An update already downloaded or staged may still be installed by the separate update agent. This does not disable modem updates or vehicle updates handled outside the head unit. USB update and recovery components are left in place.").states(
            "The head unit's OTA client is disabled, including its update checks, downloads and prompts.",
            "The head unit's OTA client can check for and download updates as usual.", null, null)
    };
    /** A left-pane entry after the tweaks, not a tweak: which of the launcher's system tiles show. */
    static final TweakInfo TILES = new TweakInfo("tiles", "System Tiles", "Chooses which of Tilepad's own tiles the launcher shows.", false, false,
        "Tilepad's own tiles (Wi-Fi, ADB, Nemesis Manager, Precondition, Reboot Head Unit, Open Charge Port Door, and the seat and steering wheel heat and vent buttons) can each be shown or hidden. Hiding one in the launcher, with the minus badge while you rearrange tiles, turns it off here too, and turning it back on here brings it back in the first free square. Like any tile, you can then drag it to any square.\n\n"
        + "The heat and vent tiles work like the car's own warmer buttons: each press steps from High down to Off, and they show the level the car reports. Each one only appears if the car has that heater or ventilated seat.\n\n"
        + "Only the tiles this car can use are listed: Precondition and Open Charge Port Door on an EV, and the heat and vent tiles for the heaters and ventilated seats it has.\n\n"
        + "Tweaks and Settings is always shown, since it's the way back to this page. To add a shortcut, hold any tile to rearrange them and tap an empty square.");
    /** A left-pane entry after the tweaks, not a tweak: this head unit's software, and a log for reporting a problem. */
    static final TweakInfo SUPPORT = new TweakInfo("support", "Support", "Saves a log to a USB drive for reporting a problem.", false, false,
        "If a tweak doesn't seem to take effect, or something happens that shouldn't, save a log while it's still going on, or as soon as you notice, before turning the car off. Attach it to a GitHub issue that says what you expected and what you saw instead. The log covers the last few minutes, so the sooner the better.\n\n"
        + "It holds this head unit's software version, the files the tweaks depend on and whether each is patched as set, Tilepad's settings and service log, which windows are on screen, which apps were opened, and the right-hand panel's and startup screen's messages about what they showed. Saving takes about a minute; keep the USB drive plugged in.\n\n"
        + "It leaves out your location and Home, and drops messages about media, calls, contacts, radio and driver profile names. Long numbers such as phone numbers are masked.");
    /** The left pane's last entry, not a tweak: installs and updates Tilepad and the packages linked to GitHub. */
    static final TweakInfo UPDATES = new TweakInfo("updates", "Package Manager", "Installs and updates Tilepad and linked NEMESIS packages straight from GitHub.", false, false,
        "Package Manager installs and updates NEMESIS packages straight from their developers' releases on GitHub, including ones that aren't in the NEMESIS Package Store. It lists only Tilepad and the packages you've linked to a GitHub repository, with their versions. A package installed from NEMESIS Manager or USB and never linked isn't touched: NEMESIS Manager keeps updating it.\n\n"
        + "Check for Updates asks GitHub for the latest releases, over Wi-Fi only: never the car's built-in modem. When everything is current, each version says (latest) and the button says Up to Date. When there are updates, tick the ones to install (ⓘ shows a release's notes), then Install. A full-screen window shows them downloading and installing, one after another, then the head unit restarts once, so the screen, including any camera feeds, is off for a minute or two. Do it while parked. Tilepad's settings and tweaks stay as they are. Untick everything to dismiss the updates instead.\n\n"
        + "Configure Other Software links a new package: type the GitHub user or organization it comes from, or pick one you looked up before, then pick its repository. Its repositories that mention NEMESIS are listed; Show All lists the rest. Before anything changes, it says what linking does: a package that's already installed on the car is only linked, and one that isn't gets installed, then updates the same way.\n\n"
        + "The bin beside a package uninstalls it, or only unlinks it so it stays installed and Package Manager stops updating it.\n\n"
        + "Every download must match the checksum GitHub publishes for it, and Tilepad's must also carry its release signature. Only link repositories you trust: their releases install with root access.");
    /**
     * The left pane: every tweak except companions, which show inside their partner's entry, then
     * Support and Package Manager. Charge-Away only for a car that can be plugged in.
     */
    static TweakInfo[] rail(boolean plugin) {
        java.util.List<TweakInfo> list = new java.util.ArrayList<>();
        for (TweakInfo t : ALL) if (t != NAV && (plugin || !t.id.equals("chargeaway"))) list.add(t);
        list.add(TILES);
        list.add(SUPPORT);
        list.add(UPDATES);
        return list.toArray(new TweakInfo[0]);
    }
    /** A left-pane entry for a page an installed package describes for itself. */
    static TweakInfo addon(String id, String title, String help) { return new TweakInfo(id, title, "", false, false, help); }
    /** The left pane as shown: rail(plugin), with the installed packages' pages after the tweaks, before System Tiles. */
    static java.util.List<TweakInfo> rail(java.util.List<TweakInfo> pages, boolean plugin) {
        java.util.List<TweakInfo> list = new java.util.ArrayList<>();
        for (TweakInfo t : rail(plugin)) {
            if (t == TILES) list.addAll(pages);
            list.add(t);
        }
        return list;
    }
    /** Whether two left panes show the same entries under the same titles. */
    static boolean sameRail(java.util.List<TweakInfo> a, java.util.List<TweakInfo> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!a.get(i).id.equals(b.get(i).id) || !a.get(i).railTitle().equals(b.get(i).railTitle())) return false;
        return true;
    }
    /** Where entry id is in rail; the first entry when it isn't there (a package page whose package went). */
    static int find(java.util.List<TweakInfo> rail, String id) {
        for (int i = 0; i < rail.size(); i++) if (rail.get(i).id.equals(id)) return i;
        return 0;
    }
    private TweakInfo() { this("", "", "", false, false, ""); }
}
