package com.tilepad;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where each shown tile goes. A tile keeps its slot; two tiles never share one (the first listed keeps
 * it). A tile without one among tiles that have theirs (a system tile shown again, or one that lost a
 * shared square) takes the first free square: page one's top row from the left, and on. A layout
 * saved before slots, where no tile has one, comes back exactly as Tilepad always laid it out: system
 * tiles into the block on the left of page one, in the order present (TileSpec.BLOCK); anything else
 * into the first free square beside the block, then on later pages, then any hole left in the block.
 * A page left with no tiles is dropped and the pages after it move back one.
 */
final class TileSlots {
    /** Columns the system block takes on page one. */
    static final int BLOCK_COLS = 3;

    static Map<String, Integer> place(List<TileSpec> tiles, int cols, int rows) {
        Map<String, Integer> out = new LinkedHashMap<>();
        Set<Integer> taken = new HashSet<>();
        List<TileSpec> unplaced = new ArrayList<>();
        for (TileSpec tile : tiles) {
            if (tile.slot >= 0 && taken.add(tile.slot)) out.put(tile.id, tile.slot);
            else unplaced.add(tile);
        }
        if (unplaced.size() < tiles.size()) {
            for (TileSpec tile : unplaced) {
                int slot = 0;
                while (taken.contains(slot)) slot++;
                taken.add(slot);
                out.put(tile.id, slot);
            }
            return compact(out, cols * rows);
        }
        boolean block = cols > BLOCK_COLS && rows >= 2;
        if (block) {
            int index = 0;
            for (TileSpec.Kind kind : TileSpec.BLOCK) {
                TileSpec present = null;
                for (TileSpec tile : tiles) if (tile.kind == kind) present = tile;
                if (present == null) continue;
                int slot = index / BLOCK_COLS * cols + index % BLOCK_COLS;
                index++;
                if (unplaced.contains(present) && taken.add(slot)) { out.put(present.id, slot); unplaced.remove(present); }
            }
        }
        for (TileSpec tile : unplaced) {
            int slot = firstFree(taken, cols, rows, block);
            taken.add(slot);
            out.put(tile.id, slot);
        }
        return compact(out, cols * rows);
    }

    /** The same slots with every empty page before the last tile's taken out: later pages move back. */
    static Map<String, Integer> compact(Map<String, Integer> slots, int capacity) {
        Set<Integer> used = new HashSet<>();
        for (int slot : slots.values()) used.add(slot / capacity);
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : slots.entrySet()) {
            int page = entry.getValue() / capacity, empty = 0;
            for (int before = 0; before < page; before++) if (!used.contains(before)) empty++;
            out.put(entry.getKey(), entry.getValue() - empty * capacity);
        }
        return out;
    }

    static int firstFree(Set<Integer> taken, int cols, int rows, boolean block) {
        int capacity = cols * rows;
        if (!block) {
            for (int slot = 0; ; slot++) if (!taken.contains(slot)) return slot;
        }
        for (int row = 0; row < rows; row++)
            for (int col = BLOCK_COLS; col < cols; col++) if (!taken.contains(row * cols + col)) return row * cols + col;
        int last = 0;
        for (int slot : taken) last = Math.max(last, slot);
        for (int slot = capacity; slot <= last + capacity; slot++) if (!taken.contains(slot)) return slot;
        for (int row = 0; row < rows; row++)
            for (int col = 0; col < BLOCK_COLS; col++) if (!taken.contains(row * cols + col)) return row * cols + col;
        return last + 1;
    }

    private TileSlots() { }
}
