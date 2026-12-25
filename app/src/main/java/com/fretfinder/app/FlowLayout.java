package com.fretfinder.app;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Lays children left to right and wraps to new rows, bottom-aligned (chords sit above words). */
public class FlowLayout extends ViewGroup {
    private int rowGap;

    public FlowLayout(Context c, int rowGapPx) {
        super(c);
        rowGap = rowGapPx;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int maxW = MeasureSpec.getSize(wSpec) - getPaddingLeft() - getPaddingRight();
        int x = 0, y = 0, rowH = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            v.measure(MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int w = v.getMeasuredWidth();
            if (x > 0 && x + w > maxW) { x = 0; y += rowH + rowGap; rowH = 0; }
            x += w;
            rowH = Math.max(rowH, v.getMeasuredHeight());
        }
        setMeasuredDimension(MeasureSpec.getSize(wSpec), y + rowH + getPaddingTop() + getPaddingBottom());
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int maxW = r - l - getPaddingLeft() - getPaddingRight();
        int x = 0, y = getPaddingTop(), rowStart = 0, rowH = 0;
        int n = getChildCount();
        for (int i = 0; i <= n; i++) {
            View v = i < n ? getChildAt(i) : null;
            boolean wrap = v == null || (x > 0 && x + v.getMeasuredWidth() > maxW);
            if (wrap) {
                int cx = getPaddingLeft();
                for (int k = rowStart; k < i; k++) {
                    View c = getChildAt(k);
                    int top = y + rowH - c.getMeasuredHeight();
                    c.layout(cx, top, cx + c.getMeasuredWidth(), top + c.getMeasuredHeight());
                    cx += c.getMeasuredWidth();
                }
                if (v == null) break;
                y += rowH + rowGap;
                x = 0; rowH = 0; rowStart = i;
            }
            x += v.getMeasuredWidth();
            rowH = Math.max(rowH, v.getMeasuredHeight());
        }
    }
}
