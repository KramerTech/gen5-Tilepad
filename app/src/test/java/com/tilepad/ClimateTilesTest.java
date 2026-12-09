package com.tilepad;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.tilepad.TileSpec.Kind.*;

public class ClimateTilesTest {
    @Test public void onlyWhatTheCarHasShowsAndNothingBeforeItsRead() {
        ClimateTiles ioniq5 = new ClimateTiles(2, 2, 1); // heated front seats (three levels), heated wheel
        assertTrue(ioniq5.shows(HEAT_DRIVER)); assertTrue(ioniq5.shows(HEAT_PASSENGER)); assertTrue(ioniq5.shows(HEAT_WHEEL));
        assertFalse(ioniq5.shows(VENT_DRIVER)); assertFalse(ioniq5.shows(VENT_PASSENGER));
        assertTrue(ioniq5.shows(WIFI));
        ClimateTiles none = ClimateTiles.unknown();
        for (TileSpec.Kind k : new TileSpec.Kind[]{HEAT_DRIVER, HEAT_PASSENGER, HEAT_WHEEL, VENT_DRIVER, VENT_PASSENGER}) assertFalse(none.shows(k));
        assertTrue(new ClimateTiles(6, 0, 0).shows(VENT_DRIVER)); assertFalse(new ClimateTiles(6, 0, 0).shows(HEAT_PASSENGER));
    }
    @Test public void theEquipmentIsKeptBetweenLaunches() {
        assertEquals("2,2,1", ClimateTiles.parse(new ClimateTiles(2, 2, 1).save()).save());
        assertEquals("-1,-1,-1", ClimateTiles.parse("").save()); assertEquals("-1,-1,-1", ClimateTiles.parse("x,1").save());
    }
    @Test public void eachTileShowsItsOwnModeOfTheSeat() {
        ClimateTiles.State s = new ClimateTiles.State(6, 4, true); // driver heat Low, passenger vent Medium
        assertEquals(1, ClimateTiles.level(HEAT_DRIVER, s)); assertEquals(0, ClimateTiles.level(VENT_DRIVER, s));
        assertEquals(0, ClimateTiles.level(HEAT_PASSENGER, s)); assertEquals(2, ClimateTiles.level(VENT_PASSENGER, s));
        assertEquals(1, ClimateTiles.level(HEAT_WHEEL, s));
        assertEquals(-1, ClimateTiles.level(HEAT_DRIVER, new ClimateTiles.State(0, 2, null)));
        assertEquals(-1, ClimateTiles.level(HEAT_WHEEL, new ClimateTiles.State(2, 2, null)));
        assertEquals(-1, ClimateTiles.level(HEAT_DRIVER, null));
    }
    @Test public void pressesStepLikeThePopupAndShowAtOnce() {
        ClimateTiles car = new ClimateTiles(6, 6, 1);
        ClimateTiles.State s = new ClimateTiles.State(2, 2, false);
        int level = car.next(HEAT_DRIVER, ClimateTiles.level(HEAT_DRIVER, s));
        assertEquals(3, level);
        s = ClimateTiles.after(HEAT_DRIVER, level, s);
        assertEquals(8, s.driver); assertEquals(2, s.passenger);
        // Venting a seat that heats starts ventilation at its strongest, and the heat tile then reads off.
        level = car.next(VENT_DRIVER, ClimateTiles.level(VENT_DRIVER, s));
        s = ClimateTiles.after(VENT_DRIVER, level, s);
        assertEquals(5, s.driver); assertEquals(0, ClimateTiles.level(HEAT_DRIVER, s));
        assertEquals(1, car.next(HEAT_WHEEL, 0)); assertEquals(0, car.next(HEAT_WHEEL, 1));
        assertEquals(Boolean.FALSE, ClimateTiles.after(HEAT_WHEEL, 0, s).wheel);
        // Unknown counts as off.
        assertEquals(3, car.next(HEAT_PASSENGER, -1));
    }
}
