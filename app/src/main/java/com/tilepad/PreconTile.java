package com.tilepad;

/** One-button battery preconditioning; all state comes from the service's snapshot. */
final class PreconTile extends StatusTile {
    private final TileBar bar;

    PreconTile(Ui ui, TileSpec spec, EditListener edits) {
        super(ui, spec, edits, Glyph.Kind.BATTERY_HEAT, PreconPresenter.CAPTION);
        bar = new TileBar(ui);
        bind(PreconditioningSnapshot.checking(), BatteryStatus.NONE, 0, true);
    }

    /** Only on change: the tile is bound every second, and new text re-lays out the grid. */
    private void setRight(String text) {
        if (text.contentEquals(metaRight.getText())) return;
        metaRight.setText(text);
        metaRight.setTextColor(Ui.AMBER);
    }
    private void setEta(String text) {
        if (text.contentEquals(headlineRight.getText())) return;
        headlineRight.setText(text);
    }

    /** Firmware that needs the driver's one-time go-ahead: just the name and Configure, which opens it. */
    void bindConfigure() {
        spinner.setSpinning(false);
        setIconOff(false);
        caption.setText(PreconPresenter.CAPTION);
        headline.setText("Configure");
        headline.setTextColor(Ui.TEXT);
        Ui.background(detail, null);
        show(detail, "");
        show(meta, "");
        setRight("");
        setEta("");
        setPill(null, Ui.MUTED);
        setContentDescription("Battery preconditioning, not set up yet. Tap to configure.");
    }

    void bind(PreconditioningSnapshot s, BatteryStatus battery, long now, boolean fahrenheit) {
        // Like the other status tiles: the icon stays blue, and the large text is blue while something
        // is running (a request, or the car conditioning), white otherwise, red for an error.
        spinner.setSpinning(PreconPresenter.busy(s));
        setIconOff(PreconPresenter.off(s));
        headline.setText(PreconPresenter.headline(s));
        int text = PreconPresenter.tone(s) == PreconPresenter.Tone.BAD ? Ui.RED : PreconPresenter.running(s) ? Ui.ACCENT : Ui.TEXT;
        headline.setTextColor(text);
        show(detail, PreconPresenter.detail(s));
        show(meta, PreconPresenter.hint(s));
        String indicator = PreconPresenter.indicator(s);
        setPill(indicator, s.indicator == 1 ? Ui.GREEN : Ui.MUTED);
        // With a fresh battery reading: the temperature large, a bar towards the target (empty until the car heats), then what a tap does and the target.
        PreconPresenter.Bar shown = PreconPresenter.bar(s, battery, now, fahrenheit);
        if (shown == null) {
            caption.setText(PreconPresenter.CAPTION);
            Ui.background(detail, null);
            setRight("");
            setEta("");
        } else {
            caption.setText(shown.caption);
            headline.setText(shown.temperature);
            headline.setTextColor(text);
            bar.set(shown.fraction, Ui.GREEN);
            Ui.background(detail, bar);
            show(detail, "\u00a0"); // keeps the row's height and lets the bar draw
            show(meta, PreconPresenter.hint(s)); // what a tap does, as without the bar
            setRight(shown.right);
            setEta(shown.eta == null ? "" : shown.eta);
            // The headline is the temperature, so the state shows in the pill when Conditioning isn't there.
            if (indicator == null) setPill(shown.state, shown.quiet ? Ui.MUTED : Ui.tone(PreconPresenter.tone(s)));
        }
        setContentDescription("Battery preconditioning, " + s.title() + ". " + s.detail
            + (shown == null ? "" : " Battery " + shown.temperature + ", " + shown.right + "."));
    }
}
