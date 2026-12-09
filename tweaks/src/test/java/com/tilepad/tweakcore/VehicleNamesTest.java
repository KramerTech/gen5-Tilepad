package com.tilepad.tweakcore;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class VehicleNamesTest {
    /** A firmware whose calls are exactly VehicleNames' (as every archived image's are), then changed one at a time. */
    private static final class Car implements VehicleNames.Source {
        final Map<String, Map<String, Integer>> stubs = new HashMap<>();
        final Map<String, String> signatures = new HashMap<>();
        Car() {
            for (String feature : new String[]{"dst", "heaters", "sync", "tracks", "projection", "chargeaway", "tiles", "units", "split"})
                for (VehicleNames.Call call : VehicleNames.calls(feature)) {
                    stubs.computeIfAbsent(call.file + call.iface.replace(";", "$Stub;"), k -> new HashMap<>())
                        .put("TRANSACTION_" + call.method, call.code >= 0 ? call.code : 0x100 + call.method.hashCode() % 0x100);
                    signatures.put(call.file + call.iface + call.method, call.signature);
                }
        }
        Car code(String file, String iface, String method, int code) { stubs.get(file + iface.replace(";", "$Stub;")).put("TRANSACTION_" + method, code); return this; }
        @Override public Map<String, Integer> constants(String file, String descriptor) { return stubs.get(file + descriptor); }
        @Override public String signature(String file, String descriptor, String method) { return signatures.get(file + descriptor + method); }
    }
    private static VehicleNames.Result result(Car car, String feature) { return VehicleNames.check(car, feature).result; }

    @Test public void everyFeatureHoldsOnAnUnchangedFirmware() {
        for (String feature : new String[]{"dst", "heaters", "ventilation", "sync", "driveronly", "tracks", "projection", "chargeaway", "tiles", "units", "split"})
            assertEquals(feature, VehicleNames.Result.VERIFIED, result(new Car(), feature));
    }
    @Test public void renumberedSeatCallsAreFollowedByName() {
        Car v012 = new Car().code("automotive", "Lcom/hkmc/usm/IUSMService;", "setFrontSeatHeatDrvStep", 0xd4)
            .code("automotive", "Lcom/hkmc/usm/IUSMService;", "getTemperatureUnit", 0x1ea);
        assertEquals(VehicleNames.Result.VERIFIED, result(v012, "heaters"));
        Firmware.Usm usm = VehicleNames.usm(v012);
        assertEquals(0xd4, usm.driverHeat); assertEquals(0x1ea, usm.unitGet);
    }
    @Test public void anyOtherCallMustKeepItsNumberNameAndSignature() {
        assertEquals(VehicleNames.Result.INCOMPATIBLE, result(new Car().code("automotive", "Lcom/hkmc/datc/IDATCService;", "setFrontClimateControl", 66), "sync"));
        assertEquals(VehicleNames.Result.INCOMPATIBLE, result(new Car().code("framework", "Landroid/dipo/IDiPOManager;", "getDiPOConnectStatus", 9), "projection"));
        Car changed = new Car(); changed.signatures.put("automotiveLcom/hkmc/time/ITimePolicyService;setDst", "(I)V");
        assertEquals(VehicleNames.Result.INCOMPATIBLE, result(changed, "dst"));
        Car gone = new Car(); gone.stubs.get("automotiveLcom/hkmc/hev/IHEVService$Stub;").remove("TRANSACTION_setEconomicChargeTime");
        assertEquals(VehicleNames.Result.INCOMPATIBLE, result(gone, "chargeaway"));
        // A changed call only stops what uses it.
        assertEquals(VehicleNames.Result.VERIFIED, result(gone, "heaters"));
        Car noHcan = new Car(); noHcan.stubs.remove("com.hkmc.ext.hcanLcom/hkmc/telematics/hscan/tm_interface/ITM_HSCANService$Stub;");
        assertEquals(VehicleNames.Result.INCOMPATIBLE, result(noHcan, "driveronly"));
        assertEquals(VehicleNames.Result.VERIFIED, result(noHcan, "dst"));
    }
    @Test public void theSeatCodesNeedEveryTileCallToHold() {
        Car overloaded = new Car(); overloaded.signatures.put("automotiveLcom/hkmc/bcm/IBCMService;requestChargeLockDoor", "*");
        assertNull(VehicleNames.usm(overloaded));
        assertNotNull(VehicleNames.usm(new Car()));
    }
    @Test public void aGoAheadIsKeptAsASettingForTweaksOnly() {
        Config c = new Config(new Properties());
        c.set("allow.sync", "0123abcd:4567ef01");
        assertEquals("0123abcd:4567ef01", c.get("allow.sync"));
        try { c.set("allow.nope", "00"); fail(); } catch (IllegalArgumentException expected) { }
        try { c.set("allow.sync", "not hex"); fail(); } catch (IllegalArgumentException expected) { }
        assertTrue(Config.isVehicleTweak("chargeaway")); assertFalse(Config.isVehicleTweak("consent"));
    }
}
