package com.fretfinder.app;

import android.app.Activity;
import android.content.DialogInterface;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.URLEncoder;
import java.util.List;

/** Type a song name → your saved songs, built-in songs, and one-tap web searches for tabs. */
public class SongsActivity extends Activity {

    private SongLibrary lib;
    private EditText search;
    private LinearLayout results, onlineCard;
    private TextView onlineTitle;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.themeWindow(this);
        lib = new SongLibrary(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.background());
        int pad = px(16);
        root.setPadding(pad, px(12), pad, 0);

        // header
        LinearLayout header = row();
        LinearLayout back = Kit.iconButton(this, IconView.Icon.BACK, 40, null);
        ((LinearLayout.LayoutParams) back.getLayoutParams()).setMargins(0, 0, px(12), 0);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        header.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.overline(this));
        titles.addView(Ui.label(this, "Songs", 28, Ui.TEXT, Ui.DISPLAY));
        header.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView add = Ui.primary(this, "+  Add song");
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(SongsActivity.this, SongEditActivity.class);
                i.putExtra(SongEditActivity.EXTRA_TITLE, search.getText().toString().trim());
                startActivity(i);
            }
        });
        header.addView(add);
        root.addView(header);

        // search box
        search = new EditText(this);
        search.setHint("Type a song name  ·  ගීතයේ නම");
        search.setHintTextColor(Ui.TEXT_FAINT);
        search.setTextColor(Ui.TEXT);
        search.setTextSize(17);
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setBackground(Ui.rounded(this, Ui.CARD, 16, Ui.BORDER));
        search.setTypeface(Ui.BODY);
        search.setPadding(px(18), 0, px(18), 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(54));
        slp.setMargins(0, px(12), 0, px(10));
        root.addView(search, slp);

        // quick actions as four equal tiles
        LinearLayout quick = row();
        quick.setPadding(0, 0, 0, px(6));
        quick.addView(tile(IconView.Icon.UPLOAD, "Upload", Ui.INDIGO, new View.OnClickListener() { @Override public void onClick(View v) { openEditor("upload"); } }));
        quick.addView(tile(IconView.Icon.CAMERA, "Scan", Ui.TEAL, new View.OnClickListener() { @Override public void onClick(View v) { openEditor("camera"); } }));
        quick.addView(tile(IconView.Icon.LIST, "Setlists", Ui.ROSE, new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(SongsActivity.this, SetlistsActivity.class)); } }));
        quick.addView(tile(IconView.Icon.SAVE, "Backup", Ui.AMBER, new View.OnClickListener() { @Override public void onClick(View v) { backupMenu(); } }));
        root.addView(quick);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, 0, 0, px(24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // online lookup card
        onlineCard = new LinearLayout(this);
        onlineCard.setOrientation(LinearLayout.VERTICAL);
        onlineCard.setBackground(Ui.hero(this, 20));
        onlineCard.setPadding(px(16), px(14), px(16), px(14));
        onlineTitle = Ui.label(this, "", 17, Ui.HERO_INK, Ui.DISPLAY_BOLD);
        onlineCard.addView(onlineTitle);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout links = row();
        links.setPadding(0, px(10), 0, px(10));
        links.addView(link("Chords and tabs", " guitar chords tabs", null));
        links.addView(link("Ultimate Guitar", null, "https://www.ultimate-guitar.com/search.php?search_type=title&value="));
        links.addView(link("YouTube lesson", null, "https://www.youtube.com/results?search_query="));
        ((LinearLayout.LayoutParams) links.getChildAt(0).getLayoutParams()).setMargins(0, 0, 0, 0);
        hs.addView(links);
        onlineCard.addView(hs);
        TextView tip = Ui.label(this,
                "Found the chords? Copy them, come back and tap + Add song, or select the text in your browser and Share it to Fret Finder. "
                        + "For Sinhala songs, also try the English spelling of the title.", 13, Ui.HERO_MUTED, null);
        tip.setLineSpacing(0, 1.2f);
        onlineCard.addView(tip);
        content.addView(onlineCard);

        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        content.addView(results);

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) { refresh(); }
        });

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        String q = search.getText().toString().trim();
        onlineCard.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
        onlineTitle.setText("Find “" + q + "” online");

        results.removeAllViews();
        List<SongLibrary.Song> found = lib.search(q);
        results.addView(section(q.isEmpty() ? "Your songs and free songs" : found.isEmpty() ? "No saved songs match" : "In your library"));
        if (found.isEmpty()) {
            TextView t = Ui.label(this, "Use the buttons above to find tabs online, then add the song here. It's saved on your phone for next time.",
                    14, Ui.TEXT_DIM, null);
            t.setLineSpacing(0, 1.2f);
            results.addView(t);
        }
        for (final SongLibrary.Song s : found) results.addView(card(s));
    }

    private View card(final SongLibrary.Song s) {
        LinearLayout c = row();
        c.setBackground(Ui.rounded(this, Ui.CARD, 16, Ui.BORDER));
        c.setPadding(px(16), px(12), px(14), px(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, px(8));
        c.setLayoutParams(lp);

        TextView icon = Ui.label(this, s.title.isEmpty() ? "♪" : s.title.substring(0, 1).toUpperCase(), 18, 0xFFFFFFFF, Ui.BODY_BOLD);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(Ui.gradient(this, s.builtin ? Ui.INDIGO : Ui.AMBER, 12));
        icon.setTextColor(Ui.ON_ACCENT);
        icon.setTypeface(Ui.DISPLAY);
        c.addView(icon, new LinearLayout.LayoutParams(px(42), px(42)));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(px(14), 0, px(8), 0);
        TextView title = Ui.label(this, s.title, 16, Ui.TEXT, Ui.BODY_BOLD);
        title.setSingleLine(true);
        txt.addView(title);
        if (!s.artist.isEmpty()) {
            TextView a = Ui.label(this, s.artist, 13, Ui.TEXT_DIM, null);
            a.setSingleLine(true);
            txt.addView(a);
        }
        c.addView(txt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = Ui.label(this, s.builtin ? "Free" : "Saved", 11, s.builtin ? Ui.INDIGO[0] : Ui.AMBER[0], Ui.BODY_BOLD);
        badge.setPadding(px(9), px(3), px(9), px(3));
        badge.setBackground(Ui.rounded(this, s.builtin ? 0x2E8E97F2 : 0x2EE8A84C, 10, 0));
        c.addView(badge);

        Ui.pressEffect(c);
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(SongsActivity.this, SongViewActivity.class);
                i.putExtra(SongViewActivity.EXTRA_ID, s.id);
                startActivity(i);
            }
        });
        return c;
    }

    // ── Backup and restore ───────────────────────────────────────────────

    private static final int REQ_EXPORT = 31, REQ_IMPORT = 32;

    private static final int REQ_AUTO = 33;

    private void backupMenu() {
        int n = lib.saved().size(), sets = lib.setlists().size();
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        TextView intro = Ui.label(this, n + " " + Lang.t(n == 1 ? "song" : "songs") + ", " + sets + " " + Lang.t(sets == 1 ? "setlist" : "setlists")
                + Lang.t(", with each song's key, capo and speed, and your Sinhala word fixes."), 13, Ui.TEXT_DIM, null);
        intro.setPadding(px(4), px(6), px(4), px(10));
        body.addView(intro);

        // automatic backup: one switch
        final boolean on = AutoBackup.isOn(this);
        LinearLayout auto = Kit.row(this, Lang.t("Automatic backup"),
                on ? AutoBackup.status(this) : Lang.t("Keeps a backup file up to date by itself. Put it in Google Drive to be safe if you lose your phone."),
                Kit.toggle(this, on, new Kit.Choice() {
                    @Override public void chosen(int v) {
                        holder[0].dismiss();
                        if (v == 1) {
                            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                            i.addCategory(Intent.CATEGORY_OPENABLE);
                            i.setType("application/json");
                            i.putExtra(Intent.EXTRA_TITLE, "FretFinder automatic backup.json");
                            try { startActivityForResult(i, REQ_AUTO); }
                            catch (Exception e) { Toast.makeText(SongsActivity.this, "No file picker found", Toast.LENGTH_SHORT).show(); }
                        } else {
                            AutoBackup.turnOff(SongsActivity.this);
                            Toast.makeText(SongsActivity.this, Lang.t("Automatic backup is off"), Toast.LENGTH_SHORT).show();
                        }
                    }
                }));
        body.addView(auto);
        body.addView(Kit.divider(this));
        LinearLayout now = Kit.actionRow(this, IconView.Icon.SAVE, Lang.t("Back up now to a new file"), Ui.AMBER);
        now.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                holder[0].dismiss();
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                i.putExtra(Intent.EXTRA_TITLE, Backup.fileName());
                try { startActivityForResult(i, REQ_EXPORT); }
                catch (Exception e) { Toast.makeText(SongsActivity.this, "No file picker found", Toast.LENGTH_SHORT).show(); }
            }
        });
        body.addView(now);
        LinearLayout restore = Kit.actionRow(this, IconView.Icon.UPLOAD, Lang.t("Restore from a backup file"), Ui.TEAL);
        restore.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                holder[0].dismiss();
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
                try { startActivityForResult(i, REQ_IMPORT); }
                catch (Exception e) { Toast.makeText(SongsActivity.this, "No file picker found", Toast.LENGTH_SHORT).show(); }
            }
        });
        body.addView(restore);
        TextView note = Ui.label(this, Lang.t("Android also backs up FretFinder to your Google account, if backup is on in your phone's settings."), 12, Ui.TEXT_FAINT, null);
        note.setPadding(px(4), px(10), px(4), 0);
        body.addView(note);
        holder[0] = Kit.sheet(this, Lang.t("Back up and restore"), body);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_AUTO) {
            AutoBackup.setTarget(this, uri);
            Toast.makeText(this, Lang.t("Automatic backup is on"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (req == REQ_EXPORT) exportTo(uri);
        else if (req == REQ_IMPORT) importFrom(uri);
    }

    private void exportTo(Uri uri) {
        try {
            byte[] bytes = Backup.toJson(this).getBytes("UTF-8");
            java.io.OutputStream os;
            try { os = getContentResolver().openOutputStream(uri, "wt"); }
            catch (Exception e) { os = getContentResolver().openOutputStream(uri, "w"); }
            os.write(bytes);
            os.close();
            BackupReminder.backedUp(this);
            Toast.makeText(this, "Backup saved: " + lib.saved().size() + " songs, " + lib.setlists().size() + " setlists", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't save the backup: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void importFrom(Uri uri) {
        final BackupMerge.Data d;
        try {
            d = Backup.parse(Importer.readText(this, uri));
        } catch (Exception e) {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Can't restore this file")
                    .setMessage("Choose a FretFinder backup file (it ends in .json).\n\n" + e.getMessage())
                    .setPositiveButton("OK", null).show();
            return;
        }
        BackupMerge.Plan p = BackupMerge.plan(lib.saved(), lib.setlists(), d);
        String when = Backup.prettyDate(d.exported);
        StringBuilder msg = new StringBuilder();
        msg.append("Backup").append(when.isEmpty() ? "" : " from " + when).append(": ")
                .append(p.totalSongs()).append(" songs, ").append(d.setlists.size()).append(" setlists.\n\n");
        msg.append("• ").append(p.newSongs).append(" new song").append(p.newSongs == 1 ? "" : "s").append("\n");
        msg.append("• ").append(p.sameSongs).append(" already on this phone\n");
        if (p.changedSongs > 0) msg.append("• ").append(p.changedSongs).append(" on this phone but different\n");
        msg.append("• ").append(p.newSets).append(" new setlist").append(p.newSets == 1 ? "" : "s");
        if (p.changedSets > 0) msg.append(", ").append(p.changedSets).append(" changed");
        msg.append("\n\n“Add new only” keeps everything already here as it is. “Add and update” also replaces changed songs and setlists with the backup's version.");
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Restore songs")
                .setMessage(msg.toString())
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Add and update", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface di, int w) { restore(d, true); }
                })
                .setPositiveButton("Add new only", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface di, int w) { restore(d, false); }
                })
                .show();
    }

    private void restore(BackupMerge.Data d, boolean update) {
        boolean wasEmpty = lib.saved().isEmpty() && lib.setlists().isEmpty();
        BackupMerge.Result r = Backup.apply(this, d, update);
        if (wasEmpty) BackupReminder.backedUp(this);           // everything here now is already in that file
        String m = "Restored: " + r.addedSongs + " new song" + (r.addedSongs == 1 ? "" : "s")
                + (r.updatedSongs > 0 ? ", " + r.updatedSongs + " updated" : "")
                + ", " + r.addedSets + " new setlist" + (r.addedSets == 1 ? "" : "s")
                + (r.updatedSets > 0 ? ", " + r.updatedSets + " updated" : "");
        Toast.makeText(this, m, Toast.LENGTH_LONG).show();
        refresh();
    }

    /** Square-ish action tile: tinted icon above a short label. */
    private View tile(IconView.Icon icon, String label, int[] accent, View.OnClickListener l) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, px(10), 0, px(8));
        t.setBackground(Ui.rounded(this, Ui.CARD, 16, Ui.BORDER));
        LinearLayout ic = new LinearLayout(this);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(Ui.rounded(this, (accent[0] & 0x00FFFFFF) | 0x26000000, 12, 0));
        ic.addView(new IconView(this, icon, accent[0], 20));
        t.addView(ic, new LinearLayout.LayoutParams(px(38), px(34)));
        TextView tx = Ui.label(this, label, 12, Ui.TEXT_SOFT, Ui.BODY_BOLD);
        tx.setPadding(0, px(6), 0, 0);
        tx.setSingleLine(true);
        t.addView(tx);
        Ui.pressEffect(t);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(px(3), 0, px(3), 0);
        t.setLayoutParams(lp);
        return t;
    }

    private void openEditor(String start) {
        Intent i = new Intent(this, SongEditActivity.class);
        i.putExtra(SongEditActivity.EXTRA_START, start);
        String q = search.getText().toString().trim();
        if (!q.isEmpty()) i.putExtra(SongEditActivity.EXTRA_TITLE, q);
        startActivity(i);
    }

    private TextView section(String s) {
        TextView t = Ui.label(this, s, 13, Ui.TEXT_DIM, Ui.BODY_BOLD);
        t.setPadding(px(4), px(16), 0, px(8));
        return t;
    }

    /** Either a Google search with a suffix, or a site URL prefix. */
    private TextView link(String label, final String googleSuffix, final String urlPrefix) {
        TextView b = Ui.pill(this, label + "  ↗");
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String q = search.getText().toString().trim();
                if (q.isEmpty()) return;
                try {
                    String url = urlPrefix != null
                            ? urlPrefix + URLEncoder.encode(urlPrefix.contains("youtube") ? q + " guitar lesson" : q, "UTF-8")
                            : "https://www.google.com/search?q=" + URLEncoder.encode(q + googleSuffix, "UTF-8");
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(SongsActivity.this, "No web browser found", Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) {}
            }
        });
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
