package com.tilepad.tweaks;

import com.tilepad.tweakcore.Files;
import java.io.File;
import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class LiveFilesTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private void write(String name, String text) throws Exception { Files.write(new File(folder.getRoot(), name), text.getBytes("UTF-8")); }

    @Test public void readsWhatIsThere() throws Exception {
        char[] many = new char[3000]; Arrays.fill(many, '°');
        write("a", "21° now"); write("b", new String(many)); write("empty", "");
        assertTrue(new File(folder.getRoot(), "folder").mkdir());
        Map<String, String> read = LiveFiles.read(folder.getRoot(), Arrays.asList("a", "b", "empty", "folder", "missing"));
        assertEquals("21° now", read.get("a"));
        assertEquals(new String(many), read.get("b"));
        assertEquals("", read.get("empty"));
        assertEquals(3, read.size());
    }
    @Test public void aMissingFolderReadsAsNothing() {
        assertTrue(LiveFiles.read(new File(folder.getRoot(), "none"), Arrays.asList("a")).isEmpty());
    }
    @Test public void takesOnlyWhatChangedAndKeepsWhatIsGone() {
        Properties known = new Properties(); known.setProperty("a", "1"); known.setProperty("gone", "x");
        Map<String, String> read = new HashMap<>(); read.put("a", "1"); read.put("b", "2");
        assertEquals(Collections.singleton("b"), LiveFiles.take(known, read));
        assertEquals("2", known.getProperty("b")); assertEquals("x", known.getProperty("gone"));
        assertTrue(LiveFiles.take(known, read).isEmpty());
    }
    @Test public void aPageShowsOnlyItsOwnFile() {
        Set<String> status = Collections.singleton("heaters"), started = Collections.singleton("heaters.started");
        assertTrue(LiveFiles.shows("heaters", false, status)); assertFalse(LiveFiles.shows("heaters", false, started));
        assertTrue(LiveFiles.shows("heaters", true, started)); assertFalse(LiveFiles.shows("heaters", true, status));
        assertFalse(LiveFiles.shows("dst", false, status));
    }
}
