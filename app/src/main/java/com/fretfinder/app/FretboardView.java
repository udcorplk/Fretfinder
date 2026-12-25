package com.fretfinder.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

import java.util.Random;

/** Draws a modern, glossy guitar neck (high E on top, like tab) and handles taps. */
public class FretboardView extends SafeView {

    public interface OnPositionTapListener {
        /** stringIndex: 0 = low E ... 5 = high E. */
        void onTap(int stringIndex, int fret, int midi);
    }

    public static final int NUM_FRETS = 15;
    private static final int[] INLAYS = {3, 5, 7, 9, 15};

    // Marker palettes: {light, dark, glow}
    // ASCEND Way colors: amber = tapped, indigo = highlighted note, teal = heard by the microphone
    static final int[] TAP = {0xFFF6CD8A, 0xFFB36A0B, 0x66E8A84C};
    static final int[] HIGHLIGHT = {0xFFB9BEF8, 0xFF4F5BD5, 0x598E97F2};
    static final int[] DETECT = {0xFF9BE8DC, 0xFF0E7F71, 0x664CC4B2};
    static final int[] DETECT_OTHER = {0xFF3E9A8E, 0xFF0B5A51, 0x00000000};
    static final int[] LABEL = {0xFF323A55, 0xFF1E2230, 0x00000000};
    static final int[] ROOT_OTHER = {0xFF9A6A2A, 0xFF6B4510, 0x00000000};
    static final int[] WRONG = {0xFFF4B3CB, 0xFFB0466F, 0x66EA86AD};

    private final int[] tuning = Notes.STANDARD_TUNING;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();
    private final float dp;

    private int frets = NUM_FRETS;
    private boolean chordMode = false;
    private int[] chordPcs = new int[0];
    private int chordRoot = -1;
    private int[] chordShape = null;

    // practice marks: {string, fret, kind} with kind 0 = question (indigo "?"), 1 = right (teal), 2 = wrong (rose)
    private int[][] marks = null;
    private String[] markLabels = null;
    private boolean tapMarker = true;

    private OnPositionTapListener listener;
    private boolean flats, showAllLabels;
    private int tapString = -1, tapFret = -1;
    private int highlightPitchClass = -1;
    private int detectedMidi = -1;

    private float tapAnim = 1f;   // 0 → 1 pop-in of the tapped marker
    private float pulse = 0f;     // looping 0 → 1 for the detected-note ring
    private ValueAnimator tapAnimator, pulseAnimator;

    // geometry
    private float left, top, right, bottom, openW, cellW, rowH, nutX, radius;
    private float[] grainY;
    private int[] grainA;

