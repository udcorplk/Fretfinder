package com.fretfinder.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Guitar tuner: auto-detects the nearest string (or tune one string you pick),
 * several tunings, adjustable A4 reference, reference tones on long-press.
 */
public class TunerActivity extends Activity {

    private static final int REQ_MIC = 21;

    /** Name, then MIDI notes low string (6th) → high string (1st). */
    static final String[] TUNING_NAMES = {"Standard", "Drop D", "Half step down", "Full step down", "DADGAD", "Open G", "Open D"};
    static final int[][] TUNINGS = {
            {40, 45, 50, 55, 59, 64},
            {38, 45, 50, 55, 59, 64},
            {39, 44, 49, 54, 58, 63},
            {38, 43, 48, 53, 57, 62},
            {38, 45, 50, 55, 57, 62},
            {38, 43, 50, 55, 59, 62},
            {38, 45, 50, 54, 57, 62},
    };

    private SharedPreferences prefs;
    private PitchListener listener;
    private final TonePlayer tone = new TonePlayer();
    private final Handler handler = new Handler();

    private TunerGaugeView gauge;
    private TextView tuningBtn, refLabel, modeLabel;
    private final TextView[] strings = new TextView[6];

    private int tuning = 0;
    private int a4 = 440;
    private int locked = -1;                 // -1 = auto, else string index 0 (low E) … 5 (high E)
    private final boolean[] done = new boolean[6];
    private int lastString = -1;
    private long inTuneSince = 0;
    private double smoothHz = 0;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.themeWindow(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("tuner", MODE_PRIVATE);
        tuning = Math.min(TUNINGS.length - 1, prefs.getInt("tuning", 0));
        a4 = prefs.getInt("a4", 440);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackground(Ui.background());
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(px(16), px(12), px(16), px(20));
        sv.addView(root);

        // header
        LinearLayout header = row();
        LinearLayout back = Kit.iconButton(this, IconView.Icon.BACK, 40, null);
        ((LinearLayout.LayoutParams) back.getLayoutParams()).setMargins(0, 0, px(12), 0);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        header.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.overline(this));
        titles.addView(Ui.label(this, "Tuner", 28, Ui.TEXT, Ui.DISPLAY));
        header.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tuningBtn = Ui.label(this, "", 13, Ui.TEXT, Ui.BODY_BOLD);
        tuningBtn.setPadding(px(14), px(9), px(14), px(9));
        tuningBtn.setBackground(Ui.rounded(this, 0xFF151927, 16, 0xFF2E3550));
        Ui.pressEffect(tuningBtn);
        tuningBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { chooseTuning(); } });
        header.addView(tuningBtn);
        root.addView(header);

        // gauge card
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable cbg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{0xFF182040, 0xFF0F1322});
        cbg.setCornerRadius(px(26));
        cbg.setStroke(Math.max(1, px(1)), 0xFF262E4A);
        card.setBackground(cbg);
        card.setPadding(px(4), px(6), px(4), px(4));
        gauge = new TunerGaugeView(this);
        card.addView(gauge);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cl.setMargins(0, px(14), 0, 0);
        root.addView(card, cl);

        // mode + strings
        modeLabel = Ui.label(this, "", 13, Ui.TEXT_DIM, Ui.BODY_BOLD);
        modeLabel.setGravity(Gravity.CENTER);
        modeLabel.setPadding(0, px(16), 0, px(10));
        root.addView(modeLabel, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout stringRow = row();
        stringRow.setGravity(Gravity.CENTER);
        for (int i = 0; i < 6; i++) {
            final int idx = i;
            TextView b = Ui.label(this, "", 18, Ui.TEXT, Ui.DISPLAY);
            b.setGravity(Gravity.CENTER);
            b.setLineSpacing(0, 0.85f);
            Ui.pressEffect(b);
            b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { lock(locked == idx ? -1 : idx); } });
            b.setOnLongClickListener(new View.OnLongClickListener() { @Override public boolean onLongClick(View v) { playReference(idx); return true; } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(52), px(52));
            lp.setMargins(px(3), 0, px(3), 0);
            stringRow.addView(b, lp);
            strings[i] = b;
        }
        root.addView(stringRow);
        TextView hint = Ui.label(this, "Tap a string to tune only that one. Long-press to hear it.", 12, Ui.TEXT_FAINT, null);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, px(8), 0, 0);
        root.addView(hint, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // A4 reference: one tidy row
        LinearLayout ref = row();
        ref.setPadding(px(16), px(6), px(8), px(6));
        ref.setBackground(Ui.rounded(this, 0xFF151927, 18, 0xFF232838));
        LinearLayout rt = new LinearLayout(this);
        rt.setOrientation(LinearLayout.VERTICAL);
        TextView rh = Ui.label(this, Lang.t("REFERENCE PITCH"), 10, Ui.TEXT_DIM, Ui.BODY_BOLD);
        rh.setLetterSpacing(0.1f);
        rt.addView(rh);
        refLabel = Ui.label(this, "", 16, Ui.TEXT, Ui.DISPLAY);
        rt.addView(refLabel);
        ref.addView(rt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView minus = roundBtn("−");
        minus.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { setA4(a4 - 1); } });
        ref.addView(minus, new LinearLayout.LayoutParams(px(40), px(40)));
        TextView plus = roundBtn("+");
        plus.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { setA4(a4 + 1); } });
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(px(40), px(40));
        pl.setMargins(px(8), 0, 0, 0);
        ref.addView(plus, pl);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rl.setMargins(0, px(18), 0, 0);
        root.addView(ref, rl);

        setContentView(sv);

        listener = new PitchListener(new PitchListener.Callback() {
            @Override public void onNote(int midi, double hz, double cents) { }
        });
        // every reading goes through the tracker: confident readings only, octave mistakes folded to the string,
        // median of the last few, smoothing that calms down as the note settles
        listener.setRawCallback(new PitchListener.RawCallback() {
            @Override public void onReading(double hz) { onPitch(tracker.feed(hz, 1.0, targetFor(hz))); }
        });
        refreshAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening();
        else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
    }

    @Override
    protected void onPause() {
        super.onPause();
        listener.stop();
        tone.stop();
        handler.removeCallbacksAndMessages(null);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code != REQ_MIC) return;
        if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startListening();
        else {
            gauge.setIdle("Microphone permission needed");
            Toast.makeText(this, "Allow the microphone so the tuner can hear your guitar", Toast.LENGTH_LONG).show();
        }
    }

    private void startListening() {
        if (!listener.isRunning()) listener.start();
        gauge.setIdle(Lang.t("Play a string"));
    }

    // ── Pitch → reading ──────────────────────────────────────────────────

    private double freq(int midi) { return a4 * Math.pow(2, (midi - 69) / 12.0); }

    private final PitchTracker tracker = new PitchTracker();

    /** The string a raw reading belongs to (the locked one, else the nearest, allowing for octave mistakes). */
    private double targetFor(double hz) {
        int[] t = TUNINGS[tuning];
        if (locked >= 0) return freq(t[locked]);
        if (hz <= 0) return -1;
        double best = Double.MAX_VALUE, f = -1;
        for (int i = 0; i < 6; i++) {
            double c = Math.abs(centsBetween(hz, freq(t[i])));
            c = Math.min(c, Math.min(Math.abs(c - 1200), Math.abs(c + 1200)) + 60);   // an octave off counts, but less
            if (c < best) { best = c; f = freq(t[i]); }
        }
        return best < 400 ? f : -1;
    }

    private static double centsBetween(double hz, double ref) { return 1200 * Math.log(hz / ref) / Math.log(2); }

    private void onPitch(double hz) {
        if (hz <= 0) {
            smoothHz = 0;
            inTuneSince = 0;
            gauge.setInTuneGlow(0);
            gauge.setIdle(Lang.t("Play a string"));
            highlight(-1);
            return;
        }
        smoothHz = hz;   // already steadied by the tracker

        int[] t = TUNINGS[tuning];
        int s = locked;
        if (s < 0) {
            double best = Double.MAX_VALUE;
            for (int i = 0; i < 6; i++) {
                double d = Math.abs(centsBetween(smoothHz, freq(t[i])));
                if (d < best) { best = d; s = i; }
            }
        }
        double cents = centsBetween(smoothHz, freq(t[s]));
        String name, oct;
        String hint;
        if (Math.abs(cents) > 350) {
            // far from any string: just show the note being played
            double m = 69 + 12 * Math.log(smoothHz / a4) / Math.log(2);
            int midi = (int) Math.round(m);
            name = Notes.name(midi, false);
            oct = String.valueOf(Notes.octave(midi));
            cents = (m - midi) * 100;
            hint = "Not near the " + (locked >= 0 ? stringName(locked) + " string" : "strings of " + TUNING_NAMES[tuning]);
            gauge.setReading(name, oct, String.format(Locale.US, "%.1f Hz", smoothHz), (float) cents, hint);
            highlight(locked);
            inTuneSince = 0;
            gauge.setInTuneGlow(0);
            return;
        }
        name = Notes.name(t[s], false);
        oct = String.valueOf(Notes.octave(t[s]));
        double absC = Math.abs(cents);
        hint = Lang.t(absC < 3 ? "In tune ✓" : cents < 0 ? "Tighten ↑  (too low)" : "Loosen ↓  (too high)");
        gauge.setReading(name, oct, String.format(Locale.US, "%.1f Hz", smoothHz) + "  ·  " + stringName(s), (float) cents, hint);
        highlight(s);

        // mark a string done after holding in tune for 0.6 s
        if (absC < 3) {
            long now = System.currentTimeMillis();
            if (s != lastString || inTuneSince == 0) inTuneSince = now;
            float g = Math.min(1f, (now - inTuneSince) / 600f);
            gauge.setInTuneGlow(g);
            if (g >= 1f && !done[s]) { done[s] = true; refreshStrings(); }
        } else {
            inTuneSince = 0;
            gauge.setInTuneGlow(0);
        }
        lastString = s;
    }

    // ── Controls ─────────────────────────────────────────────────────────

    private void lock(int s) {
        locked = s;
        smoothHz = 0;
        tracker.reset();
        refreshAll();
    }

    private void playReference(final int s) {
        listener.stop();
        tone.playHz(freq(TUNINGS[tuning][s]));
        gauge.setIdle("Playing " + stringName(s) + " (" + Notes.nameWithOctave(TUNINGS[tuning][s], false) + ")");
        highlight(s);
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(new Runnable() { @Override public void run() { startListening(); } }, 1500);
    }

    private void chooseTuning() {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        for (int i = 0; i < TUNINGS.length; i++) {
            final int which = i;
            boolean on = i == tuning;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(px(16), px(12), px(16), px(12));
            row.setBackground(on ? Ui.rounded(this, 0x334F5BD5, 16, 0xFF8E97F2) : Ui.rounded(this, Ui.PILL, 16, Ui.BORDER));
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = Ui.label(this, TUNING_NAMES[i], 16, Ui.TEXT, Ui.BODY_BOLD);
            top.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (on) top.addView(Ui.label(this, "✓", 18, 0xFF8E97F2, Ui.BODY_BOLD));
            row.addView(top);
            StringBuilder notes = new StringBuilder();
            for (int m : TUNINGS[i]) notes.append(Notes.name(m, false)).append("  ");
            TextView n = Ui.label(this, notes.toString().trim(), 13, Ui.TEXT_DIM, Ui.BODY_BOLD);
            n.setPadding(0, px(3), 0, 0);
            row.addView(n);
            Ui.pressEffect(row);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    tuning = which;
                    prefs.edit().putInt("tuning", tuning).apply();
                    java.util.Arrays.fill(done, false);
                    locked = -1;
                    smoothHz = 0;
                    refreshAll();
                    if (holder[0] != null) holder[0].dismiss();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, px(i == 0 ? 12 : 0), 0, px(8));
            list.addView(row, lp);
        }
        holder[0] = Kit.sheet(this, Lang.t("Tuning"), list);
    }

    private void setA4(int v) {
        a4 = Math.max(430, Math.min(450, v));
        prefs.edit().putInt("a4", a4).apply();
        refLabel.setText("A4  =  " + a4 + " Hz");
    }

    private String stringName(int s) {
        String[] ord = {"6th", "5th", "4th", "3rd", "2nd", "1st"};
        return ord[s] + " " + Notes.name(TUNINGS[tuning][s], false);
    }

    private void refreshAll() {
        tuningBtn.setText(TUNING_NAMES[tuning] + "  ▾");
        refLabel.setText("A4  =  " + a4 + " Hz");
        modeLabel.setText(locked < 0 ? Lang.t("Auto: play any string") : "Tuning the " + stringName(locked) + " string. Tap it again for auto.");
        refreshStrings();
    }

    private int highlighted = -2;

    private void highlight(int s) {
        if (s == highlighted) return;
        highlighted = s;
        refreshStrings();
    }

    private void refreshStrings() {
        int[] t = TUNINGS[tuning];
        for (int i = 0; i < 6; i++) {
            TextView b = strings[i];
            boolean isLocked = i == locked, isNow = i == highlighted;
            android.text.SpannableString s = new android.text.SpannableString(Notes.name(t[i], false) + "\n" + (done[i] ? "✓" : String.valueOf(6 - i)));
            int nl = s.toString().indexOf('\n');
            s.setSpan(new android.text.style.RelativeSizeSpan(0.6f), nl + 1, s.length(), 0);
            b.setText(s);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            if (isLocked) {
                g.setColors(new int[]{Ui.INDIGO[0], Ui.INDIGO[1]});
                b.setTextColor(Ui.ON_ACCENT);
            } else if (isNow) {
                g.setColor(0x334F5BD5);
                g.setStroke(px(2), Ui.INDIGO[0]);
                b.setTextColor(Ui.TEXT);
            } else if (done[i]) {
                g.setColor(0x224CC4B2);
                g.setStroke(px(2), Ui.TEAL[0]);
                b.setTextColor(Ui.TEAL[0]);
            } else {
                g.setColor(0xFF151927);
                g.setStroke(px(1), 0xFF2A3048);
                b.setTextColor(Ui.TEXT);
            }
            b.setBackground(g);
        }
    }

    private TextView roundBtn(String s) {
        TextView b = Ui.label(this, s, 20, Ui.TEXT, Ui.BODY_BOLD);
        b.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(0xFF1E2333);
        g.setStroke(px(1), 0xFF2E3550);
        b.setBackground(g);
        Ui.pressEffect(b);
        return b;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private int px(float dp) { return Ui.px(this, dp); }
}
