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
    /** A seat is never both heated and ventilated: with Automatic Heaters on and one of that seat's levels met, heating wins. */
    public static boolean heatingWins(Config c, String seat, double temperature) {
        return c.enabled("heaters") && HeaterPolicy.level(c, seat, temperature) > 0;
    }
    /**
     * The level a seat ("driver" or "passenger") is ventilated at: the strongest one switched on whose
     * threshold the temperature is at or above (High, then Medium, then Low), or 0 for none.
     */
    public static int level(Config c, String seat, double temperature) {
        if (heatingWins(c, seat, temperature)) return 0;
        String key = "vent" + Character.toUpperCase(seat.charAt(0)) + seat.substring(1);
        for (int level = 3; level >= 1; level--)
            if (c.checked(key + level) && temperature * 10 >= c.number(key + level + "At")) return level;
        return 0;
    }
    public static boolean any(Config c, String seat) {
        return HeaterPolicy.any(c, "vent" + Character.toUpperCase(seat.charAt(0)) + seat.substring(1));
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
