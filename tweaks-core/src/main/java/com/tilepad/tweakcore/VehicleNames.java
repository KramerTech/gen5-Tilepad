package com.tilepad.tweakcore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Every OEM call the tweaks and the launcher's vehicle tiles make, by name, for firmware no Release in
 * Firmware lists: the car's own framework files are read (DexIndex) and each call checked the way
 * porter maps one build onto another. An AIDL stub's TRANSACTION_ constants name its methods, so:
 *
 * - The seat, steering-wheel and unit calls (IUSMService) and the steering-wheel key calls
 *   (IModeManager) are looked up by name: V012 already renumbered them, and the name is what counts.
 * - Every other call has had the same number on every archived image (V012 to V016, Hyundai and
 *   Kia), so it must still have that number under its name; Tilepad sends it as a constant.
 * - Each method's signature must be the one Tilepad builds its Parcel for.
 *
 * Anything missing or different is INCOMPATIBLE: a call could reach another of the car's methods.
 * The numbers and signatures here are the archive's (tools/compat/vehicle_names.sh checks every image).
 * No Android APIs, so it runs in host tests.
 */
public final class VehicleNames {
    public enum Result { VERIFIED, INCOMPATIBLE }

    /** What's read from the framework files: automotive, com.hkmc.ext.hcan, framework, framework2. */
    public interface Source {
        /** A class's static int constants by name; null when the file or class is missing. */
        Map<String, Integer> constants(String file, String descriptor);
        /** A method's signature, "(II)V" style; null when missing, "*" when overloaded. */
        String signature(String file, String descriptor, String method);
    }

    static final class Call {
        final String file, iface, method, signature;
        /** Its number on every archived image; -1 for the calls looked up by name. */
        final int code;
        Call(String file, String iface, String method, int code, String signature) {
            this.file = file; this.iface = iface; this.method = method; this.code = code; this.signature = signature;
        }
    }

    public static final class Verdict {
        public final Result result;
        /** The first call that doesn't hold; empty when it's VERIFIED. */
        public final String reason;
        Verdict(Result result, String reason) { this.result = result; this.reason = reason; }
    }

    private static final String A = "automotive", HCAN = "com.hkmc.ext.hcan", FW = "framework", FW2 = "framework2";
    private static final String USM = "Lcom/hkmc/usm/IUSMService;", MODE = "Lcom/hkmc/mode/IModeManager;";
    private static Call c(String file, String iface, String method, int code, String signature) { return new Call(file, iface, method, code, signature); }

    // Looked up by name (Firmware.Usm and Firmware.Mode take what they say).
    static final Call DRIVER_HEAT = c(A, USM, "setFrontSeatHeatDrvStep", -1, "(I)V"), PASSENGER_HEAT = c(A, USM, "setFrontSeatHeatAstStep", -1, "(I)V");
    static final Call DRIVER_OPTION = c(A, USM, "getFrontSeatHeat_DrvOption", -1, "()I"), PASSENGER_OPTION = c(A, USM, "getFrontSeatHeat_AstOption", -1, "()I");
    static final Call WHEEL_OPTION = c(A, USM, "getSWRC_SteeringwheelHeatingOpt", -1, "()I");
    static final Call DRIVER_STATE = c(A, USM, "getFrontSeatHeat_DrvState", -1, "()I"), PASSENGER_STATE = c(A, USM, "getFrontSeatHeat_AstState", -1, "()I");
    static final Call WHEEL_INF = c(A, USM, "getSWRC_SteeringwheelHeatingSWInf", -1, "()I");
    static final Call WHEEL_STEP1 = c(A, USM, "getSWRC_SteeringwheelHeatIndStep1", -1, "()I"), WHEEL_STEP2 = c(A, USM, "getSWRC_SteeringwheelHeatIndStep2", -1, "()I");
    static final Call WHEEL_PRESS = c(A, USM, "setSWRC_SteeringwheelWarmerSet", -1, "(I)V");
    static final Call UNIT_GET = c(A, USM, "getTemperatureUnit", -1, "()I"), UNIT_SET = c(A, USM, "setTemperatureUnit", -1, "(I)V");
    static final Call KEY_ACTION = c(A, MODE, "getKeyAction", -1, "(I)Ljava/lang/String;");
    static final Call DISABLE_KEY_ACTION = c(A, MODE, "disableKeyAction", -1, "(I[Ljava/lang/String;)V");
    static final Call ENABLE_KEY_ACTION = c(A, MODE, "enableKeyAction", -1, "(I)V");

