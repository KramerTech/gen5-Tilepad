package com.tilepad.tweakcore;

import android.content.*;
import android.database.ContentObserver;
import android.os.*;
import android.provider.Settings;
import java.io.*;
import java.nio.channels.FileLock;
import java.util.Properties;
import java.util.Set;

/** Runs inside the longstar service. One sleeping looper; no polling for DST or static tweaks. */
public final class TweaksRuntime {
    private Handler handler;
    private FileObserver observer;
    private Context context;
    // Retain the framework dispatchers for this process's registered receivers.
    private final java.util.List<Object> receiverDispatchers = new java.util.ArrayList<>();
    private int dstFailures;
    private Config lastDstConfig;
    private ClimateController climate;
    private ProjectionController projection;
    private ChargeAwayController chargeAway;
    private final Runnable configReload = new Runnable() { @Override public void run() {
        try {
            Config c = TweaksCommand.load();
            applyClimate(c);
            if (projection != null) projection.configure(c.enabled("projection"));
            if (chargeAway != null) chargeAway.configure(c);
            handler.removeCallbacks(navListen); handler.post(navListen);
            if (!c.dstChanged(lastDstConfig)) return;
        }
        catch (Exception e) { Platform.status("runtime", "Could not reload tweaks: " + e.getMessage()); return; }
        reload.run();
    } };
    private final Runnable dst = new Runnable() { @Override public void run() { syncDst(); } };
    private final Runnable startup = new Runnable() { @Override public void run() { afterStartup(); } };
    private final Runnable splitOff = new Runnable() { @Override public void run() { closeSplitScreen(); } };
    private final Runnable tweakPackages = new Runnable() { @Override public void run() { reconcileTweakPackages(); } };
    private int tweakPackageTries;
    private boolean bootSettled, consentApplied, handleHidden;
    private int splitTries, stockTries;
    private final Runnable stockHashes = new Runnable() { @Override public void run() { recordStockHashes(); } };
    /**
     * The Tilepad app saves the navigation's position for Charge-Away only while it's on
     * (VehicleLocationSource.listen). Once Android is up, and at every settings change.
     */
    private final Runnable navListen = new Runnable() { @Override public void run() {
        try {
            if ("1".equals(Platform.property("sys.boot_completed"))) { VehicleLocationSource.listen(TweaksCommand.load().enabled("chargeaway")); return; }
        } catch (Exception e) { System.err.println("tweaks: navigation position: " + e); }
        handler.postDelayed(this, 5000);
    } };
    // Hyundai's split screen (RightScreenHome): the panel the right-hand handle opens. Same interface on every supported image.
    private static final String SPLIT = "com.mobis.splitscreen.right.SplitScreenHome", SPLIT_INTERFACE = "com.hkmc.split.manager.ISplitScreenInterfaces";
    private static final int SPLIT_IS_READY = 0x28, SPLIT_REQUEST_ON = 0xa;
    private final Runnable reload = new Runnable() { @Override public void run() { handler.removeCallbacks(dst); dstFailures = 0; syncDst(); } };
    private TweaksRuntime() { }
    public static void start() {
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try { new TweaksRuntime().run(); }
                catch (Throwable e) { Platform.status("runtime", "Tweak listeners stopped: " + e); }
            }
        }, "tilepad-tweaks");
        t.setDaemon(true); t.start();
    }
    private void run() throws Exception {
        Looper.prepareMainLooper();
        handler = new Handler(Looper.myLooper());
        Object activityThread = Class.forName("android.app.ActivityThread").getMethod("systemMain").invoke(null);
        context = (Context) activityThread.getClass().getMethod("getSystemContext").invoke(activityThread);
        Platform.initialize();
        try { locked(new Action() { @Override public void run() throws Exception { TweaksCommand.recover(); } }); }
        catch (Exception e) { Platform.status("recovery", e.getMessage()); }
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_TIME_CHANGED); filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_DATE_CHANGED); filter.addAction(Intent.ACTION_SCREEN_ON);
        registerRootReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { handler.removeCallbacks(reload); handler.post(reload); }
        }, filter);
        // Also keep the stock settings checkbox in step after a manual edit.
        context.getContentResolver().registerContentObserver(Settings.System.getUriFor("summer_time"), false, new ContentObserver(handler) {
            @Override public void onChange(boolean selfChange) { handler.removeCallbacks(reload); handler.post(reload); }
        });
        observer = new FileObserver(Platform.STATE.getPath(), FileObserver.MOVED_TO | FileObserver.CLOSE_WRITE) {
            @Override public void onEvent(int event, String path) {
                if ("config.properties".equals(path)) { handler.removeCallbacks(configReload); handler.post(configReload); }
            }
        };
        observer.startWatching();
        Properties live = new Properties(); live.setProperty("boot", Platform.boot());
        live.setProperty("pid", Integer.toString(android.os.Process.myPid()));
        // File tweaks in effect are the ones whose LivePatch output NEMESIS mounted as this boot
        // began. A later restart of this service in the same boot keeps that first record, so the
        // app can say what still waits for a head-unit restart.
        Properties earlier = new Properties();
        try { earlier = Files.properties(new File(Platform.STATE, "runtime.properties")); } catch (Exception ignored) { }
        boolean sameBoot = Platform.boot().equals(earlier.getProperty("boot"));
        Set<String> outputs = Platform.livePatchOutputs();
        for (String id : Config.FILE_IDS) {
            String key = "applied." + id;
            live.setProperty(key, sameBoot && earlier.containsKey(key) ? earlier.getProperty(key) : Boolean.toString(LivePatchTweaks.inEffect(id, outputs)));
        }
        Files.store(new File(Platform.STATE, "runtime.properties"), live);
        recordStockHashes();
        Platform.status("runtime", "Listening in Tilepad's key-listener process; no separate tweaks service.");
        consentApplied = Boolean.parseBoolean(live.getProperty("applied.consent"));
        handleHidden = Boolean.parseBoolean(live.getProperty("applied.nav"));
        if (consentApplied || handleHidden) handler.post(startup);
        handler.post(tweakPackages);
        handler.post(navListen);
        if (handleHidden) {
            // Each driver keeps their own split-screen setting, so a driver change can bring the panel back.
            registerRootReceiver(new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) { splitTries = 0; handler.removeCallbacks(splitOff); handler.postDelayed(splitOff, 3000); }
            }, new IntentFilter("com.hkmc.intent.action.USER_LOGGED_IN"));
        }
        syncDst();
        beginHeaters();
        climate = new ClimateController(handler);
        Config config = TweaksCommand.load();
        applyClimate(config);
        projection = new ProjectionController(context, handler);
        chargeAway = new ChargeAwayController(context);
        projection.configure(config.enabled("projection")); chargeAway.configure(config);
        Looper.loop();
    }
    /**
     * Skip Startup Safety Brief's patch sends the brief's agreement (AGREE_USER_LICENSE) as SystemUI
     * starts, before the HKMC services that act on it have registered for it: they start later in
     * system_server's boot (HkmcSystemServer.systemReady). Without it the day/night theme schedule
     * stays off (ThemeScheduleService) and the driver's display settings aren't applied, so the
     * screen stays in day mode at night. Once startup has finished, send it again, once per boot,
     * as pressing Confirm would.
     */
    /**
     * Precondition runs in the app, which can't read the stock file under another package's LivePatch
     * output. The firmware's own hashes of the vehicle files, for this boot, in Tilepad's readable
     * status folder (OemVehicleClient reads them for a mounted file).
     */
    static final String[] VEHICLE_FILES = {"/system/framework/automotive.odex", "/system/framework/automotive-service.odex"};
    private void recordStockHashes() {
        try {
            Properties stock = new Properties();
            stock.setProperty("boot", Platform.boot());
            for (String path : VEHICLE_FILES) stock.setProperty(path, Platform.stockHash(path));
            Platform.publish("stock.properties", stock);
        } catch (Exception e) {
            System.err.println("tweaks: stock hashes: " + e);
            // Without this boot's record, Precondition and the heaters refuse a mounted vehicle file.
            if (++stockTries < 10) handler.postDelayed(stockHashes, 30000);
        }
    }
    private void afterStartup() {
        try {
            if (!"1".equals(Platform.property("sys.boot_completed"))) { handler.postDelayed(startup, 2000); return; }
        } catch (Exception e) { handler.postDelayed(startup, 2000); return; }
        // A margin past boot_completed for the HKMC services' own startup.
        if (!bootSettled) { bootSettled = true; handler.postDelayed(startup, 10000); return; }
        if (consentApplied) resendAgreement();
        if (handleHidden) closeSplitScreen();
    }
    /**
     * Once Android is up (the track swap reads the loaded key layout from the input service): queue
     * whatever tweak package the settings ask for and NEMESIS doesn't have, as postinstall does, in
     * case that failed or an update's queue was cut short. A refusal waits for the tweak to be
     * switched on again (LivePatchTweaks.plan), so this never retries one at every start.
     */
    private void reconcileTweakPackages() {
        try {
            if (!"1".equals(Platform.property("sys.boot_completed"))) { handler.postDelayed(tweakPackages, 5000); return; }
            locked(new Action() { @Override public void run() throws Exception {
                for (String line : LivePatchTweaks.apply(Platform.PACKAGES, new File(Platform.HOME), TweaksCommand.load(), null))
                    System.out.println("tweaks: queued " + line);
            } });
            // Outside the lock: it may wait for NEMESIS's queue.
            String wireless = WirelessFeatures.resume(Platform.PACKAGES, new File(Platform.HOME, WirelessFeatures.BUNDLED), WirelessFeatures.OLD_RECORD);
            if (wireless != null) System.out.println("tweaks: Tilepad 1.3's Wi-Fi client: " + wireless);
        } catch (Exception e) {
            if (++tweakPackageTries < 6) { handler.postDelayed(tweakPackages, 10000); return; }
            Platform.status("runtime", "Couldn't queue the tweak packages: " + e.getMessage());
        }
    }
    private void resendAgreement() {
        try {
            // Set by the patched agreement path: the brief really was skipped this boot.
            if (!"true".equals(Platform.property("sys.boot.confirm_screen"))) return;
            File sent = new File(Platform.STATE, "agreement-boot");
            String boot = Platform.boot();
            if (sent.isFile() && boot.equals(new String(Files.read(sent), "UTF-8").trim())) return;
            Platform.exec("am", "broadcast", "-a", "com.hkmc.intent.action.AGREE_USER_LICENSE");
            Files.write(sent, boot.getBytes("UTF-8"));
        } catch (Exception e) { Platform.status("consent", "Could not repeat the startup agreement: " + e.getMessage()); }
    }
    /**
     * Hide Right-Hand Nav Handle hides the handle, which is also the only control that closes
     * Hyundai's split screen: the panel it opens stays on over every app, across restarts (#13).
     * So while the handle is hidden, turn the split screen off the way tapping the handle does
     * (requestSplitScreenOn(isOn false, isUser true, useAni false)), after startup and when a
     * driver logs in. Turning it off when it's already off changes nothing.
     */
    private void closeSplitScreen() {
        try {
            Platform.requireFeature("split");
            if (Platform.integer(SPLIT, SPLIT_INTERFACE, SPLIT_IS_READY) == 0) throw new IOException("the split screen isn't ready");
            Platform.integer(SPLIT, SPLIT_INTERFACE, SPLIT_REQUEST_ON, 0, 1, 0);
        } catch (Exception e) {
            if (++splitTries < 15) { handler.postDelayed(splitOff, 2000); return; }
            Platform.status("split", "Could not turn off the split screen: " + e.getMessage());
        }
    }
    private void registerRootReceiver(BroadcastReceiver receiver, IntentFilter filter) throws Exception {
        // app_process is not attached to ActivityManager as an ordinary app.
        // Context.registerReceiver supplies its unattached ApplicationThread and
        // AMS rejects it. A root/system caller registers with a null caller thread.
        // Keep Android's own dispatcher so ordered broadcasts are finished normally.
        Class<?> dispatcher = Class.forName("android.app.LoadedApk$ReceiverDispatcher");
        java.lang.reflect.Constructor<?> constructor = dispatcher.getDeclaredConstructor(
            BroadcastReceiver.class, Context.class, Handler.class, android.app.Instrumentation.class, boolean.class);
        constructor.setAccessible(true);
        Object receiverDispatcher = constructor.newInstance(receiver, context, handler, null, true);
        receiverDispatchers.add(receiverDispatcher);
        java.lang.reflect.Method getReceiver = dispatcher.getDeclaredMethod("getIIntentReceiver");
        getReceiver.setAccessible(true);
        Object binderReceiver = getReceiver.invoke(receiverDispatcher);
        Object manager = Class.forName("android.app.ActivityManagerNative").getMethod("getDefault").invoke(null);
        Class.forName("android.app.IActivityManager").getMethod("registerReceiver",
            Class.forName("android.app.IApplicationThread"), String.class,
            Class.forName("android.content.IIntentReceiver"), IntentFilter.class, String.class, int.class)
            .invoke(manager, null, null, binderReceiver, filter, null, 0);
    }
    private void syncDst() {
        try {
            locked(new Action() {
                @Override public void run() throws Exception {
                    Config c = TweaksCommand.load();
                    lastDstConfig = c;
                    if (!c.enabled("dst")) return;
                    long now = System.currentTimeMillis();
                    long next = DstController.update(c, now);
                    dstFailures = 0;
                    if (next != Long.MAX_VALUE) handler.postDelayed(dst, Math.max(1000, next - now));
                }
            });
        } catch (Exception e) {
            Platform.status("dst", "Automatic DST could not run: " + e.getMessage());
            // Bounded startup recovery, then wait for a real clock/config event.
            if (++dstFailures <= 6) handler.postDelayed(dst, 10000);
        }
    }
    private void applyClimate(Config c) {
        boolean[] run = new boolean[2];
        String[] ids = {"sync", "driveronly"};
        for (int i = 0; i < ids.length; i++) {
            if (!c.enabled(ids[i])) continue;
            try { Platform.requireTweak(ids[i], c); run[i] = true; }
            catch (Exception e) { Platform.status(ids[i], e.getMessage()); }
        }
        climate.configure(run[0], run[1]);
    }
    /**
     * "<boot id> on|off": the ignition as last handled. Heaters run once per car start (ignition
     * off to on), not per head-unit boot: turning the car off and on often leaves the head unit
     * running. The head unit can also start with the car still off, before the climate system
     * reports the outdoor temperature.
     */
    private static final String DRIVE_FILE = "heaters.drive";
    private static final long IGNITION_MS = 2000;
    private Boolean heaterIgnition;
    /** Bumped when the car turns off, so a wait for the temperature from that drive stops. */
    private int heaterDrive;
    private boolean heaterWaiting;
    private final Runnable ignitionWatch = new Runnable() { @Override public void run() { watchIgnition(); } };
    private void beginHeaters() { handler.post(ignitionWatch); }
    private void watchIgnition() {
        try {
            final boolean on = Platform.ignitionOn();
            if (!Boolean.valueOf(on).equals(heaterIgnition)) {
                locked(new Action() { @Override public void run() throws Exception { onIgnition(on); } });
                heaterIgnition = on;
            }
        } catch (Exception ignored) { } // The body control service is still starting: read it again shortly.
        handler.postDelayed(ignitionWatch, IGNITION_MS);
    }
    private void onIgnition(boolean on) throws Exception {
        File driveFile = new File(Platform.STATE, DRIVE_FILE); String boot = Platform.boot();
        String handled = driveFile.isFile() ? new String(Files.read(driveFile), "UTF-8").trim() : "";
        if (!on) {
            heaterDrive++;
            if (heaterWaiting) { heaterWaiting = false; Platform.status("heaters", "Nothing was heated because the car was turned off before a valid outdoor temperature arrived."); }
            if (ventilationWaiting) { ventilationWaiting = false; Platform.status("ventilation", "Nothing was ventilated because the car was turned off before a valid outdoor temperature arrived."); }
            Files.write(driveFile, (boot + " off").getBytes("UTF-8"));
            return;
        }
        // Still the drive this service already handled, after a restart of the service.
        if (handled.equals(boot + " on")) { resumePassenger(); resumeVentilatedPassenger(); return; }
        // Mark even when off: enabling later applies from the NEXT car start,
        // and a service restart must never reapply heat over manual controls.
        Files.write(driveFile, (boot + " on").getBytes("UTF-8"));
        new File(Platform.STATE, PASSENGER_FILE).delete();
        // The last drive's passenger wait: without this, the same waiting text is never shown again.
        passengerStatus = null; passengerIgnitionSeen = false;
        heatedSeats.clear(); Platform.started("heaters", null, null); Platform.started("ventilation", null, null);
        if (TweaksCommand.load().enabled("heaters")) {
            Platform.status("heaters", "The car was turned on. Waiting up to two minutes for a valid outdoor temperature.");
            heaterWaiting = true;
            heaterAttempt(heaterDrive, SystemClock.elapsedRealtime() + 120000L);
        }
        beginVentilation();
    }
    private void heaterAttempt(final int drive, final long deadline) {
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (drive != heaterDrive) return;
                try {
                    locked(new Action() {
                        @Override public void run() throws Exception {
                            if (drive != heaterDrive) return;
                            Config c = TweaksCommand.load();
                            heaterWaiting = false;
                            if (!c.enabled("heaters")) { Platform.status("heaters", "Canceled before applying heat."); return; }
                            Platform.requireTweak("heaters", c);
                            String dump;
                            try { dump = Platform.exec("dumpsys", "com.hkmc.micom.datc"); }
                            catch (Exception e) {
                                if (SystemClock.elapsedRealtime() < deadline) { heaterWaiting = true; heaterAttempt(drive, deadline); }
                                else Platform.status("heaters", "Skipped this drive: the climate service didn't become available within two minutes of the car being turned on.");
                                return;
                            }
                            Double temperature = HeaterPolicy.outsideC(dump);
                            if (temperature == null) {
                                if (SystemClock.elapsedRealtime() < deadline) { heaterWaiting = true; heaterAttempt(drive, deadline); }
                                else Platform.status("heaters", "Skipped this drive: no valid outdoor temperature arrived within two minutes of the car being turned on. The climate system last reported " + HeaterPolicy.reported(dump) + ".");
                                return;
                            }
                            // Each heater on its own threshold; each seat at the strongest level switched on that this temperature meets.
                            int tenths = (int) Math.round(temperature * 10);
                            StringBuilder outcome = new StringBuilder();
                            int driver = HeaterPolicy.level(c, "driver", temperature);
                            if (driver > 0 && fitted(outcome, "Driver seat", "driver")
                                && heat(outcome, "Driver seat (" + VentilationPolicy.levelName(driver) + ")", "com.hkmc.micom.usm", "com.hkmc.usm.IUSMService", Platform.vehicle().usm.driverHeat, HeaterPolicy.seatRequest(driver))) {
                                heatedSeats.add("driver"); Platform.started("heaters", "driver", driver + " " + tenths + " " + c.number("driver" + driver + "At"));
                            }
                            if (HeaterPolicy.wheel(c, temperature) && fitted(outcome, "Steering wheel", "wheel"))
                                beginWheel(outcome, drive, tenths + " " + c.number("wheelAt"));
                            heaterOutcome = outcome.toString();
                            // The passenger seat heats only for a buckled front passenger, now or later in this drive, when
                            // the car start is cold enough for one of its levels. Which one is decided when they buckle
                            // up, by the temperature read again then.
                            if (HeaterPolicy.level(c, "passenger", temperature) > 0 && fitted(outcome, "Passenger seat", "passenger")) {
                                Files.write(new File(Platform.STATE, PASSENGER_FILE), (Platform.boot() + " " + tenths + " " + heaterOutcome).getBytes("UTF-8"));
                                // For Tweaks' "No Passenger": the level this reading meets, until someone buckles up.
                                int waits = HeaterPolicy.level(c, "passenger", temperature);
                                Platform.started("heaters", "passengerWaiting", waits + " " + tenths + " " + c.number("passenger" + waits + "At"));
                                handler.removeCallbacks(passengerWatch); handler.post(passengerWatch);
                            } else if (outcome.length() > 0) Platform.status("heaters", outcome.toString().trim());
                            else if (!c.checked("wheel") && !HeaterPolicy.any(c, "driver") && !HeaterPolicy.any(c, "passenger")) Platform.status("heaters", "Skipped: no heaters selected.");
                            else Platform.status("heaters", "Skipped this drive: the outdoor temperature is above every threshold switched on.");
                        }
                    });
                } catch (Exception e) { Platform.status("heaters", "Skipped this drive: " + e.getMessage()); }
            }
        }, 3000);
    }
    /**
     * The steering wheel, read back and resent until the car reports it on (HeaterPolicy.wheelStep).
     * Its sentence in the heaters' status starts as WHEEL_TURNING_ON and is replaced once that's settled.
     */
    private static final String WHEEL_TURNING_ON = "Steering wheel: turning on. ";
    private String wheelSentence, wheelStarted, wheelError;
    private int wheelDrive, wheelTries;
    private long wheelFirst, wheelLast;
    private boolean wheelSent, wheelWatching;
    private final Runnable wheelWatch = new Runnable() { @Override public void run() { checkWheel(); } };
    private void beginWheel(StringBuilder outcome, int drive, String started) {
        wheelDrive = drive; wheelStarted = started; wheelTries = 0; wheelSent = false; wheelError = null;
        wheelFirst = SystemClock.elapsedRealtime();
        sendWheel();
        wheelSentence = WHEEL_TURNING_ON; wheelWatching = true; outcome.append(wheelSentence);
        handler.removeCallbacks(wheelWatch); handler.postDelayed(wheelWatch, HeaterPolicy.WHEEL_CHECK_MS);
    }
    private void sendWheel() {
        wheelTries++; wheelLast = SystemClock.elapsedRealtime();
        try { Platform.command("com.hkmc.vr", "com.hkmc.vr.IVRService", 16, SeatClimate.WHEEL_ON); wheelSent = true; }
        catch (Exception e) { wheelError = e.getMessage(); } // The service is still starting: the next read decides.
    }
    private void checkWheel() {
        try {
            locked(new Action() {
                @Override public void run() throws Exception {
                    if (!wheelWatching) return;
                    if (wheelDrive != heaterDrive) { wheelSays("Steering wheel: the car was turned off before it reported the wheel on. "); return; }
                    long now = SystemClock.elapsedRealtime();
                    switch (HeaterPolicy.wheelStep(wheelOn(), now - wheelFirst, now - wheelLast)) {
                        case ON:
                            Platform.started("heaters", "wheel", wheelStarted);
                            wheelSays(wheelTries == 1 ? "Steering wheel: on. " : "Steering wheel: on, after " + wheelTries + " requests. ");
                            return;
                        case STILL_OFF:
                            wheelSays("Steering wheel: didn't turn on. The car still reported it off two minutes after the first of " + wheelTries + " requests. ");
                            return;
                        case UNREAD:
                            if (wheelSent) {
                                Platform.started("heaters", "wheel", wheelStarted);
                                wheelSays("Steering wheel: request sent, but the car didn't report whether the wheel turned on. ");
                            } else wheelSays("Steering wheel: failed: " + wheelError + ". ");
                            return;
                        case RESEND: sendWheel(); break;
                        case WAIT: break;
                    }
                    handler.postDelayed(wheelWatch, HeaterPolicy.WHEEL_CHECK_MS);
                }
            });
        } catch (Exception e) { handler.postDelayed(wheelWatch, HeaterPolicy.WHEEL_CHECK_MS); }
    }
    /** Whether the wheel heats, from the same signals as the launcher's tile; null when unreadable. */
    private static Boolean wheelOn() {
        try {
            Firmware.Usm u = Platform.vehicle().usm;
            String service = "com.hkmc.micom.usm", descriptor = "com.hkmc.usm.IUSMService";
            return SeatClimate.wheelOn(Platform.integer(service, descriptor, u.wheelInf),
                Platform.integer(service, descriptor, u.wheelStep1), Platform.integer(service, descriptor, u.wheelStep2));
        } catch (Exception e) { return null; }
    }
    /**
     * Ends the watch with the wheel's last sentence, replacing the old one wherever the heaters' status
     * carries it: the outcome, a passenger's wait, the status shown (trimmed when the wheel came last).
     */
    private void wheelSays(String sentence) throws IOException {
        wheelWatching = false;
        String old = wheelSentence.trim(); sentence = sentence.trim(); wheelSentence = sentence + " ";
        heaterOutcome = heaterOutcome.replace(old, sentence);
        File pending = new File(Platform.STATE, PASSENGER_FILE);
        if (pending.isFile()) {
            String saved = new String(Files.read(pending), "UTF-8");
            Files.write(pending, saved.replace(old, sentence).getBytes("UTF-8"));
        }
        File status = new File(Platform.STATE, "status-heaters");
        String shown = status.isFile() ? new String(Files.read(status), "UTF-8") : "";
        if (shown.contains(old)) Platform.status("heaters", shown.replace(old, sentence).trim());
    }
    /** Present while the passenger seat waits for a buckled passenger: "<boot id> <temperature at the car start, tenths °C> <driver/wheel outcome>". */
    private static final String PASSENGER_FILE = "heaters-passenger";
    private String heaterOutcome = "";
    /** The car start's reading (tenths °C), for a buckle when the temperature can't be read again. */
    private int heaterStartTenths;
    /** The seats heated this drive: a seat is never also ventilated. */
    private final java.util.Set<String> heatedSeats = new java.util.HashSet<>();
    /** The car has been on during the wait, so ignition off now means the drive ended (ACC at boot reads off too). */
    private boolean passengerIgnitionSeen;
    private String passengerStatus;
    private final Runnable passengerWatch = new Runnable() { @Override public void run() { watchPassenger(); } };
    /** A wait left by this boot, after a restart of this service. */
    private void resumePassenger() {
        try {
            String[] saved = new String(Files.read(new File(Platform.STATE, PASSENGER_FILE)), "UTF-8").split(" ", 3);
            if (!saved[0].equals(Platform.boot())) { new File(Platform.STATE, PASSENGER_FILE).delete(); return; }
            heaterStartTenths = Integer.parseInt(saved[1]);
            heaterOutcome = saved.length > 2 ? saved[2] : "";
            handler.removeCallbacks(passengerWatch); handler.post(passengerWatch);
        } catch (Exception ignored) { }
    }
    private void watchPassenger() {
        try {
            locked(new Action() {
                @Override public void run() throws Exception {
                    File pending = new File(Platform.STATE, PASSENGER_FILE);
                    if (!pending.isFile()) return;
                    Config c = TweaksCommand.load();
                    String stop = null;
                    if (!c.enabled("heaters") || !HeaterPolicy.any(c, "passenger")) stop = "Passenger seat: not heated (turned off in Tweaks).";
                    else if (Platform.ignitionOn()) {
                        passengerIgnitionSeen = true;
                        if (ClimateController.passengerBuckled()) {
                            // The temperature now decides the level, not the car start's.
                            Platform.started("heaters", "passengerWaiting", "buckled");
                            int tenths = buckledTenths(heaterStartTenths);
                            int level = HeaterPolicy.level(c, "passenger", tenths / 10.0);
                            StringBuilder outcome = new StringBuilder(heaterOutcome);
                            if (level == 0) outcome.append("Passenger seat: not heated (when the front passenger buckled up, it was warmer than every threshold switched on).");
                            else if (heat(outcome, "Passenger seat (" + VentilationPolicy.levelName(level) + ", front passenger buckled up)", "com.hkmc.micom.usm", "com.hkmc.usm.IUSMService", Platform.vehicle().usm.passengerHeat, HeaterPolicy.seatRequest(level))) {
                                heatedSeats.add("passenger"); Platform.started("heaters", "passenger", level + " " + tenths + " " + c.number("passenger" + level + "At"));
                            }
                            Platform.status("heaters", outcome.toString().trim());
                            pending.delete(); return;
                        }
                    } else if (passengerIgnitionSeen) stop = "Passenger seat: not heated (no one buckled up before the car was turned off).";
                    if (stop != null) { Platform.status("heaters", (heaterOutcome + stop).trim()); pending.delete(); return; }
                    String waiting = (heaterOutcome + "Passenger seat: waiting for the front passenger to buckle up.").trim();
                    if (!waiting.equals(passengerStatus)) { passengerStatus = waiting; Platform.status("heaters", waiting); }
                    handler.postDelayed(passengerWatch, 1000);
                }
            });
        } catch (Exception e) {
            // The belt or ignition couldn't be read yet (services starting): keep watching.
            handler.postDelayed(passengerWatch, 5000);
        }
    }
    /** Whether the car reports this heater at all; trims differ (no heated wheel on some). */
    private static boolean fitted(StringBuilder out, String label, String key) {
        Boolean fitted = fitted(key);
        if (fitted == null) out.append(label).append(": skipped (the car didn't say whether it has one). ");
        else if (!fitted) out.append(label).append(": skipped (this car doesn't have one). ");
        return Boolean.TRUE.equals(fitted);
    }
    /** The car's equipment signal for driver, passenger or wheel: true/false, or null if unreadable. */
    static Boolean fitted(String key) {
        try { return Platform.integer("com.hkmc.micom.usm", "com.hkmc.usm.IUSMService", HeaterPolicy.fittedTransaction(Platform.vehicle().usm, key)) != 0; }
        catch (Exception e) { return null; }
    }
    /** Sends one request; true when the car accepted it. */
    private static boolean heat(StringBuilder out, String label, String service, String descriptor, int code, int value) {
        try { Platform.command(service, descriptor, code, value); out.append(label).append(": request accepted. "); return true; }
        catch (Exception e) { out.append(label).append(": failed (may have partially applied): ").append(e.getMessage()).append(". "); return false; }
    }
    /** The outdoor temperature as the passenger buckles up (tenths °C), or the car start's when it can't be read now. */
    private static int buckledTenths(int start) {
        try {
            Double now = HeaterPolicy.outsideC(Platform.exec("dumpsys", "com.hkmc.micom.datc"));
            if (now != null) return (int) Math.round(now * 10);
        } catch (Exception ignored) { }
        return start;
    }
    /**
     * Automatic Ventilation runs beside Automatic Heaters on the same car start (DRIVE_FILE,
     * heaterDrive), with its own settings, passenger wait and status. A seat is never both heated and
     * ventilated: this waits for the heaters' decisions, and leaves a seat alone that they heated or that
     * one of its heat levels claims at this temperature.
     */
    private boolean ventilationWaiting;
    private void beginVentilation() throws Exception {
        new File(Platform.STATE, VENTILATED_PASSENGER_FILE).delete();
        ventilatedPassengerStatus = null; ventilatedPassengerIgnitionSeen = false;
        if (TweaksCommand.load().enabled("ventilation")) {
            Platform.status("ventilation", "The car was turned on. Waiting up to two minutes for a valid outdoor temperature.");
            ventilationWaiting = true;
            ventilationAttempt(heaterDrive, SystemClock.elapsedRealtime() + 120000L);
        }
    }
    private void ventilationAttempt(final int drive, final long deadline) {
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (drive != heaterDrive) return;
                // The heaters are still waiting for their temperature: they decide first.
                if (heaterWaiting) { ventilationAttempt(drive, deadline); return; }
                try {
                    locked(new Action() {
                        @Override public void run() throws Exception {
                            if (drive != heaterDrive) return;
                            Config c = TweaksCommand.load();
                            ventilationWaiting = false;
                            if (!c.enabled("ventilation")) { Platform.status("ventilation", "Canceled before ventilating."); return; }
                            Platform.requireTweak("ventilation", c);
                            String dump = null; Double temperature = null;
                            try { dump = Platform.exec("dumpsys", "com.hkmc.micom.datc"); temperature = HeaterPolicy.outsideC(dump); }
                            catch (Exception unavailable) { }
                            if (temperature == null) {
                                if (SystemClock.elapsedRealtime() < deadline) { ventilationWaiting = true; ventilationAttempt(drive, deadline); }
                                else Platform.status("ventilation", dump == null
                                    ? "Skipped this drive: the climate service didn't become available within two minutes of the car being turned on."
                                    : "Skipped this drive: no valid outdoor temperature arrived within two minutes of the car being turned on. The climate system last reported " + HeaterPolicy.reported(dump) + ".");
                                return;
                            }
                            int tenths = (int) Math.round(temperature * 10);
                            StringBuilder outcome = new StringBuilder();
                            boolean heated = heatedSeats.contains("driver") || VentilationPolicy.heatingWins(c, "driver", temperature);
                            int driver = heated ? 0 : VentilationPolicy.level(c, "driver", temperature);
                            if (driver > 0 && ventilated(outcome, "Driver seat", "driver")
                                && heat(outcome, "Driver seat (" + VentilationPolicy.levelName(driver) + ")", "com.hkmc.micom.usm", "com.hkmc.usm.IUSMService", Platform.vehicle().usm.driverHeat, VentilationPolicy.seatRequest(driver)))
                                Platform.started("ventilation", "driver", driver + " " + tenths + " " + c.number("ventDriver" + driver + "At"));
                            ventilationOutcome = outcome.toString();
                            // As with the heaters, the passenger seat waits for a buckled front passenger, and the
                            // temperature is read again then.
                            boolean passengerHeated = heatedSeats.contains("passenger") || VentilationPolicy.heatingWins(c, "passenger", temperature);
                            if (!passengerHeated && VentilationPolicy.level(c, "passenger", temperature) > 0 && ventilated(outcome, "Passenger seat", "passenger")) {
                                ventilationStartTenths = tenths;
                                Files.write(new File(Platform.STATE, VENTILATED_PASSENGER_FILE), (Platform.boot() + " " + tenths + " " + ventilationOutcome).getBytes("UTF-8"));
                                int waits = VentilationPolicy.level(c, "passenger", temperature);
                                Platform.started("ventilation", "passengerWaiting", waits + " " + tenths + " " + c.number("ventPassenger" + waits + "At"));
                                handler.removeCallbacks(ventilatedPassengerWatch); handler.post(ventilatedPassengerWatch);
                            } else if (outcome.length() > 0) Platform.status("ventilation", outcome.toString().trim());
                            else if (!VentilationPolicy.any(c, "driver") && !VentilationPolicy.any(c, "passenger")) Platform.status("ventilation", "Skipped: no seats selected.");
                            else if (heated || (VentilationPolicy.any(c, "passenger") && passengerHeated)) Platform.status("ventilation", "Skipped this drive: it's cold enough for Automatic Heaters, and a seat is never both heated and ventilated.");
                            else Platform.status("ventilation", "Skipped this drive: the outdoor temperature is below every threshold switched on.");
                        }
                    });
                } catch (Exception e) { Platform.status("ventilation", "Skipped this drive: " + e.getMessage()); }
            }
        }, 3000);
    }
    /** Present while the passenger seat waits for a buckled passenger: "<boot id> <temperature at the car start, tenths °C> <driver outcome>". */
    private static final String VENTILATED_PASSENGER_FILE = "ventilation-passenger";
    private String ventilationOutcome = "";
    private int ventilationStartTenths;
    private boolean ventilatedPassengerIgnitionSeen;
    private String ventilatedPassengerStatus;
    private final Runnable ventilatedPassengerWatch = new Runnable() { @Override public void run() { watchVentilatedPassenger(); } };
    /** A wait left by this boot, after a restart of this service. */
    private void resumeVentilatedPassenger() {
        try {
            String[] saved = new String(Files.read(new File(Platform.STATE, VENTILATED_PASSENGER_FILE)), "UTF-8").split(" ", 3);
            if (!saved[0].equals(Platform.boot())) { new File(Platform.STATE, VENTILATED_PASSENGER_FILE).delete(); return; }
            ventilationStartTenths = Integer.parseInt(saved[1]);
            ventilationOutcome = saved.length > 2 ? saved[2] : "";
            handler.removeCallbacks(ventilatedPassengerWatch); handler.post(ventilatedPassengerWatch);
        } catch (Exception ignored) { }
    }
    private void watchVentilatedPassenger() {
        try {
            locked(new Action() {
                @Override public void run() throws Exception {
                    File pending = new File(Platform.STATE, VENTILATED_PASSENGER_FILE);
                    if (!pending.isFile()) return;
                    Config c = TweaksCommand.load();
                    String stop = null;
                    if (!c.enabled("ventilation") || !VentilationPolicy.any(c, "passenger")) stop = "Passenger seat: not ventilated (turned off in Tweaks).";
                    else if (Platform.ignitionOn()) {
                        ventilatedPassengerIgnitionSeen = true;
                        if (ClimateController.passengerBuckled()) {
                            Platform.started("ventilation", "passengerWaiting", "buckled");
                            int tenths = buckledTenths(ventilationStartTenths);
                            int level = heatedSeats.contains("passenger") ? 0 : VentilationPolicy.level(c, "passenger", tenths / 10.0);
                            StringBuilder outcome = new StringBuilder(ventilationOutcome);
                            if (level == 0) outcome.append("Passenger seat: not ventilated (when the front passenger buckled up, it was cooler than every threshold switched on, or the seat was being heated).");
                            else if (heat(outcome, "Passenger seat (" + VentilationPolicy.levelName(level) + ", front passenger buckled up)", "com.hkmc.micom.usm", "com.hkmc.usm.IUSMService", Platform.vehicle().usm.passengerHeat, VentilationPolicy.seatRequest(level)))
                                Platform.started("ventilation", "passenger", level + " " + tenths + " " + c.number("ventPassenger" + level + "At"));
                            Platform.status("ventilation", outcome.toString().trim());
                            pending.delete(); return;
                        }
                    } else if (ventilatedPassengerIgnitionSeen) stop = "Passenger seat: not ventilated (no one buckled up before the car was turned off).";
                    if (stop != null) { Platform.status("ventilation", (ventilationOutcome + stop).trim()); pending.delete(); return; }
                    String waiting = (ventilationOutcome + "Passenger seat: waiting for the front passenger to buckle up.").trim();
                    if (!waiting.equals(ventilatedPassengerStatus)) { ventilatedPassengerStatus = waiting; Platform.status("ventilation", waiting); }
                    handler.postDelayed(ventilatedPassengerWatch, 1000);
                }
            });
        } catch (Exception e) {
            // The belt or ignition couldn't be read yet (services starting): keep watching.
            handler.postDelayed(ventilatedPassengerWatch, 5000);
        }
    }
    /** Whether the car reports this seat as ventilated; trims differ, and the two front seats can too. */
    private static boolean ventilated(StringBuilder out, String label, String key) {
        Boolean ventilated = ventilated(key);
        if (ventilated == null) out.append(label).append(": skipped (the car didn't say whether it's ventilated). ");
        else if (!ventilated) out.append(label).append(": skipped (it isn't ventilated on this car). ");
        return Boolean.TRUE.equals(ventilated);
    }
    /** The car's equipment signal for the driver or passenger seat: ventilated or not, or null if unreadable. */
    static Boolean ventilated(String key) {
        try { return VentilationPolicy.ventilated(Platform.integer("com.hkmc.micom.usm", "com.hkmc.usm.IUSMService", HeaterPolicy.fittedTransaction(Platform.vehicle().usm, key))); }
        catch (Exception e) { return null; }
    }
    private interface Action { void run() throws Exception; }
    private static void locked(Action action) throws Exception {
        try (RandomAccessFile file = new RandomAccessFile(new File(Platform.STATE, "lock"), "rw"); FileLock ignored = file.getChannel().lock()) { action.run(); }
    }
}
