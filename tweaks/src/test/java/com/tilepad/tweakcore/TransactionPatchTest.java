package com.tilepad.tweakcore;

import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class TransactionPatchTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private File state, root, recipes;
    private Properties right;
    private PatchManager manager;
    private FakeSystem ops;
    private final byte[] original = new byte[160];
    private static final String KEY = "/system/usr/keylayout/daudio_test_base.kl", KEY2 = "/system/usr/keylayout/daudio_test2_base.kl";
    private static final byte[] KEYS = ("# keep comments\nkey 17 TUNE\nkey 34    CHANNEL_UP\nkey 35    CHANNEL_DOWN\nkey 97 CHANNEL_UP\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
    @Before public void setup() throws Exception {
        state = temp.newFolder("state"); root = temp.newFolder("root"); recipes = temp.newFolder("recipes");
        for (int i = 0; i < original.length; i++) original[i] = (byte) i;
        // Embedded optimized DEX checksum is valid even with no enabled operations.
        java.util.zip.Adler32 sum = new java.util.zip.Adler32(); sum.update(original, 52, 108);
        for (int i = 0; i < 4; i++) original[48 + i] = (byte) (sum.getValue() >>> (8 * i));
        ops = new FakeSystem();
        right = recipe("/system/app/RightScreenHome.odex");
        right.setProperty("nav", "80,50,01"); right.setProperty("popover", "90,5a,02");
        Files.store(new File(recipes, "right.properties"), right);
        Properties consent = recipe("/system/priv-app/SystemUI.odex"); consent.setProperty("consent", "80,50,03"); Files.store(new File(recipes, "consent.properties"), consent);
        Properties tracks = new Properties(); tracks.setProperty("kind", "tracks"); Files.store(new File(recipes, "tracks.properties"), tracks);
        for (String key : new String[]{KEY, KEY2}) { Files.write(ops.file(key), KEYS); ops.layouts.add(key); }
        manager = new PatchManager(state, recipes, ops);
    }
    private Properties recipe(String path) throws Exception {
        Properties p = new Properties(); p.setProperty("path", path); p.setProperty("apkPath", path + ".apk");
        p.setProperty("stockSha256", Files.hash(original)); p.setProperty("apkSha256", Files.hash(new byte[]{5}));
        p.setProperty("dexOffset", "40"); p.setProperty("dexSize", "120");
        Files.write(ops.file(path), original); Files.write(ops.file(path + ".apk"), new byte[]{5}); return p;
    }
    private static Config config(String... ids) { Config c = new Config(new Properties()); for (String id : ids) c.set(id, "true"); return c; }
    private Transaction transaction() { return new Transaction(state, new Transaction.Apply() { @Override public void run(Config c, Config previous, boolean rollback) throws Exception { manager.apply(c, previous, "boot-1"); } }); }
    @Test public void rightPanelOptionsComposeAndRestoreInEitherOrder() throws Exception {
        for (String[] sequence : new String[][]{{"nav", "popover"}, {"popover", "nav"}}) {
            manager.apply(config(sequence[0]), "boot-1");
            manager.apply(config(sequence), "boot-1");
            assertArrayEquals(PatchManager.transform(right, original, config("nav", "popover")), Files.read(ops.file(right.getProperty("path"))));
            manager.apply(config(sequence[1]), "boot-1");
            assertArrayEquals(PatchManager.transform(right, original, config(sequence[1])), Files.read(ops.file(right.getProperty("path"))));
            manager.apply(config(), "boot-1");
            assertArrayEquals(original, Files.read(ops.file(right.getProperty("path"))));
        }
        assertArrayEquals(original, Files.read(new File(state, "files/RightScreenHome.odex/stock")));
    }
    @Test public void repeatedEnableIsIdempotentAndTrackEditPreservesOtherKeys() throws Exception {
        Config c = config("tracks"); manager.apply(c, "boot-1"); int count = ops.writes;
        manager.apply(c, "boot-1"); assertEquals(count, ops.writes);
        String result = new String(Files.read(ops.file(KEY)), "UTF-8");
        assertTrue(result.contains("key 34    CHANNEL_DOWN\nkey 35    CHANNEL_UP"));
        assertTrue(result.contains("key 97 CHANNEL_UP")); assertTrue(result.contains("key 17 TUNE"));
        manager.apply(config(), "boot-1"); assertArrayEquals(KEYS, Files.read(ops.file(KEY)));
    }
    @Test public void eachFirmwareReleaseUsesTheRecipeMadeForItsStockFile() throws Exception {
        // Another release's RightScreenHome: different bytes outside the patched instructions.
        byte[] other = original.clone(); other[120] = 0;
        java.util.zip.Adler32 sum = new java.util.zip.Adler32(); sum.update(other, 52, 108);
        for (int i = 0; i < 4; i++) other[48 + i] = (byte) (sum.getValue() >>> (8 * i));
        Properties second = (Properties) right.clone(); second.setProperty("stockSha256", Files.hash(other));
        Files.store(new File(recipes, "right-v2.properties"), second);
        Files.write(ops.file(right.getProperty("path")), other);
        manager.apply(config("nav"), "boot-1");
        assertArrayEquals(PatchManager.transform(second, other, config("nav")), Files.read(ops.file(right.getProperty("path"))));
        // The backup decides from then on, and disabling restores that release's stock.
        manager.apply(config(), "boot-1");
        assertArrayEquals(other, Files.read(ops.file(right.getProperty("path"))));
    }
    @Test public void aFileNoReleaseMatchesIsReportedAsUnsupported() throws Exception {
        Files.write(ops.file(right.getProperty("path")), new byte[]{1, 2, 3});
        try { manager.check("nav", config()); fail(); }
        catch (IOException expected) { assertTrue(expected.getMessage().contains("help add compatibility")); }
    }
    @Test public void trackSwapFollowsTheLoadedLayoutAndStillRestoresOnesItPatched() throws Exception {
        ops.layouts.remove(KEY2);
        manager.apply(config("tracks"), "boot-1");
        assertArrayEquals(KEYS, Files.read(ops.file(KEY2)));
        assertFalse(Arrays.equals(KEYS, Files.read(ops.file(KEY))));
        // A later boot that doesn't report the layout still restores the one Tilepad changed.
        ops.layouts.clear();
        manager.apply(config(), config("tracks"), "boot-2");
        assertArrayEquals(KEYS, Files.read(ops.file(KEY)));
    }
    @Test public void trackSwapIsUnavailableWithoutALoadedLayout() throws Exception {
        ops.layouts.clear();
        try { manager.check("tracks", config()); fail(); } catch (IOException expected) { assertTrue(expected.getMessage().contains("key layout")); }
    }
    @Test public void findsTheLayoutsTheCarsInputDevicesLoaded() {
        String dump = "Event Hub State:\n  Devices:\n    -1: Virtual\n      KeyLayoutFile: /system/usr/keylayout/Generic.kl\n"
            + "    2: daudio_wp_daudioplus_neev23_us_knob\n      Classes: 0x00000001\n      KeyLayoutFile: \n"
            + "    3: daudio_wp_daudioplus_neev23_us_can\n      Classes: 0x00000001\n      KeyLayoutFile: /system/usr/keylayout/daudio_wp_daudioplus_neev23_base.kl\n"
            + "    4: daudio_wp_daudioplus_neev23_us\n      KeyLayoutFile: /system/usr/keylayout/daudio_wp_daudioplus_neev23_base.kl\n"
            + "    5: Some BT keyboard\n      KeyLayoutFile: /system/usr/keylayout/daudio_other_base.kl\n";
        assertEquals(Collections.singletonList("/system/usr/keylayout/daudio_wp_daudioplus_neev23_base.kl"), PatchManager.loadedLayouts(dump));
    }
    @Test public void allAffectedFilesValidateBeforeAnySystemWrite() throws Exception {
        Files.write(ops.file(KEY), new byte[]{9});
        try { manager.apply(config("consent", "tracks"), "boot-1"); fail(); } catch (IOException expected) { }
        assertEquals(0, ops.writes); assertArrayEquals(original, Files.read(ops.file("/system/priv-app/SystemUI.odex")));
    }
    @Test public void pairedApkMismatchRejectsEvenAStockOdex() throws Exception {
        Files.write(ops.file(right.getProperty("apkPath")), new byte[]{7});
        try { manager.apply(config("nav"), "boot-1"); fail(); } catch (IOException expected) { }
        assertEquals(0, ops.writes);
    }
    @Test public void recipesForOneOdexPickThePairedApkTheCarHas() throws Exception {
        // Kia V015.011 and V015.012 share SystemUI.odex but not SystemUI.apk: one recipe each.
        // The other release's sorts first, so file order alone would pick the wrong one.
        Properties other = recipe("/system/priv-app/SystemUI.odex"); other.setProperty("consent", "80,50,04");
        other.setProperty("apkSha256", Files.hash(new byte[]{7})); Files.store(new File(recipes, "consent-a.properties"), other);
        manager.check("consent", config());
        manager.apply(config("consent"), "boot-1");
        assertEquals(0x03, Files.read(ops.file("/system/priv-app/SystemUI.odex"))[80]);
        manager.apply(config(), "boot-1");
        Files.write(ops.file("/system/priv-app/SystemUI.odex.apk"), new byte[]{7});
        manager.check("consent", config());
        manager.apply(config("consent"), "boot-1");
        assertEquals(0x04, Files.read(ops.file("/system/priv-app/SystemUI.odex"))[80]);
    }
    @Test public void laterForeignChangesAreNeverOverwritten() throws Exception {
        manager.apply(config("nav"), "boot-1");
        Files.write(ops.file(right.getProperty("path")), new byte[]{55}); int count = ops.writes;
        try { manager.apply(config(), "boot-1"); fail(); } catch (IOException expected) { }
        assertEquals(count, ops.writes); assertArrayEquals(new byte[]{55}, Files.read(ops.file(right.getProperty("path"))));
        assertTrue(new File(state, "files/RightScreenHome.odex/stock").isFile());
    }
    @Test public void writeFailureRollsBackEveryChangedFileAndKeepsOldConfig() throws Exception {
        ops.failWrite = 2;
        try { transaction().commit(config("consent", "nav")); fail(); } catch (IOException expected) { assertTrue(expected.getMessage().contains("Previous settings")); }
        assertFalse(transaction().load().enabled("nav")); assertFalse(new File(state, "pending.properties").exists());
        assertArrayEquals(original, Files.read(ops.file("/system/priv-app/SystemUI.odex")));
        assertArrayEquals(original, Files.read(ops.file(right.getProperty("path"))));
    }
    @Test public void processDeathAfterReplacementResumesFromWriteAheadJournal() throws Exception {
        ops.crashWrite = 1;
        try { transaction().commit(config("consent", "nav")); fail(); } catch (SimulatedDeath expected) { }
        assertTrue(new File(state, "pending.properties").isFile());
        ops.crashWrite = -1; transaction().recover();
        assertTrue(transaction().load().enabled("consent")); assertTrue(transaction().load().enabled("nav"));
        assertFalse(new File(state, "pending.properties").exists());
        transaction().commit(config());
        assertArrayEquals(original, Files.read(ops.file(right.getProperty("path"))));
    }
    @Test public void failedEnableLeavesControlsUsableAfterSuccessfulRollback() throws Exception {
        Files.write(ops.file(KEY), new byte[]{99});
        try { transaction().commit(config("tracks")); fail(); } catch (IOException expected) { }
        assertFalse(new File(state, "pending.properties").exists());
        transaction().commit(config("nav")); assertTrue(transaction().load().enabled("nav"));
    }
    @Test public void changedSwitchDoesNotReadUnrelatedOwnedSystemFiles() throws Exception {
        Config before = config("nav", "popover", "tracks"); transaction().commit(before);
        assertTrue(ops.file(right.getProperty("apkPath")).delete());
        assertTrue(ops.file(right.getProperty("path")).delete());
        Config next = config("nav", "popover", "tracks", "consent"); transaction().commit(next);
        assertTrue(transaction().load().enabled("consent"));
        assertFalse(ops.file(right.getProperty("path")).exists());
    }
    @Test public void runtimeOptionsDoNotOpenAnyPatchFilesOrJournal() throws Exception {
        Config before = config("nav", "dst", "heaters"); transaction().commit(before);
        int writes = ops.writes;
        assertTrue(ops.file(right.getProperty("apkPath")).delete());
        Config next = new Config((Properties) before.values.clone()); next.set("threshold", "106"); next.set("region", "eu"); next.set("heaters", "false");
        transaction().commit(next);
        assertEquals(writes, ops.writes); assertEquals(106, transaction().load().number("threshold"));
        assertFalse(new File(state, "pending.properties").exists());
    }
    @Test public void recoveryRetainsScopeAfterAProcessDeath() throws Exception {
        transaction().commit(config("consent"));
        ops.crashWrite = ops.writes + 1;
        try { transaction().commit(config("consent", "nav")); fail(); } catch (SimulatedDeath expected) { }
        assertTrue(ops.file("/system/priv-app/SystemUI.odex.apk").delete());
        ops.crashWrite = -1; transaction().recover();
        assertTrue(transaction().load().enabled("nav"));
        assertNull(transaction().load().values.getProperty("_tilepad.delta"));
    }
    @Test public void fullRestoreAuditsOwnedFilesEvenWhenConfigAlreadySaysOff() throws Exception {
        manager.apply(config("nav"), "boot-1");
        assertFalse(transaction().load().enabled("nav"));
        transaction().commitFull(config());
        assertArrayEquals(original, Files.read(ops.file(right.getProperty("path"))));
    }
    @Test public void repeatedSelectionDoesNotRewriteConfigOrAuditPairedApk() throws Exception {
        Config before = config("nav"); transaction().commit(before);
        byte[] saved = Files.read(new File(state, "config.properties")); int writes = ops.writes;
        assertTrue(ops.file(right.getProperty("apkPath")).delete()); transaction().commit(before);
        assertEquals(writes, ops.writes); assertArrayEquals(saved, Files.read(new File(state, "config.properties")));
    }
    @Test public void scopedPanelChangesStillPreserveTheOtherPanelSwitch() throws Exception {
        transaction().commit(config("nav")); transaction().commit(config("nav", "popover")); transaction().commit(config("popover"));
        assertArrayEquals(PatchManager.transform(right, original, config("popover")), Files.read(ops.file(right.getProperty("path"))));
        transaction().commit(config()); assertArrayEquals(original, Files.read(ops.file(right.getProperty("path"))));
    }
    @Test public void aFullApplyRewritesAFileWhoseRecipeChanged() throws Exception {
        Properties consent = Files.properties(new File(recipes, "consent.properties"));
        consent.setProperty("consent", "80,50,03;90,5a,04"); Files.store(new File(recipes, "consent.properties"), consent);
        transaction().commit(config("consent"));
        // The next release drops the second operation; postinstall's reconcile is a full apply.
        consent.setProperty("consent", "80,50,03"); Files.store(new File(recipes, "consent.properties"), consent);
        manager.apply(transaction().load(), "boot-2");
        assertArrayEquals(PatchManager.transform(consent, original, config("consent")), Files.read(ops.file("/system/priv-app/SystemUI.odex")));
        transaction().commitFull(config());
        assertArrayEquals(original, Files.read(ops.file("/system/priv-app/SystemUI.odex")));
    }
    @Test public void restoreNeedsNoRecipeForTheBackedUpStock() throws Exception {
        transaction().commit(config("nav"));
        // A downgrade, or a release that dropped this firmware: no recipe matches the backup now.
        right.setProperty("stockSha256", Files.hash(new byte[]{1})); Files.store(new File(recipes, "right.properties"), right);
        assertTrue(ops.file(right.getProperty("apkPath")).delete());
        transaction().commitFull(config());
        assertArrayEquals(original, Files.read(ops.file(right.getProperty("path"))));
    }
    /** The firmware update replaced the patched file and its APK with the next release's stock (#60). */
    private byte[] updateFirmware(boolean knownRecipe) throws Exception {
        byte[] updated = original.clone(); updated[120] ^= 1;
        Files.write(ops.file(right.getProperty("path")), updated);
        Files.write(ops.file(right.getProperty("apkPath")), new byte[]{6});
        if (knownRecipe) {
            Properties next = (Properties) right.clone();
            next.setProperty("stockSha256", Files.hash(updated)); next.setProperty("apkSha256", Files.hash(new byte[]{6}));
            Files.store(new File(recipes, "right-next.properties"), next);
        }
        return updated;
    }
    @Test public void aFirmwareUpdateRetiresTheOldBackupAndPatchesTheNewStock() throws Exception {
        transaction().commit(config("nav"));
        byte[] updated = updateFirmware(true);
        Properties next = Files.properties(new File(recipes, "right-next.properties"));
        // Postinstall's reconcile after the update, then a change of setting.
        manager.apply(transaction().load(), "boot-2");
        assertArrayEquals(PatchManager.transform(next, updated, config("nav")), Files.read(ops.file(right.getProperty("path"))));
        assertArrayEquals(updated, Files.read(new File(state, "files/RightScreenHome.odex/stock")));
        transaction().commit(config("nav", "popover"));
        assertArrayEquals(PatchManager.transform(next, updated, config("nav", "popover")), Files.read(ops.file(right.getProperty("path"))));
        transaction().commitFull(config());
        assertArrayEquals(updated, Files.read(ops.file(right.getProperty("path"))));
    }
    @Test public void aFirmwareUpdateWithNoRecipeYetStillRestores() throws Exception {
        transaction().commit(config("nav"));
        byte[] updated = updateFirmware(false);
        try { transaction().commit(config("nav", "popover")); fail(); }
        catch (IOException expected) { assertTrue(expected.getMessage(), expected.getMessage().contains("isn't supported yet")); }
        transaction().commitFull(config());
        assertArrayEquals(updated, Files.read(ops.file(right.getProperty("path"))));
        assertFalse(new File(state, "files/RightScreenHome.odex").exists());
    }
    @Test public void anotherModsChangeIsRefusedOnceWithoutRepeating() throws Exception {
        transaction().commit(config("nav"));
        byte[] other = original.clone(); other[130] ^= 1;
        Files.write(ops.file(right.getProperty("path")), other);
        try { transaction().commit(config("nav", "popover")); fail(); }
        catch (IOException expected) {
            String m = expected.getMessage();
            assertEquals(m, m.indexOf("RightScreenHome.odex"), m.lastIndexOf("RightScreenHome.odex"));
            assertFalse(m, m.contains(".."));
        }
        assertArrayEquals(other, Files.read(ops.file(right.getProperty("path"))));
        assertArrayEquals(original, Files.read(new File(state, "files/RightScreenHome.odex/stock")));
    }
    @Test public void restoreWorksWithoutAnyRecipesButEnablingDoesNot() throws Exception {
        transaction().commit(config("consent", "nav", "tracks"));
        for (File f : recipes.listFiles()) assertTrue(f.delete());
        try { manager.apply(config("nav"), "boot-2"); fail(); } catch (IOException expected) { assertTrue(expected.getMessage().contains("Incomplete")); }
        transaction().commitFull(config());
        assertArrayEquals(original, Files.read(ops.file(right.getProperty("path"))));
        assertArrayEquals(original, Files.read(ops.file("/system/priv-app/SystemUI.odex")));
        assertArrayEquals(KEYS, Files.read(ops.file(KEY)));
    }
    @Test public void restoreCoversABackedUpFileNoRecipeNames() throws Exception {
        String path = "/system/app/Retired.odex";
        File dir = new File(state, "files/Retired.odex"); assertTrue(dir.mkdirs());
        Files.write(new File(dir, "stock"), original);
        Files.write(ops.file(path), new byte[]{42});
        Properties journal = new Properties(); journal.setProperty("path", path); journal.setProperty("current", Files.hash(new byte[]{42}));
        Files.store(new File(dir, "journal.properties"), journal);
        transaction().commitFull(config());
        assertArrayEquals(original, Files.read(ops.file(path)));
    }
    @Test public void auditSaysWhetherEachFileIsPatchedAsConfigured() throws Exception {
        transaction().commit(config("nav", "popover"));
        String audit = manager.audit(transaction().load());
        String entry = audit.substring(audit.indexOf("/system/app/RightScreenHome.odex"));
        assertTrue(entry.contains("recipe=right.properties\n"));
        assertTrue(entry.contains("stock=" + Files.hash(original) + " (Tilepad's backup)"));
        assertTrue(entry.contains("state=as configured"));
        // The file put back behind Tilepad's back, as if another tool restored it.
        Files.write(ops.file(right.getProperty("path")), original);
        assertTrue(manager.audit(transaction().load()).contains("state=stock, NOT as configured"));
        Files.write(ops.file(right.getProperty("path")), new byte[]{3});
        assertTrue(manager.audit(transaction().load()).contains("state=NEITHER stock nor as configured"));
        assertTrue(manager.audit(config()).contains("/system/priv-app/SystemUI.odex\n  recipe=consent.properties\n  stock=" + Files.hash(original) + " (the file; no backup)"));
    }
    private static final class SimulatedDeath extends Error { }
    private final class FakeSystem implements PatchManager.SystemOps {
        int writes, failWrite = -1, crashWrite = -1;
        final List<String> layouts = new ArrayList<>();
        @Override public List<String> layouts() { return new ArrayList<>(layouts); }
        @Override public File file(String path) { return new File(root, path.substring(1)); }
        @Override public void writable() { }
        @Override public void finish() { }
        @Override public void replace(File target, byte[] bytes) throws Exception {
            writes++; Files.write(target, bytes);
            if (writes == failWrite) throw new IOException("Simulated disk failure after replacement");
            if (writes == crashWrite) throw new SimulatedDeath();
        }
    }
}
