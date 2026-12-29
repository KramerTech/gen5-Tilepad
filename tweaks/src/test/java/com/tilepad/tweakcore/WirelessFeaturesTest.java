package com.tilepad.tweakcore;

import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class WirelessFeaturesTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final Map<String, Map<String, String>> packages = new HashMap<>();
    private final Map<String, String> versions = new HashMap<>();
    private final List<LivePatchTweaks.Job> jobs = new ArrayList<>();
    private final List<String> calls = new ArrayList<>();
    /** What `queue run` leaves: the package installed, or a failed job with this reason. */
    private String runFails;
    private File work;

    private final LivePatchTweaks.Car car = new LivePatchTweaks.Car() {
        @Override public String version() { return "2.0.0"; }
        @Override public List<String> layouts() { return Collections.emptyList(); }
        @Override public List<LivePatchTweaks.Job> jobs() { return jobs; }
        @Override public Map<String, String> installed(String id) { return packages.get(id); }
        @Override public String nemesis(String... args) {
            calls.add(String.join(" ", args).replace(work.getPath() + "/", ""));
            if (args[1].equals("add")) assertTrue(new File(args[3]).isFile());
            if (args[1].equals("run")) {
                if (runFails == null) have("wireless.projection", "2.0.5", "");
                else jobs.add(new LivePatchTweaks.Job(9, "install", "wireless.projection", "failed", runFails));
            }
            return "";
        }
        @Override public File work() { return work; }
    };

    private void have(String id, String version, String depends) {
        Map<String, String> d = new HashMap<>();
        d.put("id", id); d.put("name", id.equals("korea.projection") ? "Korea Projection" : id); d.put("package-version", version);
        if (!depends.isEmpty()) d.put("depends", depends);
        packages.put(id, d);
        versions.put(id, version);
    }
    private File copy(String depends) throws IOException {
        File zip = temp.newFile("wireless.projection.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("NEMESIS.data"));
            out.write(("[nemesis]\nid=wireless.projection\nname=Enable Wireless Features\npackage-version=2.0.5\ndepends=" + depends + "\n").getBytes("UTF-8"));
            out.closeEntry();
        }
        return zip;
    }
    @Before public void setUp() throws IOException {
        work = temp.newFolder("work");
        have("usb-handler", "1.17.3", "");
    }

    @Test public void theTileQueuesTheCopyRunsTheQueueAndKeepsTheCopy() throws Exception {
        File copy = copy("usb-handler@>=1.17,!wireless.carplay.aa");
        assertEquals("installed", WirelessFeatures.install(car, copy, false, versions));
        assertEquals(Arrays.asList("queue add --move wireless.projection.zip", "queue run"), calls);
        assertTrue(copy.isFile());
        assertFalse(new File(work, "wireless.projection.zip").exists());
    }
    @Test public void aJobOnlyQueuesIt() throws Exception {
        assertEquals("queued", WirelessFeatures.install(car, copy("usb-handler@>=1.17"), true, versions));
        assertEquals(Arrays.asList("queue add --move wireless.projection.zip"), calls);
    }
    @Test public void installedOrQueuedAlreadyQueuesNothing() throws Exception {
        File copy = copy("usb-handler@>=1.17");
        jobs.add(new LivePatchTweaks.Job(3, "install", "wireless.projection", "queued", ""));
        assertEquals("queued", WirelessFeatures.install(car, copy, false, versions));
        jobs.clear();
        have("wireless.projection", "2.0.1", "");
        assertEquals("installed", WirelessFeatures.install(car, copy, false, versions));
        assertTrue(calls.isEmpty());
    }
    @Test public void wirelessInstallNeverReplacesARecoveryJob() throws Exception {
        File copy = copy("usb-handler@>=1.17");
        for (String action : Arrays.asList("repair", "restore")) {
            for (String state : Arrays.asList("queued", "running", "failed", "interrupted")) {
                jobs.clear();
                jobs.add(new LivePatchTweaks.Job(4, action, "wireless.projection", state, "disk full"));
                if (jobs.get(0).stopped()) {
                    try { WirelessFeatures.install(car, copy, false, versions); fail(); }
                    catch (IOException expected) { assertTrue(expected.getMessage().contains("disk full")); }
                } else assertEquals("queued", WirelessFeatures.install(car, copy, false, versions));
                assertTrue(calls.isEmpty());
            }
        }
    }
    @Test public void aPackageItCantLiveWithRefusesItBeforeAnythingIsQueued() throws Exception {
        File copy = copy("usb-handler@>=1.17,!wireless.carplay.aa");
        have("korea.projection", "1.8.2", "!niro.carplay.hotspot,!wireless.projection,!enhanced.projection");
        try { WirelessFeatures.install(car, copy, false, versions); fail(); }
        catch (IOException e) { assertEquals("Korea Projection can't be installed alongside Enable Wireless Features. Uninstall Korea Projection first.", e.getMessage()); }
        packages.remove("korea.projection"); versions.remove("korea.projection");
        have("wireless.carplay.aa", "1.0", "");
        try { WirelessFeatures.install(car, copy, false, versions); fail(); }
        catch (IOException e) { assertTrue(e.getMessage(), e.getMessage().startsWith("Enable Wireless Features can't be installed alongside wireless.carplay.aa.")); }
        assertTrue(calls.isEmpty());
    }
    @Test public void aRefusalOnlyForOtherVersionsDoesntCount() throws Exception {
        have("projection.ev-routing", "1.2.0", "!wireless.projection@<=1.99");
        assertEquals("installed", WirelessFeatures.install(car, copy("usb-handler@>=1.17"), false, versions));
    }
    @Test public void aFailedInstallSaysNemesissReasonNotAnOlderJobs() throws Exception {
        jobs.add(new LivePatchTweaks.Job(4, "install", "wireless.projection", "failed", "an older reason"));
        runFails = "android.hardware.wifi.xml: Some Package already replaces it";
        try { WirelessFeatures.install(car, copy("usb-handler@>=1.17"), false, versions); fail(); }
        catch (IOException e) { assertEquals(runFails, e.getMessage()); }
    }
    @Test public void withoutTheCopyItSaysSo() throws Exception {
        try { WirelessFeatures.install(car, new File(work, "missing.zip"), false, versions); fail(); }
        catch (IOException e) { assertTrue(e.getMessage(), e.getMessage().contains("Reinstall Tilepad")); }
    }
    @Test public void aStartFinishesAHandoverARestartCutShortOnce() throws Exception {
        File copy = copy("usb-handler@>=1.17"), record = temp.newFile("wifi-client");
        jobs.add(new LivePatchTweaks.Job(2, "install", "wireless.projection", "interrupted", ""));
        assertEquals("Enable Wireless Features installed", WirelessFeatures.resume(car, copy, record, versions));
        assertEquals(Arrays.asList("queue delete 2", "queue add --move wireless.projection.zip", "queue run"), calls);
        assertFalse(record.exists());
        assertNull(WirelessFeatures.resume(car, copy, record, versions));
    }
    @Test public void aStartAfterTheUsualHandoverOnlyDropsTheRecord() throws Exception {
        File record = temp.newFile("wifi-client");
        have("wireless.projection", "2.0.5", "");
        assertEquals("Enable Wireless Features installed", WirelessFeatures.resume(car, copy("usb-handler@>=1.17"), record, versions));
        assertTrue(calls.isEmpty());
        assertFalse(record.exists());
    }
    @Test public void aStartThatCantInstallItStillDropsTheRecord() throws Exception {
        File record = temp.newFile("wifi-client");
        runFails = "something NEMESIS said";
        assertEquals("Enable Wireless Features didn't install: something NEMESIS said", WirelessFeatures.resume(car, copy("usb-handler@>=1.17"), record, versions));
        assertFalse(record.exists());
    }
}
