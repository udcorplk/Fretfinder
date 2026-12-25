package com.fretfinder.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.graphics.Rect;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shows a song: chords over words, tabs, chord diagrams, transpose, and adjustable auto-scroll. */
public class SongViewActivity extends Activity {
    public static final String EXTRA_ID = "id";
    /** Play through a setlist: its id, the starting position, and whether to open in stage mode. */
    public static final String EXTRA_SET = "set", EXTRA_POS = "pos", EXTRA_STAGE = "stage";

    private SongLibrary lib;
    private String currentId;
    private SongLibrary.Setlist setlist;          // null when not playing a set
    private List<String> setSongs = new java.util.ArrayList<String>();
    private int setPos = 0;
    private boolean stage = false;
    private int dim = 0;                           // 0 = normal, 1 = dimmed, 2 = very dim
    private static final float[] DIM_LEVELS = {-1f, 0.45f, 0.12f};
    private int capo = 0;
    private float textScale = 1f;
    private GestureDetector swipe;
    private boolean swipeOk = true;
    private SongLibrary.Song song;
    private List<SongParser.Block> blocks;
    private SharedPreferences prefs;
    private int semis = 0;
    private int speed = 30;           // 1..100
    private boolean playing = false;
    private boolean asTyped = false;
    private float scrollAcc = 0;
    private long lastTick = 0;
    private int lengthSec = 0;                     // 0 = manual speed
    private SeekBar speedBar;

    private final Metronome metronome = new Metronome();

    private ScrollView scroll;
    private LinearLayout sheet, chordBar, sectionBar;
    private final java.util.List<TextView> sectionHeaders = new java.util.ArrayList<TextView>();
    private final java.util.Map<String, TextView> sectionButtons = new java.util.LinkedHashMap<String, TextView>();
    private String activeSection = null;
    private TextView keyLabel, playBtn, speedLabel;
    private LinearLayout capoBanner, capoPill, metroPill, lengthPill;
    private final Handler handler = new Handler();

    private final Runnable scroller = new Runnable() {
        @Override public void run() {
            if (!playing) return;
            try { if (!tick()) return; tickFails = 0; }
            catch (RuntimeException e) {                       // skip this step and keep scrolling; give up only if it never works
                CrashLog.handled(SongViewActivity.this, "auto-scroll", e);
                if (++tickFails > 60) { setPlaying(false); return; }
            }
            handler.postDelayed(this, 16);
        }

        private int tickFails;

        /** One small scroll step; false when the song has ended. */
        private boolean tick() {
            long now = android.os.SystemClock.uptimeMillis();
            float dt = lastTick == 0 ? 16 : Math.min(100, now - lastTick);   // real time, so slow phones keep pace
            lastTick = now;
            scrollAcc += pxPerMs() * dt;
            int step = (int) scrollAcc;
            scrollAcc -= step;
            if (step > 0) scroll.scrollBy(0, step);
            if (lengthSec > 0 && speedLabel != null) speedLabel.setText(timeLeftText());
            View child = scroll.getChildAt(0);
            if (child != null && scroll.getScrollY() + scroll.getHeight() >= child.getHeight()) { setPlaying(false); return false; }
            return true;
        }
    };

    /** How far the song can scroll (from the top to where the last line reaches the screen). */
    private int scrollRange() {
        View child = scroll.getChildAt(0);
        return child == null ? 1 : Math.max(1, child.getHeight() - scroll.getHeight());
    }

    private float pxPerMs() {
        if (lengthSec > 0) return scrollRange() / (lengthSec * 1000f);
        return pxPerTick(speed) / 16f;
    }

    private String timeLeftText() {
        float rate = pxPerMs();
        int left = (int) Math.max(0, (scrollRange() - scroll.getScrollY()) / Math.max(1e-4f, rate) / 1000f);
        return playing ? fmt(left) + " " + Lang.t("left") : fmt(lengthSec);
    }

    private static String fmt(int sec) { return (sec / 60) + ":" + String.format(Locale.US, "%02d", sec % 60); }

    /** 1 → about 6 dp/s (slow ballad), 100 → about 190 dp/s; curved so low speeds have fine control. */
    private float pxPerTick(int s) {
        float dpPerSec = 6f + 184f * (float) Math.pow((s - 1) / 99f, 1.7);
        return dpPerSec * getResources().getDisplayMetrics().density * 0.016f;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.themeWindow(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        lib = new SongLibrary(this);
        prefs = getSharedPreferences("viewer", MODE_PRIVATE);
        asTyped = prefs.getBoolean("asTyped", false);
        Intent in = getIntent();
        currentId = in.getStringExtra(EXTRA_ID);
        setlist = lib.findSetlist(in.getStringExtra(EXTRA_SET));
        if (setlist != null) {
            for (String id : setlist.songIds) if (lib.find(id) != null) setSongs.add(id);
            setPos = Math.max(0, Math.min(setSongs.size() - 1, in.getIntExtra(EXTRA_POS, 0)));
            if (!setSongs.isEmpty()) currentId = setSongs.get(setPos);
        }
        stage = in.getBooleanExtra(EXTRA_STAGE, setlist != null);
        if (state != null) {
            currentId = state.getString("cur", currentId);
            setPos = state.getInt("pos", setPos);
            stage = state.getBoolean("stage", stage);
        }
        swipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) {
                swipeOk = !insideSideScroller(getWindow().getDecorView(), e.getRawX(), e.getRawY());
                return false;
            }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (setlist == null || !swipeOk || a == null || b == null) return false;
                float dx = b.getX() - a.getX(), dy = b.getY() - a.getY();
                if (Math.abs(dx) > px(90) && Math.abs(dx) > 2 * Math.abs(dy) && Math.abs(vx) > px(500)) {
                    if (dx < 0) nextSong(); else prevSong();
                    return true;
                }
                return false;
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("cur", currentId);
        out.putInt("pos", setPos);
        out.putBoolean("stage", stage);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadSong();
    }

    private void loadSong() {
        song = lib.find(currentId);
        if (song == null) { finish(); return; }
        android.content.SharedPreferences app = getSharedPreferences("app", MODE_PRIVATE);
        StringBuilder recent = new StringBuilder(song.id);     // most recent first, up to 10
        int kept = 1;
        for (String id : app.getString("recent", "").split(","))
            if (!id.isEmpty() && !id.equals(song.id) && kept < 10) { recent.append(',').append(id); kept++; }
        app.edit().putString("last_song", song.id).putString("recent", recent.toString()).apply();
        semis = SongSettings.semis(this, song.id);
        capo = SongSettings.capo(this, song.id);
        speed = SongSettings.speed(this, song.id);
        lengthSec = SongSettings.length(this, song.id);
        int bpm = SongSettings.bpm(this, song.id);
        if (bpm > 0 && !metronome.isRunning()) metronome.setBpm(bpm);
        SongParser.Measurer ms = editorMeasurer();
        String text = SettingsSheet.sinhalaWords(this) ? SinhalaScript.convertSheet(song.body, ms) : song.body;
        blocks = SongParser.parse(text, ms);
        build();
        applyDim();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // remember how far through the song you were (shown on Home)
        if (song != null && scroll != null && scroll.getChildCount() > 0) {
            int range = scroll.getChildAt(0).getHeight() - scroll.getHeight();
            float f = range <= 0 ? 0 : Math.max(0, Math.min(1, scroll.getScrollY() / (float) range));
            getSharedPreferences("viewer", MODE_PRIVATE).edit().putFloat("pos_" + song.id, f).apply();
        }
        setPlaying(false);
        if (isFinishing()) metronome.stop();
    }

