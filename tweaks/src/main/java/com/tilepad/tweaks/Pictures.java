package com.tilepad.tweaks;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.widget.ImageView;
import java.util.*;
import java.util.concurrent.Executor;

/**
 * Another app's own pictures, each cropped to what it draws. They're full-screen art, slow to decode
 * and crop, so that runs in the background: a view stays empty until its picture is ready, and one
 * shown before is there at once. Used on the main thread; only load() runs on the background one.
 */
final class Pictures {
    private final Context context;
    private final String app;
    private final Executor background;
    private final Handler main;
    /** By name, for the current day or night art; null where this firmware has no such picture. */
    private final Map<String, Bitmap> ready = new HashMap<>();
    /** The pictures being loaded, and the views waiting for each. */
    private final Map<String, List<ImageView>> waiting = new HashMap<>();
    /** Counts clear() calls: a picture asked for before the last one isn't kept. */
    private int round;
    /** The app's resources, opened with the first picture of a round; only on the background thread. */
    private Resources resources;
    private int resourcesRound;

    Pictures(Context context, String app, Executor background, Handler main) {
        this.context = context; this.app = app; this.background = background; this.main = main;
    }

    /** Shows picture name in view: now if it's ready, else as soon as it is. */
    void show(final String name, ImageView view) {
        if (ready.containsKey(name)) { set(view, ready.get(name)); return; }
        List<ImageView> views = waiting.get(name);
        if (views != null) { views.add(view); return; }
        waiting.put(name, new ArrayList<>(Collections.singletonList(view)));
        final int asked = round;
        background.execute(new Runnable() { @Override public void run() {
            final Bitmap picture = load(name, asked);
            main.post(new Runnable() { @Override public void run() {
                if (asked != round) return;
                ready.put(name, picture);
                for (ImageView v : waiting.remove(name)) set(v, picture);
            } });
        } });
    }

    /** The page is being drawn again: its old views no longer wait. What's loading is still kept. */
    void forgetViews() { for (List<ImageView> views : waiting.values()) views.clear(); }

    /** Day or night changed, which can have its own pictures, or the screen is closed: what's loading isn't kept. */
    void clear() { round++; ready.clear(); waiting.clear(); }

    private static void set(ImageView view, Bitmap picture) { if (picture != null) view.setImageBitmap(picture); }

    private Bitmap load(String name, int asked) {
        try {
            if (resources == null || resourcesRound != asked) {
                resources = context.getPackageManager().getResourcesForApplication(app);
                resourcesRound = asked;
            }
            int id = resources.getIdentifier(name, "drawable", app);
            Drawable d = id == 0 ? null : resources.getDrawable(id);
            return d instanceof BitmapDrawable ? cropped(((BitmapDrawable) d).getBitmap()) : null;
        } catch (Exception missing) { return null; }
    }
    private static Bitmap cropped(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(), left = w, top = h, right = -1, bottom = -1;
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            b.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) if ((row[x] >>> 24) > 8) { left = Math.min(left, x); right = Math.max(right, x); top = Math.min(top, y); bottom = y; }
        }
        return right < 0 ? b : Bitmap.createBitmap(b, left, top, right - left + 1, bottom - top + 1);
    }
}