    // The same number everywhere.
    private static final Call WHEEL_VR = c(A, "Lcom/hkmc/vr/IVRService;", "set_StrgWhlHeated_Cmd_AVN", 16, "(I)V");
    private static final Call DATC_REGISTER = c(A, "Lcom/hkmc/datc/IDATCService;", "registerDATCListener", 1, "(Lcom/hkmc/datc/IDATCListener;Landroid/os/IBinder;)V");
    private static final Call DATC_UNREGISTER = c(A, "Lcom/hkmc/datc/IDATCService;", "unregisterDATCListener", 2, "(Lcom/hkmc/datc/IDATCListener;Landroid/os/IBinder;)V");
    private static final Call DATC_SET_FRONT = c(A, "Lcom/hkmc/datc/IDATCService;", "setFrontClimateControl", 65, "(II)V");
    private static final Call DATC_TEMPERATURE = c(A, "Lcom/hkmc/datc/IDATCListener;", "onTemperatureInformation", 1, "(FIFIFIFIFIFIFIFI)V");
    private static final Call DATC_STATUS = c(A, "Lcom/hkmc/datc/IDATCListener;", "onDatcStatus", 3, "(Lcom/hkmc/datc/DatcStatus;)V");
    private static final Call PASSENGER_BELT = c(HCAN, "Lcom/hkmc/telematics/hscan/tm_interface/ITM_HSCANService;", "getAsstStBltSwSta", 0xcd, "()I");
    private static final Call IS_DST = c(A, "Lcom/hkmc/time/ITimePolicyService;", "isDst", 3, "()Z");
    private static final Call SET_DST = c(A, "Lcom/hkmc/time/ITimePolicyService;", "setDst", 4, "(Z)V");
    private static final Call IGNITION = c(A, "Lcom/hkmc/bcm/IBCMService;", "getIGNStatus", 0x11, "()Z");
    private static final Call CHARGE_DOOR = c(A, "Lcom/hkmc/bcm/IBCMService;", "requestChargeLockDoor", 0x54, "(Z)V");
    private static final Call GEAR_PARK = c(A, "Lcom/hkmc/micom/ISystemService;", "getGearPStatus", 0x24, "()I");
    private static final Call CAN_DB = c(A, "Lcom/hkmc/micom/ISystemService;", "getCANDBGeneration", 0x22, "()I");
    private static final Call HEV_ADD = c(A, "Lcom/hkmc/hev/IHEVService;", "addListener", 1, "(Lcom/hkmc/hev/IHEVListener;)V");
    private static final Call HEV_REMOVE = c(A, "Lcom/hkmc/hev/IHEVService;", "removeListener", 2, "(Lcom/hkmc/hev/IHEVListener;)V");
    private static final Call HEV_REQUEST = c(A, "Lcom/hkmc/hev/IHEVService;", "getEconomicChargeTime", 14, "()V");
    private static final Call HEV_SET = c(A, "Lcom/hkmc/hev/IHEVService;", "setEconomicChargeTime", 30, "([I)V");
    private static final Call HEV_FEEDBACK = c(A, "Lcom/hkmc/hev/IHEVListener;", "onEconomicChargeTimeChanged", 4, "([I)V");
    private static final Call GPM_STATUS = c(FW2, "Lcom/hkmc/gpm/IGpmInterfaces;", "getGpmStatus", 1, "()I");
    private static final Call GPM_ADD = c(FW2, "Lcom/hkmc/gpm/IGpmInterfaces;", "addGpmListener", 9, "(Lcom/hkmc/gpm/IGpmListener;)V");
    private static final Call GPM_REMOVE = c(FW2, "Lcom/hkmc/gpm/IGpmInterfaces;", "removeGpmListener", 10, "(Lcom/hkmc/gpm/IGpmListener;)V");
    private static final Call GPM_CONNECT = c(FW2, "Lcom/hkmc/gpm/IGpmListener;", "onConnectStatus", 1, "(I)V");
    private static final Call GPM_KILL = c(FW2, "Lcom/hkmc/gpm/IGpmListener;", "onServiceKill", 2, "(Z)V");
    private static final Call DIPO_STATUS = c(FW, "Landroid/dipo/IDiPOManager;", "getDiPOConnectStatus", 8, "()I");
    private static final Call SPLIT_READY = c(A, "Lcom/hkmc/split/manager/ISplitScreenInterfaces;", "isReady", 0x28, "()Z");
    private static final Call SPLIT_ON = c(A, "Lcom/hkmc/split/manager/ISplitScreenInterfaces;", "requestSplitScreenOn", 0xa, "(ZZZ)Z");

    private static final Call[] SEATS = {DRIVER_HEAT, PASSENGER_HEAT, DRIVER_OPTION, PASSENGER_OPTION, WHEEL_OPTION,
        DRIVER_STATE, PASSENGER_STATE, WHEEL_INF, WHEEL_STEP1, WHEEL_STEP2};
    private static final Call[] KEYS = {KEY_ACTION, DISABLE_KEY_ACTION, ENABLE_KEY_ACTION};

