package com.tilepad.tweakcore;

import java.util.regex.*;

public final class HeaterPolicy {
    /**
     * IUSMService getters for the heaters the car is equipped with (FrontSeatHeat_DrvOption,
     * FrontSeatHeat_AstOption, SWRC_SteeringwheelHeatingOpt); they read 0 when it isn't fitted.
     */
    static int fittedTransaction(Firmware.Usm usm, String key) {
        switch (key) {
            case "driver": return usm.driverFitted;
            case "passenger": return usm.passengerFitted;
            case "wheel": return usm.wheelFitted;
            default: throw new IllegalArgumentException(key);
        }
    }
    /** Only a fresh, valid raw signal authorizes its decoded temperature. No rounding at threshold. */
    public static Double outsideC(String dump) {
        Double c = reading(dump, "C", -40, 60);
        if (c != null) return c;
        Double f = reading(dump, "F", -40, 140);
        return f == null ? null : (f - 32) * 5 / 9;
    }
    private static Double reading(String dump, String unit, double min, double max) {
        Matcher raw = Pattern.compile("(?m)^\\s*AmbientTemp" + unit + "\\s*:\\s*0x([0-9a-fA-F]+)\\s*$").matcher(dump);
        Matcher value = Pattern.compile("(?m)^\\s*mAmbientTemp" + unit + ":\\s*(-?\\d+(?:\\.\\d+)?)\\s*$").matcher(dump);
        if (!raw.find() || !value.find()) return null;
        long signal = Long.parseLong(raw.group(1), 16);
        if (signal == 0 || signal == 255 || signal == 65535) return null;
        double n = Double.parseDouble(value.group(1));
        return n >= min && n <= max ? n : null;
    }
    /** What the dump showed for each outdoor-temperature channel, e.g. "°F signal 0x60, shown as 56.0", for a status that gives up. */
    public static String reported(String dump) {
        StringBuilder out = new StringBuilder();
        for (String unit : new String[]{"F", "C"}) {
            Matcher raw = Pattern.compile("(?m)^\\s*AmbientTemp" + unit + "\\s*:\\s*(0x[0-9a-fA-F]+)\\s*$").matcher(dump);
            Matcher value = Pattern.compile("(?m)^\\s*mAmbientTemp" + unit + ":\\s*(\\S+)\\s*$").matcher(dump);
            if (out.length() > 0) out.append(" and ");
            out.append("°").append(unit).append(" signal ").append(raw.find() ? raw.group(1) : "missing")
                .append(", shown as ").append(value.find() ? value.group(1) : "nothing");
        }
        return out.toString();
    }
    /** Verified USM request enum: heat Low=6, Medium=7, High=8; 1..3 are NOT request values. */
    public static int seatRequest(int level) {
        if (level < 1 || level > 3) throw new IllegalArgumentException("Seat level must be 1, 2 or 3");
        return 5 + level;
    }
    public static boolean cold(double c, int thresholdTenthsC) { return c * 10 <= thresholdTenthsC; }
    /**
     * The level a seat ("driver" or "passenger") heats at: the strongest one switched on whose threshold
     * the temperature is at or below (High, then Medium, then Low), or 0 for none.
     */
    public static int level(Config c, String seat, double celsius) {
        for (int level = 3; level >= 1; level--)
            if (c.checked(seat + level) && cold(celsius, c.number(seat + level + "At"))) return level;
        return 0;
    }
    public static boolean wheel(Config c, double celsius) { return c.checked("wheel") && cold(celsius, c.number("wheelAt")); }
    /**
     * The wheel's request (IVRService 16) is dropped, though the call still returns, until the micom
     * link is up: after a remote start the head unit boots with the car already on and can send it
     * too early (#79). So the wheel is read back every WHEEL_CHECK_MS and the request resent while it
     * reads off. An unreadable wheel isn't resent: a heater turned off by hand must stay off.
     */
    public static final long WHEEL_CHECK_MS = 2000, WHEEL_RESEND_MS = 6000, WHEEL_GIVE_UP_MS = 120000;
    public enum WheelStep { ON, RESEND, WAIT, STILL_OFF, UNREAD }
    /** What to do after reading the wheel (null when unreadable), ms since the first request and since the last. */
    public static WheelStep wheelStep(Boolean on, long sinceFirst, long sinceLast) {
        if (Boolean.TRUE.equals(on)) return WheelStep.ON;
        if (sinceFirst >= WHEEL_GIVE_UP_MS) return on == null ? WheelStep.UNREAD : WheelStep.STILL_OFF;
        return on != null && sinceLast >= WHEEL_RESEND_MS ? WheelStep.RESEND : WheelStep.WAIT;
    }
    /** Whether a seat has any level switched on, so its car start (or its passenger's buckle) is worth checking. */
    public static boolean any(Config c, String seat) {
        for (int level = 1; level <= 3; level++) if (c.checked(seat + level)) return true;
        return false;
    }
    private HeaterPolicy() { }
}
