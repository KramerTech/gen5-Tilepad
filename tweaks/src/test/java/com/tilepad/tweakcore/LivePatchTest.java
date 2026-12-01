package com.tilepad.tweakcore;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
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
    @Test public void namesEachReplacedFileOnce() {
        assertNull(LivePatch.reason(Collections.<String>emptyList()));
        String one = LivePatch.reason(Arrays.asList("/system/framework/automotive-service.odex"));
        assertTrue(one, one.startsWith("Another NEMESIS package replaces automotive-service.odex through LivePatch, so Tilepad can't check it."));
        String two = LivePatch.reason(LivePatch.mountedIn(MOUNTS, "/system/framework/automotive-service.odex", "/system/app/RightScreenHome.odex"));
        assertTrue(two, two.contains("replaces automotive-service.odex and RightScreenHome.odex through LivePatch, so Tilepad can't check them."));
    }
}
