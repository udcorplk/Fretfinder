package com.fretfinder.app;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Decides when Home should suggest a backup. Quiet by design: only with a few songs worth losing, only when
 * something isn't backed up yet, and "Later" keeps it away for a week.
 */
public final class BackupReminder {
    private BackupReminder() {}

    public enum State { NONE, NEVER, OLD, AUTO_FAILED }

    static final long DAY = 24L * 60 * 60 * 1000;
    static final int MIN_SONGS = 3, OLD_DAYS = 14, SNOOZE_DAYS = 7;
    private static final String P = "app";

    /** Pure rule (testable): times are in ms, 0 = never. */
    static State decide(int songs, boolean autoOn, boolean autoError, long changed, long backedUp, long snoozedUntil, long now) {
        if (songs < MIN_SONGS || now < snoozedUntil) return State.NONE;
        if (autoOn) return autoError && now - backedUp > DAY ? State.AUTO_FAILED : State.NONE;   // one failed save may just be no internet
        if (backedUp == 0) return State.NEVER;
        return changed > backedUp && now - backedUp > OLD_DAYS * DAY ? State.OLD : State.NONE;
    }

    public static State state(Context c, int songs) {
        SharedPreferences sp = c.getSharedPreferences(P, Context.MODE_PRIVATE);
        return decide(songs, AutoBackup.isOn(c), sp.getString("auto_backup_error", null) != null, sp.getLong("songs_changed", 0),
                sp.getLong("backed_up", 0), sp.getLong("backup_snooze", 0), System.currentTimeMillis());
    }

    public static void songsChanged(Context c) { put(c, "songs_changed", System.currentTimeMillis()); }

    /** A backup file holding everything on this phone was just written. */
    public static void backedUp(Context c) { put(c, "backed_up", System.currentTimeMillis()); }

    public static void later(Context c) { put(c, "backup_snooze", System.currentTimeMillis() + SNOOZE_DAYS * DAY); }

    public static int daysSince(Context c) {
        return (int) ((System.currentTimeMillis() - c.getSharedPreferences(P, Context.MODE_PRIVATE).getLong("backed_up", 0)) / DAY);
    }

    private static void put(Context c, String key, long v) { c.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putLong(key, v).apply(); }
}
