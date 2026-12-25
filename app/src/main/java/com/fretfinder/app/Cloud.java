package com.fretfinder.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.SecureRandom;

/**
 * FretFinder's own small server. It holds the Google key, so people can scan and write words without one,
 * with a free allowance for each phone. Someone who adds their own key goes straight to Google instead.
 */
public final class Cloud {
    private Cloud() {}

    /** The server's address, no slash at the end. Empty = everyone needs their own key, as before. */
    static final String SERVER = "https://fretfinder.udcorplk.workers.dev";
    private static final String P = "ocr";

    /** The server said no, in words meant for the person (allowance used up, paused…). */
    public static class Refused extends VisionOcr.OcrException {
        public final String reason;
        Refused(String m, int status, String reason) { super(m, status); this.reason = reason; }
        boolean isLimit() { return reason.startsWith("limit_"); }
    }

    public static boolean on() { return !SERVER.isEmpty(); }

    /** Can start right away: the server is there and the person has seen where photos and recordings go. */
    public static boolean ready(Context c) { return on() && prefs(c).getBoolean("server_ok", false); }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(P, Context.MODE_PRIVATE); }

    /** A random number for this phone, so the server can count its free scans. It says nothing about the person. */
    private static synchronized String deviceId(Context c) {
        String id = prefs(c).getString("device_id", "");
        if (id.isEmpty()) {
            byte[] b = new byte[16];
            new SecureRandom().nextBytes(b);
            StringBuilder s = new StringBuilder();
            for (byte x : b) s.append(String.format("%02x", x));
            id = s.toString();
            prefs(c).edit().putString("device_id", id).apply();
        }
        return id;
    }

    /** Says once, before the first use, where the photo or recording goes. */
    public static void ask(final Activity a, final Runnable yes, final Runnable no) {
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(Lang.t("Before you start"))
                .setMessage(Lang.t("To read a photo or write a song's words, FretFinder sends the photo or recording to Google through its own server. The server doesn't keep it."))
                .setCancelable(false)
                .setNegativeButton(Lang.t("Not now"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { if (no != null) no.run(); }
                })
                .setPositiveButton(Lang.t("Continue"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { prefs(a).edit().putBoolean("server_ok", true).apply(); yes.run(); }
                })
                .show();
    }

    /**
     * Sends base64 data and returns Google's answer. need: pages or seconds the whole job still takes, so a job
     * the allowance can't cover isn't started. Blocking: call from a background thread.
     */
    static String post(Context ctx, String path, String base64, int need) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(SERVER + path).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000);
        c.setReadTimeout(90000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "text/plain");
        c.setRequestProperty("X-FF-Id", deviceId(ctx));
        c.setRequestProperty("X-FF-Need", String.valueOf(need));
        byte[] data = base64.getBytes("US-ASCII");
        c.setFixedLengthStreamingMode(data.length);
        OutputStream os = c.getOutputStream();
        os.write(data);
        os.close();
        int code = c.getResponseCode();
        String body = read(code >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        if (code >= 400) {
            String m = "FretFinder's server has a problem. Try again later.", reason = "server";
            try {
                JSONObject e = new JSONObject(body).getJSONObject("error");
                m = e.getString("message");
                reason = e.optString("reason", reason);
            } catch (Exception ignored) {}
            throw new Refused(m, code, reason);
        }
        return body;
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }
}
