package com.fretfinder.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Home ("Studio" design): brand header with search and settings; a hero card that continues your last song
 * (its first chord on a mini fretboard, its chords, how far you got); bento tiles with live numbers;
 * recent songs; and a bottom navigation bar.
 */
public class MainActivity extends Activity {

    // Colours taken from the app icon
    private static final int BRAND_UD = 0xFFEFEFF2, BRAND_FRET = 0xFFEBF7FA;
    private static final int BRAND_FINDER_START = 0xFF19CBFF, BRAND_FINDER_END = 0xFF0A9AF2;
    private static final int TILE = 0xFF151927, TILE_LINE = 0xFF232838;

    private SongLibrary lib;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.themeWindow(this);
        if (state == null && WelcomeActivity.needed(this)) {
            if (new SongLibrary(this).saved().isEmpty()) startActivity(new Intent(this, WelcomeActivity.class));
            else getSharedPreferences("app", MODE_PRIVATE).edit().putBoolean("welcomed", true).apply();   // existing users skip it
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
        AutoBackup.run(this, false);
    }

    private void build() {
        lib = new SongLibrary(this);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackground(Ui.background());

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(px(18), px(16), px(18), px(20));
        sv.addView(root);
        screen.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        screen.addView(navBar());

        root.addView(header());
        // each part on its own: if one can't be shown (say, a damaged song), Home still opens
        for (int part = 0; part < 5; part++) {
            try {
                View v = part == 0 ? crashCard() : part == 1 ? hero() : part == 2 ? backupCard() : part == 3 ? bento() : recent();
                if (v != null) root.addView(v, margins(0, part == 1 ? 16 : part == 4 ? 0 : 12, 0, 0));
            } catch (RuntimeException e) { CrashLog.handled(this, "Home part " + part, e); }
        }

        setContentView(screen);
    }

    // ── header: UDCORP · greeting, the FretFinder wordmark, search + settings ──

