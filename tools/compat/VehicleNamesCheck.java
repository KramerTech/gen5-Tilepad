package com.tilepad.tweakcore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

/** tools/compat/vehicle_names.sh: VehicleNames on each captured /system, for every feature. */
public class VehicleNamesCheck {
    public static void main(String[] dirs) throws Exception {
        java.util.List<String> features = VehicleNames.FEATURES;
        int bad = 0;
        for (String dir : dirs) {
            Map<String, DexIndex> files = new HashMap<>();
            for (String name : VehicleNames.FILES) {
                Path p = Paths.get(dir, "system/framework", name + ".odex");
                if (Files.isRegularFile(p)) files.put(name, DexIndex.of(Files.readAllBytes(p)));
            }
            if (!files.containsKey("automotive")) continue;
            VehicleNames.Source source = VehicleNames.of(files);
            StringBuilder line = new StringBuilder(Paths.get(dir).getFileName().toString()).append(":");
            for (String feature : features) {
                VehicleNames.Verdict v = VehicleNames.check(source, feature);
                if (v.result != VehicleNames.Result.VERIFIED) { bad++; line.append(" ").append(feature).append("=").append(v.reason); }
            }
            Firmware.Usm usm = VehicleNames.usm(source);
            // Where Firmware.java lists this image, the names must give its table's codes exactly.
            Firmware.Usm listed = Firmware.usm(com.tilepad.tweakcore.Files.hash(Paths.get(dir, "system/framework/automotive.odex").toFile()),
                com.tilepad.tweakcore.Files.hash(Paths.get(dir, "system/framework/automotive-service.odex").toFile()));
            if (listed != null && usm != null) {
                int[] a = {listed.driverHeat, listed.passengerHeat, listed.driverFitted, listed.passengerFitted, listed.wheelFitted, listed.driverState,
                    listed.passengerState, listed.wheelInf, listed.wheelStep1, listed.wheelStep2, listed.wheelPress, listed.unitGet, listed.unitSet};
                int[] b = {usm.driverHeat, usm.passengerHeat, usm.driverFitted, usm.passengerFitted, usm.wheelFitted, usm.driverState,
                    usm.passengerState, usm.wheelInf, usm.wheelStep1, usm.wheelStep2, usm.wheelPress, usm.unitGet, usm.unitSet};
                if (!java.util.Arrays.equals(a, b)) { bad++; line.append(" DIFFERS from the listed table"); }
                else line.append(" =listed");
            }
            line.append(usm == null ? " usm=none" : String.format(" ok (seat 0x%x, unit 0x%x)", usm.driverHeat, usm.unitGet));
            System.out.println(line);
        }
        System.exit(bad == 0 ? 0 : 1);
    }
}