    public FretboardView(Context ctx) {
        super(ctx);
        dp = ctx.getResources().getDisplayMetrics().density;
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Ui.BODY_BOLD);
    }

    public void setOnPositionTapListener(OnPositionTapListener l) { listener = l; }
    public void setFretCount(int n) { frets = n; requestLayout(); invalidate(); }

    public int fretCount() { return frets; }

    /** Practice marks drawn on top of everything; pass null to clear. */
    public void setMarks(int[][] m, String[] labels) { marks = m; markLabels = labels; invalidate(); }

    /** Turn off the amber "you tapped here" marker (the practice screen draws its own feedback). */
    public void setTapMarker(boolean on) { tapMarker = on; }

    /**
     * Chord view: every position of every chord note is shown; the playable shape
     * (frets low E → high E, -1 = muted) is drawn full size, the root in amber.
     */
    public void setChord(int[] pcs, int root, int[] shape) {
        chordMode = true;
        chordPcs = pcs;
        chordRoot = root;
        chordShape = shape;
        invalidate();
    }

    private boolean isChordTone(int pc) {
        for (int x : chordPcs) if (x == pc) return true;
        return false;
    }
    public void setFlats(boolean f) { flats = f; invalidate(); }
    public void setShowAllLabels(boolean s) { showAllLabels = s; invalidate(); }
    public void setHighlightPitchClass(int pc) { highlightPitchClass = pc; invalidate(); }
    public void clearTap() { tapString = -1; tapFret = -1; invalidate(); }

    public void setDetectedMidi(int midi) {
        if (midi == detectedMidi) return;
        detectedMidi = midi;
        if (midi >= 0 && pulseAnimator == null) {
            pulseAnimator = ValueAnimator.ofFloat(0f, 1f);
            pulseAnimator.setDuration(1100);
            pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator a) {
                    pulse = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            pulseAnimator.start();
        } else if (midi < 0 && pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        float labelW = 30 * dp, fretNumH = 24 * dp, pad = 8 * dp;
        left = labelW;
        top = pad;
        right = w - pad;
        bottom = h - fretNumH;
        cellW = (right - left) / (frets + 0.8f);
        openW = cellW * 0.8f;
        nutX = left + openW;
        rowH = (bottom - top) / tuning.length;
        radius = 14 * dp;

        // fixed wood-grain pattern
        Random r = new Random(11);
        int n = Math.max(0, (int) ((bottom - top) / (2.2f * dp)));
        grainY = new float[n];
        grainA = new int[n];
        for (int i = 0; i < n; i++) {
            grainY[i] = top + r.nextFloat() * (bottom - top);
            grainA[i] = 6 + r.nextInt(16);
        }
    }

    private float rowY(int s) { return top + rowH * (tuning.length - 1 - s + 0.5f); }

    private float cellX(int fret) {
        return fret == 0 ? left + openW / 2f : nutX + cellW * (fret - 0.5f);
    }

    @Override
    protected void paint(Canvas c) {
        if (cellW <= 0 || rowH <= 0) return;      // no room for a neck (mid-resize)
        drawNeck(c);
        drawStrings(c);
        drawFretNumbers(c);
        drawMarkers(c);
        drawMutes(c);
    }

    private void drawNeck(Canvas c) {
        p.reset();
        p.setAntiAlias(true);
        p.setStyle(Paint.Style.FILL);
        // open-string area (fret 0): a quiet panel left of the nut, so the nut reads as the start of the board
        rect.set(left + 2 * dp, top, nutX - 2 * dp, bottom);
        p.setShader(null);
        p.setColor(0xFF141826);
        c.drawRoundRect(rect, 10 * dp, 10 * dp, p);
        // soft drop shadow under the neck
        rect.set(nutX - 4 * dp, top + 6 * dp, right, bottom + 6 * dp);
        p.setShader(null);
        p.setColor(0x55000000);
        c.drawRoundRect(rect, radius, radius, p);

        // ebony board
        rect.set(nutX - 4 * dp, top, right, bottom);
        p.setShader(new LinearGradient(0, top, 0, bottom,
                new int[]{0xFF2B2420, 0xFF1C1714, 0xFF241D19}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, radius, radius, p);
        p.setShader(null);

        c.save();
        clip.reset();
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
        c.clipPath(clip);

        // grain
        p.setStrokeWidth(1 * dp);
        for (int i = 0; i < grainY.length; i++) {
            p.setColor(Color.argb(grainA[i], 255, 230, 200));
            c.drawLine(nutX, grainY[i], right, grainY[i] + (i % 3 - 1) * dp, p);
        }

        // pearl inlays
        float ir = Math.min(cellW, rowH) * 0.17f, midY = (top + bottom) / 2f;
        for (int f : INLAYS) if (f <= frets) inlay(c, cellX(f), midY, ir);
        if (frets >= 12) {
            inlay(c, cellX(12), top + (bottom - top) * 0.28f, ir);
            inlay(c, cellX(12), top + (bottom - top) * 0.72f, ir);
        }

        // nickel frets: plain solid colours (no gradient shaders, which some phones draw too bright)
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        float fw = 2.6f * dp;
        for (int f = 1; f <= frets; f++) {
            float x = nutX + cellW * f;
            p.setColor(0xFF3E434C);                                   // fret body
            c.drawRect(x - fw / 2, top, x + fw / 2, bottom, p);
            p.setColor(0xFF8D939D);                                   // soft crown line
            c.drawRect(x - 0.5f * dp, top, x + 0.5f * dp, bottom, p);
            p.setColor(0x40000000);                                   // shadow on the board
            c.drawRect(x + fw / 2, top, x + fw / 2 + 2 * dp, bottom, p);
        }
        // top gloss
        p.setShader(new LinearGradient(0, top, 0, top + (bottom - top) * 0.5f,
                0x18FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(nutX, top, right, bottom, p);
        p.setShader(null);
        c.restore();

        // bone nut: wide, warm and clearly different from the frets
        rect.set(nutX - 7 * dp, top - 3 * dp, nutX + 1 * dp, bottom + 3 * dp);
        p.setColor(0x66000000);
        c.drawRoundRect(rect.left + 2 * dp, rect.top + 2 * dp, rect.right + 2 * dp, rect.bottom + 2 * dp, 3 * dp, 3 * dp, p);
        p.setShader(new LinearGradient(rect.left, 0, rect.right, 0,
                new int[]{0xFFF4EAD3, 0xFFE2D3B2, 0xFFC4B28C}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, 3 * dp, 3 * dp, p);
        p.setShader(null);
    }

    private void inlay(Canvas c, float x, float y, float r) {
        p.setShader(new RadialGradient(x - r * 0.3f, y - r * 0.3f, r * 1.3f,
                new int[]{0xFFFFFFFF, 0xFFD6E4F0, 0xFF9FB3C8}, null, Shader.TileMode.CLAMP));
        p.setAlpha(150);
        c.drawCircle(x, y, r, p);
        p.setShader(null);
        p.setAlpha(255);
    }

    private void drawStrings(Canvas c) {
        text.setTextSize(13 * dp);
        for (int s = 0; s < tuning.length; s++) {
            float y = rowY(s);
            float t = (1.1f + (tuning.length - 1 - s) * 0.45f) * dp;
            boolean wound = s < 3;
            // shadow on the board
            p.setColor(0x66000000);
            c.drawRect(nutX, y + t * 0.6f + 1.5f * dp, right, y + t * 1.6f + 1.5f * dp, p);
            // string body
            p.setShader(new LinearGradient(0, y - t / 2, 0, y + t / 2,
                    wound ? new int[]{0xFFFFF1CF, 0xFFD9B878, 0xFF8C6E3C}
                          : new int[]{0xFFFFFFFF, 0xFFCFD5DD, 0xFF7E8691},
                    null, Shader.TileMode.CLAMP));
            c.drawRect(left + 2 * dp, y - t / 2, right, y + t / 2, p);
            p.setShader(null);

            // string name badge
            rect.set(2 * dp, y - 10 * dp, left - 6 * dp, y + 10 * dp);
            p.setColor(Ui.PILL);
            c.drawRoundRect(rect, 7 * dp, 7 * dp, p);
            text.setColor(Ui.TEXT_SOFT);
            c.drawText(Notes.name(tuning[s], flats), rect.centerX(), y + 4.5f * dp, text);
        }
    }

    private void drawMutes(Canvas c) {
        if (!chordMode || chordShape == null) return;
        text.setTextSize(14 * dp);
        text.setColor(Ui.BAD);
        for (int s = 0; s < tuning.length; s++)
            if (chordShape[s] < 0) c.drawText("×", left + openW / 2f, rowY(s) + 5 * dp, text);
    }

    private void drawFretNumbers(Canvas c) {
        text.setTextSize(11 * dp);
        float y = bottom + 16 * dp;
        for (int f = 0; f <= frets; f++) {
            boolean marked = f == 12 || contains(INLAYS, f);
            float x = cellX(f);
            if (marked) {
                rect.set(x - 11 * dp, y - 11 * dp, x + 11 * dp, y + 5 * dp);
                p.setColor(Ui.PILL_ON);
                c.drawRoundRect(rect, 8 * dp, 8 * dp, p);
                text.setColor(0xFFE6EAF0);
            } else {
                text.setColor(Ui.TEXT_FAINT);
            }
            c.drawText(String.valueOf(f), x, y, text);
        }
    }

    private void drawMarkers(Canvas c) {
        float r = Math.min(cellW * 0.40f, rowH * 0.42f);
        for (int s = 0; s < tuning.length; s++) {
            for (int f = 0; f <= frets; f++) {
                int midi = tuning[s] + f;
                int pc = Notes.pitchClass(midi);
                int[] pal = null;
                float scale = 1f;
                boolean tapped = s == tapString && f == tapFret;
                boolean exact = detectedMidi >= 0 && midi == detectedMidi;
                int mark = -1;
                String markLabel = null;
                if (marks != null)
                    for (int mi = 0; mi < marks.length; mi++)
                        if (marks[mi][0] == s && marks[mi][1] == f) { mark = marks[mi][2]; markLabel = markLabels != null ? markLabels[mi] : null; }
                if (mark >= 0) { pal = mark == 0 ? HIGHLIGHT : mark == 1 ? DETECT : WRONG; }
                else if (chordMode) {
                    boolean inShape = chordShape != null && chordShape[s] == f;
                    if (inShape) pal = pc == chordRoot ? TAP : HIGHLIGHT;
                    else if (isChordTone(pc)) { pal = pc == chordRoot ? ROOT_OTHER : LABEL; scale = 0.74f; }
                }
                else if (tapped) { pal = TAP; scale = tapAnim; }
                else if (exact) pal = DETECT;
                else if (detectedMidi >= 0 && pc == Notes.pitchClass(detectedMidi)) { pal = DETECT_OTHER; scale = 0.82f; }
                else if (pc == highlightPitchClass) pal = HIGHLIGHT;
                else if (showAllLabels) { pal = LABEL; scale = 0.78f; }
                if (pal == null) continue;

                float x = cellX(f), y = rowY(s), rr = r * scale;

                // glow
                if (Color.alpha(pal[2]) > 0) {
                    float gr = rr * 1.9f;
                    p.setShader(new RadialGradient(x, y, gr, new int[]{pal[2], 0x00000000},
                            new float[]{0.45f, 1f}, Shader.TileMode.CLAMP));
                    c.drawCircle(x, y, gr, p);
                    p.setShader(null);
                }
                // pulse ring for the detected note
                if (exact) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2.5f * dp);
                    p.setColor(DETECT[0]);
                    p.setAlpha((int) (200 * (1 - pulse)));
                    c.drawCircle(x, y, rr * (1f + 0.7f * pulse), p);
                    p.setStyle(Paint.Style.FILL);
                    p.setAlpha(255);
                }
                // tap ripple
                if (tapped && tapAnim < 1f) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2 * dp);
                    p.setColor(TAP[0]);
                    p.setAlpha((int) (220 * (1 - tapAnim)));
                    c.drawCircle(x, y, r * (1f + tapAnim), p);
                    p.setStyle(Paint.Style.FILL);
                    p.setAlpha(255);
                }
                // body with a top-left light
                p.setShader(new RadialGradient(x - rr * 0.35f, y - rr * 0.45f, rr * 1.6f,
                        pal[0], pal[1], Shader.TileMode.CLAMP));
                c.drawCircle(x, y, rr, p);
                p.setShader(null);
                // thin rim
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1 * dp);
                p.setColor(0x40FFFFFF);
                c.drawCircle(x, y, rr - 0.5f * dp, p);
                p.setStyle(Paint.Style.FILL);

                String label = mark >= 0 && markLabel != null ? markLabel : Notes.name(midi, flats);
                float ts = rr * (label.length() > 1 ? 0.82f : 1.0f);
                text.setTextSize(ts);
                text.setColor(pal == TAP ? 0xFF2A1800 : 0xFFFFFFFF);
                c.drawText(label, x, y + ts * 0.36f, text);
            }
        }
    }

    private static boolean contains(int[] a, int v) {
        for (int x : a) if (x == v) return true;
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (chordMode) return false;
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() != MotionEvent.ACTION_UP) return super.onTouchEvent(e);
        float x = e.getX(), y = e.getY();
        if (x < left || y < top - rowH / 2 || y > bottom + rowH / 2) return true;

        int row = Math.max(0, Math.min(tuning.length - 1, (int) ((y - top) / rowH)));
        int s = tuning.length - 1 - row;
        int f = x < nutX ? 0 : Math.min(frets, (int) ((x - nutX) / cellW) + 1);

        if (tapMarker) {
            tapString = s;
            tapFret = f;
            animateTap();
        }
        performClick();
        if (listener != null) listener.onTap(s, f, tuning[s] + f);
        return true;
    }

    private void animateTap() {
        if (tapAnimator != null) tapAnimator.cancel();
        tapAnimator = ValueAnimator.ofFloat(0.4f, 1f);
        tapAnimator.setDuration(380);
        tapAnimator.setInterpolator(new OvershootInterpolator(2.2f));
        tapAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                tapAnim = Math.min(1f, (Float) a.getAnimatedValue());
                invalidate();
            }
        });
        tapAnimator.start();
    }

    @Override
    public boolean performClick() { return super.performClick(); }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (pulseAnimator != null) pulseAnimator.cancel();
        if (tapAnimator != null) tapAnimator.cancel();
    }
}
