package com.fretfinder.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** A small guitar neck (frets 0–7) with the capo drawn across the chosen fret. */
public class CapoGraphicView extends SafeView {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp;
    private int capo;
    private boolean highlight;

    public CapoGraphicView(Context c, int capo, boolean highlight) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        this.capo = capo;
        this.highlight = highlight;
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Ui.BODY_BOLD);
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Math.round(112 * dp), Math.round(52 * dp));
    }

    @Override
    protected void paint(Canvas c) {
        float left = 4 * dp, right = getWidth() - 4 * dp, top = 6 * dp, bottom = getHeight() - 16 * dp;
        int frets = 7;
        float nutW = 4 * dp, cell = (right - left - nutW) / frets;

        // wood
        r.set(left, top, right, bottom);
        p.setShader(new LinearGradient(0, top, 0, bottom, 0xFF3A2E27, 0xFF221B17, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, 4 * dp, 4 * dp, p);
        p.setShader(null);
        // nut
        p.setColor(0xFFF1E7D2);
        c.drawRect(left, top, left + nutW, bottom, p);
        // frets
        p.setColor(0xFF9AA0AA);
        for (int f = 1; f <= frets; f++) {
            float x = left + nutW + cell * f;
            c.drawRect(x - 0.8f * dp, top, x + 0.8f * dp, bottom, p);
        }
        // strings
        for (int s = 0; s < 6; s++) {
            float y = top + (bottom - top) * (s + 0.5f) / 6f;
            p.setColor(s < 3 ? 0xFFDDE2E8 : 0xFFD9B878);
            c.drawRect(left, y - 0.5f * dp, right, y + 0.5f * dp, p);
        }
        // capo bar sits just behind the fret wire
        if (capo > 0) {
            float x = left + nutW + cell * capo - cell * 0.32f;
            r.set(x - 4.5f * dp, top - 4 * dp, x + 4.5f * dp, bottom + 4 * dp);
            p.setShader(new LinearGradient(r.left, 0, r.right, 0, Ui.AMBER[0], Ui.AMBER[1], Shader.TileMode.CLAMP));
            c.drawRoundRect(r, 4 * dp, 4 * dp, p);
            p.setShader(null);
        }
        // fret numbers
        text.setTextSize(9 * dp);
        for (int f = 1; f <= frets; f++) {
            text.setColor(f == capo ? Ui.AMBER[0] : (highlight ? Ui.HERO_MUTED : Ui.TEXT_FAINT));
            c.drawText(String.valueOf(f), left + nutW + cell * (f - 0.5f), getHeight() - 3 * dp, text);
        }
    }
}
