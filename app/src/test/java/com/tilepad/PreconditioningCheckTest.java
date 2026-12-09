package com.tilepad;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class PreconditioningCheckTest {
    /** Every archived image's answers (tools/compat/precon_check.sh), changed one at a time below. */
    private static final class Car implements PreconditioningCheck.Source {
        final Map<String, Map<String, Integer>> classes = new HashMap<>();
        final Set<String> service = new HashSet<>(Arrays.asList("Lcom/hkmc/micom/HEVService;getHEVStatus",
            "Lcom/hkmc/micom/HEVService;setBattCondEvStation", "Lcom/hkmc/micom/HEVService;setBattCondRouteDis",
            "Lcom/hkmc/micom/HEVService;setBattCondRemainTime", "Lcom/hkmc/micom/BCMService;getBattCondIndSta"));
        Car() {
            put("Lcom/hkmc/hev/IHEVService$Stub;", "TRANSACTION_getHEVStatus", 3, "TRANSACTION_setBattCondEvStation", 62,
                "TRANSACTION_setBattCondRouteDis", 65, "TRANSACTION_setBattCondRemainTime", 66);
            put("Lcom/hkmc/bcm/IBCMService$Stub;", "TRANSACTION_getBattCondIndSta", 109);
            put("Lcom/hkmc/cluster/IClusterService$Stub;", "TRANSACTION_addNavigationClusterListener", 37,
                "TRANSACTION_removeNavigationClusterListener", 38, "TRANSACTION_requestBatteryInfoReq", 109);
            put("Lcom/hkmc/cluster/INavigationClusterListener$Stub;", "TRANSACTION_onHandleBatteryInfoResp", 16);
            put(PreconditioningCheck.FLAGS, "EV_RDY", 44, "EV_BATTERYCONDITIONING", 94, "BMS_BATTCONDFAILPOPUP", 115);
        }
        Car put(String cls, Object... pairs) {
            Map<String, Integer> m = classes.computeIfAbsent(cls, k -> new HashMap<>());
            for (int i = 0; i < pairs.length; i += 2) m.put((String) pairs[i], (Integer) pairs[i + 1]);
            return this;
        }
        @Override public Map<String, Integer> constants(String descriptor) { return classes.get(descriptor); }
        @Override public boolean serviceHas(String descriptor, String method) { return service.contains(descriptor + method); }
    }
    private static PreconditioningCheck.Result result(Car car, boolean known) { return PreconditioningCheck.check(car, known).result; }

    @Test public void theArchivedImagesAnswersAreVerified() {
        assertEquals(PreconditioningCheck.Result.VERIFIED, result(new Car(), true));
        assertTrue(PreconditioningCheck.check(new Car(), true).cluster);
        // V012 and V014 have no flag 115: still verified.
        Car v012 = new Car(); v012.classes.get(PreconditioningCheck.FLAGS).remove("BMS_BATTCONDFAILPOPUP");
        assertEquals(PreconditioningCheck.Result.VERIFIED, result(v012, true));
    }
    @Test public void aRenumberedOrMissingCallIsIncompatibleWithNoWayAround() {
        assertEquals(PreconditioningCheck.Result.INCOMPATIBLE, result(new Car().put("Lcom/hkmc/hev/IHEVService$Stub;", "TRANSACTION_setBattCondEvStation", 63), true));
        assertEquals(PreconditioningCheck.Result.INCOMPATIBLE, result(new Car().put("Lcom/hkmc/bcm/IBCMService$Stub;", "TRANSACTION_getBattCondIndSta", 108), false));
        Car gone = new Car(); gone.classes.remove("Lcom/hkmc/hev/IHEVService$Stub;");
        assertEquals(PreconditioningCheck.Result.INCOMPATIBLE, result(gone, true));
        Car noService = new Car(); noService.service.remove("Lcom/hkmc/micom/HEVService;setBattCondRouteDis");
        assertEquals(PreconditioningCheck.Result.INCOMPATIBLE, result(noService, true));
    }
    @Test public void statusFlagsThatDontHoldOrAnUnknownModelNeedTheDriversGoAhead() {
        assertEquals(PreconditioningCheck.Result.UNCONFIRMED, result(new Car().put(PreconditioningCheck.FLAGS, "EV_BATTERYCONDITIONING", 95), true));
        assertEquals(PreconditioningCheck.Result.UNCONFIRMED, result(new Car().put(PreconditioningCheck.FLAGS, "EV_RDY", 45), true));
        // 115 present under another name.
        Car other = new Car().put(PreconditioningCheck.FLAGS, "SOMETHING_ELSE", 115);
        other.classes.get(PreconditioningCheck.FLAGS).remove("BMS_BATTCONDFAILPOPUP");
        assertEquals(PreconditioningCheck.Result.UNCONFIRMED, result(other, true));
        Car noFlags = new Car(); noFlags.classes.remove(PreconditioningCheck.FLAGS);
        assertEquals(PreconditioningCheck.Result.UNCONFIRMED, result(noFlags, true));
        assertEquals(PreconditioningCheck.Result.UNCONFIRMED, result(new Car(), false));
    }
    @Test public void clusterCallsOnlyDecideTheTemperature() {
        PreconditioningCheck.Verdict v = PreconditioningCheck.check(new Car().put("Lcom/hkmc/cluster/IClusterService$Stub;", "TRANSACTION_requestBatteryInfoReq", 110), true);
        assertEquals(PreconditioningCheck.Result.VERIFIED, v.result);
        assertFalse(v.cluster);
    }
    @Test public void unreadableFilesAreIncompatible() {
        assertNull(com.tilepad.tweakcore.DexIndex.of(new byte[10])); assertNull(com.tilepad.tweakcore.DexIndex.of(null));
        assertEquals(PreconditioningCheck.Result.INCOMPATIBLE, PreconditioningCheck.check(PreconditioningCheck.of(null, null), true).result);
    }
}
