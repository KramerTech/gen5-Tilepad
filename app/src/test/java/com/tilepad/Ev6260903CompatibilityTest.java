package com.tilepad;

import org.junit.Test;
import static org.junit.Assert.*;

public class Ev6260903CompatibilityTest {
    private static boolean ev6(int sdk, String device, String software, String framework, String service) {
        return PreconditioningProfile.matchesFirmware(sdk, device, software, framework, service);
    }
    @Test public void kiaV016Ev6Matches() {
        // Issues 62, 63 and 71: wp_daudioplus_cvev_us on CVEV.USA.0000.V016.010.260903.
        assertTrue(ev6(19, "wp_daudioplus_cvev_us", "CVEV.USA.0000.V016.010.260903",
            "bb996960b89e37ebe8cc206841c70e5f53aa8121e9ccb46c8c433c01fe727bbb",
            "9b8bee4f7a8111c78d89c93186f2bcdf4e7175115a8895ce62251319b0cc6190"));
        assertEquals(5 * 60 * 1000L, PreconditioningProfile.activationTimeoutMs("wp_daudioplus_cvev_us"));
        assertEquals(20, PreconditioningProfile.warmThresholdC("wp_daudioplus_cvev_us"));
    }
    @Test public void anyOtherDeviceSoftwareOrHashIsRefused() {
        String device = PreconditioningProfile.EV6_DEVICE, software = PreconditioningProfile.EV6_260903_SOFTWARE;
        String framework = PreconditioningProfile.EV6_260903_FRAMEWORK_SHA256, service = PreconditioningProfile.EV6_260903_SERVICE_SHA256;
        assertFalse(ev6(20, device, software, framework, service));
        assertFalse(ev6(19, PreconditioningProfile.EV6_CVEV_CA_DEVICE, software, framework, service));
        assertFalse(ev6(19, device, PreconditioningProfile.EV6_SOFTWARE, framework, service));
        assertFalse(ev6(19, device, software, PreconditioningProfile.EV6_FRAMEWORK_SHA256, service));
        assertFalse(ev6(19, device, software, framework, PreconditioningProfile.EV6_SERVICE_SHA256));
    }
}
