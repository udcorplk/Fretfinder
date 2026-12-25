package com.fretfinder.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.nayuki.qrcodegen.DataTooLongException;
import io.nayuki.qrcodegen.QrCode;

/**
 * Sharing songs and setlists with other FretFinder users (and anyone else):
 *  - a small .fretfinder.json file that opens straight into FretFinder (exact song, key, capo, speed),
 *    sent together with the chord sheet as readable text;
 *  - a QR code of the song, for scanning with any phone camera or Google Lens (the text is then shared into
 *    FretFinder, which recognises it);
 *  - or just the text, copied.
 */
public final class SongShare {
    private SongShare() {}

    public static final String HEADER = "♪ ";
    private static final String FOOTER = "— Shared from UDCORP FretFinder";

    /** The chord sheet as readable text: a ♪ title line, the song, and a footer. */
    public static String text(SongLibrary.Song s) {
        return HEADER + s.title + (s.artist.isEmpty() ? "" : " — " + s.artist) + "\n\n" + s.body.trim() + "\n\n" + FOOTER;
    }

    /** {title, artist, body} if the text is a FretFinder share (♪ line first), else null. */
    public static String[] parseText(String t) {
        if (t == null || !t.startsWith(HEADER)) return null;
        int nl = t.indexOf('\n');
        String head = (nl < 0 ? t : t.substring(0, nl)).substring(HEADER.length()).trim();
        String body = nl < 0 ? "" : t.substring(nl + 1);
        int f = body.lastIndexOf(FOOTER);
        if (f >= 0) body = body.substring(0, f);
        body = body.replaceAll("^\\s*\\n", "").replaceAll("\\s+$", "");
        int dash = head.lastIndexOf(" — ");
        return dash < 0 ? new String[]{head, "", body} : new String[]{head.substring(0, dash), head.substring(dash + 3), body};
    }

    // ── file ──

