package com.fretfinder.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Looper;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Remembers what went wrong, on the phone only. Nothing is ever sent by itself: the person can choose to
 * email a report from Home (after a crash) or from Settings.
 */
public final class CrashLog {
    private CrashLog() {}

    public static final String EMAIL = "udcorplk@gmail.com";
    private static final String CRASH = "crash.txt", HANDLED = "handled.txt";
    private static final int MAX = 6000;
    private static final Set<String> seen = new HashSet<String>();   // each problem is written once per run
    private static Context app;

    /** Called once when the app starts. */
    public static void install(Context c) {
        app = c.getApplicationContext() == null ? c : c.getApplicationContext();
        final Thread.UncaughtExceptionHandler system = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                if (t != Looper.getMainLooper().getThread()) {      // a helper thread: it ends, the app stays open
                    handled(app, "thread " + t.getName(), e);
                    return;
                }
                write(app, CRASH, "closed", e);
                if (system != null) system.uncaughtException(t, e);
            }
        });
    }

    /** Something failed but the app carried on. Safe to call from anywhere, as often as needed. */
    public static void handled(Context c, String where, Throwable e) {
        synchronized (seen) { if (!seen.add(where + e.getClass().getName())) return; }
        write(c == null ? app : c, HANDLED, where, e);
    }

    private static void write(Context c, String name, String where, Throwable e) {
        try {
            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            String s = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date()) + "  " + where + "\n" + sw;
            if (s.length() > MAX) s = s.substring(0, MAX);
            FileOutputStream o = new FileOutputStream(new File(c.getNoBackupFilesDir(), name));
            o.write(s.getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) {}
    }

    private static String read(Context c, String name) {
        try {
            File f = new File(c.getNoBackupFilesDir(), name);
            if (!f.exists()) return "";
            byte[] b = new byte[(int) Math.min(f.length(), MAX * 4)];
            FileInputStream in = new FileInputStream(f);
            int n = in.read(b);
            in.close();
            return n <= 0 ? "" : new String(b, 0, n, "UTF-8");
        } catch (Exception e) { return ""; }
    }

    /** Did the app close by itself last time (and the person hasn't answered yet)? */
    public static boolean crashed(Context c) { return new File(c.getNoBackupFilesDir(), CRASH).exists(); }

    public static void clear(Context c) {
        new File(c.getNoBackupFilesDir(), CRASH).delete();
        new File(c.getNoBackupFilesDir(), HANDLED).delete();
    }

    private static String report(Context c) {
        String version = "";
        try { version = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception ignored) {}
        StringBuilder s = new StringBuilder("What were you doing when it happened?\n\n\n\n──────────\n");
        s.append("FretFinder ").append(version).append("  ·  Android ").append(Build.VERSION.RELEASE)
                .append("  ·  ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        String a = read(c, CRASH), b = read(c, HANDLED);
        if (!a.isEmpty()) s.append('\n').append(a);
        if (!b.isEmpty()) s.append('\n').append(b);
        return s.toString();
    }

    /** Opens the email app with the report written out, so the person sees it before sending. */
    public static void send(Context c) {
        String subject = "FretFinder problem report", body = report(c);
        Intent mail = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + EMAIL + "?subject=" + Uri.encode(subject) + "&body=" + Uri.encode(body)));
        try { c.startActivity(mail); return; } catch (Exception ignored) {}
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_EMAIL, new String[]{EMAIL});
        share.putExtra(Intent.EXTRA_SUBJECT, subject);
        share.putExtra(Intent.EXTRA_TEXT, body);
        try { c.startActivity(Intent.createChooser(share, subject)); }
        catch (Exception e) { Toast.makeText(c, EMAIL, Toast.LENGTH_LONG).show(); }
    }
}