    /** Measures text exactly as the song editor draws it, so chords land where they were typed. */
    private SongParser.Measurer editorMeasurer() {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.MONOSPACE);
        p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, SongEditActivity.EDITOR_SP, getResources().getDisplayMetrics()));
        return new SongParser.Measurer() {
            @Override public float width(String s) { return p.measureText(s); }
        };
    }

    private void build() {
        textScale = stage ? 1.35f : 1f;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        if (stage) root.setBackgroundColor(0xFF000000); else root.setBackground(Ui.background());
        root.setPadding(px(stage ? 10 : 14), px(stage ? 8 : 10), px(stage ? 10 : 14), 0);

        if (stage) buildStageBar(root); else buildNormalControls(root);

        // section buttons: Verse 1, Chorus, Verse 2 ... (jump to that part of the song)
        HorizontalScrollView ss = new HorizontalScrollView(this);
        ss.setHorizontalScrollBarEnabled(false);
        sectionBar = row();
        sectionBar.setPadding(0, px(8), 0, 0);
        ss.addView(sectionBar);
        root.addView(ss);

        // chords used in this song
        HorizontalScrollView chs = new HorizontalScrollView(this);
        chs.setHorizontalScrollBarEnabled(false);
        chordBar = row();
        chordBar.setPadding(0, px(6), 0, px(6));
        chs.addView(chordBar);
        root.addView(chs);

        scroll = new ScrollView(this);
        sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(px(4), px(8), px(4), px(240));
        scroll.addView(sheet);
        // touching the song while it scrolls pauses it, so you can read ahead or go back
        scroll.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (playing && e.getAction() == MotionEvent.ACTION_DOWN) setPlaying(false);
                return false;
            }
        });
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        alongBar = alongPanel();
        root.addView(alongBar);
        if (!stage) root.addView(playerBar());
        scroll.getViewTreeObserver().addOnScrollChangedListener(new android.view.ViewTreeObserver.OnScrollChangedListener() {
            @Override public void onScrollChanged() { updateActiveSection(); updateAlong(); }
        });

        setContentView(root);
        setPlaying(false);
        render();
    }

    private void buildNormalControls(LinearLayout root) {
        // header: back · title · stage · more
        LinearLayout header = row();
        LinearLayout back = Kit.iconButton(this, IconView.Icon.BACK, 40, null);
        ((LinearLayout.LayoutParams) back.getLayoutParams()).setMargins(0, 0, px(10), 0);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        header.addView(back);
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.label(this, song.title, 20, Ui.TEXT, Ui.DISPLAY);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(title);
        String sub = setlist != null ? setlist.name + "  ·  " + (setPos + 1) + " / " + setSongs.size() : song.artist;
        if (!sub.isEmpty()) {
            TextView st = Ui.label(this, sub, 12, Ui.TEXT_DIM, null);
            st.setSingleLine(true);
            t.addView(st);
        }
        header.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout stageBtn = Kit.iconButton(this, IconView.Icon.STAGE, 40, null);
        stageBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { setStage(true); } });
        header.addView(stageBtn);
        LinearLayout more = Kit.iconButton(this, IconView.Icon.MORE, 40, null);
        more.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { optionsSheet(); } });
        header.addView(more);
        root.addView(header);

        // tools: [− Key +]  Capo  Metronome  Length
        HorizontalScrollView cs = new HorizontalScrollView(this);
        cs.setHorizontalScrollBarEnabled(false);
        LinearLayout tools = row();
        tools.setPadding(0, px(10), 0, 0);
        LinearLayout key = new LinearLayout(this);
        key.setGravity(Gravity.CENTER_VERTICAL);
        key.setBackground(Ui.rounded(this, Ui.PILL, 18, Ui.BORDER));
        TextView down = keyStep("−", -1);
        key.addView(down, new LinearLayout.LayoutParams(px(36), px(36)));
        keyLabel = Ui.label(this, "", 13, Ui.TEXT, Ui.BODY_BOLD);
        keyLabel.setGravity(Gravity.CENTER);
        keyLabel.setSingleLine(true);
        keyLabel.setMinWidth(px(64));
        key.addView(keyLabel);
        key.addView(keyStep("+", 1), new LinearLayout.LayoutParams(px(36), px(36)));
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(36));
        kl.setMargins(0, 0, px(6), 0);
        tools.addView(key, kl);
        capoPill = Kit.iconPill(this, null, "Capo ▾", null);
        capoPill.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { chooseCapo(); } });
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        pl.setMargins(0, 0, px(6), 0);
        capoPill.setGravity(Gravity.CENTER);
        tools.addView(capoPill, pl);
        metroPill = Kit.iconPill(this, null, "♩ Metronome", null);
        metroPill.setGravity(Gravity.CENTER);
        metroPill.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { metronomeDialog(); } });
        tools.addView(metroPill, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        cs.setFillViewport(true);
        cs.addView(tools);
        root.addView(cs);
        updateMetroBtn(false);

        // slim capo line (only when a capo is on)
        capoBanner = row();
        capoBanner.setPadding(px(12), px(6), px(6), px(6));
        capoBanner.setBackground(Ui.rounded(this, 0x22E8A84C, 14, 0x77E8A84C));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bl.setMargins(0, px(8), 0, 0);
        root.addView(capoBanner, bl);
    }

    private TextView keyStep(String label, final int delta) {
        TextView b = Ui.label(this, label, 18, Ui.TEXT_SOFT, Ui.BODY_BOLD);
        b.setGravity(Gravity.CENTER);
        Ui.pressEffect(b);
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { setSemis(semis + delta); } });
        return b;
    }

    /** Bottom player bar: round play button, speed slider, speed / time left. */
    private View playerBar() {
        LinearLayout bar = row();
        bar.setPadding(px(10), px(8), px(14), px(10));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Ui.CARD);
        float r = px(20);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setStroke(Math.max(1, px(1)), Ui.BORDER);
        bar.setBackground(bg);
        playBtn = Ui.label(this, "▶", 18, Ui.ON_ACCENT, Ui.BODY_BOLD);
        playBtn.setGravity(Gravity.CENTER);
        Ui.pressEffect(playBtn);
        playBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { setPlaying(!playing); } });
        bar.addView(playBtn, new LinearLayout.LayoutParams(px(48), px(48)));
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setPadding(px(6), 0, 0, 0);
        SeekBar sb = new SeekBar(this);
        speedBar = sb;
        sb.setMax(99);
        sb.setProgress(speed - 1);
        sb.setProgressTintList(ColorStateList.valueOf(Ui.TEAL[0]));
        sb.setThumbTintList(ColorStateList.valueOf(Ui.TEAL[0]));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.BORDER));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                speed = p + 1;
                if (fromUser && lengthSec > 0) {
                    lengthSec = 0;
                    SongSettings.setLength(SongViewActivity.this, song.id, 0);
                    updateLengthUi();
                }
                speedLabel.setText(speedText());
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { SongSettings.setSpeed(SongViewActivity.this, song.id, speed); }
        });
        mid.addView(sb, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(30)));
        TextView hint = Ui.label(this, Lang.t("Auto-scroll speed"), 11, Ui.TEXT_FAINT, Ui.BODY_BOLD);
        hint.setPadding(px(16), 0, 0, 0);
        mid.addView(hint);
        bar.addView(mid, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        speedLabel = Ui.label(this, speedText(), 14, Ui.TEXT, Ui.BODY_BOLD);
        speedLabel.setGravity(Gravity.END);
        speedLabel.setMinWidth(px(60));
        speedLabel.setSingleLine(true);
        bar.addView(speedLabel);
        // song length sets the scroll speed, so it lives here with the speed
        lengthPill = Kit.iconPill(this, null, "⏱ Length", null);
        lengthPill.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { askLength(); } });
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ll.setMargins(px(10), 0, 0, 0);
        bar.addView(lengthPill, ll);
        updateLengthUi();
        return bar;
    }

    /** ⋯ panel for this song: edit, setlist, layout, pedal settings, delete. */
    private void optionsSheet() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];
        if (!song.builtin) {
            final boolean si = SettingsSheet.sinhalaWords(this) && SinhalaScript.hasLatin(song.body);
            LinearLayout edit = Kit.actionRow(this, IconView.Icon.EDIT, Lang.t(si ? "Edit in Sinhala letters" : "Edit song"), Ui.INDIGO);
            edit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    holder[0].dismiss();
                    Intent i = new Intent(SongViewActivity.this, SongEditActivity.class);
                    i.putExtra(SongEditActivity.EXTRA_ID, song.id);
                    if (si) i.putExtra(SongEditActivity.EXTRA_SINHALA, true);
                    startActivity(i);
                }
            });
            body.addView(edit);
        }
        LinearLayout set = Kit.actionRow(this, IconView.Icon.LIST, Lang.t("Add to a setlist"), Ui.ROSE);
        set.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { holder[0].dismiss(); addToSetlist(); } });
        body.addView(set);
        LinearLayout share = Kit.actionRow(this, IconView.Icon.UPLOAD, Lang.t("Share song"), Ui.BLUE);
        share.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { holder[0].dismiss(); SongShare.menu(SongViewActivity.this, song); } });
        body.addView(share);
        LinearLayout stageRow = Kit.actionRow(this, IconView.Icon.STAGE, Lang.t("Stage mode"), Ui.TEAL);
        stageRow.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { holder[0].dismiss(); setStage(true); } });
        body.addView(stageRow);
        body.addView(Kit.divider(this));
        body.addView(Kit.row(this, Lang.t("Chord layout"), Lang.t("Wrap fits the screen. As typed keeps your spacing."),
                Kit.segmented(this, new String[]{Lang.t("Wrap"), Lang.t("As typed")}, asTyped ? 1 : 0, Ui.INDIGO, new Kit.Choice() {
                    @Override public void chosen(int i) { asTyped = i == 1; prefs.edit().putBoolean("asTyped", asTyped).apply(); render(); }
                })));
        body.addView(Kit.divider(this));
        body.addView(Kit.row(this, Lang.t("Play-along"), Lang.t("While scrolling, highlight the line and show the chord now and next"),
                Kit.toggle(this, alongEnabled(), new Kit.Choice() {
                    @Override public void chosen(int on) {
                        getSharedPreferences("viewer", MODE_PRIVATE).edit().putBoolean("play_along", on == 1).apply();
                        setPlaying(playing);
                    }
                })));
        body.addView(Kit.divider(this));
        body.addView(Kit.row(this, Lang.t("Words in Sinhala letters"), Lang.t("Converts Singlish when shown; your saved song doesn't change"),
                Kit.toggle(this, SettingsSheet.sinhalaWords(this), new Kit.Choice() {
                    @Override public void chosen(int on) { SettingsSheet.setSinhalaWords(SongViewActivity.this, on == 1); loadSong(); }
                })));
        body.addView(Kit.divider(this));
        LinearLayout pedal = Kit.actionRow(this, IconView.Icon.SETTINGS, Lang.t("Pedal and other settings"), Ui.VIOLET);
        pedal.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { holder[0].dismiss(); SettingsSheet.show(SongViewActivity.this, new Runnable() { @Override public void run() { loadSong(); } }); } });
        body.addView(pedal);
        if (!song.builtin) {
            LinearLayout del = Kit.actionRow(this, IconView.Icon.TRASH, Lang.t("Delete song"), new int[]{Ui.BAD, Ui.BAD});
            del.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { holder[0].dismiss(); confirmDelete(); } });
            body.addView(del);
        }
        holder[0] = Kit.sheet(this, song.title, body);
    }

    private void updateCapoBanner() {
        if (capoBanner == null || stage) return;
        capoBanner.removeAllViews();
        if (capo == 0) { capoBanner.setVisibility(View.GONE); return; }
        capoBanner.setVisibility(View.VISIBLE);
        String snd = semis % 12 == 0 ? Lang.t("original key") : (semis > 0 ? "+" : "") + semis;
        TextView t = Ui.label(this, (Lang.sinhala() ? "කැපෝ " : "Capo on fret ") + capo + "  ·  " + Lang.t("play the shapes shown") + "  ·  " + Lang.t("sounds in") + " " + snd, 12, Ui.AMBER[0], Ui.BODY_BOLD);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        capoBanner.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView x = Ui.label(this, "✕", 14, Ui.AMBER[0], Ui.BODY_BOLD);
        x.setGravity(Gravity.CENTER);
        x.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { setCapo(0); } });
        capoBanner.addView(x, new LinearLayout.LayoutParams(px(32), px(24)));
    }

    /** Stage mode: one slim bar (exit, title, previous/next song, dim, scroll) and big text on black. */
    private void buildStageBar(LinearLayout root) {
        LinearLayout bar = row();
        TextView exit = stageButton("✕");
        exit.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { setStage(false); } });
        bar.addView(exit);
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(px(10), 0, px(6), 0);
        TextView title = Ui.label(this, song.title, 19, Ui.TEXT, Ui.DISPLAY);
        title.setSingleLine(true);
        t.addView(title);
        String sub = setlist != null ? (setPos + 1) + " of " + setSongs.size() + "  ·  " + setlist.name : song.artist;
        if (capo > 0) sub = "Capo " + capo + (sub.isEmpty() ? "" : "  ·  " + sub);
        if (!sub.isEmpty()) {
            TextView st = Ui.label(this, sub, 12, capo > 0 ? Ui.AMBER[0] : Ui.TEXT_DIM, Ui.BODY_BOLD);
            st.setSingleLine(true);
            t.addView(st);
        }
        bar.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (setlist != null) {
            TextView prev = stageButton("‹");
            prev.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { prevSong(); } });
            bar.addView(prev);
            TextView next = stageButton("›");
            next.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { nextSong(); } });
            bar.addView(next);
        }
        final TextView dimBtn = stageButton(dim == 0 ? "☀" : "◐");
        dimBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dim = (dim + 1) % DIM_LEVELS.length;
                dimBtn.setText(dim == 0 ? "☀" : "◐");
                applyDim();
                Toast.makeText(SongViewActivity.this, dim == 0 ? "Normal brightness" : dim == 1 ? "Dimmed" : "Very dim", Toast.LENGTH_SHORT).show();
            }
        });
        bar.addView(dimBtn);
        playBtn = stageButton("");
        playBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { setPlaying(!playing); } });
        bar.addView(playBtn);
        root.addView(bar);
    }

    private TextView stageButton(String label) {
        TextView b = Ui.pill(this, label);
        b.setTextSize(18);
        b.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(46), px(46));
        lp.setMargins(px(6), 0, 0, 0);
        b.setLayoutParams(lp);
        b.setBackground(Ui.rounded(this, 0xFF15171F, 23, Ui.BORDER));
        return b;
    }

    private String speedText() {
        if (lengthSec > 0) return timeLeftText();
        return String.format(Locale.US, "Speed %d", speed);
    }

    /** The chord as shown: moved by the key change, then down by the capo (the shape you play). */
    private String tr(String chord) {
        boolean flats = chord.length() > 1 && chord.charAt(1) == 'b';
        return ChordUtils.transpose(chord, semis - capo, flats);
    }

    /** The chord as it sounds (key change only, no capo). */
    private String sounding(String chord) {
        boolean flats = chord.length() > 1 && chord.charAt(1) == 'b';
        return ChordUtils.transpose(chord, semis, flats);
    }

    private void render() {
        if (keyLabel != null && !stage) {
            keyLabel.setText(semis % 12 == 0 ? Lang.t("Key") : (Lang.t("Key") + " " + (semis > 0 ? "+" : "") + semis));
            Kit.stylePill(this, capoPill, capo == 0 ? Lang.t("Capo ▾") : (Lang.sinhala() ? "කැපෝ " : "Capo ") + capo + " ▾", capo == 0 ? null : Ui.AMBER);
            updateCapoBanner();
        }
        // chord chips
        chordBar.removeAllViews();
        Set<String> used = new LinkedHashSet<String>();
        for (SongParser.Block b : blocks)
            if (b.kind == SongParser.Kind.LINE)
                for (SongParser.Segment g : b.segments) if (g.chord != null) used.add(tr(g.chord));
        for (String c : used) {
            TextView chip = chordText(c);
            if (capo > 0) {
                String snd = ChordUtils.transpose(c, capo, c.length() > 1 && c.charAt(1) == 'b');
                android.text.SpannableString sp = new android.text.SpannableString(c + "  (" + snd + ")");
                sp.setSpan(new android.text.style.RelativeSizeSpan(0.72f), c.length(), sp.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sp.setSpan(new ForegroundColorSpan(Ui.TEXT_DIM), c.length(), sp.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                chip.setText(sp);
            }
            chip.setBackground(Ui.rounded(this, 0x1FE8A84C, 18, 0x66E8A84C));
            chip.setPadding(px(14), px(6), px(14), px(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, px(8), 0);
            chordBar.addView(chip, lp);
        }
        ((View) chordBar.getParent()).setVisibility(used.isEmpty() || stage ? View.GONE : View.VISIBLE);

        // sheet
        sheet.removeAllViews();
        sectionHeaders.clear();
        alongLines.clear();
        alongChords.clear();
        alongLit = null;
        alongNow = alongNext = null;
        for (SongParser.Block b : blocks) {
            switch (b.kind) {
                case BLANK:
                    sheet.addView(new View(this), new LinearLayout.LayoutParams(1, px(14)));
                    break;
                case HEADER:
                    TextView h = Ui.label(this, b.text, 12 * textScale, Ui.ROSE[0], Ui.BODY_BOLD);
                    h.setLetterSpacing(0.06f);
                    h.setPadding(px(10), px(3), px(10), px(3));
                    h.setBackground(Ui.rounded(this, 0x33EA86AD, 10, 0));
                    LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    hl.setMargins(0, px(10), 0, px(8));
                    sheet.addView(h, hl);
                    sectionHeaders.add(h);
                    break;
                case TAB:
                    sheet.addView(tabView(b.lines));
                    break;
                case LINE: {
                    View lv = b.chordLine != null && (asTyped || (b.lyricLine == null && (b.chordLine.indexOf('|') >= 0 || b.chordLine.indexOf('/') >= 0 || b.chordLine.trim().startsWith("["))))
                            ? typedView(b) : lineView(b.segments);
                    sheet.addView(lv);
                    List<String> lc = new ArrayList<String>();
                    for (SongParser.Segment g : b.segments) if (g.chord != null) lc.add(tr(g.chord));
                    alongLines.add(lv);
                    alongChords.add(lc);
                    break;
                }
            }
        }
        if (setlist != null) sheet.addView(nextFooter());
        buildSectionBar();
    }

    /** "Next in set" card at the end of each song. */
    private View nextFooter() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(18), px(14), px(18), px(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, px(28), 0, 0);
        card.setLayoutParams(lp);
        if (setPos + 1 < setSongs.size()) {
            SongLibrary.Song next = lib.find(setSongs.get(setPos + 1));
            card.setBackground(Ui.hero(this, 20));
            card.addView(Ui.label(this, "Next in " + setlist.name, 12, Ui.HERO_MUTED, Ui.BODY_BOLD));
            card.addView(Ui.label(this, (next != null ? next.title : "Next song") + "  ›", 20 * textScale, Ui.HERO_INK, Ui.DISPLAY));
            Ui.pressEffect(card);
            card.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { nextSong(); } });
        } else {
            card.setBackground(Ui.rounded(this, Ui.CARD, 20, Ui.BORDER));
            card.addView(Ui.label(this, "End of " + setlist.name, 16 * textScale, Ui.TEXT_DIM, Ui.BODY_BOLD));
        }
        return card;
    }

    /** One small button per section name, in song order. Repeated sections (Chorus) jump to the next one each tap. */
    private void buildSectionBar() {
        sectionBar.removeAllViews();
        sectionButtons.clear();
        activeSection = null;
        for (TextView h : sectionHeaders) {
            final String name = sectionKey(h);
            if (sectionButtons.containsKey(name)) continue;
            TextView b = Ui.label(this, name, 12, Ui.TEXT_SOFT, Ui.BODY_BOLD);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setPadding(px(12), 0, px(12), 0);
            b.setBackground(Ui.rounded(this, Ui.PILL, 15, Ui.BORDER));
            Ui.pressEffect(b);
            b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { jumpTo(name); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(30));
            lp.setMargins(0, 0, px(6), 0);
            sectionBar.addView(b, lp);
            sectionButtons.put(name, b);
        }
        ((View) sectionBar.getParent()).setVisibility(sectionButtons.isEmpty() ? View.GONE : View.VISIBLE);
        scroll.post(new Runnable() { @Override public void run() { updateActiveSection(); } });
    }

    /** "Chorus x2" and "Chorus (x2)" share the Chorus button. */
    private static String sectionKey(TextView h) {
        String k = h.getText().toString().replaceAll("(?i)\\s*\\(?x\\s?\\d+\\)?\\s*$", "").trim();
        return k.isEmpty() ? h.getText().toString() : k;
    }

    private int sectionTop(TextView h) {
        return h.getTop() + sheet.getTop() - px(10);
    }

    private void jumpTo(String name) {
        int y = scroll.getScrollY();
        TextView target = null, first = null;
        for (TextView h : sectionHeaders) {
            if (!sectionKey(h).equals(name)) continue;
            if (first == null) first = h;
            if (target == null && sectionTop(h) > y + px(12)) target = h;
        }
        if (target == null) target = first;        // wrap around to the first one
        if (target == null) return;
        scrollAcc = 0;
        scroll.smoothScrollTo(0, Math.max(0, sectionTop(target)));
    }

    private void updateActiveSection() {
        if (sectionButtons.isEmpty()) return;
        int y = scroll.getScrollY() + px(40);
        String current = sectionHeaders.isEmpty() ? null : sectionKey(sectionHeaders.get(0));
        for (TextView h : sectionHeaders) if (sectionTop(h) <= y) current = sectionKey(h);
        if (current == null || current.equals(activeSection)) return;
        activeSection = current;
        for (java.util.Map.Entry<String, TextView> e : sectionButtons.entrySet()) {
            boolean on = e.getKey().equals(current);
            e.getValue().setBackground(on ? Ui.gradient(this, Ui.ROSE, 15) : Ui.rounded(this, Ui.PILL, 15, Ui.BORDER));
            e.getValue().setTextColor(on ? Ui.ON_ACCENT : Ui.TEXT_SOFT);
        }
    }

    /** Wrapped layout: each chord sits on top of the word it was typed above. */
    private View lineView(List<SongParser.Segment> segs) {
        // a "//" at the end means "play twice": take it off the words and show ×2 instead
        StringBuilder all = new StringBuilder();
        for (SongParser.Segment g : segs) all.append(g.text);
        int rep = SongParser.repeatCount(all.toString());
        if (rep > 0 && !segs.isEmpty()) {
            segs = new java.util.ArrayList<SongParser.Segment>(segs);
            int keep = SongParser.stripRepeat(all.toString()).length(), pos = 0;
            for (int i = 0; i < segs.size(); i++) {
                SongParser.Segment g = segs.get(i);
                int end = pos + g.text.length();
                if (end > keep) segs.set(i, new SongParser.Segment(g.chord, g.text.substring(0, Math.max(0, keep - pos))));
                pos = end;
            }
        }
        boolean anyChord = false;
        for (SongParser.Segment g : segs) if (g.chord != null) anyChord = true;
        FlowLayout flow = new FlowLayout(this, px(4));
        flow.setPadding(0, px(2), 0, px(6));
        Pattern piece = Pattern.compile("\\S+\\s*|\\s+");
        for (SongParser.Segment g : segs) {
            Matcher m = piece.matcher(g.text);
            boolean first = true, anyPiece = false;
            while (m.find()) {
                flow.addView(cell(first ? g.chord : null, m.group(), anyChord));
                first = false;
                anyPiece = true;
            }
            if (!anyPiece) flow.addView(cell(g.chord, "", anyChord));
        }
        if (rep > 0) flow.addView(repeatCell(rep));
        return flow;
    }

    private View cell(String chord, String word, boolean chordRow) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        if (chordRow) {
            TextView c = chord == null ? Ui.label(this, " ", 15 * textScale, 0, Ui.BODY_BOLD) : chordText(tr(chord));
            c.setPadding(0, 0, px(chord != null && word.trim().isEmpty() ? 14 : 6), 0);
            col.addView(c);
        }
        col.addView(Ui.label(this, word.isEmpty() ? " " : word, 18 * textScale, Ui.TEXT, null));
        return col;
    }

    /** As typed: chord line and lyric line exactly as in the editor (same monospace font). Scrolls sideways if long. */
    /** The ×2 marker shown where a line ends in "//" (play it twice). */
    private CharSequence repeatMark(int n) {
        SpannableStringBuilder r = new SpannableStringBuilder("  ×" + n + " ");
        r.setSpan(new ForegroundColorSpan(Ui.ROSE[0]), 0, r.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        r.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, r.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        r.setSpan(new android.text.style.BackgroundColorSpan(0x33EA86AD), 1, r.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return r;
    }

    private View repeatCell(int n) {
        TextView t = Ui.label(this, "×" + n, 14 * textScale, Ui.ROSE[0], Ui.BODY_BOLD);
        t.setPadding(px(10), px(1), px(10), px(2));
        t.setBackground(Ui.rounded(this, 0x33EA86AD, 12, 0x66EA86AD));
        LinearLayout col = new LinearLayout(this);
        col.setGravity(Gravity.BOTTOM);
        col.setPadding(px(4), 0, 0, px(3));
        col.addView(t);
        return col;
    }

    private View typedView(SongParser.Block b) {
        // a "//" at the end means "play twice": show it as ×2
        int rep = SongParser.repeatCount(b.lyricLine != null ? b.lyricLine : b.chordLine);
        String chordSrc = b.lyricLine == null && rep > 0 ? SongParser.stripRepeat(b.chordLine) : b.chordLine;
        String lyricSrc = b.lyricLine != null && rep > 0 ? SongParser.stripRepeat(b.lyricLine) : b.lyricLine;
        String chords = SongParser.transposeLine(chordSrc, semis - capo);
        SpannableStringBuilder sb = new SpannableStringBuilder(chords);
        // the whole chord line is amber (bar marks too); chord names are bold and tappable
        sb.setSpan(new ForegroundColorSpan(Ui.CHORD), 0, chords.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        Matcher m = ChordUtils.CHORD_TOKEN.matcher(chords);
        while (m.find()) {
            final String tok = m.group();
            if (!ChordUtils.isChord(tok)) continue;
            sb.setSpan(new ClickableSpan() {
                @Override public void onClick(View v) { showChord(tok); }
                @Override public void updateDrawState(TextPaint ds) { ds.setColor(Ui.CHORD); ds.setFakeBoldText(true); ds.setUnderlineText(false); }
            }, m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (lyricSrc != null) {
            int s = sb.length() + 1;
            sb.append('\n').append(lyricSrc);
            sb.setSpan(new ForegroundColorSpan(Ui.TEXT), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (rep > 0) sb.append(repeatMark(rep));
        TextView tv = new TextView(this);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize((SongEditActivity.EDITOR_SP + 2) * textScale);   // same font as the editor, a little larger to read
        tv.setText(sb);
        tv.setMovementMethod(LinkMovementMethod.getInstance());
        tv.setHighlightColor(Color.TRANSPARENT);
        tv.setPadding(0, px(2), px(8), px(8));
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(tv);
        return h;
    }

    private TextView chordText(final String chord) {
        TextView c = Ui.label(this, chord, 15 * textScale, Ui.CHORD, Ui.BODY_BOLD);
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showChord(chord); } });
        return c;
    }

    private View tabView(List<String> lines) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i);
            int start = sb.length();
            sb.append(l);
            for (int k = 0; k < l.length(); k++) {
                char ch = l.charAt(k);
                int color = Character.isDigit(ch) ? Ui.CHORD
                        : (k < 2 && Character.isLetter(ch)) ? Ui.INDIGO[0]
                        : (ch == '-' || ch == '|') ? 0xFF3E4458 : Ui.TEXT;
                sb.setSpan(new ForegroundColorSpan(color), start + k, start + k + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (i < lines.size() - 1) sb.append('\n');
        }
        TextView tv = new TextView(this);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setTextSize(14 * textScale);
        tv.setText(sb);
        tv.setPadding(px(14), px(12), px(14), px(12));
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setBackground(Ui.rounded(this, Ui.CARD, 14, Ui.BORDER));
        h.addView(tv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, px(4), 0, px(8));
        h.setLayoutParams(lp);
        return h;
    }

    /** Chord pop-up: name and notes, a chord box with every note named, and the chord's notes across the neck. */
    private void showChord(String chord) {
        ChordUtils.Shape s = ChordUtils.shape(chord);
        ChordUtils.Tones t = ChordUtils.tones(chord);
        if (s == null || t == null) return;
        boolean flats = chord.length() > 1 && chord.charAt(1) == 'b';
        String[] names = flats ? Notes.FLATS : Notes.SHARPS;

        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(20), px(16), px(20), px(16));
        box.setBackground(Ui.hero(this, 26));
        sv.addView(box);

        // header: name + notes + close
        LinearLayout head = row();
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.label(this, chord, 34, Ui.HERO_INK, Ui.DISPLAY));
        StringBuilder notes = new StringBuilder(), ivs = new StringBuilder();
        for (int i = 0; i < t.pcs.length; i++) {
            if (i > 0) { notes.append("  ·  "); ivs.append(" · "); }
            notes.append(names[t.pcs[i]]);
            ivs.append(t.intervals[i]);
        }
        if (t.bass >= 0 && !contains(t.pcs, t.bass)) { notes.append("  ·  ").append(names[t.bass]); ivs.append(" · bass"); }
        titles.addView(Ui.label(this, notes.toString(), 18, Ui.AMBER[0], Ui.BODY_BOLD));
        titles.addView(Ui.label(this, ivs.toString(), 12, Ui.HERO_MUTED, null));
        head.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = Ui.pill(this, "Close");
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        head.addView(close);
        box.addView(head);
        if (capo > 0) {
            String snd = ChordUtils.transpose(chord, capo, flats);
            TextView cn = Ui.label(this, "With capo " + capo + ", this " + chord + " shape sounds as " + snd + ".", 13, Ui.AMBER[0], Ui.BODY_BOLD);
            cn.setPadding(0, px(6), 0, 0);
            box.addView(cn);
        }
        if (s.simplified) {
            String root = chord.replaceAll("^([A-G][#b]?).*$", "$1");
            TextView simp = Ui.label(this, "Chord box shows the easier " + root + s.quality + " shape. The full " + chord + " notes are on the neck below.", 12, Ui.HERO_MUTED, null);
            simp.setPadding(0, px(6), 0, 0);
            box.addView(simp);
        }

        // chord box (how to hold it)
        ChordDiagramView diag = new ChordDiagramView(this);
        diag.setShape(s.frets, flats);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dl.gravity = Gravity.CENTER_HORIZONTAL;
        dl.setMargins(0, px(6), 0, 0);
        box.addView(diag, dl);
        StringBuilder fing = new StringBuilder();
        for (int f : s.frets) fing.append(f < 0 ? "x" : String.valueOf(f)).append(' ');
        TextView fl = Ui.label(this, "Frets, low E to high E:  " + fing.toString().trim(), 13, Ui.HERO_MUTED, null);
        fl.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(fl, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // whole neck: every chord note
        TextView neckTitle = Ui.label(this, "All the " + chord + " notes on the neck", 15, Ui.HERO_INK, Ui.DISPLAY_BOLD);
        neckTitle.setPadding(0, px(16), 0, px(2));
        box.addView(neckTitle);
        TextView legend = Ui.label(this, "Big dots: the shape above.  Amber: root note (" + names[t.root] + ").  Small dots: the same notes elsewhere.", 12, Ui.HERO_MUTED, null);
        box.addView(legend);
        FretboardView neck = new FretboardView(this);
        neck.setFretCount(12);
        neck.setFlats(flats);
        neck.setChord(t.pcs, t.root, s.frets);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(200));
        nl.setMargins(0, px(6), 0, 0);
        box.addView(neck, nl);

        d.setContentView(sv);
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        d.show();
        if (d.getWindow() != null) {
            int w = Math.min(getResources().getDisplayMetrics().widthPixels - px(16), px(720));
            d.getWindow().setLayout(w, WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    private static boolean contains(int[] a, int v) {
        for (int x : a) if (x == v) return true;
        return false;
    }

    private void setPlaying(boolean on) {
        playing = on;
        handler.removeCallbacks(scroller);
        if (playBtn == null) return;
        playBtn.setText(on ? "❚❚" : "▶");
        if (stage) playBtn.setBackground(on ? Ui.gradient(this, Ui.TEAL, 23) : Ui.rounded(this, 0xFF15171F, 23, Ui.BORDER));
        else playBtn.setBackground(Ui.gradient(this, on ? Ui.AMBER : Ui.TEAL, 24));
        playBtn.setTextColor(stage && !on ? Ui.TEXT_SOFT : Ui.ON_ACCENT);
        if (on) { scrollAcc = 0; lastTick = 0; handler.postDelayed(scroller, 16); }
        boolean showAlong = on && alongEnabled() && !alongChords.isEmpty();
        if (alongBar != null) alongBar.setVisibility(showAlong ? View.VISIBLE : View.GONE);
        if (!on && alongLit != null) { alongLit.setBackground(null); alongLit = null; }
        if (showAlong) { alongNow = alongNext = null; updateAlong(); }
        if (!on && speedLabel != null && !stage) speedLabel.setText(speedText());
    }

    // ── Key, capo, stage ─────────────────────────────────────────────────

    private void setSemis(int v) {
        semis = v;
        SongSettings.setSemis(this, song.id, semis);
        render();
    }

    private java.util.LinkedHashSet<String> soundingChords() {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<String>();
        for (SongParser.Block b : blocks)
            if (b.kind == SongParser.Kind.LINE)
                for (SongParser.Segment g : b.segments) if (g.chord != null) out.add(sounding(g.chord));
        return out;
    }

    /** Capo picker: a card per capo position with a little neck, the chord shapes as coloured chips, and badges. */
    private void chooseCapo() {
        java.util.LinkedHashSet<String> chords = soundingChords();
        final List<ChordUtils.CapoOption> opts = ChordUtils.capoOptions(chords, 7);
        final ChordUtils.CapoOption best = chords.isEmpty() ? null : ChordUtils.easiest(opts);

        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackground(Ui.hero(this, 26));
        outer.setPadding(px(18), px(16), px(18), px(14));

        LinearLayout head = row();
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.label(this, "Capo", 28, Ui.HERO_INK, Ui.DISPLAY));
        titles.addView(Ui.label(this, best == null ? "This song has no chords yet."
                : "The song still sounds the same. Only the shapes you play change.", 13, Ui.HERO_MUTED, null));
        head.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = Ui.pill(this, "Close");
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        head.addView(close);
        outer.addView(head);

        // legend
        LinearLayout legend = row();
        legend.setPadding(0, px(10), 0, px(6));
        legend.addView(legendChip("Open", 0));
        legend.addView(legendChip("F (small barre)", 2));
        legend.addView(legendChip("Barre", 3));
        outer.addView(legend);

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        for (final ChordUtils.CapoOption o : opts) {
            boolean isBest = o == best, isNow = o.capo == capo;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(px(14), px(12), px(14), px(12));
            card.setBackground(isNow ? Ui.rounded(this, 0x332C3450, 18, Ui.AMBER[0])
                    : isBest ? Ui.rounded(this, 0x264CC4B2, 18, 0x994CC4B2)
                    : Ui.rounded(this, 0x66101423, 18, Ui.BORDER));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cl.setMargins(0, px(8), 0, 0);

            LinearLayout top = row();
            LinearLayout name = new LinearLayout(this);
            name.setOrientation(LinearLayout.VERTICAL);
            name.addView(Ui.label(this, o.capo == 0 ? "No capo" : "Capo " + o.capo, 20, Ui.HERO_INK, Ui.DISPLAY));
            String diff = chords.isEmpty() ? "" : o.barres == 0 ? "All open chords" : o.barres + " barre chord" + (o.barres == 1 ? "" : "s");
            if (!diff.isEmpty()) name.addView(Ui.label(this, diff, 12, o.barres == 0 ? Ui.TEAL[0] : Ui.HERO_MUTED, Ui.BODY_BOLD));
            LinearLayout badges = row();
            badges.setPadding(0, px(4), 0, 0);
            if (isBest) badges.addView(badge("★ Easiest", Ui.TEAL));
            if (isNow) badges.addView(badge("Current", Ui.AMBER));
            if (badges.getChildCount() > 0) name.addView(badges);
            top.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(new CapoGraphicView(this, o.capo, isNow || isBest));
            card.addView(top);

            if (!o.shapes.isEmpty()) {
                FlowLayout chips = new FlowLayout(this, px(6));
                chips.setPadding(0, px(10), 0, 0);
                for (String sh : o.shapes) chips.addView(shapeChip(sh));
                card.addView(chips);
            }
            Ui.pressEffect(card);
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    setCapo(o.capo);
                    d.dismiss();
                }
            });
            list.addView(card, cl);
        }
        outer.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        d.setContentView(outer);
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        if (d.getWindow() != null) {
            int w = Math.min(getResources().getDisplayMetrics().widthPixels - px(16), px(560));
            int h = (int) (getResources().getDisplayMetrics().heightPixels * 0.86f);
            d.getWindow().setLayout(w, h);
        }
    }

    private void setCapo(int c) {
        capo = c;
        SongSettings.setCapo(this, song.id, capo);
        render();
    }

    /** Chord chip coloured by how hard it is: teal open, amber F, rose barre. Wrapped so chips have a gap in a FlowLayout. */
    private View shapeChip(String chord) {
        int d = ChordUtils.difficulty(chord);
        int[] col = d == 0 ? Ui.TEAL : d == 2 ? Ui.AMBER : Ui.ROSE;
        TextView t = Ui.label(this, chord, 15, col[0], Ui.BODY_BOLD);
        t.setPadding(px(12), px(4), px(12), px(4));
        t.setBackground(Ui.rounded(this, (col[0] & 0x00FFFFFF) | 0x22000000, 14, (col[0] & 0x00FFFFFF) | 0x77000000));
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(0, 0, px(6), 0);
        wrap.addView(t);
        return wrap;
    }

    private View legendChip(String label, int difficulty) {
        int[] col = difficulty == 0 ? Ui.TEAL : difficulty == 2 ? Ui.AMBER : Ui.ROSE;
        TextView t = Ui.label(this, "●  " + label, 12, col[0], Ui.BODY_BOLD);
        t.setPadding(0, 0, px(14), 0);
        return t;
    }

    private TextView badge(String label, int[] grad) {
        TextView b = Ui.label(this, label, 11, Ui.ON_ACCENT, Ui.BODY_BOLD);
        b.setPadding(px(8), px(2), px(8), px(2));
        b.setBackground(Ui.gradient(this, grad, 9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, px(6), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void setStage(boolean on) {
        stage = on;
        if (!on) dim = 0;
        int y = scroll != null ? scroll.getScrollY() : 0;
        try { build(); }
        catch (RuntimeException e) {                           // stage view failed: stay in the normal song view
            if (!on) throw e;
            CrashLog.handled(this, "stage mode", e);
            stage = false;
            build();
            android.widget.Toast.makeText(this, Lang.t("Stage mode couldn't open for this song"), android.widget.Toast.LENGTH_LONG).show();
        }
        applyDim();
        final int keep = y;
        if (!on || setlist == null) scroll.post(new Runnable() { @Override public void run() { scroll.scrollTo(0, keep); } });
    }

    private void applyDim() {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = stage ? DIM_LEVELS[dim] : -1f;
        getWindow().setAttributes(lp);
    }

    // ── Setlist navigation ───────────────────────────────────────────────

    private void nextSong() {
        if (setlist == null) return;
        if (setPos + 1 >= setSongs.size()) { Toast.makeText(this, "End of " + setlist.name, Toast.LENGTH_SHORT).show(); return; }
        goTo(setPos + 1);
    }

    private void prevSong() {
        if (setlist == null) return;
        if (setPos == 0) { Toast.makeText(this, "First song in the set", Toast.LENGTH_SHORT).show(); return; }
        goTo(setPos - 1);
    }

    private void goTo(int pos) {
        setPlaying(false);
        setPos = pos;
        currentId = setSongs.get(pos);
        loadSong();
        if (song != null) Toast.makeText(this, (pos + 1) + " of " + setSongs.size() + "  ·  " + song.title, Toast.LENGTH_SHORT).show();
    }

    private void addToSetlist() {
        final List<SongLibrary.Setlist> sets = lib.setlists();
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, px(8), 0, 0);
        final Dialog[] holder = new Dialog[1];
        for (final SongLibrary.Setlist s : sets) {
            boolean has = s.songIds.contains(song.id);
            LinearLayout row = Kit.actionRow(this, IconView.Icon.LIST, s.name, has ? Ui.TEAL : Ui.ROSE);
            TextView n = Ui.label(this, has ? "✓ " + Lang.t("added") : s.songIds.size() + " " + Lang.t(s.songIds.size() == 1 ? "song" : "songs"),
                    12, has ? Ui.TEAL[0] : Ui.TEXT_DIM, Ui.BODY_BOLD);
            n.setPadding(0, 0, px(10), 0);
            row.addView(n, row.getChildCount() - 1);
            row.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { holder[0].dismiss(); addTo(s); } });
            body.addView(row);
        }
        LinearLayout add = Kit.actionRow(this, IconView.Icon.PLUS, Lang.t("New setlist…"), Ui.INDIGO);
        add.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { holder[0].dismiss(); newSetlistThenAdd(); } });
        body.addView(add);
        holder[0] = Kit.sheet(this, Lang.t("Add to a setlist"), body);
    }

    private void newSetlistThenAdd() {
        final EditText name = new EditText(this);
        name.setHint("Setlist name, e.g. Sunday service");
        name.setSingleLine(true);
        name.setTextColor(Ui.TEXT);
        name.setHintTextColor(Ui.TEXT_FAINT);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(px(22), px(8), px(22), 0);
        wrap.addView(name, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("New setlist")
                .setView(wrap)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String n = name.getText().toString().trim();
                        addTo(lib.newSetlist(n.isEmpty() ? "My setlist" : n));
                    }
                })
                .show();
    }

    private void addTo(SongLibrary.Setlist s) {
        if (s.songIds.contains(song.id)) {
            Toast.makeText(this, "Already in " + s.name, Toast.LENGTH_SHORT).show();
            return;
        }
        s.songIds.add(song.id);
        lib.saveSetlist(s);
        Toast.makeText(this, "Added to " + s.name + " (" + s.songIds.size() + " songs)", Toast.LENGTH_SHORT).show();
    }

    // ── Pedals and keys ──────────────────────────────────────────────────

    private void pedalSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(22), px(6), px(22), 0);
        TextView info = Ui.label(this,
                "Bluetooth page-turner pedals work automatically: pair the pedal with your phone in Bluetooth settings, then open a song.\n\n"
                        + "Right pedal (Page Down, ↓ or →): forward.  Left pedal (Page Up, ↑ or ←): back.  "
                        + "Space or Enter: start or stop auto-scroll.  In a setlist, pressing forward at the end of a song goes to the next song.",
                13, Ui.TEXT_SOFT, null);
        info.setLineSpacing(0, 1.15f);
        box.addView(info);
        TextView q = Ui.label(this, "Forward pedal moves", 14, Ui.TEXT, Ui.BODY_BOLD);
        q.setPadding(0, px(14), 0, 0);
        box.addView(q);
        final RadioGroup g = new RadioGroup(this);
        RadioButton byPage = new RadioButton(this);
        byPage.setText("One screen at a time");
        byPage.setId(View.generateViewId());
        RadioButton bySection = new RadioButton(this);
        bySection.setText("To the next section (Verse, Chorus…)");
        bySection.setId(View.generateViewId());
        g.addView(byPage);
        g.addView(bySection);
        g.check(SongSettings.pedalBySection(this) ? bySection.getId() : byPage.getId());
        box.addView(g);
        final CheckBox vol = new CheckBox(this);
        vol.setText("Phone volume buttons also turn pages");
        vol.setChecked(SongSettings.volumeKeysTurnPages(this));
        box.addView(vol);
        final int sectionId = bySection.getId();
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Pedal and buttons")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        SongSettings.setPedal(SongViewActivity.this, g.getCheckedRadioButtonId() == sectionId, vol.isChecked());
                    }
                })
                .show();
    }

    /** 1 = forward, -1 = back, 2 = start/stop scrolling, 0 = not a pedal key. */
    private int pedalAction(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_MEDIA_NEXT: case KeyEvent.KEYCODE_MOVE_END:
                return 1;
            case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: case KeyEvent.KEYCODE_MOVE_HOME:
                return -1;
            case KeyEvent.KEYCODE_SPACE: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
                return 2;
            case KeyEvent.KEYCODE_VOLUME_DOWN:
                return SongSettings.volumeKeysTurnPages(this) ? 1 : 0;
            case KeyEvent.KEYCODE_VOLUME_UP:
                return SongSettings.volumeKeysTurnPages(this) ? -1 : 0;
        }
        return 0;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int action = scroll == null ? 0 : pedalAction(e.getKeyCode());
        if (action == 0) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            if (action == 2) setPlaying(!playing);
            else if (action == 1) pedalForward();
            else pedalBack();
        }
        return true;
    }

    private void pedalForward() {
        boolean atEnd = !scroll.canScrollVertically(1);
        if (atEnd && setlist != null) { nextSong(); return; }
        if (SongSettings.pedalBySection(this) && nextSectionBelow() >= 0) {
            scroll.smoothScrollTo(0, nextSectionBelow());
            return;
        }
        scroll.smoothScrollBy(0, (int) (scroll.getHeight() * 0.85f));
    }

    private void pedalBack() {
        boolean atTop = !scroll.canScrollVertically(-1);
        if (atTop && setlist != null) { prevSong(); return; }
        if (SongSettings.pedalBySection(this)) {
            int y = scroll.getScrollY(), target = 0;
            for (TextView h : sectionHeaders) if (sectionTop(h) < y - px(12)) target = sectionTop(h);
            scroll.smoothScrollTo(0, Math.max(0, target));
            return;
        }
        scroll.smoothScrollBy(0, -(int) (scroll.getHeight() * 0.85f));
    }

    private int nextSectionBelow() {
        int y = scroll.getScrollY();
        for (TextView h : sectionHeaders) if (sectionTop(h) > y + px(12)) return sectionTop(h);
        return -1;
    }

    // ── Swipe between songs in a set ─────────────────────────────────────

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (setlist != null && swipe != null && swipe.onTouchEvent(ev)) {
            MotionEvent cancel = MotionEvent.obtain(ev);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    /** True if the touch starts on something that scrolls sideways (a wide tab or line), so swiping won't change song. */
    private boolean insideSideScroller(View v, float rawX, float rawY) {
        if (v instanceof HorizontalScrollView && (v.canScrollHorizontally(1) || v.canScrollHorizontally(-1))) {
            Rect r = new Rect();
            if (v.getGlobalVisibleRect(r) && r.contains((int) rawX, (int) rawY)) return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (insideSideScroller(g.getChildAt(i), rawX, rawY)) return true;
        }
        return false;
    }

    @Override
    protected void onDestroy() {
        metronome.stop();
        super.onDestroy();
    }

    // ── Song length ──────────────────────────────────────────────────────

    private void updateLengthUi() {
        if (stage) return;
        if (lengthPill != null) Kit.stylePill(this, lengthPill, lengthSec > 0 ? "⏱ " + fmt(lengthSec) : Lang.t("⏱ Length"), lengthSec > 0 ? Ui.TEAL : null);
        if (speedBar != null) speedBar.setAlpha(lengthSec > 0 ? 0.4f : 1f);
        if (speedLabel != null) speedLabel.setText(speedText());
    }

    /** Enter the song's length (e.g. 3:45); auto-scroll then reaches the end in exactly that time. */
    private void askLength() {
        final EditText f = new EditText(this);
        f.setHint("e.g. 3:45");
        f.setSingleLine(true);
        f.setInputType(android.text.InputType.TYPE_CLASS_DATETIME | android.text.InputType.TYPE_DATETIME_VARIATION_TIME);
        f.setTextColor(Ui.TEXT);
        f.setHintTextColor(Ui.TEXT_FAINT);
        if (lengthSec > 0) f.setText(fmt(lengthSec));
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(px(22), px(8), px(22), 0);
        TextView info = Ui.label(this, "How long is the song? Auto-scroll will move at the right speed to reach the end in that time. "
                + "Tip: check the length of the recording you play along with.", 13, Ui.TEXT_SOFT, null);
        info.setLineSpacing(0, 1.15f);
        wrap.addView(info);
        wrap.addView(f, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Song length")
                .setView(wrap)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Use speed slider", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { setLength(0); }
                })
                .setPositiveButton("Set", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        int sec = parseLength(f.getText().toString());
                        if (sec < 10) { Toast.makeText(SongViewActivity.this, "Enter minutes and seconds, like 3:45", Toast.LENGTH_SHORT).show(); return; }
                        setLength(sec);
                    }
                })
                .show();
    }

    static int parseLength(String s) {
        s = s.trim().replace('.', ':').replace(' ', ':');
        try {
            if (s.contains(":")) {
                String[] p = s.split(":");
                return Integer.parseInt(p[0].isEmpty() ? "0" : p[0]) * 60 + Integer.parseInt(p.length > 1 && !p[1].isEmpty() ? p[1] : "0");
            }
            int v = Integer.parseInt(s);
            return v <= 15 ? v * 60 : v;          // "4" means 4 minutes, "225" means seconds
        } catch (Exception e) { return 0; }
    }

    private void setLength(int sec) {
        lengthSec = sec;
        SongSettings.setLength(this, song.id, sec);
        updateLengthUi();
    }

    // ── Metronome ────────────────────────────────────────────────────────

    private void updateMetroBtn(boolean flash) {
        if (metroPill == null) return;
        boolean on = metronome.isRunning();
        Kit.stylePill(this, metroPill, on ? "♩ " + metronome.bpm() : Lang.t("♩ Metronome"), on ? (flash ? Ui.AMBER : Ui.TEAL) : null);
    }

    private void metronomeDialog() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(px(22), px(18), px(22), px(18));
        box.setBackground(Ui.hero(this, 26));

        LinearLayout head = row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView metroTitle = Ui.label(this, "Metronome", 22, Ui.HERO_INK, Ui.DISPLAY);
        metroTitle.setSingleLine(true);
        metroTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(metroTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = Ui.pill(this, "Close");
        close.setSingleLine(true);
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        head.addView(close);
        box.addView(head, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // beat lights
        final LinearLayout lights = row();
        lights.setGravity(Gravity.CENTER);
        lights.setPadding(0, px(16), 0, px(4));
        box.addView(lights);
        final Runnable buildLights = new Runnable() {
            @Override public void run() {
                lights.removeAllViews();
                for (int i = 0; i < metronome.beatsPerBar(); i++) {
                    View dot = new View(SongViewActivity.this);
                    dot.setBackground(Ui.rounded(SongViewActivity.this, 0xFF2C3450, 9, 0));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(18), px(18));
                    lp.setMargins(px(5), 0, px(5), 0);
                    lights.addView(dot, lp);
                }
            }
        };
        buildLights.run();

        final TextView bpmText = Ui.label(this, String.valueOf(metronome.bpm()), 64, Ui.HERO_INK, Ui.DISPLAY);
        bpmText.setGravity(Gravity.CENTER);
        box.addView(bpmText);
        TextView bpmUnit = Ui.label(this, "beats per minute", 12, Ui.HERO_MUTED, Ui.BODY_BOLD);
        bpmUnit.setGravity(Gravity.CENTER);
        box.addView(bpmUnit);

        LinearLayout adj = row();
        adj.setGravity(Gravity.CENTER);
        adj.setPadding(0, px(12), 0, 0);
        final Runnable refresh = new Runnable() {
            @Override public void run() {
                bpmText.setText(String.valueOf(metronome.bpm()));
                SongSettings.setBpm(SongViewActivity.this, song.id, metronome.bpm());
                updateMetroBtn(false);
            }
        };
        for (final int delta : new int[]{-5, -1, 1, 5}) {
            TextView b = Ui.pill(this, (delta > 0 ? "+" : "−") + Math.abs(delta));
            b.setSingleLine(true);
            b.setGravity(Gravity.CENTER);
            b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { metronome.setBpm(metronome.bpm() + delta); refresh.run(); } });
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(0, px(40), 1f);
            al.setMargins(px(3), 0, px(3), 0);
            adj.addView(b, al);
        }
        box.addView(adj, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        final Metronome.Tapper tapper = new Metronome.Tapper();
        TextView tap = Ui.label(this, "TAP", 22, Ui.ON_ACCENT, Ui.DISPLAY);
        tap.setGravity(Gravity.CENTER);
        tap.setBackground(Ui.gradient(this, Ui.INDIGO, 44));
        Ui.pressEffect(tap);
        tap.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int b = tapper.tap(android.os.SystemClock.uptimeMillis());
                if (b > 0) { metronome.setBpm(b); refresh.run(); }
            }
        });
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(px(150), px(88));
        tl.setMargins(0, px(16), 0, px(4));
        box.addView(tap, tl);
        TextView tapHint = Ui.label(this, "Tap along with the song to set the tempo", 12, Ui.HERO_MUTED, null);
        tapHint.setGravity(Gravity.CENTER);
        box.addView(tapHint);

        TextView beatsLabel = Ui.label(this, "Beats per bar", 13, Ui.HERO_MUTED, Ui.BODY_BOLD);
        beatsLabel.setGravity(Gravity.CENTER);
        beatsLabel.setPadding(0, px(14), 0, px(6));
        box.addView(beatsLabel);
        LinearLayout beats = row();
        beats.setGravity(Gravity.CENTER);
        final TextView[] beatBtns = new TextView[4];
        final int[] options = {2, 3, 4, 6};
        for (int i = 0; i < 4; i++) {
            final int n = options[i];
            beatBtns[i] = Ui.pill(this, String.valueOf(n));
            beatBtns[i].setGravity(Gravity.CENTER);
            beatBtns[i].setSingleLine(true);
            beatBtns[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    metronome.setBeatsPerBar(n);
                    for (int k = 0; k < 4; k++) beatBtns[k].setBackground(options[k] == n ? Ui.gradient(SongViewActivity.this, Ui.ROSE, 21) : Ui.rounded(SongViewActivity.this, Ui.PILL, 21, Ui.BORDER));
                    buildLights.run();
                }
            });
            beatBtns[i].setBackground(options[i] == metronome.beatsPerBar() ? Ui.gradient(this, Ui.ROSE, 21) : Ui.rounded(this, Ui.PILL, 21, Ui.BORDER));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(px(52), px(40));
            bp.setMargins(px(4), 0, px(4), 0);
            beats.addView(beatBtns[i], bp);
        }
        box.addView(beats);

        final TextView startBtn = Ui.pill(this, "");
        final Runnable startLabel = new Runnable() {
            @Override public void run() {
                boolean on = metronome.isRunning();
                startBtn.setText(Lang.t(on ? "■  Stop" : "▶  Start"));
                startBtn.setBackground(on ? Ui.rounded(SongViewActivity.this, Ui.PILL, 21, Ui.BORDER) : Ui.gradient(SongViewActivity.this, Ui.TEAL, 21));
                startBtn.setTextColor(on ? Ui.TEXT : Ui.ON_ACCENT);
            }
        };
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (metronome.isRunning()) metronome.stop(); else metronome.start();
                startLabel.run();
                updateMetroBtn(false);
            }
        });
        startLabel.run();
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(px(160), px(46));
        sl.setMargins(0, px(18), 0, 0);
        box.addView(startBtn, sl);

        metronome.setListener(new Metronome.BeatListener() {
            @Override public void onBeat(int beat) {
                for (int i = 0; i < lights.getChildCount(); i++) {
                    int col = i == beat ? (beat == 0 ? Ui.AMBER[0] : Ui.TEAL[0]) : 0xFF2C3450;
                    lights.getChildAt(i).setBackground(Ui.rounded(SongViewActivity.this, col, 9, 0));
                }
                updateMetroBtn(beat == 0);
            }
        });
        ScrollView metroScroll = new ScrollView(this);
        metroScroll.setFillViewport(false);
        metroScroll.addView(box, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        d.setContentView(metroScroll);
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface di) {
                // keep flashing the small button while it runs
                metronome.setListener(new Metronome.BeatListener() { @Override public void onBeat(int b) { updateMetroBtn(b == 0); } });
            }
        });
        d.show();
        if (d.getWindow() != null) {
            // a fixed, comfortable width so the title and buttons never wrap onto two lines
            int w = Math.min(getResources().getDisplayMetrics().widthPixels - px(32), px(400));
            d.getWindow().setLayout(w, WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Delete “" + song.title + "”?")
                .setMessage("This removes the song from your phone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface di, int w) { lib.delete(song.id); SongSettings.forget(SongViewActivity.this, song.id); finish(); }
                })
                .show();
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private int px(float dp) { return Ui.px(this, dp); }

    // ── Play-along: highlight the line at the reading line, show the chord now and the next one ──

    private final List<View> alongLines = new ArrayList<View>();
    private final List<List<String>> alongChords = new ArrayList<List<String>>();
    private View alongLit;
    private LinearLayout alongBar;
    private TextView alongNowName, alongNextName;
    private ChordDiagramView alongNowDia, alongNextDia;
    private String alongNow, alongNext;

    private boolean alongEnabled() { return getSharedPreferences("viewer", MODE_PRIVATE).getBoolean("play_along", true); }

    private LinearLayout alongPanel() {
        LinearLayout bar = row();
        bar.setPadding(px(14), px(8), px(10), px(8));
        bar.setBackground(Ui.rounded(this, 0xFF151927, 20, 0xFF2A3048));
        LinearLayout now = new LinearLayout(this);
        now.setOrientation(LinearLayout.VERTICAL);
        TextView nl = Ui.label(this, Lang.t("NOW"), 10, Ui.TEAL[0], Ui.BODY_BOLD);
        nl.setLetterSpacing(0.14f);
        now.addView(nl);
        alongNowName = Ui.label(this, "", 30, Ui.AMBER[0], Ui.DISPLAY);
        alongNowName.setSingleLine(true);
        now.addView(alongNowName);
        bar.addView(now, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        alongNowDia = new ChordDiagramView(this);
        bar.addView(alongNowDia, new LinearLayout.LayoutParams(px(70), LinearLayout.LayoutParams.WRAP_CONTENT));
        View div = new View(this);
        div.setBackgroundColor(0xFF2A3048);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Math.max(1, px(1)), px(64));
        dl.setMargins(px(10), 0, px(10), 0);
        bar.addView(div, dl);
        LinearLayout next = new LinearLayout(this);
        next.setOrientation(LinearLayout.VERTICAL);
        TextView xl = Ui.label(this, Lang.t("NEXT"), 10, Ui.TEXT_DIM, Ui.BODY_BOLD);
        xl.setLetterSpacing(0.14f);
        next.addView(xl);
        alongNextName = Ui.label(this, "", 20, Ui.TEXT_SOFT, Ui.DISPLAY);
        alongNextName.setSingleLine(true);
        next.addView(alongNextName);
        bar.addView(next, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f));
        alongNextDia = new ChordDiagramView(this);
        alongNextDia.setAlpha(0.75f);
        bar.addView(alongNextDia, new LinearLayout.LayoutParams(px(58), LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bl.setMargins(0, px(6), 0, 0);
        bar.setLayoutParams(bl);
        bar.setVisibility(View.GONE);
        return bar;
    }

    private void updateAlong() {
        try { followChords(); }
        catch (RuntimeException e) {                           // the chord strip is an extra: hide it, keep playing
            CrashLog.handled(this, "play-along chords", e);
            if (alongBar != null) alongBar.setVisibility(View.GONE);
        }
    }

    private void followChords() {
        if (!playing || alongBar == null || alongBar.getVisibility() != View.VISIBLE || alongLines.isEmpty()) return;
        float readY = scroll.getScrollY() + scroll.getHeight() * 0.33f;
        int cur = -1;
        for (int i = 0; i < alongLines.size(); i++) { if (alongLines.get(i).getTop() <= readY) cur = i; else break; }
        if (cur < 0) cur = 0;
        View line = alongLines.get(cur);
        if (line != alongLit) {
            if (alongLit != null) alongLit.setBackground(null);
            line.setBackground(Ui.rounded(this, 0x1A8E97F2, 12, 0));
            alongLit = line;
        }
        // which chord: through the line's chords as the reading line passes it; else the last chord before it
        String now = null, next = null;
        List<String> lc = alongChords.get(cur);
        int idx = -1;
        if (!lc.isEmpty()) {
            float frac = line.getHeight() <= 0 ? 0 : Math.max(0, Math.min(0.999f, (readY - line.getTop()) / line.getHeight()));
            idx = (int) (frac * lc.size());
            now = lc.get(idx);
        } else {
            for (int i = cur - 1; i >= 0 && now == null; i--) { List<String> p = alongChords.get(i); if (!p.isEmpty()) now = p.get(p.size() - 1); }
        }
        // next different chord after this one
        outer:
        for (int i = cur; i < alongChords.size(); i++) {
            List<String> p = alongChords.get(i);
            for (int k = i == cur ? idx + 1 : 0; k < p.size(); k++) {
                if (now == null || !p.get(k).equals(now)) { next = p.get(k); break outer; }
            }
        }
        if (now == null) now = next;
        if (now != null && !now.equals(alongNow)) {
            alongNow = now;
            alongNowName.setText(now);
            ChordUtils.Shape sh = ChordUtils.shape(now);
            if (sh != null) alongNowDia.setShape(sh.frets, now.contains("b"));
            alongNowName.setScaleX(1.15f); alongNowName.setScaleY(1.15f);
            alongNowName.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
        }
        String nx = next == null ? "—" : next;
        if (!nx.equals(alongNext)) {
            alongNext = nx;
            alongNextName.setText(nx);
            ChordUtils.Shape sh = next == null ? null : ChordUtils.shape(next);
            alongNextDia.setVisibility(sh == null ? View.INVISIBLE : View.VISIBLE);
            if (sh != null) alongNextDia.setShape(sh.frets, next.contains("b"));
        }
    }
}
