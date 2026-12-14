package com.tilepad.tweakcore;

import android.content.ComponentName;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.util.Properties;

final class VehicleLocationSource {
    /** The stock navigation's position, saved by the Tilepad app (NavFixReceiver), world-readable. */
    static final File NAV = new File("/data/data/com.tilepad/files/nav-fix");
    private static final ComponentName RECEIVER = new ComponentName("com.tilepad", "com.tilepad.NavFixReceiver");
    /** How long Set Home waits for the receiver, just switched on, to save a position. */
    private static final long HOME_WAIT_MS = 15000;
    private static Boolean listening;

    /** The navigation's position when it's recent, else Android's own GPS fix (often absent on these cars, #78). */
    static VehicleLocation current() throws Exception {
        long now = SystemClock.elapsedRealtime();
        VehicleLocation nav = VehicleLocation.nav(navFile(), Platform.boot(), now);
        if (nav != null) return nav;
        VehicleLocation fix;
        try { fix = VehicleLocation.parse(readDump()); }
        catch (IOException e) { throw new IOException("No GPS position is available yet. Wait until the navigation map shows the car's position, then try again."); }
        if (!fix.usable(now)) throw new IOException(
            "Waiting for a GPS fix no older than 60 seconds and accurate to 150 metres or better.");
        return fix;
    }

    /**
     * Set Home: with Charge-Away off the receiver is off too, so it's switched on until a position
     * arrives (or HOME_WAIT_MS passes), then back to what Charge-Away needs. Call it without the
     * settings lock held: the runtime's heaters and Charge-Away take it too.
     */
    static VehicleLocation forHome(boolean chargeAway) throws Exception {
        try {
            listen(true);
            long deadline = SystemClock.elapsedRealtime() + HOME_WAIT_MS;
            while (true) {
                try { return current(); }
                catch (IOException e) { if (SystemClock.elapsedRealtime() >= deadline) throw e; }
                Thread.sleep(1000);
            }
        } finally {
            try { listen(chargeAway); } catch (Exception ignored) { } // The runtime sets it again at its next start.
        }
    }

    /**
     * NavFixReceiver is off in the manifest, so the app isn't started for the navigation's broadcasts
     * (about one a second) and saves nothing unless Charge-Away is on or Home is being set. Switched
     * without killing the app (DONT_KILL_APP), which `pm enable` would do. Switching it on also takes
     * the app out of the stopped state an install leaves it in, in which Android delivers it nothing:
     * an explicit broadcast that includes stopped packages (flag 0x20) counts, so it's never opened.
     */
    static synchronized void listen(boolean on) throws Exception {
        if (Boolean.valueOf(on).equals(listening)) return;
        Object pm = Class.forName("android.app.AppGlobals").getMethod("getPackageManager").invoke(null);
        // COMPONENT_ENABLED_STATE_ENABLED, or DEFAULT (the manifest's off); DONT_KILL_APP; user 0.
        pm.getClass().getMethod("setComponentEnabledSetting", ComponentName.class, int.class, int.class, int.class)
            .invoke(pm, RECEIVER, on ? 1 : 0, 1, 0);
        listening = on;
        if (on) {
            try { Platform.exec("am", "broadcast", "-f", "32", "-n", RECEIVER.flattenToShortString(), "-a", "com.tilepad.WAKE"); }
            catch (Exception ignored) { } // Opening Tilepad does the same.
        }
    }

    static String diagnostics() {
        long now = SystemClock.elapsedRealtime();
        String nav;
        try { nav = VehicleLocation.navDiagnostics(NAV.isFile() ? navFile() : null, Platform.boot(), now); }
        catch (Exception e) { nav = "navFile=unreadable\n"; }
        try { return nav + VehicleLocation.diagnostics(readDump(), now); }
        catch (Exception e) { return nav + "dump=unavailable\n"; }
    }

    private static Properties navFile() {
        try { return Files.properties(NAV); } catch (IOException e) { return new Properties(); }
    }

    private static String readDump() throws IOException, InterruptedException {
        try { return Platform.exec("dumpsys", "location"); }
        catch (InterruptedException e) { throw e; }
        catch (Exception e) { throw new IOException("Couldn't read the head unit's GPS location service."); }
    }
    private VehicleLocationSource() { }
}
