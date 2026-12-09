package com.tilepad.tweakcore;

import org.junit.Test;
import static org.junit.Assert.*;

public class SeatClimateTest {
    @Test public void statesAndRequestsShareOneScale() {
        assertEquals(2, SeatClimate.request(0, false)); assertEquals(2, SeatClimate.request(0, true));
        assertEquals(6, SeatClimate.request(1, false)); assertEquals(8, SeatClimate.request(3, false));
        assertEquals(3, SeatClimate.request(1, true)); assertEquals(5, SeatClimate.request(3, true));
        for (int level = 0; level <= 3; level++) {
            assertEquals(level, SeatClimate.level(SeatClimate.request(level, false), false));
            assertEquals(level, SeatClimate.level(SeatClimate.request(level, true), true));
        }
        // Heating reads as no ventilation, and the other way round.
        assertEquals(0, SeatClimate.level(7, true)); assertEquals(0, SeatClimate.level(4, false));
        assertTrue(SeatClimate.known(2)); assertTrue(SeatClimate.known(8)); assertFalse(SeatClimate.known(0)); assertFalse(SeatClimate.known(9));
    }
    @Test public void eachEquipmentOptionOffersThePopupsLevels() {
        assertArrayEquals(new int[]{3, 2, 1}, SeatClimate.levels(2, false)); assertArrayEquals(new int[0], SeatClimate.levels(2, true));
        assertArrayEquals(new int[]{3, 1}, SeatClimate.levels(1, false)); assertArrayEquals(new int[]{3, 1}, SeatClimate.levels(3, true));
        assertArrayEquals(new int[]{3, 2, 1}, SeatClimate.levels(6, true)); assertArrayEquals(new int[]{3, 2, 1}, SeatClimate.levels(6, false));
        assertArrayEquals(new int[0], SeatClimate.levels(0, false));
    }
    @Test public void aPressStepsDownFromTheStrongestLikeTheCarsButton() {
        int[] three = {3, 2, 1}, two = {3, 1};
        assertEquals(3, SeatClimate.next(three, 0)); assertEquals(2, SeatClimate.next(three, 3));
        assertEquals(1, SeatClimate.next(three, 2)); assertEquals(0, SeatClimate.next(three, 1));
        assertEquals(1, SeatClimate.next(two, 3)); assertEquals(0, SeatClimate.next(two, 1));
        // Medium on a two-level seat (set some other way) starts over at High.
        assertEquals(3, SeatClimate.next(two, 2));
    }
    @Test public void theWheelReadsTheIndicatorItsSwitchNames() {
        // On the IONIQ 5: SWInf 1, Step1 1 while it heats, 0 once off.
        assertEquals(Boolean.TRUE, SeatClimate.wheelOn(1, 1, 1)); assertEquals(Boolean.FALSE, SeatClimate.wheelOn(1, 0, 1));
        assertEquals(Boolean.TRUE, SeatClimate.wheelOn(2, 0, 2)); assertNull(SeatClimate.wheelOn(1, 2, 0));
        assertNull(SeatClimate.wheelOn(0, 1, 1));
    }
}
