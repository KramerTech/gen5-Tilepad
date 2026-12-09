package com.tilepad;

import org.junit.Test;
import static org.junit.Assert.*;

public class Ioniq5Neev23Us251120CompatibilityTest {
    private static boolean neev23(int sdk, String device, String software, String framework, String service) {
        return PreconditioningProfile.matchesFirmware(sdk, device, software, framework, service);
    }
    @Test public void neev23Us251120MatchesItsOwnFiles() {
        assertTrue(neev23(19, "wp_daudioplus_neev23_us", "NEEV23.USA.0000.V014.011.251120",
            "adf81f0967b6ea400bea54b70ea0bba65bce98b10da19f9765ee8fe80efe17c1",
            "f6dd0c443217ac2f15437d9843f4cff53b63d9aa74e88b28ca0f934dd68d22ab"));
        // An Ioniq 5: two minutes and 21°C.
        assertEquals(2 * 60 * 1000L, PreconditioningProfile.activationTimeoutMs("wp_daudioplus_neev23_us"));
        assertEquals(21, PreconditioningProfile.warmThresholdC("wp_daudioplus_neev23_us"));
    }
    @Test public void anyOtherApiDeviceSoftwareOrHashIsRefused() {
        String device = PreconditioningProfile.IONIQ5_NEEV23_US_DEVICE, software = PreconditioningProfile.IONIQ5_NEEV23_US_251120_SOFTWARE;
        String framework = PreconditioningProfile.IONIQ5_NEEV23_US_251120_FRAMEWORK_SHA256,
            service = PreconditioningProfile.IONIQ5_NEEV23_US_251120_SERVICE_SHA256;
        assertFalse(neev23(20, device, software, framework, service));
        assertFalse(neev23(19, PreconditioningProfile.IONIQ5_NEEV_US_DEVICE, software, framework, service));
        assertFalse(neev23(19, device, "NEEV23.USA.0000.V014.011.999999", framework, service));
        assertFalse(neev23(19, device, software, framework, PreconditioningProfile.IONIQ5_NEEV23_US_260903_SERVICE_SHA256));
        // Its files don't unlock another release, and another release's files don't unlock it.
        assertFalse(neev23(19, device, PreconditioningProfile.IONIQ5_NEEV23_US_260903_SOFTWARE, framework, service));
        assertFalse(neev23(19, device, software, PreconditioningProfile.IONIQ5_NEEV23_US_260903_FRAMEWORK_SHA256,
            PreconditioningProfile.IONIQ5_NEEV23_US_260903_SERVICE_SHA256));
    }
}
