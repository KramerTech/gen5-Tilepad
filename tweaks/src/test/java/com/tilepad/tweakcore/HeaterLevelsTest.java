package com.tilepad.tweakcore;

import org.junit.Test;
import java.util.Arrays;
import java.util.Properties;
import static org.junit.Assert.*;

public class HeaterLevelsTest {
    private static Config config(String... pairs) {
        Config c = new Config(new Properties());
        for (int i = 0; i < pairs.length; i += 2) c.set(pairs[i], pairs[i + 1]);
        return c;
    }
    @Test public void aFreshInstallStartsAt55_50_45AndTheWheelAt55() {
        Config c = config();
        assertEquals(128, c.number("wheelAt")); assertTrue(c.checked("wheel"));
        for (String seat : new String[]{"driver", "passenger"}) {
            assertEquals(128, c.number(seat + "1At")); assertEquals(100, c.number(seat + "2At")); assertEquals(72, c.number(seat + "3At"));
        }
        for (int level = 1; level <= 3; level++) { assertTrue(c.checked("driver" + level)); assertFalse(c.checked("passenger" + level)); }
    }
    @Test public void anOldSetupKeepsItsOneThresholdAndLevelPerSeat() {
        Config c = config("threshold", "50", "driverLevel", "2", "passenger", "true", "passengerLevel", "1", "wheel", "false");
        assertEquals(50, c.number("wheelAt")); assertFalse(c.checked("wheel"));
        assertFalse(c.checked("driver1")); assertTrue(c.checked("driver2")); assertFalse(c.checked("driver3"));
        assertEquals(50, c.number("driver2At"));
        // The other levels stay in order around it, though they're off.
        assertTrue(c.number("driver1At") > c.number("driver2At")); assertTrue(c.number("driver3At") < c.number("driver2At"));
        assertTrue(c.checked("passenger1")); assertFalse(c.checked("passenger2")); assertEquals(50, c.number("passenger1At"));
        // Exactly what it did: the driver seat on Medium, the passenger on Low, both at 5.0 °C or below.
        assertEquals(2, HeaterPolicy.level(c, "driver", 5.0)); assertEquals(0, HeaterPolicy.level(c, "driver", 5.1));
        assertEquals(1, HeaterPolicy.level(c, "passenger", 5.0)); assertFalse(HeaterPolicy.wheel(c, 0));
    }
    @Test public void automaticHeatersOnWithItsOldDefaultsKeepsThem() {
        Config c = config("heaters", "true");
        assertEquals(100, c.number("wheelAt")); assertTrue(c.checked("wheel"));
        assertTrue(c.checked("driver3")); assertFalse(c.checked("driver1")); assertFalse(c.checked("driver2")); assertEquals(100, c.number("driver3At"));
        assertFalse(HeaterPolicy.any(c, "passenger"));
    }
    @Test public void savedLevelsWinOverWhatTheyCameFrom() {
        Config c = config("threshold", "50", "driverLevel", "2", "driver1", "true", "driver1At", "150");
        assertTrue(c.checked("driver1")); assertEquals(150, c.number("driver1At")); assertTrue(c.checked("driver2"));
    }
    @Test public void theStrongestLevelSwitchedOnThatTheTemperatureMeets() {
        Config c = config();
        assertEquals(0, HeaterPolicy.level(c, "driver", 12.81)); assertEquals(1, HeaterPolicy.level(c, "driver", 12.8));
        assertEquals(2, HeaterPolicy.level(c, "driver", 10.0)); assertEquals(3, HeaterPolicy.level(c, "driver", 7.2));
        c.set("driver3", "false"); assertEquals(2, HeaterPolicy.level(c, "driver", -20));
        c.set("driver2", "false"); c.set("driver1", "false"); assertEquals(0, HeaterPolicy.level(c, "driver", -20)); assertFalse(HeaterPolicy.any(c, "driver"));
        assertTrue(HeaterPolicy.wheel(c, 12.8)); assertFalse(HeaterPolicy.wheel(c, 12.9));
    }
    @Test public void movingOneLevelPushesTheOthersAlong() {
        int[] heat = {128, 100, 72};
        Config.spaced(heat, 1, 95, -6); assertEquals("[95, 89, 72]", Arrays.toString(heat));
        Config.spaced(heat, 3, 100, -6); assertEquals("[112, 106, 100]", Arrays.toString(heat));
        int[] vent = {270, 300, 320};
        Config.spaced(vent, 3, 280, 6); assertEquals("[268, 274, 280]", Arrays.toString(vent));
        Config.spaced(vent, 1, 300, 6); assertEquals("[300, 306, 312]", Arrays.toString(vent));
    }
    @Test public void heatMovedUpToTheVentilationPushesItUp() {
        int[] heat = {60, 55, 50}, vent = {75, 80, 85};
        Config.step(heat, vent, true, 1, 74, -40, 140, true);
        assertEquals("[74, 55, 50] [75, 80, 85]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        Config.step(heat, vent, true, 1, 75, -40, 140, true);
        assertEquals("[75, 55, 50] [76, 80, 85]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        // High heat moved up past everything: Medium and Low heat, then all three ventilation levels, go along.
        Config.step(heat, vent, true, 3, 82, -40, 140, true);
        assertEquals("[84, 83, 82] [85, 86, 87]", Arrays.toString(heat) + " " + Arrays.toString(vent));
    }
    @Test public void ventilationMovedDownToTheHeatPushesItDown() {
        int[] heat = {60, 55, 50}, vent = {75, 80, 85};
        Config.step(heat, vent, false, 1, 61, -40, 140, true);
        assertEquals("[60, 55, 50] [61, 80, 85]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        Config.step(heat, vent, false, 1, 60, -40, 140, true);
        assertEquals("[59, 55, 50] [60, 80, 85]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        Config.step(heat, vent, false, 2, 54, -40, 140, true);
        assertEquals("[52, 51, 50] [53, 54, 85]", Arrays.toString(heat) + " " + Arrays.toString(vent));
    }
    @Test public void apartLevelsDontMove() {
        int[] heat = {60, 55, 50}, vent = {75, 80, 85};
        Config.step(heat, vent, true, 2, 58, -40, 140, true);
        assertEquals("[60, 58, 50] [75, 80, 85]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        Config.step(heat, vent, false, 3, 90, -40, 140, true);
        assertEquals("[60, 58, 50] [75, 80, 90]", Arrays.toString(heat) + " " + Arrays.toString(vent));
    }
    @Test public void aStepStopsWhereAllSixLevelsStillFit() {
        int[] heat = {130, 120, 110}, vent = {135, 138, 140};
        Config.step(heat, vent, true, 1, 140, -40, 140, true);
        assertEquals("[137, 120, 110] [138, 139, 140]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        heat = new int[]{-30, -35, -40}; vent = new int[]{-20, 0, 20};
        Config.step(heat, vent, false, 1, -40, -40, 140, true);
        assertEquals("[-38, -39, -40] [-37, 0, 20]", Arrays.toString(heat) + " " + Arrays.toString(vent));
    }
    @Test public void aSeatWithOneKindOnlyLeavesTheOtherAlone() {
        int[] heat = {60, 55, 50}, vent = {75, 80, 85};
        Config.step(heat, vent, true, 1, 90, -40, 140, false);
        assertEquals("[90, 55, 50] [75, 80, 85]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        // Without ventilation to make room for, heat goes to the top of the range.
        Config.step(heat, vent, true, 1, 140, -40, 140, false);
        assertEquals("[140, 55, 50] [75, 80, 85]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        Config.step(heat, vent, false, 1, -40, -40, 140, false);
        assertEquals("[140, 55, 50] [-40, 80, 85]", Arrays.toString(heat) + " " + Arrays.toString(vent));
    }
    @Test public void aUnitSwitchKeepsEveryLevelInTheRange() {
        // Ventilation at 138, 139 and 140 °F rounds to 59, 59 and 60 °C: spaced from Low, High would be 61 °C.
        int[] heat = {13, 10, 7}, vent = {59, 59, 60};
        Config.fit(heat, vent, -40, 60, false);
        assertEquals("[13, 10, 7] [58, 59, 60]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        Config c = config();
        for (int i = 0; i < 3; i++) c.set("ventDriver" + (i + 1) + "At", Integer.toString(vent[i] * 10));
        // Heat at -38, -39 and -40 °F rounds to -39, -39 and -40 °C.
        heat = new int[]{-39, -39, -40}; vent = new int[]{21, 24, 27};
        Config.fit(heat, vent, -40, 60, true);
        assertEquals("[-38, -39, -40] [21, 24, 27]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        // Levels that rounding left apart stay where they are.
        heat = new int[]{13, 10, 7}; vent = new int[]{21, 24, 27};
        Config.fit(heat, vent, -40, 60, true);
        assertEquals("[13, 10, 7] [21, 24, 27]", Arrays.toString(heat) + " " + Arrays.toString(vent));
    }
    @Test public void aUnitSwitchMovesTheHeatOnlyWhenTheVentilationHasNoRoomAbove() {
        // Rounding brought Low heat onto Low ventilation: the ventilation moves up.
        int[] heat = {22, 20, 18}, vent = {22, 24, 27};
        Config.fit(heat, vent, -40, 60, true);
        assertEquals("[22, 20, 18] [23, 24, 27]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        // Heat saved at the top of the range, over its ventilation, in either unit: the heat moves down.
        heat = new int[]{60, 59, 58}; vent = new int[]{58, 59, 60};
        Config.fit(heat, vent, -40, 60, true);
        assertEquals("[57, 56, 55] [58, 59, 60]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        heat = new int[]{140, 138, 136}; vent = new int[]{136, 138, 140};
        Config.fit(heat, vent, -40, 140, true);
        assertEquals("[137, 136, 135] [138, 139, 140]", Arrays.toString(heat) + " " + Arrays.toString(vent));
        // A seat with heat only keeps its heat at the top.
        heat = new int[]{60, 59, 58}; vent = new int[]{58, 59, 60};
        Config.fit(heat, vent, -40, 60, false);
        assertEquals("[60, 59, 58] [58, 59, 60]", Arrays.toString(heat) + " " + Arrays.toString(vent));
    }
    @Test public void theNewKeysAreCheckedLikeTheOthers() {
        Config c = config("driver2At", "-50", "passenger3", "true", "ventDriver1At", "290", "ventPassenger2", "true", "wheelAt", "600");
        assertEquals(-50, c.number("driver2At")); assertTrue(c.checked("passenger3")); assertEquals(290, c.number("ventDriver1At"));
        for (String[] pair : new String[][]{{"driver1At", "601"}, {"passenger4At", "10"}, {"driver2", "yes"}, {"wheelAt", "cold"}, {"ventDriver3At", "-401"}}) {
            try { c.set(pair[0], pair[1]); fail("Accepted " + pair[0] + "=" + pair[1]); } catch (IllegalArgumentException expected) { }
        }
        for (String key : new String[]{"wheelAt", "driver1", "passenger3At"}) assertTrue(key, Config.isHeaterOption(key));
        for (String key : new String[]{"ventDriver1", "ventPassenger3At"}) assertTrue(key, Config.isVentilationOption(key));
    }
    @Test public void theWheelIsResentWhileItReadsOffUntilTwoMinutesPass() {
        // On as soon as the car reports it, even on the last check.
        assertEquals(HeaterPolicy.WheelStep.ON, HeaterPolicy.wheelStep(true, 2000, 2000));
        assertEquals(HeaterPolicy.WheelStep.ON, HeaterPolicy.wheelStep(true, 200000, 0));
        // Off: a moment for the car to answer the last request, then again (a remote start's dropped request).
        assertEquals(HeaterPolicy.WheelStep.WAIT, HeaterPolicy.wheelStep(false, 2000, 2000));
        assertEquals(HeaterPolicy.WheelStep.RESEND, HeaterPolicy.wheelStep(false, 6000, 6000));
        assertEquals(HeaterPolicy.WheelStep.WAIT, HeaterPolicy.wheelStep(false, 8000, 2000));
        // Unreadable: never resent, so a wheel turned off by hand stays off.
        assertEquals(HeaterPolicy.WheelStep.WAIT, HeaterPolicy.wheelStep(null, 60000, 60000));
        assertEquals(HeaterPolicy.WheelStep.STILL_OFF, HeaterPolicy.wheelStep(false, 120000, 6000));
        assertEquals(HeaterPolicy.WheelStep.UNREAD, HeaterPolicy.wheelStep(null, 120000, 120000));
    }
}
