package com.tilepad;

/**
 * The battery's lowest cell temperature as the cluster last reported it, for the Precondition tile.
 * From plmelancon's battery monitor (issue #56), without Keep warm.
 */
final class BatteryStatus {
    /** Older than this, a reading isn't shown. */
    static final long STALE_MS = 45 * 1000L;
    static final BatteryStatus NONE = new BatteryStatus(null, 0, BatteryTemperature.EXPECTED_HEATING_THRESHOLD_C, null, 0);
    /** Null until the car has answered once. */
    final Integer minimumC;
    /** elapsedRealtime of the reading. */
    final long receivedAt;
    /** The profile's expected heating threshold: the bar's target. */
    final int thresholdC;
    /**
     * The battery's temperature when the car began heating it during this session (its indicator on);
     * null before that, or with no session. The bar and the ETA measure from here, not from Start: the
     * reading wanders by a degree on its own, which read as progress before anything was heated.
     */
    final Integer startC;
    /** elapsedRealtime of that reading, for the heating rate. */
    final long startAt;

    BatteryStatus(Integer minimumC, long receivedAt, int thresholdC, Integer startC, long startAt) {
        this.minimumC = minimumC; this.receivedAt = receivedAt; this.thresholdC = thresholdC;
        this.startC = startC; this.startAt = startAt;
    }

    boolean fresh(long now) { return minimumC != null && now - receivedAt <= STALE_MS; }
}
