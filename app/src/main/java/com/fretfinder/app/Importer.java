package com.fretfinder.app;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Reads song files: plain text / ChordPro, Word (.docx), PDF pages and photos. */
public final class Importer {
    private Importer() {}

    public enum Kind { TEXT, DOCX, PDF, IMAGE, UNKNOWN }

    public static String displayName(Context c, Uri uri) {
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cur != null && cur.moveToFirst()) return cur.getString(0);
        } catch (Exception ignored) {
        } finally { if (cur != null) cur.close(); }
        String p = uri.getLastPathSegment();
        return p == null ? "" : p;
    }

    public static Kind kind(Context c, Uri uri) {
        String type = c.getContentResolver().getType(uri);
        String name = displayName(c, uri).toLowerCase();
        if (type == null) type = "";
        if (type.startsWith("image/") || name.matches(".*\\.(jpe?g|png|webp|heic)$")) return Kind.IMAGE;
        if (type.equals("application/pdf") || name.endsWith(".pdf")) return Kind.PDF;
        if (type.contains("wordprocessingml") || name.endsWith(".docx")) return Kind.DOCX;
        if (type.startsWith("text/") || name.matches(".*\\.(txt|cho|chopro|chordpro|crd|pro|tab)$")) return Kind.TEXT;
        return Kind.UNKNOWN;
    }

    /** Title from a file name: "Sanda Kinnari - chords.txt" → "Sanda Kinnari". */
    public static String titleFromName(String name) {
        String t = name.replaceAll("\\.[A-Za-z0-9]{1,8}$", "").replace('_', ' ');
        return SongEditActivity.cleanTitle(t);
    }

    public static String readText(Context c, Uri uri) throws Exception {
        byte[] b = readBytes(c.getContentResolver().openInputStream(uri));
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE) return new String(b, 2, b.length - 2, "UTF-16LE");
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF) return new String(b, 2, b.length - 2, "UTF-16BE");
        int off = b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF ? 3 : 0;
        return new String(b, off, b.length - off, "UTF-8").replace("\r\n", "\n");
    }

    /** Text of a Word document, keeping line breaks, tabs and spaces (so chord lines stay aligned). */
    public static String readDocx(Context c, Uri uri) throws Exception {
        ZipInputStream zin = new ZipInputStream(c.getContentResolver().openInputStream(uri));
        ZipEntry e;
        byte[] xml = null;
        while ((e = zin.getNextEntry()) != null) {
            if ("word/document.xml".equals(e.getName())) { xml = readBytesNoClose(zin); break; }
        }
        zin.close();
        if (xml == null) throw new Exception("This Word file has no text");
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        p.setInput(new java.io.ByteArrayInputStream(xml), "UTF-8");
        StringBuilder sb = new StringBuilder();
        boolean inText = false;
        for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
            String n = p.getName();
            if (ev == XmlPullParser.START_TAG) {
                if ("w:t".equals(n)) inText = true;
                else if ("w:tab".equals(n)) sb.append("    ");
                else if ("w:br".equals(n) || "w:cr".equals(n)) sb.append('\n');
            } else if (ev == XmlPullParser.END_TAG) {
                if ("w:t".equals(n)) inText = false;
                else if ("w:p".equals(n)) sb.append('\n');
            } else if (ev == XmlPullParser.TEXT && inText) {
                sb.append(p.getText());
            }
        }
        return sb.toString();
    }

    /** Paragraphs of a Word file with their style names (for splitting chord books into songs). */
    public static List<ChordBook.Para> readDocxParagraphs(Context c, Uri uri) throws Exception {
        ZipInputStream zin = new ZipInputStream(c.getContentResolver().openInputStream(uri));
        ZipEntry e;
        byte[] xml = null;
        while ((e = zin.getNextEntry()) != null) {
            if ("word/document.xml".equals(e.getName())) { xml = readBytesNoClose(zin); break; }
        }
        zin.close();
        if (xml == null) throw new Exception("This Word file has no text");
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        p.setInput(new java.io.ByteArrayInputStream(xml), "UTF-8");
        List<ChordBook.Para> out = new ArrayList<ChordBook.Para>();
        String style = "";
        StringBuilder sb = new StringBuilder();
        boolean inText = false, inPara = false;
        for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
            String n = p.getName();
            if (ev == XmlPullParser.START_TAG) {
                if ("w:p".equals(n)) { inPara = true; style = ""; sb.setLength(0); }
                else if ("w:pStyle".equals(n)) { String v = p.getAttributeValue(null, "w:val"); if (v != null) style = v; }
                else if ("w:t".equals(n)) inText = true;
                else if ("w:tab".equals(n) && inPara) sb.append("    ");
                else if (("w:br".equals(n) || "w:cr".equals(n)) && inPara) {
                    out.add(new ChordBook.Para(style, sb.toString()));
                    sb.setLength(0);
                }
            } else if (ev == XmlPullParser.END_TAG) {
                if ("w:t".equals(n)) inText = false;
                else if ("w:p".equals(n)) { out.add(new ChordBook.Para(style, sb.toString())); inPara = false; }
            } else if (ev == XmlPullParser.TEXT && inText) {
                sb.append(p.getText());
            }
        }
        return out;
    }

    /** Renders up to maxPages PDF pages as white-background images for text recognition. */
    public static List<Bitmap> renderPdf(Context c, Uri uri, int maxPages) throws Exception {
        List<Bitmap> out = new ArrayList<Bitmap>();
        ParcelFileDescriptor fd = c.getContentResolver().openFileDescriptor(uri, "r");
        if (fd == null) throw new Exception("Can't open this PDF");
        PdfRenderer r = new PdfRenderer(fd);
        try {
            for (int i = 0; i < Math.min(maxPages, r.getPageCount()); i++) {
                PdfRenderer.Page pg = r.openPage(i);
                float scale = 1800f / Math.max(pg.getWidth(), pg.getHeight());
                Bitmap bmp = Bitmap.createBitmap(Math.round(pg.getWidth() * scale), Math.round(pg.getHeight() * scale), Bitmap.Config.ARGB_8888);
                new Canvas(bmp).drawColor(Color.WHITE);
                pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                pg.close();
                out.add(bmp);
            }
        } finally {
            r.close();
            fd.close();
        }
        return out;
    }

    /** Loads a photo upright and no larger than maxSide pixels. */
    public static Bitmap loadImage(Context c, Uri uri, int maxSide) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        InputStream in = c.getContentResolver().openInputStream(uri);
        BitmapFactory.decodeStream(in, null, o);
        in.close();
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        in = c.getContentResolver().openInputStream(uri);
        Bitmap bmp = BitmapFactory.decodeStream(in, null, o2);
        in.close();
        if (bmp == null) throw new Exception("Can't read this image");

        int rotation = 0;
        try {
            // read the photo's "which way up" tag from a file copy (works on every Android version)
            File f;
            if (CaptureProvider.uri().equals(uri)) f = CaptureProvider.file(c);
            else {
                f = new File(c.getCacheDir(), "import_exif.jpg");
                InputStream ein = c.getContentResolver().openInputStream(uri);
                java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
                byte[] buf = new byte[65536];
                int n, total = 0;
                while ((n = ein.read(buf)) > 0 && total < 256 * 1024) { fo.write(buf, 0, n); total += n; }  // tag is near the start
                fo.close();
                ein.close();
            }
            ExifInterface ex = new ExifInterface(f.getAbsolutePath());
            int or = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            rotation = or == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : or == ExifInterface.ORIENTATION_ROTATE_180 ? 180 : or == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        } catch (Exception ignored) {}

        float scale = Math.min(1f, (float) maxSide / Math.max(bmp.getWidth(), bmp.getHeight()));
        if (rotation == 0 && scale >= 1f) return bmp;
        Matrix m = new Matrix();
        m.postScale(scale, scale);
        m.postRotate(rotation);
        Bitmap out = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
        if (out != bmp) bmp.recycle();
        return out;
    }

    private static byte[] readBytes(InputStream in) throws Exception {
        try { return readBytesNoClose(in); } finally { in.close(); }
    }

    private static byte[] readBytesNoClose(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }
}
