package com.tilepad;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;

/** APK-contained ownership. There is no boot receiver and no automatic Start. */
public final class PreconditioningService extends Service {
    static final String START = "com.tilepad.PRECONDITION_START";
    static final String START_ANYWAY = "com.tilepad.PRECONDITION_START_ANYWAY";
    static final String STOP = "com.tilepad.PRECONDITION_STOP";
    private static final int NOTIFICATION = 1203;
    private final LocalBinder binder = new LocalBinder();
    private HandlerThread thread;
    private Handler worker;
    private PreconditioningController controller;
    private volatile VehiclePort vehicle;
    /** While Tilepad is on screen the battery is read every 10 s, on its own thread: a read can block. */
    private static final long BATTERY_POLL_MS = 10 * 1000L;
    private HandlerThread batteryThread;
    private Handler batteryReader;
    private volatile BatteryStatus battery = BatteryStatus.NONE;
    /** The last reading and the session's first, kept on the worker. */
    private Integer lastC, sessionStartC;
    private long lastAt, sessionStartAt;
    private SharedPreferences journal;
    private volatile PreconditioningSnapshot snapshot = PreconditioningSnapshot.checking();
    private boolean bound, foreground;
    final class LocalBinder extends Binder {
        PreconditioningSnapshot snapshot() { return snapshot; }
        BatteryStatus battery() { return battery; }
    }
    private final Runnable readBattery = new Runnable() {
        @Override public void run() {
            VehiclePort port = vehicle;
            final Integer celsius = port == null ? null : port.readMinimumBatteryTemperatureC();
            final long at = SystemClock.elapsedRealtime();
            worker.post(new Runnable() { @Override public void run() { onBattery(celsius, at); } });
            batteryReader.postDelayed(this, port == null ? 1000 : BATTERY_POLL_MS);
        }
    };
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            controller.refresh(SystemClock.elapsedRealtime()); publish();
            if (bound || snapshot.requested) worker.postDelayed(this, 1000);
            else stopSelf();
        }
    };
    @Override public void onCreate() {
        super.onCreate();
        journal = getSharedPreferences("tilepad_preconditioning", MODE_PRIVATE);
        // The driver's go-ahead from the tile's Configure, for firmware the check can't fully confirm.
        PreconditioningGate.setConsent(getSharedPreferences("tilepad", MODE_PRIVATE).getString("preconConsent", ""));
        thread = new HandlerThread("tilepad-vehicle"); thread.start();
        worker = new Handler(thread.getLooper());
        batteryThread = new HandlerThread("tilepad-battery"); batteryThread.start();
        batteryReader = new Handler(batteryThread.getLooper());
        worker.post(new Runnable() { @Override public void run() {
            vehicle = VehicleClientFactory.create();
            controller = new PreconditioningController(vehicle,
                new PreconditioningController.Journal() {
                    @Override public void requested(boolean value) {
                        if (!journal.edit().putBoolean("requested", value).commit())
                            throw new IllegalStateException("Could not record session ownership");
                    }
                });
            boolean pending = journal.getBoolean("requested", false);
            if (pending) promote("Recovering · cancel pending request");
            controller.recover(pending, SystemClock.elapsedRealtime());
            publish();
        } });
    }
    private final Runnable attach = new Runnable() { @Override public void run() {
        bound = true; worker.removeCallbacks(tick); tick.run();
        batteryReader.removeCallbacks(readBattery); batteryReader.post(readBattery);
    } };
    @Override public IBinder onBind(Intent intent) { worker.post(attach); return binder; }
    @Override public void onRebind(Intent intent) { worker.post(attach); }
    @Override public boolean onUnbind(Intent intent) {
        batteryReader.removeCallbacks(readBattery);
        worker.post(new Runnable() { @Override public void run() {
            bound = false;
            if (!snapshot.requested) { worker.removeCallbacks(tick); stopSelf(); }
        } });
        return true; // Android reuses the Binder while a requested session keeps this service alive.
    }
    @Override public int onStartCommand(final Intent intent, int flags, int startId) {
        worker.post(new Runnable() { @Override public void run() {
            if (intent == null) return;
            if (START.equals(intent.getAction())) {
                controller.refresh(SystemClock.elapsedRealtime());
                if (controller.snapshot(SystemClock.elapsedRealtime()).canStart
                    && controller.snapshot(SystemClock.elapsedRealtime()).state != PreconditioningSnapshot.State.WARM) {
                    promote("Checking battery temperature");
                    Integer minimum = vehicle.readMinimumBatteryTemperatureC();
                    // The optional bounded read may take time; recheck eligibility before Start.
                    controller.refresh(SystemClock.elapsedRealtime());
                    controller.start(SystemClock.elapsedRealtime(), minimum);
                    publish(); onBattery(minimum, SystemClock.elapsedRealtime());
                }
            }
            else if (START_ANYWAY.equals(intent.getAction())) {
                controller.refresh(SystemClock.elapsedRealtime());
                if (controller.snapshot(SystemClock.elapsedRealtime()).state == PreconditioningSnapshot.State.WARM) {
                    promote("Sending manual request");
                    controller.startAnyway(SystemClock.elapsedRealtime());
                }
            }
            else if (STOP.equals(intent.getAction())) controller.stop(SystemClock.elapsedRealtime());
            publish(); worker.removeCallbacks(tick);
            if (bound || snapshot.requested) worker.postDelayed(tick, 1000); else stopSelf();
        } });
        return START_NOT_STICKY;
    }
    /** A battery reading (null when the car didn't answer): the tile's temperature, and a session's start. */
    private void onBattery(Integer celsius, long at) {
        if (celsius != null) { lastC = celsius; lastAt = at; }
        // Progress counts from when the car starts heating (BatteryStatus.startC), not from Start.
        if (snapshot.requested && snapshot.indicator == 1 && sessionStartC == null && celsius != null) { sessionStartC = celsius; sessionStartAt = at; }
        publishBattery();
    }
    private void publishBattery() {
        if (!snapshot.requested) sessionStartC = null;
        VehiclePort port = vehicle;
        battery = new BatteryStatus(lastC, lastAt,
            port == null ? BatteryTemperature.EXPECTED_HEATING_THRESHOLD_C : port.warmThresholdC(), sessionStartC, sessionStartAt);
    }
    private void publish() {
        snapshot = controller.snapshot(SystemClock.elapsedRealtime());
        publishBattery();
        if (snapshot.requested) {
            promote(snapshot.title() + " · " + snapshot.elapsed());
        } else if (foreground) { stopForeground(true); foreground = false; }
    }
    private void promote(String message) {
            Intent open = new Intent(this, MainActivity.class);
            PendingIntent content = PendingIntent.getActivity(this, 1203, open, PendingIntent.FLAG_UPDATE_CURRENT);
            Intent stop = new Intent(this, PreconditioningService.class).setAction(STOP);
            PendingIntent cancel = PendingIntent.getService(this, 1204, stop, PendingIntent.FLAG_UPDATE_CURRENT);
            Notification notification = new Notification.Builder(this)
                .setSmallIcon(R.drawable.ic_notification).setContentTitle("Battery preconditioning")
                .setContentText(message).setOngoing(true)
                .setContentIntent(content).addAction(R.drawable.ic_notification, "Stop", cancel).build();
            startForeground(NOTIFICATION, notification); foreground = true;
    }
    @Override public void onDestroy() {
        if (worker != null) worker.removeCallbacksAndMessages(null);
        if (batteryReader != null) batteryReader.removeCallbacksAndMessages(null);
        if (batteryThread != null) batteryThread.quitSafely();
        // Retain the ownership journal after unexpected destruction. Recovery attempts
        // cancellation, never Start. Do not claim cancellation from onDestroy alone.
        if (thread != null) thread.quitSafely();
        super.onDestroy();
    }
}
