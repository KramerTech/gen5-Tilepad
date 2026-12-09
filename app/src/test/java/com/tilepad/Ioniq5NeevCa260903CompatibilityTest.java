package com.tilepad;

import org.junit.Test;
import static org.junit.Assert.*;

public class Ioniq5NeevCa260903CompatibilityTest {
    private static boolean neev(int sdk, String device, String software, String framework, String service) {
        return PreconditioningProfile.matchesFirmware(sdk, device, software, framework, service);
    }
    @Test public void neevCa260903MatchesWithNeev23Us260903sFiles() {
        assertTrue(neev(19, "wp_daudioplus_neev_ca", "NEEV.CAN.0000.V016.010.260903",
            "c52e0825956880d627b32979022705a618200f059476c094d729133d1ff6a3be",
            "bf17e682d1beb349ae8ef2acaae6d6e908fe42e88853d7145ee16b29bb4d9ec1"));
        assertEquals(2 * 60 * 1000L, PreconditioningProfile.activationTimeoutMs("wp_daudioplus_neev_ca"));
        assertEquals(21, PreconditioningProfile.warmThresholdC("wp_daudioplus_neev_ca"));
    }
    @Test public void anyOtherDeviceSoftwareOrHashIsRefused() {
        String device = PreconditioningProfile.IONIQ5_NEEV_CA_DEVICE, software = PreconditioningProfile.IONIQ5_NEEV_CA_260903_SOFTWARE;
        String framework = PreconditioningProfile.IONIQ5_NEEV23_US_260903_FRAMEWORK_SHA256,
            service = PreconditioningProfile.IONIQ5_NEEV23_US_260903_SERVICE_SHA256;
        assertFalse(neev(20, device, software, framework, service));
        assertFalse(neev(19, PreconditioningProfile.IONIQ5_NEEV_US_DEVICE, software, framework, service));
        assertFalse(neev(19, device, PreconditioningProfile.IONIQ5_NEEV_US_260903_SOFTWARE, framework, service));
        // The Canadian 260206 software keeps its own files, and 260903's software doesn't take them.
        assertFalse(neev(19, device, software, PreconditioningProfile.IONIQ5_NEEV23_US_260206_FRAMEWORK_SHA256,
            PreconditioningProfile.IONIQ5_NEEV23_US_260206_SERVICE_SHA256));
        assertTrue(neev(19, device, PreconditioningProfile.IONIQ5_NEEV_CA_260206_SOFTWARE,
            PreconditioningProfile.IONIQ5_NEEV23_US_260206_FRAMEWORK_SHA256, PreconditioningProfile.IONIQ5_NEEV23_US_260206_SERVICE_SHA256));
    }
}
