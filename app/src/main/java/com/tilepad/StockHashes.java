package com.tilepad;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Properties;
import java.util.Scanner;

/**
 * A vehicle file's SHA-256 as the firmware ships it, for Precondition's firmware check. Another
 * NEMESIS package's LivePatch output may be shown instead of the file, and this app can't read the
 * stock file underneath. Tilepad's root runtime can, and records the firmware's hashes for each boot
 * in its readable status folder (TweaksRuntime.recordStockHashes): this boot's record is used when
 * there is one, else the file, unless the file has a mount of its own.
 */
final class StockHashes {
    static final String RECORD = "/data/nemesis/backup/tilepad/status/stock.properties";
    private StockHashes() { }
    static String sha256(String path) throws Exception {
        Properties recorded = new Properties();
        try (InputStream in = new FileInputStream(RECORD)) { recorded.load(in); } catch (Exception none) { }
        String hash = recorded.getProperty(path);
        if (hash != null && read("/proc/sys/kernel/random/boot_id").trim().equals(recorded.getProperty("boot"))) return hash;
        if (mounted(read("/proc/mounts"), path))
            throw new IllegalStateException("Another NEMESIS package replaces " + new File(path).getName()
                + ", and Tilepad's service hasn't recorded the original's hash since the head unit started.");
        return OemVehicleClient.hash(path);
    }
    /** Whether a mount of its own sits on path in /proc/mounts text. */
    static boolean mounted(String procMounts, String path) {
        for (String line : procMounts.split("\n")) {
            String[] fields = line.trim().split("\\s+");
            if (fields.length > 1 && fields[1].replace("\\040", " ").equals(path)) return true;
        }
        return false;
    }
    private static String read(String path) throws Exception {
        try (Scanner s = new Scanner(new File(path), "UTF-8").useDelimiter("\\A")) { return s.hasNext() ? s.next() : ""; }
    }
}
