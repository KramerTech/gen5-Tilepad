package com.tilepad;

/** Uses the same glyph, status pill and text rows as Wi-Fi, ADB and Precondition. */
final class TweaksTile extends StatusTile {
    /** Tilepad's own version after the counts ("1 off • V2.0.0"), so it's clear which release is installed. */
    private final String version;

    TweaksTile(Ui ui, TileSpec spec, EditListener edits) {
        super(ui, spec, edits, Glyph.Kind.TWEAKS, "Tweaks and Settings");
        String v = null;
        try { v = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0).versionName; }
        catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        version = v == null ? "" : "V" + v;
        bind(TweaksSnapshot.checking());
    }
    void bind(TweaksSnapshot s) {
        boolean checking = s.enabled < 0 && s.problem == null;
        int color = s.problem != null ? Ui.AMBER : s.on() ? Ui.ACCENT : Ui.MUTED;
        spinner.setSpinning(checking);
        setIconOff(!checking && s.problem == null && !s.on());
        setPill(checking ? null : s.problem != null ? "Error" : s.on() ? "On" : "Off", s.on() ? Ui.GREEN : color);
        // The pill says on or off; the headline and detail give the counts.
        show(headline, checking ? "Checking…" : s.problem != null ? "Unavailable"
            : s.enabled == 0 ? "None enabled" : s.enabled == s.total ? "All enabled" : s.enabled + " enabled");
        headline.setTextColor(s.on() ? Ui.ACCENT : Ui.TEXT);
        String counts = s.enabled < 0 ? "" : s.enabled == 0 ? s.total + " available"
            : s.enabled == s.total ? s.total + " tweaks" : (s.total - s.enabled) + " off";
        show(detail, counts.isEmpty() || version.isEmpty() ? counts + version : counts + " • " + version);
        show(meta, "Tap to manage");
        setContentDescription("Tweaks and Settings, " + (s.enabled >= 0 ? (s.on() ? "on, " : "off, ") + s.enabled + " of " + s.total + " enabled" : checking ? "checking" : s.problem));
    }
}
