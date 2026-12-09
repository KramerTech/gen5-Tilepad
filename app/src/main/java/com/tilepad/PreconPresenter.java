package com.tilepad;

/**
 * Maps the controller's snapshot onto the one-button tile and its popup. Only the car's
 * own indicator can produce "Active"; a request in flight is always "Waiting".
 */
final class PreconPresenter {
    enum Tone { MUTED, READY, BUSY, GOOD, WARN, BAD }
    /** The tile's name, its small top line. */
    static final String CAPTION = "Battery Preconditioning";
    enum Tap { START, STOP, STATUS }

    static Tap tap(PreconditioningSnapshot s) {
        if (s.state == PreconditioningSnapshot.State.WARM) return Tap.STATUS;
        if (s.canStart) return Tap.START;
        // "Click again after success to disable": only an Active session stops on a single tap.
        // While waiting, the tap opens the popup, whose Cancel button stops the request.
        if (s.state == PreconditioningSnapshot.State.ACTIVE && s.canStop) return Tap.STOP;
        return Tap.STATUS;
    }

    static String headline(PreconditioningSnapshot s) {
        switch (s.state) {
            case CHECKING: return "Checking";
            case UNAVAILABLE: return "Unavailable";
            case IDLE: case ENDED: return s.indicator == 1 ? "Car active" : "Off";
            case WAITING: return "Waiting";
            case WARM: return "Battery warm";
            case TIMED_OUT: return "No activation";
            case ACTIVE: return "Active";
            case STOPPING: return "Stopping";
            case UNKNOWN: return "Unknown";
            default: return "Error";
        }
    }

    static Tone tone(PreconditioningSnapshot s) {
        switch (s.state) {
            case CHECKING: case STOPPING: return Tone.BUSY;
            case WAITING: case WARM: case TIMED_OUT: return Tone.WARN;
            case ACTIVE: return Tone.GOOD;
            case IDLE: case ENDED: return s.indicator == 1 ? Tone.GOOD : s.canStart ? Tone.READY : Tone.MUTED;
            case UNAVAILABLE: return Tone.MUTED;
            case UNKNOWN: return Tone.WARN;
            default: return Tone.BAD;
        }
    }

    /** Off: nothing requested and the car not conditioning, so the tile's icon fades. */
    static boolean off(PreconditioningSnapshot s) {
        return !running(s) && (s.state == PreconditioningSnapshot.State.IDLE || s.state == PreconditioningSnapshot.State.ENDED);
    }

    /** A request of Tilepad's is out, or the car's own conditioning is on: the tile's text turns blue. */
    static boolean running(PreconditioningSnapshot s) { return s.requested || s.indicator == 1; }

        static boolean busy(PreconditioningSnapshot s) {
        return s.state == PreconditioningSnapshot.State.CHECKING
            || s.state == PreconditioningSnapshot.State.WAITING
            || s.state == PreconditioningSnapshot.State.STOPPING;
    }

    /** Small line under the headline. */
    /** The tile's detail row: elapsed time while a request runs, else what the state needs said. */
    static String detail(PreconditioningSnapshot s) {
        if (s.requested) return "Elapsed " + s.elapsed();
        switch (s.state) {
            case IDLE: case ENDED: case TIMED_OUT: return s.indicator == 1 ? "Controlled by the car" : "";
            case CHECKING: return "Vehicle services";
            default: return "";
        }
    }

    /** The tile's bottom hint: what a tap does (tap). */
    static String hint(PreconditioningSnapshot s) {
        if (s.state == PreconditioningSnapshot.State.CHECKING) return "";
        switch (tap(s)) {
            case START: return !s.requested && s.indicator != 1 ? "Tap to start" : "Tap for info";
            case STOP: return "Tap to stop";
            default: return "Tap for info";
        }
    }

    /**
     * The car's own conditioning indicator, for the tile's status pill; null unless it's on.
     * An off indicator gets no pill: "Car off" read as the car itself being off.
     */
    static String indicator(PreconditioningSnapshot s) {
        return s.indicator == 1 ? "Heating" : null;
    }

