package com.fretfinder.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** UDCORP theme, following The ASCEND Way palette (dark mode) and type. */
public final class Ui {
    private Ui() {}

    public static final String BRAND = "UDCORP FretFinder";

    // Surfaces (ASCEND dark: bg #0E1016, surface #171A23, surface2 #1E2230, line #272B39)
    public static final int BG_TOP = 0xFF121733, BG_BOTTOM = 0xFF0E1016;
    public static final int CARD = 0xFF171A23, BORDER = 0xFF272B39;
    public static final int PILL = 0xFF1E2230, PILL_DARK = 0xFF171A23, PILL_ON = 0xFF2C3450;
    // Hero (ASCEND #0E1B3D → #16295A, dark #141E3F → #1E2C5C)
    public static final int[] HERO = {0xFF1E2C5C, 0xFF141E3F};
    public static final int HERO_INK = 0xFFF3F5FB, HERO_MUTED = 0xFFAEB8D6;
    // Text
    public static final int TEXT = 0xFFECEDF3, TEXT_DIM = 0xFFA1A7BB, TEXT_SOFT = 0xFFC9CEDC, TEXT_FAINT = 0xFF5D6478;
    public static final int ON_ACCENT = 0xFF10121A;
    // ASCEND colors (dark-mode tint → light-mode tone)
    public static final int[] INDIGO = {0xFF8E97F2, 0xFF4F5BD5};   // accent: highlight, primary buttons
    public static final int[] TEAL = {0xFF4CC4B2, 0xFF0E7F71};     // listening / good
    public static final int[] AMBER = {0xFFE8A84C, 0xFFB36A0B};    // tapped note, chords
    public static final int[] ROSE = {0xFFEA86AD, 0xFFB0466F};     // section labels
    public static final int[] BLUE = {0xFF78ADE3, 0xFF2F6FAE};
    public static final int[] VIOLET = {0xFFAD95EE, 0xFF6A4CB5};
    public static final int BAD = 0xFFEE7A73, GOOD = 0xFF5BC98A;
    public static final int CHORD = AMBER[0];

    // Bricolage Grotesque (display) + Atkinson Hyperlegible (body), bundled in assets/fonts (OFL)
    public static Typeface DISPLAY = Typeface.DEFAULT_BOLD, DISPLAY_BOLD = Typeface.DEFAULT_BOLD;
    public static Typeface BODY = Typeface.DEFAULT, BODY_BOLD = Typeface.DEFAULT_BOLD;
    private static boolean loaded;

    public static void init(Context c) {
        SinhalaScript.setLearned(SettingsSheet.learnedWords(c));
        Lang.init(c);
        if (loaded) return;
        loaded = true;
        DISPLAY = font(c, "fonts/bricolage_extrabold.ttf", Typeface.DEFAULT_BOLD);
        DISPLAY_BOLD = font(c, "fonts/bricolage_bold.ttf", Typeface.DEFAULT_BOLD);
        BODY = font(c, "fonts/atkinson_regular.ttf", Typeface.DEFAULT);
        BODY_BOLD = font(c, "fonts/atkinson_bold.ttf", Typeface.DEFAULT_BOLD);
    }

    private static Typeface font(Context c, String path, Typeface fallback) {
        try { return Typeface.createFromAsset(c.getAssets(), path); } catch (Exception e) { return fallback; }
    }

    public static int px(Context c, float dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    public static void themeWindow(Activity a) {
        init(a);
        a.getWindow().setStatusBarColor(BG_TOP);
        a.getWindow().setNavigationBarColor(BG_BOTTOM);
        a.getWindow().setBackgroundDrawable(background());
        // Android 15+ draws apps edge to edge (behind the status and navigation bars): pad the content by the
        // bars (and the keyboard, when it's open) so nothing hides under them. Older Android does this itself.
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            android.view.View content = a.findViewById(android.R.id.content);
            if (content != null) content.setOnApplyWindowInsetsListener(new android.view.View.OnApplyWindowInsetsListener() {
                @Override public android.view.WindowInsets onApplyWindowInsets(android.view.View v, android.view.WindowInsets in) {
                    v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                            in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
                    return in;
                }
            });
        }
    }

    public static GradientDrawable background() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{BG_TOP, BG_BOTTOM, BG_BOTTOM});
    }

    public static GradientDrawable hero(Context c, float radiusDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TR_BL, HERO);
        d.setCornerRadius(px(c, radiusDp));
        d.setStroke(Math.max(1, px(c, 1)), 0x268E97F2);
        return d;
    }

    public static GradientDrawable rounded(Context c, int color, float radiusDp, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(px(c, radiusDp));
        if (stroke != 0) d.setStroke(Math.max(1, px(c, 1)), stroke);
        return d;
    }

    public static GradientDrawable gradient(Context c, int[] colors, float radiusDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        d.setCornerRadius(px(c, radiusDp));
        return d;
    }

    public static TextView pill(Context c, String label) {
        TextView b = new TextView(c);
        b.setText(Lang.t(label));
        b.setTextColor(TEXT_SOFT);
        b.setTextSize(14);
        b.setTypeface(BODY_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setPadding(px(c, 16), 0, px(c, 16), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(c, 42));
        lp.setMargins(px(c, 8), 0, 0, 0);
        b.setLayoutParams(lp);
        b.setBackground(rounded(c, PILL, 21, BORDER));
        pressEffect(b);
        return b;
    }

    /** Primary (indigo) pill, like ASCEND's accent buttons. */
    public static TextView primary(Context c, String label) {
        TextView b = pill(c, label);
        b.setBackground(gradient(c, INDIGO, 21));
        b.setTextColor(ON_ACCENT);
        return b;
    }

    public static void pressEffect(View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start();
                else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL)
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                return false;
            }
        });
    }

    public static TextView label(Context c, String s, float sp, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(Lang.t(s));
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(tf != null ? tf : BODY);
        return t;
    }

    /** Small uppercase-free brand overline used above screen titles. */
    public static TextView overline(Context c) {
        TextView t = label(c, BRAND, 12, INDIGO[0], BODY_BOLD);
        t.setLetterSpacing(0.08f);
        return t;
    }
}
