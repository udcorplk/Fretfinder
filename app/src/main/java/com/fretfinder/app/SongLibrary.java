package com.fretfinder.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Built-in public-domain songs plus songs the user saves on the phone. */
public final class SongLibrary {

    public static final class Song {
        public final String id, title, artist, body;
        public final boolean builtin;
        public Song(String id, String title, String artist, String body, boolean builtin) {
            this.id = id; this.title = title; this.artist = artist; this.body = body; this.builtin = builtin;
        }
    }

    /** A named, ordered list of song ids for a performance. */
    public static final class Setlist {
        public final String id;
        public String name;
        public final List<String> songIds;
        public Setlist(String id, String name, List<String> songIds) {
            this.id = id; this.name = name; this.songIds = songIds;
        }
    }

    /** Public-domain songs; arrangements and tabs written for this app. */
    public static final List<Song> BUILTIN = Arrays.asList(
        new Song("builtin-0", "Amazing Grace", "John Newton (1779), traditional melody", "[Verse 1]\nA[D]mazing grace, how [D7]sweet the [G]sound\nThat [D]saved a wretch like [A]me\nI [D]once was lost, but [D7]now am [G]found\nWas [D]blind, but [A]now I [D]see\n\n[Verse 2]\n'Twas [D]grace that taught my [D7]heart to [G]fear\nAnd [D]grace my fears re[A]lieved\nHow [D]precious did that [D7]grace ap[G]pear\nThe [D]hour I [A]first be[D]lieved\n\n[Melody - first two lines]\ne|----|----2-----|-2--0--|-------|\nB|----|-3-----3--|-------|-3--0--|\nG|-2--|----------|-------|-------|\nD|----|----------|-------|-------|\nA|----|----------|-------|-------|\nE|----|----------|-------|-------|\n\ne|-------|----2-----|-2--0--|-5--|\nB|-------|-3-----3--|-------|----|\nG|-2--2--|----------|-------|----|\nD|-------|----------|-------|----|\nA|-------|----------|-------|----|\nE|-------|----------|-------|----|", true),
        new Song("builtin-1", "Greensleeves", "Traditional English (16th century)", "[Verse]\nA[Am]las, my [G]love, you [Am]do me [E]wrong\nTo [Am]cast me [G]off dis[E]courteous[Am]ly\nFor [Am]I have [G]loved you [Am]well and [E]long\nDe[Am]lighting [G]in your [E]compa[Am]ny\n\n[Chorus]\n[C]Greensleeves was [G]all my [Am]joy\nAnd [E]Greensleeves was my de[Am]light\n[C]Greensleeves was my [G]heart of [Am]gold\nAnd [G]who but my [E]lady Green[Am]sleeves\n\n[Melody - verse]\ne|-5--|-8--10--|-12--13--12--|-10--7--|\nB|----|--------|-------------|--------|\nG|----|--------|-------------|--------|\nD|----|--------|-------------|--------|\nA|----|--------|-------------|--------|\nE|----|--------|-------------|--------|\n\ne|-3--5--7--|-8--5--|-5--4--5--|-7--4--|\nB|----------|-------|----------|-------|\nG|----------|-------|----------|-------|\nD|----------|-------|----------|-------|\nA|----------|-------|----------|-------|\nE|----------|-------|----------|-------|\n\ne|-0--5--|-8--10--|-12--13--12--|-10--7--|\nB|-------|--------|-------------|--------|\nG|-------|--------|-------------|--------|\nD|-------|--------|-------------|--------|\nA|-------|--------|-------------|--------|\nE|-------|--------|-------------|--------|\n\ne|-3--5--7--|-8--7--5--|-4--2--4--|-5--5--|\nB|----------|----------|----------|-------|\nG|----------|----------|----------|-------|\nD|----------|----------|----------|-------|\nA|----------|----------|----------|-------|\nE|----------|----------|----------|-------|", true),
        new Song("builtin-2", "Ode to Joy", "Ludwig van Beethoven (1824)", "[Chords]\nC    G    C    G\nC    G    C  G  C\n\n[Melody]\ne|-0--0--1--3--|-3--1--0-----|----------0--|-0--------|\nB|-------------|----------3--|-1--1--3-----|----3--3--|\nG|-------------|-------------|-------------|----------|\nD|-------------|-------------|-------------|----------|\nA|-------------|-------------|-------------|----------|\nE|-------------|-------------|-------------|----------|\n\ne|-0--0--1--3--|-3--1--0-----|----------0--|----------|\nB|-------------|----------3--|-1--1--3-----|-3--1--1--|\nG|-------------|-------------|-------------|----------|\nD|-------------|-------------|-------------|----------|\nA|-------------|-------------|-------------|----------|\nE|-------------|-------------|-------------|----------|", true),
        new Song("builtin-3", "Twinkle Twinkle Little Star", "Traditional, words by Jane Taylor (1806)", "[Verse]\n[C]Twinkle, twinkle, [F]little [C]star\n[F]How I [C]wonder [G]what you [C]are\n[C]Up a[F]bove the [C]world so [G]high\n[C]Like a [F]diamond [C]in the [G]sky\n[C]Twinkle, twinkle, [F]little [C]star\n[F]How I [C]wonder [G]what you [C]are\n\n[Melody]\ne|-------3--3--|-5--5--3--|-1--1--0--0--|----------|\nB|-1--1--------|----------|-------------|-3--3--1--|\nG|-------------|----------|-------------|----------|\nD|-------------|----------|-------------|----------|\nA|-------------|----------|-------------|----------|\nE|-------------|----------|-------------|----------|\n\ne|-3--3--1--1--|-0--0-----|-3--3--1--1--|-0--0-----|\nB|-------------|-------3--|-------------|-------3--|\nG|-------------|----------|-------------|----------|\nD|-------------|----------|-------------|----------|\nA|-------------|----------|-------------|----------|\nE|-------------|----------|-------------|----------|\n\ne|-------3--3--|-5--5--3--|-1--1--0--0--|----------|\nB|-1--1--------|----------|-------------|-3--3--1--|\nG|-------------|----------|-------------|----------|\nD|-------------|----------|-------------|----------|\nA|-------------|----------|-------------|----------|\nE|-------------|----------|-------------|----------|", true),
        new Song("builtin-4", "Happy Birthday", "Mildred and Patty Hill (1893)", "[Song]\nHappy [C]birthday to [G]you\nHappy birthday to [C]you\nHappy birthday dear [F]friend\n[C]Happy [G]birthday to [C]you\n\n[Melody]\ne|-------|----------|----|-------|\nB|-------|-------1--|-0--|-------|\nG|-0--0--|-2--0-----|----|-0--0--|\nD|-------|----------|----|-------|\nA|-------|----------|----|-------|\nE|-------|----------|----|-------|\n\ne|----------|----|-------|-3--0-----|\nB|-------3--|-1--|-------|-------1--|\nG|-2--0-----|----|-0--0--|----------|\nD|----------|----|-------|----------|\nA|----------|----|-------|----------|\nE|----------|----|-------|----------|\n\ne|-------|-1--1--|-0--------|----|\nB|-0-----|-------|----1--3--|-1--|\nG|----2--|-------|----------|----|\nD|-------|-------|----------|----|\nA|-------|-------|----------|----|\nE|-------|-------|----------|----|", true)
    );

