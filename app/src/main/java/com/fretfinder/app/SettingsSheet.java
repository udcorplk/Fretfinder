package com.fretfinder.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.widget.LinearLayout;
import android.widget.TextView;

/** One tidy Settings panel (slides up from the bottom): note names, language, pedal and buttons, about. */
public final class SettingsSheet {
    private SettingsSheet() {}

    public static boolean flats(Context c) { return c.getSharedPreferences("app", Context.MODE_PRIVATE).getBoolean("flats", false); }
    public static void setFlats(Context c, boolean v) { c.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putBoolean("flats", v).apply(); }

    /** Show song words in Sinhala letters (converted from Singlish when displayed; the saved song is unchanged). */
    /** Words the person corrected after converting to Sinhala letters: Singlish → their spelling. */
    public static java.util.Map<String, String> learnedWords(Context c) {
        java.util.Map<String, String> m = new java.util.HashMap<String, String>();
        try {
            org.json.JSONObject o = new org.json.JSONObject(c.getSharedPreferences("app", Context.MODE_PRIVATE).getString("sinhala_fixes", "{}"));
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) { String k = it.next(); m.put(k, o.getString(k)); }
        } catch (Exception ignored) {}
        return m;
    }

    public static void learnWords(Context c, java.util.List<String[]> fixes) {
        java.util.Map<String, String> m = learnedWords(c);
        for (String[] f : fixes) m.put(f[0], f[1]);
        c.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("sinhala_fixes", new org.json.JSONObject(m).toString()).apply();
        SinhalaScript.setLearned(m);
    }

    public static boolean sinhalaWords(Context c) { return c.getSharedPreferences("app", Context.MODE_PRIVATE).getBoolean("lyrics_si", false); }
    public static void setSinhalaWords(Context c, boolean v) { c.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putBoolean("lyrics_si", v).apply(); }

    public static void show(final Activity a, final Runnable onChange) {
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);

        body.addView(Kit.heading(a, Lang.sinhala() ? "දර්ශනය" : "DISPLAY"));
        body.addView(Kit.row(a, Lang.t("Note names"), Lang.t("How sharp and flat notes are written"),
                Kit.segmented(a, new String[]{"♯ C#", "♭ Db"}, flats(a) ? 1 : 0, Ui.INDIGO, new Kit.Choice() {
                    @Override public void chosen(int i) { setFlats(a, i == 1); if (onChange != null) onChange.run(); }
                })));
        body.addView(Kit.divider(a));
        body.addView(Kit.row(a, Lang.t("Song words"), Lang.t("Show Singlish lyrics in Sinhala letters"),
                Kit.segmented(a, new String[]{Lang.t("As written"), "සිංහල"}, sinhalaWords(a) ? 1 : 0, Ui.TEAL, new Kit.Choice() {
                    @Override public void chosen(int i) { setSinhalaWords(a, i == 1); if (onChange != null) onChange.run(); }
                })));
        body.addView(Kit.divider(a));
        body.addView(Kit.row(a, Lang.t("Language"), Lang.t("Buttons and labels"),
                Kit.segmented(a, new String[]{"English", "සිංහල"}, Lang.sinhala() ? 1 : 0, Ui.ROSE, new Kit.Choice() {
                    @Override public void chosen(int i) {
                        boolean si = i == 1;
                        if (si != Lang.sinhala()) { Lang.setSinhala(a, si); a.recreate(); }
                    }
                })));

        body.addView(Kit.heading(a, Lang.sinhala() ? "පැඩලය සහ බොත්තම්" : "PEDAL AND BUTTONS"));
        body.addView(Kit.row(a, Lang.t("Forward pedal moves"), Lang.t("Bluetooth page-turner pedals work automatically once paired"),
                Kit.segmented(a, new String[]{Lang.t("Screen"), Lang.t("Section")}, SongSettings.pedalBySection(a) ? 1 : 0, Ui.TEAL, new Kit.Choice() {
                    @Override public void chosen(int i) { SongSettings.setPedal(a, i == 1, SongSettings.volumeKeysTurnPages(a)); }
                })));
        body.addView(Kit.divider(a));
        body.addView(Kit.row(a, Lang.t("Volume buttons turn pages"), Lang.t("Only on the song screen"),
                Kit.toggle(a, SongSettings.volumeKeysTurnPages(a), new Kit.Choice() {
                    @Override public void chosen(int v) { SongSettings.setPedal(a, SongSettings.pedalBySection(a), v == 1); }
                })));

        body.addView(Kit.heading(a, Lang.sinhala() ? "පිළිබඳ" : "ABOUT"));
        String version = "";
        try { version = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) {}
        TextView about = Ui.label(a, Ui.BRAND + "  ·  " + version + "\n" + Lang.t("Fretboard, tuner, chords, songs and practice"), 13, Ui.TEXT_DIM, null);
        about.setLineSpacing(0, 1.2f);
        about.setPadding(0, Kit.px(a, 6), 0, 0);
        body.addView(about);
        LinearLayout report = Kit.actionRow(a, IconView.Icon.EDIT, Lang.t("Report a problem"), Ui.AMBER);
        report.setOnClickListener(new android.view.View.OnClickListener() {
            @Override public void onClick(android.view.View v) { CrashLog.send(a); }
        });
        body.addView(report);

        Dialog d = Kit.sheet(a, Lang.t("Settings"), body);
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface di) { if (onChange != null) onChange.run(); }
        });
    }
}