    /**
     * The calls one feature makes: a tweak's id, or "tiles" (the launcher's seat, wheel and charge-door
     * tiles), "units" (the car's °F/°C), "keys" (the star hold), "split" (the runtime's split-screen fix).
     */
    static Call[] calls(String feature) {
        switch (feature) {
            case "dst": return new Call[]{IS_DST, SET_DST};
            case "heaters": case "ventilation":
                return join(SEATS, WHEEL_VR, IGNITION, PASSENGER_BELT, DATC_REGISTER, DATC_UNREGISTER, DATC_TEMPERATURE);
            case "sync": case "driveronly":
                return new Call[]{DATC_REGISTER, DATC_UNREGISTER, DATC_SET_FRONT, DATC_TEMPERATURE, DATC_STATUS, PASSENGER_BELT, IGNITION};
            case "tracks": case "keys": return KEYS;
            case "projection": return new Call[]{GPM_STATUS, GPM_ADD, GPM_REMOVE, GPM_CONNECT, GPM_KILL, DIPO_STATUS, IGNITION};
            case "chargeaway": return new Call[]{HEV_ADD, HEV_REMOVE, HEV_REQUEST, HEV_SET, HEV_FEEDBACK};
            case "tiles": return join(SEATS, WHEEL_PRESS, WHEEL_VR, GEAR_PARK, CHARGE_DOOR);
            case "units": return new Call[]{UNIT_GET, UNIT_SET, CAN_DB};
            case "split": return new Call[]{SPLIT_READY, SPLIT_ON};
            default: return new Call[0];
        }
    }

    /** Whether every call the feature makes holds on this firmware. */
    public static Verdict check(Source source, String feature) {
        for (Call call : calls(feature)) {
            Map<String, Integer> stub = source.constants(call.file, call.iface.replace(";", "$Stub;"));
            if (stub == null) return incompatible(call.iface + " isn't in " + call.file);
            Integer code = stub.get("TRANSACTION_" + call.method);
            if (code == null) return incompatible(call.method + " is missing");
            if (call.code >= 0 && code != call.code) return incompatible(call.method + " is " + code + ", not " + call.code);
            String signature = source.signature(call.file, call.iface, call.method);
            if (!call.signature.equals(signature)) return incompatible(call.method + " takes " + signature + ", not " + call.signature);
        }
        return new Verdict(Result.VERIFIED, "");
    }

    /** The seat, wheel and unit codes by name, or null unless every one of them holds. */
    public static Firmware.Usm usm(Source source) {
        if (check(source, "tiles").result != Result.VERIFIED || check(source, "units").result != Result.VERIFIED) return null;
        return new Firmware.Usm(code(source, DRIVER_HEAT), code(source, PASSENGER_HEAT), code(source, DRIVER_OPTION),
            code(source, PASSENGER_OPTION), code(source, WHEEL_OPTION), code(source, DRIVER_STATE), code(source, PASSENGER_STATE),
            code(source, WHEEL_INF), code(source, WHEEL_STEP1), code(source, WHEEL_STEP2), code(source, WHEEL_PRESS),
            code(source, UNIT_GET), code(source, UNIT_SET));
    }

    /** The steering-wheel key calls by name, or null unless they hold. */
    static Firmware.Mode mode(Source source) {
        if (check(source, "keys").result != Result.VERIFIED) return null;
        return new Firmware.Mode(code(source, KEY_ACTION), code(source, DISABLE_KEY_ACTION), code(source, ENABLE_KEY_ACTION));
    }

    private static int code(Source source, Call call) {
        return source.constants(call.file, call.iface.replace(";", "$Stub;")).get("TRANSACTION_" + call.method);
    }

    /** The framework files, as DexIndex reads them; a missing file reads as missing classes. */
    public static Source of(final Map<String, DexIndex> files) {
        return new Source() {
            @Override public Map<String, Integer> constants(String file, String descriptor) {
                DexIndex dex = files.get(file);
                return dex == null ? null : dex.intConstants(descriptor);
            }
            @Override public String signature(String file, String descriptor, String method) {
                DexIndex dex = files.get(file);
                return dex == null ? null : dex.signature(descriptor, method);
            }
        };
    }

    /** Every feature calls() knows. */
    public static final List<String> FEATURES = Arrays.asList("dst", "heaters", "ventilation", "sync", "driveronly", "tracks",
        "projection", "chargeaway", "tiles", "units", "keys", "split");

    /** The files the calls are in, by the name Source uses: /system/framework/<name>.odex. */
    public static final List<String> FILES = Arrays.asList(A, HCAN, FW, FW2);

    private static Verdict incompatible(String reason) { return new Verdict(Result.INCOMPATIBLE, reason); }

    private static Call[] join(Call[] first, Call... more) {
        List<Call> out = new ArrayList<>(Arrays.asList(first));
        out.addAll(Arrays.asList(more));
        return out.toArray(new Call[0]);
    }

    private VehicleNames() { }
}
