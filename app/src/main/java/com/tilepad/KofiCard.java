package com.tilepad;

import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The Support Tilepad popup: the Ko-fi QR code beside a short note. Entirely offline: a bundled QR
 * image, with no browser, network or payment code. Hiding the tile asks once, with two choices.
 */
final class KofiCard extends LinearLayout {
    static final String URL = "ko-fi.com/kramertech";
    static final String NOTE = "Countless hours have gone into developing, testing, supporting, and enhancing Tilepad.\n\n"
        + "If it has improved your drives, please consider making a small donation to support my work 🙂";

    static final class Choice {
        final String label, detail;
        final int fill;
        final Runnable run;
        Choice(String label, String detail, int fill, Runnable run) { this.label = label; this.detail = detail; this.fill = fill; this.run = run; }
    }

    private final Ui ui;
    private final LinearLayout buttons;

    KofiCard(Ui ui, String titleText) {
        super(ui.context);
        this.ui = ui;
        // Two columns: the QR code the card's full height on the left; the title, the note and the
        // buttons (bottom right) on the right, stretched to the same height.
        setOrientation(HORIZONTAL);
        setPadding(ui.dp(26), ui.dp(26), ui.dp(28), ui.dp(26));

        LinearLayout qr = ui.column();
        qr.setGravity(Gravity.CENTER_HORIZONTAL);
        qr.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(10));
        Ui.background(qr, ui.rounded(0xffffffff, 16));
        ImageView code = image(R.drawable.kofi_qr);
        code.setContentDescription("QR code for https://" + URL);
        qr.addView(code, new LayoutParams(ui.dp(224), ui.dp(224)));
        TextView link = ui.text(URL, 15, 0xff344054, false);
        link.setGravity(Gravity.CENTER);
        LayoutParams lp = new LayoutParams(-1, -2);
        lp.topMargin = ui.dp(6);
        qr.addView(link, lp);
        addView(qr, new LayoutParams(-2, -2));

        // Wide enough for two lines a paragraph, or the buttons if they're wider; the note fills it.
        LinearLayout right = ui.column();
        right.setMinimumWidth(ui.dp(440));
        LayoutParams rcp = new LayoutParams(-2, -1);
        rcp.leftMargin = ui.dp(32);
        addView(right, rcp);

        LinearLayout top = ui.row();
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout badge = new FrameLayout(ui.context);
        Ui.background(badge, ui.circle(Ui.alpha(Ui.AMBER, 0.16f)));
        badge.addView(ui.glyph(Glyph.Kind.COFFEE, Ui.AMBER, 32), new FrameLayout.LayoutParams(ui.dp(32), ui.dp(32), Gravity.CENTER));
        top.addView(badge, new LayoutParams(ui.dp(54), ui.dp(54)));
        // As wide as the note or the buttons, wrapping to a second line past that.
        TextView title = ui.text(titleText, 24, Ui.TEXT, true);
        title.setMaxLines(2);
        LayoutParams tp = new LayoutParams(0, -2, 1f);
        tp.leftMargin = ui.dp(16);
        top.addView(title, tp);
        right.addView(top, new LayoutParams(-1, -2));

        // The note's paragraphs, two lines each, from the top; the buttons stay at the bottom.
        LinearLayout note = ui.column();
        String[] paragraphs = NOTE.split("\n\n");
        for (int i = 0; i < paragraphs.length; i++) {
            TextView paragraph = ui.text("", 18, Ui.TEXT, false);
            paragraph.setText(withSmile(paragraphs[i]));
            paragraph.setLineSpacing(0, 1.15f);
            LayoutParams pp = new LayoutParams(-1, -2);
            if (i > 0) pp.topMargin = ui.dp(12);
            note.addView(paragraph, pp);
        }
        LayoutParams np = new LayoutParams(-1, 0, 1f);
        np.topMargin = ui.dp(16);
        right.addView(note, np);

        buttons = ui.row();
        LayoutParams rp = new LayoutParams(-2, -2);
        rp.topMargin = ui.dp(26);
        rp.gravity = Gravity.RIGHT;
        right.addView(buttons, rp);
    }

    /**
     * The buttons, each a label and an optional line under it; returns their views for the TUNE knob.
     * One sits at the bottom right; two start at the note's left edge.
     */
    List<View> setChoices(Choice... choices) {
        buttons.removeAllViews();
        ((LayoutParams) buttons.getLayoutParams()).gravity = choices.length > 1 ? Gravity.LEFT : Gravity.RIGHT;
        List<View> views = new ArrayList<>();
        for (final Choice c : choices) {
            LinearLayout b = ui.column();
            b.setGravity(Gravity.CENTER);
            b.setPadding(ui.dp(26), ui.dp(10), ui.dp(26), ui.dp(10));
            b.setMinimumWidth(ui.dp(150));
            b.setMinimumHeight(ui.dp(60));
            boolean plain = c.fill == Ui.SURFACE;
            Ui.background(b, ui.pressable(plain ? c.fill : Ui.solid(c.fill),
                plain ? Ui.SURFACE_PRESSED : Ui.solidPressed(c.fill, Ui.alpha(c.fill, 0.75f)), 28));
            b.addView(ui.text(c.label, 19, Ui.TEXT, true), new LayoutParams(-2, -2));
            if (c.detail != null) {
                TextView detail = ui.text(c.detail, 15, Ui.alpha(Ui.TEXT, 0.8f), false);
                LayoutParams dp = new LayoutParams(-2, -2);
                dp.topMargin = ui.dp(4);
                b.addView(detail, dp);
            }
            b.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { c.run.run(); } });
            LayoutParams p = new LayoutParams(-2, -2);
            if (!views.isEmpty()) p.leftMargin = ui.dp(14);
            buttons.addView(b, p);
            views.add(b);
        }
        return views;
    }

    /** The smile drawn as a glyph: KitKat's system font has no emoji. */
    private CharSequence withSmile(String text) {
        android.text.SpannableString out = new android.text.SpannableString(text);
        String smile = "🙂";
        int at = text.indexOf(smile);
        if (at >= 0) {
            out.setSpan(new GlyphSpan(new Glyph(Glyph.Kind.SMILE, Ui.AMBER, ui.dp(19)), ui.dp(19)),
                at, at + smile.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return out;
    }

    /** A glyph in a line of text, centered on the letters, that leaves the line's height alone (an ImageSpan grows it). */
    private static final class GlyphSpan extends android.text.style.ReplacementSpan {
        private final Glyph glyph;
        private final int size;
        GlyphSpan(Glyph glyph, int size) { this.glyph = glyph; this.size = size; glyph.setBounds(0, 0, size, size); }
        @Override public int getSize(android.graphics.Paint paint, CharSequence text, int start, int end, android.graphics.Paint.FontMetricsInt fm) {
            return size;
        }
        @Override public void draw(android.graphics.Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom,
                android.graphics.Paint paint) {
            android.graphics.Paint.FontMetricsInt m = paint.getFontMetricsInt();
            canvas.save();
            canvas.translate(x, y + (m.ascent + m.descent) / 2f - size / 2f);
            glyph.draw(canvas);
            canvas.restore();
        }
    }

    private ImageView image(int id) {
        ImageView v = new ImageView(ui.context);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setImageResource(id);
        return v;
    }
}
