package com.tilepad;

/**
 * Horizontal pages of square tiles in which every square is a slot: row-major on each page, pages one
 * after another (slot = page × rows × cols + row × cols + col). A tile can be in any slot, with gaps
 * before it. Rows and columns come from {@link GridMath}; pages are {@code stride} apart, at least the
 * page width, so the host's side padding is part of the stride and a neighbouring page never shows in it.
 */
final class SlotGridMath {
    final int tile, gap, rows, cols, pageWidth, stride;
    private final int left;

    private SlotGridMath(int tile, int gap, int rows, int cols, int pageWidth, int stride, int left) {
        this.tile = tile; this.gap = gap; this.rows = rows; this.cols = cols;
        this.pageWidth = pageWidth; this.stride = Math.max(pageWidth, stride); this.left = left;
    }

    static SlotGridMath compute(int width, int height, int gap, int minTile, int maxTile, int stride) {
        GridMath g = GridMath.compute(width, height, gap, minTile, maxTile);
        return new SlotGridMath(g.tile, gap, g.rows, g.cols, Math.max(1, width), stride, g.offsetX);
    }

    /** The same rows and columns in a shorter height (room for the page dots): smaller tiles, the same slots. */
    SlotGridMath within(int height) {
        int t = Math.max(1, Math.min(tile, (Math.max(1, height) - gap * (rows - 1)) / rows));
        int used = cols * t + (cols - 1) * gap;
        return new SlotGridMath(t, gap, rows, cols, pageWidth, stride, Math.max(0, (pageWidth - used) / 2));
    }

    int capacity() { return rows * cols; }
    int page(int slot) { return slot / capacity(); }
    int left(int slot) { return page(slot) * stride + left + slot % capacity() % cols * (tile + gap); }
    int top(int slot) { return slot % capacity() / cols * (tile + gap); }
    int contentWidth(int pages) { return (Math.max(1, pages) - 1) * stride + pageWidth; }
    int contentHeight() { return rows * tile + (rows - 1) * gap; }

    /** The slot nearest a point (grid-local, e.g. a dragged tile's center), on one of {@code pages} pages. */
    int slotAt(float x, float y, int pages) {
        int page = Math.max(0, Math.min(Math.max(1, pages) - 1, (int) Math.floor((x + (stride - pageWidth) / 2f) / stride)));
        float local = x - page * stride;
        int col = Math.max(0, Math.min(cols - 1, Math.round((local - left - tile / 2f) / (tile + gap))));
        int row = Math.max(0, Math.min(rows - 1, (int) Math.floor((y + gap / 2f) / (tile + gap))));
        return page * capacity() + row * cols + col;
    }
}
