package com.tilepad.tweakcore;

import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import java.util.zip.ZipFile;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class LivePatchTweaksTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private static final String SRC = "aaaa", OLD = "bbbb";

    private static LivePatchTweaks.Job job(int seq, String state, String action, String tweak) {
        return new LivePatchTweaks.Job(seq, action, "tilepad." + tweak, state, state.equals("failed") ? "Conflicts with ccnc.gen5w: canShowSSOsd" : "");
    }
    private static List<String> plan(boolean want, boolean switched, String installed, LivePatchTweaks.Job... queue) throws IOException {
        return LivePatchTweaks.plan("nav", want, switched, installed, want ? SRC : "", Arrays.asList(queue));
    }
    @Test public void onQueuesTheBuildUnlessThatIsWhatIsInstalledOrWaiting() throws Exception {
        assertEquals(Arrays.asList("add"), plan(true, true, null));
        assertEquals(Collections.emptyList(), plan(true, true, SRC));
        assertEquals(Collections.emptyList(), plan(true, false, null, job(3, "queued", "install", "nav")));
        // Built from an older Tilepad's files: an update.
        assertEquals(Arrays.asList("add"), plan(true, false, OLD));
        // Another tweak's jobs don't count.
        assertEquals(Arrays.asList("add"), plan(true, true, null, job(3, "queued", "install", "popover")));
    }
    @Test public void offQueuesTheUninstallAndDropsWaitingInstalls() throws Exception {
        assertEquals(Arrays.asList("uninstall"), plan(false, true, SRC));
        assertEquals(Collections.emptyList(), plan(false, true, null));
        assertEquals(Arrays.asList("delete 4"), plan(false, true, null, job(4, "queued", "install", "nav")));
        // An update waiting for an installed one: drop it, then remove what's there.
        assertEquals(Arrays.asList("delete 4", "uninstall"), plan(false, true, OLD, job(4, "queued", "install", "nav")));
        assertEquals(Collections.emptyList(), plan(false, true, SRC, job(5, "queued", "uninstall", "nav")));
    }
    @Test public void switchingBackBeforeTheQueueRunsCancelsTheWaitingJob() throws Exception {
        // On, then off again: the waiting uninstall goes, and the installed package is already this build.
        assertEquals(Arrays.asList("delete 5"), plan(true, true, SRC, job(5, "queued", "uninstall", "nav")));
        // The same with an older build installed: the update follows.
        assertEquals(Arrays.asList("delete 5", "add"), plan(true, true, OLD, job(5, "queued", "uninstall", "nav")));
    }
    @Test public void aRefusalStaysUntilTheTweakIsSwitchedOnAgain() throws Exception {
        LivePatchTweaks.Job failed = job(6, "failed", "install", "nav");
        assertEquals(Collections.emptyList(), plan(true, false, null, failed));
        assertEquals(Arrays.asList("delete 6", "add"), plan(true, true, null, failed));
        assertEquals(Arrays.asList("delete 6"), plan(false, true, null, failed));
        List<LivePatchTweaks.Job> queue = Collections.singletonList(failed);
        assertEquals("NEMESIS couldn't install this tweak: Conflicts with ccnc.gen5w: canShowSSOsd", LivePatchTweaks.refusal("nav", true, queue));
        assertEquals("", LivePatchTweaks.refusal("nav", false, queue));
        assertEquals("", LivePatchTweaks.refusal("popover", true, queue));
    }
    @Test public void anInstallARestartCutShortIsQueuedAgainAtTheNextStart() throws Exception {
        // 1.3's Package Manager restarts without waiting for the queue: every tweak package comes back interrupted.
        assertEquals(Arrays.asList("delete 4", "add"), plan(true, false, null, job(4, "interrupted", "install", "nav")));
        // A refusal still waits for the tweak to be switched on again.
        assertEquals(Collections.emptyList(), plan(true, false, null, job(4, "failed", "install", "nav")));
    }
    @Test public void aRunningJobIsLeftAloneAndASwitchSaysWhy() throws Exception {
        assertEquals(Collections.emptyList(), plan(false, false, SRC, job(7, "running", "install", "nav")));
        try { plan(false, true, SRC, job(7, "running", "install", "nav")); fail(); }
        catch (IOException expected) { assertTrue(expected.getMessage(), expected.getMessage().startsWith("NEMESIS is installing this tweak right now.")); }
        assertTrue(LivePatchTweaks.progress("nav", true, Collections.singletonList(job(7, "running", "install", "nav"))).contains("takes a few minutes the first time"));
        assertTrue(LivePatchTweaks.progress("nav", true, Collections.singletonList(job(7, "queued", "install", "nav"))).contains("takes a few minutes the first time"));
        assertFalse(LivePatchTweaks.progress("nav", false, Collections.singletonList(job(7, "queued", "uninstall", "nav"))).contains("minutes"));
        assertEquals("", LivePatchTweaks.progress("nav", true, Collections.<LivePatchTweaks.Job>emptyList()));
    }
    @Test public void reconciliationLeavesRecoveryToNemesisEvenWithOtherJobsForTheSameTweak() throws Exception {
        for (String action : Arrays.asList("repair", "restore", "future-action"))
            for (String state : Arrays.asList("queued", "running", "failed", "interrupted")) {
                LivePatchTweaks.Job recovery = job(9, state, action, "nav");
                for (String source : new String[]{null, OLD, SRC}) for (boolean want : new boolean[]{true, false}) {
                    assertTrue(plan(want, false, source, job(8, "interrupted", "install", "nav"), recovery).isEmpty());
                    try { plan(want, true, source, recovery); fail(action + " " + state); }
                    catch (IOException expected) { assertTrue(expected.getMessage().contains("NEMESIS")); }
                }
            }
        assertEquals(Arrays.asList("add"), plan(true, false, null, job(1, "queued", "restore", "popover")));
    }
    @Test public void recoveryStatusNamesTheActionAndPreservesTheFailure() {
        for (String action : Arrays.asList("repair", "restore")) {
            for (String state : Arrays.asList("queued", "running")) {
                List<LivePatchTweaks.Job> jobs = Collections.singletonList(job(9, state, action, "nav"));
                assertTrue(LivePatchTweaks.progress("nav", true, jobs).contains(action));
            }
            for (String state : Arrays.asList("failed", "interrupted")) {
                List<LivePatchTweaks.Job> jobs = Collections.singletonList(new LivePatchTweaks.Job(9, action, "tilepad.nav", state, "disk full"));
                String reason = LivePatchTweaks.refusal("nav", false, jobs);
                assertTrue(reason, reason.contains(action) && reason.contains("disk full"));
            }
        }
    }
    @Test public void descriptorsMatchWhatNemesisInstalled() {
        String consent = LivePatchTweaks.descriptor("consent", "2.0.0", SRC, Collections.<String>emptyList());
        assertTrue(consent, consent.startsWith("[nemesis]\nversion=1.3\nid=tilepad.consent\n"));
        assertTrue(consent, consent.contains("\ndepends=tilepad,usb-handler@>=1.17.3\n"));
        assertTrue(consent, consent.contains("\ntilepad-source=aaaa\n"));
        assertTrue(consent, consent.contains("\npreinstall=bin/recover-legacy.sh\n"));
        assertTrue(consent, consent.endsWith("[patch.1]\ntarget=/system/priv-app/SystemUI.odex\nengine=dex\npack=pack\napp=SystemUI\n"));
        String tracks = LivePatchTweaks.descriptor("tracks", "2.0.0", SRC, Arrays.asList("/system/usr/keylayout/daudio_a_base.kl", "/system/usr/keylayout/daudio_b_base.kl"));
        assertTrue(tracks, tracks.startsWith("[nemesis]\nversion=1.2\nid=tilepad.tracks\n"));
        assertTrue(tracks, tracks.contains("[patch.1]\ntarget=/system/usr/keylayout/daudio_a_base.kl\nengine=exec\ntool=bin/swap-tracks.sh\ninput=\n"));
        assertTrue(tracks, tracks.endsWith("[patch.2]\ntarget=/system/usr/keylayout/daudio_b_base.kl\nengine=exec\ntool=bin/swap-tracks.sh\ninput=\n"));
    }
    @Test public void readsTheLoadedLayoutsFromDumpsysInput() {
        String dump = "  Devices:\n    2: daudio_keypad\n      Classes: 0x00000001\n      KeyLayoutFile: /system/usr/keylayout/daudio_wp_daudioplus_neev23_base.kl\n"
            + "    3: daudio_swrc\n      KeyLayoutFile: /system/usr/keylayout/daudio_wp_daudioplus_neev23_base.kl\n"
            + "    4: gpio-keys\n      KeyLayoutFile: /system/usr/keylayout/Generic.kl\n";
        assertEquals(Arrays.asList("/system/usr/keylayout/daudio_wp_daudioplus_neev23_base.kl"), LivePatchTweaks.loadedLayouts(dump));
    }
    @Test public void aPackageIsItsDescriptorAndTheTweaksFilesWithAHashOfBoth() throws Exception {
        File home = temp.newFolder("home"), pack = new File(home, "livepatch/nav/pack/delta");
        assertTrue(pack.mkdirs());
        Files.write(new File(pack, "RightScreenHome.delta"), "edit".getBytes("UTF-8"));
        LivePatchTweaks.Build b = new LivePatchTweaks.Build("nav", "2.0.0", LivePatchTweaks.files(new File(home, "livepatch/nav")), Collections.<String>emptyList());
        File zip = temp.newFile("nav.zip");
        b.write(zip);
        try (ZipFile z = new ZipFile(zip)) {
            assertNotNull(z.getEntry("pack/delta/RightScreenHome.delta"));
            assertNotNull(z.getEntry("NEMESIS.data"));
            java.util.zip.ZipEntry hook = z.getEntry("bin/recover-legacy.sh");
            assertNotNull(hook);
            try (java.util.Scanner reader = new java.util.Scanner(z.getInputStream(hook), "UTF-8").useDelimiter("\\A")) {
                String command = reader.next();
                assertTrue(command, command.endsWith("migrate-tweak /system/app/RightScreenHome.odex\n"));
            }
        }
        Files.write(new File(pack, "RightScreenHome.delta"), "other".getBytes("UTF-8"));
        assertNotEquals(b.source, new LivePatchTweaks.Build("nav", "2.0.0", LivePatchTweaks.files(new File(home, "livepatch/nav")), Collections.<String>emptyList()).source);
    }
    @Test public void readsJobsAndTheReasonAFailedOnePrinted() throws Exception {
        File queue = temp.newFolder("queue");
        Files.write(new File(queue, "00000002.job"), "action=install\nid=tilepad.nav\nname=x\nzip=/z\nrisk=0\nstate=failed\nboot=b\nrc=26\nunclean=0\n".getBytes("UTF-8"));
        Files.write(new File(queue, "00000002.out"), "porting\nRightScreenHome: no override for a()V\n\n".getBytes("UTF-8"));
        Files.write(new File(queue, "00000003.job"), "action=uninstall\nid=tilepad.consent\nstate=queued\n".getBytes("UTF-8"));
        List<LivePatchTweaks.Job> jobs = LivePatchTweaks.jobs(queue);
        assertEquals(2, jobs.size());
        assertEquals("RightScreenHome: no override for a()V", jobs.get(0).reason);
        assertEquals(3, jobs.get(1).seq);
        assertTrue(jobs.get(1).waiting());
    }
    @Test public void aPortThatFailsBecauseNemesisEngineWontLoadSaysToReinstallNemesis() throws Exception {
        File queue = temp.newFolder("nemesis", "queue"), logs = temp.newFolder("nemesis", "logs");
        Files.write(new File(queue, "00000001.job"), "action=install\nid=tilepad.consent\nstate=failed\n".getBytes("UTF-8"));
        Files.write(new File(queue, "00000001.out"), "SystemUI: porting failed, see livepatch-tilepad.consent.log\n".getBytes("UTF-8"));
        Files.write(new File(logs, "livepatch-tilepad.consent.log"), ("Unable to locate class 'porter/Main'\njava.lang.NoClassDefFoundError: porter/Main\n"
            + "Caused by: java.lang.ClassNotFoundException: Didn't find class \"porter.Main\"\n").getBytes("UTF-8"));
        List<LivePatchTweaks.Job> jobs = LivePatchTweaks.jobs(queue);
        assertEquals(LivePatchTweaks.ENGINE_BROKEN, jobs.get(0).reason);
        assertEquals(LivePatchTweaks.ENGINE_BROKEN, LivePatchTweaks.refusal("consent", true, jobs));
        // Any other porting failure keeps NEMESIS's own words.
        Files.write(new File(logs, "livepatch-tilepad.consent.log"), "SystemUI FAIL override SystemUI: no override for a()V\n".getBytes("UTF-8"));
        assertEquals("NEMESIS couldn't install this tweak: SystemUI: porting failed, see livepatch-tilepad.consent.log",
            LivePatchTweaks.refusal("consent", true, LivePatchTweaks.jobs(queue)));
    }
    private static class RemovalCar implements LivePatchTweaks.Car {
        final List<String> calls = new ArrayList<>();
        CommandFailure failure = new CommandFailure(1, "not installed: tilepad.consent");

        @Override public String version() { throw new AssertionError(); }
        @Override public List<String> layouts() { throw new AssertionError(); }
        @Override public File work() { throw new AssertionError(); }
        @Override public List<LivePatchTweaks.Job> jobs() { return Collections.emptyList(); }
        @Override public Map<String, String> installed(String id) {
            // Both descriptors remain on disk, but only nav is in the package database (#88).
            return id.equals("tilepad.consent") || id.equals("tilepad.nav") ? Collections.emptyMap() : null;
        }
        @Override public String nemesis(String... args) throws IOException {
            calls.add(String.join(" ", args));
            if (args[2].equals("tilepad.consent")) throw failure;
            return "";
        }
    }

    @Test public void decliningASwitchDuringRecoveryDoesNotBlockOtherSettings() throws Exception {
        File state = temp.newFolder();
        RemovalCar car = new RemovalCar() {
            @Override public List<LivePatchTweaks.Job> jobs() {
                return Collections.singletonList(job(9, "queued", "restore", "tracks"));
            }
        };
        Transaction tx = new Transaction(state, (next, previous, rollback) ->
            LivePatchTweaks.apply(car, state, next, previous, rollback));
        Config next = tx.load();
        next.set("tracks", "true");
        try { tx.commit(next); fail(); }
        catch (IOException expected) { assertTrue(expected.getMessage(), expected.getMessage().contains("restore job")); }
        assertFalse(tx.load().enabled("tracks"));
        assertFalse(new File(state, "pending.properties").exists());
        assertTrue(car.calls.isEmpty());
    }

    @Test public void restoreContinuesPastAnAlreadyRemovedPackage() throws Exception {
        RemovalCar car = new RemovalCar();
        File state = temp.newFolder();
        Transaction tx = new Transaction(state, (next, previous, rollback) -> {
            assertFalse(rollback);
            assertEquals(Collections.singletonList("tilepad.nav: uninstall"),
                LivePatchTweaks.apply(car, state, next, previous));
        });
        Config before = tx.load();
        before.set("consent", "true");
        Files.store(new File(state, "config.properties"), before.values);
        Config restored = tx.load();
        for (String id : Config.IDS) restored.set(id, "false");
        tx.commitFull(restored);
        assertEquals(Arrays.asList("queue uninstall tilepad.consent", "queue uninstall tilepad.nav"), car.calls);
        assertFalse(tx.load().enabled("consent"));
        assertFalse(new File(state, "pending.properties").exists());
    }

    @Test public void removalPropagatesOtherQueueFailures() throws Exception {
        RemovalCar car = new RemovalCar();
        for (CommandFailure failure : Arrays.asList(new CommandFailure(1, "not installed: tilepad.nav"),
                new CommandFailure(2, "not installed: tilepad.consent"), new CommandFailure(1, "queue unavailable"))) {
            car.failure = failure;
            try { LivePatchTweaks.apply(car, temp.getRoot(), new Config(new Properties()), null); fail(); }
            catch (CommandFailure expected) { assertSame(failure, expected); }
        }
    }

    @Test public void applyQueuesOnlyTheSwitchedTweaksAndMovesTheZipIn() throws Exception {
        final File home = temp.newFolder("home2"), work = temp.newFolder("work");
        for (String t : new String[]{"consent", "nav", "popover"}) {
            File d = new File(home, "livepatch/" + t + "/pack");
            assertTrue(d.mkdirs());
            Files.write(new File(d, "x"), t.getBytes("UTF-8"));
        }
        final List<String> calls = new ArrayList<>();
        final Map<String, Map<String, String>> installed = new HashMap<>();
        installed.put("tilepad.popover", new HashMap<String, String>());
        LivePatchTweaks.Car car = new LivePatchTweaks.Car() {
            @Override public String version() { return "2.0.0"; }
            @Override public List<String> layouts() { return Collections.emptyList(); }
            @Override public List<LivePatchTweaks.Job> jobs() { return Collections.emptyList(); }
            @Override public Map<String, String> installed(String id) { return installed.get(id); }
            @Override public String nemesis(String... args) {
                calls.add(String.join(" ", args).replace(work.getPath() + "/", ""));
                if (args[1].equals("add")) assertTrue(new File(args[3]).isFile());
                return "";
            }
            @Override public File work() { return work; }
        };
        Config before = new Config(new Properties()), after = new Config(new Properties());
        before.set("popover", "true");
        after.set("consent", "true");
        List<String> done = LivePatchTweaks.apply(car, home, after, before);
        assertEquals(Arrays.asList("queue add --move tilepad.consent.zip", "queue uninstall tilepad.popover"), calls);
        assertEquals(Arrays.asList("tilepad.consent: add", "tilepad.popover: uninstall"), done);
        assertFalse(new File(work, "tilepad.consent.zip").exists());
    }
}
