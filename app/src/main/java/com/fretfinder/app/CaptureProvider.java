package com.fretfinder.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Lets the camera app write a full-size photo into this app's cache
 * (so we don't need any extra library or storage permission).
 */
public class CaptureProvider extends ContentProvider {
    public static final String AUTHORITY = "com.fretfinder.app.capture";
    public static final String FILE = "scan.jpg";

    public static File file(android.content.Context c) {
        File dir = new File(c.getCacheDir(), "scans");
        dir.mkdirs();
        return new File(dir, FILE);
    }

    public static Uri uri() {
        return Uri.parse("content://" + AUTHORITY + "/" + FILE);
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!FILE.equals(uri.getLastPathSegment())) throw new FileNotFoundException();
        File f = file(getContext());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode));
    }

    @Override public String getType(Uri uri) { return "image/jpeg"; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
