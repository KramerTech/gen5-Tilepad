package com.tilepad.tweakcore;

import java.io.File;
import java.util.*;

/**
 * NEMESIS 1.17's LivePatch shows a package's patched copy of a /system file instead of the stock
 * one: Tilepad's own tweak packages and other packages' alike. A file gets a mount of its own, or,
 * in a folder where a package adds a file, it is served from a read-only overlay ("farmed"), which
 * /proc/mounts shows only as a mount on the folder. `nemesis livepatch status` lists both.
 */
final class LivePatch {
    private LivePatch() { }
    /** Those of these paths that have a mount of their own in /proc/mounts text. */
    static List<String> mountedIn(String procMounts, String... paths) {
        List<String> out = new ArrayList<>();
        for (String line : procMounts.split("\n")) {
            String[] fields = line.trim().split("\\s+");
            if (fields.length < 2) continue;
            String point = fields[1].replace("\\040", " ");
            for (String path : paths) if (path.equals(point) && !out.contains(path)) out.add(path);
        }
        return out;
    }
    /** As above, from this unit's /proc/mounts; none if it can't be read. */
    static List<String> mounted(String... paths) {
        try { return mountedIn(new String(Files.read(new File("/proc/mounts")), "UTF-8"), paths); }
        catch (Exception e) { return new ArrayList<>(); }
    }
    /** The targets `nemesis livepatch status` lists as mounted or farmed: what is seen there is a LivePatch output. */
    static Set<String> outputsIn(String status) {
        Set<String> out = new HashSet<>();
        for (String line : status.split("\n")) {
            String t = line.trim();
            int space = t.lastIndexOf(' ');
            if (space > 0 && t.startsWith("/system/") && (t.endsWith(" mounted") || t.endsWith(" farmed"))) out.add(t.substring(0, space));
        }
        return out;
    }
    /**
     * Every target `nemesis livepatch status` lists, whatever its state: one LivePatch built a copy
     * of, mounted or not (stepped aside by --bypass-livepatch, waiting for a restart, damaged). Its
     * real file must not change: LivePatch skips a copy whose stock file changed since it was built.
     */
    static Set<String> targetsIn(String status) {
        Set<String> out = new HashSet<>();
        for (String line : status.split("\n")) {
            String t = line.trim();
            int space = t.lastIndexOf(' ');
            if (space > 0 && t.startsWith("/system/")) out.add(t.substring(0, space));
        }
        return out;
    }
}
