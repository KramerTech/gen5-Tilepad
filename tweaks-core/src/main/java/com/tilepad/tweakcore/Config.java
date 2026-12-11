package com.tilepad.tweakcore;

import java.util.Properties;

/** Closed schema: configuration is data, never shell code. Temperature is stored in tenths C. */
public final class Config {
    public static final String[] IDS = {"dst", "consent", "heaters", "ventilation", "tracks", "nav", "popover", "sync", "driveronly", "projection", "chargeaway", "ota"};
    public final Properties values;
    public Config(Properties values) { this.values = values; }
    public boolean enabled(String id) { return "true".equals(values.getProperty(id, "false")); }
    public String get(String key) {
        if (!values.containsKey(key)) {
            String derived = seatDefault(key);
            if (derived != null) return derived;
        }
        if (isTileKey(key)) return values.getProperty(key, "true");
        switch (key) {
            case "region": return values.getProperty(key, "us");
            case "threshold": return values.getProperty(key, "100");
            case "driver": case "wheel": return values.getProperty(key, "true");
            case "passenger": return values.getProperty(key, "false");
            case "driverLevel": case "passengerLevel": return values.getProperty(key, "3");
            case "units": return values.getProperty(key, "F");
            case "ventLow": return values.getProperty(key, "270");
            case "ventMedium": return values.getProperty(key, "300");
            case "ventHigh": return values.getProperty(key, "320");
            case "ventDriver": return values.getProperty(key, "true");
            case "ventPassenger": return values.getProperty(key, "false");
            case "ventUnits": return values.getProperty(key, "F");
            case "homeLat": case "homeLon": return values.getProperty(key, "");
            default: return values.getProperty(key, "false");
        }
    }
    /**
     * Each heater and each seat level has its own threshold and switch (wheelAt, driver1At…, driver1…;
     * ventDriver1At…, ventDriver1…). Until they're saved, they come from the settings before them: a
     * car that set Automatic Heaters up with one threshold and a level per seat keeps exactly that (only
     * that level on, at that threshold), and Automatic Ventilation's shared thresholds go to both seats.
     * A fresh install starts at 55, 50 and 45 °F, the wheel at 55 °F.
     */
    private String seatDefault(String key) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(driver|passenger)([123])(At)?").matcher(key);
        if (key.equals("wheelAt")) return legacyHeaters() ? get("threshold") : Integer.toString(FRESH_HEAT[0]);
        if (m.matches()) {
            String seat = m.group(1); int level = Integer.parseInt(m.group(2)); boolean at = m.group(3) != null;
            if (!legacyHeaters()) return at ? Integer.toString(FRESH_HEAT[level - 1]) : Boolean.toString(seat.equals("driver"));
            if (!at) return Boolean.toString(checked(seat) && number(seat + "Level") == level);
            int[] t = FRESH_HEAT.clone();
            spaced(t, number(seat + "Level"), number("threshold"), -LEGACY_GAP);
            return Integer.toString(t[level - 1]);
        }
        m = java.util.regex.Pattern.compile("vent(Driver|Passenger)([123])(At)?").matcher(key);
        if (m.matches()) {
            int level = Integer.parseInt(m.group(2));
            if (m.group(3) == null) return get("vent" + m.group(1));
            return get(level == 1 ? "ventLow" : level == 2 ? "ventMedium" : "ventHigh");
        }
        return null;
    }
    /**
     * Automatic Heaters was set up before per-level thresholds: switched on, or one of its old settings
     * changed from its default. (Old defaults written out are no setup: they mean what nothing does.)
     */
    private boolean legacyHeaters() {
        String[][] defaults = {{"threshold", "100"}, {"driver", "true"}, {"passenger", "false"}, {"driverLevel", "3"}, {"passengerLevel", "3"}};
        for (String[] d : defaults) if (values.containsKey(d[0]) && !values.getProperty(d[0]).equals(d[1])) return true;
        return enabled("heaters");
    }
    /** Tenths of a °C for 55, 50 and 45 °F: Low, Medium and High on a fresh install, and the wheel at Low's. */
    static final int[] FRESH_HEAT = {128, 100, 72};
    /** About one °F, in tenths of a °C: how far apart a migrated seat's other levels are kept. */
    static final int LEGACY_GAP = 6;
    /**
     * Sets level (1..3) of a seat's thresholds to value, then moves the others just enough to keep them in
     * order, step apart: step < 0 for heat (each stronger level colder), > 0 for ventilation (warmer).
     */
    public static void spaced(int[] t, int level, int value, int step) {
        t[level - 1] = value;
        for (int i = level; i < 3; i++) t[i] = step < 0 ? Math.min(t[i], t[i - 1] + step) : Math.max(t[i], t[i - 1] + step);
        for (int i = level - 2; i >= 0; i--) t[i] = step < 0 ? Math.max(t[i], t[i + 1] - step) : Math.min(t[i], t[i + 1] - step);
    }
    /**
     * Keeps a seat's heat and ventilation apart, so no temperature both heats and ventilates it: Low
     * heat (the warmest heat level) stays at least gap below Low ventilation (the coolest). The side
     * moved last stays where it was put; the other moves out of its way, each of its levels only as far
     * as it must, still gap apart. heat and vent are the seat's Low, Medium and High thresholds.
     */
    public static void apart(int[] heat, int[] vent, boolean heatMoved, int gap) {
        if (vent[0] - heat[0] >= gap) return;
        if (heatMoved) spaced(vent, 1, heat[0] + gap, gap);
        else spaced(heat, 1, vent[0] - gap, -gap);
    }
    /**
     * Sets level (1..3) of a seat's heat (heatSide) or ventilation to value, in whole degrees of one
     * unit within lo…hi: that side's other levels move along to stay a degree apart (spaced). For a
     * seat with both (coupled), the value is held where all six levels still fit and the other side
     * moves out of its way (apart); otherwise the other side is left as it is.
     */
    public static void step(int[] heat, int[] vent, boolean heatSide, int level, int value, int lo, int hi, boolean coupled) {
        int room = coupled ? 3 : 0;
        int min = heatSide ? lo + 3 - level : lo + level - 1 + room, max = heatSide ? hi - (level - 1) - room : hi - 3 + level;
        spaced(heatSide ? heat : vent, level, Math.max(min, Math.min(max, value)), heatSide ? -1 : 1);
        if (!coupled) return;
        apart(heat, vent, heatSide, 1);
        for (int i = 0; i < 3; i++) { heat[i] = Math.max(lo, Math.min(hi, heat[i])); vent[i] = Math.max(lo, Math.min(hi, vent[i])); }
    }
    /**
     * Puts a seat's levels, just rounded to whole degrees of another unit, back in order within lo…hi:
     * each kind a degree apart again from Low, or back from the end of the range where its strongest
     * level would pass it. For a seat with both (coupled), the ventilation then moves out of the heat's
     * way (apart), and the heat moves down only where the ventilation has no room above it.
     */
    public static void fit(int[] heat, int[] vent, int lo, int hi, boolean coupled) {
        fitKind(heat, lo, -1);
        fitKind(vent, hi, 1);
        if (!coupled) return;
        apart(heat, vent, true, 1);
        if (vent[2] > hi) { fitKind(vent, hi, 1); apart(heat, vent, false, 1); }
    }
    /** One kind's levels spaced from Low (step < 0 heat, > 0 ventilation), its strongest no further than end. */
    private static void fitKind(int[] t, int end, int step) {
        spaced(t, 1, t[0], step);
        if (step < 0 ? t[2] < end : t[2] > end) spaced(t, 3, end, step);
    }
    /** Seat keys: "driver" or "passenger" (heat), "ventDriver" or "ventPassenger". */
    public static String[] levelKeys(String seat) { return new String[]{seat + "1", seat + "2", seat + "3"}; }
    public static String[] levelThresholds(String seat) { return new String[]{seat + "1At", seat + "2At", seat + "3At"}; }

    public boolean changedFrom(Config previous, String key) {
        return previous == null || !get(key).equals(previous.get(key));
    }
    /** Tweaks that change system files and take effect at the next head-unit restart. */
    public static final String[] FILE_IDS = {"consent", "tracks", "nav", "popover"};
    public boolean staticChanged(Config previous) {
        for (String id : FILE_IDS) if (changedFrom(previous, id)) return true;
        return false;
    }
    public boolean dstChanged(Config previous) { return changedFrom(previous, "dst") || changedFrom(previous, "region"); }
    public boolean needsVehicleCheck(Config previous) {
        return (enabled("dst") && dstChanged(previous)) || (enabled("heaters") && changedFrom(previous, "heaters"))
            || (enabled("ventilation") && changedFrom(previous, "ventilation"))
            || (enabled("tracks") && changedFrom(previous, "tracks")) || (enabled("sync") && changedFrom(previous, "sync"))
            || (enabled("driveronly") && changedFrom(previous, "driveronly"));
    }
    public boolean needsDualZoneCheck(Config previous) {
        return (enabled("sync") && changedFrom(previous, "sync")) || (enabled("driveronly") && changedFrom(previous, "driveronly"));
    }
    public boolean sameSettings(Config other) {
        for (String id : IDS) if (changedFrom(other, id)) return false;
        for (String key : HEATER_OPTIONS) if (changedFrom(other, key)) return false;
        for (String key : VENTILATION_OPTIONS) if (changedFrom(other, key)) return false;
        for (String key : TILE_KEYS) if (changedFrom(other, key)) return false;
        return !changedFrom(other, "region") && !changedFrom(other, "homeLat") && !changedFrom(other, "homeLon");
    }
    public boolean hasHome() { return !get("homeLat").isEmpty() && !get("homeLon").isEmpty(); }
    public void validateHome() {
        if (get("homeLat").isEmpty() != get("homeLon").isEmpty()) throw new IllegalArgumentException("Both Home coordinates are required");
        if (hasHome() && (!VehicleLocation.coordinate(Double.parseDouble(get("homeLat")), 90)
            || !VehicleLocation.coordinate(Double.parseDouble(get("homeLon")), 180))) throw new IllegalArgumentException("Invalid Home coordinates");
    }
    public int number(String key) { return Integer.parseInt(get(key)); }
    public boolean checked(String key) { return "true".equals(get(key)); }
    public void set(String key, String value) {
        // The driver's go-ahead for a tweak on firmware Tilepad couldn't fully check (Platform.requireTweak).
        if (key.startsWith("allow.") && isId(key.substring(6))) {
            if (!value.matches("[0-9a-f:]*")) throw new IllegalArgumentException("Invalid go-ahead");
            values.setProperty(key, value);
            return;
        }
        if (isId(key) || key.equals("driver") || key.equals("passenger") || key.equals("wheel") || key.equals("ventDriver") || key.equals("ventPassenger")
            || key.matches("(driver|passenger|ventDriver|ventPassenger)[123]") || isTileKey(key)) {
            if (!value.equals("true") && !value.equals("false")) throw new IllegalArgumentException("Expected on or off");
        } else switch (key) {
            case "region":
                if (!value.equals("us") && !value.equals("eu") && !value.equals("none")) throw new IllegalArgumentException("Unknown DST region");
                break;
            case "units": case "ventUnits":
                if (!value.equals("C") && !value.equals("F")) throw new IllegalArgumentException("Unknown temperature unit");
                break;
            case "homeLat": case "homeLon":
                if (!value.isEmpty() && !VehicleLocation.coordinate(Double.parseDouble(value), key.equals("homeLat") ? 90 : 180))
                    throw new IllegalArgumentException("Invalid Home coordinate");
                break;
            case "threshold": case "ventLow": case "ventMedium": case "ventHigh": case "wheelAt": range(value, -400, 600); break;
            case "driverLevel": case "passengerLevel": range(value, 1, 3); break;
            default:
                if (!key.matches("(driver|passenger|ventDriver|ventPassenger)[123]At")) throw new IllegalArgumentException("Unknown setting: " + key);
                range(value, -400, 600);
        }
        values.setProperty(key, value);
    }
    /** The tweaks that call the car's services, which Platform.requireTweak admits per firmware. */
    public static final String[] VEHICLE_IDS = {"dst", "heaters", "ventilation", "tracks", "sync", "driveronly", "projection", "chargeaway"};
    public static boolean isVehicleTweak(String id) { for (String v : VEHICLE_IDS) if (v.equals(id)) return true; return false; }
    public static boolean isId(String key) { for (String id : IDS) if (id.equals(key)) return true; return false; }
    public static final String[] HEATER_OPTIONS = {"threshold", "units", "driver", "wheel", "passenger", "driverLevel", "passengerLevel", "wheelAt",
        "driver1", "driver2", "driver3", "driver1At", "driver2At", "driver3At", "passenger1", "passenger2", "passenger3", "passenger1At", "passenger2At", "passenger3At"};
    public static boolean isHeaterOption(String key) {
        for (String option : HEATER_OPTIONS) if (option.equals(key)) return true;
        return false;
    }
    /**
     * The launcher's system tiles that can be hidden (Tweaks › System Tiles, or the tile's minus badge
     * in the launcher's edit mode): each shown unless set to false. Tweaks and Settings and Add aren't
     * here: they're always shown, being the ways back to this setting and to new shortcuts.
     */
    public static final String[] TILE_KEYS = {"tileWifi", "tileAdb", "tileNemesis", "tilePrecondition", "tileReboot", "tileChargePort",
        "tileHeatDriver", "tileHeatPassenger", "tileHeatWheel", "tileVentDriver", "tileVentPassenger", "tileKofi"};
    public static boolean isTileKey(String key) {
        for (String k : TILE_KEYS) if (k.equals(key)) return true;
        return false;
    }
    public static final String[] VENTILATION_OPTIONS = {"ventLow", "ventMedium", "ventHigh", "ventUnits", "ventDriver", "ventPassenger",
        "ventDriver1", "ventDriver2", "ventDriver3", "ventDriver1At", "ventDriver2At", "ventDriver3At",
        "ventPassenger1", "ventPassenger2", "ventPassenger3", "ventPassenger1At", "ventPassenger2At", "ventPassenger3At"};
    public static boolean isVentilationOption(String key) {
        for (String option : VENTILATION_OPTIONS) if (option.equals(key)) return true;
        return false;
    }
    private static void range(String value, int min, int max) {
        int n = Integer.parseInt(value);
        if (n < min || n > max) throw new IllegalArgumentException("Value outside " + min + "…" + max);
    }
}
