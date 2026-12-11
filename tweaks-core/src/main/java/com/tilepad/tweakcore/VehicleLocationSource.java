package com.tilepad.tweakcore;

import android.os.SystemClock;
import java.io.IOException;

final class VehicleLocationSource {
    static VehicleLocation current() throws Exception {
        VehicleLocation fix = VehicleLocation.parse(readDump());
        if (!fix.usable(SystemClock.elapsedRealtime())) throw new IOException(
            "Waiting for a GPS fix no older than 60 seconds and accurate to 150 metres or better.");
        return fix;
    }

    static String diagnostics() {
        try { return VehicleLocation.diagnostics(readDump(), SystemClock.elapsedRealtime()); }
        catch (Exception e) { return "dump=unavailable\n"; }
    }

    private static String readDump() throws IOException, InterruptedException {
        try { return Platform.exec("dumpsys", "location"); }
        catch (InterruptedException e) { throw e; }
        catch (Exception e) { throw new IOException("Couldn't read the head unit's GPS location service."); }
    }
    private VehicleLocationSource() { }
}
