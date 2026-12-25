package com.fretfinder.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import java.io.OutputStream;

/**
 * Keeps one backup file up to date automatically. The person picks the file once (it can live in Google Drive
 * or on the phone); after that, whenever the songs, setlists or settings change, the file is quietly rewritten
 * (at most every few minutes, on a background thread). Status is shown in the Backup panel.
 */
public final class AutoBackup {
    private AutoBackup() {}

    private static final String P = "app";
    private static final long MIN_GAP_MS = 3 * 60 * 1000;

    public static boolean isOn(Context c) { return uri(c) != null; }

    public static Uri uri(Context c) {
        String s = c.getSharedPreferences(P, Context.MODE_PRIVATE).getString("auto_backup_uri", null);
        return s == null ? null : Uri.parse(s);
    }

    /** Remember the chosen file (keeping permission to write it after restarts) and back up straight away. */
    public static void setTarget(Context c, Uri u) {
        try {
            c.getContentResolver().takePersistableUriPermission(u,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception ignored) {}
        c.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putString("auto_backup_uri", u.toString())
                .remove("auto_backup_hash").remove("auto_backup_error").apply();
        run(c, true);
    }

    public static void turnOff(Context c) {
        Uri u = uri(c);
        if (u != null) try {
            c.getContentResolver().releasePersistableUriPermission(u,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception ignored) {}
        c.getSharedPreferences(P, Context.MODE_PRIVATE).edit().remove("auto_backup_uri").remove("auto_backup_hash")
                .remove("auto_backup_time").remove("auto_backup_error").apply();
    }

    /** Back up if something changed (and it's been a few minutes, unless forced). Safe to call often. */
    public static void run(Context context, final boolean force) {
        final Context c = context.getApplicationContext();
        final Uri u = uri(c);
        if (u == null) return;
        final SharedPreferences sp = c.getSharedPreferences(P, Context.MODE_PRIVATE);
        if (!force && System.currentTimeMillis() - sp.getLong("auto_backup_time", 0) < MIN_GAP_MS) return;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    String json = Backup.toJson(c);
                    String content = json.replaceAll("\"exported\"\\s*:\\s*\"[^\"]*\"", "");
                    String hash = Integer.toHexString(content.hashCode());
                    if (!force && hash.equals(sp.getString("auto_backup_hash", ""))) return;   // nothing changed
                    OutputStream os;
                    try { os = c.getContentResolver().openOutputStream(u, "wt"); }
                    catch (Exception e) { os = c.getContentResolver().openOutputStream(u, "w"); }
                    os.write(json.getBytes("UTF-8"));
                    os.close();
                    sp.edit().putString("auto_backup_hash", hash).putLong("auto_backup_time", System.currentTimeMillis())
                            .remove("auto_backup_error").apply();
                    BackupReminder.backedUp(c);
                } catch (Exception e) {
                    sp.edit().putString("auto_backup_error", String.valueOf(e.getMessage())).apply();
                }
            }
        }, "auto-backup").start();
    }

    /** "Last saved 5 min ago", "Couldn't save: …", or "" when off. */
    public static String status(Context c) {
        SharedPreferences sp = c.getSharedPreferences(P, Context.MODE_PRIVATE);
        if (!isOn(c)) return "";
        String err = sp.getString("auto_backup_error", null);
        if (err != null) return Lang.t("Couldn't save the last backup. Choose the file again.");
        long t = sp.getLong("auto_backup_time", 0);
        if (t == 0) return Lang.t("Saving…");
        long min = (System.currentTimeMillis() - t) / 60000;
        String ago = min < 1 ? Lang.t("just now") : min < 60 ? min + " " + Lang.t("min ago") : min < 1440 ? (min / 60) + " " + Lang.t("h ago") : (min / 1440) + " " + Lang.t("days ago");
        return Lang.t("Last saved") + " " + ago;
    }
}
