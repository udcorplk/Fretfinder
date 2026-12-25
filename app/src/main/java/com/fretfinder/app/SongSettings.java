package com.fretfinder.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Per-song settings remembered on the phone: key change, capo and auto-scroll speed. */
public final class SongSettings {
    private SongSettings() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("viewer", Context.MODE_PRIVATE); }

    public static int semis(Context c, String id) { return prefs(c).getInt("semis_" + id, 0); }
    public static int capo(Context c, String id) { return prefs(c).getInt("capo_" + id, 0); }
    public static int speed(Context c, String id) { return prefs(c).getInt("speed_" + id, prefs(c).getInt("speed_last", 30)); }

    public static void setSemis(Context c, String id, int v) { prefs(c).edit().putInt("semis_" + id, v).apply(); }
    public static void setCapo(Context c, String id, int v) { prefs(c).edit().putInt("capo_" + id, v).apply(); }
    public static void setSpeed(Context c, String id, int v) { prefs(c).edit().putInt("speed_" + id, v).putInt("speed_last", v).apply(); }

    /** Song length in seconds (0 = not set): auto-scroll then fits the song into this time. */
    public static int length(Context c, String id) { return prefs(c).getInt("len_" + id, 0); }
    public static void setLength(Context c, String id, int sec) { prefs(c).edit().putInt("len_" + id, sec).apply(); }
    /** Metronome tempo for the song (0 = not set). */
    public static int bpm(Context c, String id) { return prefs(c).getInt("bpm_" + id, 0); }
    public static void setBpm(Context c, String id, int bpm) { prefs(c).edit().putInt("bpm_" + id, bpm).apply(); }

    /** {semis, capo, speed, length, bpm}, or null if the song has no saved settings. */
    public static int[] get(Context c, String id) {
        SharedPreferences p = prefs(c);
        if (!p.contains("semis_" + id) && !p.contains("capo_" + id) && !p.contains("speed_" + id)
                && !p.contains("len_" + id) && !p.contains("bpm_" + id)) return null;
        return new int[]{semis(c, id), capo(c, id), speed(c, id), length(c, id), bpm(c, id)};
    }

    public static void put(Context c, String id, int[] v) {
        SharedPreferences.Editor e = prefs(c).edit().putInt("semis_" + id, v[0]).putInt("capo_" + id, v[1]).putInt("speed_" + id, v[2]);
        if (v.length > 4) e.putInt("len_" + id, v[3]).putInt("bpm_" + id, v[4]);
        e.apply();
    }

    public static void forget(Context c, String id) {
        prefs(c).edit().remove("semis_" + id).remove("capo_" + id).remove("speed_" + id).remove("len_" + id).remove("bpm_" + id).apply();
    }

    // Pedal and stage preferences
    public static boolean pedalBySection(Context c) { return prefs(c).getBoolean("pedal_section", false); }
    public static boolean volumeKeysTurnPages(Context c) { return prefs(c).getBoolean("pedal_volume", false); }
    public static void setPedal(Context c, boolean bySection, boolean volume) {
        prefs(c).edit().putBoolean("pedal_section", bySection).putBoolean("pedal_volume", volume).apply();
    }
}
