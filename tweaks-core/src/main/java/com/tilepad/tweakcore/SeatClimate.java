package com.tilepad.tweakcore;

/**
 * The warmer popup's seat and wheel values, as Vehicle Settings reads and sends them
 * (SWRCFrontSeatHeatVentUtils), for the launcher's heat and vent tiles. A front seat's state and its
 * request share one scale: 2 off, 3/4/5 ventilated Low/Medium/High, 6/7/8 heated Low/Medium/High.
 * Its equipment option says which of those it has. Checked on the car: the seat requests read back
 * as these states, and IVRService 16 turns the wheel on with 1 and off with 2. No I/O here.
 */
public final class SeatClimate {
    public static final int OFF = 2;
    public static final int WHEEL_ON = 1, WHEEL_OFF = 2;
    private SeatClimate() { }

    /**
     * The levels a seat with this equipment option offers, strongest first, for heat or ventilation;
     * empty without them. Options 1, 3 and 5 have two levels, Low and High.
     */
    public static int[] levels(int option, boolean vent) {
        switch (option) {
            case 1: return vent ? new int[0] : new int[]{3, 1};
            case 2: return vent ? new int[0] : new int[]{3, 2, 1};
            case 3: return vent ? new int[]{3, 1} : new int[0];
            case 4: return vent ? new int[]{3, 2, 1} : new int[0];
            case 5: return new int[]{3, 1};
            case 6: return new int[]{3, 2, 1};
            default: return new int[0];
        }
    }
    /** Whether a seat state is one of the popup's: off or a level. */
    public static boolean known(int state) { return state >= 2 && state <= 8; }
    /** 1–3 while the seat heats (or ventilates, for vent), else 0. */
    public static int level(int state, boolean vent) {
        if (vent) return state >= 3 && state <= 5 ? state - 2 : 0;
        return state >= 6 && state <= 8 ? state - 5 : 0;
    }
    /** The request for a level, 0 being off. */
    public static int request(int level, boolean vent) {
        if (level == 0) return OFF;
        if (level < 1 || level > 3) throw new IllegalArgumentException("Seat level must be 0 to 3");
        return (vent ? 2 : 5) + level;
    }
    /**
     * The level a press moves to, like the car's own buttons: from off (or the other of heat and
     * ventilation) to the strongest, then each weaker one, then off.
     */
    public static int next(int[] levels, int current) {
        if (levels.length == 0) return 0;
        for (int i = 0; i < levels.length; i++) if (levels[i] == current) return i + 1 < levels.length ? levels[i + 1] : 0;
        return levels[0];
    }
    /**
     * Whether the wheel heats, from getSWRC_SteeringwheelHeatingSWInf and the indicator it names
     * (HeatIndStep1 for 1, HeatIndStep2 for 2): 0 off, 1 on, and 2 on too for a two-step wheel. Null
     * when the car says neither.
     */
    public static Boolean wheelOn(int inf, int step1, int step2) {
        int value = inf == 1 ? step1 : inf == 2 ? step2 : -1;
        if (value == 0) return false;
        if (value == 1 || (value == 2 && inf == 2)) return true;
        return null;
    }
}
