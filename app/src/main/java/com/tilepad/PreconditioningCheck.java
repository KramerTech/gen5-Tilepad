package com.tilepad;

import com.tilepad.tweakcore.DexIndex;
import java.util.Map;

/**
 * Battery Preconditioning on firmware no profile lists: the car's own framework files, checked by
 * name. Every archived image (V012 to V016, Hyundai and Kia) gives the same answers, which is what
 * the profiles rest on. Tilepad's own; no Android APIs, so it runs in host tests.
 *
 * - Each transaction Start, Stop and the status reads send must have its usual number under its
 *   usual name, and the services must implement those methods. Otherwise a call could reach another
 *   method of the car's, so it's INCOMPATIBLE, with no way around it.
 * - The status reads ask HEVService by HEVManager's flag numbers: 94 is EV_BATTERYCONDITIONING and
 *   44 EV_RDY everywhere, and 115 BMS_BATTCONDFAILPOPUP from V015 (V012 and V014 have no 115). If
 *   those don't hold, or the head unit isn't a model a profile names, what the tile shows can't be
 *   confirmed: UNCONFIRMED, which the driver can enable once (PreconditioningGate).
 * - The battery temperature reader's cluster calls are checked apart: when they don't hold, only
 *   the temperature is left out.
 */
final class PreconditioningCheck {
    enum Result { VERIFIED, UNCONFIRMED, INCOMPATIBLE }

    /** What's read from the two framework files. */
    interface Source {
        /** A class's static int constants by name, from automotive.odex; null when the class is missing. */
        Map<String, Integer> constants(String descriptor);
        /** Whether automotive-service.odex's class has a method of that name. */
        boolean serviceHas(String descriptor, String method);
    }

    static final class Verdict {
        final Result result;
        /** The battery temperature reader's cluster calls hold. */
        final boolean cluster;
        /** Why it isn't VERIFIED, for the log; empty when it is. */
        final String reason;
        Verdict(Result result, boolean cluster, String reason) { this.result = result; this.cluster = cluster; this.reason = reason; }
    }

    private static final String HEV = "Lcom/hkmc/hev/IHEVService$Stub;", BCM = "Lcom/hkmc/bcm/IBCMService$Stub;";
    private static final String CLUSTER = "Lcom/hkmc/cluster/IClusterService$Stub;", CLUSTER_LISTENER = "Lcom/hkmc/cluster/INavigationClusterListener$Stub;";
    static final String FLAGS = "Lcom/hkmc/hev/HEVManager$HEVFlag;";
    /** The transactions OemVehicleClient and PreconditioningProfile send: class, name, number. */
    private static final Object[][] CALLS = {
        {HEV, "TRANSACTION_getHEVStatus", 3}, {HEV, "TRANSACTION_setBattCondEvStation", 62},
        {HEV, "TRANSACTION_setBattCondRouteDis", 65}, {HEV, "TRANSACTION_setBattCondRemainTime", 66},
        {BCM, "TRANSACTION_getBattCondIndSta", 109},
    };
    /** ClusterBatteryTemperatureReader's calls, and the reply it takes. */
    private static final Object[][] CLUSTER_CALLS = {
        {CLUSTER, "TRANSACTION_addNavigationClusterListener", 37}, {CLUSTER, "TRANSACTION_removeNavigationClusterListener", 38},
        {CLUSTER, "TRANSACTION_requestBatteryInfoReq", 109}, {CLUSTER_LISTENER, "TRANSACTION_onHandleBatteryInfoResp", 16},
    };
    private static final String[][] SERVICE = {
        {"Lcom/hkmc/micom/HEVService;", "getHEVStatus"}, {"Lcom/hkmc/micom/HEVService;", "setBattCondEvStation"},
        {"Lcom/hkmc/micom/HEVService;", "setBattCondRouteDis"}, {"Lcom/hkmc/micom/HEVService;", "setBattCondRemainTime"},
        {"Lcom/hkmc/micom/BCMService;", "getBattCondIndSta"},
    };

    static Verdict check(Source source, boolean knownDevice) {
        boolean cluster = holds(source, CLUSTER_CALLS) == null;
        String call = holds(source, CALLS);
        if (call != null) return new Verdict(Result.INCOMPATIBLE, cluster, call);
        for (String[] method : SERVICE)
            if (!source.serviceHas(method[0], method[1])) return new Verdict(Result.INCOMPATIBLE, cluster, method[0] + method[1] + " is missing");
        Map<String, Integer> flags = source.constants(FLAGS);
        String flag = flags == null ? "HEVManager's flags are missing"
            : !Integer.valueOf(94).equals(flags.get("EV_BATTERYCONDITIONING")) ? "flag 94 isn't EV_BATTERYCONDITIONING"
            : !Integer.valueOf(44).equals(flags.get("EV_RDY")) ? "flag 44 isn't EV_RDY"
            : flags.containsValue(115) && !Integer.valueOf(115).equals(flags.get("BMS_BATTCONDFAILPOPUP")) ? "flag 115 isn't BMS_BATTCONDFAILPOPUP"
            : null;
        if (flag != null) return new Verdict(Result.UNCONFIRMED, cluster, flag);
        if (!knownDevice) return new Verdict(Result.UNCONFIRMED, cluster, "a head unit no profile names");
        return new Verdict(Result.VERIFIED, cluster, "");
    }

    /** The first call that doesn't hold, or null when they all do. */
    private static String holds(Source source, Object[][] calls) {
        for (Object[] call : calls) {
            Map<String, Integer> constants = source.constants((String) call[0]);
            if (constants == null) return (String) call[0] + " is missing";
            if (!call[2].equals(constants.get((String) call[1]))) return (String) call[0] + call[1] + " isn't " + call[2];
        }
        return null;
    }

    /** The two files, read by DexIndex. */
    static Source of(final DexIndex framework, final DexIndex service) {
        return new Source() {
            @Override public Map<String, Integer> constants(String descriptor) { return framework == null ? null : framework.intConstants(descriptor); }
            @Override public boolean serviceHas(String descriptor, String method) { return service != null && service.hasMethod(descriptor, method); }
        };
    }

    private PreconditioningCheck() { }
}