    private View header() {
        LinearLayout h = row();
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView over = Ui.label(this, "UDCORP  ·  " + greeting().toUpperCase(), 11, BRAND_UD, Ui.BODY_BOLD);
        over.setLetterSpacing(0.14f);
        over.setAlpha(0.75f);
        titles.addView(over);
        LinearLayout name = row();
        TextView fret = brandWord("Fret");
        fret.setTextColor(BRAND_FRET);
        name.addView(fret);
        TextView finder = brandWord("Finder");
        float w = finder.getPaint().measureText("Finder");
        finder.getPaint().setShader(new android.graphics.LinearGradient(0, 0, w, 0,
                new int[]{BRAND_FINDER_START, BRAND_FINDER_END}, null, android.graphics.Shader.TileMode.CLAMP));
        name.addView(finder);
        titles.addView(name);
        h.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout search = roundIcon(IconView.Icon.SEARCH);
        search.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, SongsActivity.class)); }
        });
        h.addView(search, wrap(0, 0, 8, 0));
        LinearLayout settings = roundIcon(IconView.Icon.SETTINGS);
        settings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { SettingsSheet.show(MainActivity.this, new Runnable() { @Override public void run() { build(); } }); }
        });
        h.addView(settings);
        return h;
    }

    // ── cards that only appear when needed ──

    /** After the app closed by itself: offer to email the report. Nothing is sent without the person. */
    private View crashCard() {
        if (!CrashLog.crashed(this)) return null;
        return noticeCard(Lang.t("FretFinder closed by itself"), Lang.t("Sorry about that. Your songs are safe. Send a report so it can be fixed?"),
                Ui.ROSE, 0xFF2A1C26, 0xFF4A2B3B,
                Lang.t("Send report"), new View.OnClickListener() { @Override public void onClick(View v) {
                    CrashLog.send(MainActivity.this);
                    CrashLog.clear(MainActivity.this);
                } },
                Lang.t("No thanks"), new View.OnClickListener() { @Override public void onClick(View v) { CrashLog.clear(MainActivity.this); build(); } });
    }

    private static final int REQ_AUTO = 33;

    private View backupCard() {
        int songs = lib.saved().size();
        BackupReminder.State st = BackupReminder.state(this, songs);
        if (st == BackupReminder.State.NONE) return null;
        String title, sub;
        if (st == BackupReminder.State.AUTO_FAILED) {
            title = Lang.t("Automatic backup has stopped");
            sub = Lang.t("The backup file can't be reached any more. Choose where to keep it again.");
        } else {
            title = Lang.t("Back up your songs");
            String n = songs + " " + Lang.t("songs");
            sub = (st == BackupReminder.State.NEVER ? n + "  ·  " + Lang.t("no backup file yet")
                    : Lang.t("Last backup") + ": " + BackupReminder.daysSince(this) + " " + Lang.t("days ago"))
                    + "\n" + Lang.t("Choose a place once, such as Google Drive. After that it saves by itself.");
        }
        return noticeCard(title, sub, Ui.AMBER, 0xFF2A2414, 0xFF5E4720,
                Lang.t("Choose a place"), new View.OnClickListener() { @Override public void onClick(View v) {
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("application/json");
                    i.putExtra(Intent.EXTRA_TITLE, "FretFinder automatic backup.json");
                    try { startActivityForResult(i, REQ_AUTO); }
                    catch (Exception e) { android.widget.Toast.makeText(MainActivity.this, "No file picker found", android.widget.Toast.LENGTH_SHORT).show(); }
                } },
                Lang.t("Later"), new View.OnClickListener() { @Override public void onClick(View v) { BackupReminder.later(MainActivity.this); build(); } });
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_AUTO || res != RESULT_OK || data == null || data.getData() == null) return;
        AutoBackup.setTarget(this, data.getData());
        android.widget.Toast.makeText(this, Lang.t("Automatic backup is on"), android.widget.Toast.LENGTH_SHORT).show();
    }

    private View noticeCard(String title, String sub, int[] accent, int fill, int line, String yes, View.OnClickListener onYes, String no, View.OnClickListener onNo) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(16), px(14), px(16), px(14));
        card.setBackground(Ui.rounded(this, fill, 20, line));
        card.addView(Ui.label(this, title, 16, Ui.TEXT, Ui.DISPLAY));
        TextView s = Ui.label(this, sub, 13, Ui.TEXT_SOFT, null);
        s.setPadding(0, px(3), 0, px(12));
        s.setLineSpacing(0, 1.15f);
        card.addView(s);
        LinearLayout r = row();
        TextView y = Ui.label(this, yes, 14, Ui.ON_ACCENT, Ui.BODY_BOLD);
        y.setGravity(Gravity.CENTER);
        y.setMinHeight(px(44));
        y.setPadding(px(18), 0, px(18), 0);
        y.setBackground(Ui.gradient(this, accent, 22));
        y.setOnClickListener(onYes);
        Ui.pressEffect(y);
        r.addView(y);
        TextView n = Ui.label(this, no, 14, Ui.TEXT_SOFT, Ui.BODY_BOLD);
        n.setGravity(Gravity.CENTER);
        n.setMinHeight(px(44));
        n.setPadding(px(18), 0, px(18), 0);
        n.setOnClickListener(onNo);
        r.addView(n);
        card.addView(r);
        return card;
    }

    // ── hero: continue the last song ──

    private View hero() {
        final SongLibrary.Song last = lib.find(getSharedPreferences("app", MODE_PRIVATE).getString("last_song", ""));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(16), px(12), px(14), px(14));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF1C3170, 0xFF14214D});
        bg.setCornerRadius(px(24));
        bg.setStroke(Math.max(1, px(1)), 0xFF2E4384);
        card.setBackground(bg);

        List<String> chords = last == null ? new ArrayList<String>() : chordsOf(last, 5);
        MiniFretboardView fb = new MiniFretboardView(this);
        fb.setChord(chords.isEmpty() ? "C" : chords.get(0));
        card.addView(fb);

        LinearLayout row = row();
        row.setPadding(0, px(6), 0, 0);
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        if (last != null) {
            float pos = getSharedPreferences("viewer", MODE_PRIVATE).getFloat("pos_" + last.id, 0);
            String where = pos > 0.97f ? Lang.t("Played to the end") : pos > 0.02f ? Math.round(pos * 100) + "% " + Lang.t("through") : Lang.t("Continue playing");
            TextView over = Ui.label(this, where.toUpperCase(), 11, 0xFFAEB6F5, Ui.BODY_BOLD);
            over.setLetterSpacing(0.08f);
            text.addView(over);
            TextView t = Ui.label(this, last.title, 19, Ui.HERO_INK, Ui.DISPLAY);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            text.addView(t);
            if (!last.artist.isEmpty()) {
                TextView a = Ui.label(this, last.artist, 12, Ui.HERO_MUTED, null);
                a.setSingleLine(true);
                a.setEllipsize(TextUtils.TruncateAt.END);
                text.addView(a);
            }
            if (!chords.isEmpty()) {
                LinearLayout chips = row();
                chips.setPadding(0, px(7), 0, 0);
                for (int i = 0; i < Math.min(4, chords.size()); i++) chips.addView(chip(chords.get(i)), wrap(0, 0, 5, 0));
                text.addView(chips);
            }
            row.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout play = Kit.iconButton(this, IconView.Icon.PLAY, 50, Ui.TEAL);
            row.addView(play);
            card.addView(row);
            // progress through the song
            LinearLayout track = new LinearLayout(this);
            track.setBackground(Ui.rounded(this, 0xFF24356B, 2, 0));
            View fill = new View(this);
            fill.setBackground(Ui.rounded(this, Ui.TEAL[0], 2, 0));
            track.addView(fill, new LinearLayout.LayoutParams(0, px(4), Math.max(0.001f, pos)));
            View rest = new View(this);
            track.addView(rest, new LinearLayout.LayoutParams(0, px(4), Math.max(0.001f, 1 - pos)));
            card.addView(track, margins(0, 12, 0, 0));
            View.OnClickListener open = new View.OnClickListener() {
                @Override public void onClick(View v) { openSong(last.id); }
            };
            card.setOnClickListener(open);
            play.setOnClickListener(open);
        } else {
            TextView over = Ui.label(this, Lang.t("GET STARTED"), 11, 0xFFAEB6F5, Ui.BODY_BOLD);
            over.setLetterSpacing(0.08f);
            text.addView(over);
            text.addView(Ui.label(this, Lang.t("Add your first song"), 19, Ui.HERO_INK, Ui.DISPLAY));
            text.addView(Ui.label(this, Lang.t("Paste, upload, scan or listen"), 12, Ui.HERO_MUTED, null));
            row.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout add = Kit.iconButton(this, IconView.Icon.PLUS, 50, Ui.TEAL);
            row.addView(add);
            card.addView(row);
            View.OnClickListener go = new View.OnClickListener() {
                @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, SongsActivity.class)); }
            };
            card.setOnClickListener(go);
            add.setOnClickListener(go);
        }
        Ui.pressEffect(card);
        return card;
    }

    // ── bento tiles ──

    private View bento() {
        List<SongLibrary.Song> all = lib.all();
        Set<String> artists = new HashSet<String>();
        for (SongLibrary.Song s : all) if (!s.artist.isEmpty()) artists.add(s.artist);
        int sets = lib.setlists().size();
        int best = getSharedPreferences("practice", MODE_PRIVATE).getInt("q_best", 0);

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = row();
        top.setGravity(Gravity.TOP);
        // Songs: the big tile, with live numbers
        LinearLayout songs = tileBase(0xFF1F1A12, 0xFF3A2E18);
        // icon on the left, the count on the right; then the title and the numbers line
        LinearLayout sTop = row();
        sTop.setGravity(Gravity.TOP);
        sTop.addView(iconTile(IconView.Icon.SONGS, Ui.AMBER));
        View gap = new View(this);
        sTop.addView(gap, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView n = Ui.label(this, String.valueOf(all.size()), 30, Ui.AMBER[0], Ui.DISPLAY);
        n.setIncludeFontPadding(false);
        n.setSingleLine(true);
        sTop.addView(n);
        songs.addView(sTop);
        View fill = new View(this);
        songs.addView(fill, new LinearLayout.LayoutParams(1, 0, 1f));      // pushes the text to the bottom of the tile
        TextView st = Ui.label(this, Lang.t("Songs"), 17, Ui.TEXT, Ui.DISPLAY);
        st.setPadding(0, px(8), 0, 0);
        songs.addView(st);
        String meta = artists.size() + " " + Lang.t(artists.size() == 1 ? "artist" : "artists") + "  ·  " + sets + " " + Lang.t(sets == 1 ? "setlist" : "setlists");
        TextView mt = Ui.label(this, meta, 12, Ui.TEXT_DIM, null);
        mt.setSingleLine(true);
        mt.setEllipsize(TextUtils.TruncateAt.END);
        songs.addView(mt);
        open(songs, SongsActivity.class);
        top.addView(songs, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.addView(smallTile(IconView.Icon.TUNER, Lang.t("Tuner"), Lang.t("Tune up"), Ui.TEAL, TunerActivity.class));
        side.addView(smallTile(IconView.Icon.WAVE, Lang.t("Listen"), Lang.t("Song → chords"), Ui.BLUE, CaptureActivity.class), margins(0, 10, 0, 0));
        top.addView(side, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ((LinearLayout.LayoutParams) side.getLayoutParams()).setMargins(px(10), 0, 0, 0);
        grid.addView(top);

        LinearLayout bottom = row();
        bottom.addView(smallTile(IconView.Icon.GRID, Lang.t("Fretboard"), Lang.t("Find any note"), Ui.INDIGO, FretboardActivity.class),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        View practice = smallTile(IconView.Icon.PRACTICE, Lang.t("Practice"),
                best > 0 ? Lang.t("Best streak") + " " + best : Lang.t("Notes and chords"), Ui.ROSE, PracticeActivity.class);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        pl.setMargins(px(10), 0, 0, 0);
        bottom.addView(practice, pl);
        grid.addView(bottom, margins(0, 10, 0, 0));
        return grid;
    }

    private LinearLayout tileBase(int fill, int line) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(px(14), px(14), px(14), px(14));
        t.setBackground(Ui.rounded(this, fill, 20, line));
        Ui.pressEffect(t);
        return t;
    }

    private View smallTile(IconView.Icon icon, String title, String sub, int[] accent, Class<?> screen) {
        LinearLayout t = tileBase(TILE, TILE_LINE);
        t.setPadding(px(12), px(12), px(12), px(12));
        LinearLayout r = row();
        r.addView(iconTile(icon, accent));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(px(10), 0, 0, 0);
        TextView tt = Ui.label(this, title, 14, Ui.TEXT, Ui.BODY_BOLD);
        tt.setSingleLine(true);
        tx.addView(tt);
        TextView ss = Ui.label(this, sub, 11, Ui.TEXT_DIM, null);
        ss.setSingleLine(true);
        ss.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(ss);
        r.addView(tx, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        t.addView(r);
        open(t, screen);
        return t;
    }

    private View iconTile(IconView.Icon icon, int[] accent) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Ui.gradient(this, accent, 11));
        box.addView(new IconView(this, icon, Ui.ON_ACCENT, 18));
        box.setLayoutParams(new LinearLayout.LayoutParams(px(34), px(34)));
        return box;
    }

    // ── recent songs ──

    private View recent() {
        SharedPreferences app = getSharedPreferences("app", MODE_PRIVATE);
        LinkedHashSet<String> ids = new LinkedHashSet<String>();
        for (String id : app.getString("recent", "").split(",")) if (!id.isEmpty()) ids.add(id);
        List<SongLibrary.Song> list = new ArrayList<SongLibrary.Song>();
        for (String id : ids) { SongLibrary.Song s = lib.find(id); if (s != null) list.add(s); }
        for (SongLibrary.Song s : lib.saved()) if (list.size() < 5 && !ids.contains(s.id)) list.add(s);
        if (list.isEmpty()) return null;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = row();
        head.setPadding(px(2), px(22), 0, px(6));
        TextView h = Ui.label(this, Lang.t(ids.isEmpty() ? "YOUR SONGS" : "RECENT"), 11, Ui.TEXT_DIM, Ui.BODY_BOLD);
        h.setLetterSpacing(0.12f);
        head.addView(h, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView all = Ui.label(this, Lang.t("See all"), 13, Ui.INDIGO[0], Ui.BODY_BOLD);
        all.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, SongsActivity.class)); } });
        head.addView(all);
        box.addView(head);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.rounded(this, TILE, 20, TILE_LINE));
        card.setPadding(px(6), px(4), px(6), px(4));
        int n = Math.min(5, list.size());
        for (int i = 0; i < n; i++) {
            card.addView(songRow(list.get(i)));
            if (i < n - 1) {
                View line = new View(this);
                line.setBackgroundColor(0xFF1E2333);
                card.addView(line, margins(54, 0, 8, 0, LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, px(1))));
            }
        }
        box.addView(card);
        return box;
    }

    private View songRow(final SongLibrary.Song s) {
        LinearLayout r = row();
        r.setPadding(px(8), px(10), px(8), px(10));
        TextView letter = Ui.label(this, s.title.isEmpty() ? "♪" : s.title.substring(0, 1).toUpperCase(), 15, Ui.VIOLET[0], Ui.DISPLAY);
        letter.setGravity(Gravity.CENTER);
        letter.setBackground(Ui.rounded(this, 0xFF2A2238, 12, 0));
        r.addView(letter, new LinearLayout.LayoutParams(px(38), px(38)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(px(12), 0, px(8), 0);
        TextView t = Ui.label(this, s.title, 14, Ui.TEXT, Ui.BODY_BOLD);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(t);
        List<String> ch = chordsOf(s, 4);
        String sub = s.artist + (ch.isEmpty() ? "" : (s.artist.isEmpty() ? "" : "  ·  ") + TextUtils.join("  ", ch));
        TextView a = Ui.label(this, sub, 12, Ui.TEXT_DIM, null);
        a.setSingleLine(true);
        a.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(a);
        r.addView(tx, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(new IconView(this, IconView.Icon.CHEVRON, Ui.TEXT_FAINT, 16));
        r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openSong(s.id); } });
        Ui.pressEffect(r);
        return r;
    }

    // ── bottom navigation ──

    private View navBar() {
        LinearLayout bar = row();
        bar.setBackground(new android.graphics.drawable.ColorDrawable(0xF20D1020));
        bar.setPadding(px(8), px(8), px(8), px(10));
        bar.addView(navItem(IconView.Icon.HOUSE, Lang.t("Home"), true, null), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(navItem(IconView.Icon.SONGS, Lang.t("Songs"), false, SongsActivity.class), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(navItem(IconView.Icon.LIST, Lang.t("Setlists"), false, SetlistsActivity.class), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(navItem(IconView.Icon.TUNER, Lang.t("Tuner"), false, TunerActivity.class), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        View line = new View(this);
        line.setBackgroundColor(0xFF1E2333);
        wrap.addView(line, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, px(1))));
        wrap.addView(bar);
        return wrap;
    }

    private View navItem(IconView.Icon icon, String label, boolean on, final Class<?> screen) {
        LinearLayout it = new LinearLayout(this);
        it.setOrientation(LinearLayout.VERTICAL);
        it.setGravity(Gravity.CENTER_HORIZONTAL);
        int col = on ? BRAND_FINDER_START : 0xFF6B7189;
        LinearLayout pillBox = new LinearLayout(this);
        pillBox.setGravity(Gravity.CENTER);
        if (on) pillBox.setBackground(Ui.rounded(this, 0x2619CBFF, 14, 0));
        pillBox.addView(new IconView(this, icon, col, 20));
        it.addView(pillBox, new LinearLayout.LayoutParams(px(52), px(30)));
        TextView t = Ui.label(this, label, 11, col, Ui.BODY_BOLD);
        t.setPadding(0, px(3), 0, 0);
        it.addView(t);
        if (screen != null) it.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, screen)); }
        });
        return it;
    }

    // ── helpers ──

    /** The song's first few different chords, in order. */
    private static List<String> chordsOf(SongLibrary.Song s, int max) {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        for (SongParser.Block b : SongParser.parse(s.body)) {
            if (b.kind != SongParser.Kind.LINE) continue;
            for (SongParser.Segment g : b.segments) if (g.chord != null) out.add(g.chord);
            if (b.chordLine != null && b.segments.isEmpty()) {
                java.util.regex.Matcher m = ChordUtils.CHORD_TOKEN.matcher(b.chordLine);
                while (m.find()) if (ChordUtils.isChord(m.group())) out.add(m.group());
            }
            if (out.size() >= max) break;
        }
        List<String> l = new ArrayList<String>(out);
        return l.size() > max ? l.subList(0, max) : l;
    }

    private TextView chip(String chord) {
        TextView c = Ui.label(this, chord, 12, Ui.AMBER[0], Ui.BODY_BOLD);
        c.setPadding(px(8), px(2), px(8), px(3));
        c.setBackground(Ui.rounded(this, 0x1FE8A84C, 9, 0x66E8A84C));
        return c;
    }

    private LinearLayout roundIcon(IconView.Icon icon) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.rounded(this, TILE, 14, TILE_LINE));
        b.addView(new IconView(this, icon, Ui.TEXT_SOFT, 20));
        b.setLayoutParams(new LinearLayout.LayoutParams(px(44), px(44)));
        Ui.pressEffect(b);
        return b;
    }

    private void open(View v, final Class<?> screen) {
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { startActivity(new Intent(MainActivity.this, screen)); }
        });
    }

    private void openSong(String id) {
        Intent i = new Intent(this, SongViewActivity.class);
        i.putExtra(SongViewActivity.EXTRA_ID, id);
        startActivity(i);
    }

    private TextView brandWord(String w) {
        TextView t = new TextView(this);
        t.setText(w);
        t.setTextSize(30);
        t.setTypeface(Ui.DISPLAY);
        t.setIncludeFontPadding(false);
        return t;
    }

    private String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return Lang.t(h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening");
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private LinearLayout.LayoutParams wrap(int l, int t, int r, int b) {
        return margins(l, t, r, b, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        return margins(l, t, r, b, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams margins(int l, int t, int r, int b, int w, int h) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(px(l), px(t), px(r), px(b));
        return p;
    }

    private int px(float dp) { return Ui.px(this, dp); }
}
