package com.tilepad;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.widget.HorizontalScrollView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Square tiles on horizontal pages sized to the visible area, inside a paging {@link Scroll}. Each
 * tile is in its own slot (SlotGridMath), any square with gaps allowed; tiles without one are placed
 * by {@link TileSlots}. Dots at the bottom when there's more than one page. Long-press a tile to enter
 * edit mode and drag it; in edit mode any tile drags right away, onto an empty square or swapping with
 * the tile there, every empty square holds an Add shortcut square, and there's always one more page,
 * all Add shortcut squares, to drag onto. A page left empty is dropped at once. Tapping the space
 * between squares, or {@link #setEditing(false)}, leaves edit mode.
 */
final class TileGrid extends ViewGroup {
    interface Listener {
        void onEditingChanged(boolean editing);
        /** Tiles placed or moved: each tile's slot, by spec id. */
        void onSlotsChanged(Map<String, Integer> slots);
        /** An Add shortcut square was tapped: the new shortcut goes in this slot. */
        void onAdd(int slot);
    }

    /** A dragged tile in an edge's highlight turns the page after TURN_DELAY, then again each TURN_AGAIN it stays. */
    private static final long TURN_DELAY = 500, TURN_AGAIN = 1000;

    /** The shown tiles, in slot order (the TUNE knob's order). */
    private final List<TileView> order = new ArrayList<>();
    private final Map<TileView, Integer> slots = new HashMap<>();
    /** Edit mode's Add shortcut squares, one in each empty square; not tiles, so not in {@link #order}. */
    private final List<TileView> adds = new ArrayList<>();
    private final Map<TileView, Integer> addSlots = new HashMap<>();
    private final Ui ui;
    private final int gap, minTile, maxTile, slop, into;
    private Listener listener;
    private SlotGridMath math;
    /** Where the dragged tile started and the slot it's over now. */
    private int dragFrom = -1, dragTo = -1;
    private int viewportWidth, viewportHeight, stride, knobIndex = -1;
    /** The edge a dragged tile is held at: -1 left, 1 right, 0 neither. */
    private int turning;
    private boolean editing, backgroundDown;
    private TileView dragging, pressedInEdit;
    private float touchX, touchY, downX, downY, grabX, grabY;
    /** In edit mode, a touch on a tile that moves mostly sideways sooner than this is a page swipe, not a drag. */
    private static final long SWIPE_MS = 180;
    private long downAt;
    private ValueAnimator wobble;

    TileGrid(Context context, Ui ui) {
        super(context);
        this.ui = ui;
        gap = ui.dp(16);
        minTile = ui.dp(150);
        maxTile = ui.dp(240);
        into = ui.dp(10);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClipChildren(false);
        setChildrenDrawingOrderEnabled(true);
    }

    void setListener(Listener value) { listener = value; }

    void setTiles(List<TileView> tiles) {
        removeAllViews();
        order.clear(); slots.clear();
        adds.clear(); addSlots.clear();
        order.addAll(tiles);
        for (TileView tile : order) {
            addView(tile);
            tile.setEditing(editing);
        }
        // Placed once the columns are known (onMeasure).
        math = null;
        if (knobIndex >= order.size()) knobIndex = order.size() - 1;
        applyKnob();
        requestLayout();
    }

    /** Gives every tile a slot (TileSlots) for these columns, sorts them by it, and saves any that changed. */
    private void placeTiles() {
        List<TileSpec> specs = new ArrayList<>();
        for (TileView tile : order) specs.add(tile.spec.withSlot(slots.containsKey(tile) ? slots.get(tile) : tile.spec.slot));
        Map<String, Integer> placed = TileSlots.place(specs, math.cols, math.rows);
        boolean changed = false;
        for (TileView tile : order) {
            int slot = placed.get(tile.spec.id);
            changed |= slot != tile.spec.slot;
            slots.put(tile, slot);
        }
        sortBySlot();
        if (changed && listener != null) {
            final Map<String, Integer> saved = slotMap();
            post(new Runnable() { @Override public void run() { if (listener != null) listener.onSlotsChanged(saved); } });
        }
    }

    private void sortBySlot() {
        TileView knobbed = knobIndex >= 0 && knobIndex < order.size() ? order.get(knobIndex) : null;
        Collections.sort(order, new Comparator<TileView>() {
            @Override public int compare(TileView a, TileView b) { return slots.get(a) - slots.get(b); }
        });
        if (knobbed != null) knobIndex = order.indexOf(knobbed);
    }

    private Map<String, Integer> slotMap() {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (TileView tile : order) out.put(tile.spec.id, slots.get(tile));
        return out;
    }

    List<TileView> tiles() { return order; }

    /** The visible page size tiles are sized against; set by {@link Scroll}. */
    void setViewport(int width, int height, int pageStride) {
        if (width == viewportWidth && height == viewportHeight && pageStride == stride) return;
        viewportWidth = width; viewportHeight = height; stride = pageStride;
        // Called from the parent's onMeasure: skip the measure cache, don't re-request layout.
        forceLayout();
    }

    boolean isEditing() { return editing; }

    void setEditing(boolean value) {
        if (editing == value) return;
        editing = value;
        for (TileView tile : order) tile.setEditing(value);
        if (value) startWobble(); else stopWobble();
        // Edit mode adds a page to drag onto and the Add shortcut squares; leaving it drops them.
        requestLayout();
        if (listener != null) listener.onEditingChanged(value);
    }

    /** Long-press entry point: enter edit mode and pick the tile up under the finger. */
    void beginDrag(TileView tile) {
        setEditing(true);
        if (dragging == null) startDrag(tile);
    }

    // ---- layout ----

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = viewportWidth > 0 ? viewportWidth : MeasureSpec.getSize(widthSpec);
        int height = viewportHeight > 0 ? viewportHeight : MeasureSpec.getSize(heightSpec);
        SlotGridMath full = SlotGridMath.compute(width, height, gap, minTile, maxTile, stride);
        boolean placed = math != null && math.cols == full.cols && math.rows == full.rows;
        math = full;
        if (!placed) placeTiles();
        syncAdds();
        int exact = MeasureSpec.makeMeasureSpec(math.tile, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(exact, exact);
        setMeasuredDimension(math.contentWidth(pages()), height);
    }

    /** Pages up to the last tile's, and one more while editing to drag onto. */
    int pages() {
        if (math == null) return 1;
        int last = 0;
        for (TileView tile : order) if (slots.containsKey(tile)) last = Math.max(last, math.page(slots.get(tile)));
        return last + 1 + (editing ? 1 : 0);
    }
    /** Scroll distance between pages: the page plus the host's side padding. */
    int pageStride() { return math == null ? 0 : math.stride; }
    int pageOf(int index) {
        if (math == null || index < 0 || index >= order.size() || !slots.containsKey(order.get(index))) return 0;
        return math.page(slots.get(order.get(index)));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        if (math == null) return;
        for (TileView tile : order) place(tile, preview(tile));
        layoutAdds();
    }

    /** As many Add shortcut squares as there are empty squares on the pages shown, in edit mode only. */
    private void syncAdds() {
        int wanted = editing ? Math.max(0, pages() * math.capacity() - order.size()) : 0;
        while (adds.size() > wanted) removeViewInLayout(adds.remove(adds.size() - 1));
        while (adds.size() < wanted) {
            final TileView add = TileView.add(ui);
            add.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    if (listener != null && dragging == null && addSlots.containsKey(add)) listener.onAdd(addSlots.get(add));
                }
            });
            adds.add(add);
            // Beneath the tiles, so a dragged tile passes over them.
            addViewInLayout(add, 0, generateDefaultLayoutParams(), true);
        }
    }

    /** Each Add shortcut square into an empty square, as the tiles show now (a dragged tile holds the one it's over). */
    private void layoutAdds() {
        if (adds.isEmpty() || math == null) return;
        Set<Integer> shown = new HashSet<>();
        for (TileView tile : order) shown.add(tile == dragging ? dragTo : preview(tile));
        int next = 0, end = pages() * math.capacity();
        for (int slot = 0; slot < end && next < adds.size(); slot++) {
            if (shown.contains(slot)) continue;
            TileView add = adds.get(next++);
            addSlots.put(add, slot);
            place(add, slot);
        }
    }

    private void place(View view, int slot) {
        int left = math.left(slot), top = math.top(slot);
        view.layout(left, top, left + math.tile, top + math.tile);
    }

    /** A tile's slot as it shows now: during a drag, the tile in the target square shows in the dragged one's. */
    private int preview(TileView tile) {
        int slot = slots.containsKey(tile) ? slots.get(tile) : 0;
        if (dragging != null && tile != dragging && slot == dragTo && dragTo != dragFrom) return dragFrom;
        return slot;
    }

    @Override protected int getChildDrawingOrder(int count, int i) {
        // Draw the dragged tile last so it floats above its neighbours.
        int dragged = dragging == null ? -1 : indexOfChild(dragging);
        if (dragged < 0) return i;
        if (i == count - 1) return dragged;
        return i >= dragged ? i + 1 : i;
    }

    // ---- touch ----

    @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
        touchX = ev.getX();
        touchY = ev.getY();
        if (dragging != null) {
            // The event that is intercepted never reaches onTouchEvent, so handle it here:
            // after a long-press the very next event may already be the finger lifting.
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_MOVE) updateDrag();
            else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) endDrag();
            return true;
        }
        if (!editing) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = touchX; downY = touchY; downAt = ev.getEventTime();
                pressedInEdit = tileAt(touchX, touchY);
                // The pages don't scroll until the move shows whether it's a swipe or a drag (below).
                if (pressedInEdit != null) disallowParentIntercept();
                break;
            case MotionEvent.ACTION_MOVE:
                if (pressedInEdit != null && moved()) {
                    // A quick sideways swipe turns the page, as it does outside edit mode. A press that
                    // rests a moment first, or moves up or down, picks the tile up.
                    if (ev.getEventTime() - downAt < SWIPE_MS && Math.abs(touchX - downX) > Math.abs(touchY - downY)) {
                        pressedInEdit = null;
                        ViewParent parent = getParent();
                        if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                        break;
                    }
                    startDrag(pressedInEdit);
                    updateDrag();
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                pressedInEdit = null;
                break;
        }
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent ev) {
        touchX = ev.getX();
        touchY = ev.getY();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                // Only reached when no tile took the touch: empty space.
                backgroundDown = true;
                downX = touchX; downY = touchY;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging != null) updateDrag();
                else if (backgroundDown && moved()) backgroundDown = false;
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging != null) endDrag();
                else if (backgroundDown && editing) setEditing(false);
                backgroundDown = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragging != null) endDrag();
                backgroundDown = false;
                return true;
        }
        return true;
    }

    private boolean moved() {
        return Math.abs(touchX - downX) > slop || Math.abs(touchY - downY) > slop;
    }

    private TileView tileAt(float x, float y) {
        for (TileView tile : order) {
            float left = tile.getLeft() + tile.getTranslationX(), top = tile.getTop() + tile.getTranslationY();
            if (x >= left && x < left + tile.getWidth() && y >= top && y < top + tile.getHeight()) return tile;
        }
        return null;
    }

    private void disallowParentIntercept() {
        ViewParent parent = getParent();
        if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
    }

    // ---- drag ----

    private void startDrag(TileView tile) {
        dragging = tile;
        pressedInEdit = null;
        dragFrom = dragTo = slots.containsKey(tile) ? slots.get(tile) : 0;
        tile.setPressed(false);
        tile.setRotation(0);
        grabX = touchX - (tile.getLeft() + tile.getTranslationX());
        grabY = touchY - (tile.getTop() + tile.getTranslationY());
        tile.animate().cancel();
        tile.animate().scaleX(1.07f).scaleY(1.07f).alpha(0.94f).setDuration(120).start();
        disallowParentIntercept();
        invalidate();
        redrawHost();
    }

    private void updateDrag() {
        if (dragging == null || math == null) return;
        float centerX = touchX - grabX + math.tile / 2f, centerY = touchY - grabY + math.tile / 2f;
        int to = math.slotAt(centerX, centerY, dragPages());
        if (to != dragTo) {
            // The tile that was making way goes back, and the one in the new square makes way.
            List<TileView> moving = new ArrayList<>();
            for (TileView tile : order) if (tile != dragging && (slots.get(tile) == dragTo || slots.get(tile) == to)) moving.add(tile);
            float[] oldX = new float[moving.size()], oldY = new float[moving.size()];
            for (int i = 0; i < moving.size(); i++) {
                oldX[i] = moving.get(i).getLeft() + moving.get(i).getTranslationX();
                oldY[i] = moving.get(i).getTop() + moving.get(i).getTranslationY();
            }
            dragTo = to;
            for (int i = 0; i < moving.size(); i++) {
                TileView tile = moving.get(i);
                place(tile, preview(tile));
                if (tile.getLeft() == oldX[i] && tile.getTop() == oldY[i]) continue;
                tile.animate().cancel();
                tile.setTranslationX(oldX[i] - tile.getLeft());
                tile.setTranslationY(oldY[i] - tile.getTop());
                tile.animate().translationX(0).translationY(0).setDuration(200).start();
            }
            layoutAdds();
        }
        followFinger();
        edgeTurn();
    }

    private void followFinger() {
        dragging.setTranslationX(touchX - grabX - dragging.getLeft());
        dragging.setTranslationY(touchY - grabY - dragging.getTop());
    }

    private void endDrag() {
        TileView tile = dragging;
        // An empty square takes the tile; an occupied one swaps.
        for (TileView other : order) if (other != tile && slots.get(other) == dragTo) slots.put(other, dragFrom);
        slots.put(tile, dragTo);
        boolean moved = dragTo != dragFrom;
        // A page the move left empty goes at once; the pages after it move back.
        Map<String, Integer> compact = TileSlots.compact(slotMap(), math.capacity());
        for (TileView other : order) {
            int slot = compact.get(other.spec.id);
            moved |= slot != slots.get(other);
            slots.put(other, slot);
        }
        dragging = null; dragFrom = dragTo = -1;
        turning = 0;
        removeCallbacks(turnPage);
        redrawHost();
        int x = tile.getLeft() + Math.round(tile.getTranslationX()), y = tile.getTop() + Math.round(tile.getTranslationY());
        sortBySlot();
        place(tile, slots.get(tile));
        tile.animate().cancel();
        tile.setTranslationX(x - tile.getLeft()); tile.setTranslationY(y - tile.getTop());
        tile.animate().translationX(0).translationY(0).scaleX(1f).scaleY(1f).alpha(1f).setDuration(180).start();
        invalidate();
        requestLayout();
        // Show the page the tile ended on (an emptied page before it may have gone).
        if (getParent() instanceof Scroll) ((Scroll) getParent()).showPage(math.page(slots.get(tile)));
        if (moved && listener != null) listener.onSlotsChanged(slotMap());
    }

    private final Runnable turnPage = new Runnable() {
        @Override public void run() {
            if (dragging == null || turning == 0 || !(getParent() instanceof Scroll)) return;
            Scroll scroll = (Scroll) getParent();
            scroll.turnTo(scroll.currentPage() + turning);
            postDelayed(this, TURN_AGAIN);
        }
    };

    /**
     * While a tile is dragged, each screen edge with a page beyond it is highlighted (Scroll): the gutter
     * and {@code into} of the grid. Taking the tile into it, its edge a little past the grid's or the
     * finger inside, brightens it, and the page turns after TURN_DELAY there. Another turn needs the
     * tile taken out and back, or kept there TURN_AGAIN, so the pages never run on past the one wanted. The finger needn't reach the
     * bezel, where sliding off the glass lifts it and drops the tile.
     */
    private void edgeTurn() {
        int side = 0;
        if (dragging != null && getParent() instanceof Scroll) {
            Scroll scroll = (Scroll) getParent();
            float shift = scroll.getPaddingLeft() - scroll.getScrollX();
            float x = touchX + shift, tileLeft = touchX - grabX + shift, tileRight = tileLeft + math.tile;
            float start = gridStart(scroll), end = gridEnd(scroll);
            int page = scroll.currentPage();
            if (page > 0 && (x < start + into || tileLeft < start - into / 2f)) side = -1;
            else if (page < dragPages() - 1 && (x > end - into || tileRight > end + into / 2f)) side = 1;
        }
        if (side == turning) return;
        turning = side;
        removeCallbacks(turnPage);
        if (side != 0) postDelayed(turnPage, TURN_DELAY);
        redrawHost();
    }

    /**
     * The pages the dragged tile can go to: not edit mode's blank page after the last when the tile is
     * alone on that last page, since leaving would empty it and the drop would be put back (TileSlots.compact).
     */
    int dragPages() {
        int pages = pages();
        if (dragging == null || !editing || math.page(dragFrom) != pages - 2) return pages;
        for (TileView tile : order)
            if (tile != dragging && slots.containsKey(tile) && math.page(slots.get(tile)) == pages - 2) return pages;
        return pages - 1;
    }

    boolean isDragging() { return dragging != null; }
    /** The edge the dragged tile is in: -1 left, 1 right, 0 neither. */
    int turningSide() { return turning; }
    /** How far an edge's highlight reaches into the grid. */
    int bandInto() { return into; }
    /** The page's first column's left edge and last column's right edge, on the host's screen. */
    float gridStart(View host) { return host.getPaddingLeft() + math.left(0); }
    float gridEnd(View host) { return host.getPaddingLeft() + math.left(math.cols - 1) + math.tile; }
    /** The host draws the highlights, so it's redrawn when they change. */
    private void redrawHost() {
        ViewParent parent = getParent();
        if (parent instanceof View) ((View) parent).invalidate();
    }

    /**
     * The pages slid under a still finger: the dragged tile stays under it. While a page turn slides
     * by, only the tile follows: the square under it, and the tiles making way, wait for the page to
     * settle (onTurned) instead of shuffling column by column as it passes.
     */
    void onScrolled(int dx) {
        if (dragging == null || dx == 0) return;
        touchX += dx;
        if (getParent() instanceof Scroll && ((Scroll) getParent()).turning()) followFinger();
        else updateDrag();
    }

    void onTurned() { if (dragging != null) updateDrag(); }

    // ---- edit-mode wobble ----

    private void startWobble() {
        stopWobble();
        wobble = ValueAnimator.ofFloat(0f, 1f);
        wobble.setDuration(1000);
        wobble.setRepeatCount(ValueAnimator.INFINITE);
        wobble.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animation) {
                double t = SystemClock.uptimeMillis() / 1000.0 * Math.PI * 2 * 3.2;
                for (int i = 0; i < order.size(); i++) {
                    TileView tile = order.get(i);
                    tile.setRotation(tile == dragging ? 0f : (float) (1.1 * Math.sin(t + i * 1.9)));
                }
            }
        });
        wobble.start();
    }

    private void stopWobble() {
        if (wobble != null) wobble.cancel();
        wobble = null;
        for (TileView tile : order) tile.setRotation(0f);
    }

    @Override protected void onDetachedFromWindow() {
        stopWobble();
        super.onDetachedFromWindow();
    }

    // ---- TUNE knob ----

    int knobIndex() { return knobIndex; }

    void setKnobIndex(int index) {
        knobIndex = index;
        applyKnob();
        if (index >= 0 && index < order.size() && getParent() instanceof Scroll) ((Scroll) getParent()).showPage(pageOf(index));
    }

    private void applyKnob() {
        for (int i = 0; i < order.size(); i++) order.get(i).setActivated(i == knobIndex);
    }

    /** Hosts the grid, tells it the page size before measuring, snaps to whole pages and draws the page dots. */
    static final class Scroll extends HorizontalScrollView {
        private final TileGrid grid;
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG), band = new Paint();
        private final int radius, spacing, lift;
        private boolean flung;

        Scroll(Context context, TileGrid grid, Ui ui) {
            super(context);
            this.grid = grid;
            radius = ui.dp(3); spacing = ui.dp(18); lift = ui.dp(1);
            setFillViewport(true);
            setHorizontalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
            setClipChildren(false);
            setWillNotDraw(false);
            addView(grid, new LayoutParams(-2, -1));
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            grid.setViewport(width - getPaddingLeft() - getPaddingRight(),
                MeasureSpec.getSize(heightSpec) - getPaddingTop() - getPaddingBottom(), width);
            super.onMeasure(widthSpec, heightSpec);
        }

        @Override protected void onScrollChanged(int x, int y, int oldX, int oldY) {
            super.onScrollChanged(x, y, oldX, oldY);
            grid.onScrolled(x - oldX);
            invalidate();  // the dots follow the page
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            // Fewer pages after a removal: settle on the last page that still exists. Other layouts
            // (status tiles update their text every second) must not disturb a swipe in progress.
            int last = (grid.pages() - 1) * grid.pageStride();
            if (getScrollX() > last) scrollTo(last, 0);
        }

        @Override public boolean onTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) flung = false;
            boolean handled = super.onTouchEvent(ev);
            // A fling already chose a page; a slow drag settles on the nearest one.
            if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && !flung) snap(0);
            return handled;
        }

        /** A fling moves one page in its direction rather than coasting to an arbitrary offset. */
        @Override public void fling(int velocityX) {
            flung = true;
            snap(velocityX > 0 ? 1 : -1);
        }

        /** Blue at the screen's edge, fading to nothing inside. */
        private void band(Canvas canvas, float left, float right, boolean leftEdge, boolean active) {
            int strong = Ui.alpha(Ui.ACCENT, active ? 0.55f : 0.3f), faint = Ui.alpha(Ui.ACCENT, 0f);
            band.setShader(new LinearGradient(leftEdge ? left : right, 0, leftEdge ? right : left, 0, strong, faint, Shader.TileMode.CLAMP));
            canvas.drawRect(left, 0, right, getHeight(), band);
        }

        /** A dragged tile's page turn: quicker than smoothScrollTo's, so the tile is soon over the new page. */
        private static final long TURN_MS = 160;
        private ValueAnimator turn;
        void turnTo(int page) {
            int width = grid.pageStride();
            if (width <= 0) return;
            if (turn != null) turn.cancel();
            turn = ValueAnimator.ofInt(getScrollX(), Math.max(0, Math.min(grid.pages() - 1, page)) * width).setDuration(TURN_MS);
            turn.setInterpolator(new DecelerateInterpolator());
            turn.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator animation) { scrollTo((Integer) animation.getAnimatedValue(), 0); }
            });
            turn.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (turn != animation) return;
                    turn = null;
                    grid.onTurned();
                }
            });
            turn.start();
        }
        boolean turning() { return turn != null; }

        int currentPage() {
            int width = grid.pageStride();
            return width <= 0 ? 0 : Math.round(getScrollX() / (float) width);
        }

        /** direction 0 snaps to the nearest page, otherwise one page right (1) or left (-1). */
        void snap(int direction) {
            int width = grid.pageStride();
            if (width <= 0) return;
            int x = getScrollX();
            int page = direction > 0 ? x / width + 1 : direction < 0 ? (x + width - 1) / width - 1 : Math.round(x / (float) width);
            showPage(page);
        }

        void showPage(int page) {
            int width = grid.pageStride();
            if (width <= 0) return;
            // A drop or swipe takes over from a page turn still sliding.
            if (turn != null) { ValueAnimator sliding = turn; turn = null; sliding.cancel(); }
            smoothScrollTo(Math.max(0, Math.min(grid.pages() - 1, page)) * width, 0);
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            int pages = grid.pages();
            if (pages < 2) return;
            // While a tile is dragged, the edges with a page beyond: brighter while the tile is in one.
            if (grid.isDragging()) {
                int page = currentPage();
                float x = getScrollX();
                if (page > 0) band(canvas, x, x + grid.gridStart(this) + grid.bandInto(), true, grid.turningSide() < 0);
                if (page < grid.dragPages() - 1) band(canvas, x + grid.gridEnd(this) - grid.bandInto(), x + getWidth(), false, grid.turningSide() > 0);
            }
            float cx = getScrollX() + getWidth() / 2f - (pages - 1) * spacing / 2f;
            // In the bottom padding, under the tiles, so a second page doesn't shrink them. Raised a
            // little into the grid's bottom edge, which the tiles' rounded corners leave mostly empty.
            float cy = getPaddingTop() + grid.getHeight() + getPaddingBottom() / 2f - lift;
            int current = currentPage();
            for (int i = 0; i < pages; i++) {
                dot.setColor(i == current ? Ui.ACCENT : Ui.LINE);
                canvas.drawCircle(cx + i * spacing, cy, radius, dot);
            }
        }
    }
}
