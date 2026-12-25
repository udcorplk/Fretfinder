package com.fretfinder.app;

import android.Manifest;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Practice: fretboard note quiz, scales and arpeggios that play note by note, one-minute chord changes, and a chord finder that listens. */
public class PracticeActivity extends Activity {

    private static final int REQ_MIC = 41;
    private static final String[] COMMON = {"C", "D", "E", "G", "A", "Am", "Em", "Dm", "F", "Bm", "E7", "A7", "D7", "G7", "B7", "C7"};

    private SharedPreferences prefs;
    private final Handler handler = new Handler();
    private final Random rnd = new Random();
    private final TonePlayer tone = new TonePlayer();
    private ChordListener chordListener;
    private Runnable afterPermission;

    private LinearLayout body;
    private TextView[] tabs = new TextView[4];
    private static final int[] TAB_ORDER = {0, 3, 1, 2};   // shown: Notes, Scales, Changes, Finder
    private static final int TILE = 0xFF151927, TILE_LINE = 0xFF232838;
    private int tab = 0;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.themeWindow(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("practice", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.background());
        root.setPadding(px(16), px(12), px(16), 0);

        LinearLayout header = row();
        LinearLayout back = Kit.iconButton(this, IconView.Icon.BACK, 40, null);
        ((LinearLayout.LayoutParams) back.getLayoutParams()).setMargins(0, 0, px(12), 0);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        header.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.overline(this));
        titles.addView(Ui.label(this, Lang.t("Practice"), 26, Ui.TEXT, Ui.DISPLAY));
        header.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        LinearLayout tabRow = row();
        tabRow.setPadding(px(4), px(4), px(4), px(4));
        tabRow.setBackground(Ui.rounded(this, TILE, 18, TILE_LINE));
        String[] names = {Lang.t("Notes"), Lang.t("Changes"), Lang.t("Finder"), Lang.t("Scales")};
        for (int i : TAB_ORDER) {
            final int k = i;
            tabs[i] = Ui.label(this, names[i], 13, Ui.TEXT_SOFT, Ui.BODY_BOLD);
            tabs[i].setGravity(Gravity.CENTER);
            tabs[i].setSingleLine(true);
            tabs[i].setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showTab(k); } });
            tabRow.addView(tabs[i], new LinearLayout.LayoutParams(0, px(40), 1f));
        }
        LinearLayout.LayoutParams trl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trl.setMargins(0, px(14), 0, px(4));
        root.addView(tabRow, trl);

        ScrollView sv = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, px(8), 0, px(30));
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        showTab(prefs.getInt("tab", 0));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (tab == 3 && sAuto && sPlayBtn != null) handler.postDelayed(autoStart, 700);
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopListening();
        stopChanges();
        stopScale();
        tone.stop();
    }

    private void showTab(int k) {
        stopListening();
        stopChanges();
        stopScale();
        handler.removeCallbacksAndMessages(null);
        tab = k;
        prefs.edit().putInt("tab", k).apply();
        for (int i = 0; i < 4; i++) {
            int[] g = i == 0 ? Ui.INDIGO : i == 1 ? Ui.ROSE : i == 2 ? Ui.TEAL : Ui.AMBER;
            tabs[i].setBackground(i == k ? Ui.gradient(this, g, 14) : null);
            tabs[i].setTextColor(i == k ? Ui.ON_ACCENT : Ui.TEXT_SOFT);
        }
        body.removeAllViews();
        if (k == 0) buildQuiz(); else if (k == 1) buildChanges(); else if (k == 2) buildFinder(); else buildScales();
    }

    // ════════════════════════ Note quiz ════════════════════════

    private FretboardView qBoard;
    private TextView qPrompt, qScore, qStreakText, qBestText;
    private LinearLayout qAnswers;
    private boolean qFindMode, qNaturals;
    private int qMaxFret, qString, qFret, qTarget, qRight, qTotal, qStreak;
    private boolean qLocked;

    private void buildQuiz() {
        qFindMode = prefs.getBoolean("q_find", false);
        qNaturals = prefs.getBoolean("q_nat", false);
        qMaxFret = prefs.getInt("q_max", 5);
        qRight = qTotal = qStreak = 0;

        body.addView(caption(Lang.t("Learn where every note is. Name the note shown, or find a note on a given string.")));
        LinearLayout opts = row();
        opts.setPadding(0, px(8), 0, 0);
        final TextView mode = settingChip(), range = settingChip(), nat = settingChip();
        Runnable label = new Runnable() {
            @Override public void run() {
                mode.setText((qFindMode ? "⌖  " + Lang.t("Find the note") : "?  " + Lang.t("Name the note")) + "  ▾");
                range.setText(Lang.t("Frets") + " 0–" + qMaxFret + "  ▾");
                nat.setText((qNaturals ? Lang.t("Natural notes") : Lang.t("All notes")) + "  ▾");
            }
        };
        label.run();
        final Runnable relabel = label;
        mode.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            qFindMode = !qFindMode; prefs.edit().putBoolean("q_find", qFindMode).apply(); relabel.run(); nextQuestion(); } });
        range.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            qMaxFret = qMaxFret == 5 ? 12 : qMaxFret == 12 ? 15 : 5; prefs.edit().putInt("q_max", qMaxFret).apply(); relabel.run(); nextQuestion(); } });
        nat.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            qNaturals = !qNaturals; prefs.edit().putBoolean("q_nat", qNaturals).apply(); relabel.run(); nextQuestion(); } });
        opts.addView(mode, chipLp()); opts.addView(range, chipLp()); opts.addView(nat, chipLp());
        HorizontalScrollView os = new HorizontalScrollView(this);
        os.setHorizontalScrollBarEnabled(false);
        os.addView(opts);
        body.addView(os);

        // three small stat cards: score, streak, best
        LinearLayout stats = row();
        stats.setPadding(0, px(14), 0, 0);
        qScore = statCard(stats, Lang.t("Score"), Ui.INDIGO[0]);
        qStreakText = statCard(stats, Lang.t("Streak"), Ui.TEAL[0]);
        qBestText = statCard(stats, Lang.t("Best"), Ui.AMBER[0]);
        body.addView(stats);
        qPrompt = Ui.label(this, "", 22, Ui.TEXT, Ui.DISPLAY);
        qPrompt.setPadding(px(2), px(16), 0, px(2));
        body.addView(qPrompt);

        qBoard = new FretboardView(this);
        qBoard.setFretCount(12);
        qBoard.setTapMarker(false);
        qBoard.setOnPositionTapListener(new FretboardView.OnPositionTapListener() {
            @Override public void onTap(int s, int f, int midi) { if (qFindMode) answerFind(s, f, midi); }
        });
        LinearLayout boardCard = new LinearLayout(this);
        boardCard.setPadding(px(4), px(8), px(6), px(2));
        boardCard.setBackground(Ui.rounded(this, TILE, 20, TILE_LINE));
        boardCard.addView(qBoard, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(206)));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bl.setMargins(0, px(8), 0, px(10));
        body.addView(boardCard, bl);

        qAnswers = new LinearLayout(this);
        qAnswers.setOrientation(LinearLayout.VERTICAL);
        body.addView(qAnswers);
        nextQuestion();
    }

    private boolean isNatural(int pc) { return Notes.SHARPS[pc].length() == 1; }

    private void nextQuestion() {
        qLocked = false;
        qBoard.setFretCount(Math.max(5, qMaxFret));
        int s, f, midi, tries = 0;
        do {
            s = rnd.nextInt(6);
            f = rnd.nextInt(qMaxFret + 1);
            midi = Notes.STANDARD_TUNING[s] + f;
            tries++;
        } while ((qNaturals && !isNatural(Notes.pitchClass(midi)) || (s == qString && f == qFret)) && tries < 50);
        qString = s; qFret = f; qTarget = Notes.pitchClass(midi);
        updateScore();
        qAnswers.removeAllViews();
        if (qFindMode) {
            String[] ord = {"6th (low E)", "5th (A)", "4th (D)", "3rd (G)", "2nd (B)", "1st (high E)"};
            qPrompt.setText(Lang.t("Find") + " " + Notes.SHARPS[qTarget] + " · " + Lang.t(ord[s]));
            qBoard.setMarks(null, null);
            qAnswers.addView(caption(Lang.t("Tap the fret on that string where the note is.")));
        } else {
            qPrompt.setText(Lang.t("Which note is this?"));
            qBoard.setMarks(new int[][]{{s, f, 0}}, new String[]{"?"});
            for (int r = 0; r < 2; r++) {
                LinearLayout line = row();
                line.setPadding(0, px(4), 0, px(4));
                for (int c = 0; c < 6; c++) {
                    final int pc = r * 6 + c;
                    // like keys: natural notes light, sharps darker with their flat name underneath
                    boolean natural = isNatural(pc);
                    final TextView b = Ui.label(this, "", 17, Ui.TEXT, Ui.DISPLAY_BOLD);
                    if (natural) b.setText(Notes.SHARPS[pc]);
                    else {
                        android.text.SpannableString ks = new android.text.SpannableString(Notes.SHARPS[pc] + "\n" + Notes.FLATS[pc].replace("b", "♭"));
                        ks.setSpan(new android.text.style.RelativeSizeSpan(0.62f), Notes.SHARPS[pc].length() + 1, ks.length(), 0);
                        ks.setSpan(new android.text.style.ForegroundColorSpan(Ui.TEXT_DIM), Notes.SHARPS[pc].length() + 1, ks.length(), 0);
                        b.setText(ks);
                        b.setLineSpacing(0, 0.9f);
                    }
                    b.setGravity(Gravity.CENTER);
                    boolean disabled = qNaturals && !natural;
                    b.setBackground(Ui.rounded(this, disabled ? 0xFF0F121B : natural ? 0xFF222838 : 0xFF151927, 16, natural ? 0xFF2E3550 : TILE_LINE));
                    if (disabled) b.setTextColor(0xFF2E3344);
                    else {
                        Ui.pressEffect(b);
                        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { answerName(pc, b); } });
                    }
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(56), 1f);
                    lp.setMargins(px(3), 0, px(3), 0);
                    line.addView(b, lp);
                }
                qAnswers.addView(line);
            }
        }
    }

    private void answerName(int pc, TextView b) {
        if (qLocked) return;
        qLocked = true;
        boolean ok = pc == qTarget;
        score(ok);
        b.setBackground(Ui.gradient(this, ok ? Ui.TEAL : Ui.ROSE, 16));
        b.setTextColor(Ui.ON_ACCENT);
        qBoard.setMarks(new int[][]{{qString, qFret, ok ? 1 : 2}}, new String[]{Notes.SHARPS[qTarget]});
        tone.play(Notes.STANDARD_TUNING[qString] + qFret);
        qPrompt.setText(ok ? Lang.t("Right!") + " " + Notes.SHARPS[qTarget] : Lang.t("It's") + " " + Notes.SHARPS[qTarget]);
        handler.postDelayed(new Runnable() { @Override public void run() { nextQuestion(); } }, ok ? 800 : 1500);
    }

    private void answerFind(int s, int f, int midi) {
        if (qLocked) return;
        boolean ok = s == qString && Notes.pitchClass(midi) == qTarget;
        if (s != qString) { Toast.makeText(this, Lang.t("Use the string shown in the question"), Toast.LENGTH_SHORT).show(); return; }
        qLocked = true;
        score(ok);
        tone.play(midi);
        List<int[]> m = new ArrayList<int[]>();
        List<String> l = new ArrayList<String>();
        m.add(new int[]{s, f, ok ? 1 : 2});
        l.add(Notes.SHARPS[Notes.pitchClass(midi)]);
        if (!ok) {
            for (int ff = 0; ff <= qBoard.fretCount(); ff++)
                if (Notes.pitchClass(Notes.STANDARD_TUNING[s] + ff) == qTarget) { m.add(new int[]{s, ff, 1}); l.add(Notes.SHARPS[qTarget]); }
        }
        qBoard.setMarks(m.toArray(new int[0][]), l.toArray(new String[0]));
        qPrompt.setText(ok ? Lang.t("Right!") : Lang.t("Here it is"));
        handler.postDelayed(new Runnable() { @Override public void run() { nextQuestion(); } }, ok ? 800 : 1700);
    }

    private void score(boolean ok) {
        qTotal++;
        if (ok) { qRight++; qStreak++; } else qStreak = 0;
        int best = prefs.getInt("q_best", 0);
        if (qStreak > best) prefs.edit().putInt("q_best", qStreak).apply();
        updateScore();
    }

    private void updateScore() {
        qScore.setText(qRight + " / " + qTotal);
        qStreakText.setText(String.valueOf(qStreak));
        qBestText.setText(String.valueOf(prefs.getInt("q_best", 0)));
    }

    // ════════════════════════ Chord changes ════════════════════════

    private String chA = "G", chB = "C";
    private int changes = 0;
    private CountDownTimer timer;
    private boolean listenCount;
    private String lastHeard;
    private TextView countText, bestText, startBtn, tapPad, listenBtn;
    private RingTimerView ring;
    private LinearLayout pickRow, diagrams;
    private boolean pickingA = true;

    private void buildChanges() {
        chA = prefs.getString("ch_a", "G");
        chB = prefs.getString("ch_b", "C");
        body.addView(caption(Lang.t("Switch between two chords as many times as you can in one minute. Do it daily and watch your best score grow.")));

        diagrams = row();
        diagrams.setGravity(Gravity.CENTER);
        diagrams.setPadding(0, px(8), 0, 0);
        body.addView(diagrams);

        body.addView(caption(Lang.t("Tap a chord below to change the highlighted one.")));
        HorizontalScrollView ps = new HorizontalScrollView(this);
        ps.setHorizontalScrollBarEnabled(false);
        pickRow = row();
        ps.addView(pickRow);
        body.addView(ps);

        LinearLayout status = row();
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.setPadding(px(14), px(14), px(14), px(14));
        status.setBackground(Ui.rounded(this, TILE, 20, TILE_LINE));
        ring = new RingTimerView(this);
        ring.set(1f, "1:00");
        status.addView(ring, new LinearLayout.LayoutParams(px(112), px(112)));
        LinearLayout cnt = new LinearLayout(this);
        cnt.setOrientation(LinearLayout.VERTICAL);
        cnt.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView cl = Ui.label(this, Lang.t("CHANGES"), 11, Ui.TEXT_DIM, Ui.BODY_BOLD);
        cl.setLetterSpacing(0.12f);
        cnt.addView(cl);
        countText = Ui.label(this, "0", 52, Ui.ROSE[0], Ui.DISPLAY);
        countText.setIncludeFontPadding(false);
        cnt.addView(countText);
        bestText = Ui.label(this, "", 12, Ui.TEXT_DIM, Ui.BODY_BOLD);
        bestText.setGravity(Gravity.CENTER);
        cnt.addView(bestText);
        status.addView(cnt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams stl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stl.setMargins(0, px(16), 0, 0);
        body.addView(status, stl);

        tapPad = Ui.label(this, Lang.t("Tap here each time you change"), 18, Ui.TEXT_SOFT, Ui.BODY_BOLD);
        tapPad.setGravity(Gravity.CENTER);
        tapPad.setBackground(Ui.rounded(this, TILE, 22, TILE_LINE));
        tapPad.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (timer != null && !listenCount) countChange(); } });
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(130));
        tp.setMargins(0, px(10), 0, 0);
        body.addView(tapPad, tp);

        LinearLayout btns = row();
        btns.setGravity(Gravity.CENTER);
        btns.setPadding(0, px(12), 0, 0);
        startBtn = Ui.pill(this, "");
        startBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (timer == null) startChanges(); else stopChanges(); } });
        btns.addView(startBtn);
        listenBtn = Ui.pill(this, "");
        listenBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (timer != null) return;
                listenCount = !listenCount;
                prefs.edit().putBoolean("ch_listen", listenCount).apply();
                refreshChangesUi();
            }
        });
        btns.addView(listenBtn);
        body.addView(btns);
        listenCount = prefs.getBoolean("ch_listen", false);
        refreshChangesUi();
    }

    private String pairKey() { return "best_" + chA + "_" + chB; }

    private void refreshChangesUi() {
        diagrams.removeAllViews();
        for (int i = 0; i < 2; i++) {
            final boolean a = i == 0;
            String c = a ? chA : chB;
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(px(6), px(8), px(6), px(6));
            boolean sel = a == pickingA;
            col.setBackground(sel ? Ui.rounded(this, 0x22EA86AD, 20, Ui.ROSE[0]) : Ui.rounded(this, TILE, 20, TILE_LINE));
            TextView cn = Ui.label(this, c, 24, sel ? Ui.ROSE[0] : Ui.TEXT, Ui.DISPLAY);
            cn.setPadding(px(6), px(2), 0, 0);
            LinearLayout.LayoutParams cnl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            col.addView(cn, cnl);
            ChordDiagramView d = new ChordDiagramView(this);
            d.setShape(ChordUtils.shape(c).frets, false);
            col.addView(d, new LinearLayout.LayoutParams(px(140), LinearLayout.LayoutParams.WRAP_CONTENT));
            col.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pickingA = a; refreshChangesUi(); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(px(4), 0, px(4), 0);
            diagrams.addView(col, lp);
        }
        pickRow.removeAllViews();
        for (final String c : COMMON) {
            TextView chip = Ui.label(this, c, 15, c.equals(chA) || c.equals(chB) ? Ui.ON_ACCENT : Ui.CHORD, Ui.BODY_BOLD);
            chip.setPadding(px(14), px(7), px(14), px(7));
            chip.setBackground(c.equals(chA) || c.equals(chB) ? Ui.gradient(this, Ui.AMBER, 16) : Ui.rounded(this, 0x1FE8A84C, 16, 0x66E8A84C));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (timer != null) return;
                    if (pickingA) { if (!c.equals(chB)) chA = c; pickingA = false; }
                    else { if (!c.equals(chA)) chB = c; pickingA = true; }
                    prefs.edit().putString("ch_a", chA).putString("ch_b", chB).apply();
                    refreshChangesUi();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, px(8), px(8), 0);
            pickRow.addView(chip, lp);
        }
        int best = prefs.getInt(pairKey(), 0);
        bestText.setText(Lang.t("Best") + "  " + chA + " ↔ " + chB + "  ·  " + best);
        startBtn.setText(timer == null ? "▶  " + Lang.t("Start 1 minute") : "■  " + Lang.t("Stop"));
        startBtn.setBackground(timer == null ? Ui.gradient(this, Ui.TEAL, 21) : Ui.rounded(this, Ui.PILL, 21, Ui.BORDER));
        startBtn.setTextColor(timer == null ? Ui.ON_ACCENT : Ui.TEXT);
        listenBtn.setText(listenCount ? "◉ " + Lang.t("Count by listening") : Lang.t("Count by tapping"));
        listenBtn.setBackground(listenCount ? Ui.gradient(this, Ui.INDIGO, 21) : Ui.rounded(this, Ui.PILL, 21, Ui.BORDER));
        listenBtn.setTextColor(listenCount ? Ui.ON_ACCENT : Ui.TEXT_SOFT);
        tapPad.setText(listenCount ? Lang.t("Listening: play the two chords and I'll count the changes")
                : Lang.t("Tap here each time you change"));
    }

    private void startChanges() {
        if (listenCount && !hasMic()) { askMic(new Runnable() { @Override public void run() { startChanges(); } }); return; }
        changes = 0;
        lastHeard = null;
        countText.setText("0");
        ring.set(1f, "1:00");
        timer = new CountDownTimer(60000, 200) {
            @Override public void onTick(long ms) {
                long secs = (ms + 999) / 1000;
                ring.set(ms / 60000f, secs >= 60 ? "1:00" : "0:" + String.format(Locale.US, "%02d", secs));
            }
            @Override public void onFinish() { finishChanges(); }
        }.start();
        if (listenCount) {
            chordListener = new ChordListener(new ChordListener.Callback() {
                @Override public void onChord(ChordDetector.Result r) {
                    if (r == null) return;
                    String which = sameChord(r, chA) ? chA : sameChord(r, chB) ? chB : null;
                    if (which == null) return;
                    if (lastHeard != null && !which.equals(lastHeard)) countChange();
                    lastHeard = which;
                    tapPad.setText(Lang.t("Heard") + " " + which);
                }
            });
            chordListener.start();
        }
        tapPad.setBackground(Ui.rounded(this, 0x26EA86AD, 22, Ui.ROSE[0]));
        refreshChangesUi();
    }

    /** Loose match: same root and same major/minor feel ("Am7" counts as Am). */
    static boolean sameChord(ChordDetector.Result r, String chord) {
        if (r.root != ChordUtils.rootPitchClass(chord)) return false;
        boolean minor = chord.matches("^[A-G][#b]?m(?!aj).*");
        boolean heardMinor = r.quality.startsWith("m") && !r.quality.startsWith("maj") || r.quality.equals("dim");
        return minor == heardMinor;
    }

    private void countChange() {
        changes++;
        countText.setText(String.valueOf(changes));
        countText.setScaleX(1.25f); countText.setScaleY(1.25f);
        countText.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
    }

    private void finishChanges() {
        int best = prefs.getInt(pairKey(), 0);
        boolean record = changes > best;
        if (record) prefs.edit().putInt(pairKey(), changes).apply();
        stopChanges();
        ring.set(0f, "0:00");
        tapPad.setBackground(Ui.rounded(this, record ? 0x264CC4B2 : TILE, 22, record ? Ui.TEAL[0] : TILE_LINE));
        refreshChangesUi();
        tapPad.setText(record ? "★ " + Lang.t("New best!") + "  " + changes + " " + Lang.t("changes") : changes + " " + Lang.t("changes") + ". " + Lang.t("Best is") + " " + Math.max(best, changes) + ".");
    }

    private void stopChanges() {
        if (timer != null) { timer.cancel(); timer = null; }
        if (chordListener != null && tab == 1) { chordListener.stop(); chordListener = null; }
        if (startBtn != null && tab == 1) refreshChangesUi();
    }

    // ════════════════════════ Chord finder ════════════════════════

    private TextView fName, fNotes, fStatus, fListen;
    private LinearLayout fChroma, fHistory;
    private ChordDiagramView fDiagram;
    private final List<String> history = new ArrayList<String>();

    private void buildFinder() {
        body.addView(caption(Lang.t("Strum a chord and let it ring. The app names it and shows how to play it.")));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(Ui.hero(this, 24));
        card.setPadding(px(16), px(16), px(16), px(16));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cl.setMargins(0, px(10), 0, 0);
        body.addView(card, cl);

        fStatus = Ui.label(this, Lang.t("Tap Listen to start"), 13, Ui.HERO_MUTED, Ui.BODY_BOLD);
        card.addView(fStatus);
        fName = Ui.label(this, "–", 72, Ui.HERO_INK, Ui.DISPLAY);
        card.addView(fName);
        fNotes = Ui.label(this, "", 17, Ui.AMBER[0], Ui.BODY_BOLD);
        card.addView(fNotes);

        // 12-note profile bars
        fChroma = row();
        fChroma.setGravity(Gravity.BOTTOM);
        fChroma.setPadding(0, px(14), 0, 0);
        card.addView(fChroma, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(90)));
        LinearLayout labels = row();
        for (int i = 0; i < 12; i++) {
            TextView t = Ui.label(this, Notes.SHARPS[i], 10, Ui.HERO_MUTED, Ui.BODY_BOLD);
            t.setGravity(Gravity.CENTER);
            labels.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        card.addView(labels, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        drawChroma(new float[12], -1);

        fDiagram = new ChordDiagramView(this);
        fDiagram.setVisibility(View.GONE);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(px(180), LinearLayout.LayoutParams.WRAP_CONTENT);
        dl.setMargins(0, px(10), 0, 0);
        card.addView(fDiagram, dl);

        fListen = Ui.pill(this, "");
        fListen.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (chordListener != null) stopListening(); else startListening();
            }
        });
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(px(170), px(46));
        ll.setMargins(0, px(14), 0, 0);
        card.addView(fListen, ll);
        updateListenBtn();

        body.addView(caption(Lang.t("Recently heard")));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        fHistory = row();
        hs.addView(fHistory);
        body.addView(hs);
        body.addView(caption(Lang.t("Works best with one guitar, little background noise, and the phone near the sound hole. Clean open chords are easiest.")));
    }

    private void updateListenBtn() {
        if (fListen == null) return;
        boolean on = chordListener != null;
        fListen.setText(on ? "■  " + Lang.t("Stop") : "◉  " + Lang.t("Listen"));
        fListen.setBackground(on ? Ui.rounded(this, Ui.PILL, 21, Ui.BORDER) : Ui.gradient(this, Ui.TEAL, 21));
        fListen.setTextColor(on ? Ui.TEXT : Ui.ON_ACCENT);
    }

    private void startListening() {
        if (!hasMic()) { askMic(new Runnable() { @Override public void run() { startListening(); } }); return; }
        chordListener = new ChordListener(new ChordListener.Callback() {
            @Override public void onChord(ChordDetector.Result r) { showDetected(r); }
        });
        chordListener.start();
        fStatus.setText(Lang.t("Listening… strum a chord"));
        updateListenBtn();
    }

    private void stopListening() {
        if (chordListener != null) { chordListener.stop(); chordListener = null; }
        if (tab == 2 && fStatus != null) { fStatus.setText(Lang.t("Tap Listen to start")); updateListenBtn(); }
    }

    private void showDetected(ChordDetector.Result r) {
        if (r == null) { fStatus.setText(Lang.t("Listening… strum a chord")); return; }
        fName.setText(r.name);
        ChordUtils.Tones t = ChordUtils.tones(r.name);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; t != null && i < t.pcs.length; i++) { if (i > 0) sb.append("  ·  "); sb.append(Notes.SHARPS[t.pcs[i]]); }
        fNotes.setText(sb.toString());
        fStatus.setText(r.confidence > 0.85f ? Lang.t("Sure") : r.confidence > 0.74f ? Lang.t("Likely") : Lang.t("Best guess"));
        drawChroma(r.chroma, r.root);
        fDiagram.setShape(ChordUtils.shape(r.name).frets, false);
        fDiagram.setVisibility(View.VISIBLE);
        if (history.isEmpty() || !history.get(0).equals(r.name)) {
            history.add(0, r.name);
            if (history.size() > 10) history.remove(history.size() - 1);
            fHistory.removeAllViews();
            for (String h : history) {
                TextView chip = Ui.label(this, h, 15, Ui.CHORD, Ui.BODY_BOLD);
                chip.setPadding(px(14), px(6), px(14), px(6));
                chip.setBackground(Ui.rounded(this, 0x1FE8A84C, 16, 0x66E8A84C));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, px(6), px(8), 0);
                fHistory.addView(chip, lp);
            }
        }
    }

    private void drawChroma(float[] c, int root) {
        fChroma.removeAllViews();
        float max = 0.0001f;
        for (float v : c) max = Math.max(max, v);
        ChordUtils.Tones t = root >= 0 ? ChordUtils.tones(fName.getText().toString()) : null;
        for (int i = 0; i < 12; i++) {
            boolean inChord = false;
            if (t != null) for (int p : t.pcs) if (p == i) inChord = true;
            View bar = new View(this);
            int col = i == root ? Ui.AMBER[0] : inChord ? Ui.TEAL[0] : 0xFF3A4260;
            bar.setBackground(Ui.rounded(this, col, 4, 0));
            int h = Math.max(px(4), Math.round(px(72) * c[i] / max));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, h, 1f);
            lp.setMargins(px(3), 0, px(3), 0);
            fChroma.addView(bar, lp);
        }
    }


    // ════════════════════════ Scales and arpeggios ════════════════════════

    private static final String[] ROOT_ASCII = {"C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"};
    private static final String[] ROOT_SHOWN = {"C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B"};
    private static final int BPM_MIN = 40, BPM_MAX = 200;

    private int sMode, sRoot, sScale, sShape, cRoot, cType, cView, sBpm, sDir, sPerBeat;
    private boolean sLoop, sFlats, sAuto;
    private android.widget.SeekBar sTempoBar;
    private TextView sPerBeatBtn, sAutoBtn, sTempoName;
    private List<ScaleTheory.Pos> sAsc = new ArrayList<ScaleTheory.Pos>(), sSeq = new ArrayList<ScaleTheory.Pos>();
    private int sStep = -1;
    private boolean sPlaying;
    private ScaleBoardView sBoard;
    private HandView sHand;
    private TextView sTitle, sSub, sDirText, sNote, sInterval, sFinger, sPlayBtn, sTempo, sDirBtn, sLoopBtn;
    private LinearLayout sStrip;
    private int[] sStripPcs = new int[0];

    private final Runnable scaleTick = new Runnable() {
        @Override public void run() {
            if (!sPlaying) return;
            sStep++;
            if (sStep >= sSeq.size()) {
                if (!sLoop) { sStep = sSeq.size() - 1; stopScale(); return; }
                sStep = 0;
            }
            try { showStep(sStep, true); }
            catch (RuntimeException e) { CrashLog.handled(PracticeActivity.this, "scale player", e); }
            handler.postDelayed(this, 60000L / (Math.max(BPM_MIN, sBpm) * Math.max(1, sPerBeat)));
        }
    };

    private void buildScales() {
        sMode = prefs.getInt("s_mode", 0);
        sRoot = prefs.getInt("s_root", 0);
        sScale = Math.min(prefs.getInt("s_scale", 0), ScaleTheory.SCALES.length - 1);
        sShape = prefs.getInt("s_shape", 0);
        cRoot = prefs.getInt("c_root", 9);
        cType = Math.min(prefs.getInt("c_type", 1), ScaleTheory.CHORD_TYPES.length - 1);
        cView = prefs.getInt("c_view", 1);
        sBpm = prefs.getInt("s_bpm", 84);
        sDir = prefs.getInt("s_dir", 2);
        sLoop = prefs.getBoolean("s_loop", true);
        sAuto = prefs.getBoolean("s_auto", true);
        sPerBeat = Math.max(1, Math.min(4, prefs.getInt("s_per_beat", 1)));
        sBpm = Math.max(BPM_MIN, Math.min(BPM_MAX, sBpm));

        body.addView(caption(Lang.t("Watch and hear every note of a scale or chord, one at a time, with the finger to use.")));
        LinearLayout modeRow = Kit.segmented(this, new String[]{Lang.t("Scales"), Lang.t("Chords")}, sMode, Ui.AMBER, new Kit.Choice() {
            @Override public void chosen(int k) { stopScale(); sMode = k; prefs.edit().putInt("s_mode", k).apply(); rebuildScales(); }
        });
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ml.setMargins(0, px(10), 0, 0);
        body.addView(modeRow, ml);

        // root
        final int root = sMode == 0 ? sRoot : cRoot;
        LinearLayout roots = row();
        for (int i = 0; i < 12; i++) {
            final int k = i;
            roots.addView(choiceChip(ROOT_SHOWN[i], i == root, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    stopScale();
                    if (sMode == 0) { sRoot = k; prefs.edit().putInt("s_root", k).apply(); }
                    else { cRoot = k; prefs.edit().putInt("c_root", k).apply(); }
                    rebuildScales();
                }
            }), chipLp());
        }
        body.addView(scroller(roots, root));

        // scale type or chord type
        LinearLayout types = row();
        int sel = sMode == 0 ? sScale : cType;
        int count = sMode == 0 ? ScaleTheory.SCALES.length : ScaleTheory.CHORD_TYPES.length;
        for (int i = 0; i < count; i++) {
            final int k = i;
            String name = sMode == 0 ? Lang.t(ScaleTheory.SCALES[i].name) : (i == 0 ? Lang.t("Major") : i == 1 ? Lang.t("Minor") : ScaleTheory.CHORD_TYPE_NAMES[i]);
            types.addView(choiceChip(name, i == sel, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    stopScale();
                    if (sMode == 0) { sScale = k; sShape = 0; prefs.edit().putInt("s_scale", k).putInt("s_shape", 0).apply(); }
                    else { cType = k; prefs.edit().putInt("c_type", k).apply(); }
                    rebuildScales();
                }
            }), chipLp());
        }
        body.addView(scroller(types, sel));

        // shape picker (scales) or grip / arpeggio (chords)
        if (sMode == 0) {
            final ScaleTheory.Scale sc = ScaleTheory.SCALES[sScale];
            final int shapes = ScaleTheory.shapeCount(sc);
            if (sShape >= shapes) sShape = 0;
            LinearLayout sh = row();
            sh.setGravity(Gravity.CENTER_VERTICAL);
            TextView prev = roundStep("‹"), next = roundStep("›");
            TextView lbl = Ui.label(this, Lang.t("Shape") + " " + (sShape + 1) + " / " + shapes, 15, Ui.TEXT, Ui.BODY_BOLD);
            lbl.setGravity(Gravity.CENTER);
            prev.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { stopScale(); sShape = (sShape + shapes - 1) % shapes; prefs.edit().putInt("s_shape", sShape).apply(); rebuildScales(); } });
            next.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { stopScale(); sShape = (sShape + 1) % shapes; prefs.edit().putInt("s_shape", sShape).apply(); rebuildScales(); } });
            sh.addView(prev, new LinearLayout.LayoutParams(px(44), px(44)));
            sh.addView(lbl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            sh.addView(next, new LinearLayout.LayoutParams(px(44), px(44)));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            sl.setMargins(0, px(10), 0, 0);
            body.addView(sh, sl);
        } else {
            LinearLayout v = Kit.segmented(this, new String[]{Lang.t("Chord shape"), Lang.t("Arpeggio")}, cView, Ui.INDIGO, new Kit.Choice() {
                @Override public void chosen(int k) { stopScale(); cView = k; prefs.edit().putInt("c_view", k).apply(); rebuildScales(); }
            });
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            vl.setMargins(0, px(10), 0, 0);
            body.addView(v, vl);
        }

        // the notes
        String title, sub, chordName = null;
        int rootPc;
        if (sMode == 0) {
            ScaleTheory.Scale sc = ScaleTheory.SCALES[sScale];
            sFlats = ScaleTheory.useFlats(sRoot, sc);
            sAsc = ScaleTheory.shape(sRoot, sc, sShape);
            rootPc = sRoot;
            title = ScaleBoardView.label(sRoot, sFlats) + " " + Lang.t(sc.name) + (sc.name.contains("pentatonic") ? "" : " " + Lang.t("scale"));
            sub = (ScaleTheory.notesPerString(sc) == 3 ? Lang.t("3 notes per string") : Lang.t("Box shape")) + "  ·  " + Lang.t("Shape") + " " + (sShape + 1);
            sStripPcs = new int[sc.steps.length];
            for (int i = 0; i < sc.steps.length; i++) sStripPcs[i] = (sRoot + sc.steps[i]) % 12;
        } else {
            chordName = ROOT_ASCII[cRoot] + ScaleTheory.CHORD_TYPES[cType];
            String t = ScaleTheory.CHORD_TYPES[cType];
            sFlats = ScaleTheory.useFlats(cRoot, (t.startsWith("m") && !t.startsWith("maj")) ? ScaleTheory.SCALES[1] : ScaleTheory.SCALES[0]);
            sAsc = cView == 0 ? ScaleTheory.chordShape(chordName) : ScaleTheory.arpeggio(chordName);
            rootPc = cRoot;
            ChordUtils.Tones tones = ChordUtils.tones(chordName);
            sStripPcs = tones != null ? tones.pcs : new int[]{cRoot};
            String shown = ROOT_SHOWN[cRoot] + ScaleTheory.CHORD_TYPES[cType].replace("b5", "♭5");
            title = shown + " " + (cView == 0 ? Lang.t("chord") : Lang.t("arpeggio"));
            sub = cView == 0 ? Lang.t("String by string, as you hold it") : Lang.t("Every chord note in this position");
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(px(10), px(16), px(10), px(14));
        card.setBackground(Ui.rounded(this, 0xFF10131D, 24, TILE_LINE));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cl.setMargins(0, px(14), 0, 0);
        body.addView(card, cl);

        sTitle = Ui.label(this, title, 30, Ui.TEXT, Ui.DISPLAY);
        sTitle.setGravity(Gravity.CENTER);
        card.addView(sTitle);
        sSub = Ui.label(this, sub.toUpperCase(Locale.US), 11, 0xFFC9A46A, Ui.BODY_BOLD);
        sSub.setLetterSpacing(0.18f);
        sSub.setGravity(Gravity.CENTER);
        sSub.setPadding(0, px(6), 0, px(8));
        card.addView(sSub);
        View rule = new View(this);
        rule.setBackgroundColor(0x55C9A46A);
        card.addView(rule, new LinearLayout.LayoutParams(px(160), px(1)));

        sBoard = new ScaleBoardView(this);
        sBoard.setNotes(sAsc, rootPc, sFlats);
        sBoard.setOnNoteTapListener(new ScaleBoardView.OnNoteTapListener() {
            @Override public void onTap(int index) {
                stopScale();
                ScaleTheory.Pos q = sAsc.get(index);
                sStep = sSeq.indexOf(q);
                showPos(q, index, null);
                tone.play(q.midi);
            }
        });
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bl.setMargins(0, px(12), 0, 0);
        card.addView(sBoard, bl);

        // now playing: direction, big note, interval · and the hand
        LinearLayout now = row();
        now.setGravity(Gravity.CENTER_VERTICAL);
        now.setPadding(px(6), px(8), px(4), 0);
        LinearLayout big = new LinearLayout(this);
        big.setOrientation(LinearLayout.VERTICAL);
        big.setGravity(Gravity.CENTER_HORIZONTAL);
        sDirText = Ui.label(this, "", 12, Ui.TEXT_SOFT, Ui.BODY_BOLD);
        sDirText.setLetterSpacing(0.3f);
        big.addView(sDirText);
        sNote = Ui.label(this, "", 72, Ui.AMBER[0], Ui.DISPLAY);
        sNote.setIncludeFontPadding(false);
        sNote.setShadowLayer(px(14), 0, 0, 0x88E8A84C);
        big.addView(sNote);
        sInterval = Ui.label(this, "", 14, 0xFFE9B96A, Ui.BODY_BOLD);
        sInterval.setLetterSpacing(0.12f);
        big.addView(sInterval);
        now.addView(big, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout handCol = new LinearLayout(this);
        handCol.setOrientation(LinearLayout.VERTICAL);
        handCol.setGravity(Gravity.CENTER_HORIZONTAL);
        sHand = new HandView(this);
        handCol.addView(sHand);
        sFinger = Ui.label(this, "", 12, 0xFFE9B96A, Ui.BODY_BOLD);
        sFinger.setLetterSpacing(0.12f);
        sFinger.setPadding(0, px(4), 0, 0);
        handCol.addView(sFinger);
        now.addView(handCol);
        card.addView(now, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // the notes of the scale or chord, in their colours
        TextView nl = Ui.label(this, Lang.t("NOTES"), 11, Ui.TEXT_DIM, Ui.BODY_BOLD);
        nl.setLetterSpacing(0.3f);
        nl.setPadding(0, px(14), 0, px(4));
        card.addView(nl);
        sStrip = row();
        sStrip.setGravity(Gravity.CENTER);
        card.addView(sStrip);

        // controls: play / stop, then the tempo card you can change while it plays
        sPlayBtn = Ui.pill(this, "");
        sPlayBtn.setTextSize(16);
        sPlayBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (sPlaying) stopScale(); else startScale(); } });
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(52));
        pl.setMargins(0, px(14), 0, 0);
        body.addView(sPlayBtn, pl);

        LinearLayout tempo = new LinearLayout(this);
        tempo.setOrientation(LinearLayout.VERTICAL);
        tempo.setPadding(px(14), px(12), px(14), px(12));
        tempo.setBackground(Ui.rounded(this, TILE, 20, TILE_LINE));
        LinearLayout tHead = row();
        tHead.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tTexts = new LinearLayout(this);
        tTexts.setOrientation(LinearLayout.VERTICAL);
        TextView tl = Ui.label(this, Lang.t("TEMPO"), 11, Ui.TEXT_DIM, Ui.BODY_BOLD);
        tl.setLetterSpacing(0.2f);
        tTexts.addView(tl);
        LinearLayout bpmLine = row();
        bpmLine.setGravity(Gravity.BOTTOM);
        sTempo = Ui.label(this, "", 34, Ui.AMBER[0], Ui.DISPLAY);
        sTempo.setIncludeFontPadding(false);
        bpmLine.addView(sTempo);
        TextView unit = Ui.label(this, " " + Lang.t("BPM"), 14, Ui.TEXT_SOFT, Ui.BODY_BOLD);
        unit.setPadding(0, 0, 0, px(4));
        bpmLine.addView(unit);
        tTexts.addView(bpmLine);
        sTempoName = Ui.label(this, "", 12, Ui.TEXT_DIM, Ui.BODY_BOLD);
        tTexts.addView(sTempoName);
        tHead.addView(tTexts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView minus = roundStep("−"), plus = roundStep("+");
        minus.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { setBpm(sBpm - (sBpm > 120 ? 5 : 2)); } });
        plus.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { setBpm(sBpm + (sBpm >= 120 ? 5 : 2)); } });
        tHead.addView(minus, new LinearLayout.LayoutParams(px(48), px(48)));
        LinearLayout.LayoutParams pll = new LinearLayout.LayoutParams(px(48), px(48));
        pll.setMargins(px(10), 0, 0, 0);
        tHead.addView(plus, pll);
        tempo.addView(tHead);
        sTempoBar = new android.widget.SeekBar(this);
        sTempoBar.setMax(BPM_MAX - BPM_MIN);
        sTempoBar.setProgress(sBpm - BPM_MIN);
        sTempoBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.AMBER[0]));
        sTempoBar.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.AMBER[0]));
        sTempoBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF3A4260));
        sTempoBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int v, boolean user) {
                if (!user) return;
                sBpm = BPM_MIN + v;          // takes effect from the next note, no restart
                refreshTempo();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) { prefs.edit().putInt("s_bpm", sBpm).apply(); }
        });
        LinearLayout.LayoutParams sbl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(40));
        sbl.setMargins(0, px(6), 0, 0);
        tempo.addView(sTempoBar, sbl);
        LinearLayout.LayoutParams tpl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tpl.setMargins(0, px(10), 0, 0);
        body.addView(tempo, tpl);

        LinearLayout opts = row();
        opts.setPadding(0, px(10), 0, 0);
        sDirBtn = settingChip();
        sLoopBtn = settingChip();
        sPerBeatBtn = settingChip();
        sAutoBtn = settingChip();
        sDirBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            boolean was = sPlaying;
            stopScale(); sDir = (sDir + 1) % 3; prefs.edit().putInt("s_dir", sDir).apply(); sSeq = ScaleTheory.order(sAsc, sDir); sStep = -1;
            refreshScaleUi(); if (was) startScale(); } });
        sLoopBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            sLoop = !sLoop; prefs.edit().putBoolean("s_loop", sLoop).apply(); refreshScaleUi(); } });
        sPerBeatBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            sPerBeat = sPerBeat % 4 + 1; prefs.edit().putInt("s_per_beat", sPerBeat).apply(); refreshScaleUi(); } });
        sAutoBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            sAuto = !sAuto; prefs.edit().putBoolean("s_auto", sAuto).apply(); refreshScaleUi(); } });
        opts.addView(sDirBtn, chipLp());
        opts.addView(sPerBeatBtn, chipLp());
        opts.addView(sLoopBtn, chipLp());
        opts.addView(sAutoBtn, chipLp());
        HorizontalScrollView optScroll = new HorizontalScrollView(this);
        optScroll.setHorizontalScrollBarEnabled(false);
        optScroll.addView(opts);
        body.addView(optScroll);
        body.addView(caption(Lang.t("Tap any note on the neck to hear it. White rings mark the root.")));

        sSeq = ScaleTheory.order(sAsc, sDir);
        sStep = -1;
        showIdle();
        refreshScaleUi();
        if (sAuto) handler.postDelayed(autoStart, 700);   // starts on its own; change the tempo as it plays
    }

    private final Runnable autoStart = new Runnable() {
        @Override public void run() { if (tab == 3 && !sPlaying && !isFinishing()) startScale(); }
    };

    private void rebuildScales() {
        body.removeAllViews();
        buildScales();
    }

    private void refreshScaleUi() {
        if (sPlayBtn == null) return;
        sPlayBtn.setText(sPlaying ? "■  " + Lang.t("Stop") : "▶  " + Lang.t("Play"));
        sPlayBtn.setBackground(sPlaying ? Ui.rounded(this, Ui.PILL, 25, Ui.BORDER) : Ui.gradient(this, Ui.AMBER, 25));
        sPlayBtn.setTextColor(sPlaying ? Ui.TEXT : Ui.ON_ACCENT);
        refreshTempo();
        String[] per = {"♩  " + Lang.t("1 note a beat"), "♫  " + Lang.t("2 notes a beat"), "3  " + Lang.t("notes a beat"), "4  " + Lang.t("notes a beat")};
        sPerBeatBtn.setText(per[sPerBeat - 1]);
        sAutoBtn.setText(sAuto ? "▶  " + Lang.t("Auto-play on") : Lang.t("Auto-play off"));
        sAutoBtn.setTextColor(sAuto ? Ui.AMBER[0] : Ui.TEXT_SOFT);
        String[] dirs = {"↑  " + Lang.t("Up"), "↓  " + Lang.t("Down"), "↕  " + Lang.t("Up and down")};
        sDirBtn.setText(dirs[sDir]);
        sLoopBtn.setText((sLoop ? "⟳  " + Lang.t("Loop on") : Lang.t("Play once")));
        sLoopBtn.setTextColor(sLoop ? Ui.TEAL[0] : Ui.TEXT_SOFT);
    }

    private void setBpm(int bpm) {
        sBpm = Math.max(BPM_MIN, Math.min(BPM_MAX, bpm));
        prefs.edit().putInt("s_bpm", sBpm).apply();
        if (sTempoBar != null) sTempoBar.setProgress(sBpm - BPM_MIN);
        refreshTempo();
    }

    private void refreshTempo() {
        if (sTempo == null) return;
        sTempo.setText(String.valueOf(sBpm));
        String name = sBpm < 60 ? "Very slow" : sBpm < 80 ? "Slow" : sBpm < 110 ? "Medium" : sBpm < 140 ? "Fast" : "Very fast";
        int nps = sBpm * Math.max(1, sPerBeat);
        sTempoName.setText(Lang.t(name) + "  ·  " + String.format(Locale.US, "%.1f", nps / 60f) + " " + Lang.t("notes a second"));
    }

    private void startScale() {
        if (sSeq.isEmpty()) return;
        sPlaying = true;
        if (sStep >= sSeq.size() - 1) sStep = -1;
        handler.removeCallbacks(scaleTick);
        handler.post(scaleTick);
        refreshScaleUi();
    }

    private void stopScale() {
        sPlaying = false;
        handler.removeCallbacks(scaleTick);
        handler.removeCallbacks(autoStart);
        if (tab == 3) refreshScaleUi();
    }

    private void showIdle() {
        if (sAsc.isEmpty()) return;
        ScaleTheory.Pos first = sSeq.get(0);
        sBoard.setCurrent(-1);
        sDirText.setText(Lang.t("READY"));
        sNote.setText(ScaleBoardView.label(first.pc, sFlats));
        sInterval.setText(Lang.t(first.interval).toUpperCase(Locale.US));
        setFinger(first.finger);
        paintStrip(-1);
    }

    private void showStep(int step, boolean sound) {
        ScaleTheory.Pos q = sSeq.get(step);
        String dir;
        if (sDir == 0) dir = Lang.t("ASCENDING");
        else if (sDir == 1) dir = Lang.t("DESCENDING");
        else dir = step < sAsc.size() ? Lang.t("ASCENDING") : Lang.t("DESCENDING");
        showPos(q, sAsc.indexOf(q), dir);
        if (sound) tone.play(q.midi);
    }

    private void showPos(ScaleTheory.Pos q, int ascIndex, String dir) {
        sBoard.setCurrent(ascIndex);
        sDirText.setText(dir == null ? Lang.t("NOTE") : dir);
        sNote.setText(ScaleBoardView.label(q.pc, sFlats));
        sNote.setScaleX(0.86f); sNote.setScaleY(0.86f);
        sNote.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
        sInterval.setText(Lang.t(q.interval).toUpperCase(Locale.US));
        setFinger(q.finger);
        paintStrip(q.pc);
    }

    private void setFinger(int f) {
        sHand.setFinger(f);
        sFinger.setText(f == 0 ? Lang.t("OPEN STRING") : Lang.t("FINGER") + " " + f);
    }

    private void paintStrip(int currentPc) {
        sStrip.removeAllViews();
        for (int pc : sStripPcs) {
            TextView t = Ui.label(this, ScaleBoardView.label(pc, sFlats), pc == currentPc ? 26 : 20, ScaleBoardView.colorFor(pc, sFlats), Ui.DISPLAY);
            t.setGravity(Gravity.CENTER);
            if (pc == currentPc) t.setShadowLayer(px(10), 0, 0, ScaleBoardView.colorFor(pc, sFlats));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(px(7), 0, px(7), 0);
            sStrip.addView(t, lp);
        }
    }

    private TextView choiceChip(String label, boolean on, View.OnClickListener l) {
        TextView t = Ui.label(this, label, 14, on ? Ui.ON_ACCENT : Ui.TEXT_SOFT, Ui.BODY_BOLD);
        t.setPadding(px(13), px(8), px(13), px(8));
        t.setSingleLine(true);
        t.setBackground(on ? Ui.gradient(this, Ui.AMBER, 15) : Ui.rounded(this, TILE, 15, TILE_LINE));
        Ui.pressEffect(t);
        t.setOnClickListener(l);
        return t;
    }

    private HorizontalScrollView scroller(final LinearLayout content, final int selected) {
        final HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        content.setPadding(0, px(10), 0, 0);
        hs.addView(content);
        hs.post(new Runnable() {
            @Override public void run() {
                if (selected < content.getChildCount()) {
                    View v = content.getChildAt(selected);
                    hs.scrollTo(Math.max(0, v.getLeft() - px(40)), 0);
                }
            }
        });
        return hs;
    }

    private TextView roundStep(String s) {
        TextView t = Ui.label(this, s, 20, Ui.TEXT, Ui.BODY_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.rounded(this, TILE, 22, TILE_LINE));
        Ui.pressEffect(t);
        return t;
    }

    // ════════════════════════ helpers ════════════════════════

    private boolean hasMic() { return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }

    private void askMic(Runnable then) {
        afterPermission = then;
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] res) {
        if (code == REQ_MIC && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED && afterPermission != null) afterPermission.run();
        else if (code == REQ_MIC) Toast.makeText(this, Lang.t("Microphone permission is needed to listen"), Toast.LENGTH_LONG).show();
        afterPermission = null;
    }

    private TextView caption(String s) {
        TextView t = Ui.label(this, s, 13, Ui.TEXT_DIM, null);
        t.setLineSpacing(0, 1.2f);
        t.setPadding(px(2), px(10), px(2), 0);
        return t;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private int px(float dp) { return Ui.px(this, dp); }

    // ── small parts shared by the tabs ──

    private TextView settingChip() {
        TextView t = Ui.label(this, "", 13, Ui.TEXT_SOFT, Ui.BODY_BOLD);
        t.setPadding(px(12), px(8), px(12), px(8));
        t.setSingleLine(true);
        t.setBackground(Ui.rounded(this, TILE, 14, TILE_LINE));
        Ui.pressEffect(t);
        return t;
    }

    private LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, px(8), 0);
        return lp;
    }

    /** Adds a small stat card (label over a big number) to the row and returns the number's TextView. */
    private TextView statCard(LinearLayout row, String label, int color) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(12), px(9), px(12), px(10));
        card.setBackground(Ui.rounded(this, TILE, 16, TILE_LINE));
        TextView l = Ui.label(this, label.toUpperCase(), 10, Ui.TEXT_DIM, Ui.BODY_BOLD);
        l.setLetterSpacing(0.1f);
        card.addView(l);
        TextView v = Ui.label(this, "0", 20, color, Ui.DISPLAY);
        v.setSingleLine(true);
        card.addView(v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(row.getChildCount() == 0 ? 0 : px(8), 0, 0, 0);
        row.addView(card, lp);
        return v;
    }
}
