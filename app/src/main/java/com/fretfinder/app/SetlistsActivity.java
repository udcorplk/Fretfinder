package com.fretfinder.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Setlists: the list of sets (no extra), or one set (EXTRA_ID) with its songs in order,
 * reorder / remove / add songs, and "Play set" into stage mode.
 */
public class SetlistsActivity extends Activity {
    public static final String EXTRA_ID = "id";

    private SongLibrary lib;
    private String setId;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.themeWindow(this);
        lib = new SongLibrary(this);
        setId = getIntent().getStringExtra(EXTRA_ID);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (setId == null) buildList();
        else {
            SongLibrary.Setlist s = lib.findSetlist(setId);
            if (s == null) { finish(); return; }
            buildDetail(s);
        }
    }

    // ── All setlists ─────────────────────────────────────────────────────

    private void buildList() {
        LinearLayout root = screen();
        LinearLayout header = header("Setlists");
        TextView add = Ui.primary(this, "+ New setlist");
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                askName("New setlist", "", new NameCallback() {
                    @Override public void done(String name) {
                        SongLibrary.Setlist s = lib.newSetlist(name);
                        open(s.id);
                    }
                });
            }
        });
        header.addView(add);
        root.addView(header);

        LinearLayout list = content(root);
        List<SongLibrary.Setlist> sets = lib.setlists();
        if (sets.isEmpty()) {
            TextView t = Ui.label(this, "Make a setlist for a performance or practice: pick songs, put them in order, then tap Play set "
                    + "to go through them in stage mode. Each song keeps its own key, capo and scroll speed.", 15, Ui.TEXT_DIM, null);
            t.setLineSpacing(0, 1.25f);
            t.setPadding(px(4), px(18), px(4), 0);
            list.addView(t);
        }
        for (final SongLibrary.Setlist s : sets) {
            LinearLayout c = card();
            TextView icon = Ui.label(this, String.valueOf(s.songIds.size()), 18, Ui.ON_ACCENT, Ui.DISPLAY);
            icon.setGravity(Gravity.CENTER);
            icon.setBackground(Ui.gradient(this, Ui.ROSE, 12));
            c.addView(icon, new LinearLayout.LayoutParams(px(42), px(42)));
            LinearLayout txt = textCol();
            txt.addView(oneLine(Ui.label(this, s.name, 16, Ui.TEXT, Ui.BODY_BOLD)));
            txt.addView(oneLine(Ui.label(this, preview(s), 13, Ui.TEXT_DIM, null)));
            c.addView(txt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            c.addView(Ui.label(this, "›", 22, Ui.TEXT_DIM, Ui.BODY_BOLD));
            c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { open(s.id); } });
            c.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) { setMenu(s); return true; }
            });
            list.addView(c);
        }
    }

    private String preview(SongLibrary.Setlist s) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (String id : s.songIds) {
            SongLibrary.Song song = lib.find(id);
            if (song == null) continue;
            if (n++ > 0) sb.append(", ");
            sb.append(song.title);
            if (n == 3) break;
        }
        return sb.length() == 0 ? "No songs yet" : sb.toString();
    }

    private void open(String id) {
        Intent i = new Intent(this, SetlistsActivity.class);
        i.putExtra(EXTRA_ID, id);
        startActivity(i);
    }

    // ── One setlist ──────────────────────────────────────────────────────

    private void buildDetail(final SongLibrary.Setlist s) {
        final List<String> ids = new ArrayList<String>();
        for (String id : s.songIds) if (lib.find(id) != null) ids.add(id);

        LinearLayout root = screen();
        LinearLayout header = header(s.name);
        TextView play = Ui.pill(this, "▶  Play set");
        play.setBackground(Ui.gradient(this, Ui.TEAL, 21));
        play.setTextColor(Ui.ON_ACCENT);
        play.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { playFrom(s, 0); } });
        header.addView(play);
        root.addView(header);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(0, px(12), 0, px(4));
        TextView add = Ui.primary(this, "+ Add songs");
        ((LinearLayout.LayoutParams) add.getLayoutParams()).setMargins(0, 0, 0, 0);
        add.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pickSongs(s); } });
        actions.addView(add);
        TextView more = Ui.pill(this, "Rename or delete");
        more.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { setMenu(s); } });
        actions.addView(more);
        root.addView(actions);

        LinearLayout list = content(root);
        if (ids.isEmpty()) {
            TextView t = Ui.label(this, "Tap + Add songs to choose songs for this set. You can also add a song from its own screen with + Setlist.",
                    15, Ui.TEXT_DIM, null);
            t.setLineSpacing(0, 1.25f);
            t.setPadding(px(4), px(18), px(4), 0);
            list.addView(t);
        }
        for (int i = 0; i < ids.size(); i++) {
            final int pos = i;
            SongLibrary.Song song = lib.find(ids.get(i));
            LinearLayout c = card();
            c.setPadding(px(12), px(10), px(8), px(10));
            TextView num = Ui.label(this, String.valueOf(i + 1), 15, Ui.INDIGO[0], Ui.DISPLAY);
            num.setGravity(Gravity.CENTER);
            num.setBackground(Ui.rounded(this, 0x268E97F2, 17, 0));
            c.addView(num, new LinearLayout.LayoutParams(px(34), px(34)));
            LinearLayout txt = textCol();
            txt.addView(oneLine(Ui.label(this, song.title, 16, Ui.TEXT, Ui.BODY_BOLD)));
            String info = settingsSummary(song.id);
            String sub = song.artist + (info.isEmpty() ? "" : (song.artist.isEmpty() ? "" : "  ·  ") + info);
            if (!sub.isEmpty()) txt.addView(oneLine(Ui.label(this, sub, 12, info.isEmpty() ? Ui.TEXT_DIM : Ui.AMBER[0], null)));
            c.addView(txt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            c.addView(small("↑", i > 0, new View.OnClickListener() { @Override public void onClick(View v) { move(s, ids, pos, -1); } }));
            c.addView(small("↓", i < ids.size() - 1, new View.OnClickListener() { @Override public void onClick(View v) { move(s, ids, pos, 1); } }));
            c.addView(small("✕", true, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ids.remove(pos);
                    save(s, ids);
                }
            }));
            c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { playFrom(s, pos); } });
            list.addView(c);
        }
        if (!ids.isEmpty()) {
            TextView tip = Ui.label(this, "Tap a song to start the set from there. In stage mode, swipe sideways or use a pedal to change songs.",
                    12, Ui.TEXT_FAINT, null);
            tip.setPadding(px(4), px(10), px(4), 0);
            list.addView(tip);
        }
    }

    private String settingsSummary(String id) {
        int sm = SongSettings.semis(this, id), cp = SongSettings.capo(this, id);
        StringBuilder sb = new StringBuilder();
        if (cp > 0) sb.append("Capo ").append(cp);
        if (sm % 12 != 0) sb.append(sb.length() > 0 ? "  ·  " : "").append("Key ").append(sm > 0 ? "+" : "").append(sm);
        return sb.toString();
    }

    private void move(SongLibrary.Setlist s, List<String> ids, int pos, int dir) {
        int to = pos + dir;
        if (to < 0 || to >= ids.size()) return;
        String t = ids.get(pos);
        ids.set(pos, ids.get(to));
        ids.set(to, t);
        save(s, ids);
    }

    private void save(SongLibrary.Setlist s, List<String> ids) {
        s.songIds.clear();
        s.songIds.addAll(ids);
        lib.saveSetlist(s);
        AutoBackup.run(this, true);
        buildDetail(s);
    }

    private void playFrom(SongLibrary.Setlist s, int pos) {
        boolean any = false;
        for (String id : s.songIds) if (lib.find(id) != null) any = true;
        if (!any) { pickSongs(s); return; }
        Intent i = new Intent(this, SongViewActivity.class);
        i.putExtra(SongViewActivity.EXTRA_SET, s.id);
        i.putExtra(SongViewActivity.EXTRA_POS, pos);
        i.putExtra(SongViewActivity.EXTRA_STAGE, true);
        startActivity(i);
    }

    /** Pick the songs that should be in the set; new ones go to the end, unpicked ones are removed. */
    private void pickSongs(final SongLibrary.Setlist s) {
        final List<SongLibrary.Song> all = lib.all();
        SongPicker.show(this, Lang.t("Songs in") + " " + s.name, all, new java.util.LinkedHashSet<String>(s.songIds), new SongPicker.Done() {
            @Override public void picked(java.util.Set<String> chosen) {
                List<String> ids = new ArrayList<String>();
                for (String id : s.songIds) if (chosen.contains(id)) ids.add(id);      // keep the set's order
                for (SongLibrary.Song song : all) if (chosen.contains(song.id) && !ids.contains(song.id)) ids.add(song.id);
                save(s, ids);
            }
        });
    }

    private void setMenu(final SongLibrary.Setlist s) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, px(8), 0, 0);
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        LinearLayout rename = Kit.actionRow(this, IconView.Icon.EDIT, Lang.t("Rename"), Ui.INDIGO);
        rename.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                holder[0].dismiss();
                askName("Rename setlist", s.name, new NameCallback() {
                    @Override public void done(String name) {
                        s.name = name;
                        lib.saveSetlist(s);
                        onResume();
                    }
                });
            }
        });
        body.addView(rename);
        LinearLayout songs = Kit.actionRow(this, IconView.Icon.LIST, Lang.t("Choose songs"), Ui.TEAL);
        songs.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { holder[0].dismiss(); pickSongs(s); } });
        body.addView(songs);
        LinearLayout share = Kit.actionRow(this, IconView.Icon.UPLOAD, Lang.t("Share setlist"), Ui.BLUE);
        share.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                holder[0].dismiss();
                List<SongLibrary.Song> songs = new ArrayList<SongLibrary.Song>();
                for (String id : s.songIds) { SongLibrary.Song x = lib.find(id); if (x != null) songs.add(x); }
                if (songs.isEmpty()) { Toast.makeText(SetlistsActivity.this, Lang.t("Add some songs to the setlist first"), Toast.LENGTH_SHORT).show(); return; }
                SongShare.send(SetlistsActivity.this, s.name, songs, s);
            }
        });
        body.addView(share);
        LinearLayout del = Kit.actionRow(this, IconView.Icon.TRASH, Lang.t("Delete setlist"), Ui.ROSE);
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                holder[0].dismiss();
                new AlertDialog.Builder(SetlistsActivity.this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle("Delete “" + s.name + "”?")
                        .setMessage("The songs stay in your library; only this setlist is removed.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d2, int w) {
                                lib.deleteSetlist(s.id);
                                if (setId != null) finish(); else onResume();
                            }
                        })
                        .show();
            }
        });
        body.addView(del);
        holder[0] = Kit.sheet(this, s.name, body);
    }

    interface NameCallback { void done(String name); }

    private void askName(String title, String current, final NameCallback cb) {
        final EditText name = new EditText(this);
        name.setHint("e.g. Sunday service, Wedding gig");
        name.setSingleLine(true);
        name.setText(current);
        name.setSelection(current.length());
        name.setTextColor(Ui.TEXT);
        name.setHintTextColor(Ui.TEXT_FAINT);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(px(22), px(8), px(22), 0);
        wrap.addView(name, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title)
                .setView(wrap)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String n = name.getText().toString().trim();
                        cb.done(n.isEmpty() ? "My setlist" : n);
                    }
                })
                .show();
    }

    // ── layout helpers ───────────────────────────────────────────────────

    private LinearLayout screen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.background());
        root.setPadding(px(16), px(12), px(16), 0);
        setContentView(root);
        return root;
    }

    private LinearLayout header(String title) {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout back = Kit.iconButton(this, IconView.Icon.BACK, 40, null);
        ((LinearLayout.LayoutParams) back.getLayoutParams()).setMargins(0, 0, px(12), 0);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        h.addView(back);
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(Ui.overline(this));
        TextView tt = Ui.label(this, title, 26, Ui.TEXT, Ui.DISPLAY);
        tt.setSingleLine(true);
        t.addView(tt);
        h.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return h;
    }

    private LinearLayout content(LinearLayout root) {
        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, px(10), 0, px(24));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        return list;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Ui.rounded(this, Ui.CARD, 16, Ui.BORDER));
        c.setPadding(px(14), px(12), px(14), px(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, px(8));
        c.setLayoutParams(lp);
        Ui.pressEffect(c);
        return c;
    }

    private LinearLayout textCol() {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(px(12), 0, px(6), 0);
        return t;
    }

    private TextView oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    private TextView small(String label, boolean enabled, View.OnClickListener l) {
        TextView b = Ui.label(this, label, 15, enabled ? Ui.TEXT_SOFT : 0xFF2E3344, Ui.BODY_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.rounded(this, Ui.PILL, 17, Ui.BORDER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(36), px(36));
        lp.setMargins(px(4), 0, 0, 0);
        b.setLayoutParams(lp);
        if (enabled) { b.setOnClickListener(l); Ui.pressEffect(b); }
        return b;
    }

    private int px(float dp) { return Ui.px(this, dp); }
}
