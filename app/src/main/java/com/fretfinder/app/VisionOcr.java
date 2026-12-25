package com.fretfinder.app;

import android.graphics.Bitmap;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads text from an image with Google Cloud Vision (DOCUMENT_TEXT_DETECTION),
 * hinting Sinhala and English. Returns each word with its position.
 * Blocking: call from a background thread.
 */
public final class VisionOcr {
    private VisionOcr() {}

    public static class OcrException extends Exception {
        public final int status;
        OcrException(String m, int status) { super(m); this.status = status; }
    }

        /** SHA-1 of the app's signing certificate, as Google expects for Android-restricted API keys. */
    static String certSha1(android.content.Context ctx) {
        try {
            android.content.pm.PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), android.content.pm.PackageManager.GET_SIGNATURES);
            byte[] d = java.security.MessageDigest.getInstance("SHA-1").digest(pi.signatures[0].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02X", b));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    public static List<OcrLayout.Word> read(android.content.Context ctx, Bitmap bmp, String apiKey, int pagesLeft) throws Exception {
        ByteArrayOutputStream jpg = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 88, jpg);
        String b64 = Base64.encodeToString(jpg.toByteArray(), Base64.NO_WRAP);
        if (apiKey.trim().isEmpty()) return words(Cloud.post(ctx, "/v1/image", b64, pagesLeft));   // through FretFinder's server

        JSONObject req = new JSONObject()
                .put("requests", new JSONArray().put(new JSONObject()
                        .put("image", new JSONObject().put("content", b64))
                        .put("features", new JSONArray().put(new JSONObject().put("type", "DOCUMENT_TEXT_DETECTION")))
                        .put("imageContext", new JSONObject().put("languageHints", new JSONArray().put("si").put("en")))));

        HttpURLConnection c = (HttpURLConnection) new URL(
                "https://vision.googleapis.com/v1/images:annotate?key=" + java.net.URLEncoder.encode(apiKey.trim(), "UTF-8")).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000);
        c.setReadTimeout(60000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        // lets the key be restricted to this Android app in Google Cloud (package name + SHA-1)
        c.setRequestProperty("X-Android-Package", ctx.getPackageName());
        c.setRequestProperty("X-Android-Cert", certSha1(ctx));
        OutputStream os = c.getOutputStream();
        os.write(req.toString().getBytes("UTF-8"));
        os.close();

        int code = c.getResponseCode();
        String body = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        if (code >= 400) {
            String msg = "Text recognition failed (" + code + ")";
            try { msg = new JSONObject(body).getJSONObject("error").getString("message"); } catch (Exception ignored) {}
            throw new OcrException(msg, code);
        }
        return words(body);
    }

    /** Google's answer → words with their positions. */
    private static List<OcrLayout.Word> words(String body) throws Exception {
        JSONObject r0 = new JSONObject(body).getJSONArray("responses").getJSONObject(0);
        if (r0.has("error")) throw new OcrException(r0.getJSONObject("error").optString("message", "Text recognition failed"), 400);
        List<OcrLayout.Word> out = new ArrayList<OcrLayout.Word>();
        JSONObject full = r0.optJSONObject("fullTextAnnotation");
        if (full == null) return out;
        JSONArray pages = full.optJSONArray("pages");
        for (int p = 0; pages != null && p < pages.length(); p++) {
            JSONArray blocks = pages.getJSONObject(p).optJSONArray("blocks");
            for (int b = 0; blocks != null && b < blocks.length(); b++) {
                JSONArray paras = blocks.getJSONObject(b).optJSONArray("paragraphs");
                for (int q = 0; paras != null && q < paras.length(); q++) {
                    JSONArray words = paras.getJSONObject(q).optJSONArray("words");
                    for (int w = 0; words != null && w < words.length(); w++) {
                        JSONObject word = words.getJSONObject(w);
                        StringBuilder t = new StringBuilder();
                        JSONArray syms = word.optJSONArray("symbols");
                        for (int s = 0; syms != null && s < syms.length(); s++) t.append(syms.getJSONObject(s).optString("text"));
                        JSONArray v = word.getJSONObject("boundingBox").optJSONArray("vertices");
                        if (v == null || t.length() == 0) continue;
                        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -1, y1 = -1;
                        for (int k = 0; k < v.length(); k++) {
                            JSONObject pt = v.getJSONObject(k);
                            float x = (float) pt.optDouble("x", 0), y = (float) pt.optDouble("y", 0);
                            x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y);
                        }
                        out.add(new OcrLayout.Word(t.toString(), x0, y0, x1, y1));
                    }
                }
            }
        }
        return out;
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }
}
