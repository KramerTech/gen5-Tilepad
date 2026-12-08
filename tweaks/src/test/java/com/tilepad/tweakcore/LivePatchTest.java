package com.tilepad.tweakcore;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.Test;

public class LivePatchTest {
    // ccNC for Gen5W on NEMESIS 1.17 (issues 59 and 61): its outputs on /data, bind-mounted over the stock files.
    private static final String MOUNTS = "rootfs / rootfs ro,relatime 0 0\n"
        + "/dev/block/mmcblk0p5 /system ext4 ro,relatime,data=ordered 0 0\n"
        + "/dev/block/mmcblk0p8 /data ext4 rw,nosuid,nodev,noatime 0 0\n"
        + "/dev/block/mmcblk0p8 /system/framework/automotive-service.odex ext4 ro,nosuid,nodev,noatime 0 0\n"
        + "/dev/block/mmcblk0p8 /system/app/RightScreenHome.odex ext4 ro,nosuid,nodev,noatime 0 0\n";
    @Test public void findsTheFilesWithAMountOfTheirOwn() {
        assertEquals(Arrays.asList("/system/framework/automotive-service.odex"),
            LivePatch.mountedIn(MOUNTS, "/system/framework/automotive.odex", "/system/framework/automotive-service.odex"));
        assertEquals(Arrays.asList("/system/app/RightScreenHome.odex"), LivePatch.mountedIn(MOUNTS, "/system/app/RightScreenHome.odex"));
        // /system itself is a mount, but not of the file.
        assertTrue(LivePatch.mountedIn(MOUNTS, "/system/priv-app/SystemUI.odex").isEmpty());
        assertTrue(LivePatch.mountedIn("", "/system/app/RightScreenHome.odex").isEmpty());
    }
    @Test public void readsWhatLivePatchShowsFromItsStatus() {
        String status = "wrapper=1 safe=0\n/system/priv-app/SystemUI.odex mounted\n/system/app/RightScreenHome.odex farmed\n"
            + "/system/usr/keylayout/daudio_x_base.kl unmounted\n/system/app/Tilepad.apk farmed\n";
        assertEquals(new java.util.HashSet<>(Arrays.asList("/system/priv-app/SystemUI.odex", "/system/app/RightScreenHome.odex", "/system/app/Tilepad.apk")),
            LivePatch.outputsIn(status));
        // A copy that isn't shown now (stepped aside, before a restart) still has its stock file.
        assertTrue(LivePatch.targetsIn(status).contains("/system/usr/keylayout/daudio_x_base.kl"));
        assertEquals(4, LivePatch.targetsIn(status).size());
    }
}
