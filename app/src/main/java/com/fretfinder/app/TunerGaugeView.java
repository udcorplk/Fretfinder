package com.fretfinder.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/**
 * The tuner display, in two styles (tap to switch; remembered):
 *  - STROBE: two rings of segments that spin one way when flat and the other when sharp, slower as you get
 *    close, and freeze and glow teal when in tune (how professional strobe tuners work: very precise).
 *  - TAPE: a ruler marked in single cents slides under a fixed centre line; land the line in the green window.
 *    An LED row underneath shows roughly how far off you are.
 * Colours: teal = in tune (±3¢), amber = close (±12¢), rose = far.
 */
public class TunerGaugeView extends SafeView {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private final SharedPreferences prefs;

    private String note = "", octave = "", detail = "", idleMsg = "";
    private boolean idle = true, tape;
    private float target = 0, shown = 0, glow = 0;
    private double rot = 0;
    private long lastFrame = 0;

    private static final int TEAL = 0xFF4CC4B2, AMBER = 0xFFE8A84C, ROSE = 0xFFEA86AD;

    public TunerGaugeView(Context c) {
        super(c);
        prefs = c.getSharedPreferences("tuner", Context.MODE_PRIVATE);
        tape = prefs.getBoolean("tape_view", false);
        t.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
    }

    public void setReading(String note, String octave, String hzText, float cents, String hint) {
        this.note = note; this.octave = octave; this.detail = hzText;
        float c = Math.max(-60, Math.min(60, cents));
        if (idle) shown = c;
        idle = false;
        target = c;
        invalidate();
    }

    public void setIdle(String message) { idleMsg = message; idle = true; glow = 0; invalidate(); }

