package com.fretfinder.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** A simple fretting hand: four numbered fingers and a thumb, with the finger to use lit in amber. 0 = open string. */
public class HandView extends SafeView {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp;
    private int finger = -1;

    public HandView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        t.setTextAlign(Paint.Align.CENTER);
        t.setTypeface(Ui.BODY_BOLD);
    }

    public void setFinger(int f) { finger = f; invalidate(); }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(Math.round(dp * 112), Math.round(dp * 118));
    }

    @Override protected void paint(Canvas c) {
        float w = getWidth(), h = getHeight();
        float fw = w * 0.15f, gap = w * 0.035f;
        float palmTop = h * 0.56f, palmBottom = h * 0.97f;
        float startX = w * 0.26f;
        float[] tipY = {h * 0.20f, h * 0.06f, h * 0.10f, h * 0.24f};

        // palm
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF1C2130);
        r.set(startX - gap, palmTop, startX + 4 * fw + 4 * gap, palmBottom);
        c.drawRoundRect(r, 18 * dp, 18 * dp, p);
        // thumb, angled out to the left
        c.save();
        c.rotate(-48, startX, palmTop + (palmBottom - palmTop) * 0.55f);
        r.set(startX - fw * 0.55f, palmTop - fw * 0.2f, startX + fw * 0.55f, palmTop + (palmBottom - palmTop) * 0.62f);
        c.drawRoundRect(r, fw * 0.55f, fw * 0.55f, p);
        c.restore();

        t.setTextSize(11 * dp);
        for (int i = 0; i < 4; i++) {
            float x = startX + i * (fw + gap);
            r.set(x, tipY[i], x + fw, palmTop + 10 * dp);
            boolean on = finger == i + 1;
            if (on) {
                p.setShader(null);
                p.setColor(0x55E8A84C);
                RectF g = new RectF(r.left - 4 * dp, r.top - 4 * dp, r.right + 4 * dp, r.bottom);
                c.drawRoundRect(g, fw, fw, p);
                p.setShader(new LinearGradient(0, r.top, 0, r.bottom, Ui.AMBER[0], Ui.AMBER[1], Shader.TileMode.CLAMP));
            } else {
                p.setShader(null);
                p.setColor(0xFF232838);
            }
            c.drawRoundRect(r, fw / 2f, fw / 2f, p);
            p.setShader(null);
            if (!on) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.2f * dp);
                p.setColor(0xFF353C52);
                c.drawRoundRect(r, fw / 2f, fw / 2f, p);
                p.setStyle(Paint.Style.FILL);
            }
            t.setColor(on ? 0xFF1A1206 : Ui.TEXT_DIM);
            c.drawText(String.valueOf(i + 1), r.centerX(), r.top + 16 * dp, t);
        }
    }
}
