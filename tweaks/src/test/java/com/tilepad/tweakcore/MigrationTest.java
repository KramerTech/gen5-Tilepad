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
    private final Map<String, String> lower = new HashMap<>();
    private int writes;
    private final Migration.Ops ops = new Migration.Ops() {
        @Override public File file(String path) { return new File(root, path); }
        @Override public boolean mounted(String path) { return mounted.contains(path); }
        @Override public String underneath(String path) throws Exception {
            return lower.containsKey(path) ? Files.hash(b(lower.get(path))) : Files.hash(new File(root, path));
        }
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
    @Test public void putsBackWhatTilepadWroteAndPreservesRecoveryThroughAnInterruptedUpgrade() throws Exception {
        backup("/system/app/RightScreenHome.odex", "stock", "patched", "patched");
        backup("/system/priv-app/SystemUI.odex", "stock2", "stock2", "patched2");
        Migration.Result result = Migration.run(state, ops);
        List<String> said = result.lines;
        assertEquals("stock", new String(Files.read(ops.file("/system/app/RightScreenHome.odex")), "UTF-8"));
        assertEquals(1, writes);
        assertTrue(said.toString(), said.contains("/system/app/RightScreenHome.odex: put back the original"));
        assertTrue(said.toString(), said.contains("/system/priv-app/SystemUI.odex: already the original"));
        assertTrue(result.complete);
        assertEquals("stock", new String(Files.read(new File(state, "files/RightScreenHome.odex/stock")), "UTF-8"));
        assertTrue(new File(state, "files/SystemUI.odex/journal.properties").isFile());
        assertTrue(Migration.run(state, ops).complete);
        assertEquals(1, writes);
    }
    @Test public void leavesAFileSomethingElseChangedAndKeepsItsBackup() throws Exception {
        // A firmware update after 1.3 patched it (#60): the new firmware's file stays.
        backup("/system/priv-app/SystemUI.odex", "old firmware", "new firmware", "old firmware patched");
        Migration.Result result = Migration.run(state, ops);
        List<String> said = result.lines;
        assertFalse(result.complete);
        assertEquals("new firmware", new String(Files.read(ops.file("/system/priv-app/SystemUI.odex")), "UTF-8"));
        assertEquals(0, writes);
        assertTrue(said.get(0), said.get(0).contains("changed since Tilepad 1.3 wrote it"));
        assertEquals(Arrays.asList("/system/priv-app/SystemUI.odex"), Migration.kept(state));
    }
    @Test public void leavesTilepadsChangeUnderAnotherPackagesLivePatchCopy() throws Exception {
        // The file in /system underneath (here the fixture's file) is 1.3's change: it can't be written through the copy.
        backup("/system/app/RightScreenHome.odex", "stock", "patched", "patched");
        mounted.add("/system/app/RightScreenHome.odex");
        Migration.Result result = Migration.run(state, ops);
        List<String> said = result.lines;
        assertFalse(result.complete);
        assertEquals(0, writes);
        assertTrue(said.get(0), said.get(0).contains("under another NEMESIS package's LivePatch copy"));
        assertEquals(1, Migration.kept(state).size());
    }
    @Test public void verifiesAnOriginalUnderALivePatchCopyAndKeepsItsBackup() throws Exception {
        backup("/system/app/RightScreenHome.odex", "stock", "stock", "patched");
        mounted.add("/system/app/RightScreenHome.odex");
        Migration.Result result = Migration.run(state, ops);
        assertEquals(Arrays.asList("/system/app/RightScreenHome.odex: already the original, under a LivePatch copy"), result.lines);
        assertTrue(result.complete);
        assertEquals(1, Migration.kept(state).size());
    }
    @Test public void missingSystemFileOrJournalKeepsTheBackupAndBlocksUninstall() throws Exception {
        String path = "/system/app/RightScreenHome.odex";
        backup(path, "stock", "patched", "patched");
        assertTrue(ops.file(path).delete());
        assertFalse(Migration.run(state, ops).complete);
        assertTrue(new File(state, "files/RightScreenHome.odex/journal.properties").delete());
        assertFalse(Migration.run(state, ops).complete);
        assertTrue(new File(state, "files/RightScreenHome.odex/stock").isFile());
    }
    @Test public void retryRestoresOnlyTheProvenLegacyEditAfterItsOverlayIsGone() throws Exception {
        String panel = "/system/app/RightScreenHome.odex", ui = "/system/priv-app/SystemUI.odex";
        backup(panel, "stock", "patched", "patched");
        backup(ui, "stock2", "patched2", "patched2");
        mounted.add(panel);
        assertFalse(Migration.retry(state, ops, Arrays.asList(panel)).complete);
        assertEquals(0, writes);
        mounted.remove(panel);
        assertTrue(Migration.retry(state, ops, Arrays.asList(panel)).complete);
        assertEquals(1, writes);
        assertEquals("patched2", new String(Files.read(ops.file(ui)), "UTF-8"));
        assertTrue(Migration.retry(state, ops, Arrays.asList(panel)).complete);
        assertEquals(1, writes);
    }
    @Test public void retryLeavesDifferentFirmwareToTheNormalInstaller() throws Exception {
        String path = "/system/app/RightScreenHome.odex";
        backup(path, "old stock", "new firmware", "old patched");
        assertTrue(Migration.retry(state, ops, Arrays.asList(path)).complete);
        assertEquals(0, writes);
        assertEquals(1, Migration.kept(state).size());
    }
    @Test public void retryClassifiesTheUnderlyingBytesAndRefusesToWriteThroughAnOverlay() throws Exception {
        String path = "/system/app/RightScreenHome.odex";
        backup(path, "stock", "some other package's overlay", "patched");
        lower.put(path, "stock");
        mounted.add(path);
        assertTrue(Migration.retry(state, ops, Arrays.asList(path)).complete);

        lower.put(path, "patched");
        assertFalse(Migration.retry(state, ops, Arrays.asList(path)).complete);
        mounted.remove(path);
        assertFalse(Migration.retry(state, ops, Arrays.asList(path)).complete);
        assertEquals(0, writes);
        assertTrue(new File(state, "files/RightScreenHome.odex/stock").exists());
    }
    @Test public void nothingToDoWithoutBackups() {
        Migration.Result result = Migration.run(state, ops);
        assertTrue(result.complete);
        assertTrue(result.lines.isEmpty());
    }
}
