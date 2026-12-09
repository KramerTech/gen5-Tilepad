package com.tilepad;

import com.tilepad.tweakcore.SeatClimate;

/**
 * The heat and vent tiles: which this car has (its equipment options, kept between launches so the
 * grid doesn't wait on the car), what each shows, and what a press asks for, like the warmer popup's
 * buttons. No I/O here.
 */
final class ClimateTiles {
    /** The car's seats and wheel as last read. */
    static final class State {
        final int driver, passenger; final Boolean wheel;
        State(int driver, int passenger, Boolean wheel) { this.driver = driver; this.passenger = passenger; this.wheel = wheel; }
    }
    /** Equipment options: driver seat, passenger seat, wheel; -1 not read yet (no tiles until then). */
    final int driverOption, passengerOption, wheelOption;

    ClimateTiles(int driverOption, int passengerOption, int wheelOption) {
        this.driverOption = driverOption; this.passengerOption = passengerOption; this.wheelOption = wheelOption;
    }
    static ClimateTiles unknown() { return new ClimateTiles(-1, -1, -1); }
    /** Design previews: a seat with every level, and a heated wheel. */
    static ClimateTiles all() { return new ClimateTiles(6, 6, 1); }
    /** "driver,passenger,wheel" as saved; unknown when it isn't. */
    static ClimateTiles parse(String saved) {
        try {
            String[] p = saved.split(",");
            return new ClimateTiles(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
        } catch (Exception e) { return unknown(); }
    }
    String save() { return driverOption + "," + passengerOption + "," + wheelOption; }
    static ClimateTiles of(int[] options) { return new ClimateTiles(options[0], options[1], options[2]); }

    static boolean isClimate(TileSpec.Kind kind) {
        switch (kind) {
            case HEAT_DRIVER: case HEAT_PASSENGER: case HEAT_WHEEL: case VENT_DRIVER: case VENT_PASSENGER: return true;
            default: return false;
        }
    }
    static boolean vent(TileSpec.Kind kind) { return kind == TileSpec.Kind.VENT_DRIVER || kind == TileSpec.Kind.VENT_PASSENGER; }
    static boolean driver(TileSpec.Kind kind) { return kind == TileSpec.Kind.HEAT_DRIVER || kind == TileSpec.Kind.VENT_DRIVER; }

    /** A seat tile's levels, strongest first; empty for one the car doesn't have. */
    int[] levels(TileSpec.Kind kind) {
        return SeatClimate.levels(driver(kind) ? driverOption : passengerOption, vent(kind));
    }
    /** Whether this car has what the tile controls; other tiles always. */
    boolean shows(TileSpec.Kind kind) {
        if (!isClimate(kind)) return true;
        if (kind == TileSpec.Kind.HEAT_WHEEL) return wheelOption > 0;
        return levels(kind).length > 0;
    }
    /** What the tile shows: the seat's level for its own mode (0 off, or the other mode), the wheel 0/1; -1 unknown. */
    static int level(TileSpec.Kind kind, State state) {
        if (state == null) return -1;
        if (kind == TileSpec.Kind.HEAT_WHEEL) return state.wheel == null ? -1 : state.wheel ? 1 : 0;
        int seat = driver(kind) ? state.driver : state.passenger;
        return SeatClimate.known(seat) ? SeatClimate.level(seat, vent(kind)) : -1;
    }
    /** The level a press moves the tile to, from the level it shows (unknown counts as off). */
    int next(TileSpec.Kind kind, int shown) {
        if (kind == TileSpec.Kind.HEAT_WHEEL) return shown == 1 ? 0 : 1;
        return SeatClimate.next(levels(kind), Math.max(0, shown));
    }
    /** The state the car reports once a seat tile's request has gone through, to show at once. */
    static State after(TileSpec.Kind kind, int level, State before) {
        State b = before == null ? new State(-1, -1, null) : before;
        if (kind == TileSpec.Kind.HEAT_WHEEL) return new State(b.driver, b.passenger, level == 1);
        int seat = SeatClimate.request(level, vent(kind));
        return driver(kind) ? new State(seat, b.passenger, b.wheel) : new State(b.driver, seat, b.wheel);
    }
}
