package com.fretfinder.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads and writes the backup file: saved songs, setlists, and each song's key, capo and scroll speed. */
public final class Backup {
    private Backup() {}

    public static final int FORMAT = 1;

    public static String fileName() {
        return "FretFinder backup " + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()) + ".json";
    }

    public static String toJson(Context c) throws Exception {
        SongLibrary lib = new SongLibrary(c);
        JSONObject root = new JSONObject();
        root.put("app", Ui.BRAND);
        root.put("format", FORMAT);
        root.put("exported", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(new Date()));

        JSONArray songs = new JSONArray();
        for (SongLibrary.Song s : lib.saved())
            songs.put(new JSONObject().put("id", s.id).put("title", s.title).put("artist", s.artist).put("body", s.body));
        root.put("songs", songs);

        JSONArray sets = new JSONArray();
        for (SongLibrary.Setlist s : lib.setlists()) {
            JSONArray ids = new JSONArray();
            for (String id : s.songIds) ids.put(id);
            sets.put(new JSONObject().put("id", s.id).put("name", s.name).put("songs", ids));
        }
        root.put("setlists", sets);

        JSONObject settings = new JSONObject();
        for (SongLibrary.Song s : lib.all()) {
            int[] v = SongSettings.get(c, s.id);
            if (v != null) settings.put(s.id, new JSONObject().put("key", v[0]).put("capo", v[1]).put("speed", v[2]).put("length", v[3]).put("bpm", v[4]));
        }
        root.put("settings", settings);
        // Sinhala word fixes the app has learned from your edits
        JSONObject fixes = new JSONObject();
        for (Map.Entry<String, String> e : SettingsSheet.learnedWords(c).entrySet()) fixes.put(e.getKey(), e.getValue());
        root.put("sinhala_fixes", fixes);
        return root.toString(2);
    }

    public static BackupMerge.Data parse(String json) throws Exception {
        JSONObject root = new JSONObject(json.trim());
        if (!root.has("songs") && !root.has("setlists")) throw new Exception("This isn't a FretFinder backup file");
        BackupMerge.Data d = new BackupMerge.Data();
        d.exported = root.optString("exported", "");
        JSONArray songs = root.optJSONArray("songs");
        for (int i = 0; songs != null && i < songs.length(); i++) {
            JSONObject o = songs.getJSONObject(i);
            String id = o.optString("id", "");
            if (id.isEmpty() || id.startsWith("builtin-")) id = "s" + System.currentTimeMillis() + "_" + i;
            d.songs.add(new SongLibrary.Song(id, o.optString("title", "Untitled"), o.optString("artist", ""), o.optString("body", ""), false));
        }
        JSONArray sets = root.optJSONArray("setlists");
        for (int i = 0; sets != null && i < sets.length(); i++) {
            JSONObject o = sets.getJSONObject(i);
            List<String> ids = new ArrayList<String>();
            JSONArray a = o.optJSONArray("songs");
            for (int k = 0; a != null && k < a.length(); k++) ids.add(a.getString(k));
            d.setlists.add(new SongLibrary.Setlist(o.optString("id", "set" + i), o.optString("name", "Setlist"), ids));
        }
        JSONObject st = root.optJSONObject("settings");
        if (st != null) {
            JSONArray names = st.names();
            for (int i = 0; names != null && i < names.length(); i++) {
                String id = names.getString(i);
                JSONObject v = st.getJSONObject(id);
                d.settings.put(id, new int[]{v.optInt("key", 0), Math.max(0, Math.min(11, v.optInt("capo", 0))), Math.max(1, Math.min(100, v.optInt("speed", 30))),
                        Math.max(0, Math.min(3600, v.optInt("length", 0))), Math.max(0, Math.min(260, v.optInt("bpm", 0)))});
            }
        }
        JSONObject fx = root.optJSONObject("sinhala_fixes");
        if (fx != null) {
            JSONArray names = fx.names();
            for (int i = 0; names != null && i < names.length(); i++) d.fixes.put(names.getString(i), fx.optString(names.getString(i)));
        }
        return d;
    }

    public static BackupMerge.Result apply(Context c, BackupMerge.Data d, boolean update) {
        SongLibrary lib = new SongLibrary(c);
        List<String> builtins = new ArrayList<String>();
        for (SongLibrary.Song s : SongLibrary.BUILTIN) builtins.add(s.id);
        BackupMerge.Result r = BackupMerge.merge(lib.saved(), lib.setlists(), d, update, builtins);
        lib.replaceSaved(r.songs);
        lib.replaceSetlists(r.setlists);
        for (Map.Entry<String, int[]> e : r.settings.entrySet()) SongSettings.put(c, e.getKey(), e.getValue());
        if (!d.fixes.isEmpty()) {          // add learned words that this phone doesn't have yet
            Map<String, String> have = SettingsSheet.learnedWords(c);
            List<String[]> add = new ArrayList<String[]>();
            for (Map.Entry<String, String> e : d.fixes.entrySet())
                if (update || !have.containsKey(e.getKey())) add.add(new String[]{e.getKey(), e.getValue()});
            if (!add.isEmpty()) SettingsSheet.learnWords(c, add);
        }
        return r;
    }

    /** "9 Dec 2026" from the backup's timestamp, or "" if unknown. */
    public static String prettyDate(String iso) {
        try {
            Date dt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).parse(iso);
            return new SimpleDateFormat("d MMM yyyy", Locale.US).format(dt);
        } catch (Exception e) {
            return "";
        }
    }
}
