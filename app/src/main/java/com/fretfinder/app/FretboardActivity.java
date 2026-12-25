package com.fretfinder.app;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** The fretboard explorer (landscape): tap frets, highlight notes, listen to single notes. */
public class FretboardActivity extends Activity {

    private static final int REQ_MIC = 1;
    private static final String[] STRING_NAMES = {"6th · low E", "5th · A", "4th · D", "3rd · G", "2nd · B", "1st · high E"};

    // Theme: UDCORP / The ASCEND Way
    private static final int CARD_BORDER = Ui.BORDER;
    private static final int PILL = Ui.PILL, PILL_DARK = Ui.PILL_DARK;
    private static final int TEXT = Ui.TEXT, TEXT_DIM = Ui.HERO_MUTED;
    private static final int[] GRAD_TAP = Ui.AMBER;
    private static final int[] GRAD_NOTE = Ui.INDIGO;
    private static final int[] GRAD_MIC = Ui.TEAL;

    private FretboardView board;
    private TunerMeterView meter;
    private TextView bigNote, modeTag, detail, micText, namesBtn;
    private LinearLayout micBox;
    private IconView micIcon;
    private final TextView[] chips = new TextView[12];

    private final TonePlayer tone = new TonePlayer();
    private PitchListener listener;

    private boolean flats, showLabels;
    private int selectedPc = -1;
    private float dp;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        dp = getResources().getDisplayMetrics().density;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Ui.themeWindow(this);

        flats = SettingsSheet.flats(this);

