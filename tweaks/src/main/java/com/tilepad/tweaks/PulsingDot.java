package com.tilepad.tweaks;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

/**
 * A green dot that fades out and in while it's on screen. It takes ten steps a second: an animation
 * would redraw the window every frame for as long as the page is open.
 */
final class PulsingDot extends View {
    private static final int FADE_MS = 900, STEP_MS = 100;
    private final AccelerateDecelerateInterpolator curve = new AccelerateDecelerateInterpolator();
    private final Runnable step = new Runnable() { @Override public void run() {
        // By the clock, so a page drawn again carries on where the last one was.
        long at = SystemClock.uptimeMillis() % (2 * FADE_MS);
        float faded = at < FADE_MS ? at / (float) FADE_MS : 2f - at / (float) FADE_MS;
        setAlpha(1f - .75f * curve.getInterpolation(faded));
        postDelayed(this, STEP_MS);
    } };

    PulsingDot(Context context) {
        super(context);
        GradientDrawable circle = new GradientDrawable(); circle.setShape(GradientDrawable.OVAL); circle.setColor(0xff34d27b);
        setBackground(circle);
    }
    @Override public boolean hasOverlappingRendering() { return false; }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        removeCallbacks(step);
        if (visibility == VISIBLE) step.run();
    }
    @Override protected void onDetachedFromWindow() { removeCallbacks(step); super.onDetachedFromWindow(); }
}
