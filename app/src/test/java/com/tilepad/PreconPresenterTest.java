package com.tilepad;

import org.junit.Test;
import static org.junit.Assert.*;

public class PreconPresenterTest {
    private static PreconditioningSnapshot snap(PreconditioningSnapshot.State state, boolean requested,
                                                boolean canStart, boolean canStop, int indicator) {
        return new PreconditioningSnapshot(state, requested, canStart, canStop, indicator, -1, 65000, "detail");
    }

    @Test public void tapStartsWhenStartableAndStopsOnlyWhenActive() {
        assertEquals(PreconPresenter.Tap.START, PreconPresenter.tap(snap(PreconditioningSnapshot.State.IDLE, false, true, false, 0)));
        assertEquals(PreconPresenter.Tap.STOP, PreconPresenter.tap(snap(PreconditioningSnapshot.State.ACTIVE, true, false, true, 1)));
        // Waiting: a tap shows the popup (with Cancel) instead of cancelling.
        assertEquals(PreconPresenter.Tap.STATUS, PreconPresenter.tap(snap(PreconditioningSnapshot.State.WAITING, true, false, true, 0)));
        assertEquals(PreconPresenter.Tap.STATUS, PreconPresenter.tap(snap(PreconditioningSnapshot.State.UNAVAILABLE, false, false, false, 0)));
        assertEquals(PreconPresenter.Tap.STATUS, PreconPresenter.tap(snap(PreconditioningSnapshot.State.ERROR, true, false, true, 0)));
    }

    @Test public void onlyTheCarsIndicatorReadsAsActive() {
        PreconditioningSnapshot waiting = snap(PreconditioningSnapshot.State.WAITING, true, false, true, 0);
        assertEquals("Waiting", PreconPresenter.headline(waiting));
        assertTrue(PreconPresenter.busy(waiting));
        assertEquals("Elapsed 1:05", PreconPresenter.detail(waiting));
        assertEquals("Tap for info", PreconPresenter.hint(waiting));
        assertEquals("Active", PreconPresenter.headline(snap(PreconditioningSnapshot.State.ACTIVE, true, false, true, 1)));
        assertEquals(PreconPresenter.Tone.GOOD, PreconPresenter.tone(snap(PreconditioningSnapshot.State.ACTIVE, true, false, true, 1)));
        assertEquals("Car active", PreconPresenter.headline(snap(PreconditioningSnapshot.State.IDLE, false, false, false, 1)));
    }

    @Test public void idleTilesInviteStartOrExplain() {
        assertEquals("Tap to start", PreconPresenter.hint(snap(PreconditioningSnapshot.State.IDLE, false, true, false, 0)));
        assertEquals("Tap to stop", PreconPresenter.hint(snap(PreconditioningSnapshot.State.ACTIVE, true, false, true, 1)));
        assertTrue(PreconPresenter.running(snap(PreconditioningSnapshot.State.WAITING, true, false, true, 0)));
        assertTrue(PreconPresenter.running(snap(PreconditioningSnapshot.State.IDLE, false, false, false, 1)));
        assertFalse(PreconPresenter.running(snap(PreconditioningSnapshot.State.IDLE, false, true, false, 0)));
        assertTrue(PreconPresenter.off(snap(PreconditioningSnapshot.State.IDLE, false, true, false, 0)));
        assertFalse(PreconPresenter.off(snap(PreconditioningSnapshot.State.IDLE, false, false, false, 1)));
        assertFalse(PreconPresenter.off(snap(PreconditioningSnapshot.State.WAITING, true, false, true, 0)));
        assertEquals("", PreconPresenter.detail(snap(PreconditioningSnapshot.State.IDLE, false, true, false, 0)));
        assertEquals("Controlled by the car", PreconPresenter.detail(snap(PreconditioningSnapshot.State.IDLE, false, false, false, 1)));
        assertEquals(PreconPresenter.Tone.READY, PreconPresenter.tone(snap(PreconditioningSnapshot.State.IDLE, false, true, false, 0)));
        assertEquals("Tap for info", PreconPresenter.hint(snap(PreconditioningSnapshot.State.UNAVAILABLE, false, false, false, 0)));
        assertEquals("Off", PreconPresenter.headline(snap(PreconditioningSnapshot.State.ENDED, false, true, false, 0)));
        assertNull(PreconPresenter.indicator(snap(PreconditioningSnapshot.State.CHECKING, false, false, false, -1)));
        assertNull(PreconPresenter.indicator(snap(PreconditioningSnapshot.State.IDLE, false, true, false, 0)));
        assertEquals("Heating", PreconPresenter.indicator(snap(PreconditioningSnapshot.State.ACTIVE, true, false, true, 1)));
    }
    @Test public void waitingDetailDropsTheRepeatedTitle() {
        assertEquals("Activation may take about 1–2 minutes.",
            PreconPresenter.withoutPrefix("Waiting for BMS — activation may take about 1–2 minutes.", "Waiting for BMS — "));
        assertEquals("Other text", PreconPresenter.withoutPrefix("Other text", "Waiting for BMS — "));
    }
    @Test public void warmWarningNeedsAnExplicitPopupOverride() {
        PreconditioningSnapshot s = new PreconditioningSnapshot(PreconditioningSnapshot.State.WARM, false, true, false, 0, -1, 0, "Warm advisory", 10);
        assertEquals(PreconPresenter.Tap.STATUS, PreconPresenter.tap(s));
        assertEquals("Battery warm", PreconPresenter.headline(s));
    }
    @Test public void confirmedTimeoutKeepsTheExistingTapToStartFlow() {
        PreconditioningSnapshot s = new PreconditioningSnapshot(PreconditioningSnapshot.State.TIMED_OUT, false, true, false, 0, -1, 120000, "Cancelled; car reports Off");
        assertEquals(PreconPresenter.Tap.START, PreconPresenter.tap(s));
        assertEquals("No activation", PreconPresenter.headline(s));
        assertEquals(PreconPresenter.Tone.WARN, PreconPresenter.tone(s));
    }


