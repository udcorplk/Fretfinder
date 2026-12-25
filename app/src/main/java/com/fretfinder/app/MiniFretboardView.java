package com.fretfinder.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

/**
 * A small sideways fretboard for the Home card: six strings, five frets, and the dots of one chord shape
 * (amber for fretted notes, teal rings for open strings, × for muted). Purely decorative-plus-useful.
 */
public class MiniFretboardView extends SafeView {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int[] frets;          // low E → high E; -1 muted, 0 open
    private String chord = "";

    public MiniFretboardView(Context c) { super(c); }

    public void setChord(String name) {
        chord = name == null ? "" : name;
        ChordUtils.Shape s = name == null ? null : ChordUtils.shape(name);
        frets = s == null ? null : s.frets;
        invalidate();
    }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, (int) (getResources().getDisplayMetrics().density * 64));
    }

    @Override protected void paint(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight();
        float left = 26 * d, right = w - 8 * d, top = 8 * d, bottom = h - 8 * d;
        int lo = 1;                                     // first fret shown
        if (frets != null) {
            int max = 0, min = 99;
            for (int f : frets) if (f > 0) { max = Math.max(max, f); min = Math.min(min, f); }
            if (max > 5) lo = min;
        }
        int nFrets = 5;
        float fw = (right - left) / nFrets, sg = (bottom - top) / 5f;

        // nut / position
        p.setStyle(Paint.Style.FILL);
        if (lo == 1) {
            p.setColor(0xCCB9C2FF);
            c.drawRect(left - 3 * d, top - 2 * d, left, bottom + 2 * d, p);
        } else {
            p.setColor(0xFF8E97F2);
            p.setTextSize(10 * d);
            p.setTypeface(Ui.BODY_BOLD);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(lo + "fr", left + fw / 2, bottom + 0 * d + 0.1f, p);
        }
        // frets
        p.setColor(0xFF34457F);
        p.setStrokeWidth(2 * d);
        for (int i = 1; i <= nFrets; i++) c.drawLine(left + i * fw, top - 2 * d, left + i * fw, bottom + 2 * d, p);
        // inlay dots (3rd, 5th) when the window starts at the nut
        if (lo == 1) {
            p.setColor(0x334F5BD5);
            c.drawCircle(left + 2.5f * fw, (top + bottom) / 2, 4 * d, p);
            c.drawCircle(left + 4.5f * fw, (top + bottom) / 2, 4 * d, p);
        }
        // strings: high E at the top, low E at the bottom (as you look down at the guitar)
        for (int s = 0; s < 6; s++) {
            float y = top + s * sg;
            p.setColor(0x998E97F2);
            p.setStrokeWidth((0.8f + s * 0.25f) * d);
            c.drawLine(left, y, right, y, p);
        }
        if (frets == null) return;
        for (int i = 0; i < 6; i++) {
            int f = frets[i];
            float y = top + (5 - i) * sg;               // frets[0] is low E → bottom line
            if (f < 0) {
                p.setColor(0xFF6B7189);
                p.setStrokeWidth(1.6f * d);
                float x = left - 14 * d, r = 3.2f * d;
                c.drawLine(x - r, y - r, x + r, y + r, p);
                c.drawLine(x - r, y + r, x + r, y - r, p);
            } else if (f == 0) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.8f * d);
                p.setColor(0xFF4CC4B2);
                c.drawCircle(left - 14 * d, y, 4 * d, p);
                p.setStyle(Paint.Style.FILL);
            } else {
                float x = left + (f - lo + 0.5f) * fw;
                p.setColor(0xFFE8A84C);
                c.drawCircle(x, y, 5.2f * d, p);
            }
        }
    }
}
