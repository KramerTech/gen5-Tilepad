package com.tilepad.tweakcore;

import java.io.*;
import java.util.*;

/**
 * The Wi-Fi client for hotspot-only head units is NEMESIS's Enable Wireless Features
 * (wireless.projection): the android.hardware.wifi feature file through LivePatch, and
 * persist.wifi.state=3. Tilepad carries an unchanged copy (wireless/ in its package, from
 * third_party/) and queues it when the Wi-Fi tile asks, and when moving a car from Tilepad 1.3,
 * whose own Wi-Fi client it takes over. Not a depends: Tilepad still installs beside the projection
 * packages that can't live with it (Korea Projection, the G70's...), and on units without Wi-Fi.
 */
public final class WirelessFeatures {
    static final String ID = "wireless.projection", NAME = "Enable Wireless Features";
    /** Tilepad's copy, under its package directory. */
    public static final String BUNDLED = "wireless/" + ID + ".zip";
    /** Tilepad 1.3's record of turning its own Wi-Fi client on, kept until the handover is done. */
    public static final File OLD_RECORD = new File("/data/nemesis/backup/tilepad/wifi-client");

    /**
     * installed, queued (an install job waiting or running), available, or "refused " and why NEMESIS
     * would refuse the copy: its own depends (a package it can't live with, too old a NEMESIS), or
     * another installed package's !wireless.projection.
     */
    private static String state(LivePatchTweaks.Car car, Properties copy, Map<String, String> installed, List<LivePatchTweaks.Job> jobs) {
        if (car.installed(ID) != null) return "installed";
        LivePatchTweaks.Job recovery = LivePatchTweaks.managedJob(jobs, ID);
        if (recovery != null) return recovery.stopped() ? "refused " + recovery.status() : "queued";
        for (LivePatchTweaks.Job j : jobs)
            if (j.id.equals(ID) && j.action.equals("install") && (j.waiting() || j.running())) return "queued";
        String why = SelfUpdate.unmet(copy, installed);
        if (why != null) return "refused " + NAME + " " + why;
        String version = copy.getProperty("package-version", "");
        for (String id : new TreeSet<>(installed.keySet())) {
            Map<String, String> other = car.installed(id);
            if (other == null || !other.containsKey("depends")) continue;
            for (String raw : other.get("depends").split(",")) {
                String item = raw.trim();
                if (!item.startsWith("!")) continue;
                item = item.substring(1).trim();
                int at = item.indexOf('@');
                String refused = (at < 0 ? item : item.substring(0, at)).trim(), spec = at < 0 ? "any" : item.substring(at + 1).trim();
                if (!refused.equals(ID) || !SelfUpdate.specMatch(spec, version)) continue;
                String name = other.containsKey("name") ? other.get("name") : id;
                return "refused " + name + " can't be installed alongside " + NAME + ". Uninstall " + name + " first.";
            }
        }
        return "available";
    }

    public static String install(LivePatchTweaks.Car car, File copy, boolean inJob) throws Exception {
        return install(car, copy, inJob, SelfUpdate.installedVersions(SelfUpdate.APPS, SelfUpdate.PACKAGES));
    }
    /**
     * Queues Tilepad's copy unless it's installed or queued already, and says which: installed, or
     * queued. Outside a NEMESIS job (the Wi-Fi tile) it then runs the queue and says whether it went
     * in; a job (postinstall) can't wait for one queued after it. Throws NEMESIS's reason otherwise.
     */
    static String install(LivePatchTweaks.Car car, File copy, boolean inJob, Map<String, String> installed) throws Exception {
        Properties d = copy.isFile() ? SelfUpdate.descriptor(copy) : new Properties();
        if (!ID.equals(d.getProperty("id"))) throw new IOException("Tilepad's copy of " + NAME + " is missing. Reinstall Tilepad.");
        List<LivePatchTweaks.Job> jobs = car.jobs();
        String state = state(car, d, installed, jobs);
        if (state.startsWith("refused ")) throw new IOException(state.substring(8));
        if (!state.equals("available")) return state;
        int before = 0;
        for (LivePatchTweaks.Job j : jobs) {
            // An earlier try that failed or was cut short: this one replaces it.
            if (j.id.equals(ID) && j.action.equals("install") && j.stopped()) car.nemesis("queue", "delete", Integer.toString(j.seq));
            before = Math.max(before, j.seq);
        }
        // queue add --move takes the file: the copy stays for next time.
        File zip = new File(car.work(), ID + ".zip");
        Files.write(zip, Files.read(copy));
        try { car.nemesis("queue", "add", "--move", zip.getPath()); }
        finally { if (zip.isFile() && !zip.delete()) zip.deleteOnExit(); }
        if (inJob) return "queued";
        car.nemesis("queue", "run");
        if (car.installed(ID) != null) return "installed";
        for (LivePatchTweaks.Job j : car.jobs())
            if (j.seq > before && j.id.equals(ID) && !j.reason.isEmpty()) throw new IOException(j.reason);
        throw new IOException("NEMESIS didn't install " + NAME + ".");
    }

    /**
     * At start, after a move from Tilepad 1.3: postinstall queued Enable Wireless Features and
     * removed 1.3's feature file, and kept 1.3's record. Installed by now (the usual case), the
     * record goes. Otherwise the restart cut the queue short (1.3's Package Manager restarts without
     * waiting for it), and without this the car would come up with no Wi-Fi client: it's queued
     * again and the queue run. Once only: the record goes whatever NEMESIS answers.
     */
    public static String resume(LivePatchTweaks.Car car, File copy, File record) {
        return record.isFile() ? resume(car, copy, record, SelfUpdate.installedVersions(SelfUpdate.APPS, SelfUpdate.PACKAGES)) : null;
    }
    static String resume(LivePatchTweaks.Car car, File copy, File record, Map<String, String> installed) {
        if (!record.isFile()) return null;
        try { return NAME + " " + install(car, copy, false, installed); }
        catch (Exception e) { return NAME + " didn't install: " + e.getMessage(); }
        finally { if (!record.delete()) record.deleteOnExit(); }
    }

    private WirelessFeatures() { }
}
