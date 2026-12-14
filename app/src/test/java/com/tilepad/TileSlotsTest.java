package com.tilepad;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class TileSlotsTest {
    private static TileSpec sc(String name) { return TileSpec.shortcut("com.example/." + name, true, null); }
    private static List<TileSpec> fresh() {
        List<TileSpec> tiles = new ArrayList<>();
        for (TileSpec.Kind kind : TileSpec.CORE) tiles.add(TileSpec.core(kind));
        return tiles;
    }
    @Test public void aLayoutFromBeforeSlotsComesBackWhereItWas() {
        List<TileSpec> tiles = fresh();
        for (int i = 0; i < 8; i++) tiles.add(6, sc("app" + i));
        Map<String, Integer> s = TileSlots.place(tiles, 6, 2);
        // The system block: Wi-Fi, ADB, Nemesis Manager over Tweaks, Precondition, Reboot.
        assertEquals(0, (int) s.get("core:wifi")); assertEquals(1, (int) s.get("core:adb")); assertEquals(2, (int) s.get("core:nemesis"));
        assertEquals(6, (int) s.get("core:tweaks")); assertEquals(7, (int) s.get("core:precondition")); assertEquals(8, (int) s.get("core:reboot"));
        // Then the old order beside it, three across, then the next page; a new system tile
        // (Charge Port, the seat tiles) is just another tile there.
        List<Integer> rest = new ArrayList<>();
        for (TileSpec tile : tiles) if (!Arrays.asList(TileSpec.BLOCK).contains(tile.kind)) rest.add(s.get(tile.id));
        assertEquals(Arrays.asList(3, 4, 5, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20), rest);
    }
    @Test public void withoutPreconditionTheBlockClosesUpAsItAlwaysDid() {
        List<TileSpec> tiles = fresh();
        tiles.removeIf(t -> t.kind == TileSpec.Kind.PRECONDITION);
        Map<String, Integer> s = TileSlots.place(tiles, 6, 2);
        assertEquals(6, (int) s.get("core:tweaks")); assertEquals(7, (int) s.get("core:reboot"));
        assertEquals(3, (int) s.get("core:chargeport")); assertEquals(11, (int) s.get("core:ventpassenger"));
    }
    @Test public void placedTilesStayPutWithGapsAndOneShownAgainTakesTheFirstFreeSquare() {
        List<TileSpec> tiles = new ArrayList<>();
        tiles.add(TileSpec.core(TileSpec.Kind.WIFI).withSlot(17));
        tiles.add(TileSpec.core(TileSpec.Kind.TWEAKS).withSlot(4));
        tiles.add(sc("a").withSlot(3));
        tiles.add(sc("b"));
        Map<String, Integer> s = TileSlots.place(tiles, 6, 2);
        assertEquals(17, (int) s.get("core:wifi")); assertEquals(4, (int) s.get("core:tweaks")); assertEquals(3, (int) s.get("sc:com.example/.a"));
        assertEquals(0, (int) s.get("sc:com.example/.b"));
        // With page one full, the first hole on a later page, not after the last tile.
        List<TileSpec> full = new ArrayList<>();
        for (int i = 0; i < 12; i++) full.add(sc("p" + i).withSlot(i));
        full.add(sc("late").withSlot(15));
        full.add(TileSpec.core(TileSpec.Kind.WIFI));
        assertEquals(12, (int) TileSlots.place(full, 6, 2).get("core:wifi"));
    }
    @Test public void twoTilesNeverShareASquare() {
        List<TileSpec> tiles = Arrays.asList(sc("a").withSlot(3), sc("b").withSlot(3));
        Map<String, Integer> s = TileSlots.place(tiles, 6, 2);
        assertEquals(3, (int) s.get("sc:com.example/.a")); assertNotEquals(3, (int) s.get("sc:com.example/.b"));
    }
    @Test public void aNarrowScreenFillsRowByRow() {
        Map<String, Integer> s = TileSlots.place(fresh(), 3, 1);
        assertEquals(0, (int) s.get("core:wifi")); assertEquals(11, (int) s.get("core:ventpassenger"));
    }
    @Test public void anEmptyPageIsDroppedAndThePagesAfterItMoveBack() {
        List<TileSpec> tiles = Arrays.asList(TileSpec.core(TileSpec.Kind.TWEAKS).withSlot(4), sc("a").withSlot(30), sc("b").withSlot(50));
        Map<String, Integer> s = TileSlots.place(tiles, 6, 2);
        // Pages 0, 2 and 4 of 12 squares: 2 and 4 become 1 and 2, each square on its page unchanged.
        assertEquals(4, (int) s.get("core:tweaks")); assertEquals(18, (int) s.get("sc:com.example/.a")); assertEquals(26, (int) s.get("sc:com.example/.b"));
        Map<String, Integer> first = new LinkedHashMap<>();
        first.put("x", 13); first.put("y", 23);
        assertEquals("{x=1, y=11}", TileSlots.compact(first, 12).toString());
    }
}