    public void setInTuneGlow(float g) { glow = g; invalidate(); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP) {
            tape = !tape;
            prefs.edit().putBoolean("tape_view", tape).apply();
            invalidate();
            performClick();
        }
        return true;
    }

    @Override public boolean performClick() { return super.performClick(); }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, Math.round(width * 300f / 288f));
    }

    private static int colorFor(float c) {
        float a = Math.abs(c);
        return a < 3 ? TEAL : a < 12 ? AMBER : ROSE;
    }

    private static int alpha(int color, int a) { return (color & 0xFFFFFF) | (a << 24); }

    @Override protected void paint(Canvas c) {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 16 : Math.min(50, (now - lastFrame) / 1e6f);
        lastFrame = now;
        if (!idle) shown += (target - shown) * Math.min(1f, 0.15f * dt / 16f);

        float u = getWidth() / 288f;            // design unit (the layout is drawn on a 288-wide grid)
        if (tape) drawTape(c, u); else drawStrobe(c, u, dt);
        drawModeChip(c, u);

        if (!idle) postInvalidateOnAnimation(); else lastFrame = 0;
    }

    // ── A · strobe ring ──

    private void drawStrobe(Canvas c, float u, float dt) {
        float cx = getWidth() / 2f, cy = 128 * u, R = 95 * u;
        boolean inTune = !idle && Math.abs(shown) < 3;
        int state = idle ? 0xFF3A4058 : colorFor(shown);
        if (!idle) rot += shown * dt * 0.0016;

        if (inTune) {                                     // teal halo
            p.setShader(new RadialGradient(cx, cy, R + 30 * u, new int[]{alpha(TEAL, (int) (60 + 50 * glow)), 0x00000000},
                    new float[]{0.35f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, R + 30 * u, p);
            p.setShader(null);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.BUTT);
        // outer ring: 60 segments; inner ring: 36 segments turning the other way, faster (finer detail near zero)
        ring(c, cx, cy, R - 4.5f * u, 9 * u, 60, rot, 1f, inTune, state);
        ring(c, cx, cy, R - 20 * u, 6 * u, 36, -rot * 1.7, 0.6f, inTune, state);
        p.setStrokeWidth(1 * u);
        p.setColor(0xFF1E2333);
        c.drawCircle(cx, cy, R - 30 * u, p);
        p.setStyle(Paint.Style.FILL);

        noteAndCents(c, cx, cy + 9 * u, u, 60 * u, cy + 35 * u);
        t.setTypeface(Ui.BODY_BOLD);
        t.setTextSize(10 * u);
        t.setColor(0xFF6B7189);
        String status = idle ? "" : inTune ? Lang.t("Holding still: in tune") : shown < 0 ? Lang.t("Turning back: flat") : Lang.t("Turning forward: sharp");
        c.drawText(status, cx, cy + R + 21 * u, t);
        hint(c, cx, 270 * u, u);
    }

    private void ring(Canvas c, float cx, float cy, float rad, float width, int n, double angle, float alphaMul,
                      boolean inTune, int state) {
        p.setStrokeWidth(width);
        r.set(cx - rad, cy - rad, cx + rad, cy + rad);
        float seg = 360f / n, deg = (float) Math.toDegrees(angle);
        int on = idle ? 0xFF2A3048 : inTune ? TEAL : state;
        int off = idle ? 0xFF181C2A : inTune ? alpha(TEAL, 90) : 0xFF232838;
        for (int i = 0; i < n; i++) {
            p.setColor(i % 2 == 1 ? on : off);
            p.setAlpha((int) (Math.min(255, (p.getColor() >>> 24)) * alphaMul));
            c.drawArc(r, deg + i * seg, seg * 0.62f, false, p);
        }
        p.setAlpha(255);
    }

    // ── B · tape scale ──

    private void drawTape(Canvas c, float u) {
        float W = getWidth(), cx = W / 2f;
        noteAndCents(c, cx, 76 * u, u, 64 * u, 103 * u);

        float left = 12 * u, right = W - 12 * u, ty = 150 * u, th = 60 * u, pxc = 4.5f * u;
        r.set(left, ty, right, ty + th);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF0E1220);
        c.drawRoundRect(r, 12 * u, 12 * u, p);
        c.save();
        path.reset();
        path.addRoundRect(r, 12 * u, 12 * u, Path.Direction.CW);
        c.clipPath(path);
        float s = idle ? 0 : shown;
        // the green window (±5¢) slides with the ruler
        float zx = cx - s * pxc;
        p.setColor(alpha(TEAL, idle ? 30 : 56));
        c.drawRect(zx - 5 * pxc, ty, zx + 5 * pxc, ty + th, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1 * u);
        p.setColor(idle ? alpha(TEAL, 80) : TEAL);
        c.drawRect(zx - 5 * pxc, ty + 0.5f * u, zx + 5 * pxc, ty + th - 0.5f * u, p);
        // ticks every cent; labels every 10
        t.setTypeface(Ui.BODY_BOLD);
        t.setTextSize(9 * u);
        for (int k = -70; k <= 70; k++) {
            float x = cx + (k - s) * pxc;
            if (x < left || x > right) continue;
            boolean big = k % 10 == 0, mid = k % 5 == 0;
            p.setStrokeWidth((big ? 1.5f : 1f) * u);
            p.setColor(k == 0 ? TEAL : big ? 0xFFC9CEDA : mid ? 0xFF5A6078 : 0xFF2E3448);
            float h = (big ? 23 : mid ? 15 : 8) * u;
            c.drawLine(x, ty + th - 7 * u, x, ty + th - 7 * u - h, p);
            if (big && Math.abs(k) <= 50) {
                p.setStyle(Paint.Style.FILL);
                t.setColor(k == 0 ? TEAL : 0xFF8A90A6);
                c.drawText((k > 0 ? "+" : "") + k, x, ty + 15 * u, t);
                p.setStyle(Paint.Style.STROKE);
            }
        }
        p.setStyle(Paint.Style.FILL);
        // fade at both ends
        p.setShader(new LinearGradient(left, 0, right, 0, new int[]{0xFF0E1220, 0x000E1220, 0x000E1220, 0xFF0E1220},
                new float[]{0f, 0.18f, 0.82f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(left, ty, right, ty + th, p);
        p.setShader(null);
        c.restore();

        // fixed centre line with a soft glow and a pointer on top
        int state = idle ? 0xFF4A5170 : colorFor(shown);
        p.setColor(alpha(state, 60));
        c.drawRect(cx - 5 * u, ty - 8 * u, cx + 5 * u, ty + th + 8 * u, p);
        p.setColor(state);
        c.drawRect(cx - 1.5f * u, ty - 8 * u, cx + 1.5f * u, ty + th + 8 * u, p);
        path.reset();
        path.moveTo(cx - 7 * u, ty - 14 * u);
        path.lineTo(cx + 7 * u, ty - 14 * u);
        path.lineTo(cx, ty - 5 * u);
        path.close();
        c.drawPath(path, p);

        // LED row: −50 … +50 in steps of 10
        for (int i = 0; i < 11; i++) {
            int v = -50 + i * 10;
            boolean lit = !idle && (i == 5 ? Math.abs(shown) < 3 : Math.abs(shown - v) < 5 && Math.abs(shown) >= 3);
            float x = cx + (i - 5) * 22 * u, y = ty + th + 26 * u;
            if (lit) {
                int lc = i == 5 ? TEAL : colorFor(shown);
                p.setShader(new RadialGradient(x, y, 12 * u, alpha(lc, 110), 0x00000000, Shader.TileMode.CLAMP));
                c.drawCircle(x, y, 12 * u, p);
                p.setShader(null);
                p.setColor(lc);
            } else p.setColor(i == 5 ? 0xFF1F3A3A : 0xFF1E2333);
            c.drawCircle(x, y, 5.5f * u, p);
        }
        hint(c, cx, 270 * u, u);
    }

    // ── shared parts ──

    private void noteAndCents(Canvas c, float cx, float noteY, float u, float size, float centsY) {
        t.setTypeface(Ui.DISPLAY);
        if (idle) {
            t.setTextSize(size * 0.8f);
            t.setColor(0xFF2E3448);
            c.drawText("—", cx, noteY, t);
            t.setTypeface(Ui.BODY_BOLD);
            t.setTextSize(13 * u);
            t.setColor(Ui.TEXT_DIM);
            c.drawText(idleMsg, cx, centsY, t);
            return;
        }
        t.setTextSize(size);
        t.setColor(Math.abs(shown) < 3 ? TEAL : Ui.TEXT);
        c.drawText(note, cx, noteY, t);
        float w = t.measureText(note);
        t.setTypeface(Ui.BODY_BOLD);
        t.setTextSize(size * 0.28f);
        t.setColor(0xFF8A90A6);
        c.drawText(octave, cx + w / 2 + size * 0.16f, noteY, t);
        t.setTypeface(Ui.DISPLAY);
        t.setTextSize(15 * u);
        t.setColor(colorFor(shown));
        int rc = Math.round(shown);
        c.drawText((rc > 0 ? "+" : rc < 0 ? "−" : "±") + Math.abs(rc) + " ¢", cx, centsY, t);
        t.setTypeface(Ui.BODY);
        t.setTextSize(9.5f * u);
        t.setColor(0xFF6B7189);
        c.drawText(detail, cx, centsY + 13 * u, t);
    }

    private void hint(Canvas c, float cx, float cy, float u) {
        if (idle) return;
        boolean inTune = Math.abs(shown) < 3;
        int col = colorFor(shown);
        String h = inTune ? Lang.t("In tune ✓") : shown < 0 ? Lang.t("Tighten ↑  (too low)") : Lang.t("Loosen ↓  (too high)");
        t.setTypeface(Ui.BODY_BOLD);
        t.setTextSize(12 * u);
        float w = t.measureText(h) + 24 * u;
        r.set(cx - w / 2, cy - 11 * u, cx + w / 2, cy + 11 * u);
        p.setStyle(Paint.Style.FILL);
        p.setColor(alpha(col, 38));
        c.drawRoundRect(r, 11 * u, 11 * u, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1 * u);
        p.setColor(alpha(col, 150));
        c.drawRoundRect(r, 11 * u, 11 * u, p);
        p.setStyle(Paint.Style.FILL);
        t.setColor(col);
        c.drawText(h, cx, cy + 4 * u, t);
    }

    private void drawModeChip(Canvas c, float u) {
        String label = tape ? Lang.t("Tape") + "  ⇄" : Lang.t("Strobe") + "  ⇄";
        t.setTypeface(Ui.BODY_BOLD);
        t.setTextSize(9 * u);
        float w = t.measureText(label) + 16 * u, x2 = getWidth() - 8 * u, y1 = 6 * u;
        r.set(x2 - w, y1, x2, y1 + 18 * u);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xCC151927);
        c.drawRoundRect(r, 9 * u, 9 * u, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1 * u);
        p.setColor(0xFF2A3048);
        c.drawRoundRect(r, 9 * u, 9 * u, p);
        p.setStyle(Paint.Style.FILL);
        t.setColor(0xFF8A90A6);
        c.drawText(label, r.centerX(), r.centerY() + 3.2f * u, t);
    }
}
