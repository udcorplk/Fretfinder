package com.fretfinder.app;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Bottom panel for choosing songs (e.g. the songs in a setlist): search, tidy rows with title and artist,
 * round tick marks, and a Done button that shows how many are picked. Replaces Android's plain tick list.
 */
public final class SongPicker {
    public interface Done { void picked(Set<String> ids); }

    private final Activity a;
    private final List<SongLibrary.Song> songs;
    private final Set<String> picked;
    private final LinearLayout list;
    private final TextView count, doneBtn;
    private String query = "";
    private boolean onlyPicked;
    private final TextView[] filter = new TextView[2];

    public static void show(Activity a, String title, List<SongLibrary.Song> songs, Set<String> selected, Done done) {
        new SongPicker(a, title, songs, selected, done);
    }

    private SongPicker(final Activity a, String title, List<SongLibrary.Song> songs, Set<String> selected, final Done done) {
        this.a = a;
        this.songs = songs;
        this.picked = new LinkedHashSet<String>(selected);
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF1A2038, Ui.CARD});
        float r = px(26);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(bg);
        box.setPadding(px(18), px(8), px(18), px(16));

        View handle = new View(a);
        handle.setBackground(Ui.rounded(a, 0xFF3A4260, 3, 0));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(px(40), px(5));
        hl.gravity = Gravity.CENTER_HORIZONTAL;
        hl.setMargins(0, 0, 0, px(10));
        box.addView(handle, hl);

        // title + how many picked
        TextView t = Ui.label(a, title, 22, Ui.TEXT, Ui.DISPLAY);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(t);
        count = Ui.label(a, "", 13, Ui.TEXT_DIM, Ui.BODY_BOLD);
        count.setPadding(0, px(2), 0, px(12));
        box.addView(count);

        // search
        LinearLayout search = new LinearLayout(a);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setPadding(px(14), 0, px(10), 0);
        search.setBackground(Ui.rounded(a, Ui.PILL, 16, Ui.BORDER));
        search.addView(Ui.label(a, "⌕", 18, Ui.TEXT_FAINT, Ui.BODY_BOLD));
        final EditText q = new EditText(a);
        q.setHint(Lang.t("Search songs or artists"));
        q.setHintTextColor(Ui.TEXT_FAINT);
        q.setTextColor(Ui.TEXT);
        q.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        q.setTypeface(Ui.BODY);
        q.setSingleLine(true);
        q.setBackground(null);
        q.setPadding(px(10), px(10), px(4), px(10));
        search.addView(q, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(search, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(46)));

        // All / Picked
        LinearLayout chips = new LinearLayout(a);
        chips.setPadding(0, px(10), 0, px(6));
        String[] names = {Lang.t("All songs"), Lang.t("Picked")};
        for (int i = 0; i < 2; i++) {
            final int which = i;
            filter[i] = Ui.label(a, names[i], 13, Ui.TEXT, Ui.BODY_BOLD);
            filter[i].setPadding(px(14), px(6), px(14), px(6));
            filter[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { onlyPicked = which == 1; refresh(); }
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cl.setMargins(0, 0, px(8), 0);
            chips.addView(filter[i], cl);
        }
        box.addView(chips);

        // the list (scrolls; the buttons stay put)
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(list);
        int maxList = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.52f);
        box.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxList));

        // buttons
        LinearLayout foot = new LinearLayout(a);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(0, px(12), 0, 0);
        TextView cancel = Ui.pill(a, "Cancel");
        cancel.setGravity(Gravity.CENTER);
        cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, px(48), 1f);
        cl.setMargins(0, 0, px(10), 0);
        foot.addView(cancel, cl);
        doneBtn = Ui.primary(a, "Done");
        doneBtn.setGravity(Gravity.CENTER);
        doneBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); done.picked(picked); }
        });
        foot.addView(doneBtn, new LinearLayout.LayoutParams(0, px(48), 2f));
        box.addView(foot);

        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable e) { query = e.toString().trim(); refresh(); }
        });

        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        refresh();
        d.show();
        if (w != null) {
            int width = Math.min(a.getResources().getDisplayMetrics().widthPixels, px(620));
            w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.55f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
    }

    private void refresh() {
        int n = picked.size();
        count.setText(n == 0 ? Lang.t("No songs picked yet") : n + " " + Lang.t(n == 1 ? "song picked" : "songs picked"));
        doneBtn.setText(n == 0 ? Lang.t("Done") : Lang.t("Done") + "  ·  " + n);
        for (int i = 0; i < 2; i++) {
            boolean on = (i == 1) == onlyPicked;
            filter[i].setBackground(on ? Ui.rounded(a, 0x334F5BD5, 14, 0xFF8E97F2) : Ui.rounded(a, Ui.PILL, 14, Ui.BORDER));
            filter[i].setTextColor(on ? Ui.TEXT : Ui.TEXT_DIM);
        }
        list.removeAllViews();
        int shown = 0;
        for (final SongLibrary.Song s : songs) {
            if (onlyPicked && !picked.contains(s.id)) continue;
            if (!query.isEmpty() && !Singlish.matches(s.title + " " + s.artist, query)) continue;
            list.addView(row(s));
            shown++;
        }
        if (shown == 0) {
            TextView e = Ui.label(a, onlyPicked ? Lang.t("No songs picked yet") : Lang.t("No songs match"), 14, Ui.TEXT_DIM, null);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, px(30), 0, px(30));
            list.addView(e);
        }
    }

    private View row(final SongLibrary.Song s) {
        final boolean on = picked.contains(s.id);
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(12), px(10), px(12), px(10));
        r.setBackground(on ? Ui.rounded(a, 0x264F5BD5, 16, 0x808E97F2) : Ui.rounded(a, 0x00000000, 16, 0));

        // round tick
        TextView tick = new TextView(a);
        tick.setGravity(Gravity.CENTER);
        tick.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tick.setTypeface(Ui.BODY_BOLD);
        if (on) {
            tick.setText("✓");
            tick.setTextColor(Ui.ON_ACCENT);
            GradientDrawable g = Ui.gradient(a, Ui.INDIGO, 13);
            g.setShape(GradientDrawable.OVAL);
            tick.setBackground(g);
        } else {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setStroke(px(2), 0xFF4A5170);
            tick.setBackground(g);
        }
        r.addView(tick, new LinearLayout.LayoutParams(px(26), px(26)));

        LinearLayout text = new LinearLayout(a);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(px(14), 0, 0, 0);
        TextView title = Ui.label(a, s.title, 15, Ui.TEXT, Ui.BODY_BOLD);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(title);
        if (!s.artist.isEmpty()) {
            TextView artist = Ui.label(a, s.artist, 12, on ? Ui.TEXT_SOFT : Ui.TEXT_DIM, null);
            artist.setSingleLine(true);
            artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
            artist.setPadding(0, px(2), 0, 0);
            text.addView(artist);
        }
        r.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (picked.contains(s.id)) picked.remove(s.id); else picked.add(s.id);
                refresh();
            }
        });
        LinearLayout wrap = new LinearLayout(a);
        wrap.setPadding(0, px(2), 0, px(2));
        wrap.addView(r, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private int px(float dp) { return (int) (dp * a.getResources().getDisplayMetrics().density + 0.5f); }
}