    private static final String PREFS = "songs", KEY = "list", SETS = "setlists";
    private final SharedPreferences prefs;
    private final Context app;

    public SongLibrary(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        app = ctx;
    }

    public List<Song> saved() {
        List<Song> out = new ArrayList<Song>();
        try {
            JSONArray a = new JSONArray(prefs.getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Song(o.getString("id"), o.getString("title"), o.optString("artist", ""), o.getString("body"), false));
            }
        } catch (Exception ignored) {}
        return out;
    }

    public List<Song> all() {
        List<Song> out = saved();
        out.addAll(BUILTIN);
        return out;
    }

    public Song find(String id) {
        for (Song s : all()) if (s.id.equals(id)) return s;
        return null;
    }

    /** Title or artist match, case-insensitive; Sinhala titles also match when typed in English letters (Singlish). */
    public List<Song> search(String q) {
        String n = q.trim().toLowerCase(Locale.ROOT);
        List<Song> out = new ArrayList<Song>();
        for (Song s : all()) {
            if (n.isEmpty() || Singlish.matches(s.title, n) || Singlish.matches(s.artist, n))
                out.add(s);
        }
        return out;
    }

    public String save(String id, String title, String artist, String body) {
        List<Song> list = saved();
        if (id == null) id = "s" + System.currentTimeMillis();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(id)) { list.set(i, new Song(id, title, artist, body, false)); replaced = true; }
        }
        if (!replaced) list.add(0, new Song(id, title, artist, body, false));
        write(list);
        return id;
    }

    /** Adds many songs in one write; skips ones already here with the same title and artist. Returns the ids (new or existing). */
    public List<String> addAll(List<Song> incoming, int[] addedOut) {
        List<Song> list = saved();
        java.util.Map<String, String> have = new java.util.HashMap<String, String>();
        for (Song s : list) have.put(s.title.trim().toLowerCase(Locale.ROOT) + "|" + s.artist.trim().toLowerCase(Locale.ROOT), s.id);
        List<String> ids = new ArrayList<String>();
        List<Song> fresh = new ArrayList<Song>();
        long base = System.currentTimeMillis();
        for (int i = 0; i < incoming.size(); i++) {
            Song s = incoming.get(i);
            String k = s.title.trim().toLowerCase(Locale.ROOT) + "|" + s.artist.trim().toLowerCase(Locale.ROOT);
            if (have.containsKey(k)) { ids.add(have.get(k)); continue; }
            String id = "s" + base + "_" + i;
            fresh.add(new Song(id, s.title, s.artist, s.body, false));
            have.put(k, id);
            ids.add(id);
        }
        list.addAll(0, fresh);
        write(list);
        if (addedOut != null && addedOut.length > 0) addedOut[0] = fresh.size();
        return ids;
    }

    public void delete(String id) {
        List<Song> list = saved();
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id.equals(id)) list.remove(i);
        write(list);
        List<Setlist> sets = setlists();
        for (Setlist st : sets) st.songIds.remove(id);
        writeSets(sets);
    }

    /** Replaces the whole saved-song list (used by restore). */
    public void replaceSaved(List<Song> list) { write(list); }

    // ── Setlists ─────────────────────────────────────────────────────────

    public List<Setlist> setlists() {
        List<Setlist> out = new ArrayList<Setlist>();
        try {
            JSONArray a = new JSONArray(prefs.getString(SETS, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                List<String> ids = new ArrayList<String>();
                JSONArray s = o.optJSONArray("songs");
                for (int k = 0; s != null && k < s.length(); k++) ids.add(s.getString(k));
                out.add(new Setlist(o.getString("id"), o.optString("name", "Setlist"), ids));
            }
        } catch (Exception ignored) {}
        return out;
    }

    public Setlist findSetlist(String id) {
        if (id == null) return null;
        for (Setlist s : setlists()) if (s.id.equals(id)) return s;
        return null;
    }

    public Setlist newSetlist(String name) {
        Setlist s = new Setlist("set" + System.currentTimeMillis(), name, new ArrayList<String>());
        List<Setlist> all = setlists();
        all.add(0, s);
        writeSets(all);
        return s;
    }

    public void saveSetlist(Setlist s) {
        List<Setlist> all = setlists();
        boolean found = false;
        for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(s.id)) { all.set(i, s); found = true; }
        if (!found) all.add(0, s);
        writeSets(all);
    }

    public void deleteSetlist(String id) {
        List<Setlist> all = setlists();
        for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).id.equals(id)) all.remove(i);
        writeSets(all);
    }

    public void replaceSetlists(List<Setlist> sets) { writeSets(sets); }

    private void writeSets(List<Setlist> sets) {
        try {
            JSONArray a = new JSONArray();
            for (Setlist s : sets) {
                JSONArray ids = new JSONArray();
                for (String id : s.songIds) ids.put(id);
                a.put(new JSONObject().put("id", s.id).put("name", s.name).put("songs", ids));
            }
            prefs.edit().putString(SETS, a.toString()).apply();
            BackupReminder.songsChanged(app);
        } catch (Exception ignored) {}
    }

    private void write(List<Song> list) {
        try {
            JSONArray a = new JSONArray();
            for (Song s : list) {
                JSONObject o = new JSONObject();
                o.put("id", s.id); o.put("title", s.title); o.put("artist", s.artist); o.put("body", s.body);
                a.put(o);
            }
            prefs.edit().putString(KEY, a.toString()).apply();
            BackupReminder.songsChanged(app);
        } catch (Exception ignored) {}
    }
}
