package com.tilepad.tweaks;

import java.io.*;
import java.util.*;

/** The files where each running tweak writes its latest status and what it started this drive. */
final class LiveFiles {
    /** What a tweak started this drive is in the file named for it with this added. */
    static final String STARTED = ".started";

    /** Each named file's text; one that's missing or can't be read is left out. */
    static Map<String, String> read(File folder, Collection<String> names) {
        Map<String, String> out = new HashMap<>();
        // Read every two seconds: small shared buffers, and no exception for each file that isn't there.
        byte[] buffer = new byte[1024];
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        for (String name : names) {
            File file = new File(folder, name);
            if (!file.isFile()) continue;
            text.reset();
            try (InputStream in = new FileInputStream(file)) {
                for (int n; (n = in.read(buffer)) != -1;) text.write(buffer, 0, n);
                out.put(name, text.toString("UTF-8"));
            } catch (IOException unreadable) { }
        }
        return out;
    }

    /** Puts what was read into known, and returns the names whose text is new. */
    static Set<String> take(Properties known, Map<String, String> read) {
        Set<String> changed = new HashSet<>();
        for (Map.Entry<String, String> e : read.entrySet())
            if (!e.getValue().equals(known.getProperty(e.getKey()))) { known.setProperty(e.getKey(), e.getValue()); changed.add(e.getKey()); }
        return changed;
    }

    /** Whether the page shown draws any of the changed files: cards show what started, the other pages the status. */
    static boolean shows(String page, boolean cards, Set<String> changed) { return changed.contains(cards ? page + STARTED : page); }

    private LiveFiles() { }
}
