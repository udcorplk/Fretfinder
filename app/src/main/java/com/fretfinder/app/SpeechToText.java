package com.fretfinder.app;

import android.content.Context;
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
 * Google Cloud Speech-to-Text (v1 "recognize", up to 1 minute per request) with word timings.
 * Uses the same API key as photo scanning; the "Cloud Speech-to-Text API" must be enabled for it.
 * Blocking: call from a background thread.
 */
public final class SpeechToText {
    private SpeechToText() {}

    /** Words Google is less sure about than this are left out (background talk, noise heard as words). */
    static final double MIN_CONFIDENCE = 0.45;

    /** pcm: 16-bit mono samples; returns words with times offset by offsetMs. */
    public static List<SongTranscriber.Word> recognize(Context ctx, short[] pcm, int from, int len, int sampleRate,
                                                       String language, String apiKey, long offsetMs, int secondsLeft) throws Exception {
        byte[] bytes = new byte[len * 2];
        for (int i = 0; i < len; i++) {
            short s = pcm[from + i];
            bytes[2 * i] = (byte) (s & 0xFF);
            bytes[2 * i + 1] = (byte) ((s >> 8) & 0xFF);
        }
        if (apiKey.trim().isEmpty())                       // through FretFinder's server
            return words(Cloud.post(ctx, "/v1/speech?lang=" + language, Base64.encodeToString(bytes, Base64.NO_WRAP), secondsLeft), offsetMs);
        JSONObject config = new JSONObject()
                .put("encoding", "LINEAR16")
                .put("sampleRateHertz", sampleRate)
                .put("languageCode", language)
                .put("enableWordTimeOffsets", true)
                .put("enableWordConfidence", true)
                .put("enableAutomaticPunctuation", true)
                .put("maxAlternatives", 1);
        JSONObject req = new JSONObject()
                .put("config", config)
                .put("audio", new JSONObject().put("content", Base64.encodeToString(bytes, Base64.NO_WRAP)));

        HttpURLConnection c = (HttpURLConnection) new URL("https://speech.googleapis.com/v1/speech:recognize?key="
                + java.net.URLEncoder.encode(apiKey.trim(), "UTF-8")).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000);
        c.setReadTimeout(90000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("X-Android-Package", ctx.getPackageName());
        c.setRequestProperty("X-Android-Cert", VisionOcr.certSha1(ctx));
        OutputStream os = c.getOutputStream();
        os.write(req.toString().getBytes("UTF-8"));
        os.close();
        int code = c.getResponseCode();
        String body = read(code >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        if (code >= 400) {
            String msg = "Speech recognition failed (" + code + ")";
            try { msg = new JSONObject(body).getJSONObject("error").getString("message"); } catch (Exception ignored) {}
            throw new VisionOcr.OcrException(msg, code);
        }
        return words(body, offsetMs);
    }

    private static List<SongTranscriber.Word> words(String body, long offsetMs) throws Exception {
        List<SongTranscriber.Word> out = new ArrayList<SongTranscriber.Word>();
        JSONArray results = new JSONObject(body).optJSONArray("results");
        for (int r = 0; results != null && r < results.length(); r++) {
            JSONArray alts = results.getJSONObject(r).optJSONArray("alternatives");
            if (alts == null || alts.length() == 0) continue;
            JSONArray words = alts.getJSONObject(0).optJSONArray("words");
            for (int w = 0; words != null && w < words.length(); w++) {
                JSONObject o = words.getJSONObject(w);
                double conf = o.optDouble("confidence", 0);
                if (conf > 0 && conf < MIN_CONFIDENCE) continue;     // Google wasn't sure: probably not a sung word
                out.add(new SongTranscriber.Word(o.optString("word"), offsetMs + ms(o.optString("startTime")), offsetMs + ms(o.optString("endTime"))));
            }
        }
        return out;
    }

    /** "1.300s" → 1300 */
    static long ms(String t) {
        try { return Math.round(Double.parseDouble(t.replace("s", "")) * 1000); } catch (Exception e) { return 0; }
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
