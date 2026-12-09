package com.tilepad;

import android.os.IBinder;
import android.os.Parcel;
import com.tilepad.tweakcore.DexIndex;
import com.tilepad.tweakcore.Firmware;
import com.tilepad.tweakcore.VehicleNames;
import com.tilepad.tweakcore.SeatClimate;
import java.lang.reflect.Method;

/**
 * The launcher's own vehicle reads and seat requests, over Binder in this process as Vehicle
 * Settings makes them (these services check no caller permission). Only on firmware Tilepad has
 * inspected, whose codes come from Firmware; elsewhere each answers null or false. Blocking: call
 * off the main thread.
 */
final class Vehicle {
    static final String USM = "com.hkmc.micom.usm", USM_DESCRIPTOR = "com.hkmc.usm.IUSMService";
    private static final String SYSTEM = "com.hkmc.micom.system", SYSTEM_DESCRIPTOR = "com.hkmc.micom.ISystemService";
    /** ISystemService.getGearPStatus, 1 = Park. The same on every archived image. */
    private static final int GET_GEAR_P_STATUS = 0x24;
    private static Firmware.Usm usm;
    private static boolean checked;
    private Vehicle() { }

    /**
     * This firmware's heater codes: a listed release's, or else looked up by name in automotive.odex
     * (VehicleNames), which requires the tiles' other calls (Park, the charge door, the wheel) to hold
     * too. Null when neither works. Hashes or reads the vehicle files once per process.
     */
    static synchronized Firmware.Usm usm() {
        if (checked) return usm;
        try {
            usm = Firmware.usm(StockHashes.sha256("/system/framework/automotive.odex"), StockHashes.sha256("/system/framework/automotive-service.odex"));
            if (usm == null && android.os.Build.VERSION.SDK_INT == 19) {
                java.util.Map<String, DexIndex> files = new java.util.HashMap<>();
                files.put("automotive", DexIndex.of(com.tilepad.tweakcore.Files.read(new java.io.File("/system/framework/automotive.odex"))));
                usm = VehicleNames.usm(VehicleNames.of(files));
            }
            checked = true;
        } catch (Exception e) { return null; } // e.g. not recorded yet this boot: asked again next time
        return usm;
    }

    /** Whether the car is in Park; null when it can't be read here (the root command checks it then). */
    static Boolean inPark() {
        if (usm() == null) return null;
        Integer gear = read(SYSTEM, SYSTEM_DESCRIPTOR, GET_GEAR_P_STATUS);
        return gear == null ? null : gear == 1;
    }

    /** Whether the car's own unit (General Settings › Units) is °F; null when it can't be read. */
    static Boolean fahrenheit() {
        Firmware.Usm u = usm();
        Integer unit = u == null ? null : read(USM, USM_DESCRIPTOR, u.unitGet);
        Integer generation = unit == null ? null : read(SYSTEM, SYSTEM_DESCRIPTOR, Firmware.Usm.CAN_DB_GENERATION);
        String units = generation == null ? null : Firmware.Usm.units(unit, generation);
        return units == null ? null : units.equals("F");
    }

    /** The driver seat's, passenger seat's and wheel's equipment options; null when unreadable. */
    static int[] options() {
        Firmware.Usm u = usm();
        if (u == null) return null;
        Integer driver = read(USM, USM_DESCRIPTOR, u.driverFitted), passenger = read(USM, USM_DESCRIPTOR, u.passengerFitted), wheel = read(USM, USM_DESCRIPTOR, u.wheelFitted);
        return driver == null || passenger == null || wheel == null ? null : new int[]{driver, passenger, wheel};
    }

    /** The seats' states (SeatClimate's scale, -1 unread) and whether the wheel heats (null unread). */
    static ClimateTiles.State states() {
        Firmware.Usm u = usm();
        if (u == null) return null;
        Integer driver = read(USM, USM_DESCRIPTOR, u.driverState), passenger = read(USM, USM_DESCRIPTOR, u.passengerState);
        Integer inf = read(USM, USM_DESCRIPTOR, u.wheelInf), step1 = read(USM, USM_DESCRIPTOR, u.wheelStep1), step2 = read(USM, USM_DESCRIPTOR, u.wheelStep2);
        Boolean wheel = inf == null || step1 == null || step2 == null ? null : SeatClimate.wheelOn(inf, step1, step2);
        return new ClimateTiles.State(driver == null ? -1 : driver, passenger == null ? -1 : passenger, wheel);
    }

    /** A seat request (driver or passenger) on SeatClimate's scale. */
    static boolean seat(boolean driver, int request) {
        Firmware.Usm u = usm();
        return u != null && send(USM, USM_DESCRIPTOR, driver ? u.driverHeat : u.passengerHeat, request);
    }
    /**
     * One press of the warmer popup's wheel button, which turns the heater on or off: pressed, then let
     * go a moment later, as a finger on the button sends them. (IVRService's off command, which
     * Automatic Heaters' on uses, was overridden: the wheel came back on.) Sleeps 200 ms.
     */
    static boolean pressWheel() {
        Firmware.Usm u = usm();
        if (u == null || !send(USM, USM_DESCRIPTOR, u.wheelPress, 1)) return false;
        try { Thread.sleep(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        // Always let go, or the car would take the button as held.
        boolean released = send(USM, USM_DESCRIPTOR, u.wheelPress, 0);
        return released || send(USM, USM_DESCRIPTOR, u.wheelPress, 0);
    }

    private static IBinder service(String name) throws Exception {
        Method get = Class.forName("android.os.ServiceManager").getMethod("getService", String.class);
        return (IBinder) get.invoke(null, name);
    }
    private static Integer read(String name, String descriptor, int code) {
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            IBinder binder = service(name);
            if (binder == null) return null;
            data.writeInterfaceToken(descriptor);
            if (!binder.transact(code, data, reply, 0)) return null;
            reply.readException();
            return reply.readInt();
        } catch (Exception e) { return null; }
        finally { data.recycle(); reply.recycle(); }
    }
    private static boolean send(String name, String descriptor, int code, int value) {
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            IBinder binder = service(name);
            if (binder == null) return false;
            data.writeInterfaceToken(descriptor); data.writeInt(value);
            if (!binder.transact(code, data, reply, 0)) return false;
            reply.readException();
            return true;
        } catch (Exception e) { return false; }
        finally { data.recycle(); reply.recycle(); }
    }
}
