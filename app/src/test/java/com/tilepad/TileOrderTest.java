package com.tilepad;

import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class TileOrderTest {
    private static String ids(List<TileSpec> tiles) {
        StringBuilder out = new StringBuilder();
        for (TileSpec t : tiles) out.append(t.id).append(' ');
        return out.toString().trim();
    }

    @Test public void freshInstallHasEveryCoreTileInDefaultOrder() {
        assertEquals("core:wifi core:adb core:precondition core:tweaks core:nemesis core:reboot core:chargeport core:heatdriver core:heatpassenger core:heatwheel core:ventdriver core:ventpassenger core:kofi",
            ids(TileOrder.parse(null)));
        assertEquals(ids(TileOrder.parse(null)), ids(TileOrder.parse("garbage")));
        // In their default squares: the system block on the left, seat heat on the right, vents on page two.
        List<TileSpec> fresh = TileOrder.parse(null);
        assertEquals(0, TileOrder.find(fresh, "core:adb").slot); assertEquals(1, TileOrder.find(fresh, "core:wifi").slot);
        assertEquals(4, TileOrder.find(fresh, "core:heatwheel").slot); assertEquals(11, TileOrder.find(fresh, "core:heatpassenger").slot);
        assertEquals(12, TileOrder.find(fresh, "core:ventdriver").slot); assertEquals(13, TileOrder.find(fresh, "core:ventpassenger").slot);
        assertEquals(5, TileOrder.find(fresh, "core:kofi").slot);
        java.util.Set<Integer> squares = new java.util.HashSet<>();
        for (TileSpec tile : fresh) assertTrue(tile.id, squares.add(tile.slot));
    }

    @Test public void roundTripKeepsOrderLabelsAndLauncherFlag() {
        List<TileSpec> tiles = TileOrder.add(TileOrder.parse(null),
            TileSpec.shortcut("com.mnsoft.navi/.NaviApp", true, "My\tnav\\map\nx"));
        assertEquals("sc:com.mnsoft.navi/.NaviApp", tiles.get(13).id);
        tiles = TileOrder.move(tiles, 13, 0);
        List<TileSpec> back = TileOrder.parse(TileOrder.serialize(tiles));
        assertEquals(ids(tiles), ids(back));
        assertEquals("My\tnav\\map\nx", back.get(0).label);
        assertTrue(back.get(0).launcher);
        assertEquals("com.mnsoft.navi/.NaviApp", back.get(0).component);
    }

    @Test public void slotsRoundTripAndALayoutFromBeforeSlotsIsUnplaced() {
        List<TileSpec> tiles = TileOrder.withSlots(TileOrder.parse(null), java.util.Collections.singletonMap("core:wifi", 17));
        List<TileSpec> back = TileOrder.parse(TileOrder.serialize(tiles));
        assertEquals(17, TileOrder.find(back, "core:wifi").slot); assertEquals(0, TileOrder.find(back, "core:adb").slot);
        for (TileSpec tile : TileOrder.parse("tiles/1\nWIFI\t\t0\t\nSHORTCUT\ta/.A\t1\tx\n")) assertEquals(-1, tile.slot);
        assertEquals(-1, TileOrder.find(TileOrder.parse("tiles/2\nWIFI\t\t0\t\tjunk\n"), "core:wifi").slot);
    }

    @Test public void onlyShortcutsAndSystemTilesWithASettingCanBeRemovedOrHidden() {
        assertTrue(TileSpec.shortcut("a/.A", false, null).removable());
        assertTrue(TileSpec.core(TileSpec.Kind.WIFI).removable()); assertTrue(TileSpec.core(TileSpec.Kind.REBOOT).removable());
        assertFalse(TileSpec.core(TileSpec.Kind.TWEAKS).removable()); assertFalse(TileSpec.core(TileSpec.Kind.ADD).removable());
        for (TileSpec.Kind kind : TileSpec.CORE) assertNotEquals(TileSpec.Kind.ADD, kind);
    }

    @Test public void supportTilepadJoinsALayoutTopRightWhenFreeElseAtTheEnd() {
        // A 2.2 layout: every other system tile in its default square, nothing in the top right.
        assertEquals(5, TileOrder.find(TileOrder.parse(TileOrder.serialize(withoutKofi(TileOrder.parse(null)))), "core:kofi").slot);
        // A shortcut there already: Ko-fi goes after the last tile, and the shortcut keeps its square.
        List<TileSpec> taken = TileOrder.add(withoutKofi(TileOrder.parse(null)), TileSpec.shortcut("a/.A", false, null).withSlot(5));
        taken = TileOrder.add(taken, TileSpec.shortcut("b/.B", false, null).withSlot(20));
        List<TileSpec> back = TileOrder.parse(TileOrder.serialize(taken));
        assertEquals(5, TileOrder.find(back, "sc:a/.A").slot);
        assertEquals(21, TileOrder.find(back, "core:kofi").slot);
        // A list from before slots: the grid places everything, Ko-fi included.
        assertEquals(-1, TileOrder.find(TileOrder.parse("tiles/1\nWIFI\t\t0\t\n"), "core:kofi").slot);
        // Once saved, it stays where it was put, hidden (-1) included.
        List<TileSpec> hidden = TileOrder.withSlots(TileOrder.parse(null), java.util.Collections.singletonMap("core:kofi", -1));
        assertEquals(-1, TileOrder.find(TileOrder.parse(TileOrder.serialize(hidden)), "core:kofi").slot);
    }

    /** A saved list without the Ko-fi tile, as Tilepad 2.2 wrote it. */
    private static List<TileSpec> withoutKofi(List<TileSpec> tiles) {
        List<TileSpec> out = new java.util.ArrayList<>();
        for (TileSpec t : tiles) if (t.kind != TileSpec.Kind.KOFI) out.add(t);
        return out;
    }

    @Test public void aNewShortcutKeepsTheSquareItWasPickedFrom() {
        List<TileSpec> tiles = TileOrder.add(TileOrder.parse(null), TileSpec.shortcut("a/.A", false, null).withSlot(23));
        assertEquals(23, TileOrder.find(tiles, "sc:a/.A").slot);
        assertEquals(14, TileOrder.add(tiles, TileSpec.shortcut("a/.A", false, "dup").withSlot(5)).size());
        assertEquals(23, TileOrder.find(TileOrder.parse(TileOrder.serialize(tiles)), "sc:a/.A").slot);
    }

    @Test public void theOldAddShortcutTileIsDropped() {
        List<TileSpec> tiles = TileOrder.parse("tiles/2\nADD\t\t0\t\t4\nSHORTCUT\ta/.A\t1\t\t5\n");
        assertEquals(0, countKind(tiles, TileSpec.Kind.ADD));
        assertEquals(5, TileOrder.find(tiles, "sc:a/.A").slot);
    }

    @Test public void coreTilesCannotBeRemovedOrRenamed() {
        List<TileSpec> tiles = TileOrder.parse(null);
        assertEquals(13, TileOrder.remove(tiles, "core:reboot").size());
        assertNull(TileOrder.rename(tiles, "core:wifi", "Net").get(0).label);
        tiles = TileOrder.add(tiles, TileSpec.shortcut("a/.A", false, null));
        assertEquals("Mine", TileOrder.find(TileOrder.rename(tiles, "sc:a/.A", " Mine "), "sc:a/.A").label);
        assertNull(TileOrder.find(TileOrder.rename(tiles, "sc:a/.A", "  "), "sc:a/.A").label);
        assertEquals(13, TileOrder.remove(tiles, "sc:a/.A").size());
    }

    @Test public void missingCoreTilesComeBackAndDuplicatesAndJunkAreDropped() {
        String stored = "tiles/1\nSHORTCUT\ta/.A\t0\t\nREBOOT\t\t0\t\nSHORTCUT\ta/.A\t1\tx\nBOGUS\t\t0\t\n"
            + "SHORTCUT\tnoslash\t0\t\nWIFI\t\t0\n";
        List<TileSpec> tiles = TileOrder.parse(stored);
        assertEquals("core:wifi core:adb core:precondition core:tweaks core:nemesis sc:a/.A core:chargeport core:heatdriver core:heatpassenger core:heatwheel core:ventdriver core:ventpassenger core:kofi core:reboot", ids(tiles));
        assertEquals("tiles/2\n", TileOrder.serialize(java.util.Collections.<TileSpec>emptyList()));
        for (TileSpec.Kind kind : TileSpec.CORE) assertEquals(1, countKind(tiles, kind));
    }

    @Test public void existingInstallsGetTheAdbTileBeforePreconditioning() {
        String stored = "tiles/1\nWIFI\t\t0\t\nPRECONDITION\t\t0\t\nNEMESIS\t\t0\t\nCAR_HOME\t\t0\t\n"
            + "REBOOT\t\t0\t\nADD\t\t0\t\n";
        assertEquals("core:wifi core:adb core:precondition core:tweaks core:nemesis core:reboot core:chargeport core:heatdriver core:heatpassenger core:heatwheel core:ventdriver core:ventpassenger core:kofi",
            ids(TileOrder.parse(stored)));
    }

    @Test public void reorderFollowsDragOrderAndKeepsUnknownTiles() {
        List<TileSpec> tiles = TileOrder.parse(null);
        List<TileSpec> out = TileOrder.reorder(tiles, Arrays.asList("core:reboot", "core:wifi", "nope"));
        assertEquals("core:reboot core:wifi core:adb core:precondition core:tweaks core:nemesis core:chargeport core:heatdriver core:heatpassenger core:heatwheel core:ventdriver core:ventpassenger core:kofi", ids(out));
    }

    @Test public void existingCustomLayoutGetsTweaksAfterPreconditionWithoutLosingShortcuts() {
        String stored = "tiles/1\nADD\t\t0\t\nSHORTCUT\tx/.A\t1\tMine\nREBOOT\t\t0\t\n"
            + "WIFI\t\t0\t\nADB\t\t0\t\nNEMESIS\t\t0\t\nCAR_HOME\t\t0\t\nPRECONDITION\t\t0\t\n";
        List<TileSpec> tiles = TileOrder.parse(stored);
        assertEquals("sc:x/.A core:reboot core:wifi core:adb core:nemesis core:precondition core:chargeport core:heatdriver core:heatpassenger core:heatwheel core:ventdriver core:ventpassenger core:kofi core:tweaks", ids(tiles));
        assertEquals("Mine", tiles.get(0).label);
        assertEquals(tiles.size(), TileOrder.remove(tiles, "core:tweaks").size());
    }

    private static int countKind(List<TileSpec> tiles, TileSpec.Kind kind) {
        int n = 0;
        for (TileSpec t : tiles) if (t.kind == kind) n++;
        return n;
    }
}
