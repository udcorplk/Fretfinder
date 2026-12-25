package com.fretfinder.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Listen & write: play a song near the phone; the app follows the chords live,
 * writes the words with Google Speech-to-Text, and builds a chord sheet to edit and save.
 */
public class CaptureActivity extends Activity {

    private static final int REQ_MIC = 51;
    private static final String[] LANGS = {"si-LK", "en-US", ""};

    private SharedPreferences prefs, keyPrefs;
    private SongRecorder recorder;
    private final Handler main = new Handler(Looper.getMainLooper());

    private TextView chordText, timeText, statusText, recLabel;
    private View levelBar;
    private LinearLayout recBtn, timeline;
    private IconView recIcon;
    private HorizontalScrollView timelineScroll;
    private String lastChip;
    private int lang;
    private Dialog progress;
    private TextView progressText;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.themeWindow(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("capture", MODE_PRIVATE);
        keyPrefs = getSharedPreferences("ocr", MODE_PRIVATE);
        lang = prefs.getInt("lang", 0);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackground(Ui.background());
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(px(16), px(12), px(16), px(24));
        sv.addView(root);

        LinearLayout header = row();
        LinearLayout back = Kit.iconButton(this, IconView.Icon.BACK, 40, null);
        ((LinearLayout.LayoutParams) back.getLayoutParams()).setMargins(0, 0, px(12), 0);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        header.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.overline(this));
        titles.addView(Ui.label(this, "Listen & write", 26, Ui.TEXT, Ui.DISPLAY));
        header.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        TextView intro = Ui.label(this, "Play a song from a speaker or another phone, near this phone. The app follows the chords as it plays, "
                + "writes down the words, and makes a chord sheet you can fix and save.", 13, Ui.TEXT_DIM, null);
        intro.setLineSpacing(0, 1.2f);
        intro.setPadding(px(2), px(12), px(2), 0);
        root.addView(intro);

        // live card
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(Ui.hero(this, 24));
        card.setPadding(px(16), px(16), px(16), px(18));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cl.setMargins(0, px(14), 0, 0);
        root.addView(card, cl);

        statusText = Ui.label(this, "Ready", 13, Ui.HERO_MUTED, Ui.BODY_BOLD);
        card.addView(statusText);
        chordText = Ui.label(this, "–", 64, Ui.HERO_INK, Ui.DISPLAY);
        card.addView(chordText);
        timeText = Ui.label(this, "0:00", 18, Ui.HERO_MUTED, Ui.BODY_BOLD);
        card.addView(timeText);
        LinearLayout levelTrack = new LinearLayout(this);
        levelTrack.setBackground(Ui.rounded(this, 0xFF2C3450, 4, 0));
        levelBar = new View(this);
        levelBar.setBackground(Ui.gradient(this, Ui.TEAL, 4));
        levelTrack.addView(levelBar, new LinearLayout.LayoutParams(0, px(6)));
        LinearLayout.LayoutParams lt = new LinearLayout.LayoutParams(px(200), px(6));
        lt.setMargins(0, px(10), 0, px(16));
        card.addView(levelTrack, lt);

