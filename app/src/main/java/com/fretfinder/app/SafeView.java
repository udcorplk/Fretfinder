package com.fretfinder.app;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/**
 * Base for everything the app draws itself. If a drawing fails, that one picture is left unfinished for a frame
 * and the problem is noted; the screen, the scrolling and the sound carry on.
 */
public abstract class SafeView extends View {
    public SafeView(Context c) { super(c); }

    /** The drawing itself (what onDraw would normally do). Only called when the view has a size. */
    protected abstract void paint(Canvas c);

    @Override protected final void onDraw(Canvas c) {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        int saved = c.getSaveCount();
        try {
            paint(c);
        } catch (RuntimeException e) {
            try { c.restoreToCount(saved); } catch (RuntimeException ignored) {}
            CrashLog.handled(getContext(), "drawing " + getClass().getSimpleName(), e);
        }
    }
}
