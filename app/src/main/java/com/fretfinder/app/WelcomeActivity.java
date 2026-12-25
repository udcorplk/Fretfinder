package com.fretfinder.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * First-run tour: four short screens (find notes, songs with chords, listen and write, tune and practise),
 * swipe or tap Next, Skip any time. The first screen also offers English or Sinhala.
 */
public class WelcomeActivity extends Activity {

    public static boolean needed(Context c) { return !c.getSharedPreferences("app", MODE_PRIVATE).getBoolean("welcomed", false); }

    private int page = 0;
    private FrameLayout stage;
    private LinearLayout dots;
    private TextView next;
    private float downX;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.themeWindow(this);
        page = state == null ? 0 : state.getInt("page", 0);
        build();
    }

    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); out.putInt("page", page); }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.background());
        root.setPadding(px(22), px(18), px(22), px(22));

        LinearLayout top = row();
        TextView brand = Ui.label(this, "UDCORP  FRETFINDER", 11, 0xFF8E97F2, Ui.BODY_BOLD);
        brand.setLetterSpacing(0.16f);
        top.addView(brand, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView skip = Ui.label(this, Lang.t("Skip"), 14, Ui.TEXT_DIM, Ui.BODY_BOLD);
        skip.setPadding(px(10), px(6), px(4), px(6));
        skip.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { done(); } });
        top.addView(skip);
        root.addView(top);

        stage = new FrameLayout(this);
        root.addView(stage, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        stage.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) downX = e.getX();
                else if (e.getAction() == MotionEvent.ACTION_UP) {
                    float dx = e.getX() - downX;
                    if (dx < -px(60)) go(page + 1); else if (dx > px(60)) go(page - 1);
                }
                return true;
            }
        });

        LinearLayout bottom = row();
        dots = row();
        bottom.addView(dots, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        next = Ui.label(this, "", 15, Ui.ON_ACCENT, Ui.BODY_BOLD);
        next.setGravity(Gravity.CENTER);
        next.setPadding(px(26), 0, px(26), 0);
        next.setBackground(Ui.gradient(this, Ui.INDIGO, 24));
        Ui.pressEffect(next);
        next.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (page == 3) done(); else go(page + 1); } });
        bottom.addView(next, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(50)));
        root.addView(bottom);
        setContentView(root);
        show(false);
    }

    private void go(int p) {
        if (p < 0 || p > 3 || p == page) return;
        page = p;
        show(true);
    }

    private void show(boolean animate) {
        stage.removeAllViews();
        View v = pageView(page);
        stage.addView(v, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        if (animate) { v.setAlpha(0f); v.setTranslationX(px(24)); v.animate().alpha(1f).translationX(0).setDuration(260).start(); }
        dots.removeAllViews();
        for (int i = 0; i < 4; i++) {
            View d = new View(this);
            d.setBackground(Ui.rounded(this, i == page ? 0xFF8E97F2 : 0xFF2A3048, 4, 0));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(i == page ? 22 : 8), px(8));
            lp.setMargins(0, 0, px(6), 0);
            dots.addView(d, lp);
        }
        next.setText(page == 3 ? Lang.t("Get started") : Lang.t("Next") + "  →");
    }

    private View pageView(int p) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        int[] accent = p == 0 ? Ui.INDIGO : p == 1 ? Ui.AMBER : p == 2 ? Ui.BLUE : Ui.TEAL;

        // picture card
        LinearLayout art = new LinearLayout(this);
        art.setOrientation(LinearLayout.VERTICAL);
        art.setGravity(Gravity.CENTER);
        art.setPadding(px(18), px(18), px(18), px(18));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF1C3170, 0xFF14214D});
        bg.setCornerRadius(px(28));
        bg.setStroke(Math.max(1, px(1)), 0xFF2E4384);
        art.setBackground(bg);
        if (p == 0) {
            MiniFretboardView fb = new MiniFretboardView(this);
            fb.setChord("G");
            art.addView(fb, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout notes = row();
            notes.setGravity(Gravity.CENTER);
            notes.setPadding(0, px(12), 0, 0);
            for (String n : new String[]{"C", "D", "E", "G", "A"}) {
                TextView c = Ui.label(this, n, 14, n.equals("G") ? Ui.ON_ACCENT : Ui.TEXT, Ui.BODY_BOLD);
                c.setGravity(Gravity.CENTER);
                c.setBackground(n.equals("G") ? Ui.gradient(this, Ui.INDIGO, 15) : Ui.rounded(this, 0x33000000, 15, 0x332E4384));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(38), px(30));
                lp.setMargins(px(3), 0, px(3), 0);
                notes.addView(c, lp);
            }
            art.addView(notes);
        } else if (p == 1) {
            String[][] lines = {{"G           D", "mama oba haa"}, {"Em          C", "lassana handa"}};
            for (String[] l : lines) {
                TextView ch = Ui.label(this, l[0], 16, Ui.AMBER[0], Ui.BODY_BOLD);
                ch.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
                art.addView(ch, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                TextView ly = Ui.label(this, l[1], 16, Ui.HERO_INK, null);
                ly.setTypeface(android.graphics.Typeface.MONOSPACE);
                ly.setPadding(0, 0, 0, px(10));
                art.addView(ly, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            LinearLayout chips = row();
            for (String s : new String[]{"Key −/+", "Capo", "×2", "සිංහල"}) {
                TextView c = Ui.label(this, s, 12, Ui.HERO_INK, Ui.BODY_BOLD);
                c.setPadding(px(10), px(5), px(10), px(5));
                c.setBackground(Ui.rounded(this, 0x33000000, 12, 0x552E4384));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, px(6), 0);
                chips.addView(c, lp);
            }
            art.addView(chips);
        } else {
            LinearLayout circle = new LinearLayout(this);
            circle.setGravity(Gravity.CENTER);
            GradientDrawable g = Ui.gradient(this, accent, 60);
            g.setShape(GradientDrawable.OVAL);
            circle.setBackground(g);
            circle.addView(new IconView(this, p == 2 ? IconView.Icon.WAVE : IconView.Icon.TUNER, Ui.ON_ACCENT, 54));
            art.addView(circle, new LinearLayout.LayoutParams(px(120), px(120)));
            TextView sub = Ui.label(this, p == 2 ? "G   ·   D   ·   Em   ·   C" : "A2   ±0 ¢   ✓", 15, Ui.HERO_INK, Ui.BODY_BOLD);
            sub.setPadding(0, px(14), 0, 0);
            art.addView(sub);
        }
        v.addView(art, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        String[] titles = {"Find every note", "Songs with chords", "Listen and write", "Tune and practise"};
        String[] texts = {
                "Tap a fret or play a note, and FretFinder shows every place it lives on the neck.",
                "Sinhala and English songs with chords over the right words. Change key, add a capo, auto-scroll and play along.",
                "Play a song near your phone and get its chords and words written down for you.",
                "A precise strobe tuner, and quick games for notes and chord changes. A few minutes a day adds up."};
        TextView t = Ui.label(this, Lang.t(titles[p]), 28, Ui.TEXT, Ui.DISPLAY);
        t.setPadding(0, px(26), 0, px(8));
        v.addView(t);
        TextView d = Ui.label(this, Lang.t(texts[p]), 16, Ui.TEXT_SOFT, null);
        d.setLineSpacing(0, 1.2f);
        v.addView(d);

        if (p == 0) {   // language
            LinearLayout lang = row();
            lang.setPadding(0, px(22), 0, 0);
            lang.addView(Kit.segmented(this, new String[]{"English", "සිංහල"}, Lang.sinhala() ? 1 : 0, Ui.INDIGO, new Kit.Choice() {
                @Override public void chosen(int i) {
                    if ((i == 1) != Lang.sinhala()) { Lang.setSinhala(WelcomeActivity.this, i == 1); build(); }
                }
            }));
            v.addView(lang);
        }
        return v;
    }

    private void done() {
        getSharedPreferences("app", MODE_PRIVATE).edit().putBoolean("welcomed", true).apply();
        finish();
    }

    @Override public void onBackPressed() { if (page > 0) go(page - 1); else done(); }

    /** Newer Android may close the tour with Back without calling onBackPressed: count it as seen either way. */
    @Override protected void onDestroy() {
        if (isFinishing()) getSharedPreferences("app", MODE_PRIVATE).edit().putBoolean("welcomed", true).apply();
        super.onDestroy();
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private int px(float dp) { return Ui.px(this, dp); }
}