    @Test public void aFreshBatteryReadingShowsAsABarTowardsTheTarget() {
        PreconditioningSnapshot off = snap(PreconditioningSnapshot.State.IDLE, false, true, false, 0);
        BatteryStatus cold = new BatteryStatus(10, 1000, 18, null, 0);
        PreconPresenter.Bar bar = PreconPresenter.bar(off, cold, 1000 + BatteryStatus.STALE_MS, false);
        assertEquals("Battery Preconditioning", bar.caption); assertEquals("Off", bar.state); assertTrue(bar.quiet); assertEquals("10°C", bar.temperature);
        assertEquals("Target 18°", bar.right); assertEquals(0f, bar.fraction, 0);
        // Fahrenheit for the US default; at or above the target the bar is full.
        bar = PreconPresenter.bar(off, new BatteryStatus(20, 1000, 18, null, 0), 1000, true);
        assertEquals("68°F", bar.temperature); assertEquals("Target 64°", bar.right); assertEquals(1f, bar.fraction, 0);
        assertEquals("Not needed", bar.state);
        // Stale, or while the car can't be read: the tile's usual words.
        assertNull(PreconPresenter.bar(off, cold, 1001 + BatteryStatus.STALE_MS, false));
        assertNull(PreconPresenter.bar(off, BatteryStatus.NONE, 0, false));
        assertNull(PreconPresenter.bar(snap(PreconditioningSnapshot.State.UNAVAILABLE, false, false, false, 0), cold, 1000, false));
    }

    @Test public void duringASessionTheBarFillsFromTheStartingTemperature() {
        PreconditioningSnapshot active = snap(PreconditioningSnapshot.State.ACTIVE, true, false, true, 1);
        PreconPresenter.Bar bar = PreconPresenter.bar(active, new BatteryStatus(14, 0, 18, 10, 0), 0, false);
        assertEquals("Active", bar.state); assertFalse(bar.quiet);
        assertEquals(0.5f, bar.fraction, 0.001f); assertTrue(bar.heating);
        // No reading from before Start: measured against the target only.
        // Not heating yet (no starting reading): empty and pending, even with the battery already near the target.
        PreconPresenter.Bar unknown = PreconPresenter.bar(active, new BatteryStatus(17, 0, 18, null, 0), 0, false);
        assertEquals(0f, unknown.fraction, 0); assertEquals("ETA Pending", unknown.eta);
        assertEquals(0f, PreconPresenter.bar(snap(PreconditioningSnapshot.State.WAITING, true, false, true, 0), new BatteryStatus(20, 0, 18, null, 0), 0, false).fraction, 0);
        // Off: no estimate.
        assertNull(PreconPresenter.bar(snap(PreconditioningSnapshot.State.IDLE, false, true, false, 0), new BatteryStatus(14, 0, 18, null, 0), 0, false).eta);
    }

    @Test public void theEtaWaitsForTwoDegreesThenFollowsTheRateSoFar() {
        assertEquals("ETA Pending", PreconPresenter.eta(10, 0, 11, 600_000, 21));
        // 4 °C in 8 minutes is 0.5 °C a minute: 7 °C to go is 14 minutes.
        assertEquals("ETA 14 min", PreconPresenter.eta(10, 0, 14, 480_000, 21));
        assertEquals("ETA 1 h 10 min", PreconPresenter.eta(0, 0, 2, 600_000, 16));
        assertNull(PreconPresenter.eta(10, 0, 21, 600_000, 21));
    }
}
