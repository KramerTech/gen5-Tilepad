package com.tilepad.tweakcore;

import java.io.*;
import java.util.*;

/**
 * Moving from Tilepad 1.3, which patched /system files itself and kept the originals in
 * files/<name>/stock with a journal of what it wrote. LivePatch takes whatever is in /system as
 * stock, so 1.3's changes have to come out before Tilepad 2's packages go on. 2.0's preinstall runs
 * this after NEMESIS has already removed 1.3, so it never fails as a whole: a file goes back to its
 * backup only when it is still exactly what 1.3 wrote, and anything else is left as it is, with its
 * backup kept, and reported.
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
    /** Puts back what it can and returns one line per backup, saying what happened to it. */
    public static List<String> run(File state, Ops system) {
        List<String> out = new ArrayList<>();
        File[] dirs = new File(state, "files").listFiles();
        if (dirs == null) return out;
        Arrays.sort(dirs);
        boolean opened = false;
        try {
            for (File dir : dirs) {
                File backup = new File(dir, "stock"), journal = new File(dir, "journal.properties");
                String path = "";
                try {
                    Properties j = Files.properties(journal);
                    path = j.getProperty("path", "");
                    File target = path.isEmpty() ? null : system.file(path);
                    if (target == null || !backup.isFile() || !target.isFile()) {
                        out.add(dir.getName() + ": nothing to put back");
                        drop(dir);
                        continue;
                    }
                    byte[] stock = Files.read(backup);
                    String was = Files.hash(stock);
                    if (system.mounted(path)) {
                        // A LivePatch output is shown there: the file in /system underneath can be read, not written.
                        if (system.underneath(path).equals(was)) {
                            out.add(path + ": already the original, under a LivePatch copy");
                            drop(dir);
                        } else out.add(path + ": left as it is; Tilepad 1.3's change is under another NEMESIS package's LivePatch copy, which it can't be put back through. Its backup is kept.");
                        continue;
                    }
                    String have = Files.hash(target);
                    if (have.equals(was)) {
                        out.add(path + ": already the original");
                    } else if (have.equals(j.getProperty("current")) || have.equals(j.getProperty("next"))) {
                        if (!opened) { system.writable(); opened = true; }
                        system.replace(target, stock);
                        if (!Files.hash(target).equals(was)) throw new IOException("the original didn't verify after writing it");
                        out.add(path + ": put back the original");
                    } else {
                        // A firmware update or another mod changed it since: it isn't Tilepad's to undo.
                        out.add(path + ": left as it is; it changed since Tilepad 1.3 wrote it. Its backup is kept.");
                        continue;
                    }
                    drop(dir);
                } catch (Exception e) {
                    out.add((path.isEmpty() ? dir.getName() : path) + ": left as it is (" + e.getMessage() + "). Its backup is kept.");
                }
            }
        } finally {
            if (opened) try { system.finish(); } catch (Exception e) { out.add("/system: " + e.getMessage()); }
        }
        File files = new File(state, "files");
        String[] left = files.list();
        if (left != null && left.length == 0) files.delete();
        return out;
    }
    /** The backups 1.3 kept that are still there (each a file it couldn't put back), by path. */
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
    private static void drop(File dir) throws IOException {
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) if (!f.delete()) throw new IOException("Cannot remove " + f);
        if (!dir.delete()) throw new IOException("Cannot remove " + dir);
    }
    private Migration() { }
}
