package com.fretfinder.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Reusable, consistent controls: icon buttons, nav items, segmented choices, switch rows, bottom sheets. */
public final class Kit {
    private Kit() {}

    public interface Choice { void chosen(int index); }

    static int px(Context c, float dp) { return Ui.px(c, dp); }

    /** Round icon button (e.g. ⋯, stage, play). */
    public static LinearLayout iconButton(Context c, IconView.Icon icon, int sizeDp, int[] grad) {
        LinearLayout b = new LinearLayout(c);
        b.setGravity(Gravity.CENTER);
        b.setBackground(grad != null ? Ui.gradient(c, grad, sizeDp / 2f) : Ui.rounded(c, Ui.PILL, sizeDp / 2f, Ui.BORDER));
        b.addView(new IconView(c, icon, grad != null ? Ui.ON_ACCENT : Ui.TEXT_SOFT, Math.round(sizeDp * 0.5f)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(c, sizeDp), px(c, sizeDp));
        lp.setMargins(px(c, 6), 0, 0, 0);
        b.setLayoutParams(lp);
        Ui.pressEffect(b);
        return b;
    }

    /** Compact pill with an icon and a label. */
    public static LinearLayout iconPill(Context c, IconView.Icon icon, String label, int[] grad) {
        LinearLayout b = new LinearLayout(c);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(px(c, 12), 0, px(c, 14), 0);
        int fg = grad != null ? Ui.ON_ACCENT : Ui.TEXT_SOFT;
        b.setBackground(grad != null ? Ui.gradient(c, grad, 18) : Ui.rounded(c, Ui.PILL, 18, Ui.BORDER));
        if (icon != null) b.addView(new IconView(c, icon, fg, 16));
        TextView t = Ui.label(c, label, 13, fg, Ui.BODY_BOLD);
        t.setSingleLine(true);
        t.setPadding(icon != null ? px(c, 6) : 0, 0, 0, 0);
        b.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(c, 36));
        lp.setMargins(0, 0, px(c, 6), 0);
        b.setLayoutParams(lp);
        Ui.pressEffect(b);
        return b;
    }

    /** Re-style an iconPill in place (keeps its click listener). */
    public static void stylePill(Context c, LinearLayout b, String label, int[] grad) {
        int fg = grad != null ? Ui.ON_ACCENT : Ui.TEXT_SOFT;
        b.setBackground(grad != null ? Ui.gradient(c, grad, 18) : Ui.rounded(c, Ui.PILL, 18, Ui.BORDER));
        for (int i = 0; i < b.getChildCount(); i++) {
            View v = b.getChildAt(i);
            if (v instanceof IconView) ((IconView) v).setColor(fg);
            if (v instanceof TextView) { ((TextView) v).setText(Lang.t(label)); ((TextView) v).setTextColor(fg); }
        }
    }