    /** The tile with a fresh battery reading: the temperature large, a bar towards the target, and the target under its end. */
    static final class Bar {
        final String caption, temperature, right;
        /** The state for the status pill (Off, Waiting, Not needed…), when the car's Conditioning isn't showing there. */
        final String state;
        /** Off and Not needed are grey in the pill, as the other tiles' Off is. */
        final boolean quiet;
        /** Beside the temperature during a session: "ETA Pending" until the battery has warmed, then the estimate; else null. */
        final String eta;
        /** 0 to 1: how far along the bar is filled. */
        final float fraction;
        final boolean heating;
        Bar(String caption, String temperature, float fraction, String right, boolean heating, String eta, String state, boolean quiet) {
            this.caption = caption; this.temperature = temperature; this.fraction = fraction;
            this.right = right; this.heating = heating; this.eta = eta; this.state = state; this.quiet = quiet;
        }
    }

    /**
     * The tile's battery bar (plmelancon's design, issue #56); null without a fresh reading or while
     * the car can't be read. During a session it fills from the temperature at Start to the profile's
     * heating threshold; otherwise it's empty below the threshold and full at or above it.
     */
    static Bar bar(PreconditioningSnapshot s, BatteryStatus battery, long now, boolean fahrenheit) {
        if (!battery.fresh(now)) return null;
        switch (s.state) {
            case CHECKING: case UNAVAILABLE: case UNKNOWN: case ERROR: return null;
            default:
        }
        int current = battery.minimumC, target = battery.thresholdC;
        String state = headline(s), temperature = degrees(current, fahrenheit, true), to = "Target " + degrees(target, fahrenheit, false);
        boolean heating = s.indicator == 1;
        // Off with the battery already at the target: Start would only get the warm advisory (issue #57).
        if (!s.requested && !heating && current >= target
            && (s.state == PreconditioningSnapshot.State.IDLE || s.state == PreconditioningSnapshot.State.ENDED)) state = "Not needed";
        // The state goes to the status pill (unless the car's Conditioning is there); the caption is the
        // tile's name (with the elapsed time it wouldn't fit; the ETA is beside the temperature instead).
        String caption = CAPTION;
        boolean quiet = state.equals("Off") || state.equals("Not needed");
        if (s.requested && battery.startC != null) {
            int start = battery.startC;
            float fraction = target > start ? (current - start) / (float) (target - start) : current >= target ? 1f : 0f;
            return new Bar(caption, temperature, fraction, to, heating, eta(start, battery.startAt, current, battery.receivedAt, target), state, quiet);
        }
        // A session the car isn't heating yet: empty, whatever the reading does meanwhile. Otherwise (no
        // session) empty below the target and full at or above it.
        float fraction = s.requested ? 0f : current >= target ? 1f : 0f;
        return new Bar(caption, temperature, fraction, to, heating, s.requested && current < target ? "ETA Pending" : null, state, quiet);
    }

    /** Warming this many °C since Start gives a rate worth estimating from. */
    static final int ETA_AFTER_C = 2;

    /**
     * How long until the target at the rate so far: from the session's first reading to the latest.
     * "ETA Pending" until the battery has warmed ETA_AFTER_C; null once it's at the target.
     */
    static String eta(int startC, long startAt, int currentC, long at, int targetC) {
        if (currentC >= targetC) return null;
        if (currentC - startC < ETA_AFTER_C || at <= startAt) return "ETA Pending";
        double perMinute = (currentC - startC) / ((at - startAt) / 60000.0);
        long minutes = Math.max(1, Math.round((targetC - currentC) / perMinute));
        return "ETA " + (minutes < 60 ? minutes + " min" : minutes / 60 + " h " + minutes % 60 + " min");
    }

    /** "14°C", or "57°F"; without the letter, "57°". */
    static String degrees(int celsius, boolean fahrenheit, boolean unit) {
        int value = fahrenheit ? Math.round(celsius * 9f / 5f + 32f) : celsius;
        return value + (unit ? fahrenheit ? "°F" : "°C" : "°");
    }

    /** "Waiting for BMS — activation may…" under a "Waiting for BMS" title reads "Activation may…". */
    static String withoutPrefix(String text, String prefix) {
        if (text == null || !text.startsWith(prefix) || text.length() == prefix.length()) return text;
        String rest = text.substring(prefix.length());
        return Character.toUpperCase(rest.charAt(0)) + rest.substring(1);
    }

    private PreconPresenter() { }
}
