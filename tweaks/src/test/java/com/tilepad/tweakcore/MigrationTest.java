package com.tilepad.tweakcore;

import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class MigrationTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private File state, root;
    private final Set<String> mounted = new HashSet<>();
    private int writes;
    private final Migration.Ops ops = new Migration.Ops() {
        @Override public File file(String path) { return new File(root, path); }
        @Override public boolean mounted(String path) { return mounted.contains(path); }
        @Override public String underneath(String path) throws Exception { return Files.hash(new File(root, path)); }
        @Override public void writable() { }
        @Override public void finish() { }
        @Override public void replace(File target, byte[] data) throws Exception { Files.write(target, data); writes++; }
    };
    @Before public void setup() throws Exception { state = temp.newFolder("state"); root = temp.newFolder("root"); }
    private static byte[] b(String s) throws Exception { return s.getBytes("UTF-8"); }
    /** 1.3's record of a file it patched: the original, and the hash of what it last wrote. */
    private void backup(String path, String stock, String now, String wrote) throws Exception {
        File dir = new File(state, "files/" + new File(path).getName());
        assertTrue(dir.mkdirs());
        Files.write(new File(dir, "stock"), b(stock));
        Properties j = new Properties(); j.setProperty("path", path); j.setProperty("current", Files.hash(b(wrote)));
        Files.store(new File(dir, "journal.properties"), j);
        File target = ops.file(path); target.getParentFile().mkdirs(); Files.write(target, b(now));
    }
    @Test public void putsBackWhatTilepadWroteAndDropsItsBackups() throws Exception {
        backup("/system/app/RightScreenHome.odex", "stock", "patched", "patched");
        backup("/system/priv-app/SystemUI.odex", "stock2", "stock2", "patched2");
        List<String> said = Migration.run(state, ops);
        assertEquals("stock", new String(Files.read(ops.file("/system/app/RightScreenHome.odex")), "UTF-8"));
        assertEquals(1, writes);
        assertTrue(said.toString(), said.contains("/system/app/RightScreenHome.odex: put back the original"));
        assertTrue(said.toString(), said.contains("/system/priv-app/SystemUI.odex: already the original"));
        assertFalse(new File(state, "files").exists());
        assertTrue(Migration.kept(state).isEmpty());
    }
    @Test public void leavesAFileSomethingElseChangedAndKeepsItsBackup() throws Exception {
        // A firmware update after 1.3 patched it (#60): the new firmware's file stays.
        backup("/system/priv-app/SystemUI.odex", "old firmware", "new firmware", "old firmware patched");
        List<String> said = Migration.run(state, ops);
        assertEquals("new firmware", new String(Files.read(ops.file("/system/priv-app/SystemUI.odex")), "UTF-8"));
        assertEquals(0, writes);
        assertTrue(said.get(0), said.get(0).contains("changed since Tilepad 1.3 wrote it"));
        assertEquals(Arrays.asList("/system/priv-app/SystemUI.odex"), Migration.kept(state));
    }
    @Test public void leavesTilepadsChangeUnderAnotherPackagesLivePatchCopy() throws Exception {
        // The file in /system underneath (here the fixture's file) is 1.3's change: it can't be written through the copy.
        backup("/system/app/RightScreenHome.odex", "stock", "patched", "patched");
        mounted.add("/system/app/RightScreenHome.odex");
        List<String> said = Migration.run(state, ops);
        assertEquals(0, writes);
        assertTrue(said.get(0), said.get(0).contains("under another NEMESIS package's LivePatch copy"));
        assertEquals(1, Migration.kept(state).size());
    }
    @Test public void dropsTheBackupOfAnOriginalUnderALivePatchCopy() throws Exception {
        backup("/system/app/RightScreenHome.odex", "stock", "stock", "patched");
        mounted.add("/system/app/RightScreenHome.odex");
        List<String> said = Migration.run(state, ops);
        assertEquals(Arrays.asList("/system/app/RightScreenHome.odex: already the original, under a LivePatch copy"), said);
        assertTrue(Migration.kept(state).isEmpty());
    }
    @Test public void nothingToDoWithoutBackups() {
        assertTrue(Migration.run(state, ops).isEmpty());
    }
}
