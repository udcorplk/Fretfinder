package com.fretfinder.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** A compact flat/sharp gauge from -50 to +50 cents with an animated needle. */
public class TunerMeterView extends SafeView {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp;
    private float cents = 0f;
    private boolean active = false;
    private ValueAnimator anim;

    public TunerMeterView(Context ctx) {
        super(ctx);
        dp = ctx.getResources().getDisplayMetrics().density;
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Ui.BODY_BOLD);
    }

    public void setActive(boolean a) { active = a; invalidate(); }

    public void setCents(float target) {
        target = Math.max(-50f, Math.min(50f, target));
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(cents, target);
        anim.setDuration(160);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                cents = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        anim.start();
    }

    @Override
    protected void paint(Canvas c) {
        float w = getWidth(), h = getHeight();
        float pad = 10 * dp, barY = h * 0.42f, barH = 6 * dp;
        float x0 = pad, x1 = w - pad;

        // track: red → green → red
        r.set(x0, barY - barH / 2, x1, barY + barH / 2);
        p.setShader(new LinearGradient(x0, 0, x1, 0,
                new int[]{Ui.BAD, Ui.AMBER[0], Ui.TEAL[0], Ui.AMBER[0], Ui.BAD},
                new float[]{0f, 0.3f, 0.5f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        p.setAlpha(active ? 255 : 70);
        c.drawRoundRect(r, barH, barH, p);
        p.setShader(null);
        p.setAlpha(255);

        // ticks
        p.setColor(0xFF3E4458);
        p.setStrokeWidth(1.2f * dp);
        for (int i = -50; i <= 50; i += 10) {
            float x = x0 + (i + 50) / 100f * (x1 - x0);
            float len = i == 0 ? 7 * dp : 4 * dp;
            c.drawLine(x, barY + barH / 2 + 3 * dp, x, barY + barH / 2 + 3 * dp + len, p);
        }

        text.setTextSize(10 * dp);
        text.setColor(Ui.HERO_MUTED);
        c.drawText("♭", x0 + 4 * dp, h - 3 * dp, text);
        c.drawText("in tune", (x0 + x1) / 2, h - 3 * dp, text);
        c.drawText("♯", x1 - 4 * dp, h - 3 * dp, text);

        if (!active) return;
        // needle
        float nx = x0 + (cents + 50) / 100f * (x1 - x0);
        boolean ok = Math.abs(cents) < 8;
        p.setColor(ok ? Ui.TEAL[0] : 0xFFFFFFFF);
        r.set(nx - 2 * dp, barY - 11 * dp, nx + 2 * dp, barY + 11 * dp);
        c.drawRoundRect(r, 2 * dp, 2 * dp, p);
        c.drawCircle(nx, barY - 11 * dp, 4 * dp, p);
    }
}
