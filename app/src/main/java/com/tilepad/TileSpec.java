package com.tilepad;

/**
 * One square on the grid. Core tiles are Tilepad's own features (system tiles); shortcuts point at an
 * activity. Every tile has a slot (its square, counted row by row across each page), or -1 until the
 * grid gives it one.
 */
final class TileSpec {
    enum Kind {
        WIFI("core:wifi", "tileWifi"), ADB("core:adb", "tileAdb"), PRECONDITION("core:precondition", "tilePrecondition"),
        TWEAKS("core:tweaks", null), NEMESIS("core:nemesis", "tileNemesis"), REBOOT("core:reboot", "tileReboot"),
        CHARGE_PORT("core:chargeport", "tileChargePort"),
        HEAT_DRIVER("core:heatdriver", "tileHeatDriver"), HEAT_PASSENGER("core:heatpassenger", "tileHeatPassenger"),
        HEAT_WHEEL("core:heatwheel", "tileHeatWheel"), VENT_DRIVER("core:ventdriver", "tileVentDriver"),
        VENT_PASSENGER("core:ventpassenger", "tileVentPassenger"),
        /** Support Tilepad: the Ko-fi QR code (KofiCard). */
        KOFI("core:kofi", "tileKofi"),
        /** Edit mode's Add shortcut square in every empty slot; never in the tile list (older lists' copy is dropped). */
        ADD("core:add", null), SHORTCUT(null, null);

        final String coreId;
        /** Its Tweaks › System Tiles setting, for a system tile that can be hidden; null for one that can't. */
        final String tileKey;
        Kind(String coreId, String tileKey) { this.coreId = coreId; this.tileKey = tileKey; }
    }

    /** Default order for a fresh install; also the order missing core tiles are restored in. */
    static final Kind[] CORE = {Kind.WIFI, Kind.ADB, Kind.PRECONDITION, Kind.TWEAKS, Kind.NEMESIS, Kind.REBOOT, Kind.CHARGE_PORT,
        Kind.HEAT_DRIVER, Kind.HEAT_PASSENGER, Kind.HEAT_WHEEL, Kind.VENT_DRIVER, Kind.VENT_PASSENGER, Kind.KOFI};
    /**
     * A fresh install's square for each system tile, on a 6 × 2 page: ADB, Wi-Fi, Nemesis Manager, an
     * open square, Steering Wheel Heat and Support Tilepad over Tweaks, Precondition, Reboot Head
     * Unit, Open Charge Port Door, Driver Seat Heat and Passenger Seat Heat; the seat vents start page
     * two. A tile this car doesn't show leaves its square open.
     */
    static int defaultSlot(Kind kind) {
        switch (kind) {
            case ADB: return 0;
            case WIFI: return 1;
            case NEMESIS: return 2;
            case HEAT_WHEEL: return 4;
            case KOFI: return 5;
            case TWEAKS: return 6;
            case PRECONDITION: return 7;
            case REBOOT: return 8;
            case CHARGE_PORT: return 9;
            case HEAT_DRIVER: return 10;
            case HEAT_PASSENGER: return 11;
            case VENT_DRIVER: return 12;
            case VENT_PASSENGER: return 13;
            default: return -1;
        }
    }
    /**
     * Where the system tiles start on page one row-major in three columns: Wi-Fi, ADB, Nemesis Manager
     * over Tweaks, Precondition, Reboot Head Unit. Only a start: they move and hide like any other tile.
     */
    static final Kind[] BLOCK = {Kind.WIFI, Kind.ADB, Kind.NEMESIS, Kind.TWEAKS, Kind.PRECONDITION, Kind.REBOOT};

    final String id;
    final Kind kind;
    /** Flattened short component name, shortcuts only. */
    final String component;
    /** Whether the activity declared MAIN + LAUNCHER when it was added (adds CATEGORY_LAUNCHER on open). */
    final boolean launcher;
    /** User-chosen name for a shortcut, or null to use the activity's own label. */
    final String label;
    /** Its square: row-major across each page, pages one after another; -1 until placed. */
    final int slot;

    private TileSpec(String id, Kind kind, String component, boolean launcher, String label, int slot) {
        this.id = id; this.kind = kind; this.component = component;
        this.launcher = launcher; this.label = label; this.slot = slot;
    }

    static TileSpec core(Kind kind) {
        if (kind == Kind.SHORTCUT) throw new IllegalArgumentException("Not a core tile");
        return new TileSpec(kind.coreId, kind, null, false, null, -1);
    }

    static TileSpec shortcut(String component, boolean launcher, String label) {
        return new TileSpec("sc:" + component, Kind.SHORTCUT, component, launcher, emptyToNull(label), -1);
    }

    boolean isCore() { return kind != Kind.SHORTCUT; }

    boolean isStatus() {
        return kind == Kind.WIFI || kind == Kind.ADB || kind == Kind.PRECONDITION || kind == Kind.TWEAKS;
    }

    /** Whether edit mode offers a minus badge: a shortcut is removed, a system tile with a setting is hidden. */
    boolean removable() { return !isCore() || kind.tileKey != null; }

    TileSpec withLabel(String value) {
        return new TileSpec(id, kind, component, launcher, emptyToNull(value), slot);
    }

    TileSpec withSlot(int value) {
        return new TileSpec(id, kind, component, launcher, label, value);
    }

    private static String emptyToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
