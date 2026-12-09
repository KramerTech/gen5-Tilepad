package com.tilepad;

/**
 * ADB-over-Wi-Fi toggle. "On" means adbd listens over TCP (any computer on the network can
 * connect); "off" means it doesn't. MainActivity reads the state from adbd's properties.
 */
final class AdbTile extends StatusTile {
    AdbTile(Ui ui, TileSpec spec, EditListener edits) {
        super(ui, spec, edits, Glyph.Kind.BUG, "ADB over TCP");
        bind(AdbSnapshot.checking());
    }

    void bind(AdbSnapshot s) {
        setIconOff(false);
        switch (s.state) {
            case ON: {
                spinner.setSpinning(false);
                setPill("On", Ui.GREEN);
                show(headline, "Port " + s.port);
                headline.setTextColor(Ui.ACCENT);
                show(detail, "Open to network");
                show(meta, "Tap to turn off");
                setContentDescription("ADB on, any computer on the network can connect on port " + s.port);
                break;
            }
            case STARTING:
                busy("Starting", "Opening port", Ui.AMBER);
                break;
            case STOPPING:
                busy("Stopping", "Closing port", Ui.MUTED);
                break;
            case ERROR:
                spinner.setSpinning(false);
                setPill("Error", Ui.RED);
                show(headline, "Didn't switch");
                headline.setTextColor(Ui.TEXT);
                show(detail, "");
                show(meta, "Tap for details");
                setContentDescription("ADB error. " + s.detail);
                break;
            case CHECKING:
                spinner.setSpinning(true);
                setPill(null, Ui.MUTED);
                show(headline, "Checking…");
                headline.setTextColor(Ui.TEXT);
                show(detail, "");
                show(meta, "");
                setContentDescription("ADB, checking");
                break;
            default: // OFF
                spinner.setSpinning(false);
                setIconOff(true);
                setPill("Off", Ui.MUTED);
                show(headline, "Port closed");
                headline.setTextColor(Ui.TEXT);
                show(detail, "");
                show(meta, "Tap to turn on");
                setContentDescription("ADB off");
        }
    }

    private void busy(String pill, String headlineText, int color) {
        spinner.setSpinning(true);
        setPill(pill, color);
        show(headline, headlineText);
        headline.setTextColor(Ui.TEXT);
        show(detail, "");
        show(meta, "");
        setContentDescription("ADB " + headlineText);
    }
}
