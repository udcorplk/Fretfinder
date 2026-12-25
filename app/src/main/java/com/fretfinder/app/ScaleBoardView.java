package com.fretfinder.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * A window of the neck showing a scale or arpeggio as coloured note circles (one colour per note letter),
 * with the note being played lit up and pulsing. High E on top, like tab.
 */
public class ScaleBoardView extends SafeView {

    public interface OnNoteTapListener { void onTap(int index); }

    /** One colour per note letter: C red, D orange, E yellow, F green, G teal, A blue, B violet. */
    static final int[] LETTER = {0xFFD9574F, 0xFFE0893A, 0xFFD8B43A, 0xFF4FA36B, 0xFF3B9DB0, 0xFF5470D8, 0xFF9670D4};
    private static final String LETTERS = "CDEFGAB";

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp;

    private List<ScaleTheory.Pos> notes = new ArrayList<ScaleTheory.Pos>();
    private int rootPc = -1, current = -1;
    private boolean flats;
    private int firstFret = 0, lastFret = 5;
    private float pulse = 0f, pop = 1f;
    private ValueAnimator pulseAnim, popAnim;
    private OnNoteTapListener listener;

    // geometry
    private float left, top, right, bottom, openW, cellW, rowH;

    public ScaleBoardView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        text.setTypeface(Ui.DISPLAY_BOLD);
        text.setTextAlign(Paint.Align.CENTER);
    }

    public void setOnNoteTapListener(OnNoteTapListener l) { listener = l; }

    public void setNotes(List<ScaleTheory.Pos> n, int rootPc, boolean flats) {
        notes = n == null ? new ArrayList<ScaleTheory.Pos>() : n;
        this.rootPc = rootPc;
        this.flats = flats;
        current = -1;
        int lo = 99, hi = 0;
        for (ScaleTheory.Pos q : notes) { lo = Math.min(lo, q.fret); hi = Math.max(hi, q.fret); }
        if (lo == 99) { lo = 0; hi = 5; }
        // near the nut show the open strings; higher up, start the window on the lowest note
        firstFret = lo <= 1 ? 0 : lo;
        lastFret = firstFret == 0 ? Math.max(hi, 5) : Math.max(hi, firstFret + 4);
        requestLayout();
        invalidate();
    }

    /** Lights up the note at this index (in the ascending list); -1 for none. */
    public void setCurrent(int index) {
        current = index;
        if (popAnim != null) popAnim.cancel();
        popAnim = ValueAnimator.ofFloat(0.6f, 1f);
        popAnim.setDuration(220);
        popAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) { pop = (Float) a.getAnimatedValue(); invalidate(); }
        });
        popAnim.start();
        if (pulseAnim == null) {
            pulseAnim = ValueAnimator.ofFloat(0f, 1f);
            pulseAnim.setDuration(1100);
            pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator a) { pulse = (Float) a.getAnimatedValue(); invalidate(); }
            });
            pulseAnim.start();
        }
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (pulseAnim != null) { pulseAnim.cancel(); pulseAnim = null; }
        if (popAnim != null) popAnim.cancel();
    }

    public static int colorFor(int pc, boolean flats) {
        String n = (flats ? Notes.FLATS : Notes.SHARPS)[pc];
        int c = LETTER[LETTERS.indexOf(n.charAt(0))];
        if (n.length() == 1) return c;
        // sharps and flats: the letter's colour, a little deeper
        return blend(c, 0xFF1A1D2A, 0.28f);
    }

    static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }

    public static String label(int pc, boolean flats) {
        return (flats ? Notes.FLATS : Notes.SHARPS)[pc].replace("#", "♯").replace("b", "♭");
    }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, Math.round(dp * 232));
    }

    private int columns() { return lastFret - Math.max(firstFret, 1) + 1; }

    private float colX(int fret) {
        if (fret == 0) return left + openW / 2f;
        int first = Math.max(firstFret, 1);
        return left + openW + cellW * (fret - first + 0.5f);
    }

    private float rowY(int s) { return top + rowH * (5 - s + 0.5f); }

    @Override protected void paint(Canvas c) {
        float w = getWidth(), h = getHeight();
        left = 8 * dp; right = w - 8 * dp;
        top = 30 * dp; bottom = h - 26 * dp;
        openW = firstFret == 0 ? 30 * dp : 0;
        cellW = (right - left - openW) / columns();
        rowH = (bottom - top) / 6f;
        float boardL = left + openW, boardT = top + rowH * 0.5f, boardB = bottom - rowH * 0.5f;

        // panel
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF141823);
        r.set(left - 4 * dp, top - 6 * dp, right + 4 * dp, bottom + 6 * dp);
        c.drawRoundRect(r, 16 * dp, 16 * dp, p);

        // fret numbers over each column
        text.setTypeface(Ui.BODY_BOLD);
        text.setTextSize(12 * dp);
        text.setColor(Ui.TEXT_DIM);
        for (int f = Math.max(firstFret, 1); f <= lastFret; f++) c.drawText(String.valueOf(f), colX(f), 18 * dp, text);
        if (firstFret == 0) c.drawText("0", colX(0), 18 * dp, text);

        // fret wires
        p.setColor(0xFF3A404E);
        p.setStrokeWidth(2f * dp);
        for (int i = 0; i <= columns(); i++) {
            float x = boardL + cellW * i;
            c.drawLine(x, boardT, x, boardB, p);
        }
        // nut
        if (firstFret == 0) {
            p.setColor(0xFFE9E1CF);
            r.set(boardL - 4 * dp, boardT - 2 * dp, boardL + 2 * dp, boardB + 2 * dp);
            c.drawRoundRect(r, 2 * dp, 2 * dp, p);
        }
        // strings: thicker towards the low E
        for (int s = 0; s < 6; s++) {
            p.setColor(0xFF8F95A3);
            p.setStrokeWidth((0.9f + (5 - s) * 0.3f) * dp);
            float y = rowY(s);
            c.drawLine(firstFret == 0 ? left + 4 * dp : boardL, y, right, y, p);
        }
        // inlay dots under the board
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF3A404E);
        for (int f = Math.max(firstFret, 1); f <= lastFret; f++) {
            float y = bottom + 14 * dp;
            if (f % 12 == 0) {
                c.drawCircle(colX(f) - 5 * dp, y, 3 * dp, p);
                c.drawCircle(colX(f) + 5 * dp, y, 3 * dp, p);
            } else if (f % 12 == 3 || f % 12 == 5 || f % 12 == 7 || f % 12 == 9) c.drawCircle(colX(f), y, 3 * dp, p);
        }

        // notes
        float rad = Math.min(cellW * 0.36f, rowH * 0.46f);
        text.setTypeface(Ui.DISPLAY_BOLD);
        for (int i = 0; i < notes.size(); i++) {
            if (i == current) continue;
            drawNote(c, notes.get(i), rad, false);
        }
        if (current >= 0 && current < notes.size()) drawNote(c, notes.get(current), rad, true);
    }

    private void drawNote(Canvas c, ScaleTheory.Pos q, float rad, boolean lit) {
        float x = colX(q.fret), y = rowY(q.string);
        int col = colorFor(q.pc, flats);
        p.setStyle(Paint.Style.FILL);
        if (lit) {
            // soft glow and an expanding ring
            p.setColor((col & 0x00FFFFFF) | 0x55000000);
            c.drawCircle(x, y, rad * (1.55f + 0.1f * pulse), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * dp);
            p.setColor((col & 0x00FFFFFF) | (Math.round(200 * (1 - pulse)) << 24));
            c.drawCircle(x, y, rad * (1.2f + 0.9f * pulse), p);
            p.setStyle(Paint.Style.FILL);
        }
        float rr = lit ? rad * (1.12f + 0.12f * (1 - pop)) : rad;
        p.setColor(lit ? col : (current >= 0 ? blend(col, 0xFF141823, 0.18f) : col));
        c.drawCircle(x, y, rr, p);
        if (q.pc == rootPc) { // root: white ring
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f * dp);
            p.setColor(0xFFF3F5FB);
            c.drawCircle(x, y, rr - 1.1f * dp, p);
            p.setStyle(Paint.Style.FILL);
        }
        String l = label(q.pc, flats);
        text.setTextSize((l.length() > 1 ? 0.78f : 0.95f) * rr);
        text.setColor(0xFF10121A);
        if (luminance(col) < 0.42f) text.setColor(0xFFF8F9FC);
        Paint.FontMetrics fm = text.getFontMetrics();
        c.drawText(l, x, y - (fm.ascent + fm.descent) / 2f, text);
    }

    static float luminance(int c) {
        return (0.299f * ((c >> 16) & 255) + 0.587f * ((c >> 8) & 255) + 0.114f * (c & 255)) / 255f;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() != MotionEvent.ACTION_UP || listener == null) return super.onTouchEvent(e);
        float best = Float.MAX_VALUE;
        int idx = -1;
        for (int i = 0; i < notes.size(); i++) {
            ScaleTheory.Pos q = notes.get(i);
            float dx = colX(q.fret) - e.getX(), dy = rowY(q.string) - e.getY();
            float d = dx * dx + dy * dy;
            if (d < best) { best = d; idx = i; }
        }
        float lim = Math.max(cellW, rowH) * 0.75f;
        if (idx >= 0 && best < lim * lim) { listener.onTap(idx); performClick(); }
        return true;
    }

    @Override public boolean performClick() { return super.performClick(); }
}
