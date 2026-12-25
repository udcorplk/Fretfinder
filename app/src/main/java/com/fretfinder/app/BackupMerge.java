package com.fretfinder.app;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How a backup file is merged into the songs already on the phone. Pure Java (testable off-device).
 *
 * Songs match by id, or by identical title + words (the same song saved on another phone).
 * "Add new only" never changes songs already here; "Add and update" replaces them with the backup's copy.
 */
public final class BackupMerge {
    private BackupMerge() {}

    public static final class Data {
        public final List<SongLibrary.Song> songs = new ArrayList<SongLibrary.Song>();
        public final List<SongLibrary.Setlist> setlists = new ArrayList<SongLibrary.Setlist>();
        public final Map<String, int[]> settings = new LinkedHashMap<String, int[]>();  // song id → {semis, capo, speed}
        public String exported = "";
        public final Map<String, String> fixes = new LinkedHashMap<String, String>();   // Singlish → the person's Sinhala spelling
    }

    public static final class Plan {
        public int newSongs, sameSongs, changedSongs, newSets, changedSets;
        public int totalSongs() { return newSongs + sameSongs + changedSongs; }
    }

    public static final class Result {
        public final List<SongLibrary.Song> songs = new ArrayList<SongLibrary.Song>();
        public final List<SongLibrary.Setlist> setlists = new ArrayList<SongLibrary.Setlist>();
        public final Map<String, int[]> settings = new LinkedHashMap<String, int[]>();  // to apply, by local id
        public int addedSongs, updatedSongs, addedSets, updatedSets;
    }

    private static boolean sameContent(SongLibrary.Song a, SongLibrary.Song b) {
        return a.title.equals(b.title) && a.artist.equals(b.artist) && a.body.equals(b.body);
    }

    private static String contentKey(SongLibrary.Song s) {
        return s.title.trim().toLowerCase() + "\u0000" + s.body.trim();
    }

    /** Local id for each backup song id that already exists here (by id, or by same title and words). */
    private static Map<String, String> matches(List<SongLibrary.Song> local, Data in) {
        Map<String, SongLibrary.Song> byId = new HashMap<String, SongLibrary.Song>();
        Map<String, String> byContent = new HashMap<String, String>();
        for (SongLibrary.Song s : local) { byId.put(s.id, s); byContent.put(contentKey(s), s.id); }
        Map<String, String> m = new HashMap<String, String>();
        for (SongLibrary.Song s : in.songs) {
            if (byId.containsKey(s.id)) m.put(s.id, s.id);
            else if (byContent.containsKey(contentKey(s))) m.put(s.id, byContent.get(contentKey(s)));
        }
        return m;
    }

    public static Plan plan(List<SongLibrary.Song> local, List<SongLibrary.Setlist> localSets, Data in) {
        Plan p = new Plan();
        Map<String, SongLibrary.Song> byId = new HashMap<String, SongLibrary.Song>();
        for (SongLibrary.Song s : local) byId.put(s.id, s);
        Map<String, String> m = matches(local, in);
        for (SongLibrary.Song s : in.songs) {
            String lid = m.get(s.id);
            if (lid == null) p.newSongs++;
            else if (sameContent(byId.get(lid), s)) p.sameSongs++;
            else p.changedSongs++;
        }
        Map<String, SongLibrary.Setlist> sets = new HashMap<String, SongLibrary.Setlist>();
        for (SongLibrary.Setlist s : localSets) sets.put(s.id, s);
        for (SongLibrary.Setlist s : in.setlists) {
            if (!sets.containsKey(s.id)) p.newSets++;
            else {
                SongLibrary.Setlist l = sets.get(s.id);
                if (!l.name.equals(s.name) || !l.songIds.equals(s.songIds)) p.changedSets++;
            }
        }
        return p;
    }

    /**
     * @param builtinIds ids of the app's built-in songs (always present, so setlists may refer to them)
     */
    public static Result merge(List<SongLibrary.Song> local, List<SongLibrary.Setlist> localSets, Data in,
                               boolean update, List<String> builtinIds) {
        Result r = new Result();
        Map<String, String> m = matches(local, in);
        Map<String, Integer> pos = new HashMap<String, Integer>();
        r.songs.addAll(local);
        for (int i = 0; i < r.songs.size(); i++) pos.put(r.songs.get(i).id, i);

        // songs
        List<SongLibrary.Song> added = new ArrayList<SongLibrary.Song>();
        Map<String, String> idMap = new HashMap<String, String>();   // backup id → local id
        for (String b : builtinIds) idMap.put(b, b);
        for (SongLibrary.Song s : in.songs) {
            String lid = m.get(s.id);
            if (lid == null) {
                added.add(new SongLibrary.Song(s.id, s.title, s.artist, s.body, false));
                idMap.put(s.id, s.id);
                if (in.settings.containsKey(s.id)) r.settings.put(s.id, in.settings.get(s.id));
                r.addedSongs++;
            } else {
                idMap.put(s.id, lid);
                if (update) {
                    SongLibrary.Song old = r.songs.get(pos.get(lid));
                    if (!sameContent(old, s)) {
                        r.songs.set(pos.get(lid), new SongLibrary.Song(lid, s.title, s.artist, s.body, false));
                        r.updatedSongs++;
                    }
                    if (in.settings.containsKey(s.id)) r.settings.put(lid, in.settings.get(s.id));
                }
            }
        }
        r.songs.addAll(0, added);
        // settings stored for built-in songs
        for (String b : builtinIds)
            if (in.settings.containsKey(b) && update) r.settings.put(b, in.settings.get(b));

        // setlists (song ids mapped to this phone; unknown ids dropped)
        Map<String, Integer> setPos = new HashMap<String, Integer>();
        r.setlists.addAll(localSets);
        for (int i = 0; i < r.setlists.size(); i++) setPos.put(r.setlists.get(i).id, i);
        List<SongLibrary.Setlist> newSets = new ArrayList<SongLibrary.Setlist>();
        for (SongLibrary.Setlist s : in.setlists) {
            List<String> ids = new ArrayList<String>();
            for (String id : s.songIds) {
                String lid = idMap.get(id);
                if (lid != null && !ids.contains(lid)) ids.add(lid);
            }
            SongLibrary.Setlist mapped = new SongLibrary.Setlist(s.id, s.name, ids);
            Integer at = setPos.get(s.id);
            if (at == null) { newSets.add(mapped); r.addedSets++; }
            else if (update) {
                SongLibrary.Setlist l = r.setlists.get(at);
                if (!l.name.equals(mapped.name) || !l.songIds.equals(mapped.songIds)) { r.setlists.set(at, mapped); r.updatedSets++; }
            }
        }
        r.setlists.addAll(0, newSets);
        return r;
    }
}