    /** Side-rail navigation item: icon in a soft tile with a small label under it. */
    public static LinearLayout navItem(Context c, IconView.Icon icon, String label, int[] accent, boolean active) {
        LinearLayout item = new LinearLayout(c);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        item.setPadding(0, px(c, 6), 0, px(c, 6));
        LinearLayout tile = new LinearLayout(c);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(active ? Ui.gradient(c, accent, 14)
                : Ui.rounded(c, (accent[0] & 0x00FFFFFF) | 0x24000000, 14, 0));
        tile.addView(new IconView(c, icon, active ? Ui.ON_ACCENT : accent[0], 22));
        item.addView(tile, new LinearLayout.LayoutParams(px(c, 46), px(c, 40)));
        TextView t = Ui.label(c, label, 10, active ? Ui.TEXT : Ui.TEXT_DIM, Ui.BODY_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(0, px(c, 4), 0, 0);
        item.addView(t, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        Ui.pressEffect(item);
        return item;
    }

    /** Segmented control: one rounded track, the selected option filled with the accent. */
    public static LinearLayout segmented(final Context c, final String[] options, int selected, final int[] accent, final Choice cb) {
        final LinearLayout track = new LinearLayout(c);
        track.setPadding(px(c, 3), px(c, 3), px(c, 3), px(c, 3));
        track.setBackground(Ui.rounded(c, 0xFF12151E, 20, Ui.BORDER));
        final TextView[] items = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            final int k = i;
            TextView t = Ui.label(c, options[i], 13, Ui.TEXT_SOFT, Ui.BODY_BOLD);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setPadding(px(c, 12), 0, px(c, 12), 0);
            t.setMinWidth(px(c, 56));
            items[i] = t;
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    select(c, items, k, accent);
                    if (cb != null) cb.chosen(k);
                }
            });
            track.addView(t, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(c, 32), 1f));
        }
        select(c, items, selected, accent);
        return track;
    }

    private static void select(Context c, TextView[] items, int k, int[] accent) {
        for (int i = 0; i < items.length; i++) {
            items[i].setBackground(i == k ? Ui.gradient(c, accent, 17) : null);
            items[i].setTextColor(i == k ? Ui.ON_ACCENT : Ui.TEXT_SOFT);
        }
    }

    /** A settings row: title (+ optional subtitle) on the left, control on the right. */
    public static LinearLayout row(Context c, String title, String sub, View control) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, px(c, 10), 0, px(c, 10));
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(Ui.label(c, title, 15, Ui.TEXT, Ui.BODY_BOLD));
        if (sub != null) {
            TextView s = Ui.label(c, sub, 12, Ui.TEXT_DIM, null);
            s.setLineSpacing(0, 1.1f);
            t.addView(s);
        }
        r.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (control != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(px(c, 12), 0, 0, 0);
            r.addView(control, lp);
        }
        return r;
    }

    /** Themed on/off switch. */
    public static Switch toggle(Context c, boolean on, final Choice cb) {
        Switch s = new Switch(c);
        s.setChecked(on);
        s.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{Ui.TEAL[0], 0xFFB8BEC8}));
        s.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{0x884CC4B2, 0xFF3A4260}));
        s.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) { if (cb != null) cb.chosen(v ? 1 : 0); }
        });
        return s;
    }

    /** Thin divider line. */
    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(Ui.BORDER);
        v.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, px(c, 1))));
        return v;
    }

    /** Small section heading inside sheets. */
    public static TextView heading(Context c, String s) {
        TextView t = Ui.label(c, s, 12, Ui.INDIGO[0], Ui.BODY_BOLD);
        t.setLetterSpacing(0.08f);
        t.setPadding(0, px(c, 16), 0, px(c, 2));
        return t;
    }

    /** Sheet that slides up from the bottom, with rounded top corners, a grab handle and a title. */
    public static Dialog sheet(Activity a, String title, View content) {
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF1A2038, Ui.CARD});
        float r = px(a, 26);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(bg);
        box.setPadding(px(a, 20), px(a, 8), px(a, 20), px(a, 18));
        View handle = new View(a);
        handle.setBackground(Ui.rounded(a, 0xFF3A4260, 3, 0));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(px(a, 40), px(a, 5));
        hl.gravity = Gravity.CENTER_HORIZONTAL;
        hl.setMargins(0, 0, 0, px(a, 10));
        box.addView(handle, hl);
        if (title != null) box.addView(Ui.label(a, title, 22, Ui.TEXT, Ui.DISPLAY));
        ScrollView sv = new ScrollView(a);
        sv.addView(content);
        box.addView(sv);
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
        }
        d.show();
        if (w != null) {
            int width = Math.min(a.getResources().getDisplayMetrics().widthPixels, px(a, 620));
            w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.55f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        return d;
    }

    /** A tappable action row inside a sheet: icon tile, label, optional chevron. */
    public static LinearLayout actionRow(Context c, IconView.Icon icon, String label, int[] accent) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, px(c, 8), 0, px(c, 8));
        LinearLayout tile = new LinearLayout(c);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(Ui.rounded(c, (accent[0] & 0x00FFFFFF) | 0x26000000, 12, 0));
        tile.addView(new IconView(c, icon, accent[0], 20));
        r.addView(tile, new LinearLayout.LayoutParams(px(c, 40), px(c, 40)));
        TextView t = Ui.label(c, label, 15, Ui.TEXT, Ui.BODY_BOLD);
        t.setPadding(px(c, 14), 0, 0, 0);
        r.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(Ui.label(c, "›", 20, Ui.TEXT_FAINT, Ui.BODY_BOLD));
        Ui.pressEffect(r);
        return r;
    }
}
