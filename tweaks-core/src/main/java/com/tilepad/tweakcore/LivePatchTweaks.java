package com.tilepad.tweakcore;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Tilepad 2's file tweaks. Each is its own NEMESIS LivePatch package, tilepad.<tweak>, which NEMESIS
 * ports onto the stock file and mounts over it at boot; nothing under /system is written. A tweak's
 * package is built on the car from what Tilepad ships in livepatch/<tweak>/ (a dex pack, or the track
 * swap's exec tool aimed at the key layout this car loaded) and handed to NEMESIS's queue, which
 * installs one job at a time and then asks for the one restart that applies them. Switching a
 * tweak off queues its uninstall. A refusal (a conflict with another package, a build the pack
 * can't port to) is NEMESIS's own last line in the job's output, shown under the tweak.
 */
public final class LivePatchTweaks {
    public static final String NEMESIS = "/system/xbin/nemesis";
    static final File QUEUE = new File("/data/nemesis/queue"), APPS = new File("/data/nemesis/apps");
    /** The NEMESIS release these packages need (usb-handler carries NEMESIS's version). */
    static final String NEMESIS_MIN = "1.17.3";
    /** The key that says which build of a tweak's files an installed package came from. */
    static final String SOURCE = "tilepad-source";
    private static final String LEGACY_HOOK = "bin/recover-legacy.sh";

    /** One tweak's package: its name and line for NEMESIS Manager and its [patch.1] (targets filled in on the car). */
    static final class Spec {
        final String tweak, name, shortDesc, target, engine;
        Spec(String tweak, String name, String shortDesc, String target, String engine) {
            this.tweak = tweak; this.name = name; this.shortDesc = shortDesc; this.target = target; this.engine = engine;
        }
        String id() { return "tilepad." + tweak; }
        String app() { return new File(target).getName().replace(".odex", ""); }
    }
    static final Spec[] SPECS = {
        new Spec("consent", "Tilepad: Skip Startup Safety Brief", "Goes straight past the safety brief at startup.", "/system/priv-app/SystemUI.odex", "dex"),
        new Spec("tracks", "Tilepad: Swap Steering-Wheel Track Buttons", "Up selects the next track, down the previous.", null, "exec"),
        new Spec("nav", "Tilepad: Hide Right-Hand Nav Handle", "Hides the nav handle at the right edge.", "/system/app/RightScreenHome.odex", "dex"),
        new Spec("popover", "Tilepad: Disable Right-Hand Pop-Over", "Stops the right-hand pop-over covering the screen.", "/system/app/RightScreenHome.odex", "dex"),
    };
    static Spec spec(String tweak) {
        for (Spec s : SPECS) if (s.tweak.equals(tweak)) return s;
        throw new IllegalArgumentException("Not a file tweak: " + tweak);
    }
    public static String packageId(String tweak) { return spec(tweak).id(); }

    // The track swap reads only the key layout NEMESIS passes in. An empty input list lets
    // 1.18 reuse unchanged outputs during repair. Earlier versions ignore the extra field.
    private static final String TRACK_TOOL = "engine=exec\ntool=bin/swap-tracks.sh\ninput=\n";

    /** NEMESIS.data for a tweak's package. targets are the key layouts for the track swap, else unused. */
    static String descriptor(String tweak, String version, String source, List<String> targets) {
        Spec s = spec(tweak);
        StringBuilder b = new StringBuilder("[nemesis]\n")
            // A fingerprint pack needs descriptor 1.3; the exec tool only needs LivePatch (1.2).
            .append("version=").append(s.engine.equals("dex") ? "1.3" : "1.2").append('\n')
            .append("id=").append(s.id()).append('\n')
            .append("name=").append(s.name).append('\n')
            .append("type=livepatch\n")
            .append("package-version=").append(version).append('\n')
            .append("short-desc=").append(s.shortDesc).append('\n')
            .append("depends=tilepad,usb-handler@>=").append(NEMESIS_MIN).append('\n')
            .append("os=any\nmodels=any\n")
            .append("preinstall=").append(LEGACY_HOOK).append('\n')
            .append(SOURCE).append('=').append(source).append('\n');
        if (s.engine.equals("dex")) {
            b.append("\n[patch.1]\ntarget=").append(s.target).append("\nengine=dex\npack=pack\napp=").append(s.app()).append('\n');
        } else {
            int n = 0;
            for (String target : targets)
                b.append("\n[patch.").append(++n).append("]\ntarget=").append(target).append('\n').append(TRACK_TOOL);
        }
        return b.toString();
    }

    /** The steering-wheel key layouts the car loaded this boot: KeyLayoutFile of each daudio_* device in {@code dumpsys input}. */
    static final Pattern LAYOUT = Pattern.compile("/system/usr/keylayout/daudio_[A-Za-z0-9_]+_base\\.kl");
    public static List<String> loadedLayouts(String dumpsysInput) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("(?m)^\\s+\\d+: (daudio_\\S*)\\s*\\n(?:.*\\n)*?\\s+KeyLayoutFile: (\\S*)").matcher(dumpsysInput);
        while (m.find()) if (LAYOUT.matcher(m.group(2)).matches() && !out.contains(m.group(2))) out.add(m.group(2));
        return out;
    }

    /** Every file under dir, by path relative to it, in a fixed order. */
    static SortedMap<String, File> files(File dir) throws IOException {
        SortedMap<String, File> out = new TreeMap<>();
        collect(dir, "", out);
        if (out.isEmpty()) throw new IOException("Tilepad's files for this tweak are missing (" + dir + "). Reinstall Tilepad.");
        return out;
    }
    private static void collect(File dir, String prefix, SortedMap<String, File> out) {
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            if (f.isDirectory()) collect(f, prefix + f.getName() + "/", out);
            else out.put(prefix + f.getName(), f);
        }
    }
    /** A hash of a tweak's files and targets: an installed package is current when its SOURCE matches. */
    static String source(SortedMap<String, File> files, List<String> targets) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        for (Map.Entry<String, File> e : files.entrySet()) {
            d.update(e.getKey().getBytes("UTF-8")); d.update((byte) 0);
            d.update(Files.read(e.getValue())); d.update((byte) 0);
        }
        // Refresh existing track packages once when their tool declaration changes.
        if (!targets.isEmpty()) d.update(TRACK_TOOL.getBytes("UTF-8"));
        for (String t : targets) { d.update(t.getBytes("UTF-8")); d.update((byte) 0); }
        StringBuilder hex = new StringBuilder();
        for (byte b : d.digest()) hex.append(String.format("%02x", b & 0xff));
        return hex.substring(0, 16);
    }

    /** A tweak's package as Tilepad would build it now: its source hash, and how to write its zip. */
    static final class Build {
        final String tweak, version, source; final SortedMap<String, File> files; final List<String> targets;
        Build(String tweak, String version, SortedMap<String, File> files, List<String> targets) throws Exception {
            this.tweak = tweak; this.version = version; this.files = files; this.targets = targets;
            this.source = LivePatchTweaks.source(files, targets);
        }
        void write(File zip) throws IOException {
            try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
                out.putNextEntry(new ZipEntry("NEMESIS.data"));
                out.write(descriptor(tweak, version, source, targets).getBytes("UTF-8"));
                out.closeEntry();
                out.putNextEntry(new ZipEntry(LEGACY_HOOK));
                out.write(legacyHook().getBytes("UTF-8"));
                out.closeEntry();
                for (Map.Entry<String, File> e : files.entrySet()) {
                    out.putNextEntry(new ZipEntry(e.getKey()));
                    out.write(Files.read(e.getValue()));
                    out.closeEntry();
                }
            }
        }

        private String legacyHook() throws IOException {
            Spec spec = spec(tweak);
            List<String> paths = spec.target != null ? Collections.singletonList(spec.target) : targets;
            StringBuilder script = new StringBuilder("#!/system/bin/sh\n")
                .append("[ -d /data/nemesis/backup/tilepad-tweaks/files ] || exit 0\n")
                .append("exec sh /data/nemesis/apps/tilepad/bin/tweaks.sh migrate-tweak");
            for (String path : paths) {
                if (spec.target == null && !LAYOUT.matcher(path).matches()) throw new IOException("Unexpected key layout: " + path);
                script.append(' ').append(path);
            }
            return script.append('\n').toString();
        }
    }

    /** One job in NEMESIS's queue (/data/nemesis/queue/<seq>.job), with the last line it printed when it failed. */
    static final class Job {
        final int seq; final String action, id, state, reason, name;
        Job(int seq, String action, String id, String state, String reason) { this(seq, action, id, state, reason, id); }
        Job(int seq, String action, String id, String state, String reason, String name) {
            this.seq = seq; this.action = action; this.id = id; this.state = state; this.reason = reason; this.name = name;
        }
        boolean waiting() { return state.equals("queued"); }
        boolean running() { return state.equals("running"); }
        boolean stopped() { return state.equals("failed") || state.equals("interrupted"); }
        // Tilepad can replace install/uninstall jobs only. Deleting a repair tells NEMESIS
        // to uninstall the damaged package. Leave restore and future job types alone too.
        boolean managedByNemesis() { return !action.equals("install") && !action.equals("uninstall"); }
        String status() {
            String task = "The " + action + " job for " + id;
            if (running()) return task + " is running in NEMESIS.";
            if (waiting()) return task + " is queued in NEMESIS.";
            return task + (state.equals("failed") ? " failed." : " was interrupted.")
                + (reason.isEmpty() ? "" : " " + reason) + " Check NEMESIS Manager.";
        }
        @Override public String toString() { return seq + " " + state + " " + action + " " + id; }
    }
    /**
     * A failed job's reason when NEMESIS's dex engine (porter.jar) couldn't even start: every tweak, and
     * every other package that patches an app, fails the same way until NEMESIS is reinstalled (#80).
     */
    static final String ENGINE_BROKEN = "NEMESIS's LivePatch engine isn't working on this head unit, so it can't build this "
        + "tweak's patch. Reinstall NEMESIS from its USB update package, then switch this tweak off and on again.";
    /** Whether the end of a package's LivePatch log shows the engine failing to load (NEMESIS logs/livepatch-<id>.log). */
    static boolean engineBroken(File log) {
        try (java.io.RandomAccessFile f = new java.io.RandomAccessFile(log, "r")) {
            long from = Math.max(0, f.length() - 8192);
            byte[] b = new byte[(int) (f.length() - from)];
            f.seek(from); f.readFully(b);
            String tail = new String(b, "UTF-8");
            return tail.contains("porter/Main") || tail.contains("porter.Main");
        } catch (IOException none) { return false; }
    }
    static List<Job> jobs(File queue) {
        List<Job> out = new ArrayList<>();
        File[] list = queue.listFiles();
        if (list == null) return out;
        Arrays.sort(list);
        for (File f : list) {
            String name = f.getName();
            if (!name.matches("\\d+\\.job")) continue;
            try {
                Properties p = Files.properties(f);
                int seq = Integer.parseInt(name.substring(0, name.length() - 4));
                String state = p.getProperty("state", "");
                String reason = state.equals("failed") || state.equals("interrupted") ? lastLine(new File(queue, name.replace(".job", ".out"))) : "";
                String id = p.getProperty("id", "");
                if (reason.contains("porting failed") && engineBroken(new File(queue.getParentFile(), "logs/livepatch-" + id + ".log")))
                    reason = ENGINE_BROKEN;
                out.add(new Job(seq, p.getProperty("action", ""), id, state, reason, p.getProperty("name", id)));
            } catch (Exception unreadable) { }
        }
        return out;
    }
    static String lastLine(File f) {
        try {
            String[] lines = new String(Files.read(f), "UTF-8").split("\n");
            for (int i = lines.length - 1; i >= 0; i--) if (!lines[i].trim().isEmpty()) return lines[i].trim();
        } catch (Exception ignored) { }
        return "";
    }

    /** The [nemesis] section of an installed package's NEMESIS.data, or null when it isn't installed. */
    static Map<String, String> installed(File apps, String id) {
        File meta = new File(apps, id + "/NEMESIS.data");
        if (!meta.isFile()) return null;
        Map<String, String> out = new HashMap<>();
        try {
            String section = "";
            for (String line : new String(Files.read(meta), "UTF-8").split("\n")) {
                String t = line.trim();
                if (t.startsWith("[") && t.contains("]")) { section = t.substring(1, t.indexOf(']')).trim(); continue; }
                int eq = t.indexOf('=');
                if (section.equals("nemesis") && eq > 0 && !t.startsWith("#") && !t.startsWith(";"))
                    out.put(t.substring(0, eq).trim(), t.substring(eq + 1).trim());
            }
        } catch (IOException e) { return out; }
        return out;
    }

    static Job managedJob(List<Job> queue, String id) {
        for (Job j : queue) if (j.id.equals(id) && j.managedByNemesis()) return j;
        return null;
    }

    private static boolean deferToNemesis(List<Job> queue, String id, boolean switched) throws IOException {
        Job recovery = managedJob(queue, id);
        if (recovery == null) return false;
        if (switched) throw new IOException(recovery.status() + " Finish that job before changing this tweak.");
        return true;
    }

    /** What to ask NEMESIS for one tweak: "delete <seq>", "uninstall", or "add". */
    static List<String> plan(String tweak, boolean want, boolean switched, String installedSource, String source, List<Job> queue) throws IOException {
        String id = packageId(tweak);
        if (deferToNemesis(queue, id, switched)) return Collections.emptyList();
        List<Job> mine = new ArrayList<>();
        for (Job j : queue) if (j.id.equals(id)) mine.add(j);
        List<String> steps = new ArrayList<>();
        for (Job j : mine) if (j.running()) {
            // NEMESIS is on it right now: act once that job is done (the next change or update does).
            if (switched) throw new IOException("NEMESIS is " + (j.action.equals("uninstall") ? "removing" : "installing")
                + " this tweak right now. Wait until it finishes, then switch it again.");
            return steps;
        }
        // What the queue leaves installed once the waiting jobs have run.
        boolean installed = installedSource != null, current = source.equals(installedSource), failed = false;
        for (Job j : mine) {
            if (j.waiting()) {
                installed = j.action.equals("install");
                current = installed;  // a waiting install is one Tilepad built
            } else if (j.state.equals("failed") && j.action.equals("install")) failed = true;
            // An interrupted install (a restart cut the queue short: NEMESIS marks every job a boot
            // left queued or running that way) isn't a refusal, so it's queued again below.
        }
        if (want) {
            if (installed && current) return steps;
            // NEMESIS refused it: leave its reason in place until the tweak is switched on again.
            if (failed && !switched) return steps;
            for (Job j : mine) if (j.stopped() || j.waiting()) steps.add("delete " + j.seq);
            if (installedSource != null && source.equals(installedSource)) return steps;  // dropping a waiting uninstall was enough
            steps.add("add");
        } else {
            for (Job j : mine) if (j.stopped() || (j.waiting() && j.action.equals("install"))) steps.add("delete " + j.seq);
            boolean uninstalling = false;
            for (Job j : mine) uninstalling |= j.waiting() && j.action.equals("uninstall");
            if (installedSource != null && !uninstalling) steps.add("uninstall");
        }
        return steps;
    }

    /** What a tweak's package is doing, for the line under it, or "" when nothing is in progress. */
    static String progress(String tweak, boolean want, List<Job> queue) {
        String id = packageId(tweak);
        Job recovery = managedJob(queue, id);
        if (recovery != null) return recovery.stopped() ? "" : recovery.status();
        for (Job j : queue) {
            if (!j.id.equals(id)) continue;
            if (j.running()) return j.action.equals("uninstall") ? "NEMESIS is removing this tweak's package now. The change takes effect after the restart NEMESIS asks for."
                : "NEMESIS is building this tweak's package for this car's software now. That takes a few minutes the first time, and the change takes effect after the restart NEMESIS asks for.";
            if (j.waiting()) return j.action.equals("uninstall") ? "This tweak's package is waiting in NEMESIS's queue to be removed."
                : "This tweak's package is waiting in NEMESIS's install queue. Building it for this car's software takes a few minutes the first time.";
        }
        return "";
    }
    /** NEMESIS's reason for refusing a tweak that is switched on, or "". */
    static String refusal(String tweak, boolean want, List<Job> queue) {
        String id = packageId(tweak), reason = "";
        Job recovery = managedJob(queue, id);
        if (recovery != null) return recovery.stopped() ? recovery.status() : "";
        if (!want) return "";
        for (Job j : queue) if (j.id.equals(id) && j.stopped() && j.action.equals("install"))
            reason = j.state.equals("interrupted") ? "NEMESIS's install of this tweak was interrupted by a restart. Tilepad queues it again when the head unit next starts."
                : j.reason.equals(ENGINE_BROKEN) ? ENGINE_BROKEN
                : "NEMESIS couldn't install this tweak" + (j.reason.isEmpty() ? "." : ": " + j.reason);
        return reason;
    }

    /** NEMESIS and the car, for apply(); the car's own implementation is Platform.PACKAGES. */
    public interface Car {
        String version() throws Exception;
        List<String> layouts() throws Exception;
        List<Job> jobs();
        Map<String, String> installed(String id);
        /** nemesis <args>, returning its output, failing with its message. */
        String nemesis(String... args) throws Exception;
        File work();
    }

    /** The package Tilepad would build for a tweak now, from its files in home/livepatch. */
    static Build build(Car car, File home, String tweak) throws Exception {
        List<String> targets = new ArrayList<>();
        if (tweak.equals("tracks")) {
            targets = car.layouts();
            if (targets.isEmpty()) throw new IOException("The car's steering-wheel key layout wasn't found. Capture and submit a log to help add compatibility.");
        }
        return new Build(tweak, car.version(), files(new File(home, "livepatch/" + tweak)), targets);
    }

    /**
     * Queues what makes each file tweak's package match next: installed (and built from this
     * Tilepad's files) when on, uninstalled when off. previous is the configuration before a change
     * (null to reconcile everything, as after an update), so a refusal is retried only when the
     * tweak is switched on again. Returns what it queued, one line each.
     */
    public static List<String> apply(Car car, File home, Config next, Config previous) throws Exception {
        return apply(car, home, next, previous, false);
    }

    static List<String> apply(Car car, File home, Config next, Config previous, boolean rollback) throws Exception {
        List<String> done = new ArrayList<>();
        for (Spec s : SPECS) {
            boolean want = next.enabled(s.tweak), switched = previous != null && next.changedFrom(previous, s.tweak);
            if (previous != null && !switched) continue;
            // A recovering package may have no usable files yet. Skip it before building and
            // check again in plan after the build. Rollback must be able to retire the journal
            // when a switch was refused without ever changing this package.
            List<Job> jobs = car.jobs();
            if (deferToNemesis(jobs, s.id(), switched && !rollback)) continue;
            Map<String, String> have = car.installed(s.id());
            Build build = want ? build(car, home, s.tweak) : null;
            String installedSource = have == null ? null : have.containsKey(SOURCE) ? have.get(SOURCE) : "";
            if (want) jobs = car.jobs();
            for (String step : plan(s.tweak, want, switched, installedSource, build == null ? "" : build.source, jobs)) {
                if (step.startsWith("delete ")) car.nemesis("queue", "delete", step.substring(7));
                else if (step.equals("uninstall")) {
                    try { car.nemesis("queue", "uninstall", s.id()); }
                    catch (CommandFailure e) {
                        // A descriptor can outlive the package's database entry (#88).
                        // Nothing was queued, so don't report this as a pending change.
                        if (e.code == 1 && e.output.equals("not installed: " + s.id())) continue;
                        throw e;
                    }
                } else {
                    // Moved into the queue, as from inside a NEMESIS job (postinstall) it must be.
                    File zip = new File(car.work(), s.id() + ".zip");
                    build.write(zip);
                    try { car.nemesis("queue", "add", "--move", zip.getPath()); }
                    finally { if (zip.isFile() && !zip.delete()) zip.deleteOnExit(); }
                }
                done.add(s.id() + ": " + step);
            }
        }
        return done;
    }
    /** Every target= of an installed package's NEMESIS.data, in any section. */
    static List<String> targets(File apps, String id) {
        List<String> out = new ArrayList<>();
        try {
            for (String line : new String(Files.read(new File(apps, id + "/NEMESIS.data")), "UTF-8").split("\n")) {
                String t = line.trim();
                if (t.startsWith("target=")) out.add(t.substring(7).trim());
            }
        } catch (IOException notInstalled) { }
        return out;
    }
    /** Whether a tweak is in effect this boot: its package installed and a LivePatch output shown at each of its targets (outputs: Platform.livePatchOutputs). */
    public static boolean inEffect(String tweak, Set<String> outputs) {
        String id = packageId(tweak);
        if (installed(APPS, id) == null) return false;
        List<String> targets = targets(APPS, id);
        return !targets.isEmpty() && outputs.containsAll(targets);
    }
    /** Every tweak package installed now, as ids. */
    public static List<String> installedPackages(Car car) {
        List<String> out = new ArrayList<>();
        for (Spec s : SPECS) if (car.installed(s.id()) != null) out.add(s.id());
        return out;
    }
    private LivePatchTweaks() { }
}
