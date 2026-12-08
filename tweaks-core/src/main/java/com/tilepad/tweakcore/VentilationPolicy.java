package com.tilepad.tweakcore;

/** Automatic Ventilation's decisions. No I/O here. */
public final class VentilationPolicy {
    /**
     * What a front seat's equipment getter (HeaterPolicy.fittedTransaction: FrontSeatHeat_DrvOption,
     * FrontSeatHeat_AstOption) reads for a seat that is ventilated as well as heated.
     */
    public static final int SEAT_VENTILATED = 6;
    public static boolean ventilated(int option) { return option == SEAT_VENTILATED; }
    /** 1 Low, 2 Medium or 3 High by the highest threshold the temperature reaches, or 0 below them all. No rounding at a threshold. */
    public static int level(double c, int lowTenthsC, int mediumTenthsC, int highTenthsC) {
        double tenths = c * 10;
        if (tenths >= highTenthsC) return 3;
        if (tenths >= mediumTenthsC) return 2;
        if (tenths >= lowTenthsC) return 1;
        return 0;
    }
    /** A start never both heats and ventilates a seat: with Automatic Heaters on and its threshold met, heating wins. */
    public static boolean heatingWins(Config c, double temperature) {
        return c.enabled("heaters") && HeaterPolicy.cold(temperature, c.number("threshold"));
    }
    /** The level this start ventilates the selected seats at, or 0 for none. */
    public static int level(Config c, double temperature) {
        if (heatingWins(c, temperature)) return 0;
        return level(temperature, c.number("ventLow"), c.number("ventMedium"), c.number("ventHigh"));
    }
    /** Verified USM request enum, sent with the seat heat requests: ventilation Low=3, Medium=4, High=5 (heat is 6..8). */
    public static int seatRequest(int level) {
        if (level < 1 || level > 3) throw new IllegalArgumentException("Seat level must be 1, 2 or 3");
        return 2 + level;
    }
    public static String levelName(int level) {
        switch (level) {
            case 1: return "1 Low";
            case 2: return "2 Medium";
            case 3: return "3 High";
            default: throw new IllegalArgumentException("Seat level must be 1, 2 or 3");
        }
    }
    private VentilationPolicy() { }
}
