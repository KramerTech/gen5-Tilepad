package com.tilepad.tweakcore;

import org.junit.Test;
import java.util.Properties;
import static org.junit.Assert.*;

public class VentilationPolicyTest {
    private static Config config(String... pairs) {
        Config c = new Config(new Properties());
        for (int i = 0; i < pairs.length; i += 2) c.set(pairs[i], pairs[i + 1]);
        return c;
    }
    @Test public void defaultsAreOffWithItsOwnThresholdsSeatsAndUnit() {
        Config c = config();
        assertFalse(c.enabled("ventilation"));
        assertEquals(270, c.number("ventLow")); assertEquals(300, c.number("ventMedium")); assertEquals(320, c.number("ventHigh"));
        assertTrue(c.checked("ventDriver")); assertFalse(c.checked("ventPassenger")); assertEquals("F", c.get("ventUnits"));
        for (String[] pair : new String[][]{{"ventLow", "-401"}, {"ventMedium", "601"}, {"ventHigh", "601"}, {"ventLow", "warm"}, {"ventUnits", "K"},
            {"ventDriver", "1"}, {"ventPassenger", "yes"}, {"ventilation", "1"}}) {
            try { c.set(pair[0], pair[1]); fail("Accepted " + pair[0] + "=" + pair[1]); } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void theHighestThresholdReachedPicksTheLevel() {
        assertEquals(0, VentilationPolicy.level(26.99, 270, 300, 320));
        assertEquals(1, VentilationPolicy.level(27.0, 270, 300, 320));
        assertEquals(1, VentilationPolicy.level(29.99, 270, 300, 320));
        assertEquals(2, VentilationPolicy.level(30.0, 270, 300, 320));
        assertEquals(2, VentilationPolicy.level(31.99, 270, 300, 320));
        assertEquals(3, VentilationPolicy.level(32.0, 270, 300, 320));
        assertEquals(3, VentilationPolicy.level(45.0, 270, 300, 320));
        // Equal thresholds: the highest level whose threshold is reached.
        assertEquals(3, VentilationPolicy.level(30.0, 300, 300, 300));
        // Before per-seat thresholds were saved: the shared ones, for each seat switched on.
        Config c = config("ventLow", "250", "ventMedium", "280", "ventHigh", "350", "ventPassenger", "true");
        for (String seat : new String[]{"driver", "passenger"}) {
            assertEquals(0, VentilationPolicy.level(c, seat, 24.9)); assertEquals(1, VentilationPolicy.level(c, seat, 25.0));
            assertEquals(2, VentilationPolicy.level(c, seat, 28.0)); assertEquals(3, VentilationPolicy.level(c, seat, 35.0));
        }
        // Each seat on its own: its own thresholds, and only the levels switched on.
        c.set("ventPassenger3", "false"); c.set("ventPassenger2At", "260");
        assertEquals(2, VentilationPolicy.level(c, "passenger", 35.0)); assertEquals(3, VentilationPolicy.level(c, "driver", 35.0));
        assertEquals(2, VentilationPolicy.level(c, "passenger", 26.0));
    }
    @Test public void levelsMapToTheVentilationRequestsNotTheHeatOnes() {
        assertEquals(3, VentilationPolicy.seatRequest(1)); assertEquals(4, VentilationPolicy.seatRequest(2)); assertEquals(5, VentilationPolicy.seatRequest(3));
        for (int level = 1; level <= 3; level++) for (int heat = 1; heat <= 3; heat++) assertNotEquals(HeaterPolicy.seatRequest(heat), VentilationPolicy.seatRequest(level));
        assertEquals("1 Low", VentilationPolicy.levelName(1)); assertEquals("2 Medium", VentilationPolicy.levelName(2)); assertEquals("3 High", VentilationPolicy.levelName(3));
        for (int level : new int[]{0, 4}) {
            try { VentilationPolicy.seatRequest(level); fail(); } catch (IllegalArgumentException expected) { }
            try { VentilationPolicy.levelName(level); fail(); } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void onlyASeatReportedAsVentilatedIsVentilated() {
        assertFalse(VentilationPolicy.ventilated(0)); assertFalse(VentilationPolicy.ventilated(1)); assertFalse(VentilationPolicy.ventilated(2));
        assertTrue(VentilationPolicy.ventilated(6));
    }
    @Test public void heatingWinsWhenTheThresholdsOverlap() {
        // Heaters at or below 28.0 °C, ventilation from 27.0 °C: both are met between the two.
        Config c = config("heaters", "true", "ventilation", "true", "threshold", "280");
        assertTrue(VentilationPolicy.heatingWins(c, "driver", 27.5)); assertEquals(0, VentilationPolicy.level(c, "driver", 27.5));
        assertTrue(VentilationPolicy.heatingWins(c, "driver", 28.0)); assertEquals(0, VentilationPolicy.level(c, "driver", 28.0));
        assertFalse(VentilationPolicy.heatingWins(c, "driver", 28.01)); assertEquals(1, VentilationPolicy.level(c, "driver", 28.01));
        assertEquals(3, VentilationPolicy.level(c, "driver", 33.0));
        // Per seat: the passenger seat isn't heated here (off by default), so it may be ventilated.
        c.set("ventPassenger1", "true");
        assertFalse(VentilationPolicy.heatingWins(c, "passenger", 27.5)); assertEquals(1, VentilationPolicy.level(c, "passenger", 27.5));
        // With Automatic Heaters off, its thresholds mean nothing here.
        c.set("heaters", "false");
        assertFalse(VentilationPolicy.heatingWins(c, "driver", 27.5)); assertEquals(1, VentilationPolicy.level(c, "driver", 27.5));
    }
    @Test public void theDefaultThresholdsNeverOverlap() {
        // A fresh install's and an old setup's (Automatic Heaters on with its old defaults).
        for (Config c : new Config[]{config("ventilation", "true", "passenger1", "true"), config("heaters", "true", "ventilation", "true", "passenger", "true")}) {
            c.set("ventPassenger", "true");
            for (String seat : new String[]{"driver", "passenger"}) for (double t = -40; t <= 60; t += 0.5)
                assertFalse(seat + " " + t, HeaterPolicy.level(c, seat, t) > 0 && VentilationPolicy.level(t, c.number("ventLow"), c.number("ventMedium"), c.number("ventHigh")) > 0);
        }
    }
    @Test public void theTwoTweaksKeepSeparateSettings() {
        Config c = config("ventilation", "true", "ventUnits", "C", "ventDriver", "false", "ventPassenger", "true", "ventLow", "200");
        // Automatic Heaters' own settings stay at their defaults.
        assertFalse(c.enabled("heaters")); assertEquals(100, c.number("threshold")); assertEquals("F", c.get("units"));
        assertTrue(c.checked("driver")); assertFalse(c.checked("passenger")); assertTrue(c.checked("wheel"));
        Config h = config("heaters", "true", "units", "C", "driver", "false", "passenger", "true", "threshold", "50");
        assertFalse(h.enabled("ventilation")); assertEquals("F", h.get("ventUnits"));
        assertTrue(h.checked("ventDriver")); assertFalse(h.checked("ventPassenger")); assertEquals(270, h.number("ventLow"));
        for (String key : Config.VENTILATION_OPTIONS) { assertFalse(key, Config.isHeaterOption(key)); assertTrue(key, Config.isVentilationOption(key)); }
        for (String key : Config.HEATER_OPTIONS) assertFalse(key, Config.isVentilationOption(key));
    }
    @Test public void settingsAndVehicleCheckFollowItsOwnChanges() {
        Config before = config("heaters", "true");
        Config next = new Config((Properties) before.values.clone());
        next.set("ventHigh", "330"); assertFalse(next.sameSettings(before)); assertFalse(next.needsVehicleCheck(before)); assertFalse(next.staticChanged(before));
        next.set("ventilation", "true"); assertTrue(next.needsVehicleCheck(before)); assertFalse(next.staticChanged(before));
        Config on = new Config((Properties) next.values.clone());
        on.set("ventPassenger", "true"); assertFalse(on.needsVehicleCheck(next));
        on.set("ventilation", "false"); assertFalse(on.needsVehicleCheck(next));
        Config defaults = config("ventLow", "270", "ventMedium", "300", "ventHigh", "320", "ventUnits", "F", "ventDriver", "true", "ventPassenger", "false", "ventilation", "false");
        assertTrue(defaults.sameSettings(config()));
    }
}
