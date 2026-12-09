package com.tilepad;

import org.junit.Test;
import static org.junit.Assert.*;

public class SlotGridMathTest {
    /** The head unit's grid viewport and page stride. */
    private static SlotGridMath car() { return SlotGridMath.compute(1192, 388, 16, 150, 240, 1280); }

    @Test public void theCarHasSixColumnsOfTwoRows() {
        SlotGridMath m = car();
        assertEquals(2, m.rows); assertEquals(6, m.cols); assertEquals(12, m.capacity());
        assertEquals(185, m.tile);
    }
    @Test public void slotsAreRowMajorOnEachPageAndPagesFollowEachOther() {
        SlotGridMath m = car();
        assertEquals(m.left(0), m.left(6)); assertEquals(0, m.top(0)); assertEquals(m.tile + m.gap, m.top(6));
        assertEquals(m.left(0) + 3 * (m.tile + m.gap), m.left(3));
        assertEquals(1, m.page(12)); assertEquals(m.left(0) + 1280, m.left(12)); assertEquals(0, m.top(12));
    }
    @Test public void anyPointFindsItsSquareEvenAnEmptyOne() {
        SlotGridMath m = car();
        for (int slot : new int[]{0, 5, 7, 11, 12, 23})
            assertEquals(slot, m.slotAt(m.left(slot) + m.tile / 2f, m.top(slot) + m.tile / 2f, 2));
        // Past the last page: the last page's nearest square.
        assertEquals(11, m.slotAt(m.left(11) + 1280 * 3, m.top(11) + m.tile / 2f, 1));
    }
    @Test public void roomForPageDotsKeepsEverySlot() {
        SlotGridMath full = car(), dots = full.within(388 - 28);
        assertEquals(full.rows, dots.rows); assertEquals(full.cols, dots.cols);
        assertTrue(dots.tile < full.tile);
        assertEquals(1, dots.page(12));
    }
}
