package com.tilepad.tweakcore;

import java.io.*;
import java.util.*;

/**
 * Moving from Tilepad 1.3, which patched /system files itself and kept the originals in
 * files/<name>/stock with a journal of what it wrote. LivePatch takes whatever is in /system as
 * stock, so 1.3's changes have to come out before Tilepad 2's packages go on. 2.0's preinstall runs
 * this after NEMESIS has already removed 1.3, so it never fails as a whole: a file goes back to its
 * backup only when it is still exactly what 1.3 wrote. The backups and journals stay available
 * through upgrades and USB cleanup. A complete uninstall can discard them after verifying stock.
 */
public final class Migration {
    public interface Ops {
        File file(String path);
        /** Whether what is seen at this path is a LivePatch output, not the file in /system. */
        boolean mounted(String path);
        /** The hash of the file in /system under a LivePatch output (nemesis livepatch stock). */
        String underneath(String path) throws Exception;
        void writable() throws Exception;
        void finish() throws Exception;
        void replace(File target, byte[] data) throws Exception;
    }
    public static final class Result {
        final List<String> lines = new ArrayList<>();
        boolean complete = true;

        private void left(String reason) {
            complete = false;
            lines.add("LEFT: " + reason + ". Any backup is kept.");
        }
    }

    /** Puts back what it can and reports whether every recorded file is verified stock. */
    public static Result run(File state, Ops system) {
        return restore(state, system, null);
    }

    /** A tweak retry only acts on its own targets, and only on a proven legacy edit. */
    static Result retry(File state, Ops system, List<String> targets) {
        return restore(state, system, targets);
    }

    private static Result restore(File state, Ops system, List<String> targets) {
        Result result = new Result();
        File files = new File(state, "files");
        File[] dirs = files.listFiles();
        if (dirs == null) {
            if (files.exists()) result.left("cannot read " + files);
            return result;
        }
        Arrays.sort(dirs);
        boolean opened = false;
        try {
            for (File dir : dirs) {
                File backup = new File(dir, "stock"), journal = new File(dir, "journal.properties");
                String path = "";
                try {
                    Properties j = Files.properties(journal);
                    path = j.getProperty("path", "");
                    if (targets != null && !targets.contains(path)) continue;
                    File target = path.isEmpty() ? null : system.file(path);
                    if (target == null || !backup.isFile() || !target.isFile()) {
                        result.left(dir.getName() + ": the journal, backup or system file is missing");
                        continue;
                    }
                    byte[] stock = Files.read(backup);
                    String was = Files.hash(stock);
                    // Classify the legacy edit from the real /system file, independently of
                    // which LivePatch mounts are visible to this process.
                    String have = system.underneath(path);
                    if (have.equals(was)) {
                        if (targets == null) result.lines.add(path + ": already the original" + (system.mounted(path) ? ", under a LivePatch copy" : ""));
                    } else if (have.equals(j.getProperty("current")) || have.equals(j.getProperty("next"))) {
                        if (system.mounted(path)) {
                            result.left(path + ": Tilepad 1.3's change is under another NEMESIS package's LivePatch copy");
                            continue;
                        }
                        if (!opened) { system.writable(); opened = true; }
                        if (!Files.hash(target).equals(have)) throw new IOException("the visible file changed before restoration");
                        system.replace(target, stock);
                        if (!system.underneath(path).equals(was)) throw new IOException("the original didn't verify after writing it");
                        result.lines.add(path + ": put back the original");
                    } else if (targets == null) {
                        // A firmware update or another mod changed it since: it isn't Tilepad's to undo.
                        result.left(path + ": it changed since Tilepad 1.3 wrote it");
                    }
                } catch (Exception e) {
                    result.left((path.isEmpty() ? dir.getName() : path) + ": " + e.getMessage());
                }
            }
        } finally {
            if (opened) try { system.finish(); } catch (Exception e) { result.left("/system: " + e.getMessage()); }
        }
        return result;
    }
    /** The legacy recovery records still on disk, by path. */
    public static List<String> kept(File state) {
        List<String> out = new ArrayList<>();
        File[] dirs = new File(state, "files").listFiles();
        if (dirs == null) return out;
        Arrays.sort(dirs);
        for (File dir : dirs) {
            try { out.add(Files.properties(new File(dir, "journal.properties")).getProperty("path", dir.getName())); }
            catch (IOException e) { out.add(dir.getName()); }
        }
        return out;
    }
    private Migration() { }
}
