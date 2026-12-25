package com.fretfinder.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** A round timer: a ring that empties as time runs out, with the time in the middle. */
public class RingTimerView extends SafeView {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float fraction = 1f;
    private String label = "1:00";
    private int color = Ui.ROSE[0];

    public RingTimerView(Context c) {
        super(c);
        t.setTextAlign(Paint.Align.CENTER);
        t.setTypeface(Ui.DISPLAY);
        t.setColor(Ui.TEXT);
    }

    public void set(float fraction, String label) { this.fraction = Math.max(0, Math.min(1, fraction)); this.label = label; invalidate(); }
    public void setColor(int c) { color = c; invalidate(); }

    @Override protected void paint(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float s = Math.min(getWidth(), getHeight()), stroke = 9 * d;
        float cx = getWidth() / 2f, cy = getHeight() / 2f, rad = s / 2f - stroke;
        r.set(cx - rad, cy - rad, cx + rad, cy + rad);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(stroke);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xFF232838);
        c.drawArc(r, 0, 360, false, p);
        p.setColor(color);
        if (fraction > 0) c.drawArc(r, -90, 360 * fraction, false, p);
        t.setTextSize(s * 0.26f);
        c.drawText(label, cx, cy + s * 0.09f, t);
    }
}