        recBtn = new LinearLayout(this);
        recBtn.setGravity(Gravity.CENTER);
        recIcon = new IconView(this, IconView.Icon.MIC, Ui.ON_ACCENT, 34);
        recBtn.addView(recIcon);
        Ui.pressEffect(recBtn);
        recBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { toggle(); } });
        card.addView(recBtn, new LinearLayout.LayoutParams(px(88), px(88)));
        recLabel = Ui.label(this, "", 14, Ui.HERO_INK, Ui.BODY_BOLD);
        recLabel.setPadding(0, px(8), 0, 0);
        card.addView(recLabel);

        // chord timeline
        TextView tl = Ui.label(this, "Chords so far", 12, Ui.INDIGO[0], Ui.BODY_BOLD);
        tl.setPadding(px(2), px(16), 0, px(4));
        root.addView(tl);
        timelineScroll = new HorizontalScrollView(this);
        timelineScroll.setHorizontalScrollBarEnabled(false);
        timeline = row();
        timelineScroll.addView(timeline);
        root.addView(timelineScroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(44)));

        // lyrics language
        root.addView(Kit.row(this, Lang.t("Words"), Lang.t("Language the song is sung in"),
                Kit.segmented(this, new String[]{"සිංහල", "English", Lang.t("Chords only")}, lang, Ui.ROSE, new Kit.Choice() {
                    @Override public void chosen(int i) { lang = i; prefs.edit().putInt("lang", i).apply(); }
                })));

        TextView tips = Ui.label(this, "Tips: keep the phone 30 cm to 1 m from the speaker, at a normal volume. Clear singing over guitar or piano works best; "
                + "busy band mixes are harder. Up to " + (SongRecorder.MAX_SECONDS / 60) + " minutes. "
                + "Android doesn't let apps record music playing inside other apps, so the app listens through the microphone.", 12, Ui.TEXT_FAINT, null);
        tips.setLineSpacing(0, 1.2f);
        tips.setPadding(px(2), px(8), px(2), 0);
        root.addView(tips);

        setContentView(sv);
        recorder = new SongRecorder(this, new SongRecorder.Listener() {
            @Override public void onLive(long ms, String chord, float level) { live(ms, chord, level); }
            @Override public void onStopped() { stopped(); }
        });
        styleRec(false);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (recorder.isRunning() && isFinishing()) recorder.stop();
    }

    private void styleRec(boolean on) {
        recBtn.setBackground(Ui.gradient(this, on ? Ui.ROSE : Ui.TEAL, 44));
        recIcon.set(on ? IconView.Icon.PAUSE : IconView.Icon.MIC, Ui.ON_ACCENT);
        recLabel.setText(Lang.t(on ? "Stop and write the sheet" : "Start listening"));
    }

    private void toggle() {
        if (recorder.isRunning()) { recorder.stop(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        timeline.removeAllViews();
        lastChip = null;
        recorder.start();
        styleRec(true);
        statusText.setText(Lang.t("Listening… play the song"));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] res) {
        if (code == REQ_MIC && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) toggle();
        else if (code == REQ_MIC) Toast.makeText(this, Lang.t("Microphone permission is needed to listen"), Toast.LENGTH_LONG).show();
    }

    private void live(long ms, String chord, float level) {
        timeText.setText(fmt(ms));
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) levelBar.getLayoutParams();
        lp.width = Math.round(px(200) * level);
        levelBar.setLayoutParams(lp);
        if (chord != null) {
            chordText.setText(chord);
            if (!chord.equals(lastChip)) {
                lastChip = chord;
                TextView chip = Ui.label(this, chord, 15, Ui.CHORD, Ui.BODY_BOLD);
                chip.setPadding(px(12), px(6), px(12), px(6));
                chip.setBackground(Ui.rounded(this, 0x1FE8A84C, 16, 0x66E8A84C));
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                cl.setMargins(0, 0, px(6), 0);
                timeline.addView(chip, cl);
                timelineScroll.post(new Runnable() { @Override public void run() { timelineScroll.fullScroll(View.FOCUS_RIGHT); } });
            }
        }
    }

    private void stopped() {
        styleRec(false);
        statusText.setText(Lang.t("Ready"));
        if (recorder.samples() < SongRecorder.SR * 5) {
            Toast.makeText(this, Lang.t("That was too short. Record at least a few seconds of the song."), Toast.LENGTH_LONG).show();
            return;
        }
        // analyse the whole recording: find the music, the key and steady chords (talking and noise are ignored)
        showProgress(Lang.t("Finding the chords…"));
        final short[] audio = recorder.audio();
        final int total = recorder.samples();
        new Thread(new Runnable() {
            @Override public void run() {
                SongAnalyzer.Result r0;
                try {
                r0 = SongAnalyzer.analyze(audio, total, SongRecorder.SR, new SongAnalyzer.Progress() {
                    @Override public void at(final float fraction) {
                        main.post(new Runnable() { @Override public void run() {
                            if (progressText != null) progressText.setText(Lang.t("Finding the chords…") + "  " + Math.round(fraction * 100) + "%");
                        } });
                    }
                });
                } catch (Throwable e) {
                    CrashLog.handled(CaptureActivity.this, "finding chords", e);
                    main.post(new Runnable() { @Override public void run() {
                        hideProgress();
                        Toast.makeText(CaptureActivity.this, Lang.t("Couldn't finish that recording. Try a shorter one."), Toast.LENGTH_LONG).show();
                    } });
                    return;
                }
                final SongAnalyzer.Result r = r0;
                main.post(new Runnable() { @Override public void run() { hideProgress(); analyzed(r); } });
            }
        }, "song-analyzer").start();
    }

    private List<long[]> musicParts = new ArrayList<long[]>();
    private String songKey;

    private void analyzed(SongAnalyzer.Result r) {
        if (r.music.isEmpty()) {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(Lang.t("No music heard"))
                    .setMessage(Lang.t("I could only hear talking or noise. Hold the phone 30 cm to 1 m from the speaker or guitar, with the song at a normal volume, and try again."))
                    .setPositiveButton(Lang.t("OK"), null)
                    .show();
            return;
        }
        musicParts = r.music;
        songKey = r.key;
        final List<SongTranscriber.Change> changes = SongTranscriber.changes(r.frames, 600);
        if (LANGS[lang].isEmpty()) { openSheet(SongTranscriber.chordChart(changes)); return; }
        final String key = keyPrefs.getString("vision_key", "").trim();
        if (key.isEmpty() && !Cloud.ready(this)) {
            if (!Cloud.on()) { askKey(changes); return; }
            Cloud.ask(this, new Runnable() { @Override public void run() { writeLyrics(changes, ""); } },
                    new Runnable() { @Override public void run() { openSheet(SongTranscriber.chordChart(changes)); } });
            return;
        }
        writeLyrics(changes, key);
    }

    /** Sends the recording to Google in 30-second pieces and builds the sheet from the words. */
    private void writeLyrics(final List<SongTranscriber.Change> changes, final String key) {
        showProgress(Lang.t("Writing the words…"));
        final short[] audio = recorder.audio();
        final int total = recorder.samples();
        final String language = LANGS[lang];
        final SongParser.Measurer ms = editorMeasurer();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    List<SongTranscriber.Word> words = new ArrayList<SongTranscriber.Word>();
                    // only the parts with music go to Google (≤ 30 s each); talking before/after the song is never sent
                    List<int[]> pieces = new ArrayList<int[]>();
                    int chunk = SongRecorder.SR * 30;
                    for (long[] seg : musicParts) {
                        int a = (int) Math.min(total, seg[0] * SongRecorder.SR / 1000), b = (int) Math.min(total, seg[1] * SongRecorder.SR / 1000);
                        for (int from = a; from < b; from += chunk) {
                            int len = Math.min(chunk, b - from);
                            if (len >= SongRecorder.SR) pieces.add(new int[]{from, len});
                        }
                    }
                    int left = 0;
                    for (int[] p : pieces) left += (p[1] + SongRecorder.SR - 1) / SongRecorder.SR;
                    for (int i = 0; i < pieces.size(); i++) {
                        final int n = i + 1, of = pieces.size();
                        main.post(new Runnable() { @Override public void run() { if (progressText != null) progressText.setText(Lang.t("Writing the words…") + "  " + n + " / " + of); } });
                        int from = pieces.get(i)[0], len = pieces.get(i)[1];
                        words.addAll(SpeechToText.recognize(CaptureActivity.this, audio, from, len, SongRecorder.SR, language, key, from * 1000L / SongRecorder.SR, left));
                        left -= (len + SongRecorder.SR - 1) / SongRecorder.SR;
                    }
                    final String sheet = SongTranscriber.sheet(changes, words, ms);
                    final boolean noWords = words.isEmpty();
                    main.post(new Runnable() {
                        @Override public void run() {
                            hideProgress();
                            if (noWords) Toast.makeText(CaptureActivity.this, Lang.t("No words were recognised, so this is a chord chart."), Toast.LENGTH_LONG).show();
                            openSheet(sheet);
                        }
                    });
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            hideProgress();
                            lyricsError(e, changes);
                        }
                    });
                }
            }
        }).start();
    }

    private void lyricsError(Exception e, final List<SongTranscriber.Change> changes) {
        if (e instanceof Cloud.Refused || keyPrefs.getString("vision_key", "").trim().isEmpty()) {     // FretFinder's server, or no internet
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(Lang.t("Couldn't write the words"))
                    .setMessage(Lang.t(e instanceof Cloud.Refused ? e.getMessage() : "No internet connection. Writing the words needs internet."))
                    .setCancelable(false)
                    .setNegativeButton(Lang.t("Use my own key"), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { askKey(changes); }
                    })
                    .setPositiveButton(Lang.t("Use chords only"), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { openSheet(SongTranscriber.chordChart(changes)); }
                    })
                    .show();
            return;
        }
        String raw = String.valueOf(e.getMessage());
        String m = raw.toLowerCase();
        String fix;
        if (m.contains("has not been used") || m.contains("disabled") || m.contains("not enabled"))
            fix = "Turn on the “Cloud Speech-to-Text API” in the same Google Cloud project as your scan key (search for it and tap Enable). "
                    + "If you restricted the key to certain APIs, tick Cloud Speech-to-Text there too. Then wait a few minutes.";
        else if (m.contains("billing")) fix = "Billing must be linked to your Google Cloud project for speech-to-text.";
        else if (m.contains("blocked") || m.contains("api restriction") || m.contains("permission"))
            fix = "Your key isn't allowed to use speech-to-text. In Google Cloud, open the key → API restrictions → tick “Cloud Speech-to-Text API” → Save.";
        else if (e instanceof java.io.IOException) fix = "No internet connection. Writing the words needs internet.";
        else fix = "Something went wrong while writing the words.";
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(Lang.t("Couldn't write the words"))
                .setMessage(fix + "\n\n" + Lang.t("Google's message") + ":\n" + raw)
                .setNegativeButton(Lang.t("Open Google Cloud"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://console.cloud.google.com/apis/library/speech.googleapis.com"))); } catch (Exception ignored) {}
                    }
                })
                .setPositiveButton(Lang.t("Use chords only"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { openSheet(SongTranscriber.chordChart(changes)); }
                })
                .show();
    }

    private void askKey(final List<SongTranscriber.Change> changes) {
        final EditText f = new EditText(this);
        f.setSingleLine(true);
        f.setHint("AIza…");
        f.setTextColor(Ui.TEXT);
        f.setHintTextColor(Ui.TEXT_FAINT);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(px(22), px(8), px(22), 0);
        TextView info = Ui.label(this, "Writing the words uses Google Cloud Speech-to-Text. Paste the same Google Cloud key you use for scanning, "
                + "and turn on the “Cloud Speech-to-Text API” in that project.", 13, Ui.TEXT_SOFT, null);
        info.setLineSpacing(0, 1.15f);
        wrap.addView(info);
        wrap.addView(f);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(Lang.t("Google Cloud key"))
                .setView(wrap)
                .setNeutralButton(Lang.t("Use chords only"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { openSheet(SongTranscriber.chordChart(changes)); }
                })
                .setPositiveButton(Lang.t("Save key"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String k = f.getText().toString().trim();
                        if (k.isEmpty()) { openSheet(SongTranscriber.chordChart(changes)); return; }
                        keyPrefs.edit().putString("vision_key", k).apply();
                        writeLyrics(changes, k);
                    }
                })
                .show();
    }

    /** Opens the editor with the sheet, ready to check and save to the library. */
    private void openSheet(String body) {
        if (songKey != null && !body.startsWith("Key:")) {
            String[] k = songKey.split(" ");
            body = "Key: " + k[0] + (k.length > 1 && k[1].equals("minor") ? "m" : "") + "\n\n" + body;
        }
        Intent i = new Intent(this, SongEditActivity.class);
        i.putExtra(SongEditActivity.EXTRA_BODY, body);
        i.putExtra(SongEditActivity.EXTRA_TITLE, Lang.t("New song") + " · " + new SimpleDateFormat("d MMM HH:mm", Locale.US).format(new Date()));
        startActivity(i);
    }

    private SongParser.Measurer editorMeasurer() {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.MONOSPACE);
        p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, SongEditActivity.EDITOR_SP, getResources().getDisplayMetrics()));
        return new SongParser.Measurer() { @Override public float width(String s) { return p.measureText(s); } };
    }

    private void showProgress(String msg) {
        progress = new Dialog(this);
        progress.requestWindowFeature(Window.FEATURE_NO_TITLE);
        progress.setCancelable(false);
        LinearLayout box = row();
        box.setPadding(px(22), px(18), px(26), px(18));
        box.setBackground(Ui.hero(this, 22));
        ProgressBar bar = new ProgressBar(this);
        bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.TEAL[0]));
        box.addView(bar, new LinearLayout.LayoutParams(px(36), px(36)));
        progressText = Ui.label(this, msg, 15, Ui.HERO_INK, Ui.BODY_BOLD);
        progressText.setPadding(px(16), 0, 0, 0);
        box.addView(progressText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        progress.setContentView(box);
        if (progress.getWindow() != null) progress.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        progress.show();
        if (progress.getWindow() != null) {
            int w = Math.min(getResources().getDisplayMetrics().widthPixels - px(48), px(380));
            progress.getWindow().setLayout(w, android.view.WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    private void hideProgress() {
        if (progress != null && progress.isShowing()) progress.dismiss();
        progress = null;
        progressText = null;
    }

    private static String fmt(long ms) { long s = ms / 1000; return (s / 60) + ":" + String.format(Locale.US, "%02d", s % 60); }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private int px(float dp) { return Ui.px(this, dp); }
}
