package com.tilepad;

import java.util.Set;

/**
 * Which core tiles this head unit can back. Hyundai's firmware declares each car's options as
 * system features (/system/etc/permissions/com.hkmc.*.xml), so the same build on a gas car or a
 * unit without the Wi-Fi module simply leaves those tiles out.
 */
final class TileSupport {
    static final String HKMC_PREFIX = "com.hkmc.";
    static final String EV = "com.hkmc.hardware.ev";
    static final String WIFI_MODULE = "com.hkmc.software.wifi.module";
    static final String ANDROID_WIFI = "android.hardware.wifi";

    /** wifiClient: the radio may join networks, not just run the CarPlay/Android Auto hotspot. */
    final boolean wifi, wifiClient, precondition;
    /** An EV (com.hkmc.hardware.ev): the charge-port door tile. Not for a simulated vehicle. */
    final boolean ev;

    private TileSupport(boolean wifi, boolean wifiClient, boolean precondition, boolean ev) {
        this.wifi = wifi; this.wifiClient = wifiClient; this.precondition = precondition; this.ev = ev;
    }

    /**
     * On a Hyundai unit the module flag says a radio is fitted, and android.hardware.wifi says
     * client mode is allowed. That is how Hyundai's own Wi-Fi service and settings app read them.
     * Stock US units ship without android.hardware.wifi. Wireless projection mods add it: Enable
     * Wireless Features (wireless.projection, which the Wi-Fi tile installs) always, HMG Leafia
     * Plus when asked (LEAFIA-WIFI-CLIENT).
     * Elsewhere (emulator, test devices) Android's flag decides both.
     * A simulated vehicle (debug build on an emulator) always gets the preconditioning tile.
     */
    static TileSupport of(Set<String> features, boolean simulatedVehicle) {
        boolean hyundai = false;
        for (String name : features) if (name != null && name.startsWith(HKMC_PREFIX)) { hyundai = true; break; }
        boolean client = features.contains(ANDROID_WIFI);
        boolean wifi = hyundai ? features.contains(WIFI_MODULE) : client;
        return new TileSupport(wifi, wifi && client, simulatedVehicle || features.contains(EV), features.contains(EV));
    }

    /** Design previews show every tile. */
    static TileSupport all() { return new TileSupport(true, true, true, true); }

    boolean shows(TileSpec.Kind kind) {
        switch (kind) {
            case WIFI: return wifi;
            case PRECONDITION: return precondition;
            case CHARGE_PORT: return ev;
            default: return true;
        }
    }
}
