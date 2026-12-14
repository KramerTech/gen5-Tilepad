package com.tilepad.tweakcore;

import java.io.IOException;
import java.util.Properties;
import java.util.regex.*;

/** Read the GPS fix already maintained by the head unit; no extra GPS listener or location service. */
public final class VehicleLocation {
    public static final long MAX_AGE_MS = 60000;
    public static final double MAX_ACCURACY_M = 150;
    private static final Pattern GPS = Pattern.compile("(?m)^\\s*gps:\\s*Location\\[gps\\s+([-+0-9.eE]+),([-+0-9.eE]+)\\s+([^\\r\\n]*)");
    private static final Pattern ENABLED = Pattern.compile("(?m)^[ \\t]*Enabled Providers:[ \\t]*\\r?\\n((?:[ \\t]{4,}[^\\r\\n]*\\r?\\n)*)");
    private static final Pattern ENABLED_GPS = Pattern.compile("(?m)^[ \\t]*gps[ \\t]*\\r?$");
    private static final Pattern LAST_LOCATIONS = Pattern.compile("(?m)^[ \\t]*Last Known Locations:[ \\t]*\\r?$");
    public final double latitude, longitude, accuracy;
    public final long elapsedMs;
    public VehicleLocation(double latitude, double longitude, double accuracy, long elapsedMs) {
        this.latitude = latitude; this.longitude = longitude; this.accuracy = accuracy; this.elapsedMs = elapsedMs;
    }
    public boolean usable(long now) {
        return validCoordinates() && accurate() && recent(now);
    }
    private boolean validCoordinates() { return coordinate(latitude, 90) && coordinate(longitude, 180); }
    private boolean accurate() { return accuracy >= 0 && accuracy <= MAX_ACCURACY_M; }
    private boolean recent(long now) { return elapsedMs > 0 && now >= elapsedMs && now - elapsedMs <= MAX_AGE_MS; }
    public static boolean coordinate(double n, double limit) { return !Double.isNaN(n) && !Double.isInfinite(n) && Math.abs(n) <= limit; }
    public static VehicleLocation parse(String dump) throws IOException {
        Matcher m = GPS.matcher(dump);
        if (!m.find()) throw new IOException("No GPS fix is available yet.");
        try {
            String rest = m.group(3);
            return new VehicleLocation(Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)),
                Double.parseDouble(field(rest, "acc")), duration(field(rest, "et")));
        } catch (IllegalArgumentException e) { throw new IOException("GPS fix is missing accuracy or elapsed-time information."); }
    }

    /**
     * The stock navigation's last broadcast position (NavFixReceiver's file), when it's from this boot
     * and at most MAX_AGE_MS old; null otherwise. Its accuracy is the navigation's own estimate of its
     * horizontal error, fEHPE, in metres (0.6 on an IONIQ 5 parked outside, beside Android's own 3 m
     * fix); 0 when an older navigation leaves it out.
     */
    public static VehicleLocation nav(Properties p, String boot, long now) {
        try {
            if (!boot.equals(p.getProperty("boot"))) return null;
            long at = Long.parseLong(p.getProperty("at"));
            double lat = Double.parseDouble(p.getProperty("LAT")), lon = Double.parseDouble(p.getProperty("LON"));
            if (lat == 0 && lon == 0) return null;
            String error = p.getProperty("fEHPE");
            VehicleLocation fix = new VehicleLocation(lat, lon, error == null ? 0 : Double.parseDouble(error), at);
            return fix.usable(now) ? fix : null;
        } catch (RuntimeException e) { return null; }
    }
    /** The navigation's file in the support log: its age and fix quality, never the position. */
    static String navDiagnostics(Properties p, String boot, long now) {
        if (p == null) return "navFile=missing\n";
        StringBuilder out = new StringBuilder("navFile=present\nnavSameBoot=").append(boot.equals(p.getProperty("boot")));
        try { out.append("\nnavAgeMs=").append(now - Long.parseLong(p.getProperty("at"))); } catch (RuntimeException e) { out.append("\nnavAgeMs=unknown"); }
        for (String key : new String[]{"received", "TYPE", "HDOP", "PDOP", "fEHPE", "keys"})
            out.append("\nnav").append(key).append('=').append(p.getProperty(key, "missing"));
        return out.append("\nnavUsable=").append(nav(p, boot, now) != null).append('\n').toString();
    }

    /** USB support output uses only fixed labels and booleans. The dump stays in memory. */
    static String diagnostics(String dump, long now) {
        Matcher enabled = ENABLED.matcher(dump);
        StringBuilder summary = new StringBuilder("gpsListedEnabled=")
            .append(enabled.find() ? Boolean.toString(ENABLED_GPS.matcher(enabled.group(1)).find()) : "unknown")
            .append("\nlastKnownLocationsSection=").append(LAST_LOCATIONS.matcher(dump).find())
            .append("\ngpsEntry=").append(entryKind(lastKnown(dump), "gps"))
            .append("\npassiveEntry=").append(entryKind(lastKnown(dump), "passive")).append('\n');
        if (!GPS.matcher(dump).find()) return summary.append("fix=no-match\n").toString();
        try {
            VehicleLocation fix = parse(dump);
            return summary.append("fix=parsed\ncoordinateRangeValid=").append(fix.validCoordinates())
                .append("\naccuracyWithinLimit=").append(fix.accurate())
                .append("\nageWithinLimit=").append(fix.recent(now)).append('\n').toString();
        } catch (IOException e) {
            return summary.append("fix=invalid-fields\n").toString();
        }
    }

    /** The Last Known Locations section: "gps:" also heads other sections (Active Records by Provider). */
    private static String lastKnown(String dump) {
        Matcher m = LAST_LOCATIONS.matcher(dump);
        if (!m.find()) return dump;
        String rest = dump.substring(m.end());
        Matcher next = Pattern.compile("(?m)^[ \\t]{0,2}\\S").matcher(rest);
        return next.find() ? rest.substring(0, next.start()) : rest;
    }
    private static String entryKind(String dump, String provider) {
        Matcher row = Pattern.compile("(?m)^[ \\t]*" + provider + ":[ \\t]*([^\\r\\n]*)").matcher(dump);
        if (!row.find()) return "missing";
        String value = row.group(1).trim();
        if (value.equals("null")) return "null";
        if (value.startsWith("Location[gps ")) return "gps-location";
        if (value.startsWith("Location[")) return "other-location";
        return "unrecognized";
    }
    private static String field(String text, String name) {
        Matcher m = Pattern.compile("(?:^|\\s)" + name + "=([^\\s\\]]+)").matcher(text);
        if (!m.find()) throw new IllegalArgumentException(name);
        return m.group(1);
    }
    /** Location.toString() prints its absolute elapsed timestamp as a signed Android duration. */
    static long duration(String s) {
        if (!s.startsWith("+")) throw new IllegalArgumentException("elapsed timestamp");
        Matcher m = Pattern.compile("(\\d+)(ms|d|h|m|s)").matcher(s.substring(1));
        long result = 0; int end = 0;
        while (m.find()) {
            if (m.start() != end) throw new IllegalArgumentException("duration");
            long n = Long.parseLong(m.group(1)); String unit = m.group(2);
            long scale = unit.equals("d") ? 86400000 : unit.equals("h") ? 3600000 : unit.equals("m") ? 60000 : unit.equals("s") ? 1000 : 1;
            if (n > (Long.MAX_VALUE - result) / scale) throw new IllegalArgumentException("duration overflow");
            result += n * scale; end = m.end();
        }
        if (end != s.length() - 1 || end == 0) throw new IllegalArgumentException("duration");
        return result;
    }
}
