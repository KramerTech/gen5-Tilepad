package com.tilepad.tweakcore;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * NEMESIS 1.17's LivePatch mounts another package's patched copy of a /system file over the stock
 * one. Tilepad checks and patches the files as the firmware ships them, so a gate that sees a
 * mounted copy can't vouch for it, and says why instead of calling the firmware unsupported.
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
    /** The reason a gate gives when another package has replaced one of its files, or null. */
    static String reason(String... paths) { return reason(mounted(paths)); }
    static String reason(List<String> mounted) {
        if (mounted.isEmpty()) return null;
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < mounted.size(); i++) {
            if (i > 0) names.append(i == mounted.size() - 1 ? " and " : ", ");
            names.append(new File(mounted.get(i)).getName());
        }
        return "Another NEMESIS package replaces " + names + " through LivePatch, so Tilepad can't check "
            + (mounted.size() == 1 ? "it" : "them") + ". This tweak won't be available while that package is installed.";
    }
}