        // ── Layout: navigation rail on the left, fretboard area on the right ──
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.HORIZONTAL);
        outer.setBackground(Ui.background());

        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setPadding(px(6), px(10), px(6), px(10));
        rail.setBackgroundColor(0x660A0D18);
        LinearLayout navHome = Kit.navItem(this, IconView.Icon.HOUSE, Lang.t("Home"), Ui.INDIGO, true);
        navHome.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        rail.addView(navHome);
        LinearLayout navSongs = Kit.navItem(this, IconView.Icon.SONGS, Lang.t("Songs"), Ui.AMBER, false);
        navSongs.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { open(SongsActivity.class); } });
        rail.addView(navSongs);
        LinearLayout navTuner = Kit.navItem(this, IconView.Icon.TUNER, Lang.t("Tuner"), Ui.TEAL, false);
        navTuner.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { open(TunerActivity.class); } });
        rail.addView(navTuner);
        LinearLayout navPractice = Kit.navItem(this, IconView.Icon.PRACTICE, Lang.t("Practice"), Ui.ROSE, false);
        navPractice.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { open(PracticeActivity.class); } });
        rail.addView(navPractice);
        rail.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        LinearLayout navSettings = Kit.navItem(this, IconView.Icon.SETTINGS, Lang.t("Settings"), Ui.VIOLET, false);
        navSettings.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openSettings(); } });
        rail.addView(navSettings);
        android.widget.ScrollView railScroll = new android.widget.ScrollView(this);
        railScroll.setFillViewport(true);
        railScroll.setVerticalScrollBarEnabled(false);
        railScroll.addView(rail);
        outer.addView(railScroll, new LinearLayout.LayoutParams(px(72), LinearLayout.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(px(12), px(10), px(12), px(6));
        outer.addView(root, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        // ── Top row: note readout + Listen ──
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(px(16), px(4), px(14), px(4));
        card.setBackground(Ui.hero(this, 18));

        bigNote = new TextView(this);
        bigNote.setTypeface(Ui.DISPLAY);
        bigNote.setTextSize(34);
        bigNote.setTextColor(Ui.HERO_INK);
        bigNote.setMinWidth(px(70));
        bigNote.setIncludeFontPadding(false);
        bigNote.setText("–");
        card.addView(bigNote);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(px(10), 0, 0, 0);
        modeTag = new TextView(this);
        modeTag.setTextSize(11);
        modeTag.setTypeface(Ui.BODY_BOLD);
        modeTag.setPadding(px(9), px(2), px(9), px(2));
        modeTag.setLetterSpacing(0.06f);
        modeTag.setSingleLine(true);
        info.addView(modeTag, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        detail = new TextView(this);
        detail.setTextSize(13);
        detail.setTypeface(Ui.BODY);
        detail.setTextColor(TEXT_DIM);
        detail.setSingleLine(true);
        detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        detail.setPadding(0, px(3), 0, 0);
        info.addView(detail);
        meter = new TunerMeterView(this);
        meter.setVisibility(View.GONE);
        info.addView(meter, new LinearLayout.LayoutParams(px(240), px(30)));
        card.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(card, new LinearLayout.LayoutParams(0, px(64), 1f));

        micBox = new LinearLayout(this);
        micBox.setGravity(Gravity.CENTER);
        micBox.setPadding(px(18), 0, px(20), 0);
        micIcon = new IconView(this, IconView.Icon.MIC, Ui.TEXT, 20);
        micBox.addView(micIcon);
        micText = Ui.label(this, "Listen", 15, Ui.TEXT, Ui.BODY_BOLD);
        micText.setPadding(px(8), 0, 0, 0);
        micBox.addView(micText);
        Ui.pressEffect(micBox);
        micBox.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { toggleMic(); } });
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(64));
        ml.setMargins(px(10), 0, 0, 0);
        header.addView(micBox, ml);
        root.addView(header);

        // ── Note chips ──
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setPadding(0, px(8), 0, px(6));
        for (int i = 0; i < 12; i++) {
            final int pc = i;
            TextView chip = new TextView(this);
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(14);
            chip.setTypeface(Ui.BODY_BOLD);
            chip.setPadding(0, px(7), 0, px(7));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(px(3), 0, px(3), 0);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    bounce(v);
                    selectNote(selectedPc == pc ? -1 : pc);
                }
            });
            chips[i] = chip;
            chipRow.addView(chip, lp);
        }
        namesBtn = Ui.label(this, "Aa", 14, Ui.TEXT_SOFT, Ui.BODY_BOLD);
        namesBtn.setGravity(Gravity.CENTER);
        namesBtn.setPadding(0, px(8), 0, px(8));
        Ui.pressEffect(namesBtn);
        namesBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showLabels = !showLabels;
                board.setShowAllLabels(showLabels);
                styleNames();
                Toast.makeText(FretboardActivity.this, Lang.t(showLabels ? "Showing all note names" : "Note names hidden"), Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f);
        nl.setMargins(px(8), 0, 0, 0);
        chipRow.addView(namesBtn, nl);
        root.addView(chipRow);

        // ── Fretboard ──
        board = new FretboardView(this);
        board.setOnPositionTapListener(new FretboardView.OnPositionTapListener() {
            @Override public void onTap(int s, int fret, int midi) { onFretTapped(s, fret, midi); }
        });
        root.addView(board, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(outer);
        board.setFlats(flats);
        refreshChips();
        styleNames();
        setMicButton(false);
        setIdle();

        listener = new PitchListener(new PitchListener.Callback() {
            @Override public void onNote(int midi, double hz, double cents) { onDetected(midi, hz, cents); }
        });
    }

    // ── Readout ──
    private void showNote(String name, int octave, int color) {
        SpannableString s = new SpannableString(octave == Integer.MIN_VALUE ? name : name + octave);
        if (octave != Integer.MIN_VALUE) {
            s.setSpan(new RelativeSizeSpan(0.42f), name.length(), s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new ForegroundColorSpan(Ui.HERO_MUTED), name.length(), s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        bigNote.setText(s);
        bigNote.setTextColor(color);
        bigNote.setScaleX(0.85f);
        bigNote.setScaleY(0.85f);
        bigNote.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
    }

    private void setTag(String label, int[] grad, int textColor) {
        modeTag.setText(label);
        modeTag.setTextColor(textColor);
        modeTag.setBackground(gradient(grad, 10));
    }

    private void setIdle() {
        bigNote.setText("–");
        bigNote.setTextColor(Ui.HERO_INK);
        setTag(Ui.BRAND, new int[]{0x408E97F2, 0x408E97F2}, Ui.INDIGO[0]);
        detail.setText(Lang.t("Tap a fret, pick a note, or press Listen"));
    }

    // ── Tap mode ──
    private void onFretTapped(int s, int fret, int midi) {
        if (listener.isRunning()) stopMic();
        showNote(Notes.name(midi, flats), Notes.octave(midi), GRAD_TAP[0]);
        setTag(Lang.t("Tapped"), GRAD_TAP, 0xFF2A1800);
        detail.setText(String.format(Locale.US, "%s string · fret %d · %.1f Hz",
                STRING_NAMES[s], fret, Notes.frequency(midi)));
        tone.play(midi);
    }

    // ── Highlight mode ──
    private void selectNote(int pc) {
        selectedPc = pc;
        board.setHighlightPitchClass(pc);
        board.clearTap();
        refreshChips();
        if (pc >= 0) {
            String n = (flats ? Notes.FLATS : Notes.SHARPS)[pc];
            showNote(n, Integer.MIN_VALUE, GRAD_NOTE[0]);
            setTag(Lang.t("Highlight"), GRAD_NOTE, Ui.ON_ACCENT);
            detail.setText(countPositions(pc) + " positions of " + n + " on frets 0–" + FretboardView.NUM_FRETS);
        } else {
            setIdle();
        }
    }

    private int countPositions(int pc) {
        int n = 0;
        for (int open : Notes.STANDARD_TUNING)
            for (int f = 0; f <= FretboardView.NUM_FRETS; f++)
                if (Notes.pitchClass(open + f) == pc) n++;
        return n;
    }

    private void refreshChips() {
        String[] names = flats ? Notes.FLATS : Notes.SHARPS;
        for (int i = 0; i < 12; i++) {
            TextView c = chips[i];
            c.setText(names[i]);
            boolean accidental = names[i].length() > 1;
            if (i == selectedPc) {
                c.setBackground(gradient(GRAD_NOTE, 22));
                c.setTextColor(Ui.ON_ACCENT);
            } else {
                c.setBackground(rounded(accidental ? PILL_DARK : PILL, 22, CARD_BORDER));
                c.setTextColor(accidental ? TEXT_DIM : TEXT);
            }
        }
        if (selectedPc >= 0) bigNote.setText(names[selectedPc]);
    }

    private void styleNames() {
        namesBtn.setBackground(showLabels ? Ui.gradient(this, Ui.INDIGO, 22) : rounded(PILL, 22, CARD_BORDER));
        namesBtn.setTextColor(showLabels ? Ui.ON_ACCENT : Ui.TEXT_SOFT);
    }

    private void open(Class<?> screen) {
        if (listener.isRunning()) { stopMic(); setIdle(); }
        startActivity(new android.content.Intent(this, screen));
    }

    private void openSettings() {
        SettingsSheet.show(this, new Runnable() {
            @Override public void run() {
                boolean f = SettingsSheet.flats(FretboardActivity.this);
                if (f != flats) { flats = f; board.setFlats(flats); refreshChips(); }
            }
        });
    }

    // ── Microphone mode ──
    private void toggleMic() {
        if (listener.isRunning()) { stopMic(); setIdle(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        startMic();
    }

    private void startMic() {
        tone.stop();
        listener.start();
        setMicButton(true);
        board.clearTap();
        meter.setVisibility(View.VISIBLE);
        meter.setActive(false);
        detail.setVisibility(View.GONE);
        bigNote.setText("…");
        bigNote.setTextColor(GRAD_MIC[0]);
        setTag(Lang.t("Listening — play one note"), GRAD_MIC, Ui.ON_ACCENT);
    }

    private void stopMic() {
        listener.stop();
        setMicButton(false);
        board.setDetectedMidi(-1);
        meter.setVisibility(View.GONE);
        detail.setVisibility(View.VISIBLE);
    }

    private void onDetected(int midi, double hz, double cents) {
        if (midi < 0) {
            board.setDetectedMidi(-1);
            meter.setActive(false);
            bigNote.setText("…");
            setTag(Lang.t("Listening — play one note"), GRAD_MIC, Ui.ON_ACCENT);
            return;
        }
        board.setDetectedMidi(midi);
        meter.setActive(true);
        meter.setCents((float) cents);
        String n = Notes.name(midi, flats);
        if (!bigNote.getText().toString().equals(n + Notes.octave(midi)))
            showNote(n, Notes.octave(midi), GRAD_MIC[0]);
        setTag(String.format(Locale.US, "%.1f Hz · %+d cents", hz, Math.round(cents)), GRAD_MIC, Ui.ON_ACCENT);
    }

    private void setMicButton(boolean on) {
        micText.setText(Lang.t(on ? "Stop" : "Listen"));
        micText.setTextColor(on ? Ui.ON_ACCENT : TEXT);
        micIcon.set(on ? IconView.Icon.PAUSE : IconView.Icon.MIC, on ? Ui.ON_ACCENT : Ui.TEAL[0]);
        micBox.setBackground(on ? gradient(GRAD_MIC, 18) : rounded(PILL, 18, CARD_BORDER));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == REQ_MIC) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) startMic();
            else Toast.makeText(this, Lang.t("Microphone permission is needed to listen"), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean f = SettingsSheet.flats(this);
        if (f != flats) { flats = f; board.setFlats(flats); refreshChips(); }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (listener.isRunning()) { stopMic(); setIdle(); }
        tone.stop();
    }

    // ── UI helpers ──
    private TextView pill(String label) {
        TextView b = new TextView(this);
        b.setText(Lang.t(label));
        b.setTextColor(Ui.TEXT_SOFT);
        b.setTextSize(14);
        b.setTypeface(Ui.BODY_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(px(18), 0, px(18), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(44));
        lp.setMargins(px(8), 0, 0, 0);
        b.setLayoutParams(lp);
        b.setBackground(rounded(PILL, 22, CARD_BORDER));
        b.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start();
                else if (e.getAction() == android.view.MotionEvent.ACTION_UP || e.getAction() == android.view.MotionEvent.ACTION_CANCEL)
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                return false;
            }
        });
        return b;
    }

    private void bounce(View v) {
        ObjectAnimator.ofFloat(v, "scaleX", 0.88f, 1f).setDuration(200).start();
        ObjectAnimator.ofFloat(v, "scaleY", 0.88f, 1f).setDuration(200).start();
    }

    private GradientDrawable rounded(int color, int radiusDp, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(px(radiusDp));
        d.setStroke(Math.max(1, px(1)), stroke);
        return d;
    }

    private GradientDrawable gradient(int[] colors, int radiusDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        d.setCornerRadius(px(radiusDp));
        return d;
    }

    private int px(float dps) { return Math.round(dps * dp); }
}
