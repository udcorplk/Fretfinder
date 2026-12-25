package com.fretfinder.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Vertical chord box: strings low E → high E left to right, nut on top. */
public class ChordDiagramView extends SafeView {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp;
    private int[] frets = new int[6];
    private boolean flats;

    public ChordDiagramView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Ui.BODY_BOLD);
    }

    public void setShape(int[] f, boolean flats) {
        frets = f;
        this.flats = flats;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getMode(w) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(w) : Ui.px(getContext(), 220);
        setMeasuredDimension(width, Math.round(width * 250f / 220f));
    }

    @Override
    protected void paint(Canvas c) {
        int max = 0, min = 99;
        for (int f : frets) { if (f > max) max = f; if (f > 0 && f < min) min = f; }
        int base = max <= 4 ? 1 : min;          // first fret shown
        int rows = 5;

        // margins scale with the size, so small diagrams keep their labels apart
        float W = getWidth();
        float left = Math.min(40 * dp, W * 0.17f), right = W - Math.min(24 * dp, W * 0.1f);
        float u = Math.min(1f, W / (220 * dp));   // small diagrams (play-along bar) shrink their vertical margins too
        float top = 34 * dp * u, bottom = getHeight() - 38 * dp * u;
        if (W <= 0 || bottom - top < 10 * dp * u) return;   // not laid out yet: nothing sensible to draw
        float sx = (right - left) / 5f, fy = (bottom - top) / rows;
        float labelSize = Math.min(12 * dp, sx * 0.58f), openR = Math.min(6 * dp, sx * 0.3f);

        float k = dp * Math.max(0.4f, u);         // line and corner thickness follow the size

        // board
        r.set(left - 10 * k, top, right + 10 * k, bottom);
        p.setShader(new LinearGradient(0, top, 0, bottom, 0xFF2B2420, 0xFF1C1714, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, 10 * k, 10 * k, p);
        p.setShader(null);

        // frets
        p.setColor(0xFFB8BEC8);
        for (int i = 1; i <= rows; i++) c.drawRect(left - 10 * k, top + fy * i - 1.2f * k, right + 10 * k, top + fy * i + 1.2f * k, p);
        if (base == 1) {
            p.setColor(0xFFF1E7D2);
            c.drawRoundRect(new RectF(left - 10 * k, top - 4 * k, right + 10 * k, top + 3 * k), 3 * k, 3 * k, p);
        } else {
            text.setTextSize(Math.min(13 * dp, sx * 0.9f));
            text.setColor(Ui.TEXT_DIM);
            c.drawText(base + "fr", left - Math.min(24 * dp, left * 0.6f), top + fy * 0.5f + 5 * dp, text);
        }
        // strings
        for (int s = 0; s < 6; s++) {
            float x = left + sx * s, t = (2.2f - s * 0.25f) * k;
            p.setColor(s < 3 ? 0xFFD9B878 : 0xFFDDE2E8);
            c.drawRect(x - t / 2, top, x + t / 2, bottom, p);
        }
        // barre if lowest fret is shared by 3+ strings across the top
        int barreCount = 0, bFirst = -1, bLast = -1;
        for (int s = 0; s < 6; s++) if (frets[s] == min && min > 0) { barreCount++; if (bFirst < 0) bFirst = s; bLast = s; }
        float dotR = Math.max(0.5f, Math.min(sx, fy) * 0.42f);
        if (barreCount >= 3 && max > min) {
            float y = top + fy * (min - base + 0.5f);
            r.set(left + sx * bFirst - dotR, y - dotR, left + sx * bLast + dotR, y + dotR);
            p.setShader(new LinearGradient(0, y - dotR, 0, y + dotR, Ui.AMBER[0], Ui.AMBER[1], Shader.TileMode.CLAMP));
            c.drawRoundRect(r, dotR, dotR, p);
            p.setShader(null);
        }
        // dots, open/muted markers and note names
        for (int s = 0; s < 6; s++) {
            float x = left + sx * s;
            int f = frets[s];
            text.setTextSize(Math.min(13 * dp, sx * 0.7f));
            if (f < 0) {
                text.setColor(Ui.BAD);
                c.drawText("×", x, top - 12 * dp * u, text);
                continue;
            }
            if (f == 0) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.min(2 * dp, sx * 0.1f));
                p.setColor(Ui.TEAL[0]);
                c.drawCircle(x, top - 16 * dp * u, openR, p);
                p.setStyle(Paint.Style.FILL);
            } else {
                float y = top + fy * (f - base + 0.5f);
                p.setShader(new RadialGradient(x - dotR * 0.3f, y - dotR * 0.4f, dotR * 1.6f,
                        Ui.AMBER[0], Ui.AMBER[1], Shader.TileMode.CLAMP));
                c.drawCircle(x, y, dotR, p);
                p.setShader(null);
                text.setTextSize(dotR * 0.95f);
                text.setColor(0xFF2A1800);
                c.drawText(Notes.name(Notes.STANDARD_TUNING[s] + f, flats), x, y + dotR * 0.34f, text);
            }
            // note name under its own string, shrunk to fit the space between strings
            String nm = Notes.name(Notes.STANDARD_TUNING[s] + f, flats);
            text.setColor(Ui.TEXT_SOFT);
            text.setTextSize(labelSize);
            float tw = text.measureText(nm);
            if (tw > sx * 0.92f) text.setTextSize(labelSize * sx * 0.92f / tw);
            c.drawText(nm, x, bottom + 22 * dp * u, text);
        }
    }
}