    public static void send(Activity a, String name, List<SongLibrary.Song> songs, SongLibrary.Setlist set) {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "UDCORP FretFinder");
            root.put("kind", set != null ? "setlist" : "song");
            root.put("format", 1);
            root.put("name", name);
            JSONArray arr = new JSONArray();
            for (SongLibrary.Song s : songs) {
                JSONObject o = new JSONObject().put("title", s.title).put("artist", s.artist).put("body", s.body);
                int[] v = SongSettings.get(a, s.id);
                if (v != null) o.put("settings", new JSONObject().put("key", v[0]).put("capo", v[1]).put("speed", v[2]).put("length", v[3]).put("bpm", v[4]));
                arr.put(o);
            }
            root.put("songs", arr);
            String file = name.replaceAll("[^\\p{L}\\p{N} ._-]", "").trim();
            if (file.isEmpty()) file = "Song";
            file = file + ".fretfinder.json";
            File f = new File(ShareProvider.dir(a), file);
            FileOutputStream os = new FileOutputStream(f);
            os.write(root.toString(1).getBytes("UTF-8"));
            os.close();

            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("application/json");
            android.net.Uri u = ShareProvider.uri(file);
            i.putExtra(Intent.EXTRA_STREAM, u);
            i.setClipData(ClipData.newRawUri(file, u));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.putExtra(Intent.EXTRA_SUBJECT, name);
            if (set == null && songs.size() == 1) i.putExtra(Intent.EXTRA_TEXT, text(songs.get(0)));
            else {
                StringBuilder t = new StringBuilder("♪ " + name + " (" + songs.size() + " songs)\n");
                for (int k = 0; k < songs.size(); k++) t.append(k + 1).append(". ").append(songs.get(k).title).append('\n');
                t.append("\nOpen the attached file with UDCORP FretFinder to get all the songs with their chords.");
                i.putExtra(Intent.EXTRA_TEXT, t.toString());
            }
            a.startActivity(Intent.createChooser(i, Lang.t("Share") + " " + name));
        } catch (Exception e) {
            Toast.makeText(a, "Couldn't share: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** What a shared file holds. */
    public static final class Data {
        public String kind = "song", name = "";
        public final List<SongLibrary.Song> songs = new ArrayList<SongLibrary.Song>();
        public final Map<Integer, int[]> settings = new LinkedHashMap<Integer, int[]>();   // song index → settings
    }

    /** Reads a .fretfinder.json share; null if the text isn't one. */
    public static Data parse(String json) {
        try {
            JSONObject root = new JSONObject(json.trim());
            if (!root.has("kind") || !root.has("songs")) return null;
            Data d = new Data();
            d.kind = root.optString("kind", "song");
            d.name = root.optString("name", "");
            JSONArray arr = root.getJSONArray("songs");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                d.songs.add(new SongLibrary.Song("in" + i, o.optString("title", "Untitled"), o.optString("artist", ""), o.optString("body", ""), false));
                JSONObject st = o.optJSONObject("settings");
                if (st != null) d.settings.put(i, new int[]{st.optInt("key", 0), Math.max(0, Math.min(11, st.optInt("capo", 0))),
                        Math.max(1, Math.min(100, st.optInt("speed", 30))), Math.max(0, Math.min(3600, st.optInt("length", 0))), Math.max(0, Math.min(260, st.optInt("bpm", 0)))});
            }
            return d;
        } catch (Exception e) { return null; }
    }

    // ── QR code ──

    public static void showQr(Activity a, SongLibrary.Song s) {
        String t = text(s);
        QrCode qr;
        try { qr = QrCode.encodeText(t, QrCode.Ecc.LOW); }
        catch (DataTooLongException e) {
            Toast.makeText(a, Lang.t("This song is too long for a QR code. Send it as a file instead."), Toast.LENGTH_LONG).show();
            return;
        }
        int border = 3, n = qr.size + border * 2;
        Bitmap bm = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++)
                bm.setPixel(x, y, qr.getModule(x - border, y - border) ? Color.BLACK : Color.WHITE);
        int px = Math.min(a.getResources().getDisplayMetrics().widthPixels - Ui.px(a, 80), Ui.px(a, 320));
        Bitmap big = Bitmap.createScaledBitmap(bm, px, px, false);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(0, Ui.px(a, 10), 0, 0);
        ImageView img = new ImageView(a);
        img.setImageBitmap(big);
        img.setPadding(Ui.px(a, 10), Ui.px(a, 10), Ui.px(a, 10), Ui.px(a, 10));
        img.setBackground(Ui.rounded(a, 0xFFFFFFFF, 18, 0));
        box.addView(img, new LinearLayout.LayoutParams(px + Ui.px(a, 20), px + Ui.px(a, 20)));
        TextView cap = Ui.label(a, Lang.t("Scan with any phone camera or Google Lens, then share the text to FretFinder."), 13, Ui.TEXT_DIM, null);
        cap.setGravity(Gravity.CENTER);
        cap.setPadding(Ui.px(a, 8), Ui.px(a, 12), Ui.px(a, 8), 0);
        box.addView(cap);
        Kit.sheet(a, s.title, box);
    }

    public static void copy(Context c, SongLibrary.Song s) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText(s.title, text(s)));
        Toast.makeText(c, Lang.t("Copied. Paste it into any chat."), Toast.LENGTH_SHORT).show();
    }

    /** The share panel for one song: send, QR code, or copy. */
    public static void menu(final Activity a, final SongLibrary.Song s) {
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, Ui.px(a, 8), 0, 0);
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        LinearLayout send = Kit.actionRow(a, IconView.Icon.UPLOAD, Lang.t("Send to someone"), Ui.INDIGO);
        send.setOnClickListener(new android.view.View.OnClickListener() {
            @Override public void onClick(android.view.View v) {
                holder[0].dismiss();
                List<SongLibrary.Song> one = new ArrayList<SongLibrary.Song>();
                one.add(s);
                send(a, s.title, one, null);
            }
        });
        body.addView(send);
        LinearLayout qr = Kit.actionRow(a, IconView.Icon.GRID, Lang.t("Show QR code"), Ui.TEAL);
        qr.setOnClickListener(new android.view.View.OnClickListener() {
            @Override public void onClick(android.view.View v) { holder[0].dismiss(); showQr(a, s); }
        });
        body.addView(qr);
        LinearLayout cp = Kit.actionRow(a, IconView.Icon.LIST, Lang.t("Copy as text"), Ui.AMBER);
        cp.setOnClickListener(new android.view.View.OnClickListener() {
            @Override public void onClick(android.view.View v) { holder[0].dismiss(); copy(a, s); }
        });
        body.addView(cp);
        TextView note = Ui.label(a, Lang.t("Friends with FretFinder get the song exactly, with your key, capo and speed."), 12, Ui.TEXT_FAINT, null);
        note.setPadding(Ui.px(a, 4), Ui.px(a, 10), Ui.px(a, 4), 0);
        body.addView(note);
        holder[0] = Kit.sheet(a, Lang.t("Share song"), body);
    }
}
