package com.fretfinder.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Simple line icons drawn in code (no image files), in the app's style. */
public class IconView extends SafeView {
    public enum Icon { HOUSE, WAVE, MIC, SONGS, TUNER, PRACTICE, SETTINGS, HOME, STAGE, MORE, PLAY, PAUSE, UPLOAD, CAMERA, LIST, SAVE, EDIT, TRASH, PLUS, BACK, SEARCH, GRID, CHEVRON }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private Icon icon;
    private int color;
    private final float dp;
    private final int sizeDp;

    public IconView(Context c, Icon icon, int color, int sizeDp) {
        super(c);
        this.icon = icon;
        this.color = color;
        this.sizeDp = sizeDp;
        dp = c.getResources().getDisplayMetrics().density;
    }

    public void set(Icon i, int col) { icon = i; color = col; invalidate(); }
    public void setColor(int col) { color = col; invalidate(); }

    @Override
    protected void onMeasure(int w, int h) {
        int s = Math.round(sizeDp * dp);
        setMeasuredDimension(s, s);
    }

    @Override
    protected void paint(Canvas c) {
        float s = Math.min(getWidth(), getHeight());
        float u = s / 24f;   // draw on a 24-unit grid
        c.save();
        c.translate((getWidth() - s) / 2f, (getHeight() - s) / 2f);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f * u);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        switch (icon) {
            case HOUSE:
                path.reset(); path.moveTo(4 * u, 11 * u); path.lineTo(12 * u, 4 * u); path.lineTo(20 * u, 11 * u); c.drawPath(path, p);
                path.reset(); path.moveTo(6 * u, 10 * u); path.lineTo(6 * u, 20 * u); path.lineTo(18 * u, 20 * u); path.lineTo(18 * u, 10 * u); c.drawPath(path, p);
                r.set(10 * u, 14 * u, 14 * u, 20 * u); c.drawRect(r, p);
                break;
            case WAVE:
                float[] hgt = {4, 9, 14, 8, 16, 10, 5};
                for (int i = 0; i < hgt.length; i++) { float x = (3 + 3 * i) * u; c.drawLine(x, 12 * u - hgt[i] / 2 * u, x, 12 * u + hgt[i] / 2 * u, p); }
                break;
            case MIC:
                r.set(9 * u, 3 * u, 15 * u, 14 * u); c.drawRoundRect(r, 3 * u, 3 * u, p);
                r.set(6 * u, 7 * u, 18 * u, 17 * u); c.drawArc(r, 0, 180, false, p);
                c.drawLine(12 * u, 17 * u, 12 * u, 21 * u, p); c.drawLine(9 * u, 21 * u, 15 * u, 21 * u, p);
                break;
            case SONGS:
                c.drawLine(9 * u, 18 * u, 9 * u, 5 * u, p); c.drawLine(9 * u, 5 * u, 19 * u, 3 * u, p); c.drawLine(19 * u, 3 * u, 19 * u, 16 * u, p);
                fill(); c.drawCircle(6.5f * u, 18 * u, 2.8f * u, p); c.drawCircle(16.5f * u, 16 * u, 2.8f * u, p);
                break;
            case TUNER:
                r.set(3 * u, 6 * u, 21 * u, 24 * u); c.drawArc(r, 200, 140, false, p);
                c.drawLine(12 * u, 15 * u, 15.5f * u, 8.5f * u, p);
                fill(); c.drawCircle(12 * u, 15 * u, 1.8f * u, p);
                break;
            case PRACTICE:
                c.drawCircle(12 * u, 12 * u, 9 * u, p); c.drawCircle(12 * u, 12 * u, 5 * u, p);
                fill(); c.drawCircle(12 * u, 12 * u, 1.8f * u, p);
                break;
            case SETTINGS:
                c.drawCircle(12 * u, 12 * u, 3 * u, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * i / 4;
                    c.drawLine(12 * u + (float) Math.cos(a) * 6.5f * u, 12 * u + (float) Math.sin(a) * 6.5f * u,
                            12 * u + (float) Math.cos(a) * 9.5f * u, 12 * u + (float) Math.sin(a) * 9.5f * u, p);
                }
                c.drawCircle(12 * u, 12 * u, 6.5f * u, p);
                break;
            case HOME:
                r.set(3 * u, 6 * u, 21 * u, 18 * u); c.drawRoundRect(r, 2 * u, 2 * u, p);
                for (int i = 1; i < 4; i++) c.drawLine((3 + 4.5f * i) * u, 6 * u, (3 + 4.5f * i) * u, 18 * u, p);
                fill(); c.drawCircle(14.25f * u, 12 * u, 1.9f * u, p);
                break;
            case STAGE:
                c.drawLine(4 * u, 9 * u, 4 * u, 4 * u, p); c.drawLine(4 * u, 4 * u, 9 * u, 4 * u, p);
                c.drawLine(15 * u, 4 * u, 20 * u, 4 * u, p); c.drawLine(20 * u, 4 * u, 20 * u, 9 * u, p);
                c.drawLine(4 * u, 15 * u, 4 * u, 20 * u, p); c.drawLine(4 * u, 20 * u, 9 * u, 20 * u, p);
                c.drawLine(15 * u, 20 * u, 20 * u, 20 * u, p); c.drawLine(20 * u, 20 * u, 20 * u, 15 * u, p);
                break;
            case MORE:
                fill(); for (int i = 0; i < 3; i++) c.drawCircle((6 + 6 * i) * u, 12 * u, 1.9f * u, p);
                break;
            case PLAY:
                fill(); path.reset(); path.moveTo(8 * u, 5 * u); path.lineTo(19 * u, 12 * u); path.lineTo(8 * u, 19 * u); path.close(); c.drawPath(path, p);
                break;
            case PAUSE:
                fill(); r.set(6.5f * u, 5 * u, 10.5f * u, 19 * u); c.drawRoundRect(r, u, u, p); r.set(13.5f * u, 5 * u, 17.5f * u, 19 * u); c.drawRoundRect(r, u, u, p);
                break;
            case UPLOAD:
                c.drawLine(12 * u, 15 * u, 12 * u, 4 * u, p); c.drawLine(7 * u, 9 * u, 12 * u, 4 * u, p); c.drawLine(17 * u, 9 * u, 12 * u, 4 * u, p);
                c.drawLine(4 * u, 15 * u, 4 * u, 20 * u, p); c.drawLine(4 * u, 20 * u, 20 * u, 20 * u, p); c.drawLine(20 * u, 20 * u, 20 * u, 15 * u, p);
                break;
            case CAMERA:
                r.set(3 * u, 7 * u, 21 * u, 19 * u); c.drawRoundRect(r, 2.5f * u, 2.5f * u, p);
                c.drawLine(8.5f * u, 7 * u, 10 * u, 4.5f * u, p); c.drawLine(10 * u, 4.5f * u, 14 * u, 4.5f * u, p); c.drawLine(14 * u, 4.5f * u, 15.5f * u, 7 * u, p);
                c.drawCircle(12 * u, 13 * u, 3.5f * u, p);
                break;
            case LIST:
                for (int i = 0; i < 3; i++) {
                    float y = (6 + 6 * i) * u;
                    c.drawLine(9 * u, y, 20 * u, y, p);
                    fill(); c.drawCircle(5 * u, y, 1.5f * u, p); stroke(u);
                }
                break;
            case SAVE:
                path.reset();
                path.moveTo(7 * u, 18 * u); path.cubicTo(3 * u, 18 * u, 3 * u, 12 * u, 7 * u, 12 * u);
                path.cubicTo(7 * u, 6 * u, 16 * u, 6 * u, 16.5f * u, 10.5f * u);
                path.cubicTo(21 * u, 10.5f * u, 21 * u, 18 * u, 17 * u, 18 * u); path.close();
                c.drawPath(path, p);
                c.drawLine(12 * u, 16 * u, 12 * u, 11 * u, p); c.drawLine(10 * u, 13 * u, 12 * u, 11 * u, p); c.drawLine(14 * u, 13 * u, 12 * u, 11 * u, p);
                break;
            case EDIT:
                c.drawLine(5 * u, 19 * u, 7 * u, 13 * u, p); c.drawLine(7 * u, 13 * u, 16 * u, 4 * u, p);
                c.drawLine(16 * u, 4 * u, 20 * u, 8 * u, p); c.drawLine(20 * u, 8 * u, 11 * u, 17 * u, p); c.drawLine(11 * u, 17 * u, 5 * u, 19 * u, p);
                break;
            case TRASH:
                c.drawLine(4 * u, 7 * u, 20 * u, 7 * u, p); c.drawLine(9 * u, 7 * u, 10 * u, 4 * u, p); c.drawLine(10 * u, 4 * u, 14 * u, 4 * u, p); c.drawLine(14 * u, 4 * u, 15 * u, 7 * u, p);
                path.reset(); path.moveTo(6 * u, 7 * u); path.lineTo(7 * u, 20 * u); path.lineTo(17 * u, 20 * u); path.lineTo(18 * u, 7 * u); c.drawPath(path, p);
                break;
            case PLUS:
                c.drawLine(12 * u, 5 * u, 12 * u, 19 * u, p); c.drawLine(5 * u, 12 * u, 19 * u, 12 * u, p);
                break;
            case BACK:
                c.drawLine(15 * u, 5 * u, 8 * u, 12 * u, p); c.drawLine(8 * u, 12 * u, 15 * u, 19 * u, p);
                break;
            case SEARCH:
                c.drawCircle(10.5f * u, 10.5f * u, 6 * u, p); c.drawLine(15 * u, 15 * u, 20 * u, 20 * u, p);
                break;
            case GRID:   // a little fretboard: strings across, frets down, one dot
                for (int k = 0; k < 4; k++) c.drawLine(3 * u, (6 + 4 * k) * u, 21 * u, (6 + 4 * k) * u, p);
                c.drawLine(9 * u, 4 * u, 9 * u, 20 * u, p); c.drawLine(15 * u, 4 * u, 15 * u, 20 * u, p);
                fill(); c.drawCircle(12 * u, 10 * u, 2.2f * u, p); stroke(u);
                break;
            case CHEVRON:
                c.drawLine(9 * u, 5 * u, 16 * u, 12 * u, p); c.drawLine(16 * u, 12 * u, 9 * u, 19 * u, p);
                break;
        }
        c.restore();
    }

    private void fill() { p.setStyle(Paint.Style.FILL); }
    private void stroke(float u) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2f * u); }
}
