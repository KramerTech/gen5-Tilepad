package com.tilepad;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;
import java.util.TreeSet;

/**
 * The car's position for Charge-Away (#78), as the stock navigation broadcasts it to the rest of the
 * head unit (DATCService and the day/night theme listen too). Android's own location service often
 * has no GPS fix on these cars: the navigation reads the receiver another way and nothing asks
 * Android for one.
 *
 * Saved to files/nav-fix, world-readable, for the tweaks runtime (root, which can't receive
 * broadcasts itself). The navigation sends this about once a second, so the file is rewritten at
 * most every WRITE_MS. Off in the manifest: the runtime switches it on only while Charge-Away is
 * on, or for a few seconds to set Home (VehicleLocationSource.listen).
 *
 * Also receives com.tilepad.WAKE, an explicit broadcast the runtime sends as it switches this on, to
 * take the app out of the stopped state an install leaves it in (no broadcasts are delivered until then).
 */
public final class NavFixReceiver extends BroadcastReceiver {
    static final String ACTION = "com.hkmc.telematics.gis.action.NAVI_GPS_CHANGED";
    static final String FILE = "nav-fix";
    private static final String EXTRA = "com.hkmc.telematics.gis.extra.";
    private static final long WRITE_MS = 10000;
    private static long written, received;
    private static String lastType;

    @Override public void onReceive(Context context, Intent intent) {
        if (!ACTION.equals(intent.getAction())) return;
        Bundle extras = intent.getExtras();
        if (extras == null) return;
        long now = SystemClock.elapsedRealtime();
        received++;
        String type = String.valueOf(extras.get(EXTRA + "TYPE"));
        if (now - written < WRITE_MS && type.equals(lastType)) return;
        written = now; lastType = type;
        Properties fix = new Properties();
        fix.setProperty("boot", boot());
        fix.setProperty("at", Long.toString(now));
        fix.setProperty("received", Long.toString(received));
        TreeSet<String> keys = new TreeSet<>();
        for (String key : extras.keySet()) {
            String name = key.startsWith(EXTRA) ? key.substring(EXTRA.length()) : key;
            keys.add(name);
            Object value = extras.get(key);
            if (value != null) fix.setProperty(name, value.toString());
        }
        fix.setProperty("keys", keys.toString());
        try {
            File tmp = new File(context.getFilesDir(), FILE + ".tmp");
            @SuppressWarnings("deprecation") FileOutputStream out = context.openFileOutput(tmp.getName(), Context.MODE_WORLD_READABLE);
            try { fix.store(out, null); } finally { out.close(); }
            if (!tmp.renameTo(new File(context.getFilesDir(), FILE))) tmp.delete();
        } catch (Exception ignored) { } // Next time.
    }

    private static String boot() {
        try {
            FileInputStream in = new FileInputStream("/proc/sys/kernel/random/boot_id");
            try { byte[] b = new byte[64]; int n = in.read(b); return n > 0 ? new String(b, 0, n, "UTF-8").trim() : ""; }
            finally { in.close(); }
        } catch (Exception e) { return ""; }
    }
}
